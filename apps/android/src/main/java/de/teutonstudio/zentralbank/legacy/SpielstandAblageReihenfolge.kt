package de.teutonstudio.zentralbank.datenbank

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Vollständige neuere Snapshots ersetzen wartende automatische Zwischenstände.
 * Verbindliche Aufträge warten weiter auf ihren Schreibvorgang oder eine bereits
 * geschriebene neuere Revision desselben Spiels. */
internal class SpielstandAblageReihenfolge {
    private val sperre = Mutex()
    private val neuesteVorbereitung = ConcurrentHashMap<Long, Long>()
    private val letzteAenderung = mutableMapOf<Long, Long>()

    fun vormerken(spielId: Long, nummer: Long) {
        neuesteVorbereitung.merge(spielId, nummer) { vorher, neu -> maxOf(vorher, neu) }
    }

    suspend fun ausfuehren(
        spielId: Long,
        nummer: Long,
        zwischenstand: Boolean = false,
        aenderung: suspend () -> Unit,
    ): Boolean = sperre.withLock {
        if (nummer < (letzteAenderung[spielId] ?: Long.MIN_VALUE) ||
            zwischenstand && nummer < (neuesteVorbereitung[spielId] ?: Long.MIN_VALUE)) {
            return@withLock false
        }
        aenderung()
        letzteAenderung[spielId] = nummer
        true
    }
}
