package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotWarentauschTest {
    private val anna=SpielerId("anna")
    private val bert=SpielerId("bert")
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=6)
        return SpielZustand(spieler=listOf(
            Spieler(anna,"Anna",steuerung=SpielerSteuerung.BOT,rohstoffe=mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 1,Rohstoff.LEHM to 4,Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2)),
            Spieler(bert,"Bert",steuerung=SpielerSteuerung.BOT,rohstoffe=mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 5,Rohstoff.BRETTER to 3))),
            rundenzähler=1,aktiverSpieler=anna,zugStatus=ZugStatus(1,anna,ZugPhase.Prozug),
            karte=Spielkarte(formatVersion=3,id="warentausch",name="Warentausch",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(-6,0),EckGebaeudeTyp.HAUPTBAHNHOF,anna),
                    EckBelegung(KartenEcke(6,0),EckGebaeudeTyp.HAUPTBAHNHOF,bert)),
                    felder=listOf(FeldBelegung(angrenzendeFelder(KartenEcke(6,0)).first(),FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER))))))
    }
    @Test fun leereKontenVerhindernKeinenFairenTauschAberErzeugenKeinGeld() {
        val s=start()
        assertNull(BotPreisAuswertung.fairerGesamtpreis(s,anna,Rohstoff.KOHLE,1))
        assertNotNull(BotPreisAuswertung.tauschGesamtwert(s,Rohstoff.KOHLE,1))
        val a=BotTauschAngebote.erzeugen(s,anna).single()
        assertEquals(mapOf(Rohstoff.LEHM to 2),a.angeboteneRohstoffe)
        assertEquals(mapOf(Rohstoff.KOHLE to 2),a.geforderteRohstoffe)
        val engine=StandardSpielEngine(false)
        var probe=engine.anwenden(s,a).getOrThrow().zustand
        val angebot=probe.handelsAngebote.single()
        val annehmen=SpielAktion.HandelsangebotAnnehmen(bert,angebot.id)
        assertEquals(annehmen,BotStrategie().entscheiden(probe,bert,listOf(annehmen,SpielAktion.HandelsangebotAblehnen(bert,angebot.id)))!!.aktion)
        probe=engine.anwenden(probe,annehmen).getOrThrow().zustand
        assertEquals(3,probe.spieler.first().rohstoffe[Rohstoff.KOHLE])
        assertEquals(3,probe.spieler.last().rohstoffe[Rohstoff.KOHLE])
        assertTrue(probe.spieler.all { it.geldkonto==Geld.NULL })
        assertEquals(s.spieler.sumOf { it.rohstoffe.getOrDefault(Rohstoff.KOHLE,0) },probe.spieler.sumOf { it.rohstoffe.getOrDefault(Rohstoff.KOHLE,0) })
        assertEquals(s.spieler.sumOf { it.rohstoffe.getOrDefault(Rohstoff.LEHM,0) },probe.spieler.sumOf { it.rohstoffe.getOrDefault(Rohstoff.LEHM,0) })
    }
    @Test fun ohneGegenseitigenBedarfOderMitGeschuetzterWareEntstehtKeinAngebot() {
        val s=start()
        assertTrue(BotTauschAngebote.erzeugen(s.copy(spieler=s.spieler.map { if(it.id==bert) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.KOHLE to 3)) else it }),anna).isEmpty())
        assertTrue(BotTauschAngebote.erzeugen(s.copy(karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(felder=emptyList()))),anna).isEmpty())
        assertTrue(BotTauschAngebote.erzeugen(s.copy(spieler=s.spieler.map { if(it.id==anna) it.copy(rohstoffe=it.rohstoffe-Rohstoff.LEHM) else it }),anna).isEmpty())
        val a=BotTauschAngebote.erzeugen(s,anna).single()
        val offen=StandardSpielEngine(false).anwenden(s,a).getOrThrow().zustand
        assertTrue(BotTauschAngebote.erzeugen(offen,anna).isEmpty())
    }
    @Test fun laufendeGeldanfrageBlockiertNichtDenReinenWarentausch() {
        val s=start().copy(handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),anna,bert,
            geforderteRohstoffe=mapOf(Rohstoff.KOHLE to 1),angebotenerGeldbetrag=Geld.mark(1),erstelltInZug=1,erstelltInRunde=1)),naechsteAngebotsNummer=2)
        val a=BotTauschAngebote.erzeugen(s,anna).single()
        assertEquals(a,BotStrategie().entscheiden(s,anna,listOf(a))!!.aktion)
        val unfair=a.copy(angeboteneRohstoffe=mapOf(Rohstoff.LEHM to 3))
        assertNull(BotStrategie().entscheiden(s,anna,listOf(unfair)))
    }
    @Test fun abgelehntesGleichesAngebotWirdImSelbenZugNichtErneutErstellt() {
        val s=start()
        val a=BotTauschAngebote.erzeugen(s,anna).single()
        val engine=StandardSpielEngine(false)
        val erstellt=engine.anwenden(s,a).getOrThrow().zustand
        val abgelehnt=engine.anwenden(erstellt,SpielAktion.HandelsangebotAblehnen(bert,erstellt.handelsAngebote.single().id)).getOrThrow().zustand
        assertNull(BotStrategie().entscheiden(abgelehnt,anna,listOf(a)))
        val spaeter=abgelehnt.copy(zugStatus=ZugStatus(2,anna,ZugPhase.Prozug))
        assertEquals(a,BotStrategie().entscheiden(spaeter,anna,listOf(a))!!.aktion)
        val anders=a.copy(angeboteneRohstoffe=mapOf(Rohstoff.LEHM to 1),geforderteRohstoffe=mapOf(Rohstoff.KOHLE to 1))
        assertEquals(anders,BotStrategie().entscheiden(abgelehnt,anna,listOf(anders))!!.aktion)
    }
    @Test fun koordinatorTauschtOhneGeldUndSchliesstDenAkutenProzugBeiAllenProfilenAb() {
        for(profil in BotProfil.entries) {
            val s=start().let { it.copy(spieler=it.spieler.map { p -> p.copy(botProfil=profil) }) }
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.zugStatus?.phase==ZugPhase.Prozug && sitzung.zustand.aktiverSpieler==anna && schritte++<40)
                assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(anna,sitzung.zustand.aktiverSpieler)
            assertEquals(ZugPhase.Epizug,sitzung.zustand.zugStatus!!.phase)
            assertTrue(sitzung.zustand.spieler.all { it.geldkonto==Geld.NULL })
            assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
            assertTrue(sitzung.zustand.handelsAngebote.any { it.status==HandelsAngebotStatus.ANGENOMMEN && it.angeboteneRohstoffe.isNotEmpty() && it.geforderteRohstoffe.isNotEmpty() })
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_WARENTAUSCH profil=$profil schritte=$schritte prozug=true geld=0")
        }
    }
}
