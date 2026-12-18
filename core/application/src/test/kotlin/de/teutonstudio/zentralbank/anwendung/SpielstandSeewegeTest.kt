package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.FlottenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.fachlogik.planung.Zugposten
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class SpielstandSeewegeTest {
    private val anna = SpielerId("Anna")
    private val west = KartenEcke(-2, 0)
    private val ost = KartenEcke(6, 0)
    private val schiff = Frachter("frachter-1", anna, west)
    private val route = SeewegBelegung(schiff.id, west, ost, anna, FrachtRichtung.BEIDE)
    private val einrichten = SpielEreignis.SeewegEingerichtet(schiff.id, anna, west, ost, FrachtRichtung.BEIDE)

    private fun start(umweg: Boolean = false): SpielZustand {
        val hexagon = KartenHexagon(radius = 6)
        val seen = listOf(KartenEcke(0, 0), KartenEcke(4, 0))
        val kanal = if (!umweg) emptyList() else listOf(KartenEcke(-1, -2), KartenEcke(0, -4),
            KartenEcke(2, -4), KartenEcke(4, -4), KartenEcke(5, -2))
        val wasser = (seen + kanal).flatMap(::angrenzendeFelder).toSet()
        val hbf = KartenEcke(-4, 0)
        val karte = Spielkarte(id = "alt", name = "Zwei Seen", hexagon = hexagon, gitterringe = true,
            gelaendefelder = hexagon.felder().filterNot(wasser::contains).map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(ecken = listOf(
                EckBelegung(hbf, EckGebaeudeTyp.HAUPTBAHNHOF, anna), EckBelegung(west, EckGebaeudeTyp.HAFEN, anna),
                EckBelegung(ost, EckGebaeudeTyp.HAFEN, anna)),
                kanten = listOf(KantenBelegung(KartenKante.zwischen(hbf, west)))))
        return SpielZustand(regelprofilId = Regelprofil.MK3_ID,
            spieler = listOf(Spieler(anna, "Anna", geldkonto = Geld.mark(100))),
            karte = karte, flotte = listOf(schiff), naechsteSeewegNummer = 2L,
            marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(10)), rundenzähler = 1,
            einzelzug = true, zugStatus = ZugStatus(1L, anna, ZugPhase.Zug))
    }

    private fun pruefeFrei(s: SpielZustand) {
        val karte = requireNotNull(s.karte)
        assertFalse(karte.historischeWasserwege)
        assertTrue(karte.belegung.seewege.isEmpty())
        assertEquals(listOf(schiff), FlottenAuswertung.freieFrachter(s, anna))
        assertEquals(2L, s.naechsteSeewegNummer)
        assertTrue(SpielRegelwerk.wendeAn(s, einrichten).isFailure)
    }

    @Test fun alteMomentaufnahmeWirdSchonBeimEinlesenReparierbar() {
        val basis = start()
        val karte = requireNotNull(basis.karte)
        val alt = karte.copy(historischeWasserwege = true, belegung = karte.belegung.copy(seewege = listOf(route)))
        val json = Json.encodeToString(GespeichertesSpiel.serializer(), GespeichertesSpiel(7, basis.copy(karte = alt)))
            .replace(",\"historischeWasserwege\":true", "")
        assertFalse(json.contains("historischeWasserwege"))
        val geladen = Json.decodeFromString(GespeichertesSpiel.serializer(), json)
        pruefeFrei(geladen.aktuellerZustand())
        pruefeFrei(geladen.sitzung().zustand)
    }

    @Test fun alteBuchungWirdNurEinmalUmgestelltUndBleibtWiederholbar() {
        val alt = GespeichertesSpiel(12, start(), listOf(einrichten))
        val neu = alt.fuerAktuelleRegeln()
        assertEquals(neu, neu.fuerAktuelleRegeln())
        assertEquals(listOf(einrichten, SpielEreignis.SeewegeAktualisiert), neu.ereignisse)
        pruefeFrei(neu.sitzung().zustand)
        assertEquals(neu.aktuellerZustand(), alt.historie().schluss)
        val gespeichert = neu.sitzung().alsGespeichertesSpiel(12)
        val erneut = Json.decodeFromString(GespeichertesSpiel.serializer(),
            Json.encodeToString(GespeichertesSpiel.serializer(), gespeichert))
        assertEquals(neu.ereignisse, erneut.ereignisse)
        pruefeFrei(erneut.sitzung().zustand)
    }

    @Test fun abgewickelterZugBehaeltSeineUebrigenBuchungen() {
        val basis = start().copy(zugStatus = ZugStatus(1L, anna, ZugPhase.Zug, ProzugStatus(begonnen = true)))
        val posten = listOf(Zugposten(null, einrichten),
            Zugposten(null, SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to 2))))
        val alt = GespeichertesSpiel(13, basis, listOf(SpielEreignis.ZugplanGebucht(1, posten)))
        val sitzung = alt.sitzung()
        pruefeFrei(sitzung.zustand)
        assertEquals(2, sitzung.zustand.warenkorb[Rohstoff.BRETTER])
        val gebucht = sitzung.zustand
        val vorher = sitzung.rueckgaengig()
        pruefeFrei(vorher)
        assertEquals(basis.warenkorb, vorher.warenkorb)
        assertThrows(IllegalArgumentException::class.java) { sitzung.rueckgaengig() }
        assertEquals(gebucht, sitzung.wiederholen().getOrThrow())
        assertEquals(gebucht, sitzung.alsGespeichertesSpiel(13).aktuellerZustand())
    }

    @Test fun beiUmwegBleibtDerFrachterMitGleicherKennungUndRichtungImEinsatz() {
        val basis = start(umweg = true)
        val karte = requireNotNull(basis.karte)
        val alterWeg = karte.copy(historischeWasserwege = true).kuerzesterWasserweg(west, ost)!!
        val spiel = GespeichertesSpiel(15, basis, listOf(einrichten))
        val stand = spiel.aktuellerZustand()
        val neu = requireNotNull(stand.karte)
        assertEquals(listOf(route), neu.belegung.seewege)
        assertTrue(neu.kuerzesterWasserweg(west, ost)!!.size > alterWeg.size)
        assertTrue(FlottenAuswertung.freieFrachter(stand, anna).isEmpty())
    }

    @Test fun spaeterGueltigUmgelegteRouteBleibtErhalten() {
        val basis = start()
        val karte = requireNotNull(basis.karte)
        val nord = KartenEcke(-1, 2)
        val ecken = karte.belegung.ecken + EckBelegung(nord, EckGebaeudeTyp.HAFEN, anna)
        // Die Schienen erhalten den Anschluss des Osthafens beim Umlegen der Route.
        val gleise = listOf(KartenEcke(-4, 0), KartenEcke(-3, -2), KartenEcke(-2, -4),
            KartenEcke(0, -4), KartenEcke(2, -4), KartenEcke(4, -4), KartenEcke(6, -4),
            KartenEcke(7, -2), ost).zipWithNext { a, b -> KantenBelegung(KartenKante.zwischen(a, b)) }
        val belegung = karte.belegung.copy(ecken = ecken, kanten = karte.belegung.kanten + gleise)
        val alt = basis.copy(karte = karte.copy(belegung = belegung))
        val umlegen = SpielEreignis.SeewegRouteGeaendert(anna, schiff.id, west, nord)
        val stand = GespeichertesSpiel(14, alt, listOf(einrichten, umlegen)).aktuellerZustand()
        assertEquals(listOf(route.copy(hafenB = nord)), stand.karte!!.belegung.seewege)
        assertTrue(FlottenAuswertung.freieFrachter(stand, anna).isEmpty())
    }

    @Test fun auchOelfahrtenNutzenEinenUmwegOderGebenDasSchiffFrei() {
        val feld = angrenzendeFelder(ost).first { KartenEcke(4, 0) in it.ecken() }
        val auftrag = Oelauftrag(schiff.id, anna, feld, west, eigenerFrachter = true)
        val reserviert = Oelabholung(auftrag, 2, emptyList())
        val status = ProzugStatus(begonnen = true, oelabholungen = listOf(reserviert))
        for (umweg in listOf(false, true)) {
            val basis = start(umweg).copy(zonenwirtschaftAktiv = true, bohrinseln = listOf(Bohrinsel(feld, anna)))
            val besatzung = basis.spieler.map { it.copy(rohstoffe = mapOf(Rohstoff.ROHOEL to 2)) }
            val alt = basis.copy(spieler = besatzung, oelauftraege = listOf(auftrag),
                zugStatus = ZugStatus(1L, anna, ZugPhase.Zug, status))
            val stand = GespeichertesSpiel(17, alt).sitzung().zustand
            assertEquals(2, stand.spieler.single().rohstoffe[Rohstoff.ROHOEL])
            val fahrten = stand.zugStatus!!.prozug.oelabholungen
            if (umweg) {
                assertEquals(listOf(auftrag), stand.oelauftraege)
                assertTrue(fahrten.single().wasserweg.isNotEmpty())
                assertEquals(2, fahrten.single().menge)
            } else {
                assertTrue(fahrten.isEmpty() && stand.oelauftraege.isEmpty())
                pruefeFrei(stand)
                val gesetzt = SpielEreignis.OffshoreAusgefuehrt(
                    SpielAktion.Offshore.OelauftragSetzen(anna, feld, west, schiff.id))
                pruefeFrei(GespeichertesSpiel(18, basis, listOf(gesetzt)).aktuellerZustand())
            }
        }
    }

    @Test fun fruehererImportBleibtGebuchtUndNeuerImportGesperrt() {
        val basis = start()
        val alt = basis.copy(karte = basis.karte!!.copy(historischeWasserwege = true))
        val preis = AussenhandelsAuswertung.gesamtpreis(alt, anna, Rohstoff.BRETTER, 1, AussenhandelsArt.IMPORT, false)
        val kauf = SpielEreignis.AuslandsHandel(anna, Rohstoff.BRETTER, 1, preis, AussenhandelsArt.IMPORT)
        val stand = GespeichertesSpiel(11, basis, listOf(kauf)).sitzung().zustand
        assertEquals(1, stand.spieler.single().rohstoffe[Rohstoff.BRETTER])
        assertEquals(Geld.mark(100) - preis, stand.spieler.single().geldkonto)
        assertTrue(SpielRegelwerk.wendeAn(stand, kauf).isFailure)
    }
}
