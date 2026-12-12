package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class WlanAktionsIndexTest {
    @Test fun kompakteTruppenauswahlErhaeltAlteKartenentwuerfeOhneKonkreteBewegungslisten() {
        val bereich = SpielEventArbeitsbereich(events = listOf(SpielEvent("bewegung",
            SpielEventInhalt.Kartenentwurf("krieg:Einheit bewegen", ausgewaehlteTruppen = listOf("e-0", "e-9")))))
        val erlaubt = WlanAktionsIndex(emptyList(), hatTruppenAuswahl = true).validieren(bereich, 1)
        assertFalse(erlaubt.events.single().ungueltig)
        assertEquals(listOf("e-0", "e-9"), (erlaubt.events.single().inhalt as SpielEventInhalt.Kartenentwurf).ausgewaehlteTruppen)
        val entfernt = WlanAktionsIndex(emptyList()).validieren(erlaubt, 2)
        assertTrue(entfernt.events.single().ungueltig)
        assertEquals(erlaubt.events.single().inhalt, entfernt.events.single().inhalt)
    }

    private val spieler = SpielerId("p0")

    @Test fun grosseAktionslisteValidiertAlleEntwuerfeWieDieBisherigeSuche() {
        val aktionen = List(10000) { index ->
            SpielAktion.AnleiheFreiwilligZurueckkaufen(spieler, AnleiheId("a$index"), Geld.mark(index + 1L))
        } + KartenHexagon(radius = 32).felder().map { feld ->
            SpielAktion.AnlageErrichten(spieler, feld, FeldAnlage.Geschaeftsbank)
        }
        val arbeitsbereich = SpielEventArbeitsbereich(aktivesEventId = "0", events = List(64) { index ->
            val inhalt = when {
                index < 40 -> SpielEventInhalt.Aktionsentwurf("Rückkauf", mapOf("aktion" to
                    if (index % 5 == 0) "nicht mehr erlaubt:$index" else aktionen[9999 - index].toString()))
                index < 60 -> SpielEventInhalt.Kartenentwurf(
                    if (index % 2 == 0) "bau:Geschäftsbank" else "bau:Hauptbahnhof")
                index == 60 -> SpielEventInhalt.Phase(7, "Epizug")
                index == 61 -> SpielEventInhalt.Datenseite(EventDatenseite.SCHULDEN)
                index == 62 -> SpielEventInhalt.Handelsentwurf(menge = 999)
                else -> SpielEventInhalt.Anleiheentwurf(nennwertCent = "123456789")
            }
            SpielEvent("$index", inhalt, basisRevision = if (index % 2 == 0) 4 else null)
        })
        fun referenz(): SpielEventArbeitsbereich = SpielEventReducer.neuValidieren(arbeitsbereich, 100) { event ->
            when (val inhalt = event.inhalt) {
                is SpielEventInhalt.Aktionsentwurf -> aktionen.any { it.toString() == inhalt.felder["aktion"] }
                is SpielEventInhalt.Kartenentwurf -> aktionen.any { it.kartenAuswahlSchluessel() == inhalt.werkzeug }
                else -> true
            }
        }
        val index = WlanAktionsIndex(aktionen)
        var erwartet = arbeitsbereich
        val direkt = measureNanoTime { erwartet = referenz() }
        var ergebnis = arbeitsbereich
        val kalt = measureNanoTime { ergebnis = index.validieren(arbeitsbereich, 100) }
        assertEquals(erwartet, ergebnis)
        val warm = measureNanoTime { ergebnis = index.validieren(arbeitsbereich, 100) }
        assertEquals(erwartet, ergebnis)
        assertEquals(64, ergebnis.events.size)
        assertEquals("0", ergebnis.aktivesEventId)
        assertEquals(18, ergebnis.events.count { it.ungueltig })
        assertEquals(4L, ergebnis.events[0].basisRevision)
        assertEquals(100L, ergebnis.events[1].basisRevision)
        assertEquals(999, (ergebnis.events[62].inhalt as SpielEventInhalt.Handelsentwurf).menge)
        assertSame(aktionen[9999], index.aktion(aktionen[9999].toString()))
        println("WLAN_AKTIONS_LASTTEST aktionen=${aktionen.size} events=64 index_kalt_ms=${kalt / 1e6} suche_ms=${direkt / 1e6} index_warm_ms=${warm / 1e6}")
    }

    @Test fun neueHostListeEntziehtUndErteiltErlaubnisOhneLokaleEingabenZuVerlieren() {
        val aktion = SpielAktion.AnleiheFreiwilligZurueckkaufen(spieler, AnleiheId("a1"), Geld.mark(3))
        val geaendert = aktion.copy(preis = Geld.mark(4))
        val feld = KartenHexagon(radius = 1).felder().first()
        val bau = SpielAktion.AnlageErrichten(spieler, feld, FeldAnlage.Geschaeftsbank)
        val bereich = SpielEventArbeitsbereich("aktion", listOf(
            SpielEvent("aktion", SpielEventInhalt.Aktionsentwurf("Rückkauf", mapOf("aktion" to aktion.toString())), basisRevision = 1),
            SpielEvent("karte", SpielEventInhalt.Kartenentwurf("bau:Geschäftsbank", ersterOrt = "lokaler Ort")),
            SpielEvent("handel", SpielEventInhalt.Handelsentwurf(menge = 1234)),
        ))
        val erlaubt = WlanAktionsIndex(listOf(aktion, bau)).validieren(bereich, 1)
        assertTrue(erlaubt.events.none { it.ungueltig })
        val neuerIndex = WlanAktionsIndex(listOf(geaendert))
        val entzogen = neuerIndex.validieren(erlaubt, 2)
        assertEquals(listOf(true, true, false), entzogen.events.map { it.ungueltig })
        assertNull(neuerIndex.aktion(aktion.toString()))
        assertSame(geaendert, neuerIndex.aktion(geaendert.toString()))
        assertEquals(erlaubt.events.map { it.inhalt }, entzogen.events.map { it.inhalt })
        assertEquals("aktion", entzogen.aktivesEventId)
        assertEquals(erlaubt, WlanAktionsIndex(listOf(aktion, bau)).validieren(entzogen, 3))
    }

    @Test fun fehlendeSchluesselUndDoppelteAktionenBleibenEindeutig() {
        val erste = SpielAktion.AnleiheEmittieren(spieler, Geld.mark(1), 200, 5)
        val index = WlanAktionsIndex(listOf(erste, erste.copy()))
        assertSame(erste, index.aktion(erste.toString()))
        assertNull(index.aktion(null))
        assertNull(index.aktion(""))
        assertFalse(index.enthaeltKartenWerkzeug(""))
        val ergebnis = index.validieren(SpielEventArbeitsbereich(events = listOf(
            SpielEvent("leer", SpielEventInhalt.Aktionsentwurf("ohne Aktion")),
        )), 7)
        assertTrue(ergebnis.events.single().ungueltig)
    }
}
