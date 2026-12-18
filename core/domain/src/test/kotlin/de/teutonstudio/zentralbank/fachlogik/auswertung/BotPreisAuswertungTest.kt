package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotPreisAuswertungTest {
    private val id = SpielerId("bot")
    private fun start(geld: Geld = Geld.mark(100)): SpielZustand {
        val hex = KartenHexagon(radius = 3)
        return SpielZustand(spieler = listOf(Spieler(id, "Bot", geldkonto = geld)),
            karte = Spielkarte(id = "preise", name = "Preise", hexagon = hex,
                gelaendefelder = hex.felder().take(20).map { GelaendeFeld(it, GelaendeTyp.EBENE) }))
    }
    @Test fun nahrungVerwendetDasGuenstigereMetzgerrezept() {
        val s = start().neuesRegelprofil()
        assertEquals(0, BotPreisAuswertung.geeigneteFelder(s.karte!!, Rohstoff.NAHRUNG))
        assertEquals(Geld.mark(5), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.FISCH, 1))
        assertEquals(Geld.mark(5), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.NAHRUNG, 1))
        val markt = s.copy(marktpreise = mapOf(Rohstoff.FISCH to Geld.mark(2)))
        assertEquals(Geld.mark(2), BotPreisAuswertung.fairerGesamtpreis(markt, id, Rohstoff.NAHRUNG, 1))
    }

    @Test fun brotBewertetGetreideUeberMehlAlsAlternativeZumMetzger() {
        val s = start().neuesRegelprofil().copy(marktpreise = mapOf(Rohstoff.GETREIDE to Geld.mark(2)))
        assertEquals(20, BotPreisAuswertung.geeigneteFelder(s.karte!!, Rohstoff.GETREIDE))
        assertEquals(Geld.mark(2), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.MEHL, 1))
        assertEquals(Geld.mark(2), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.NAHRUNG, 1))
    }

    @Test fun ersterPreisVerwendetAktuellesGeldUndGeeigneteFelder() {
        val s = start()
        assertEquals(20, BotPreisAuswertung.geeigneteFelder(s.karte!!, Rohstoff.NAHRUNG))
        assertEquals(Geld.mark(10), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.NAHRUNG, 2))
        assertEquals(Geld.mark(5), BotPreisAuswertung.fairerGesamtpreis(start(Geld.mark(50)), id, Rohstoff.NAHRUNG, 2))
        assertTrue(s.marktpreise.isEmpty())
    }
    @Test fun nullPlatzhalterNachRundenabschlussIstWeiterhinKeinMarktpreis() {
        val s = start().copy(marktpreise = mapOf(Rohstoff.NAHRUNG to Geld.NULL))
        assertEquals(Geld.mark(10), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.NAHRUNG, 2))
    }
    @Test fun fehlendeFelderUndLeeresKontoErzeugenKeinenErsatzpreis() {
        assertNull(BotPreisAuswertung.fairerGesamtpreis(start(), id, Rohstoff.BRETTER, 1))
        assertNull(BotPreisAuswertung.fairerGesamtpreis(start(Geld.NULL), id, Rohstoff.NAHRUNG, 1))
    }
    @Test fun marktpreisErsetztDenAnkerAuchBeiLeeremKonto() {
        val s = start(Geld.NULL).copy(marktpreise = mapOf(Rohstoff.NAHRUNG to Geld.mark(7)))
        assertEquals(Geld.mark(14), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.NAHRUNG, 2))
    }
    @Test fun rezepteUndKoppelprodukteWerdenProFertigerEinheitGerundet() {
        val s = start().copy(marktpreise = mapOf(Rohstoff.ROHOEL to Geld.cent(100), Rohstoff.KOHLE to Geld.cent(90),
            Rohstoff.EISEN to Geld.cent(110), Rohstoff.LEHM to Geld.cent(7)))
        assertEquals(Geld.cent(7), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.ZIEGEL, 1))
        assertEquals(Geld.cent(100), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.STAHL, 1))
        assertEquals(Geld.cent(67), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.DIESEL, 1))
        assertEquals(Geld.cent(201), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.DIESEL, 3))
        assertEquals(Geld.cent(67), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.SCHWEROEL, 1))
    }
    @Test fun billigstesBewertbaresRezeptWirdVerwendet() {
        val s = start().copy(marktpreise = mapOf(Rohstoff.ROHOEL to Geld.mark(10), Rohstoff.KOHLE to Geld.mark(1)))
        assertEquals(Geld.mark(1), BotPreisAuswertung.fairerGesamtpreis(s, id, Rohstoff.DIESEL, 1))
    }
    @Test fun unbekannterBaukostenanteilBegruendetKeineTeilbeleihungDesGegenstands() {
        val s = start().copy(marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(100)))
        assertFalse(MarktAuswertung.bauteilBewertbar(s, BauteilTyp.BAHNHOF))
        assertEquals(Geld.NULL, MarktAuswertung.bauteilMarktwert(s, BauteilTyp.BAHNHOF))
        val voll = s.copy(marktpreise = Rohstoff.entries.associateWith { Geld.mark(1) })
        assertEquals(Geld.mark(14), MarktAuswertung.bauteilMarktwert(voll, BauteilTyp.GROSSBAHNHOF))
    }
}
