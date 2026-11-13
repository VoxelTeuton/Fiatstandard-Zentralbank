package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.Spielkarte
import de.teutonstudio.zentralbank.fachlogik.modell.kuerzesterWasserweg

@Composable
internal fun rememberHervorgehobeneSeewegRoute(karte: Spielkarte, id: String?): Set<KartenKante> {
    val seeweg = remember(karte.belegung.seewege, id) {
        id?.let { gesucht -> karte.belegung.seewege.firstOrNull { it.id == gesucht } }
    }
    // Wasserwege hängen nur von Geometrie und Endpunkten ab, nicht von Besitzern oder Truppen.
    return remember(karte.hexagon, karte.gelaendefelder, seeweg?.hafenA, seeweg?.hafenB) {
        seeweg?.let { karte.kuerzesterWasserweg(it.hafenA, it.hafenB) }.orEmpty().toSet()
    }
}
