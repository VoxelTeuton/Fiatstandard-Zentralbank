package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotImportBedarfTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private val hafen=KartenEcke(6,0)
    private fun basis(): SpielZustand {
        val hex=KartenHexagon(radius=3)
        return SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
            rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30,Rohstoff.SCHWEROEL to 30,Rohstoff.LEHM to 3)),
            Spieler(mensch,"Mensch")),rundenzähler=1,aktiverSpieler=bot,auslandskonto=Geld.mark(1000),
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            karte=Spielkarte(formatVersion=3,id="importbedarf",name="Importbedarf",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot),
                    EckBelegung(hafen,EckGebaeudeTyp.HAFEN,bot)),
                    kanten=(0..2).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke((it+1)*2,0))) })))
    }
    private fun import(s: SpielZustand,r: Rohstoff,q: Int=1)=SpielAktion.MitAuslandHandeln(bot,r,q,
        AussenhandelsAuswertung.gesamtpreis(s,bot,r,q,AussenhandelsArt.IMPORT),AussenhandelsArt.IMPORT)

    @Test fun importNurBeiBedarfFreiemAnschlussUndAusreichendemGeld() {
        val s=basis()
        assertEquals(1,KartenAuswertung.aussenhandelsHafenpunkte(s.karte!!,bot))
        val a=import(s,Rohstoff.BRETTER)
        val strategie=BotStrategie()
        for(profil in BotProfil.entries) {
            val p=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            assertEquals(a,strategie.entscheiden(p,bot,listOf(a,SpielAktion.ZugBeenden))!!.aktion)
        }
        val voll=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.BRETTER to 3)) else it })
        val getrennt=s.copy(karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(kanten=emptyList())))
        val ruine=s.copy(karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(ecken=s.karte!!.belegung.ecken.map {
            if(it.position==hafen) it.copy(zustand=BauwerkZustand.ZERSTOERT,besitzer=null) else it })))
        val arm=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.cent(1)) else it })
        for(p in listOf(voll,getrennt,ruine,arm))
            assertEquals(SpielAktion.ZugBeenden,strategie.entscheiden(p,bot,listOf(a,SpielAktion.ZugBeenden))!!.aktion)
        val zuViel=import(s,Rohstoff.BRETTER,4)
        assertEquals(SpielAktion.ZugBeenden,strategie.entscheiden(s,bot,listOf(zuViel,SpielAktion.ZugBeenden))!!.aktion)
    }

    @Test fun ausfuehrbaresGuenstigeresAngebotBleibtVorImportBevorzugt() {
        val s=basis().let { it.copy(naechsteAngebotsNummer=2,spieler=it.spieler.map { p -> if(p.id==mensch)
            p.copy(rohstoffe=mapOf(Rohstoff.BRETTER to 1)) else p },handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),mensch,bot,
            angeboteneRohstoffe=mapOf(Rohstoff.BRETTER to 1),geforderterGeldbetrag=Geld.mark(1),erstelltInZug=1,erstelltInRunde=1))) }
        val kaufen=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
        assertEquals(kaufen,BotStrategie().entscheiden(s,bot,listOf(import(s,Rohstoff.BRETTER),kaufen,SpielAktion.ZugBeenden))!!.aktion)
        StandardSpielEngine(false).anwenden(s,kaufen).getOrThrow()
    }

    @Test fun faelligeZahlungenBleibenAuchBeiFreiwilligenImportenGedeckt() {
        val anleihe=Anleihe(id=AnleiheId("pflicht"),emittent=bot,nennwert=Geld.mark(100),zinsBasispunkte=1000,laufzeitRunden=3,emissionsRunde=0)
        val engine=StandardSpielEngine(false)
        for ((konto,erlaubt) in listOf(Geld.cent(1050) to false,Geld.cent(1130) to false,Geld.cent(2130) to true)) {
            val s=basis().let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(geldkonto=konto) else p },
                anleihen=mapOf(anleihe.id to anleihe),bankAnleihen=listOf(anleihe.id),
                zugStatus=ZugStatus(1,bot,ZugPhase.Prozug)) }
            val begonnen=engine.anwenden(s,SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand
            assertEquals(Geld.mark(10),begonnen.zugStatus!!.prozug.verbindlichkeiten.single().betrag)
            val a=import(begonnen,Rohstoff.BRETTER)
            engine.pruefe(begonnen,a).getOrThrow()
            assertEquals(erlaubt,BotStrategie().entscheiden(begonnen,bot,listOf(a))!=null)
        }
    }

    @Test fun koordinatorImportiertEinsatzStattZusaetzlichFertigeWare() {
        val grund=basis()
        val karte=grund.karte!!
        val feld=karte.gelaendefelder.first { KartenAuswertung.transportWeg(karte,it.position,bot)?.anschlussStaerke==3 }.position
        val baufeld=karte.gelaendefelder.first { it.position!=feld &&
            KartenAuswertung.transportWeg(karte,it.position,bot)?.anschlussStaerke==3 }.position
        val s=grund.copy(marktpreise=grund.marktpreise+(Rohstoff.ZIEGEL to Geld.mark(10)),
            spieler=grund.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+mapOf(Rohstoff.LEHM to 0,Rohstoff.BRETTER to 3)) else it },
            karte=karte.copy(belegung=karte.belegung.copy(felder=karte.gelaendefelder.filter { it.position!=baufeld }.map {
                FeldBelegung(it.position,if(it.position==feld) FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER) else FeldAnlage.Geschaeftsbank) })))
        val sitzung=SpielSitzung(s)
        val bots=BotKoordinator(sitzung)
        var schritte=0
        while(sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0)<2 && schritte++<70) {
            if(sitzung.zustand.aktiverSpieler==bot) assertTrue(sitzung.botFortschritt.meldung,bots.schritt()) else {
                val zug=sitzung.zustand.zugStatus!!
                sitzung.aktionAnwenden(when {
                    !zug.prozug.begonnen -> SpielAktion.ProzugBeginnen(zug.zugId)
                    zug.phase==ZugPhase.Prozug -> SpielAktion.ProzugAbschliessen(zug.zugId)
                    else -> SpielAktion.ZugBeenden
                }).getOrThrow()
            }
        }
        val importe=sitzung.fachEreignisse.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.AuslandsHandel>()
            .filter { it.art==AussenhandelsArt.IMPORT }
        assertEquals(2,importe.filter { it.rohstoff==Rohstoff.LEHM }.sumOf { it.menge })
        assertTrue(importe.none { it.rohstoff==Rohstoff.ZIEGEL })
        assertTrue(sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0)>=2)
        assertFalse(sitzung.botFortschritt.pausiert)
        assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
    }

    @Test fun koordinatorImportiertBisZumBauUndStopptAnDerReserve() {
        for(profil in BotProfil.entries) {
            val s=basis().let { grund ->
                val karte=grund.karte!!
                val baufeld=karte.gelaendefelder.first { KartenAuswertung.transportWeg(karte,it.position,bot)?.anschlussStaerke==3 }.position
                grund.copy(spieler=grund.spieler.map { p -> if(p.id==bot) p.copy(botProfil=profil) else p },
                    karte=karte.copy(belegung=karte.belegung.copy(felder=karte.gelaendefelder.filter { it.position!=baufeld }
                        .map { FeldBelegung(it.position,FeldAnlage.Geschaeftsbank) })))
            }
            val sitzung=SpielSitzung(s)
            val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.aktiverSpieler==bot && schritte++<60) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(mensch,sitzung.zustand.aktiverSpieler)
            assertEquals(s.karte!!.belegung.felder.size+1,sitzung.zustand.karte!!.belegung.felder.size)
            val p=sitzung.zustand.spieler.first()
            // Der letzte erreichbare Bauplatz ist nun belegt: keine zweite
            // Holzbeschaffung fuer ein nicht mehr vorhandenes Bauziel.
            assertEquals(0,p.rohstoffe.getOrDefault(Rohstoff.BRETTER,0))
            assertEquals(0,p.rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0))
            val einfuhr=sitzung.fachEreignisse.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.AuslandsHandel>()
                .filter { it.art==AussenhandelsArt.IMPORT }
            assertTrue(einfuhr.isNotEmpty())
            assertEquals(3,einfuhr.filter { it.rohstoff==Rohstoff.BRETTER }.sumOf { it.menge })
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_IMPORT profil=$profil schritte=$schritte importe=${einfuhr.size} gebaeude=${sitzung.zustand.karte!!.belegung.felder.size}")
        }
    }
}
