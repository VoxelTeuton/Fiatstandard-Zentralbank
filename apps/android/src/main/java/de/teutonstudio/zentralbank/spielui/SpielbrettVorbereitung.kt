package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.KartenBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.spielbrett.GeschaeftsbankBestand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerFarbe
import de.teutonstudio.zentralbank.spielbrett.Spielbrett3DModell
import de.teutonstudio.zentralbank.spielbrett.zu3DModell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal suspend fun bereiteSpielbrettModellVor(
    karte: KartenBeobachtung,
    spieler: List<SpielerId>,
    vorherigesModell: Spielbrett3DModell? = null,
    festeBankBestaende: Map<KartenFeld, GeschaeftsbankBestand>? = null,
    spielerFarben: Map<SpielerId, SpielerFarbe> = emptyMap(),
): Spielbrett3DModell =
    withContext(Dispatchers.Default) {
        ensureActive()
        val modell = karte.zu3DModell(spielerReihenfolge = spieler, vorherigesModell = vorherigesModell,
            festeBankBestaende = festeBankBestaende, spielerFarben = spielerFarben)
        ensureActive()
        modell
    }

internal suspend fun bereiteKartenAktionenVor(
    aktionen: List<SpielAktion>,
    sichtbar: (SpielInteraktion) -> Boolean,
): SpielKartenAktionsIndex = withContext(Dispatchers.Default) {
    val katalog = buildList {
        aktionen.forEach { aktion ->
            ensureActive()
            val interaktion = SpielInteraktionsKatalog.zuordnen(aktion)
            if (sichtbar(interaktion)) add(interaktion)
        }
    }
    val index = SpielKartenAktionsIndex(katalog)
    ensureActive()
    index
}
