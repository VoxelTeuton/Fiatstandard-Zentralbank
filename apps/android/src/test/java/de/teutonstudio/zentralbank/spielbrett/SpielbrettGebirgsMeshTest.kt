package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class SpielbrettGebirgsMeshTest {
    private val geometrie = berechneSpielbrettGeometrie(KartenHexagon(radius = 2))
    private val gebirge = DreieckTyp(
        name = "Gebirge",
        farbe = Color.Gray,
        relief = DreieckRelief.GEBIRGE,
    )

    @Test
    fun `Gipfel sind unterschiedlich hoch und bleiben beim Verbinden oder Trennen am selben Ort`() {
        val felder = geometrie.dreiecke.map { DreieckAuflage(it.position, gebirge) }
        val gipfel = felder.map { feld ->
            val berg = requireNotNull(erstelleGebirgsMesh(geometrie, listOf(feld)))
            val spitze = (berg.schnee ?: berg.fels).ecken.maxBy { it.position.y }.position
            assertEquals(feld.position, geometrie.treffer(BrettPunkt(spitze.x, spitze.z))?.position)
            assertEquals(spitze.y > OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE + .75f, berg.schnee != null)
            spitze
        }
        assertTrue(gipfel.maxOf { it.y } - gipfel.minOf { it.y } > .5f)
        val kette = requireNotNull(erstelleGebirgsMesh(geometrie, felder.reversed()))
        val ecken = kette.fels.ecken + requireNotNull(kette.schnee).ecken + requireNotNull(kette.schiefer).ecken
        for (flaeche in ecken.chunked(3)) {
            val senkrecht = flaeche.map { BrettPunkt(it.position.x, it.position.z) }.distinct().size == 2
            assertTrue(flaeche.all { if (senkrecht) it.normale.y == 0f else it.normale.y > 0f })
        }
        assertTrue(ecken.map { it.position }.containsAll(gipfel))
    }

    @Test
    fun `Nur an der Ecke benachbarte Berge treffen sich in einem gemeinsamen Sattel`() {
        val ecke = KartenEcke(0, 0)
        val ring = angrenzendeFelder(ecke).map { geometrie.dreieck(it.zu3DPosition()) }
        val erster = ring.first()
        for (zweiter in ring.drop(1)) {
            val felder = listOf(erster, zweiter).map { DreieckAuflage(it.position, gebirge) }
            val mesh = requireNotNull(erstelleGebirgsMesh(geometrie, felder))
            val amPunkt = mesh.amUrsprung()
            if (gemeinsamerEckenAnzahl(erster, zweiter) == 2) {
                assertTrue(amPunkt.isEmpty())
                continue
            }
            assertTrue(amPunkt.size >= 4)
            assertEquals(1, amPunkt.distinct().size)
            val umgekehrt = requireNotNull(erstelleGebirgsMesh(geometrie, felder.reversed()))
            assertEquals(amPunkt, umgekehrt.amUrsprung())
            // Keine Flanke darf einen Streifen über das dazwischenliegende Flachland schlagen.
            for (teil in listOfNotNull(mesh.fels, mesh.schiefer, mesh.schnee)) {
                for (dreieck in teil.ecken.chunked(3)) {
                    val mitte = dreieck.map { BrettPunkt(it.position.x, it.position.z) }.reduce { a, b -> a + b } * (1f / 3)
                    assertTrue(geometrie.treffer(mitte)?.position in felder.map { it.position })
                }
            }
        }
    }

    @Test
    fun `Bebauung oder ein an der Ecke endendes Gleis unterbricht den Eckgrat`() {
        val ecke = KartenEcke(0, 0)
        val ring = angrenzendeFelder(ecke).map { DreieckAuflage(it.zu3DPosition(), gebirge) }
        val gleis = KartenKante.zwischen(ecke, KartenEcke(2, 0))
        val frei = requireNotNull(erstelleGebirgsMesh(geometrie, ring))
        assertTrue(frei.amUrsprung().isNotEmpty())
        val bebaut = requireNotNull(erstelleGebirgsMesh(geometrie, ring, belegteEcken = setOf(ecke)))
        val schienen = requireNotNull(erstelleGebirgsMesh(geometrie, ring, setOf(gleis)))
        assertTrue(bebaut.amUrsprung().isEmpty())
        assertTrue(schienen.amUrsprung().isEmpty())
        assertTrue(requireNotNull(erstelleGebirgsMesh(geometrie, ring.take(1))).amUrsprung().isEmpty())
    }

    private fun GebirgsMesh.amUrsprung() = (fels.ecken + schiefer?.ecken.orEmpty()).map { it.position }
        .filter { it.x == 0f && it.z == 0f && it.y > GLEIS_OBERKANTE }

    @Test
    fun `der gemeinsame Sattel laesst einer Schiene Platz`() {
        val erstes = geometrie.dreiecke.first()
        val zweites = geometrie.dreiecke.first { kandidat ->
            kandidat !== erstes && gemeinsamerEckenAnzahl(erstes, kandidat) == 2
        }
        val felder = listOf(erstes, zweites).map { DreieckAuflage(it.position, gebirge) }
        val kante = ermittleGebirgsBinnenkanten(felder.map { it.position })
        val a = requireNotNull(geometrie.punkt(kante.single().anfang))
        val b = requireNotNull(geometrie.punkt(kante.single().ende))
        val mitte = (a + b) * .5f
        val mesh = requireNotNull(erstelleGebirgsMesh(geometrie, felder))
        val sattel = (mesh.fels.ecken + mesh.schiefer?.ecken.orEmpty()).map { it.position }.filter {
            kotlin.math.abs(it.x - mitte.x) < .0001f && kotlin.math.abs(it.z - mitte.z) < .0001f
        }
        assertTrue(sattel.size >= 4)
        assertTrue(sattel.all { it.y == sattel.first().y && it.y > GLEIS_OBERKANTE })
        val mitGleis = requireNotNull(erstelleGebirgsMesh(geometrie, felder, kante))
        assertTrue(mitGleis.fels.ecken.all { (p) ->
            quadratischerAbstandZuStrecke(BrettPunkt(p.x, p.z), a, b) > GLEIS_HALBBREITE * GLEIS_HALBBREITE
        })
    }

    @Test
    fun `gemeinsame Kante zweier Gebirgsfelder wird als Binnenkante erkannt`() {
        val erstes = geometrie.dreiecke.first()
        val zweites = geometrie.dreiecke.first { kandidat ->
            kandidat !== erstes && gemeinsamerEckenAnzahl(erstes, kandidat) == 2
        }

        val binnenkanten = ermittleGebirgsBinnenkanten(
            listOf(erstes.position, zweites.position),
        )

        assertEquals(
            erstes.position.zuKartenFeld().kanten()
                .intersect(zweites.position.zuKartenFeld().kanten().toSet()),
            binnenkanten,
        )
    }

    @Test
    fun `flaches Gelaende erzeugt kein Gebirgsmesh`() {
        val flach = DreieckTyp("Ebene", Color.Green)

        assertNull(
            erstelleGebirgsMesh(
                geometrie,
                listOf(DreieckAuflage(geometrie.dreiecke.first().position, flach)),
            ),
        )
    }

    private fun gemeinsamerEckenAnzahl(a: GrundDreieck, b: GrundDreieck): Int =
        a.ecken.count { ersteEcke ->
            b.ecken.any { zweiteEcke ->
                kotlin.math.abs(ersteEcke.x - zweiteEcke.x) < 0.0001f &&
                    kotlin.math.abs(ersteEcke.z - zweiteEcke.z) < 0.0001f
            }
        }
}
