package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotBauImportBudgetTest {
    private val bot=SpielerId("bot")
    private val partner=SpielerId("partner")
    private fun start(konto: Geld): SpielZustand {
        val hex=KartenHexagon(radius=5)
        return SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,geldkonto=konto,
            rohstoffe=mapOf(Rohstoff.BRETTER to 2,Rohstoff.ZIEGEL to 2,Rohstoff.NAHRUNG to 30,Rohstoff.SCHWEROEL to 30)),
            Spieler(partner,"Partner",rohstoffe=mapOf(Rohstoff.BRETTER to 1))),rundenzähler=1,aktiverSpieler=bot,
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },auslandskonto=Geld.mark(1000),
            karte=Spielkarte(formatVersion=4,id="bauimportbudget",name="Bauimportbudget",hexagon=hex,
                gelaendefelder=hex.felder().filter { it.ecken().all { e -> e.x<=6 } }.map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot),
                    EckBelegung(KartenEcke(6,0),EckGebaeudeTyp.HAFEN,bot)),
                    kanten=(0..2).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke(it*2+2,0))) })))
    }
    private fun bretter()=SpielAktion.MitAuslandHandeln(bot,Rohstoff.BRETTER,1,Geld.cent(130),AussenhandelsArt.IMPORT)
    @Test fun freiwilligerBaustoffimportLaesstGeldFuerZweiFehlendeKohlezyklenUebrig() {
        // Bretter 1,30 plus acht Einheiten Kohle als Vorrat für beide Folgezyklen 11,39.
        for(profil in BotProfil.entries) for((geld,kaufen) in listOf(1268 to false,1269 to true)) {
            val s=start(Geld.cent(geld.toLong())).let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(botProfil=profil) else p }) }
            StandardSpielEngine(false).anwenden(s,bretter()).getOrThrow()
            assertEquals(if(kaufen) bretter() else SpielAktion.ZugBeenden,
                BotStrategie().entscheiden(s,bot,listOf(bretter(),SpielAktion.ZugBeenden))!!.aktion)
        }
    }
    @Test fun bezahlteInlandswareHatDieselbeLiquiditaetsgrenze() {
        val s=start(Geld.cent(1268)).copy(naechsteAngebotsNummer=2,handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),partner,bot,
            angeboteneRohstoffe=mapOf(Rohstoff.BRETTER to 1),geforderterGeldbetrag=Geld.cent(130),erstelltInZug=1,erstelltInRunde=1)))
        val a=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(s,bot,listOf(a,SpielAktion.ZugBeenden))!!.aktion)
    }
    @Test fun versorgungswareGeschenkeUndVorhandeneDeckungBleibenMoeglich() {
        val s=start(Geld.cent(130));val strategie=BotStrategie()
        val gedeckt=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.KOHLE to 8)) else it })
        assertEquals(Geld.NULL,strategie.bauImportGeldPuffer(gedeckt,bot))
        assertEquals(bretter(),strategie.entscheiden(gedeckt,bot,listOf(bretter(),SpielAktion.ZugBeenden))!!.aktion)
        val unbekannt=s.copy(marktpreise=s.marktpreise-Rohstoff.KOHLE)
        assertEquals(Geld.NULL,strategie.bauImportGeldPuffer(unbekannt,bot))
        val geschenk=s.copy(naechsteAngebotsNummer=2,handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),partner,bot,
            angeboteneRohstoffe=mapOf(Rohstoff.BRETTER to 1),erstelltInZug=1,erstelltInRunde=1)))
        val annehmen=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
        assertEquals(annehmen,strategie.entscheiden(geschenk,bot,listOf(annehmen,SpielAktion.ZugBeenden))!!.aktion)
        val kohle=SpielAktion.MitAuslandHandeln(bot,Rohstoff.KOHLE,1,Geld.cent(130),AussenhandelsArt.IMPORT)
        assertEquals(kohle,strategie.entscheiden(s,bot,listOf(kohle,SpielAktion.ZugBeenden))!!.aktion)
        val engine=StandardSpielEngine(false)
        val prozug=engine.anwenden(s.copy(zugStatus=ZugStatus(2,bot,ZugPhase.Prozug)),SpielAktion.ProzugBeginnen(2)).getOrThrow().zustand
        assertEquals(kohle,strategie.entscheiden(prozug,bot,listOf(kohle))!!.aktion)
        assertEquals(Geld.NULL,engine.anwenden(prozug,kohle).getOrThrow().zustand.spieler.first().geldkonto)
    }
    @Test fun angefangeneBaustoffkaeufeMuessenAuchDenRestlichenSatzFinanzierenKoennen() {
        // 3 Bretter (4,05) + 2 Ziegel (2,66) + 8 Kohle (11,39).
        for((cent,erlaubt) in listOf(1809 to false,1810 to true)) {
            val s=start(Geld.cent(cent.toLong())).let { basis -> basis.copy(spieler=basis.spieler.map {
                if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+mapOf(Rohstoff.BRETTER to 0,Rohstoff.ZIEGEL to 0)) else it }) }
            assertEquals(if(erlaubt) bretter() else SpielAktion.ZugBeenden,
                BotStrategie().entscheiden(s,bot,listOf(bretter(),SpielAktion.ZugBeenden))!!.aktion)
        }
    }
    @Test fun importpufferEntsprichtDenKumuliertGerundetenEinzelimporten() {
        val basis=start(Geld.cent(12)).let { it.copy(marktpreise=it.marktpreise+(Rohstoff.KOHLE to Geld.cent(1))) }
        assertEquals(Geld.cent(12),BotStrategie().bauImportGeldPuffer(basis,bot))
        var stand=basis;val engine=StandardSpielEngine(false)
        repeat(8) {
            val preis = AussenhandelsAuswertung.gesamtpreis(stand, bot, Rohstoff.KOHLE, 1, AussenhandelsArt.IMPORT)
            stand=engine.anwenden(stand,SpielAktion.MitAuslandHandeln(bot,Rohstoff.KOHLE,1,preis,AussenhandelsArt.IMPORT)).getOrThrow().zustand
        }
        assertEquals(Geld.NULL,stand.spieler.first().geldkonto)
        assertEquals(8,stand.spieler.first().rohstoffe[Rohstoff.KOHLE])
    }
}
