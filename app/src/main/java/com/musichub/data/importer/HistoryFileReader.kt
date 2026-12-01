package com.musichub.data.importer

import java.io.BufferedInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class HistoryFile(val name: String, val text: String)

/**
 * Legge ciò che l'utente seleziona: un .zip dell'export di Spotify (da cui estrae solo i file
 * della cronologia di ascolto) oppure uno o più .json scelti direttamente.
 */
object HistoryFileReader {

    fun read(name: String, input: InputStream): List<HistoryFile> {
        val stream: InputStream = if (input.markSupported()) input else BufferedInputStream(input)
        stream.mark(4)
        val b0 = stream.read()
        val b1 = stream.read()
        stream.reset()
        return if (b0 == 0x50 && b1 == 0x4B) {
            readZip(stream)
        } else {
            listOf(HistoryFile(name, String(stream.readBytes(), Charsets.UTF_8)))
        }
    }

    fun readZip(input: InputStream): List<HistoryFile> {
        val out = ArrayList<HistoryFile>()
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && isHistoryFileName(entry.name)) {
                    out.add(HistoryFile(entry.name, String(zip.readBytes(), Charsets.UTF_8)))
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return out
    }

    /** Solo la cronologia audio: esclude podcast e video. */
    fun isHistoryFileName(path: String): Boolean {
        val n = path.substringAfterLast('/').substringAfterLast('\\').lowercase()
        if (!n.endsWith(".json")) return false
        if (n.contains("podcast") || n.contains("video")) return false
        return n.contains("streaminghistory") || n.contains("streaming_history")
    }
}
