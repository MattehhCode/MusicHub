package com.musichub.data.repository

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LocalAudio(val uri: String, val title: String, val artist: String, val durationMs: Long)

/** Legge i brani musicali presenti sul telefono tramite MediaStore. */
class LocalAudioSource(private val context: Context) {

    suspend fun load(): List<LocalAudio> = withContext(Dispatchers.IO) {
        val out = ArrayList<LocalAudio>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION
        )
        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (c.moveToNext()) {
                val artist = c.getString(artistCol)
                out.add(
                    LocalAudio(
                        uri = ContentUris.withAppendedId(collection, c.getLong(idCol)).toString(),
                        title = c.getString(titleCol) ?: "Senza titolo",
                        artist = if (artist.isNullOrBlank() || artist == "<unknown>") "Artista sconosciuto" else artist,
                        durationMs = c.getLong(durCol)
                    )
                )
            }
        }
        out
    }
}
