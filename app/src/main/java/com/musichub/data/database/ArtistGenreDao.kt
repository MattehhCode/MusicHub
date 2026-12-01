package com.musichub.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ArtistGenreDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ArtistGenreEntity)

    @Query("SELECT * FROM artist_genres")
    fun observeAll(): Flow<List<ArtistGenreEntity>>

    @Query("SELECT artist FROM artist_genres")
    suspend fun knownArtists(): List<String>

    @Query("DELETE FROM artist_genres")
    suspend fun deleteAll()
}
