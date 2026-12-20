package com.hoodie.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The app's local Room database. Owner: Person C.
 *
 * entities: the tables; version: raised whenever the schema changes.
 * exportSchema = false: no schema JSON file is generated (enough for a course project).
 *
 * The data here is only a cache of what the server has (plus changes not sent yet), so on a
 * schema change the database is simply recreated (fallbackToDestructiveMigration) and filled
 * again by the next sync. Version 2 added the place fields and syncState to the entity.
 */
@Database(entities = [FavoritePlaceEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /** One shared database per process; the first caller creates it. */
        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "hoodie.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
