package com.hoodie.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The app's local Room database. Owner: Person C.
 *
 * Version 4: opening hours and event dates were added. The data here is only a cache of the
 * server plus unsent changes, so on a schema change the tables are recreated
 * (fallbackToDestructiveMigration) and refilled by the next sync.
 */
@Database(entities = [FavoritePlaceEntity::class], version = 4, exportSchema = false)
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
