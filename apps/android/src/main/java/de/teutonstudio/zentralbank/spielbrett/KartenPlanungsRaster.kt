package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.enthaelt
import de.teutonstudio.zentralbank.fachlogik.modell.kanten

internal const val PLANUNGS_RASTER_HOEHE = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE + 0.04f
private const val ECK_RADIUS = 0.27f
private const val KANTEN_HALBBREITE = 0.14f

private fun DreieckTreffer.zuPlanungsOrt(): KartenOrt {
    val feld = position.zuKartenFeld()
    return when {
        abstandZurNaechstenEcke <= ECK_RADIUS + 0.06f -> KartenOrt.Ecke(feld.ecken()[naechsteEcke])
        abstandZurNaechstenKante <= KANTEN_HALBBREITE + 0.05f -> KartenOrt.Kante(feld.kanten()[naechsteKante])
        else -> KartenOrt.Feld(feld)
    }
}

internal fun SpielbrettGeometrie.planungsOrt(punkt: BrettPunkt, hexagon: KartenHexagon): KartenOrt? =
    when (val ort = unbegrenzterTreffer(punkt)?.zuPlanungsOrt()) {
        is KartenOrt.Feld -> ort.takeIf { hexagon.enthaelt(it.position) }
        is KartenOrt.Kante -> ort.takeIf { angrenzendeFelder(it.position).any(hexagon::enthaelt) }
        is KartenOrt.Ecke -> ort.takeIf { angrenzendeFelder(it.position).any(hexagon::enthaelt) }
        null -> null
    }
