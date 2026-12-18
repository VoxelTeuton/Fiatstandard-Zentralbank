package de.teutonstudio.zentralbank.fachlogik.modell

import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.FlottenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.planung.Verkehrsnetz
import org.junit.Assert.*
import org.junit.Test

class KartengewaesserTest {
    private val brett = KartenHexagon(radius = 4)
    private val see = angrenzendeFelder(brett.zentrum).toSet()
    private val west = KartenEcke(-2, 0)
    private val ost = KartenEcke(2, 0)
    private val spieler = SpielerId("Anna")
    private val hbf = KartenEcke(-6, 0)

    private fun karte(wasser: Set<KartenFeld>) = Spielkarte(
        id = "kueste", name = "Küste", hexagon = brett,
        gelaendefelder = brett.felder().filterNot(wasser::contains).map { GelaendeFeld(it, GelaendeTyp.EBENE) },
    )

    private fun haefen(wasser: Set<KartenFeld>) = karte(wasser).copy(belegung = KartenBelegung(
        ecken = listOf(EckBelegung(hbf, EckGebaeudeTyp.HAUPTBAHNHOF, spieler),
            EckBelegung(west, EckGebaeudeTyp.GROSSHAFEN, spieler), EckBelegung(ost, EckGebaeudeTyp.HAFEN, spieler)),
        kanten = listOf(hbf, KartenEcke(-4, 0), west).zipWithNext { a, b -> KantenBelegung(KartenKante.zwischen(a, b)) },
        seewege = listOf(SeewegBelegung("frachter", west, ost, spieler, FrachtRichtung.BEIDE)),
    ))

    @Test fun binnenhaefenErlaubenFrachtAberKeineEinOderAusfuhr() {
        val karte = haefen(see)
        val stand = SpielZustand(spieler = listOf(Spieler(spieler, spieler.wert)), karte = karte,
            marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(10)))
        assertTrue(see.all(karte.gewaesser::istBinnenmeer))
        assertTrue(listOf(west, ost).all { KartenAuswertung.istHafenstandort(karte, it) })
        assertEquals(2, karte.kuerzesterWasserweg(west, ost)?.size)
        assertEquals(setOf(west, ost), FlottenAuswertung.angeschlosseneHaefen(stand, spieler))
        assertEquals(0, AussenhandelsAuswertung.hafenpunkte(stand, spieler))
        val netz = Verkehrsnetz(stand, spieler)
        assertTrue(netz.bereiche.keys.all { netz.punkte(it) == 0 })
        for (art in AussenhandelsArt.entries) assertThrows(IllegalArgumentException::class.java) {
            AussenhandelsAuswertung.gesamtpreis(stand, spieler, Rohstoff.BRETTER, 1, art)
        }
    }

    @Test fun schmalerKanalOeffnetBeideHaefenUndSchliessenEntziehtDiePunkte() {
        val kanal = brett.felder().filter { it.zeile == 0 && it.spalte >= 0 }.toSet()
        val offen = haefen(see + kanal)
        assertTrue(see.none(offen.gewaesser::istBinnenmeer))
        assertEquals(3, KartenAuswertung.aussenhandelsHafenpunkte(offen, spieler))
        val stand = SpielZustand(spieler = listOf(Spieler(spieler, spieler.wert)), karte = offen)
        assertEquals(3, Verkehrsnetz(stand, spieler).punkte(null))
        val sperre = GelaendeFeld(KartenFeld(0, 2, DreieckHaelfte.UNTEN), GelaendeTyp.EBENE)
        val geschlossen = offen.copy(gelaendefelder = offen.gelaendefelder + sperre)
        assertEquals(0, KartenAuswertung.aussenhandelsHafenpunkte(geschlossen, spieler))
        assertTrue(geschlossen.gewaesser.istBinnenmeer(see.first()))
        assertFalse(geschlossen.gewaesser.istBinnenmeer(KartenFeld(0, 3, DreieckHaelfte.UNTEN)))
        assertSame(offen.gewaesser, offen.copy(belegung = KartenBelegung()).gewaesser)
    }

    @Test fun beruehrungAnEinerSpitzeIstKeineDurchfahrt() {
        val bucht = angrenzendeFelder(KartenEcke(4, 0)) + angrenzendeFelder(KartenEcke(6, 0))
        val karte = karte(see + bucht)
        assertTrue(bucht.none(karte.gewaesser::istBinnenmeer))
        assertTrue(see.all(karte.gewaesser::istBinnenmeer))
        assertNull(karte.kuerzesterWasserweg(west, KartenEcke(6, 0)))
        assertFalse(karte.gewaesser.hatMeereszugang(west))
    }

    @Test fun binnenhaefenVerbessernAuchImGemeinsamenNetzKeineAussenhandelspreise() {
        val innen = haefen(see)
        val aussen = KartenEcke(-8, 0)
        val karte = innen.copy(belegung = innen.belegung.copy(
            ecken = innen.belegung.ecken + EckBelegung(aussen, EckGebaeudeTyp.HAFEN, spieler),
            kanten = innen.belegung.kanten + KantenBelegung(KartenKante.zwischen(aussen, hbf)),
        ))
        val stand = SpielZustand(spieler = listOf(Spieler(spieler, spieler.wert)), karte = karte)
        assertEquals(setOf(west, ost, aussen), FlottenAuswertung.angeschlosseneHaefen(stand, spieler))
        assertEquals(1, AussenhandelsAuswertung.hafenpunkte(stand, spieler))
        assertEquals(1, Verkehrsnetz(stand, spieler).punkte(null))
    }

    @Test fun amBrettrandLiegtDasAussenmeerDirektAn() {
        val karte = karte(emptySet())
        val rand = KartenEcke(8, 0)
        assertTrue(KartenAuswertung.istHafenstandort(karte, rand))
        assertTrue(karte.gewaesser.hatMeereszugang(rand))
        assertFalse(karte.gewaesser.hatMeereszugang(west))
    }
}
