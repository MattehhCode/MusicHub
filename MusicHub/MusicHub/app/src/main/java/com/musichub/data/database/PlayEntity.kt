package com.musichub.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.musichub.domain.model.Play

@Entity(
    tableName = "plays",
    indices = [
        Index(value = ["playedAtMillis", "artist", "track"], unique = true),
        Index(value = ["artist"])
    ]
)
data class PlayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playedAtMillis: Long,
    val artist: String,
    val track: String,
    val album: String?,
    val msPlayed: Long,
    val skipped: Boolean?
)

fun PlayEntity.toPlay() = Play(playedAtMillis, artist, track, album, msPlayed, skipped)

fun Play.toEntity() = PlayEntity(
    playedAtMillis = playedAtMillis,
    artist = artist,
    track = track,
    album = album,
    msPlayed = msPlayed,
    skipped = skipped
)
