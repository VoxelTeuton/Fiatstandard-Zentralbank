package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.auswertung.RundenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.assertEquals
import org.junit.Test

class HandelsumsatzTest {
    private val spieler = listOf(Spieler(SpielerId("a"), "Anna"), Spieler(SpielerId("b"), "Bert"))
    private val ware = Rohstoff.BRETTER

    @Test fun alteLaufendeRundeBleibtBisZumWechselUnveraendert() {
        val alt = SpielZustand(spieler = spieler, einzelzug = true, rundenzähler = 4,
            zugStatus = ZugStatus(8, spieler.first().id, ZugPhase.Zug),
            marktpreisBeobachtungen = mapOf(ware to listOf(Geld.mark(5), Geld.mark(7))))
        val werte = RundenAuswertung.naechsteRundenwerte(alt)
        assertEquals(Geld.mark(6), werte.marktpreise[ware])
        val ereignis = SpielEreignis.RundeBegonnen(4, werte.marktpreise, werte.leitzins)
        assertEquals(null, SpielRegelwerk.wendeAn(alt, ereignis).getOrThrow().handelsumsaetze)
        val neu = SpielRegelwerk.wendeAn(alt, ereignis.copy(mengengewichtet = true)).getOrThrow()
        assertEquals(emptyMap<Rohstoff, Handelsumsatz>(), neu.handelsumsaetze)
        assertEquals(Geld.mark(6), neu.marktpreise[ware])
    }

    @Test fun centresteAllerTeilauftraegeGehenInDenPreisEin() {
        val neu = SpielZustand(spieler = spieler).neuesRegelprofil()
        val geteilt = HandelsRegelwerk.run {
            neu.marktpreisBeobachten(ware, Geld.cent(101), 3).marktpreisBeobachten(ware, Geld.cent(103), 3)
        }
        assertEquals(Geld.cent(34), RundenAuswertung.handelspreise(geteilt)[ware])
    }

    @Test fun preisProEinheitWirdErstAmEndeAbgerundet() {
        val s = HandelsRegelwerk.run {
            SpielZustand(spieler = spieler).neuesRegelprofil()
                .marktpreisBeobachten(ware, Geld.mark(10), 2)
                .marktpreisBeobachten(ware, Geld.mark(70), 10)
        }
        assertEquals(Geld.cent(666), s.handelsumsaetze?.get(ware)?.stueckpreis)
        assertEquals(Geld.mark(5), s.marktpreise[ware])
    }
}
