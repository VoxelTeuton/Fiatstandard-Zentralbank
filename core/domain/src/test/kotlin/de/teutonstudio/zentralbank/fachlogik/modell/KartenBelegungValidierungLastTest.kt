package de.teutonstudio.zentralbank.fachlogik.modell

import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class KartenBelegungValidierungLastTest {
    @Test fun vieleGleicheSchienenWerdenBeiBelegungskopienGeprueft() {
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val positionen = land.map { it.position }.toSet()
        val schienen = land.flatMap { it.position.kanten() }.distinct()
            .filter { angrenzendeFelder(it).all { feld -> feld in positionen } }.take(1000).map(::KantenBelegung)
        val karte = Spielkarte(id = "belegung", name = "Belegung", hexagon = hexagon, gelaendefelder = land,
            belegung = KartenBelegung(kanten = schienen))
        val dauer = measureNanoTime {
            repeat(300) { i ->
                val neu = karte.copy(belegung = karte.belegung.copy(kanten = schienen.filterIndexed { index, _ -> index != i }))
                assertEquals(999, neu.belegung.kanten.size)
                assertSame(karte.schienenKantenFuerPruefung, neu.schienenKantenFuerPruefung)
                assertFalse(schienen[i].position in neu.belegung.kantenNachPosition)
            }
        }
        assertEquals(1000, karte.belegung.kanten.size)
        println("BELEGUNG_SCHIENEN land=6144 schienen=1000 kopien=300 dauer_ms=${dauer / 1e6}")
    }
    private fun pruefeOhneIndex(karte: Spielkarte, kante: KartenKante): Result<Unit> = runCatching {
        require(angrenzendeFelder(kante.anfang).any(karte::enthaeltFeld) &&
            angrenzendeFelder(kante.ende).any(karte::enthaeltFeld)) {
            "Kantenbelegung liegt außerhalb der Karte: $kante."
        }
        val nachbarn = angrenzendeFelder(kante)
        fun landanschluss(ecke: KartenEcke) = benachbarteEcken(ecke).any { ziel ->
            angrenzendeFelder(KartenKante.zwischen(ecke, ziel)).all { it in karte.landNachPosition }
        }
        val bruecke = nachbarn.size == 2 && nachbarn.all { karte.enthaeltFeld(it) && it !in karte.landNachPosition } &&
            landanschluss(kante.anfang) && landanschluss(kante.ende)
        require(bruecke || nachbarn.size == 2 && nachbarn.all(karte::enthaeltFeld) && nachbarn.any { it in karte.landNachPosition }) {
            "Eine Handelslinie braucht eine Landkante, eine Küstenkante oder eine Brücke zwischen zwei Ufern: $kante."
        }
        require(!karte.istSpezialfeldInnenkante(kante)) {
            "Eine zur Teichmitte führende Kante darf nicht bebaut werden: $kante."
        }
    }

    @Test fun randWasserSpezialfeldUndUngueltigeKantenBehaltenIhreFehler() {
        val hexagon = KartenHexagon(radius = 4)
        val alle = hexagon.felder()
        val kanten = KartenHexagon(radius = 5).felder().flatMap { it.kanten() }.distinct() + listOf(
            KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(100, 100)),
            KartenKante.zwischen(KartenEcke(0, 1), KartenEcke(2, 1)))
        val voll = Spielkarte(id = "vergleich", name = "Vergleich", hexagon = hexagon,
            gelaendefelder = alle.map { GelaendeFeld(it, GelaendeTyp.EBENE) })
        val varianten = listOf(voll, voll.copy(gelaendefelder = voll.gelaendefelder.filterIndexed { i, _ -> i % 3 != 0 }),
            voll.copy(gelaendefelder = emptyList()),
            voll.copy(spezialfelder = listOf(Spezialfeld(SpezialfeldTyp.TEICH, KartenEcke(0, 0)))))
        for (karte in varianten) for (kante in kanten) {
            val erwartet = pruefeOhneIndex(karte, kante)
            val gebaut = runCatching { karte.copy(belegung = KartenBelegung(kanten = listOf(KantenBelegung(kante)))); Unit }
            assertEquals("$kante", erwartet.isSuccess, gebaut.isSuccess)
            assertEquals(erwartet.exceptionOrNull()?.javaClass, gebaut.exceptionOrNull()?.javaClass)
            assertEquals(erwartet.exceptionOrNull()?.message, gebaut.exceptionOrNull()?.message)
        }
    }

    @Test fun geaendertesGelaendeBekommtEinenEigenenNichtVeraenderbarenIndex() {
        val hexagon = KartenHexagon(radius = 4)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val karte = Spielkarte(id = "wechsel", name = "Wechsel", hexagon = hexagon, gelaendefelder = land)
        val index = requireNotNull(karte.schienenKantenFuerPruefung)
        assertTrue(index.isNotEmpty())
        assertTrue(runCatching { (index as MutableSet).clear() }.exceptionOrNull() is UnsupportedOperationException)
        val kante = index.first()
        val neu = karte.copy(gelaendefelder = emptyList())
        assertFalse(kante in requireNotNull(neu.schienenKantenFuerPruefung))
        assertTrue(kante in index)
        assertEquals(index, karte.copy(name = "Metadaten").schienenKantenFuerPruefung)
        val fehler = runCatching { neu.copy(belegung = KartenBelegung(kanten = listOf(KantenBelegung(kante)))) }.exceptionOrNull()
        assertTrue(fehler?.message.orEmpty().contains("Landkante"))
    }

    @Test fun extremeUnbenutzteFelderErzwingenKeineVollstaendigeGeometrieerzeugung() {
        val kante = KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(2, 0))
        val land = (angrenzendeFelder(kante) + KartenFeld(1500000000, -750000000, DreieckHaelfte.UNTEN))
            .map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val karte = Spielkarte(id = "extrem", name = "Extrem", hexagon = KartenHexagon(radius = Int.MAX_VALUE),
            gelaendefelder = land)
        assertNull(karte.schienenKantenFuerPruefung)
        assertTrue(pruefeOhneIndex(karte, kante).isSuccess)
        assertEquals(listOf(KantenBelegung(kante)), karte.copy(belegung = KartenBelegung(kanten = listOf(KantenBelegung(kante)))).belegung.kanten)
        val extrem = KartenKante.zwischen(KartenEcke(Int.MAX_VALUE - 2, 0), KartenEcke(Int.MAX_VALUE, 0))
        val erwartet = pruefeOhneIndex(karte, extrem)
        val bekommen = runCatching { karte.copy(belegung = KartenBelegung(kanten = listOf(KantenBelegung(extrem)))) }
        assertEquals(erwartet.isSuccess, bekommen.isSuccess)
        assertEquals(erwartet.exceptionOrNull()?.javaClass, bekommen.exceptionOrNull()?.javaClass)
        assertEquals(erwartet.exceptionOrNull()?.message, bekommen.exceptionOrNull()?.message)
    }

}
