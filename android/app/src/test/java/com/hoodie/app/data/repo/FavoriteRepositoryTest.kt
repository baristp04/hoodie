package com.hoodie.app.data.repo

import android.app.Application
import androidx.room.Room
import com.hoodie.app.data.local.AppDatabase
import com.hoodie.app.data.local.FavoritePlaceEntity
import com.hoodie.app.data.local.toEntity
import com.hoodie.app.data.remote.FavoriteApi
import com.hoodie.app.data.remote.dto.FavoriteRequest
import com.hoodie.app.data.remote.dto.PlaceDto
import com.hoodie.app.util.TokenStore
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Tests of the favorites on a device: who sees which rows, and whether a change survives a slow
 * or missing connection. Owner: Person C.
 *
 * The database is a real Room database in memory and TokenStore is the real one; only the server
 * is replaced (see [FakeServer]). Robolectric provides the Android classes, so no emulator is
 * needed. The plain Application class is used because HoodieApp would start the background sync,
 * and a test must decide itself when a sync runs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FavoriteRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var server: FakeServer
    private lateinit var repository: FavoriteRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        TokenStore.init(context)
        TokenStore.clear()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        server = FakeServer()
        repository = FavoriteRepository(db.favoriteDao(), server)
    }

    @After
    fun tearDown() {
        TokenStore.clear()
        db.close()
    }

    // ---- Another user on the same phone ----

    /** The question this file was written for: B logs in on the phone that A used before. */
    @Test
    fun `another user does not see the favorites of the previous user`() = test {
        server.favorites[ALICE] = mutableSetOf(1, 2)
        logIn(ALICE)
        repository.sync()
        assertEquals(setOf(1L, 2L), visibleIds())

        // Offline, so nothing but the rows left on the phone could be shown to Bob.
        server.offline = true
        TokenStore.clear()
        assertEquals("nobody is signed in", emptySet<Long>(), visibleIds())
        logIn(BOB)

        assertEquals("saved places list", emptySet<Long>(), visibleIds())
        assertFalse("heart button", repository.isFavorite(1).first())
        assertNull("offline copy on the detail screen", repository.getCached(1))
        // Alice's rows are still on the phone: they are hidden from Bob, not deleted. Without
        // this check the test would also pass if the table had simply been emptied.
        assertEquals(setOf(1L, 2L), storedIds(ALICE))
    }

    /** Both users like place 1; what Bob does must not change Alice's favorites. */
    @Test
    fun `two users can have the same favorite without affecting each other`() = test {
        server.favorites[ALICE] = mutableSetOf(1, 2)
        server.favorites[BOB] = mutableSetOf(1, 3)
        logIn(ALICE)
        repository.sync()
        TokenStore.clear()

        logIn(BOB)
        repository.sync()
        assertEquals(setOf(1L, 3L), visibleIds())
        repository.setFavorite(place(1), favorite = false)
        assertEquals(setOf(3L), visibleIds())
        TokenStore.clear()

        logIn(ALICE)
        assertEquals("before any sync", setOf(1L, 2L), visibleIds())
        repository.sync()
        assertEquals("after a sync", setOf(1L, 2L), visibleIds())
        assertEquals(setOf(1L, 2L), server.favorites[ALICE])
    }

    /** An offline change is only on the phone, so a login by someone else must not delete it. */
    @Test
    fun `an unsent change waits for its own user`() = test {
        server.favorites[ALICE] = mutableSetOf(1)
        logIn(ALICE)
        repository.sync()
        server.offline = true
        assertEquals(FavoriteOutcome.QUEUED_OFFLINE, repository.setFavorite(place(1), favorite = false))
        assertEquals(FavoriteOutcome.QUEUED_OFFLINE, repository.setFavorite(place(2), favorite = true))
        TokenStore.clear()
        server.offline = false

        logIn(BOB)
        repository.sync()
        assertEquals("Bob's account", emptySet<Long>(), server.favorites[BOB].orEmpty())
        assertEquals("Alice's account is unchanged so far", setOf(1L), server.favorites[ALICE])
        TokenStore.clear()

        logIn(ALICE)
        repository.sync()
        assertEquals(setOf(2L), server.favorites[ALICE])
        assertEquals(setOf(2L), visibleIds())
    }

    /** The account changes while Alice's first change is on its way; the second must not follow. */
    @Test
    fun `a running sync does not send changes to the next user's account`() = test {
        logIn(ALICE)
        server.offline = true
        repository.setFavorite(place(1), favorite = true)
        repository.setFavorite(place(2), favorite = true)
        server.offline = false

        server.beforeAnswer = {
            server.beforeAnswer = {}
            TokenStore.clear()
            logIn(BOB)
        }
        assertTrue("the sync reports that it stopped", repository.sync().isFailure)

        assertEquals("Bob's account", emptySet<Long>(), server.favorites[BOB].orEmpty())
        assertEquals("Bob's screen", emptySet<Long>(), visibleIds())
        assertEquals("nothing is lost", setOf(1L, 2L), storedIds(ALICE))
    }

    /** The account changes while the list is loading; the answer must not be stored for anyone. */
    @Test
    fun `a list that arrives after a user change is not stored`() = test {
        server.favorites[ALICE] = mutableSetOf(1)
        logIn(ALICE)
        server.beforeAnswer = {
            TokenStore.clear()
            logIn(BOB)
        }
        assertTrue(repository.sync().isFailure)
        assertEquals(emptySet<Long>(), storedIds(ALICE))
        assertEquals(emptySet<Long>(), storedIds(BOB))
    }

    // ---- Tapping the heart again while the first request is still running ----

    @Test
    fun `removing a favorite while it is still being added wins`() = test {
        logIn(ALICE)
        tapTwice(first = true, second = false)
        assertFalse(repository.isFavorite(1).first())
        assertEquals(emptySet<Long>(), server.favorites[ALICE].orEmpty())
        assertEquals("nothing is left to send", 0, db.favoriteDao().getPending(ALICE).size)
    }

    @Test
    fun `adding a favorite again while it is still being removed wins`() = test {
        server.favorites[ALICE] = mutableSetOf(1)
        logIn(ALICE)
        repository.sync()
        tapTwice(first = false, second = true)
        assertTrue(repository.isFavorite(1).first())
        assertEquals(setOf(1L), server.favorites[ALICE])
        assertEquals("nothing is left to send", 0, db.favoriteDao().getPending(ALICE).size)
    }

    /** The first request is held back until the second tap is stored on the phone. */
    private suspend fun CoroutineScope.tapTwice(first: Boolean, second: Boolean) {
        val arrived = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        server.beforeAnswer = {
            server.beforeAnswer = {}
            arrived.complete(Unit)
            release.await()
        }
        val firstTap = launch { repository.setFavorite(place(1), first) }
        arrived.await()
        val secondTap = launch { repository.setFavorite(place(1), second) }
        // The heart follows Room, so this is also what the user sees at once.
        repository.isFavorite(1).first { it == second }
        delay(100) // lets the second tap reach the lock before the first answer comes
        release.complete(Unit)
        firstTap.join()
        secondTap.join()
    }

    // ---- Helpers ----

    /** Runs a test body; the time limit turns a deadlock into a failure. */
    private fun test(body: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(20_000, body) }

    /** What the saved places screen shows to the signed-in user. */
    private suspend fun visibleIds(): Set<Long> = repository.favorites.first().map { it.id }.toSet()

    /** What is stored on the phone for a user, whoever is signed in. */
    private suspend fun storedIds(user: Long): Set<Long> =
        db.favoriteDao().observeAll(user).first().map { it.id }.toSet()

    private fun place(id: Long): FavoritePlaceEntity = placeDto(id).toEntity(savedAt = 0)

    private companion object {
        const val ALICE = 1L
        const val BOB = 2L

        /** Stores a token like the server's; only its "userId" claim matters on the phone. */
        fun logIn(user: Long) {
            val payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"userId":$user}""".toByteArray())
            TokenStore.saveToken("header.$payload.signature")
        }

        /** The user the stored token belongs to; the server reads it from every request. */
        fun signedInUser(): Long {
            val payload = requireNotNull(TokenStore.getToken()) { "request without a token" }.split(".")[1]
            return Regex("\\d+").find(String(Base64.getUrlDecoder().decode(payload)))!!.value.toLong()
        }

        fun placeDto(id: Long) = PlaceDto(
            id = id,
            name = "Place $id",
            category = "cafe",
            latitude = 40.98,
            longitude = 29.02,
            address = null,
            averageRating = null,
            reviewCount = 0,
            coverPhotoUrl = null,
            distanceMeters = null,
        )
    }

    /**
     * Stands in for the backend. Like the real one it takes the user from the token that is
     * stored when the request is sent, not when it is answered.
     */
    private class FakeServer : FavoriteApi {
        val favorites = mutableMapOf<Long, MutableSet<Long>>()
        var offline = false

        /** Runs after the server handled a request and before the app gets the answer. */
        var beforeAnswer: suspend () -> Unit = {}

        override suspend fun getFavorites(): List<PlaceDto> = answer { it.map(::placeDto) }

        override suspend fun addFavorite(body: FavoriteRequest): retrofit2.Response<Unit> =
            answer { it.add(body.placeId); retrofit2.Response.success(Unit) }

        override suspend fun removeFavorite(placeId: Long): retrofit2.Response<Unit> =
            answer { it.remove(placeId); retrofit2.Response.success(Unit) }

        private suspend fun <T> answer(handle: (MutableSet<Long>) -> T): T {
            if (offline) throw IOException("offline")
            val result = handle(favorites.getOrPut(signedInUser()) { mutableSetOf() })
            beforeAnswer()
            return result
        }
    }
}
