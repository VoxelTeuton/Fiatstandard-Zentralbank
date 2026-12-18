package de.teutonstudio.zentralbank.daten

import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.Herkunft
import de.teutonstudio.zentralbank.daten.zuordnung.alsNeustart
import de.teutonstudio.zentralbank.daten.zuordnung.zuEntitaet
import de.teutonstudio.zentralbank.daten.zuordnung.zuGespeichertemSpiel
import de.teutonstudio.zentralbank.fachlogik.auswertung.FlottenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.start.erstelleSchnellspiel
import org.junit.Assert.*
import org.junit.Test

class SpielstandNeustartTest {
    private val start = erstelleSchnellspiel(2L)

    @Test fun defekterVerlaufOderAltesFormatErlaubtNeuePartieAusDerOriginalkarte() {
        val daten = GespeichertesSpiel(7, start, seed = 2L).zuEntitaet()
        for (defekt in listOf(daten.copy(ereignisseJson = "[defekt"), daten.copy(formatVersion = 1),
            daten.copy(planungJson = """{"seed":2,"planungen":false}"""))) {
            val info = defekt.zuSichereUebersicht()
            assertFalse(info.istLadbar)
            assertTrue(info.hatRundeNull)
            assertEquals(start.spieler.map { it.name }, info.spielerNamen)
            val neu = defekt.alsNeustart()
            assertEquals(0L, neu.id)
            assertEquals(Herkunft(7, 0, 0), neu.herkunft)
            assertEquals(2L, neu.seed)
            assertEquals(start, neu.sitzung().zustand)
            assertTrue(neu.ereignisse.isEmpty() && neu.planungen.isEmpty())
        }
        assertEquals(start, daten.copy(planungJson = "kaputt").alsNeustart().startzustand)
    }

    @Test fun ohneLesbareRundeNullKeinScheinNeustart() {
        val daten = GespeichertesSpiel(7, start).zuEntitaet().copy(ereignisseJson = "unlesbar")
        assertFalse(daten.copy(startzustandJson = "defekt").zuSichereUebersicht().hatRundeNull)
        val spaet = GespeichertesSpiel(7, start.copy(rundenzähler = 4)).zuEntitaet().copy(ereignisseJson = "kaputt")
        assertFalse(spaet.zuSichereUebersicht().hatRundeNull)
        assertThrows(IllegalArgumentException::class.java) { spaet.alsNeustart() }
    }

    @Test fun unpassierbareGespeicherteRouteGibtSchiffFreiOhneDasArchivZuUeberschreiben() {
        val a = SpielerId("Anna")
        val west = KartenEcke(-2, 0)
        val ost = KartenEcke(6, 0)
        val brett = KartenHexagon(radius = 5)
        val seen = angrenzendeFelder(brett.zentrum) + angrenzendeFelder(KartenEcke(4, 0))
        val karte = Spielkarte(id = "alt", name = "Alt", hexagon = brett, gitterringe = true,
            gelaendefelder = brett.felder().filterNot(seen::contains).map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            historischeWasserwege = true, belegung = KartenBelegung(
                ecken = listOf(west, ost).map { EckBelegung(it, EckGebaeudeTyp.HAFEN, a) },
                seewege = listOf(SeewegBelegung("f1", west, ost, a, FrachtRichtung.BEIDE))))
        val flotte = listOf(Frachter("f1", a, west))
        val stand = SpielZustand(regelprofilId = Regelprofil.MK3_ID, karte = karte,
            spieler = listOf(Spieler(a, "Anna")), einzelzug = true, flotte = flotte)
        val original = GespeichertesSpiel(1, stand).zuEntitaet()
        val alt = original.copy(startzustandJson = original.startzustandJson.replace(",\"historischeWasserwege\":true", ""))
        assertFalse(alt.startzustandJson.contains("historischeWasserwege"))
        assertTrue(alt.zuSichereUebersicht().istLadbar)
        val neu = alt.zuGespeichertemSpiel().fuerAktuelleRegeln()
        assertTrue(neu.aktuellerZustand().karte!!.belegung.seewege.isEmpty())
        assertEquals(flotte, FlottenAuswertung.freieFrachter(neu.aktuellerZustand(), a))
        assertEquals(neu, neu.zuEntitaet().zuGespeichertemSpiel().fuerAktuelleRegeln())
    }
}
