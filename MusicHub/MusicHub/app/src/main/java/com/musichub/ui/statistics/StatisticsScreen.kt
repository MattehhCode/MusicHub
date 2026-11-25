package com.musichub.ui.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musichub.domain.statistics.RankedItem
import com.musichub.domain.statistics.Statistics
import com.musichub.domain.statistics.StatsRange
import com.musichub.ui.BarChart
import com.musichub.ui.RankedList
import com.musichub.ui.SectionTitle
import com.musichub.ui.StatLine
import com.musichub.ui.formatDate
import com.musichub.ui.formatDuration
import com.musichub.ui.formatMinutes
import com.musichub.ui.formatNumber
import com.musichub.ui.formatPercent
import com.musichub.ui.home.LibraryViewModel
import com.musichub.ui.sparseLabels

private val WEEKDAYS = listOf("Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom")
private val WEEKDAYS_LONG = listOf("lunedì", "martedì", "mercoledì", "giovedì", "venerdì", "sabato", "domenica")

@Composable
fun StatisticsScreen(library: LibraryViewModel, modifier: Modifier = Modifier) {
    val stats by library.stats.collectAsStateWithLifecycle()
    val range by library.range.collectAsStateWithLifecycle()
    val genreState by library.genreState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(range == StatsRange.ALL, { library.setRange(StatsRange.ALL) }, { Text("Sempre") })
                FilterChip(range == StatsRange.LAST_365_DAYS, { library.setRange(StatsRange.LAST_365_DAYS) }, { Text("Ultimo anno") })
                FilterChip(range == StatsRange.LAST_30_DAYS, { library.setRange(StatsRange.LAST_30_DAYS) }, { Text("30 giorni") })
            }
        }

        val s = stats
        if (s == null || s.entries == 0) {
            item {
                Text(
                    if (s == null) "Calcolo in corso…"
                    else "Nessun ascolto nel periodo selezionato. Importa la cronologia dalla Home.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            return@LazyColumn
        }

        item { Overview(s) }

        item { SectionTitle("Artisti più ascoltati") }
        item { RankedList(s.topArtists) }

        item { SectionTitle("Brani più ascoltati") }
        item { RankedList(s.topTracks, showPlays = true) }

        if (s.topAlbums.isNotEmpty()) {
            item { SectionTitle("Album più ascoltati") }
            item { RankedList(s.topAlbums) }
        }

        item { SectionTitle("Genere musicale") }
        item { GenreSection(library, s) }

        item { SectionTitle("Ora del giorno") }
        item {
            BarChart(s.msByHour, sparseLabels((0..23).map { it.toString() }, 3))
            s.peakHour?.let { Text("Picco alle ${it}:00", style = MaterialTheme.typography.bodySmall) }
        }

        item { SectionTitle("Giorno della settimana") }
        item {
            BarChart(s.msByWeekday, WEEKDAYS)
            s.peakWeekday?.let { Text("Giorno preferito: ${WEEKDAYS_LONG[it]}", style = MaterialTheme.typography.bodySmall) }
        }

        if (s.msByMonth.size > 1) {
            item { SectionTitle("Mese per mese") }
            item {
                val months = s.msByMonth.takeLast(24)
                BarChart(
                    months.map { it.second },
                    sparseLabels(months.map { it.first.takeLast(2) }, if (months.size > 12) 3 else 1)
                )
                Text(
                    "${months.first().first} → ${months.last().first}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (s.msByYear.size > 1) {
            item { SectionTitle("Anno per anno") }
            item {
                RankedList(s.msByYear.map { (year, ms) -> RankedItem(year.toString(), null, ms, 0) })
            }
        }
    }
}

@Composable
private fun Overview(s: Statistics) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            StatLine("Tempo totale", "${formatDuration(s.totalMs)} (${formatMinutes(s.totalMs)})")
            StatLine("Ascolti (almeno 30 s)", formatNumber(s.countedPlays))
            StatLine("Artisti diversi", formatNumber(s.uniqueArtists))
            StatLine("Brani diversi", formatNumber(s.uniqueTracks))
            StatLine("Album diversi", formatNumber(s.uniqueAlbums))
            StatLine("Giorni con ascolti", formatNumber(s.activeDays))
            StatLine("Media nei giorni attivi", formatDuration(s.avgMsPerActiveDay))
            StatLine("Serie di giorni consecutivi", "${s.longestStreakDays} giorni")
            s.skipRate?.let { StatLine("Brani saltati", formatPercent(it)) }
            s.firstPlayMillis?.let { StatLine("Primo ascolto", formatDate(it)) }
            s.lastPlayMillis?.let { StatLine("Ultimo ascolto", formatDate(it)) }
        }
    }
}

@Composable
private fun GenreSection(library: LibraryViewModel, s: Statistics) {
    val genreState by library.genreState.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (genreState.running) {
            val progress = if (genreState.total > 0) genreState.done.toFloat() / genreState.total else 0f
            Text("Scarico i generi: ${genreState.done}/${genreState.total} (circa 1 artista al secondo)")
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = library::cancelGenres) { Text("Interrompi") }
        } else {
            Button(onClick = library::fetchGenres) {
                Text(if (s.genres.isEmpty()) "Scarica i generi degli artisti" else "Aggiorna i generi mancanti")
            }
        }
        genreState.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

        if (s.genres.isNotEmpty()) {
            Text(
                "Generi noti per il ${formatPercent(s.genreCoverage)} del tempo ascoltato. " +
                    "Il tempo di ogni artista è diviso tra i suoi generi.",
                style = MaterialTheme.typography.bodySmall
            )
            RankedList(s.genres.take(15).map { RankedItem(it.genre, null, it.ms, 0) })
        } else {
            Text(
                "L'export di Spotify non contiene i generi: vengono cercati su MusicBrainz (gratuito).",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
