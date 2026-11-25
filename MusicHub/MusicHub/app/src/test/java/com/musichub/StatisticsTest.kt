package com.musichub

import com.musichub.domain.model.Play
import com.musichub.domain.statistics.StatisticsCalculator
import com.musichub.domain.statistics.StatsRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class StatisticsTest {
    private val utc = ZoneId.of("UTC")
    private val now = at("2024-03-31", "00:00")

    private fun at(date: String, time: String): Long =
        LocalDateTime.parse("${date}T$time").toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun play(
        date: String,
        artist: String,
        track: String,
        ms: Long,
        time: String = "10:00",
        album: String? = null,
        skipped: Boolean? = null
    ) = Play(at(date, time), artist, track, album, ms, skipped)

    private fun compute(
        plays: List<Play>,
        genres: Map<String, List<String>> = emptyMap(),
        range: StatsRange = StatsRange.ALL,
        zone: ZoneId = utc,
        topN: Int = 10
    ) = StatisticsCalculator.compute(plays, genres, range, zone, now, topN)

    @org.junit.Test
    fun emptyInputGivesZeroedStatistics() {
        val s = compute(emptyList())
        assertEquals(0L, s.totalMs)
        assertEquals(0, s.countedPlays)
        assertEquals(0, s.entries)
        assertEquals(0, s.uniqueArtists)
        assertNull(s.skipRate)
        assertNull(s.peakHour)
        assertNull(s.firstPlayMillis)
        assertEquals(0, s.longestStreakDays)
        assertEquals(0L, s.avgMsPerActiveDay)
        assertEquals(0.0, s.genreCoverage, 0.0)
        assertEquals(24, s.msByHour.size)
        assertEquals(7, s.msByWeekday.size)
        assertTrue(s.topArtists.isEmpty())
    }

    @org.junit.Test
    fun totalsAndPlayThreshold() {
        val s = compute(
            listOf(
                play("2024-03-01", "A", "t1", 200_000),
                play("2024-03-01", "A", "t1", 10_000, time = "11:00"), // sotto i 30 s: non è un "ascolto"
                play("2024-03-02", "B", "t2", 100_000)
            )
        )
        assertEquals(310_000L, s.totalMs)
        assertEquals(2, s.countedPlays)
        assertEquals(3, s.entries)
        assertEquals(2, s.uniqueArtists)
        assertEquals(2, s.uniqueTracks)
    }

    @org.junit.Test
    fun exactlyThirtySecondsCounts() {
        val s = compute(listOf(play("2024-03-01", "A", "t", 30_000), play("2024-03-01", "A", "u", 29_999)))
        assertEquals(1, s.countedPlays)
    }

    @org.junit.Test
    fun topArtistsAreRankedByListeningTime() {
        val s = compute(
            listOf(
                play("2024-03-01", "Small", "x", 60_000),
                play("2024-03-01", "Big", "y", 100_000),
                play("2024-03-02", "Big", "z", 100_000),
                play("2024-03-02", "Mid", "w", 150_000)
            )
        )
        assertEquals(listOf("Big", "Mid", "Small"), s.topArtists.map { it.name })
        assertEquals(200_000L, s.topArtists.first().ms)
        assertEquals(2, s.topArtists.first().plays)
    }

    @org.junit.Test
    fun topTracksAreRankedByPlaysThenTime() {
        val s = compute(
            listOf(
                play("2024-03-01", "A", "once-long", 400_000),
                play("2024-03-01", "A", "twice", 60_000, time = "10:00"),
                play("2024-03-02", "A", "twice", 60_000, time = "10:00")
            )
        )
        assertEquals("twice", s.topTracks.first().name)
        assertEquals("A", s.topTracks.first().detail)
        assertEquals(2, s.topTracks.first().plays)
    }

    @org.junit.Test
    fun sameTrackNameByDifferentArtistsIsDistinct() {
        val s = compute(listOf(play("2024-03-01", "A", "Intro", 60_000), play("2024-03-01", "B", "Intro", 60_000)))
        assertEquals(2, s.uniqueTracks)
        assertEquals(2, s.topTracks.size)
    }

    @org.junit.Test
    fun topNLimitsTheRankings() {
        val plays = (1..20).map { play("2024-03-01", "Artist$it", "t$it", 60_000L * it, time = "10:%02d".format(it)) }
        val s = compute(plays, topN = 5)
        assertEquals(5, s.topArtists.size)
        assertEquals("Artist20", s.topArtists.first().name)
    }

    @org.junit.Test
    fun albumsIgnoreMissingAndBlankAlbums() {
        val s = compute(
            listOf(
                play("2024-03-01", "A", "t1", 60_000, album = "Album 1"),
                play("2024-03-01", "A", "t2", 60_000, album = "Album 1", time = "10:05"),
                play("2024-03-01", "A", "t3", 60_000, album = null, time = "10:10"),
                play("2024-03-01", "A", "t4", 60_000, album = "  ", time = "10:15")
            )
        )
        assertEquals(1, s.uniqueAlbums)
        assertEquals(listOf("Album 1"), s.topAlbums.map { it.name })
        assertEquals(120_000L, s.topAlbums.first().ms)
    }

    @org.junit.Test
    fun hourAndWeekdayDistribution() {
        // 2024-03-04 era un lunedì.
        val s = compute(listOf(play("2024-03-04", "A", "t", 60_000, time = "23:30")))
        assertEquals(60_000L, s.msByHour[23])
        assertEquals(60_000L, s.msByWeekday[0])
        assertEquals(23, s.peakHour)
        assertEquals(0, s.peakWeekday)
        assertEquals(60_000L, s.msByHour.sum())
    }

    @org.junit.Test
    fun timeZoneShiftsHourAndDay() {
        // 2024-03-01 23:30 UTC = 2024-03-02 00:30 a Roma (sabato).
        val plays = listOf(play("2024-03-01", "A", "t", 60_000, time = "23:30"))
        val s = compute(plays, zone = ZoneId.of("Europe/Rome"))
        assertEquals(60_000L, s.msByHour[0])
        assertEquals(60_000L, s.msByWeekday[5])
    }

    @org.junit.Test
    fun longestStreakAndActiveDays() {
        val s = compute(
            listOf(
                play("2024-03-01", "A", "t", 60_000),
                play("2024-03-02", "A", "t", 60_000),
                play("2024-03-03", "A", "t", 60_000),
                play("2024-03-05", "A", "t", 60_000),
                play("2024-03-06", "A", "t", 60_000),
                play("2024-03-06", "A", "u", 60_000, time = "12:00") // stesso giorno: non allunga la serie
            )
        )
        assertEquals(5, s.activeDays)
        assertEquals(3, s.longestStreakDays)
        assertEquals(360_000L / 5, s.avgMsPerActiveDay)
    }

    @org.junit.Test
    fun zeroMillisecondEntriesDoNotCountAsActiveDays() {
        val s = compute(listOf(play("2024-03-01", "A", "t", 0), play("2024-03-02", "A", "t", 60_000)))
        assertEquals(1, s.activeDays)
        assertEquals(1, s.longestStreakDays)
    }

    @org.junit.Test
    fun rangeFiltersByRecency() {
        val plays = listOf(
            play("2024-03-21", "Recent", "t", 60_000), // 10 giorni prima di "now"
            play("2024-02-20", "Older", "t", 60_000), // 40 giorni prima
            play("2022-01-01", "Ancient", "t", 60_000)
        )
        assertEquals(listOf("Recent"), compute(plays, range = StatsRange.LAST_30_DAYS).topArtists.map { it.name })
        assertEquals(2, compute(plays, range = StatsRange.LAST_365_DAYS).uniqueArtists)
        assertEquals(3, compute(plays, range = StatsRange.ALL).uniqueArtists)
    }

    @org.junit.Test
    fun genreTimeIsSplitEquallyAndCoverageIsReported() {
        val plays = listOf(
            play("2024-03-01", "A", "t", 100_000),
            play("2024-03-01", "B", "t", 100_000, time = "11:00")
        )
        val s = compute(plays, genres = mapOf("A" to listOf("rock", "pop")))
        assertEquals(listOf("pop", "rock"), s.genres.map { it.genre }) // pari merito: ordine alfabetico
        assertEquals(50_000L, s.genres.first().ms)
        assertEquals(50_000L, s.genres.last().ms)
        assertEquals(0.5, s.genreCoverage, 1e-9)
    }

    @org.junit.Test
    fun genresWithBlankOrDuplicateEntriesAreCleaned() {
        val s = compute(
            listOf(play("2024-03-01", "A", "t", 90_000)),
            genres = mapOf("A" to listOf("rock", "rock", " "))
        )
        assertEquals(1, s.genres.size)
        assertEquals(90_000L, s.genres.first().ms)
    }

    @org.junit.Test
    fun artistWithEmptyGenreListHasNoCoverage() {
        val s = compute(listOf(play("2024-03-01", "A", "t", 90_000)), genres = mapOf("A" to emptyList()))
        assertTrue(s.genres.isEmpty())
        assertEquals(0.0, s.genreCoverage, 0.0)
    }

    @org.junit.Test
    fun skipRateUsesOnlyKnownFlags() {
        val s = compute(
            listOf(
                play("2024-03-01", "A", "a", 10_000, skipped = true),
                play("2024-03-01", "A", "b", 200_000, skipped = false, time = "10:10"),
                play("2024-03-01", "A", "c", 200_000, skipped = null, time = "10:20")
            )
        )
        assertEquals(0.5, s.skipRate!!, 1e-9)
    }

    @org.junit.Test
    fun skipRateIsNullWhenNoFlagIsKnown() {
        assertNull(compute(listOf(play("2024-03-01", "A", "a", 10_000))).skipRate)
    }

    @org.junit.Test
    fun monthsAreChronologicalAndYearsAggregate() {
        val s = compute(
            listOf(
                play("2024-03-10", "A", "t", 60_000),
                play("2023-12-05", "A", "t", 120_000),
                play("2024-01-15", "A", "t", 30_000)
            )
        )
        assertEquals(listOf("2023-12", "2024-01", "2024-03"), s.msByMonth.map { it.first })
        assertEquals(listOf(2023 to 120_000L, 2024 to 90_000L), s.msByYear)
    }

    @org.junit.Test
    fun firstAndLastPlay() {
        val s = compute(listOf(play("2024-03-10", "A", "t", 1), play("2023-12-05", "A", "t", 1)))
        assertEquals(at("2023-12-05", "10:00"), s.firstPlayMillis)
        assertEquals(at("2024-03-10", "10:00"), s.lastPlayMillis)
        assertNotNull(s.lastPlayMillis)
    }
}
