package com.musichub.domain.statistics

import com.musichub.domain.model.Play
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToLong

enum class StatsRange { ALL, LAST_30_DAYS, LAST_365_DAYS }

data class RankedItem(val name: String, val detail: String?, val ms: Long, val plays: Int)

data class GenreShare(val genre: String, val ms: Long)

data class Statistics(
    val totalMs: Long,
    /** Ascolti "validi": almeno [StatisticsCalculator.MIN_PLAY_MS] di riproduzione (come per Spotify). */
    val countedPlays: Int,
    /** Tutte le righe della cronologia nel periodo, anche quelle molto brevi. */
    val entries: Int,
    val uniqueArtists: Int,
    val uniqueTracks: Int,
    val uniqueAlbums: Int,
    /** Frazione di ascolti saltati tra quelli che hanno il flag "skipped"; null se nessuno lo ha. */
    val skipRate: Double?,
    val activeDays: Int,
    val avgMsPerActiveDay: Long,
    val longestStreakDays: Int,
    val firstPlayMillis: Long?,
    val lastPlayMillis: Long?,
    val topArtists: List<RankedItem>,
    val topTracks: List<RankedItem>,
    val topAlbums: List<RankedItem>,
    /** 24 valori, ora del giorno 0..23. */
    val msByHour: List<Long>,
    /** 7 valori, lunedì = 0 ... domenica = 6. */
    val msByWeekday: List<Long>,
    /** Coppie ("yyyy-MM", ms) in ordine cronologico. */
    val msByMonth: List<Pair<String, Long>>,
    val msByYear: List<Pair<Int, Long>>,
    /** Generi in ordine decrescente; il tempo di ogni artista è diviso in parti uguali tra i suoi generi. */
    val genres: List<GenreShare>,
    /** Quota del tempo totale di ascolto per cui è noto almeno un genere (0.0 - 1.0). */
    val genreCoverage: Double,
    val peakHour: Int?,
    val peakWeekday: Int?
)

object StatisticsCalculator {
    const val MIN_PLAY_MS = 30_000L
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun compute(
        plays: List<Play>,
        genres: Map<String, List<String>>,
        range: StatsRange,
        zone: ZoneId,
        nowMillis: Long,
        topN: Int = 10
    ): Statistics {
        val data = when (range) {
            StatsRange.ALL -> plays
            StatsRange.LAST_30_DAYS -> plays.filter { it.playedAtMillis >= nowMillis - 30L * DAY_MS }
            StatsRange.LAST_365_DAYS -> plays.filter { it.playedAtMillis >= nowMillis - 365L * DAY_MS }
        }

        val totalMs = data.sumOf { it.msPlayed }
        val counted = data.count { it.msPlayed >= MIN_PLAY_MS }

        val hour = LongArray(24)
        val weekday = LongArray(7)
        val byMonth = HashMap<String, Long>()
        val byYear = HashMap<Int, Long>()
        val dates = HashSet<LocalDate>()
        for (p in data) {
            val z = Instant.ofEpochMilli(p.playedAtMillis).atZone(zone)
            hour[z.hour] += p.msPlayed
            weekday[z.dayOfWeek.value - 1] += p.msPlayed
            val month = YearMonth.from(z).toString()
            byMonth[month] = (byMonth[month] ?: 0L) + p.msPlayed
            byYear[z.year] = (byYear[z.year] ?: 0L) + p.msPlayed
            if (p.msPlayed > 0) dates.add(z.toLocalDate())
        }

        val artistItems = data.groupBy { it.artist }.map { (artist, list) ->
            RankedItem(artist, null, list.sumOf { it.msPlayed }, list.count { it.msPlayed >= MIN_PLAY_MS })
        }.sortedWith(compareByDescending<RankedItem> { it.ms }.thenBy { it.name })

        val topTracks = data.groupBy { it.artist to it.track }.map { (key, list) ->
            RankedItem(key.second, key.first, list.sumOf { it.msPlayed }, list.count { it.msPlayed >= MIN_PLAY_MS })
        }.sortedWith(
            compareByDescending<RankedItem> { it.plays }.thenByDescending { it.ms }.thenBy { it.name }
        ).take(topN)

        val topAlbums = data
            .filter { !it.album.isNullOrBlank() }
            .groupBy { it.artist to it.album!! }
            .map { (key, list) ->
                RankedItem(key.second, key.first, list.sumOf { it.msPlayed }, list.count { it.msPlayed >= MIN_PLAY_MS })
            }
            .sortedWith(compareByDescending<RankedItem> { it.ms }.thenBy { it.name })
            .take(topN)

        // Generi: il tempo di ogni artista è ripartito in parti uguali tra i suoi generi.
        val genreAcc = HashMap<String, Double>()
        var withGenreMs = 0L
        for (item in artistItems) {
            val g = genres[item.name]?.filter { it.isNotBlank() }?.distinct().orEmpty()
            if (g.isEmpty() || item.ms <= 0) continue
            withGenreMs += item.ms
            val share = item.ms.toDouble() / g.size
            for (x in g) genreAcc[x] = (genreAcc[x] ?: 0.0) + share
        }
        val genreShares = genreAcc.map { (g, ms) -> GenreShare(g, ms.roundToLong()) }
            .sortedWith(compareByDescending<GenreShare> { it.ms }.thenBy { it.genre })

        val knownSkip = data.filter { it.skipped != null }
        val skipRate = if (knownSkip.isEmpty()) null
        else knownSkip.count { it.skipped == true }.toDouble() / knownSkip.size

        val sortedDays = dates.sorted()
        var best = 0
        var current = 0
        var previous: LocalDate? = null
        for (d in sortedDays) {
            val p = previous
            current = if (p != null && p.plusDays(1) == d) current + 1 else 1
            best = max(best, current)
            previous = d
        }

        return Statistics(
            totalMs = totalMs,
            countedPlays = counted,
            entries = data.size,
            uniqueArtists = data.map { it.artist }.toSet().size,
            uniqueTracks = data.map { it.artist to it.track }.toSet().size,
            uniqueAlbums = data.mapNotNull { p ->
                p.album?.takeIf { it.isNotBlank() }?.let { p.artist to it }
            }.toSet().size,
            skipRate = skipRate,
            activeDays = dates.size,
            avgMsPerActiveDay = if (dates.isEmpty()) 0L else totalMs / dates.size,
            longestStreakDays = best,
            firstPlayMillis = data.minOfOrNull { it.playedAtMillis },
            lastPlayMillis = data.maxOfOrNull { it.playedAtMillis },
            topArtists = artistItems.take(topN),
            topTracks = topTracks,
            topAlbums = topAlbums,
            msByHour = hour.toList(),
            msByWeekday = weekday.toList(),
            msByMonth = byMonth.toList().sortedBy { it.first },
            msByYear = byYear.toList().sortedBy { it.first },
            genres = genreShares,
            genreCoverage = if (totalMs > 0) withGenreMs.toDouble() / totalMs else 0.0,
            peakHour = if (totalMs > 0) hour.indices.maxByOrNull { hour[it] } else null,
            peakWeekday = if (totalMs > 0) weekday.indices.maxByOrNull { weekday[it] } else null
        )
    }
}
