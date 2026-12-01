package com.musichub.domain.model

/** Un singolo ascolto importato dalla cronologia (il timestamp è l'istante di fine ascolto). */
data class Play(
    val playedAtMillis: Long,
    val artist: String,
    val track: String,
    val album: String?,
    val msPlayed: Long,
    val skipped: Boolean?
)

data class ImportResult(
    val filesRead: Int,
    val entriesParsed: Int,
    val inserted: Int,
    val duplicates: Int,
    val ignoredEntries: Int,
    val errors: List<String>
)

data class GenreEnrichResult(
    val processed: Int,
    val withGenres: Int,
    val notFound: Int,
    val failed: Int,
    val stoppedEarly: Boolean
)
