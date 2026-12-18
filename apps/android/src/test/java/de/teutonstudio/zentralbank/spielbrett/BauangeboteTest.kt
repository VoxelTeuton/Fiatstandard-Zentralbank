package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.assertEquals
import org.junit.Test

class BauangeboteTest {
    @Test fun nurZugaenglicheAngeboteMitWenigerFehlbestandAuchBeiTeilabnahmeUndTausch() {
        val ich = SpielerId("Bruno")
        val partner = SpielerId("Clara")
        val basis = SpielZustand(spieler = listOf(
            Spieler(ich, ich.wert, geldkonto = Geld.mark(91), rohstoffe = mapOf(Rohstoff.BRETTER to 2, Rohstoff.ZIEGEL to 4)),
            Spieler(partner, partner.wert), Spieler(SpielerId("Anna"), "Anna")))
        val a = HandelsAngebot(HandelsAngebotId(1), partner,
            angeboteneRohstoffe = mapOf(Rohstoff.STAHL to 1), geforderterGeldbetrag = Geld.mark(20),
            erstelltInZug = 1, erstelltInRunde = 1, kuerzel = "C")
        val tausch = a.copy(geforderterGeldbetrag = Geld.NULL, geforderteRohstoffe = mapOf(Rohstoff.ZIEGEL to 1))
        val teil = a.copy(angeboteneRohstoffe = mapOf(Rohstoff.STAHL to 5), geforderterGeldbetrag = Geld.mark(100))
        val angebote = listOf(a, tausch.copy(empfaenger = ich), teil.copy(mindestabnahme = 1),
            teil, a.copy(anbieter = ich), a.copy(empfaenger = SpielerId("Anna")), a.copy(kuerzel = ""),
            tausch.copy(geforderteRohstoffe = mapOf(Rohstoff.BRETTER to 1)), a.copy(angeboteneRohstoffe = mapOf(Rohstoff.LEHM to 3)))
            .mapIndexed { i, angebot -> angebot.copy(id = HandelsAngebotId(i + 1L)) }
        val stand = basis.copy(handelsAngebote = angebote, naechsteAngebotsNummer = 10)
        assertEquals(angebote.take(3), passendeMarktangebote(stand, mapOf(Rohstoff.STAHL to 2, Rohstoff.BRETTER to 2)))
    }
}
