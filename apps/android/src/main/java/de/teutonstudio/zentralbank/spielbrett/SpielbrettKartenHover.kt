package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlin.math.abs

internal data class KartenHoverStrahl(
    val ursprung: GelaendeMeshVektor,
    val richtung: GelaendeMeshVektor,
)

/** Bereits projizierte Daten: nur die Canvas-Ebene liest den Hover-State. */
internal data class KartenHoverBild(
    val ort: KartenOrt,
    val punkte: List<Offset>,
    val hoehe: Float,
    val flaechen: List<List<Offset>> = emptyList(),
)

internal class KartenHoverZeiger {
    var position: Offset? = null
        private set

    fun aktualisieren(position: Offset, schwebend: Boolean) {
        this.position = position.takeIf { schwebend }
    }

    fun entfernen() { position = null }
}

private data class HoverFeld(
    val dreieck: GrundDreieck,
    val rand: List<GelaendeMeshVektor>,
    val dreiecke: List<List<GelaendeMeshVektor>>,
    val oberflaeche: List<List<GelaendeMeshVektor>>,
) {
    val minimum = GelaendeMeshVektor(dreiecke.minOf { d -> d.minOf { it.x } },
        dreiecke.minOf { d -> d.minOf { it.y } }, dreiecke.minOf { d -> d.minOf { it.z } })
    val maximum = GelaendeMeshVektor(dreiecke.maxOf { d -> d.maxOf { it.x } },
        dreiecke.maxOf { d -> d.maxOf { it.y } }, dreiecke.maxOf { d -> d.maxOf { it.z } })
}

/** Dieselben Höhen, Bevels und Außenkonturen wie die Spielböden, einmal je Karte berechnet. */
internal class KartenHoverGeometrie(
    geometrie: SpielbrettGeometrie,
    auflagen: List<DreieckAuflage>,
    private val wasserSichtbar: Boolean = true,
) {
    private val felder: List<HoverFeld>

    init {
        val land = auflagen.filter { it.ebene == AuflagenEbene.LAND }.map { it.position }.toSet()
        felder = geometrie.dreiecke.mapNotNull { dreieck ->
            if (dreieck.position !in land) {
                if (!wasserSichtbar) return@mapNotNull null
                val wasserEcken = dreieck.ecken.map { GelaendeMeshVektor(it.x, WASSER_DREIECK_HOEHE, it.z) }
                val flaeche = listOf(wasserEcken)
                return@mapNotNull HoverFeld(dreieck, wasserEcken, flaeche, flaeche)
            }
            val hoehe = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE
            val mesh = GelaendeMeshErsteller(
                basisY = OBERFLAECHEN_ABSTAND,
                obenY = hoehe,
                bevelBreite = GELAENDE_BEVEL_BREITE,
                bevelHoehe = GELAENDE_BEVEL_HOEHE,
            ).apply { fuegeDreieckHinzu(dreieck) }.baue()
            val dreiecke = mesh.indizes.chunked(3).map { indizes -> indizes.map { mesh.ecken[it].position } }
            val oberflaeche = mesh.indizes.chunked(3).filter { mesh.ecken[it.first()].normale.y > 0f }
                .map { indizes -> indizes.map { mesh.ecken[it].position } }
            HoverFeld(dreieck, dreieck.ecken.map { GelaendeMeshVektor(it.x, hoehe - GELAENDE_BEVEL_HOEHE, it.z) },
                dreiecke, oberflaeche)
        }
    }

    fun treffer(
        strahl: KartenHoverStrahl,
        zeiger: Offset,
        dichte: Float,
        projiziere: (GelaendeMeshVektor) -> Offset?,
    ): KartenHoverBild? {
        var naechstesFeld: HoverFeld? = null
        var naechsterAbstand = Float.POSITIVE_INFINITY
        for (kandidat in felder) {
            if (!trifftBegrenzung(strahl, kandidat.minimum, kandidat.maximum)) continue
            for (dreieck in kandidat.dreiecke) {
                val abstand = schneideDreieck(strahl, dreieck) ?: continue
                if (abstand < naechsterAbstand) {
                    naechstesFeld = kandidat
                    naechsterAbstand = abstand
                }
            }
        }
        val feld = naechstesFeld ?: return null
        val rand = feld.rand.map { projiziere(it) ?: return null }
        val ecke = rand.indices.minBy { (rand[it] - zeiger).getDistanceSquared() }
        val kartenFeld = feld.dreieck.position.zuKartenFeld()
        if ((rand[ecke] - zeiger).getDistanceSquared() <= 12f * dichte * 12f * dichte) {
            return KartenHoverBild(KartenOrt.Ecke(kartenFeld.ecken()[ecke]), listOf(rand[ecke]), feld.rand[ecke].y)
        }
        val kante = rand.indices.minBy { abstandZuStreckeQuadrat(zeiger, rand[it], rand[(it + 1) % 3]) }
        if (abstandZuStreckeQuadrat(zeiger, rand[kante], rand[(kante + 1) % 3]) <= 8f * dichte * 8f * dichte) {
            return KartenHoverBild(KartenOrt.Kante(kartenFeld.kanten()[kante]),
                listOf(rand[kante], rand[(kante + 1) % 3]), feld.rand[kante].y)
        }
        val flaechen = feld.oberflaeche.map { dreieck -> dreieck.map { projiziere(it) ?: return null } }
        return KartenHoverBild(KartenOrt.Feld(kartenFeld), rand, feld.rand.first().y, flaechen)
    }
}

/** Keine erneute Mesh-Suche bei unverändertem Zeiger, Kamerastrahl und Viewport. */
internal class KartenHoverProjektion(private val geometrie: KartenHoverGeometrie, private val dichte: Float) {
    private data class Abfrage(val zeiger: Offset?, val strahl: KartenHoverStrahl?, val groesse: IntSize)
    private var letzteAbfrage: Abfrage? = null
    private var letztesBild: KartenHoverBild? = null

    fun bild(zeiger: Offset?, strahl: KartenHoverStrahl?, groesse: IntSize,
             projiziere: (GelaendeMeshVektor) -> Offset?): KartenHoverBild? {
        val abfrage = Abfrage(zeiger, strahl, groesse)
        if (letzteAbfrage != abfrage) {
            letztesBild = if (zeiger != null && strahl != null) geometrie.treffer(strahl, zeiger, dichte, projiziere) else null
            letzteAbfrage = abfrage
        }
        return letztesBild
    }
}

private fun abstandZuStreckeQuadrat(p: Offset, a: Offset, b: Offset): Float {
    val delta = b - a
    val laenge = delta.getDistanceSquared()
    if (laenge < 0.000001f) return (p - a).getDistanceSquared()
    val faktor = (((p.x - a.x) * delta.x + (p.y - a.y) * delta.y) / laenge).coerceIn(0f, 1f)
    return (p - (a + delta * faktor)).getDistanceSquared()
}

private fun schneideDreieck(strahl: KartenHoverStrahl, dreieck: List<GelaendeMeshVektor>): Float? {
    val kante1 = dreieck[1] - dreieck[0]
    val kante2 = dreieck[2] - dreieck[0]
    val p = strahl.richtung.kreuz(kante2)
    val det = kante1.punkt(p)
    if (abs(det) < 0.000001f) return null
    val t = strahl.ursprung - dreieck[0]
    val u = t.punkt(p) / det
    if (u < -0.00001f || u > 1.00001f) return null
    val q = t.kreuz(kante1)
    val v = strahl.richtung.punkt(q) / det
    if (v < -0.00001f || u + v > 1.00001f) return null
    return (kante2.punkt(q) / det).takeIf { it >= 0f }
}

private fun trifftBegrenzung(strahl: KartenHoverStrahl, min: GelaendeMeshVektor, max: GelaendeMeshVektor): Boolean {
    var nah = 0f
    var fern = Float.POSITIVE_INFINITY
    for (achse in 0..2) {
        val ursprung = when (achse) { 0 -> strahl.ursprung.x; 1 -> strahl.ursprung.y; else -> strahl.ursprung.z }
        val richtung = when (achse) { 0 -> strahl.richtung.x; 1 -> strahl.richtung.y; else -> strahl.richtung.z }
        val unten = when (achse) { 0 -> min.x; 1 -> min.y; else -> min.z }
        val oben = when (achse) { 0 -> max.x; 1 -> max.y; else -> max.z }
        if (abs(richtung) < 0.000001f) {
            if (ursprung < unten - 0.00001f || ursprung > oben + 0.00001f) return false
            continue
        }
        val a = (unten - ursprung) / richtung
        val b = (oben - ursprung) / richtung
        nah = maxOf(nah, minOf(a, b))
        fern = minOf(fern, maxOf(a, b))
        if (nah > fern + 0.00001f) return false
    }
    return true
}

private operator fun GelaendeMeshVektor.minus(b: GelaendeMeshVektor) = GelaendeMeshVektor(x - b.x, y - b.y, z - b.z)
private fun GelaendeMeshVektor.punkt(b: GelaendeMeshVektor) = x * b.x + y * b.y + z * b.z
private fun GelaendeMeshVektor.kreuz(b: GelaendeMeshVektor) =
    GelaendeMeshVektor(y * b.z - z * b.y, z * b.x - x * b.z, x * b.y - y * b.x)

@Composable
internal fun KartenHoverEbene(bild: State<KartenHoverBild?>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val aktuell = bild.value ?: return@Canvas
        val farbe = Color(0xFFDDFBFF)
        when (aktuell.ort) {
            is KartenOrt.Ecke -> {
                drawCircle(farbe.copy(alpha = 0.18f), 10.dp.toPx(), aktuell.punkte.first(), style = Stroke(6.dp.toPx()))
                drawCircle(farbe.copy(alpha = 0.95f), 10.dp.toPx(), aktuell.punkte.first(), style = Stroke(2.dp.toPx()))
            }
            is KartenOrt.Kante -> {
                drawLine(farbe.copy(alpha = 0.2f), aktuell.punkte[0], aktuell.punkte[1], 7.dp.toPx(), StrokeCap.Round)
                drawLine(farbe.copy(alpha = 0.9f), aktuell.punkte[0], aktuell.punkte[1], 2.dp.toPx(), StrokeCap.Round)
            }
            is KartenOrt.Feld -> {
                val pfad = Path().apply {
                    aktuell.flaechen.forEach { punkte ->
                        moveTo(punkte[0].x, punkte[0].y)
                        punkte.drop(1).forEach { lineTo(it.x, it.y) }
                        close()
                    }
                }
                drawPath(pfad, farbe.copy(alpha = 0.17f))
            }
        }
    }
}
