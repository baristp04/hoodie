package com.hoodie.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Uygulamanın yerel Room veritabanı.
 *
 * entities: veritabanındaki tablolar; version: şema değiştikçe artırılır.
 * exportSchema = false: şema JSON dosyası üretilmez (ders projesi için yeterli).
 *
 * TODO: Tekil (singleton) örnek oluşturan bir companion object yazılacak:
 *  Room.databaseBuilder(context, AppDatabase::class.java, "hoodie.db").build()
 */
@Database(entities = [FavoritePlaceEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
}
