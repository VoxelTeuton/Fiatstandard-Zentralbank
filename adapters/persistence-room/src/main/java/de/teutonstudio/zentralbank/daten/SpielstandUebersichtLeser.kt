package de.teutonstudio.zentralbank.daten

import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.daten.raumdatenbank.entitaet.SpielstandEntitaet
import de.teutonstudio.zentralbank.daten.zuordnung.zuGespeichertemSpiel
import java.security.MessageDigest

/** Pro Flow-Sammler sequenziell verwendet. Hält keine JSON- oder Ereignislisten fest. */
internal class SpielstandUebersichtLeser(
    private val laden: suspend (Long) -> SpielstandEntitaet?,
    private val auswerten: (SpielstandEntitaet) -> SpielstandUebersicht = { it.zuSichereUebersicht() },
) {
    private data class Eintrag(val inhalt: ByteArray, val uebersicht: SpielstandUebersicht)
    private val cache = mutableMapOf<Long, Eintrag>()
    private val digest = MessageDigest.getInstance("SHA-256")
    private val puffer = ByteArray(8192)
    private var belegt = 0

    suspend fun lesen(ids: List<Long>): List<SpielstandUebersicht> {
        if (ids.size <= 1) {
            // Bei einem einzelnen Archiv verursacht die zusätzliche Prüfsumme
            // für dessen Änderungen nur Arbeit, ohne andere Archive einzusparen.
            cache.clear()
            return ids.mapNotNull { id -> laden(id)?.let(auswerten) }
        }
        cache.keys.retainAll(ids.toHashSet())
        return ids.mapNotNull { id -> uebersicht(id) }.sortedBy { it.id }
    }

    private suspend fun uebersicht(id: Long): SpielstandUebersicht? {
        val daten = laden(id) ?: run { cache.remove(id); return null }
        val inhalt = pruefsumme(daten)
        val vorher = cache[id]
        if (vorher != null && vorher.inhalt.contentEquals(inhalt)) return vorher.uebersicht
        return auswerten(daten).also { cache[id] = Eintrag(inhalt, it) }
    }

    private fun pruefsumme(daten: SpielstandEntitaet): ByteArray {
        digest.reset()
        belegt = 0
        zahl(daten.spielId)
        zahl(daten.formatVersion.toLong())
        text(daten.startzustandJson)
        text(daten.ereignisseJson)
        text(daten.arbeitsbereicheJson)
        text(daten.planungJson)
        if (belegt > 0) digest.update(puffer, 0, belegt)
        return digest.digest()
    }

    private fun zahl(wert: Long) {
        for (verschiebung in 56 downTo 0 step 8) byte((wert ushr verschiebung).toInt())
    }

    private fun text(wert: String) {
        // Feldlängen trennen z.B. ["ab", "c"] von ["a", "bc"]. UTF-16-Codeeinheiten
        // erhalten exakt dieselbe Identität wie String.equals, auch bei Sonderzeichen.
        zahl(wert.length.toLong())
        wert.forEach { zeichen -> byte(zeichen.code ushr 8); byte(zeichen.code) }
    }

    private fun byte(wert: Int) {
        puffer[belegt++] = wert.toByte()
        if (belegt == puffer.size) {
            digest.update(puffer)
            belegt = 0
        }
    }
}

internal fun SpielstandEntitaet.zuSichereUebersicht(): SpielstandUebersicht {
    val gespeichert = runCatching { zuGespeichertemSpiel() }
        .getOrElse { fehler ->
            return SpielstandUebersicht(
                id = spielId,
                spielerNamen = emptyList(),
                runde = 0,
                ladeFehler = fehler.kompakteLadeFehlerMeldung(),
            )
        }
    return runCatching { gespeichert.zuUebersicht() }
        .getOrElse { fehler ->
            SpielstandUebersicht(
                id = gespeichert.id,
                spielerNamen = gespeichert.startzustand.spieler.map { it.name },
                runde = gespeichert.startzustand.rundenzähler,
                ladeFehler = fehler.kompakteLadeFehlerMeldung(),
            )
        }
}

private fun Throwable.kompakteLadeFehlerMeldung(): String =
    message?.takeIf { it.isNotBlank() }
        ?: this::class.simpleName
        ?: "Spielstand kann mit dem aktuellen Regelwerk nicht rekonstruiert werden."

