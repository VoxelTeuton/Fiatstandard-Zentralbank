package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.enthaelt
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlin.math.hypot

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

internal data class PlanungsRasterMeshes(
    val felder: GelaendeMeshDaten,
    val kanten: GelaendeMeshDaten,
    val ecken: GelaendeMeshDaten,
)

internal fun SpielbrettGeometrie.planungsRaster(abbruchPruefen: () -> Unit): PlanungsRasterMeshes {
    val feldMesh = PlanungsMesh()
    val kantenMesh = PlanungsMesh()
    val eckMesh = PlanungsMesh()
    val kanten = mutableSetOf<KartenKante>()
    val ecken = mutableSetOf<KartenEcke>()
    dreiecke.forEach { dreieck ->
        abbruchPruefen()
        feldMesh.fuegeHinzu(dreieck.planungsFlaeche())
        val feld = dreieck.position.zuKartenFeld()
        feld.kanten().forEach { kante ->
            if (kanten.add(kante)) kantenMesh.fuegeHinzu(planungsKante(kante))
        }
        feld.ecken().forEach { ecke ->
            if (ecken.add(ecke)) eckMesh.fuegeHinzu(planungsEcke(ecke))
        }
    }
    return PlanungsRasterMeshes(feldMesh.baue(), kantenMesh.baue(), eckMesh.baue())
}

internal fun SpielbrettGeometrie.planungsAuswahl(ort: KartenOrt): GelaendeMeshDaten =
    PlanungsMesh(PLANUNGS_RASTER_HOEHE + 0.002f).apply {
        fuegeHinzu(when (ort) {
            is KartenOrt.Feld -> dreieck(ort.position.zu3DPosition()).planungsFlaeche()
            is KartenOrt.Kante -> planungsKante(ort.position)
            is KartenOrt.Ecke -> planungsEcke(ort.position)
        })
    }.baue()

private fun GrundDreieck.planungsFlaeche(): List<BrettPunkt> =
    ecken.map { ecke -> mittelpunkt.zwischen(ecke, 0.65f) }

private fun SpielbrettGeometrie.planungsKante(kante: KartenKante): List<BrettPunkt> {
    val a = requireNotNull(punkt(kante.anfang))
    val b = requireNotNull(punkt(kante.ende))
    val start = a.zwischen(b, 0.16f)
    val ende = b.zwischen(a, 0.16f)
    val breite = KANTEN_HALBBREITE / hypot(b.x - a.x, b.z - a.z)
    val x = (b.z - a.z) * breite
    val z = (a.x - b.x) * breite
    return listOf(
        BrettPunkt(start.x + x, start.z + z), BrettPunkt(ende.x + x, ende.z + z),
        BrettPunkt(ende.x - x, ende.z - z), BrettPunkt(start.x - x, start.z - z),
    )
}

private fun SpielbrettGeometrie.planungsEcke(ecke: KartenEcke): List<BrettPunkt> {
    val (x, z) = requireNotNull(punkt(ecke))
    return listOf(
        BrettPunkt(x - ECK_RADIUS, z), BrettPunkt(x, z + ECK_RADIUS),
        BrettPunkt(x + ECK_RADIUS, z), BrettPunkt(x, z - ECK_RADIUS),
    )
}

private fun BrettPunkt.zwischen(anderer: BrettPunkt, anteil: Float): BrettPunkt =
    BrettPunkt(x + (anderer.x - x) * anteil, z + (anderer.z - z) * anteil)

private class PlanungsMesh(private val hoehe: Float = PLANUNGS_RASTER_HOEHE) {
    private val ecken = mutableListOf<GelaendeMeshEcke>()
    private val indizes = mutableListOf<Int>()
    private val oben = GelaendeMeshVektor(0f, 1f, 0f)

    fun fuegeHinzu(punkte: List<BrettPunkt>) {
        val basis = ecken.size
        punkte.forEach { punkt -> ecken += GelaendeMeshEcke(GelaendeMeshVektor(punkt.x, hoehe, punkt.z), oben) }
        val (a, b, c) = punkte
        val nachOben = (b.z - a.z) * (c.x - a.x) > (b.x - a.x) * (c.z - a.z)
        for (index in 1 until punkte.lastIndex) {
            indizes += basis
            indizes += basis + if (nachOben) index else index + 1
            indizes += basis + if (nachOben) index + 1 else index
        }
    }

    fun baue(): GelaendeMeshDaten = GelaendeMeshDaten(ecken, indizes)
}
