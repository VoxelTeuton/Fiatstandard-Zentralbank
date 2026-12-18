package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class SpielbrettKartenHoverTest {
    private val brett = berechneSpielbrettGeometrie(KartenHexagon(radius = 2))
    private val typ = DreieckTyp("Ebene", Color.Green)
    private val landHoehe = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE

    private class Kamera(val massstab: Float = 100f, winkel: Double = 0.0, val versatz: Float = 0f) {
        private val c = cos(winkel).toFloat()
        private val s = sin(winkel).toFloat()
        fun bild(p: GelaendeMeshVektor) = Offset(500f + (p.x - versatz) * massstab,
            500f + (p.z * c - p.y * s) * massstab)
        fun strahl(p: Offset) = KartenHoverStrahl(
            GelaendeMeshVektor((p.x - 500f) / massstab + versatz, 10f,
                ((p.y - 500f) / massstab + 10f * s) / c), GelaendeMeshVektor(0f, -c, -s))
    }

    private fun hover(geometrie: KartenHoverGeometrie, punkt: BrettPunkt, hoehe: Float = landHoehe,
                      kamera: Kamera = Kamera(), dichte: Float = 1f): KartenHoverBild? {
        val zeiger = kamera.bild(GelaendeMeshVektor(punkt.x, hoehe, punkt.z))
        return geometrie.treffer(kamera.strahl(zeiger), zeiger, dichte, kamera::bild)
    }

    @Test
    fun `Ecken haben Vorrang vor Kanten und Flaechen bei beiden Dreieckausrichtungen`() {
        for (ausrichtung in DreieckAusrichtung.entries) {
            val feld = brett.dreiecke.first { it.position.ausrichtung == ausrichtung }
            val geometrie = KartenHoverGeometrie(brett, listOf(DreieckAuflage(feld.position, typ)))
            for (index in 0..2) {
                val a = feld.ecken[index]
                val b = feld.ecken[(index + 1) % 3]
                fun innen(p: BrettPunkt) = BrettPunkt(p.x * .99f + feld.mittelpunkt.x * .01f,
                    p.z * .99f + feld.mittelpunkt.z * .01f)
                assertEquals(KartenOrt.Ecke(feld.position.zuKartenFeld().ecken()[index]), hover(geometrie, innen(a))?.ort)
                assertEquals(KartenOrt.Kante(feld.position.zuKartenFeld().kanten()[index]),
                    hover(geometrie, innen(BrettPunkt((a.x + b.x) / 2, (a.z + b.z) / 2)))?.ort)
            }
            val bild = requireNotNull(hover(geometrie, feld.mittelpunkt))
            assertEquals(KartenOrt.Feld(feld.position.zuKartenFeld()), bild.ort)
            assertEquals("Deckfläche und sechs Bevel-Dreiecke", 7, bild.flaechen.size)
        }
    }

    @Test
    fun `Trefferradien bleiben ueber Zoom und Pixeldichte in dp gleich`() {
        val feld = brett.dreiecke.first()
        val geometrie = KartenHoverGeometrie(brett, listOf(DreieckAuflage(feld.position, typ)))
        val ecke = feld.ecken.first()
        val richtung = Offset(feld.mittelpunkt.x - ecke.x, feld.mittelpunkt.z - ecke.z)
        val einheit = richtung / richtung.getDistance()
        for (zoom in listOf(70f, 160f)) for (dichte in listOf(1f, 2f)) {
            val kamera = Kamera(zoom * dichte)
            fun punkt(dp: Float) = BrettPunkt(ecke.x + einheit.x * dp / zoom,
                ecke.z + einheit.y * dp / zoom)
            assertTrue(hover(geometrie, punkt(11f), kamera = kamera, dichte = dichte)?.ort is KartenOrt.Ecke)
            assertFalse(hover(geometrie, punkt(13f), kamera = kamera, dichte = dichte)?.ort is KartenOrt.Ecke)
            val a = feld.ecken[0]
            val b = feld.ecken[1]
            val mitte = Offset((a.x + b.x) / 2, (a.z + b.z) / 2)
            val innen = Offset(feld.mittelpunkt.x, feld.mittelpunkt.z) - mitte
            val norm = innen / innen.getDistance()
            fun kantenPunkt(dp: Float) = BrettPunkt(mitte.x + norm.x * dp / zoom, mitte.y + norm.y * dp / zoom)
            assertTrue(hover(geometrie, kantenPunkt(7f), kamera = kamera, dichte = dichte)?.ort is KartenOrt.Kante)
            assertTrue(hover(geometrie, kantenPunkt(9f), kamera = kamera, dichte = dichte)?.ort is KartenOrt.Feld)
        }
    }

    @Test
    fun `gemeinsame Kante bleibt beim Wechsel der Feldseite identisch`() {
        val erstes = brett.dreiecke.first()
        val zweites = brett.dreiecke.first { kandidat ->
            kandidat != erstes && kandidat.position.zuKartenFeld().kanten().any { it in erstes.position.zuKartenFeld().kanten() }
        }
        val kante = erstes.position.zuKartenFeld().kanten().first { it in zweites.position.zuKartenFeld().kanten() }
        val a = requireNotNull(brett.punkt(kante.anfang))
        val b = requireNotNull(brett.punkt(kante.ende))
        val mitte = BrettPunkt((a.x + b.x) / 2, (a.z + b.z) / 2)
        val geometrie = KartenHoverGeometrie(brett, listOf(erstes, zweites).map { DreieckAuflage(it.position, typ) })
        for (feld in listOf(erstes, zweites)) {
            val p = BrettPunkt(mitte.x * .98f + feld.mittelpunkt.x * .02f, mitte.z * .98f + feld.mittelpunkt.z * .02f)
            assertEquals(KartenOrt.Kante(kante), hover(geometrie, p)?.ort)
        }
    }

    @Test
    fun `schraege Strahlen treffen Land und Wasser auf ihrer jeweiligen Hoehe`() {
        val land = brett.dreiecke.first()
        val wasser = brett.dreiecke.last()
        val geometrie = KartenHoverGeometrie(brett, listOf(DreieckAuflage(land.position, typ)))
        for (winkel in listOf(.35, .9, 1.15)) {
            val kamera = Kamera(winkel = winkel)
            assertEquals(KartenOrt.Feld(land.position.zuKartenFeld()), hover(geometrie, land.mittelpunkt, kamera = kamera)?.ort)
            val tipp = requireNotNull(hover(geometrie, wasser.mittelpunkt, WASSER_DREIECK_HOEHE, kamera))
            assertEquals(KartenOrt.Feld(wasser.position.zuKartenFeld()), tipp.ort)
            assertEquals(WASSER_DREIECK_HOEHE, tipp.hoehe, .001f)
            assertEquals(3, tipp.punkte.size)
        }
    }

    @Test
    fun `ausserhalb des Bretts sowie parallele und abgewandte Strahlen haben kein Ziel`() {
        val geometrie = KartenHoverGeometrie(brett, emptyList())
        assertNull(hover(geometrie, BrettPunkt(100f, 100f)))
        for (richtung in listOf(GelaendeMeshVektor(1f, 0f, 0f), GelaendeMeshVektor(0f, 1f, 0f))) {
            assertNull(geometrie.treffer(KartenHoverStrahl(GelaendeMeshVektor(0f, 10f, 0f), richtung),
                Offset(500f, 500f), 1f, Kamera()::bild))
        }
        assertNull(hover(KartenHoverGeometrie(brett, emptyList(), wasserSichtbar = false), brett.dreiecke.first().mittelpunkt))
    }

    @Test
    fun `Kartenrand ist bis zur Aussenkante treffbar und endet unmittelbar dahinter`() {
        val kantenAnzahl = brett.dreiecke.flatMap { it.position.zuKartenFeld().kanten() }.groupingBy { it }.eachCount()
        val rand = kantenAnzahl.entries.first { it.value == 1 }.key
        val feld = brett.dreiecke.first { rand in it.position.zuKartenFeld().kanten() }
        val geometrie = KartenHoverGeometrie(brett, listOf(DreieckAuflage(feld.position, typ)))
        val a = requireNotNull(brett.punkt(rand.anfang))
        val b = requireNotNull(brett.punkt(rand.ende))
        val mitte = BrettPunkt((a.x + b.x) / 2, (a.z + b.z) / 2)
        assertEquals(KartenOrt.Ecke(rand.anfang), hover(geometrie, a)?.ort)
        assertEquals(KartenOrt.Kante(rand), hover(geometrie, mitte)?.ort)
        val aussen = BrettPunkt(mitte.x + (mitte.x - feld.mittelpunkt.x) * .02f,
            mitte.z + (mitte.z - feld.mittelpunkt.z) * .02f)
        assertNull(hover(geometrie, aussen))
    }

    @Test
    fun `Kamera und Kartenwechsel aktualisieren Hover bei ruhendem Zeiger`() {
        val feld = brett.dreiecke.first()
        val geometrie = KartenHoverGeometrie(brett, listOf(DreieckAuflage(feld.position, typ)))
        val projektion = KartenHoverProjektion(geometrie, 1f)
        val kamera = Kamera()
        val zeiger = kamera.bild(GelaendeMeshVektor(feld.mittelpunkt.x, landHoehe, feld.mittelpunkt.z))
        var projektionen = 0
        val projiziere: (GelaendeMeshVektor) -> Offset? = { projektionen++; kamera.bild(it) }
        val bild = projektion.bild(zeiger, kamera.strahl(zeiger), IntSize(1000, 1000), projiziere)
        assertNotNull(bild)
        val anzahl = projektionen
        assertSame(bild, projektion.bild(zeiger, kamera.strahl(zeiger), IntSize(1000, 1000), projiziere))
        assertEquals(anzahl, projektionen)
        val verschoben = Kamera(versatz = 100f)
        assertNull(projektion.bild(zeiger, verschoben.strahl(zeiger), IntSize(1000, 1000), verschoben::bild))
        val neueKarte = KartenHoverProjektion(KartenHoverGeometrie(brett, emptyList(), wasserSichtbar = false), 1f)
        assertNull(neueKarte.bild(zeiger, kamera.strahl(zeiger), IntSize(1000, 1000), kamera::bild))
        assertNull(projektion.bild(null, null, IntSize(1000, 1000), kamera::bild))
    }

    @Test
    fun `nur schwebende Zeiger behalten eine Hoverposition`() {
        val zeiger = KartenHoverZeiger()
        zeiger.aktualisieren(Offset(20f, 30f), schwebend = true)
        assertEquals(Offset(20f, 30f), zeiger.position)
        zeiger.aktualisieren(Offset(25f, 35f), schwebend = false)
        assertNull(zeiger.position)
        zeiger.aktualisieren(Offset(20f, 30f), schwebend = true)
        zeiger.entfernen()
        assertNull(zeiger.position)
    }
}
