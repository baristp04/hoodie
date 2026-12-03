package com.hoodie.app.data.local

import androidx.room.Dao

/**
 * favorite_places tablosu için veri erişim nesnesi (DAO).
 * Room, derleme sırasında (KSP) bu arayüzün gerçeklemesini üretir.
 *
 * TODO: Yazılacak sorgular, örn.:
 *  - @Query("SELECT * FROM favorite_places") fun observeAll(): Flow<List<FavoritePlaceEntity>>
 *  - @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(place: FavoritePlaceEntity)
 *  - @Query("DELETE FROM favorite_places WHERE id = :id") suspend fun delete(id: Long)
 *  - @Query("SELECT EXISTS(...)") fun isFavorite(id: Long): Flow<Boolean>
 */
@Dao
interface FavoriteDao
