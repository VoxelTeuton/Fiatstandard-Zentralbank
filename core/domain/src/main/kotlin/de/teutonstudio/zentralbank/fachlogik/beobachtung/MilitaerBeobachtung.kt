package de.teutonstudio.zentralbank.fachlogik.beobachtung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.Serializable

/** Zusätzliche öffentliche Kartendaten. Die Geometrie bleibt beim Client. */
@Serializable
data class MilitaerBeobachtung(
    val farben: Map<SpielerId, SpielerFarbe>,
    val schienen: List<SchienenAnbindung>,
    val anlagen: List<AnlagenKontrolle>,
    val inaktiveSeewege: Set<String>,
    val landschlachten: List<Landschlacht>,
)

@Serializable
data class SchienenAnbindung(
    val kante: KartenKante,
    val spieler: List<SpielerId>,
    val blockiertFuer: List<SpielerId>,
)

@Serializable
data class AnlagenKontrolle(val feld: KartenFeld, val spieler: List<SpielerId>)
