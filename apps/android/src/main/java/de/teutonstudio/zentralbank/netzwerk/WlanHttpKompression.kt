package de.teutonstudio.zentralbank.netzwerk

import java.net.HttpURLConnection
import java.util.zip.GZIPInputStream

/** Nur ausdrücklich angebotene Gzip-Antworten aushandeln; q=0 schließt sie aus. */
internal fun erlaubtWlanGzip(acceptEncoding: String): Boolean {
    val angebote = acceptEncoding.split(',').map { it.split(';').map(String::trim) }
        .filter { it.first().equals("gzip", ignoreCase = true) }
    return angebote.isNotEmpty() && angebote.all { teile ->
        val qualitaet = teile.drop(1).firstOrNull { it.substringBefore('=').trim().equals("q", true) }
        qualitaet == null || (qualitaet.substringAfter('=', "").trim().toDoubleOrNull()
            ?.let { it > 0.0 && it <= 1.0 } == true)
    }
}

/** Explizites Accept-Encoding deaktiviert Androids automatische Dekompression. */
internal fun HttpURLConnection.leseWlanAntwort(status: Int): String {
    val strom = (if (status in 200..299) inputStream else errorStream) ?: return ""
    return strom.use {
        val dekodiert = if (getHeaderField("Content-Encoding")?.trim().equals("gzip", true)) {
            GZIPInputStream(it.buffered())
        } else it
        dekodiert.bufferedReader(Charsets.UTF_8).use { leser -> leser.readText() }
    }
}
