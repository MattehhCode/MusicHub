package com.musichub.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayDao {
    /** I duplicati (stesso istante, artista e brano) vengono ignorati: il risultato è -1 per quelle righe. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(plays: List<PlayEntity>): List<Long>

    @Query("SELECT * FROM plays ORDER BY playedAtMillis DESC")
    fun observeAll(): Flow<List<PlayEntity>>

    @Query("SELECT * FROM plays ORDER BY playedAtMillis DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<PlayEntity>>

    @Query("SELECT COUNT(*) FROM plays")
    fun observeCount(): Flow<Int>

    @Query("SELECT artist FROM plays GROUP BY artist ORDER BY SUM(msPlayed) DESC")
    suspend fun artistsByListening(): List<String>

    @Query("DELETE FROM plays")
    suspend fun deleteAll()
}
