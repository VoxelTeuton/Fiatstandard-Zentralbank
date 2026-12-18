package de.teutonstudio.zentralbank.fachlogik.modell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KartenTopologieTest {
    @Test
    fun gemeinsameEckeHatAusAllenNachbarfeldernDieselbeKennung() {
        val feld = KartenFeld(-2, 3, DreieckHaelfte.OBEN)
        val ecke = feld.ecken().first()
        val nachbarn = angrenzendeFelder(ecke)

        assertEquals(6, nachbarn.size)
        assertTrue(nachbarn.all { ecke in it.ecken() })
    }

    @Test
    fun gemeinsameKanteHatAufBeidenFeldernDieselbeKennung() {
        val feld = KartenFeld(2, -3, DreieckHaelfte.UNTEN)
        val kante = feld.kanten()[1]
        val nachbarn = angrenzendeFelder(kante)

        assertEquals(2, nachbarn.size)
        assertTrue(nachbarn.all { kante in it.kanten() })
    }

    @Test
    fun kantenSindUnabhaengigVonDerEckenreihenfolge() {
        val a = KartenEcke(-4, 8)
        val b = KartenEcke(-2, 8)

        assertEquals(KartenKante.zwischen(a, b), KartenKante.zwischen(b, a))
    }

    @Test
    fun kantenAbstandFunktioniertAuchMitNegativenKoordinaten() {
        val start = KartenFeld(-4, -5, DreieckHaelfte.UNTEN).ecken().first()
        val eins = benachbarteEcken(start).first()
        val zwei = benachbarteEcken(eins).first { it != start && it !in benachbarteEcken(start) }

        assertEquals(1, kantenAbstand(start, eins, maximal = 2))
        assertEquals(2, kantenAbstand(start, zwei, maximal = 2))
        assertNotEquals(start, zwei)
    }

    @Test
    fun brueckenBrauchenAnBeidenEndenEineGemeinsameLandkante() {
        val west = KartenEcke(0, 0)
        val ost = KartenEcke(2, 0)
        val bruecke = KartenKante.zwischen(west, ost)
        val zufahrt = angrenzendeFelder(KartenKante.zwischen(KartenEcke(-2, 0), west))
        val abfahrt = angrenzendeFelder(KartenKante.zwischen(ost, KartenEcke(4, 0)))
        val getrennt = angrenzendeFelder(ost) - abfahrt.toSet() - angrenzendeFelder(bruecke).toSet()
        assertEquals(2, getrennt.size)
        fun pruefe(land: List<KartenFeld>, erlaubt: Boolean) {
            val karte = Spielkarte(id = "ufer", name = "Ufer", hexagon = KartenHexagon(radius = 3),
                gelaendefelder = land.map { GelaendeFeld(it, GelaendeTyp.EBENE) })
            assertEquals(erlaubt, karte.istSchienenkante(bruecke))
            assertEquals(erlaubt, bruecke in karte.moeglicheSchienenkanten())
            assertEquals(erlaubt, runCatching {
                karte.copy(belegung = KartenBelegung(kanten = listOf(KantenBelegung(bruecke))))
            }.isSuccess)
        }
        pruefe(emptyList(), false)
        pruefe(zufahrt, false)
        pruefe(abfahrt, false)
        pruefe(zufahrt + abfahrt.first(), false)
        pruefe(zufahrt + getrennt, false)
        pruefe(zufahrt + abfahrt, true)
        pruefe(zufahrt + abfahrt + angrenzendeFelder(bruecke).first(), true) // Küstenschiene
    }

    @Test fun kuestenpaareGeltenBeidseitigUndBeginnenNachLandOderBrueckeNeu() {
        val weg = (-5..5 step 2).map { KartenEcke(it + 1, 0) }.zipWithNext { a, b -> KartenKante.zwischen(a, b) }
        fun karte(mitte: Int): Spielkarte {
            val land = weg.flatMapIndexed { index, kante -> angrenzendeFelder(kante).take(if (index == 2) mitte else 1) }.toMutableSet()
            // Bei der Brücke eine Landzufahrt abseits des Pfads an jedem Ende anlegen.
            if (mitte == 0) for (ort in listOf(weg[2].anfang, weg[2].ende)) {
                land += angrenzendeFelder(ort).filter { feld -> weg.none { it in feld.kanten() } }
            }
            return Spielkarte(id = "paar", name = "Paar", hexagon = KartenHexagon(radius = 5),
                gelaendefelder = land.map { GelaendeFeld(it, GelaendeTyp.EBENE) })
        }
        for (mitte in listOf(2, 0)) {
            val k = karte(mitte)
            assertEquals(listOf(true, true, false, true, true), weg.map(k::istKuestenkante))
            assertTrue(weg.all { k.istSchienenkante(it) })
            assertEquals(5, k.copy(belegung = KartenBelegung(kanten = weg.map(::KantenBelegung))).belegung.kanten.size)
        }
        val k = karte(1)
        for (fehlend in 0..2) {
            val paar = weg.take(3) - weg[fehlend]
            assertEquals(false, k.kuestenfolgeErlaubt(weg[fehlend], paar))
            val belegt = k.copy(belegung = KartenBelegung(kanten = paar.map(::KantenBelegung)))
            assertEquals(false, belegt.kuestenfolgeErlaubt(weg[fehlend]))
        }
    }

    @Test
    fun kuerzesterSeewegNutztAusschliesslichWasserWasserKanten() {
        val karte = Spielkarte(
            id = "wasserwege",
            name = "Wasserwege",
            hexagon = KartenHexagon(radius = 3),
            gelaendefelder = emptyList(),
        )
        val direkteKante = karte.wasserKanten().first()

        val weg = requireNotNull(
            karte.kuerzesterWasserweg(direkteKante.anfang, direkteKante.ende),
        )

        assertEquals(listOf(direkteKante), weg)
        assertTrue(weg.all { kante -> kante in karte.wasserKanten() })
    }
    @Test
    fun gespeicherteWasserwegeGeltenNurFuerDieselbeLandgeometrie() {
        val wasser=Spielkarte(id="gleiche-id",name="Wasser",hexagon=KartenHexagon(radius=2))
        val kante=wasser.wasserKanten().first()
        val weg=wasser.kuerzesterWasserweg(kante.anfang,kante.ende)
        assertEquals(listOf(kante),weg)
        val land=wasser.copy(gelaendefelder=wasser.hexagon.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) })
        assertEquals(null,land.kuerzesterWasserweg(kante.anfang,kante.ende))
        assertEquals(weg,wasser.copy(name="Andere Belegung").kuerzesterWasserweg(kante.anfang,kante.ende))
    }

}
