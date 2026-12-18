package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class KuesteTest {
    private val brett = berechneSpielbrettGeometrie(KartenHexagon(radius = 2))
    private fun land(p: DreieckPosition, typ: GelaendeTyp = GelaendeTyp.EBENE) =
        DreieckAuflage(p, GelaendeDarstellung.getValue(typ))

    @Test fun nurOffeneLandkantenBekommenStrand() {
        val a = brett.dreiecke.first()
        val b = brett.dreiecke.first { it.ecken.intersect(a.ecken.toSet()).size == 2 }
        val wasser = erstelleWasserMeshes(brett, listOf(land(a.position), land(b.position)))
        val kueste = requireNotNull(wasser.kueste)
        assertNotNull(kueste.sand)
        assertNull(kueste.felsen)
        assertTrue(kueste.brandung.all { it.fels == 0f })
        // Vier Außenkanten mit je sechs Segmenten zu je zwei Dreiecken.
        assertEquals(4 * 6 * 6, kueste.indizes.size)
        assertTrue(kueste.indizes.all { it in 0 until kueste.brandung.size * 2 })
        assertNull(erstelleWasserMeshes(brett, emptyList()).kueste)
        assertNull(erstelleWasserMeshes(brett, listOf(land(a.position).copy(ebene = AuflagenEbene.SPEZIAL))).kueste)
    }

    @Test fun brandungUmGebirgeLaeuftNachAussenUndSchliesstAnDenEcken() {
        val feld = brett.dreiecke.first()
        val kueste = requireNotNull(erstelleWasserMeshes(brett, listOf(land(feld.position, GelaendeTyp.GEBIRGE))).kueste)
        assertNull(kueste.sand)
        assertNotNull(kueste.felsen)
        val paare = kueste.brandung.groupingBy { it }.eachCount()
        assertEquals(3, paare.values.count { it == 2 })
        for ((ufer, see, fels) in kueste.brandung) {
            assertEquals(1f, fels, .001f)
            val a = ufer - feld.mittelpunkt
            val b = see - ufer
            assertTrue(a.x * b.x + a.z * b.z > 0f)
        }
    }

    @Test fun binnenmeerErhaeltKeinenMeeresstrand() {
        val see = angrenzendeFelder(KartenEcke(0, 0)).map { it.zu3DPosition() }.toSet()
        val alle = brett.dreiecke.map { land(it.position) }
        val insel = erstelleWasserMeshes(brett, alle).kueste!!
        val mitSee = erstelleWasserMeshes(brett, alle.filterNot { it.position in see })
        assertNotNull(mitSee.binnen)
        assertEquals(insel.brandung, mitSee.kueste!!.brandung)
    }

    @Test fun gebaeudekantenEndenAmWasser() {
        val ecke = KartenEcke(0, 0)
        val hafen = EckObjektAuflage(ecke, SpielObjektTyp("Hafen", androidx.compose.ui.graphics.Color.Blue, SpielObjektForm.HAFEN))
        val feld = angrenzendeFelder(ecke).first().zu3DPosition()
        assertNull(brett.gebaeudekanten(emptySet(), setOf(feld), listOf(hafen), null))
        val rand = brett.gebaeudekanten(setOf(feld), setOf(feld), listOf(hafen), null)!!
        assertEquals(18, rand.indizes.size)
        assertTrue(rand.ecken.all { it.position.y in AUFLAGEN_HOEHE..OBJEKT_BASIS_HOEHE })
    }
}
