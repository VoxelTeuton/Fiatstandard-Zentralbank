package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.datenbank.marktangebotAnwenden
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class MarktangebotTest {
    private val anna = SpielerId("Anna")
    private val bernd = SpielerId("Bernd")
    private val nahrung = Rohstoff.NAHRUNG
    private val kauf = marktangebot(anna, bernd, nahrung, 3, true, Geld.mark(18)).copy(kuerzel = "A")

    private fun sitzung(steuerung: SpielerSteuerung = SpielerSteuerung.MENSCH) = SpielSitzung(
        SpielZustand(
            spieler = listOf(
                Spieler(anna, "Anna", geldkonto = Geld.cent(8209), rohstoffe = mapOf(nahrung to 26)),
                Spieler(bernd, "Bernd", geldkonto = Geld.mark(50), rohstoffe = mapOf(nahrung to 3), steuerung = steuerung),
                Spieler(SpielerId("Clara"), "Clara"),
            ),
            zugStatus = ZugStatus(7, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            rundenzähler = 7,
        ).neuesRegelprofil()
    )

    @Test fun stueckpreisBleibtOhneZwischenrundungErhalten() {
        assertEquals(Geld.mark(20), vereinbarterPreis("15,00", 3, 4))
        assertEquals(Geld.cent(1333), vereinbarterPreis("10", 3, 4))
        assertEquals(Geld.cent(1667), vereinbarterPreis("10", 3, 5))
        assertEquals(Geld.cent(1), vereinbarterPreis("0,01", 2, 1))
        assertEquals(Geld.cent(2268), vereinbarterPreis("7.56", 1, 3))
        assertEquals("-16,7 %", preisabweichung(Geld.mark(15), Geld.mark(18)))
        for (text in listOf("", " ", "-2", "1.234", "1e9", "2,3,4")) assertNull(vereinbarterPreis(text, 1, 1))
    }

    @Test fun beideZeichenBindenGenauEinenHandelBisZumZugabschluss() {
        val partie = sitzung()
        val revision = partie.revision
        assertTrue(partie.marktangebotAnwenden(kauf, null).isFailure)
        assertTrue(partie.marktangebotAnwenden(kauf, " ").isFailure)
        assertTrue(partie.marktangebotAnwenden(kauf.copy(kuerzel = ""), "B").isFailure)
        assertTrue(partie.marktangebotAnwenden(kauf.copy(geforderteRohstoffe = mapOf(nahrung to 4)), "B").isFailure)
        assertEquals(revision, partie.revision)
        assertTrue(partie.zustand.handelsAngebote.isEmpty())
        partie.marktangebotAnwenden(kauf, "B").getOrThrow()
        assertTrue(partie.planFuer(anna)!!.eintraege.single().fest)
        assertTrue(partie.zustand.handelsbelege.isEmpty())
        val beleg = partie.vorschauZustand.belegeFuer(anna).single()
        assertEquals("A", beleg.leistung.kuerzel)
        assertEquals("B", beleg.gegenzeichnung)
        val geladen = partie.alsGespeichertesSpiel(1).sitzung()
        geladen.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(listOf(beleg), geladen.zustand.belegeFuer(bernd))
        assertEquals(listOf(beleg), geladen.zustand.belegeFuer(anna))
        val clara = SpielerId("Clara")
        assertTrue(geladen.zustand.belegeFuer(clara).isEmpty())
        val archiv = geladen.zustand.archiv(clara)
        assertEquals(listOf(beleg), archiv.fremde.handel)
        assertEquals(archiv, BeobachtungsAuswertung.fuerSpieler(geladen.zustand, clara).archiv())
        assertEquals(0, geladen.zustand.archiv(anna).fremde.anzahl)
        val konto = geladen.zustand.spieler.first { it.id == anna }
        assertEquals(Geld.cent(6409), konto.geldkonto)
        assertEquals(29, konto.rohstoffe[nahrung])
    }

    @Test fun botErhaeltNurEinGezeichnetesVerkaufsangebot() {
        val partie = sitzung(SpielerSteuerung.BOT)
        val verkauf = marktangebot(anna, bernd, nahrung, 2, false, Geld.cent(1512)).copy(kuerzel = "An")
        assertTrue(partie.marktangebotAnwenden(verkauf, "B").isFailure)
        partie.marktangebotAnwenden(verkauf, null).getOrThrow()
        val offen = partie.zustand.handelsAngebote.single()
        assertEquals(HandelsAngebotStatus.OFFEN, offen.status)
        assertEquals("An", offen.kuerzel)
        assertEquals(mapOf(nahrung to 2), offen.angeboteneRohstoffe)
        assertEquals(Geld.cent(1512), offen.geforderterGeldbetrag)
        assertEquals(24, partie.zustand.frei(anna).rohstoffe[nahrung])
        assertTrue(partie.vorschauZustand.handelsbelege.isEmpty())
    }
}
