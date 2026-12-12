package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotHandelsVorschauTest {
    private val anna=SpielerId("anna")
    private val bert=SpielerId("bert")
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=5)
        return SpielZustand(spieler=listOf(
            Spieler(anna,"Anna",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
                rohstoffe=mapOf(Rohstoff.NAHRUNG to 10,Rohstoff.KOHLE to 30)),
            Spieler(bert,"Bert",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
                rohstoffe=mapOf(Rohstoff.NAHRUNG to 2,Rohstoff.KOHLE to 30))),
            rundenzähler=1,aktiverSpieler=anna,marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            zugStatus=ZugStatus(1,anna,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(id="handelsvorschau",name="Handelsvorschau",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(-6,0),EckGebaeudeTyp.HAUPTBAHNHOF,anna),
                    EckBelegung(KartenEcke(6,0),EckGebaeudeTyp.HAUPTBAHNHOF,bert)))))
    }
    private fun angebot(menge: Int,preis: Long)=SpielAktion.HandelsangebotErstellen(anna,bert,
        angeboteneRohstoffe=mapOf(Rohstoff.NAHRUNG to menge),geforderterGeldbetrag=Geld.mark(preis))
    @Test fun teuresOderZuGrossesPaketWirdVorDerVeroeffentlichungUebersprungen() {
        val s=start(); val engine=StandardSpielEngine(false)
        for(a in listOf(angebot(1,2),angebot(4,4))) {
            engine.anwenden(s,a).getOrThrow()
            assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(s,anna,listOf(a,SpielAktion.ZugBeenden))!!.aktion)
        }
        val gut=angebot(1,1)
        assertEquals(gut,BotStrategie().entscheiden(s,anna,listOf(angebot(4,4),gut,SpielAktion.ZugBeenden))!!.aktion)
        assertTrue(s.handelsAngebote.isEmpty())
        assertEquals(Geld.mark(100),s.spieler.first().geldkonto)
    }
    @Test fun veraenderteLiquiditaetWirdNeuGeprueftUndMenschenBehaltenIhreEntscheidung() {
        val s=start(); val strategie=BotStrategie(); val a=angebot(1,1)
        val arm=s.copy(spieler=s.spieler.map { if(it.id==bert) it.copy(geldkonto=Geld.NULL) else it })
        assertEquals(SpielAktion.ZugBeenden,strategie.entscheiden(arm,anna,listOf(a,SpielAktion.ZugBeenden))!!.aktion)
        assertEquals(a,strategie.entscheiden(s,anna,listOf(a,SpielAktion.ZugBeenden))!!.aktion)
        val mensch=s.copy(spieler=s.spieler.map { if(it.id==bert) it.copy(steuerung=SpielerSteuerung.MENSCH) else it })
        val teuer=angebot(1,2)
        assertEquals(teuer,strategie.entscheiden(mensch,anna,listOf(teuer,SpielAktion.ZugBeenden))!!.aktion)
        val rund=teuer.copy(empfaenger=null)
        assertEquals(rund,strategie.entscheiden(mensch,anna,listOf(rund,SpielAktion.ZugBeenden))!!.aktion)
    }
    @Test fun koordinatorVeroeffentlichtNurDasAnnehmbareAngebotUndWickeltEsAb() {
        for(profil in BotProfil.entries) {
            val s=start().let { it.copy(spieler=it.spieler.map { p -> p.copy(botProfil=profil) }) }
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.aktiverSpieler==anna && schritte++<30) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(bert,sitzung.zustand.aktiverSpieler)
            assertEquals(1,sitzung.zustand.handelsAngebote.size)
            assertEquals(HandelsAngebotStatus.ANGENOMMEN,sitzung.zustand.handelsAngebote.single().status)
            assertEquals(3,sitzung.zustand.spieler.last().rohstoffe[Rohstoff.NAHRUNG])
            assertEquals(Geld.mark(101),sitzung.zustand.spieler.first().geldkonto)
            assertEquals(Geld.mark(99),sitzung.zustand.spieler.last().geldkonto)
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_HANDELSVORSCHAU profil=$profil schritte=$schritte angebote=1 angenommen=1 abgelehnt=0")
        }
    }
}
