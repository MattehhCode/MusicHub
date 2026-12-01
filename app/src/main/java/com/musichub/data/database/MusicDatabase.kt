package com.musichub.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PlayEntity::class, ArtistGenreEntity::class],
    version = 1,
    exportSchema = false
)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun playDao(): PlayDao
    abstract fun artistGenreDao(): ArtistGenreDao

    companion object {
        fun build(context: Context): MusicDatabase =
            Room.databaseBuilder(context.applicationContext, MusicDatabase::class.java, "musichub.db")
                .build()
    }
}
