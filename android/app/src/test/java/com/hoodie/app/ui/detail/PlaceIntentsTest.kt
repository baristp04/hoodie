package com.hoodie.app.ui.detail

import android.app.Application
import android.content.Intent
import com.hoodie.app.data.local.FavoritePlaceEntity
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Checks the data that other apps receive when a place is shared or a route is opened. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PlaceIntentsTest {

    private val originalLocale = Locale.getDefault()

    /** A Turkish phone writes 40,98; the links must contain 40.98 anyway. */
    @Before
    fun useTurkishPhone() = Locale.setDefault(TURKISH)

    @After
    fun restoreLocale() = Locale.setDefault(originalLocale)

    @Test
    fun `directions link points at the place`() {
        val intent = directionsIntent(40.9862, 29.0253)
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=40.986200,29.025300", intent.dataString)
    }

    @Test
    fun `shared text contains every known detail`() {
        val intent = shareIntent(RuntimeEnvironment.getApplication(), content("Moda Cd., Kadıköy", 4.5, 2))
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("text/plain", intent.type)
        assertEquals(
            """
            Moda Kahve (Kafe)
            Moda Cd., Kadıköy
            4,5 ★ (2 yorum)
            https://www.google.com/maps/search/?api=1&query=40.986200,29.025300
            """.trimIndent(),
            intent.getStringExtra(Intent.EXTRA_TEXT),
        )
    }

    @Test
    fun `shared text leaves out a missing address and rating`() {
        val intent = shareIntent(RuntimeEnvironment.getApplication(), content(null, null, 0))
        assertEquals(
            "Moda Kahve (Kafe)\nhttps://www.google.com/maps/search/?api=1&query=40.986200,29.025300",
            intent.getStringExtra(Intent.EXTRA_TEXT),
        )
    }

    private fun content(address: String?, rating: Double?, reviewCount: Int) = DetailContent(
        name = "Moda Kahve",
        category = "cafe",
        latitude = 40.9862,
        longitude = 29.0253,
        address = address,
        description = null,
        averageRating = rating,
        reviewCount = reviewCount,
        coverPhotoPath = null,
        creatorName = null,
        reviews = emptyList(),
        isOfflineCopy = false,
        favoriteTemplate = FavoritePlaceEntity(
            id = 1, name = "Moda Kahve", category = "cafe", latitude = 40.9862, longitude = 29.0253,
            address = address, averageRating = rating, reviewCount = reviewCount, coverPhotoUrl = null, savedAt = 0,
        ),
    )
}
