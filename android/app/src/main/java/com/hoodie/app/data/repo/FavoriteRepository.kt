package com.hoodie.app.data.repo

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Base64
import com.hoodie.app.data.local.AppDatabase
import com.hoodie.app.data.local.FavoriteDao
import com.hoodie.app.data.local.FavoritePlaceEntity
import com.hoodie.app.data.local.toEntity
import com.hoodie.app.data.remote.ApiClient
import com.hoodie.app.data.remote.ApiError
import com.hoodie.app.data.remote.FavoriteApi
import com.hoodie.app.data.remote.apiCall
import com.hoodie.app.data.remote.dto.FavoriteRequest
import com.hoodie.app.util.TokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import retrofit2.Response

/** What happened to a favorite change made by the user. */
enum class FavoriteOutcome {
    /** The server accepted the change. */
    SYNCED,

    /** The server could not be reached; the change is saved on the device and sent later. */
    QUEUED_OFFLINE,
}

/**
 * Favorite operations: keeps the backend and the local Room database in step. Owner: Person C.
 *
 * Local first: a change is written to Room at once, marked pending, and then sent. Screens only
 * read from Room. Every row belongs to one user ([FavoritePlaceEntity.ownerId]); the current
 * user is read from the token, and rows of other users are never sent or shown.
 *
 * Logging out deletes nothing: the rows are hidden from the next user, and a change that was not
 * sent yet is sent when its own user logs in again.
 */
class FavoriteRepository(
    private val dao: FavoriteDao,
    private val api: FavoriteApi,
) {

    /**
     * Serializes the calls to the server about favorites (push and sync). Room writes do NOT
     * wait for it, so a tap is always stored even while a sync is running.
     */
    private val lock = Mutex()

    /**
     * The favorites of the signed-in user, newest first. Switches to an empty list on logout and
     * to the new user's rows on login.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val favorites: Flow<List<FavoritePlaceEntity>> =
        TokenStore.isLoggedIn.flatMapLatest { loggedIn ->
            if (loggedIn) dao.observeAll(currentUserId()) else flowOf(emptyList<FavoritePlaceEntity>())
        }

    /** Whether the place is a favorite of the signed-in user; the heart button follows this. */
    fun isFavorite(placeId: Long): Flow<Boolean> = dao.observeIsFavorite(currentUserId(), placeId)

    /**
     * The stored copy of a favorite place, or null. The detail screen shows it when the server
     * cannot be reached.
     */
    suspend fun getCached(placeId: Long): FavoritePlaceEntity? =
        dao.getById(currentUserId(), placeId)
            ?.takeIf { it.syncState != FavoritePlaceEntity.SYNC_PENDING_REMOVE }

    /**
     * Adds or removes a favorite. The change is stored on the device before anything else; the
     * result only says whether the server already knows about it.
     */
    suspend fun setFavorite(place: FavoritePlaceEntity, favorite: Boolean): FavoriteOutcome {
        val owner = currentUserId()
        // Screens only open for signed-in users, so this does not normally happen. Nothing is
        // stored without an owner.
        if (owner == 0L) return FavoriteOutcome.QUEUED_OFFLINE

        // 1) Write to Room first. No lock here: a running sync never delays the user's tap.
        if (favorite) {
            dao.upsert(
                place.copy(
                    ownerId = owner,
                    savedAt = System.currentTimeMillis(),
                    syncState = FavoritePlaceEntity.SYNC_PENDING_ADD,
                ),
            )
        } else {
            // The row stays (hidden from the lists) until the server confirms the removal.
            val existing = dao.getById(owner, place.id) ?: return FavoriteOutcome.SYNCED
            dao.upsert(existing.copy(syncState = FavoritePlaceEntity.SYNC_PENDING_REMOVE))
        }

        // 2) Send. Re-read the row inside the lock, so a sync that ran meanwhile is taken into
        //    account. If the caller leaves now, the row stays pending and sync() sends it later.
        val sent = lock.withLock {
            val current = dao.getById(owner, place.id)
            current == null || push(current)
        }
        return if (sent) FavoriteOutcome.SYNCED else FavoriteOutcome.QUEUED_OFFLINE
    }

    /**
     * Sends the pending changes of the signed-in user, then replaces the synced rows of that
     * user with GET /favorites. Fails (without touching the saved list) when there is no token
     * or no connection, or when the user logs out before it is finished.
     */
    suspend fun sync(): Result<Unit> = lock.withLock {
        val owner = currentUserId()
        if (TokenStore.getToken() == null || owner == 0L) {
            return@withLock Result.failure(IllegalStateException("Not logged in"))
        }
        // 1) Push local changes first, so the list pulled next already contains them.
        dao.getPending(owner).forEach { push(it) }

        // 2) Pull the server's list. The request carries the token that is stored now, so the
        //    list is only this user's if the same user is signed in before and after it.
        if (currentUserId() != owner) return@withLock userChanged()
        val response = apiCall { api.getFavorites() }
        if (currentUserId() != owner) return@withLock userChanged()

        // 3) Store it. Rows with an unsent change are kept as they are.
        response.map { places ->
            // The server list is newest first; a slightly smaller savedAt per row keeps that order.
            val base = System.currentTimeMillis()
            dao.replaceSynced(
                owner,
                places.mapIndexed { index, place -> place.toEntity(savedAt = base - index, ownerId = owner) },
            )
        }
    }

    /** Result of a sync that stopped because its user is no longer signed in. */
    private fun userChanged(): Result<Unit> =
        Result.failure(IllegalStateException("The user changed during the sync"))

    /**
     * Sends one pending change. Returns true when the row no longer needs sending.
     *  - 2xx: the server has it; the row becomes synced (add) or is deleted (remove).
     *  - 404 on add: the place was deleted on the server, so the favorite cannot exist; drop it.
     *  - anything else (no connection, 401, 5xx): the row stays pending for the next sync.
     *
     * The user can tap again while the request runs. The row is therefore only changed if it is
     * still in the state that was sent; a newer state stays pending and is sent by the call of
     * setFavorite that stored it, which waits for the lock.
     */
    private suspend fun push(row: FavoritePlaceEntity): Boolean {
        // The request would carry the token of whoever is signed in now, so a change must not be
        // sent after its user has logged out.
        if (currentUserId() != row.ownerId) return false
        return when (row.syncState) {
            FavoritePlaceEntity.SYNC_PENDING_ADD -> {
                val code = statusOf { api.addFavorite(FavoriteRequest(row.id)) }
                when {
                    code.isSuccess() -> { dao.markAdded(row.ownerId, row.id); true }
                    code == 404 -> { dao.deleteIfState(row.ownerId, row.id, row.syncState); true }
                    else -> false
                }
            }
            FavoritePlaceEntity.SYNC_PENDING_REMOVE -> {
                val code = statusOf { api.removeFavorite(row.id) }
                if (code.isSuccess()) { dao.deleteIfState(row.ownerId, row.id, row.syncState); true } else false
            }
            else -> true
        }
    }

    /** Runs a call that returns Response<Unit> and gives its HTTP status, or null without a connection. */
    private suspend fun statusOf(block: suspend () -> Response<Unit>): Int? =
        apiCall(block).fold(
            onSuccess = { it.code() },
            onFailure = { (it as? ApiError.Http)?.code },
        )

    private fun Int?.isSuccess(): Boolean = this != null && this in 200..299

    companion object {
        private lateinit var appInstance: FavoriteRepository

        /** The shared repository; HoodieApp calls [init] before any screen exists. */
        val instance: FavoriteRepository get() = appInstance

        fun init(context: Context) {
            val db = AppDatabase.getInstance(context)
            appInstance = FavoriteRepository(db.favoriteDao(), ApiClient.favoriteApi)
        }

        /**
         * The id of the signed-in user, read from the "userId" claim of the stored token, or 0.
         * The token is not verified here: the server checks it on every request, and this value
         * only decides which local rows belong to whom.
         */
        private fun currentUserId(): Long {
            val token = TokenStore.getToken() ?: return 0L
            return try {
                val payload = token.split(".").getOrNull(1) ?: return 0L
                val json = String(
                    Base64.decode(payload, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP),
                    Charsets.UTF_8,
                )
                JSONObject(json).optLong("userId", 0L)
            } catch (e: Exception) {
                0L
            }
        }

        /**
         * Starts the automatic synchronization (called once from HoodieApp):
         *  - when a user is signed in (at the start of the app or after a login): sync;
         *  - when the network is validated again: sync, so offline changes reach the server.
         */
        fun startBackgroundSync(context: Context) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

            scope.launch {
                TokenStore.isLoggedIn.collect { loggedIn ->
                    if (loggedIn) instance.sync()
                }
            }

            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivity.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                        scope.launch { instance.sync() }
                    }
                }
            })
        }
    }
}
