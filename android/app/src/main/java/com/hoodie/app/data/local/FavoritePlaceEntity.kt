package com.hoodie.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Favori mekanların çevrimdışı görüntülenebilmesi için cihazda saklanan kopyası.
 * Room bu sınıftan "favorite_places" tablosunu oluşturur.
 *
 * Birincil anahtar, backend'deki mekan kimliğiyle (places.id) aynıdır.
 */
@Entity(tableName = "favorite_places")
data class FavoritePlaceEntity(
    @PrimaryKey val id: Long,
    // TODO: Çevrimdışı gösterilecek diğer alanlar eklenecek, örn.:
    //  name, category, latitude, longitude, address, averageRating, coverPhotoUrl, savedAt
    //  (Alan eklenince AppDatabase'deki version artırılmalı veya uygulama yeniden kurulmalı.)
)
