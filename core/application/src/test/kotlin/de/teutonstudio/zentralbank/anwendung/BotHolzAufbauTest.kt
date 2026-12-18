package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotHolzAufbauTest {
    private val bot=SpielerId("aufbau")
    private val partner=SpielerId("partner")
    private val wald=angrenzendeFelder(KartenEcke(0,0)).first()
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=6)
        return SpielZustand(spieler=listOf(
            Spieler(partner,"Partner",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
                rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30)),
            Spieler(bot,"Aufbau",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
                rohstoffe=mapOf(Rohstoff.NAHRUNG to 6,Rohstoff.KOHLE to 6,Rohstoff.BRETTER to 6,Rohstoff.ZIEGEL to 6))),
            rundenzähler=1,aktiverSpieler=partner,
            zugStatus=ZugStatus(1,partner,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            karte=Spielkarte(formatVersion=3,id="holzaufbau",name="Holzaufbau",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,if(it==wald) GelaendeTyp.WALD else GelaendeTyp.EBENE) },
                belegung=KartenBelegung(felder=listOf(FeldBelegung(angrenzendeFelder(KartenEcke(0,0)).last(),
                    FeldAnlage.Wirtschaftsregion(BauteilTyp.SCHREINER))), ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot),
                    EckBelegung(KartenEcke(8,0),EckGebaeudeTyp.HAUPTBAHNHOF,partner)))))
    }
    @Test fun schuetztBezahlbarenHolzaufbauVorVerkaufImFremdenZug() {
        val basis=start()
        for(profil in BotProfil.entries) {
            val angebot=HandelsAngebot(HandelsAngebotId(1),partner,bot,geforderteRohstoffe=mapOf(Rohstoff.BRETTER to 3),
                angebotenerGeldbetrag=Geld.mark(3),erstelltInZug=1,erstelltInRunde=1)
            val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it },
                handelsAngebote=listOf(angebot),naechsteAngebotsNummer=2)
            val strategie=BotStrategie()
            val reserve=strategie.reserve(s,bot)
            assertEquals(6,reserve[Rohstoff.BRETTER]); assertEquals(6,reserve[Rohstoff.ZIEGEL])
            val annehmen=SpielAktion.HandelsangebotAnnehmen(bot,angebot.id)
            assertNotEquals(annehmen,strategie.entscheiden(s,bot,listOf(annehmen,SpielAktion.HandelsangebotAblehnen(bot,angebot.id)))?.aktion)
            assertEquals(6,s.spieler.single { it.id==bot }.rohstoffe[Rohstoff.BRETTER])
            assertTrue(KartenAuswertung.abbauErtrag(s.karte!!,bot).isEmpty())
        }
    }
    @Test fun ohneWaldOderBaustoffeOderVersorgbarenProzugWirdKeinZweibauVersprochen() {
        val s=start(); val k=s.karte!!
        val ohneWald=s.copy(karte=k.copy(gelaendefelder=k.gelaendefelder.map { it.copy(gelaende=GelaendeTyp.EBENE) }))
        val ohneMaterial=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.BRETTER to 3)) else it })
        val ohneNahrung=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to 0)) else it })
        val ohneFolgeZiegel=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.ZIEGEL to 4)) else it })
        for(stand in listOf(ohneWald,ohneMaterial,ohneNahrung,ohneFolgeZiegel))
            assertTrue(BotBauPlaner(stand,stand.spieler.single { it.id==bot }).holzAufbauReserve().isEmpty())
    }
    @Test fun zusaetzlichesHolzGibtNurDenUeberschussZumVerkaufFrei() {
        val basis=start()
        for(menge in listOf(3,6)) {
            val angebot=HandelsAngebot(HandelsAngebotId(1),partner,bot,geforderteRohstoffe=mapOf(Rohstoff.BRETTER to menge),
                angebotenerGeldbetrag=Geld.mark(menge.toLong()),erstelltInZug=1,erstelltInRunde=1)
            val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.BRETTER to 9)) else it },
                handelsAngebote=listOf(angebot),naechsteAngebotsNummer=2)
            val annehmen=SpielAktion.HandelsangebotAnnehmen(bot,angebot.id)
            val e=BotStrategie().entscheiden(s,bot,listOf(annehmen,SpielAktion.HandelsangebotAblehnen(bot,angebot.id)))
            assertEquals(menge==3,e?.aktion==annehmen)
        }
    }
    @Test fun vorhandenerLehmBegruendetFruehenZiegelbedarfFuerDenSpaeterenErstenBrenner() {
        val basis=start()
        val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.LEHM to 3)) else it })
        val reserve=BotStrategie().reserve(s,bot)
        assertEquals(6,reserve[Rohstoff.BRETTER])
        assertEquals(8,reserve[Rohstoff.ZIEGEL])
        assertEquals(3,reserve[Rohstoff.LEHM])
        assertEquals(6,BotStrategie().reserve(basis,bot)[Rohstoff.ZIEGEL])
        assertEquals(6,s.spieler.last().rohstoffe[Rohstoff.ZIEGEL])
        assertTrue(KartenAuswertung.abbauErtrag(s.karte!!,bot).isEmpty())
    }
    @Test fun beschaffteBrennerZiegelBleibenNachFoersterUndKohlemineGeschuetzt() {
        val basis=start()
        var s=basis.copy(aktiverSpieler=bot,zugStatus=ZugStatus(2,bot,ZugPhase.Prozug),
            spieler=basis.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+mapOf(Rohstoff.LEHM to 3,Rohstoff.ZIEGEL to 8)) else it })
        val engine=StandardSpielEngine(false)
        s=engine.anwenden(s,SpielAktion.ProzugBeginnen(2)).getOrThrow().zustand
        s=engine.anwenden(s,SpielAktion.VerwaltungsstandortVersorgen(2,KartenEcke(0,0))).getOrThrow().zustand
        s=engine.anwenden(s,SpielAktion.ProzugAbschliessen(2)).getOrThrow().zustand
        val mine=angrenzendeFelder(KartenEcke(0,0)).first { it!=wald }
        for((feld,typ) in listOf(wald to BauteilTyp.FOERSTER,mine to BauteilTyp.KOHLEMINE))
            s=engine.anwenden(s,SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(typ))).getOrThrow().zustand
        assertEquals(4,s.spieler.last().rohstoffe[Rohstoff.ZIEGEL])
        assertEquals(4,BotStrategie().reserve(s,bot)[Rohstoff.ZIEGEL])
        assertEquals(3,BotStrategie().reserve(s,bot)[Rohstoff.LEHM])
    }
    @Test fun ohneViertenBauplatzEntstehtKeinBedarfFuerEinenBrenner() {
        val basis=start(); val k=basis.karte!!
        val frei=angrenzendeFelder(KartenEcke(0,0)).filter { it!=wald }.take(2).toSet()+wald
        val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.LEHM to 3)) else it },
            karte=k.copy(belegung=k.belegung.copy(felder=k.landNachPosition.keys.filter { it !in frei }
                .map { k.belegung.felderNachPosition[it] ?: FeldBelegung(it,FeldAnlage.Geschaeftsbank) })))
        val reserve=BotStrategie().reserve(s,bot)
        assertEquals(6,reserve[Rohstoff.ZIEGEL])
        assertEquals(0,reserve.getOrDefault(Rohstoff.LEHM,0))
    }
    @Test fun echteHolzproduktionFinanziertFehlendeVersorgungImFolgezug() {
        for(profil in BotProfil.entries) {
            val basis=start()
            val s=basis.copy(aktiverSpieler=bot,zugStatus=ZugStatus(2,bot,ZugPhase.Prozug),
                spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.rundenzähler<4 && sitzung.zustand.ergebnis==null && schritte++<150)
                assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
            val ertrag=KartenAuswertung.abbauErtrag(sitzung.zustand.karte!!,bot)
            for(r in listOf(Rohstoff.STAMM,Rohstoff.NAHRUNG,Rohstoff.KOHLE)) assertTrue("$profil/$r: $ertrag",ertrag.getOrDefault(r,0)>=3)
            assertEquals(FeldAnlage.Wirtschaftsregion(BauteilTyp.FOERSTER),sitzung.zustand.karte!!.belegung.felderNachPosition[wald]?.anlage)
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_BRETTERAUFBAU profil=$profil schritte=$schritte runde=${sitzung.zustand.rundenzähler} ertrag=$ertrag")
        }
    }
}
