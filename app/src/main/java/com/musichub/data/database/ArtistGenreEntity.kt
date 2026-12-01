package com.musichub.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Generi di un artista, separati da "|". Stringa vuota = cercato ma nessun genere trovato. */
@Entity(tableName = "artist_genres")
data class ArtistGenreEntity(
    @PrimaryKey val artist: String,
    val genres: String,
    val fetchedAtMillis: Long
) {
    fun genreList(): List<String> = if (genres.isEmpty()) emptyList() else genres.split("|")
}
