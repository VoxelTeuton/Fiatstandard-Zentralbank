package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotAkuterGeldkaufTest {
    private val bot=SpielerId("bot")
    private val lieferant=SpielerId("lieferant")
    private val engine=StandardSpielEngine(false)
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=5)
        return SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(2),
            rohstoffe=mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 1,Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2)),
            Spieler(lieferant,"Lieferant",steuerung=SpielerSteuerung.BOT,rohstoffe=mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 5))),
            rundenzähler=1,aktiverSpieler=bot,zugStatus=ZugStatus(1,bot,ZugPhase.Prozug),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            karte=Spielkarte(id="akuterkauf",name="Akuter Kauf",hexagon=hex,gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(-6,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot),
                    EckBelegung(KartenEcke(6,0),EckGebaeudeTyp.HAUPTBAHNHOF,lieferant)))))
    }
    @Test fun koordinatorBeschafftFehlendeKohleVorInsolvenzUndSchliesstDenProzugAb() {
        for(profil in BotProfil.entries) {
            val s=start().let { it.copy(spieler=it.spieler.map { p -> p.copy(botProfil=profil) }) }
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.aktiverSpieler==bot && sitzung.zustand.zugStatus?.phase==ZugPhase.Prozug && schritte++<30)
                assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(bot,sitzung.zustand.aktiverSpieler)
            assertEquals(ZugPhase.Epizug,sitzung.zustand.zugStatus!!.phase)
            assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
            val angebot=sitzung.zustand.handelsAngebote.single { it.status==HandelsAngebotStatus.ANGENOMMEN }
            assertEquals(mapOf(Rohstoff.KOHLE to 2),angebot.geforderteRohstoffe)
            assertEquals(Geld.mark(2),angebot.angebotenerGeldbetrag)
            assertEquals(Geld.NULL,sitzung.zustand.spieler.first().geldkonto)
            assertEquals(3,sitzung.zustand.spieler.last().rohstoffe[Rohstoff.KOHLE])
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_AKUTER_GELDKAUF profil=$profil schritte=$schritte kohle=2 prozug=true")
        }
    }
    @Test fun ohneLieferbarenUeberschussOderGeldWirdKeineScheinrettungAngefragt() {
        for(s in listOf(start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==lieferant) p.copy(rohstoffe=p.rohstoffe+(Rohstoff.KOHLE to 3)) else p }) },
            start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(geldkonto=Geld.NULL) else p }) })) {
            val probe=engine.anwenden(s,SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand
            val entscheidung=BotStrategie().entscheiden(probe,bot,BotAktionsAuswahl.erlaubteAktionen(probe,bot))!!
            assertTrue(entscheidung.toString(),entscheidung.aktion is SpielAktion.ZahlungsunfaehigkeitFeststellen)
        }
    }
    @Test fun vorhandenesGuenstigesAngebotGehtVorNeuerAnfrage() {
        val s=start().copy(handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),lieferant,bot,
            angeboteneRohstoffe=mapOf(Rohstoff.KOHLE to 2),geforderterGeldbetrag=Geld.mark(1),erstelltInZug=1,erstelltInRunde=1)),naechsteAngebotsNummer=2)
        val probe=engine.anwenden(s,SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand
        val annehmen=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
        assertEquals(annehmen,BotStrategie().entscheiden(probe,bot,BotAktionsAuswahl.erlaubteAktionen(probe,bot))!!.aktion)
        assertEquals(Geld.mark(1),engine.anwenden(probe,annehmen).getOrThrow().zustand.spieler.first().geldkonto)
    }
    @Test fun eineAktuelleGeldpflichtWirdNichtFuerEineZuGrosseAnfrageAusgegeben() {
        val anleihe=Anleihe(AnleiheId("zins"),bot,Geld.mark(100),1000,3,emissionsRunde=0)
        val s=start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(geldkonto=Geld.mark(11)) else p },
            anleihen=mapOf(anleihe.id to anleihe),bankAnleihen=listOf(anleihe.id)) }
        val probe=engine.anwenden(s,SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand
        val a=SpielAktion.HandelsangebotErstellen(bot,lieferant,geforderteRohstoffe=mapOf(Rohstoff.KOHLE to 2),angebotenerGeldbetrag=Geld.mark(2))
        assertNull(BotStrategie().entscheiden(probe,bot,listOf(a)))
        val zuViel=a.copy(geforderteRohstoffe=mapOf(Rohstoff.KOHLE to 3),angebotenerGeldbetrag=Geld.mark(3))
        val frei=start().let { engine.anwenden(it,SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand }
        val insolvenz=SpielAktion.ZahlungsunfaehigkeitFeststellen(bot,1)
        assertEquals(insolvenz,BotStrategie().entscheiden(frei,bot,listOf(zuViel,insolvenz))!!.aktion)
    }
}
