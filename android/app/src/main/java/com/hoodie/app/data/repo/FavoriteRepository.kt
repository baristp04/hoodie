package com.hoodie.app.data.repo

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response
import android.net.NetworkCapabilities
import android.net.NetworkRequest

/** What happened to a favorite change made by the user. */
enum class FavoriteOutcome {
    /** The server accepted the change. */
    SYNCED,

    /** The server could not be reached; the change is saved on the device and will be sent later. */
    QUEUED_OFFLINE,
}

/**
 * Favorite operations: keeps the backend and the local Room database in step.
 * Owner: Person C.
 *
 * The repository layer hides from the ViewModels where the data comes from
 * (network or local database), so screens only ask for results.
 *
 * How offline use works ("local first"):
 *  - Screens only READ from Room ([favorites], [isFavorite]); Room notifies them when a row changes.
 *  - A change (add or remove) is written to Room first, marked as "pending", and then sent to
 *    the server. If the server answers, the row is marked as synced (or deleted when it was a
 *    removal). If there is no connection, the row simply stays pending.
 *  - [sync] sends every pending change and then replaces the synced rows with the server's
 *    list, so the device also learns about favorites added or removed on another device.
 *    It runs when a screen opens, when the user logs in and when the network comes back.
 */
class FavoriteRepository(
    private val dao: FavoriteDao,
    private val api: FavoriteApi,
) {

    /**
     * Serializes everything that talks to the server about favorites. Without it a sync that
     * is running when the user taps the heart could overwrite the tap with an older server list.
     */
    private val lock = Mutex()

    /** All favorites for the saved places screen, newest first. Works without a connection. */
    val favorites: Flow<List<FavoritePlaceEntity>> = dao.observeAll()

    /** Whether the place is a favorite; the detail screen's heart button follows this. */
    fun isFavorite(placeId: Long): Flow<Boolean> = dao.observeIsFavorite(placeId)

    /**
     * The stored copy of a favorite place, or null. The detail screen shows it when the
     * server cannot be reached, so a favorite can still be opened offline.
     */
    suspend fun getCached(placeId: Long): FavoritePlaceEntity? =
        dao.getById(placeId)?.takeIf { it.syncState != FavoritePlaceEntity.SYNC_PENDING_REMOVE }

    /**
     * Adds or removes a favorite. The change is always stored on the device; the result only
     * says whether the server already knows about it ([FavoriteOutcome.QUEUED_OFFLINE] otherwise).
     */
    suspend fun setFavorite(place: FavoritePlaceEntity, favorite: Boolean): FavoriteOutcome = lock.withLock {
        if (favorite) {
            dao.upsert(
                place.copy(
                    savedAt = System.currentTimeMillis(),
                    syncState = FavoritePlaceEntity.SYNC_PENDING_ADD,
                ),
            )
        } else {
            // The row stays (hidden from the lists) until the server confirms the removal.
            val existing = dao.getById(place.id) ?: return@withLock FavoriteOutcome.SYNCED
            dao.upsert(existing.copy(syncState = FavoritePlaceEntity.SYNC_PENDING_REMOVE))
        }
        val row = dao.getById(place.id)
        if (row == null || push(row)) FavoriteOutcome.SYNCED else FavoriteOutcome.QUEUED_OFFLINE
    }

    /**
     * Sends the pending changes, then replaces the synced rows with GET /favorites.
     * Fails (without touching the saved list) when there is no token or no connection.
     */
    suspend fun sync(): Result<Unit> = lock.withLock {
        if (TokenStore.getToken() == null) {
            return@withLock Result.failure(IllegalStateException("Not logged in"))
        }
        // 1) Push local changes first, so the list we pull next already contains them.
        dao.getPending().forEach { push(it) }

        // 2) Pull the server's list. Rows that still have an unsent change are kept as they are.
        apiCall { api.getFavorites() }.map { places ->
            // The server list is newest first; give each row a slightly smaller savedAt
            // so the same order is kept when Room sorts by savedAt.
            val base = System.currentTimeMillis()
            dao.replaceSynced(places.mapIndexed { index, place -> place.toEntity(savedAt = base - index) })
        }
    }

    /** Deletes the local copy, e.g. when the user logs out, so the next user does not see it. */
    suspend fun clearLocal() = lock.withLock { dao.clear() }

    /**
     * Sends one pending change. Returns true when the row no longer needs sending.
     *  - 2xx: the server has it; the row becomes synced (add) or is deleted (remove).
     *  - 404 on add: the place was deleted on the server; the favorite cannot exist, drop it.
     *  - anything else (no connection, 401, 5xx): the row stays pending for the next sync.
     */
    private suspend fun push(row: FavoritePlaceEntity): Boolean {
        return when (row.syncState) {
            FavoritePlaceEntity.SYNC_PENDING_ADD -> {
                val code = statusOf { api.addFavorite(FavoriteRequest(row.id)) }
                when {
                    code != null && code in 200..299 -> { dao.markSynced(row.id); true }
                    code == 404 -> { dao.delete(row.id); true }
                    else -> false
                }
            }
            FavoritePlaceEntity.SYNC_PENDING_REMOVE -> {
                val code = statusOf { api.removeFavorite(row.id) }
                if (code != null && code in 200..299) { dao.delete(row.id); true } else false
            }
            else -> true
        }
    }

    /** Runs a call that returns Response<Unit> and gives its HTTP status, or null with no connection. */
    private suspend fun statusOf(block: suspend () -> Response<Unit>): Int? =
        apiCall(block).fold(
            onSuccess = { it.code() },
            onFailure = { (it as? ApiError.Http)?.code },
        )

    companion object {
        private lateinit var appInstance: FavoriteRepository

        /** The shared repository; HoodieApp calls [init] before any screen exists. */
        val instance: FavoriteRepository get() = appInstance

        fun init(context: Context) {
            val db = AppDatabase.getInstance(context)
            appInstance = FavoriteRepository(db.favoriteDao(), ApiClient.favoriteApi)
        }

        /**
         * Starts the automatic synchronization (called once from HoodieApp):
         *  - when the user is logged in (at start or after login): sync;
         *  - when the user logs out: wipe the local copy;
         *  - whenever the device gets a network connection again: sync, so changes made
         *    offline reach the server without the user opening a screen.
         */
        fun startBackgroundSync(context: Context) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

            scope.launch {
                TokenStore.isLoggedIn.collect { loggedIn ->
                    if (loggedIn) instance.sync() else instance.clearLocal()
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
