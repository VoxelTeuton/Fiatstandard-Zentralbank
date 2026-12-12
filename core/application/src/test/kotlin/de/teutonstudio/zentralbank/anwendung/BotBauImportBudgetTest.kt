package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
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
            rohstoffe=mapOf(Rohstoff.HOLZ to 2,Rohstoff.ZIEGEL to 2,Rohstoff.NAHRUNG to 30,Rohstoff.SCHWEROEL to 30)),
            Spieler(partner,"Partner",rohstoffe=mapOf(Rohstoff.HOLZ to 1))),rundenzähler=1,aktiverSpieler=bot,
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },auslandskonto=Geld.mark(1000),
            karte=Spielkarte(formatVersion=4,id="bauimportbudget",name="Bauimportbudget",hexagon=hex,
                gelaendefelder=hex.felder().filter { it.ecken().all { e -> e.x<=6 } }.map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot),
                    EckBelegung(KartenEcke(6,0),EckGebaeudeTyp.HAFEN,bot)),
                    kanten=(0..2).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke(it*2+2,0))) })))
    }
    private fun holz()=SpielAktion.MitAuslandHandeln(bot,Rohstoff.HOLZ,1,Geld.cent(130),AussenhandelsArt.IMPORT)
    @Test fun freiwilligerBaustoffimportLaesstGeldFuerZweiFehlendeKohlezyklenUebrig() {
        for(profil in BotProfil.entries) for((geld,kaufen) in listOf(880 to false,910 to true)) {
            val s=start(Geld.cent(geld.toLong())).let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(botProfil=profil) else p }) }
            StandardSpielEngine(false).anwenden(s,holz()).getOrThrow()
            assertEquals(if(kaufen) holz() else SpielAktion.ZugBeenden,
                BotStrategie().entscheiden(s,bot,listOf(holz(),SpielAktion.ZugBeenden))!!.aktion)
        }
    }
    @Test fun bezahlteInlandswareHatDieselbeLiquiditaetsgrenze() {
        val s=start(Geld.cent(880)).copy(naechsteAngebotsNummer=2,handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),partner,bot,
            angeboteneRohstoffe=mapOf(Rohstoff.HOLZ to 1),geforderterGeldbetrag=Geld.cent(130),erstelltInZug=1,erstelltInRunde=1)))
        val a=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(s,bot,listOf(a,SpielAktion.ZugBeenden))!!.aktion)
    }
    @Test fun versorgungswareGeschenkeUndVorhandeneDeckungBleibenMoeglich() {
        val s=start(Geld.cent(130));val strategie=BotStrategie()
        val gedeckt=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.KOHLE to 6)) else it })
        assertEquals(Geld.NULL,strategie.bauImportGeldPuffer(gedeckt,bot))
        assertEquals(holz(),strategie.entscheiden(gedeckt,bot,listOf(holz(),SpielAktion.ZugBeenden))!!.aktion)
        val unbekannt=s.copy(marktpreise=s.marktpreise-Rohstoff.KOHLE)
        assertEquals(Geld.NULL,strategie.bauImportGeldPuffer(unbekannt,bot))
        val geschenk=s.copy(naechsteAngebotsNummer=2,handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),partner,bot,
            angeboteneRohstoffe=mapOf(Rohstoff.HOLZ to 1),erstelltInZug=1,erstelltInRunde=1)))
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
        for((cent,erlaubt) in listOf(1429 to false,1430 to true)) {
            val s=start(Geld.cent(cent.toLong())).let { basis -> basis.copy(spieler=basis.spieler.map {
                if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+mapOf(Rohstoff.HOLZ to 0,Rohstoff.ZIEGEL to 0)) else it }) }
            assertEquals(if(erlaubt) holz() else SpielAktion.ZugBeenden,
                BotStrategie().entscheiden(s,bot,listOf(holz(),SpielAktion.ZugBeenden))!!.aktion)
        }
    }
    @Test fun importpufferDecktAuchDieCentAufrundungDerEinzelimporte() {
        val basis=start(Geld.cent(12)).let { it.copy(marktpreise=it.marktpreise+(Rohstoff.KOHLE to Geld.cent(1))) }
        assertEquals(Geld.cent(12),BotStrategie().bauImportGeldPuffer(basis,bot))
        var stand=basis;val engine=StandardSpielEngine(false)
        repeat(6) {
            stand=engine.anwenden(stand,SpielAktion.MitAuslandHandeln(bot,Rohstoff.KOHLE,1,Geld.cent(2),AussenhandelsArt.IMPORT)).getOrThrow().zustand
        }
        assertEquals(Geld.NULL,stand.spieler.first().geldkonto)
        assertEquals(6,stand.spieler.first().rohstoffe[Rohstoff.KOHLE])
    }
}
