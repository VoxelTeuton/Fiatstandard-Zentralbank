package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class SpielKartenAktionsIndexTest {
    private val spieler = SpielerId("p0")

    @Test fun seewegeAnBeidenHaefenUndWasseroelAufDerKarte() {
        val ost = KartenEcke(4, 0)
        val west = KartenEcke(-4, 0)
        val feld = KartenFeld(2, 0, DreieckHaelfte.UNTEN)
        val route = SpielAktion.SeewegEinrichten(spieler, west, ost, FrachtRichtung.B_NACH_A, "frachter-1")
        val insel = SpielAktion.Offshore.BohrinselBauen(spieler, feld)
        val auftrag = SpielAktion.Offshore.OelauftragSetzen(spieler, feld, ost, "frachter-1")
        val index = SpielKartenAktionsIndex(SpielInteraktionsKatalog.erstellen(listOf(route, insel, auftrag)))
        val vonOsten = index.amOrt(KartenOrt.Ecke(ost)).single()
        assertEquals(index.amOrt(KartenOrt.Ecke(west)).single(), vonOsten)
        assertEquals(route, vonOsten.aktion)
        assertTrue(vonOsten.beschriftung.contains("(-4, 0) ← (4, 0)"))
        assertEquals(vonOsten.beschriftung, planAktionsText(route))
        val aktionen = index.amOrt(KartenOrt.Feld(feld))
        assertEquals(listOf("bau:Bohrinsel", "bau:Ölauftrag einrichten"), aktionen.map { it.aktion.kartenAuswahlSchluessel() })
        assertTrue(aktionen.last().beschriftung.contains("Hafen (4, 0) · frachter-1"))
    }

    @Test fun beideMetzgerrezepteSindAmSelbenFeldEinzelnAuswaehlbar() {
        val feld = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
        val aktionen = listOf(Rohstoff.FLEISCH, Rohstoff.FISCH).map {
            SpielAktion.VerarbeitungAusfuehren(1L, feld, zutat = it)
        }
        val index = SpielKartenAktionsIndex(SpielInteraktionsKatalog.erstellen(aktionen))
        val amFeld = index.amOrt(KartenOrt.Feld(feld))
        assertEquals(aktionen, amFeld.map { it.aktion })
        assertEquals(listOf("Fleisch zu Nahrung", "Fisch zu Nahrung"), amFeld.map { it.beschriftung })
    }

    @Test fun grosseKarteBehaeltAlleOrteUndAktionsalternativenInHostReihenfolge() {
        val felder = KartenHexagon(radius = 32).felder()
        val kanten = felder.flatMap { it.kanten() }.distinct()
        val aktionen = felder.map { SpielAktion.AnlageErrichten(spieler, it, FeldAnlage.Geschaeftsbank) } +
            List(10000) { SpielAktion.KriegsEinheitBewegen(spieler, "einheit:$it", kanten[it % kanten.size]) } +
            listOf(SpielAktion.ZugBeenden, SpielAktion.AnleiheEmittieren(spieler, Geld.mark(1), 200, 3))
        val katalog = SpielInteraktionsKatalog.erstellen(aktionen)
        val index = SpielKartenAktionsIndex(katalog)
        assertEquals(16144, index.nachOrt.values.sumOf { it.size })
        assertEquals(katalog.takeLast(2), index.globaleAktionen)
        assertEquals(katalog.dropLast(2).toSet(), index.nachOrt.values.flatten().toSet())
        felder.forEachIndexed { nummer, feld ->
            assertEquals(listOf(katalog[nummer]), index.amOrt(KartenOrt.Feld(feld)))
        }
        kanten.take(100).forEach { kante ->
            val ort = KartenOrt.Kante(kante)
            assertEquals(katalog.filter { (it.bezug as? SpielInteraktionsBezug.KartenOrt)?.ort == ort }, index.amOrt(ort))
        }
        val kandidaten = listOf(KartenOrt.Feld(felder.first().copy(zeile = -9999, spalte = -9999)), KartenOrt.Kante(kanten.last()))
        val erwartet = kandidaten.firstOrNull { ort -> katalog.any { (it.bezug as? SpielInteraktionsBezug.KartenOrt)?.ort == ort } }
            ?: kandidaten.first()
        val direkt = measureNanoTime { repeat(1000) {
            val treffer = kandidaten.firstOrNull { ort -> katalog.any { (it.bezug as? SpielInteraktionsBezug.KartenOrt)?.ort == ort } }
                ?: kandidaten.first()
            assertEquals(erwartet, treffer)
        } }
        val indiziert = measureNanoTime { repeat(1000) { assertEquals(erwartet, index.trefferauswahl(kandidaten)) } }
        println("KARTEN_AKTIONS_LASTTEST aktionen=${katalog.size} treffer=1000 linear_ms=${direkt / 1e6} index_ms=${indiziert / 1e6}")
    }

    @Test fun feldEckeKantePrioritaetUndLeereAuswahlEntsprechenBisherigemVerhalten() {
        val feld = KartenHexagon(radius = 1).felder().first()
        val ecke = feld.ecken().first()
        val kante = feld.kanten().first()
        val kandidaten = listOf(KartenOrt.Feld(feld), KartenOrt.Ecke(ecke), KartenOrt.Kante(kante))
        val feldAktion = SpielInteraktionsKatalog.zuordnen(SpielAktion.AnlageErrichten(spieler, feld, FeldAnlage.Geschaeftsbank))
        val eckAktion = SpielInteraktionsKatalog.zuordnen(SpielAktion.HauptbahnhofPlatzieren(spieler, ecke))
        val kantenAktion = SpielInteraktionsKatalog.zuordnen(SpielAktion.KriegsEinheitBewegen(spieler, "e1", kante))
        val alt = SpielKartenAktionsIndex(listOf(kantenAktion, eckAktion, feldAktion))
        assertEquals(kandidaten[0], alt.trefferauswahl(kandidaten))
        val neu = SpielKartenAktionsIndex(listOf(kantenAktion, eckAktion))
        assertEquals(kandidaten[1], neu.trefferauswahl(kandidaten))
        assertTrue(neu.amOrt(kandidaten[0]).isEmpty())
        assertEquals(listOf(feldAktion), alt.amOrt(kandidaten[0]))
        val leer = SpielKartenAktionsIndex(emptyList())
        assertEquals(kandidaten[0], leer.trefferauswahl(kandidaten))
        assertNull(leer.trefferauswahl(emptyList()))
        assertTrue(leer.amOrt(null).isEmpty())
    }

    @Test fun interneAktionenSindUnsichtbarUndDoppelteAlternativenBleibenErhalten() {
        val ort = KartenOrt.Feld(KartenHexagon(radius = 1).felder().first())
        val erste = SpielInteraktion(SpielAktion.ZugBeenden, SpielInteraktionsBezug.KartenOrt(ort), "A")
        val intern = erste.copy(bezug = SpielInteraktionsBezug.KeineBenutzerInteraktion)
        val global = erste.copy(bezug = SpielInteraktionsBezug.Spieler(spieler))
        val index = SpielKartenAktionsIndex(listOf(erste, intern, global, erste))
        assertEquals(listOf(erste, erste), index.amOrt(ort))
        assertEquals(listOf(global), index.globaleAktionen)
    }
}
