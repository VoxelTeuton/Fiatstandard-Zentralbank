package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class KiDebugAktion(val schluessel: String, val aktion: SpielAktion)
internal data class KiDebugDaten(
    val beobachtung: SpielBeobachtung?,
    val aktionen: List<KiDebugAktion>,
    val stapel: List<AktionsMenueEintrag>,
)

internal suspend fun kiDebugDaten(zustand: SpielZustand): KiDebugDaten = withContext(Dispatchers.Default) {
    val spieler = zustand.aktiverSpieler ?: return@withContext KiDebugDaten(null, emptyList(), emptyList())
    val beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, spieler)
    ensureActive()
    val aktionen = AktionsAuswertung.erlaubteAktionenOhneTruppenbewegungen(zustand, spieler).aktionen.map {
        ensureActive()
        KiDebugAktion(AktionsAuswertung.aktionsSchluessel(it), it)
    }
    ensureActive()
    KiDebugDaten(beobachtung, aktionen, if (zustand.ergebnis == null)
        AktionsMenueAuswertung.eintraege(zustand, AktionsMenueBereich.TRUPPEN) else emptyList())
}

internal suspend fun kiDebugBewegungen(zustand: SpielZustand, ids: Set<String>): List<KiDebugAktion> =
    withContext(Dispatchers.Default) {
        val spieler = zustand.aktiverSpieler ?: return@withContext emptyList()
        if (zustand.ergebnis != null || spieler in zustand.ausgeschiedeneSpieler) return@withContext emptyList()
        AktionsMenueAuswertung.legaleBewegungen(zustand, spieler, ids, abbruchPruefen = { ensureActive() }).map { aktion ->
            ensureActive()
            KiDebugAktion(AktionsAuswertung.aktionsSchluessel(aktion), aktion)
        }
    }
