package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import org.junit.Assert.*
import org.junit.Test

class BotPlanungTest {
    private val id = SpielerId("bot")
    private val fremd = SpielerId("fremd")
    private val engine = StandardSpielEngine(false)
    private fun karte(radius: Int = 5): Spielkarte {
        val hex = KartenHexagon(radius = radius)
        return Spielkarte(formatVersion = 3, id = "planung", name = "Planung", hexagon = hex,
            gelaendefelder = hex.felder().map { GelaendeFeld(it,
                if (it.haelfte == DreieckHaelfte.OBEN) GelaendeTyp.WALD else GelaendeTyp.EBENE) })
    }
    private fun regulaer() = SpielZustand(spieler = listOf(Spieler(id,"Bot",
        steuerung = SpielerSteuerung.BOT, botProfil = BotProfil.AGGRESSIV,
        rohstoffe = Rohstoff.entries.associateWith { 20 }), Spieler(fremd,"Fremd")),
        karte = karte().let { it.copy(belegung = KartenBelegung(ecken = listOf(
            EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,id)))) },
        zugStatus = ZugStatus(1,id,ZugPhase.Epizug,ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))

    @Test fun keineInvestitionInUnangeschlosseneAnlage() {
        val s = regulaer()
        val felder = s.karte!!.gelaendefelder.filter { it.gelaende == GelaendeTyp.EBENE }
        val fern = felder.first { KartenAuswertung.transportWeg(s.karte!!,it.position,id) == null }.position
        val nah = felder.first { KartenAuswertung.transportWeg(s.karte!!,it.position,id) != null }.position
        fun bau(f: KartenFeld) = SpielAktion.AnlageErrichten(id,f,FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF))
        assertTrue(engine.pruefe(s,bau(fern)).isSuccess)
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(s,id,listOf(bau(fern),SpielAktion.ZugBeenden))!!.aktion)
        assertEquals(bau(nah),BotStrategie().entscheiden(s,id,listOf(bau(fern),bau(nah),SpielAktion.ZugBeenden))!!.aktion)
    }

    @Test fun startPlantDieGanzeKombinationUndLaedtDieRestfolge() {
        val k = karte()
        val links = KartenEcke(-6,0); val rechts = KartenEcke(6,0)
        val wald = KartenAuswertung.felderImEinzugsgebiet(k,rechts,3).first()
        val nurRechtsWald = k.copy(gelaendefelder = k.gelaendefelder.map {
            it.copy(gelaende = if(it.position == wald) GelaendeTyp.WALD else GelaendeTyp.EBENE)
        })
        val s = SpielZustand(spieler=listOf(Spieler(id,"Bot",steuerung=SpielerSteuerung.BOT)),
            karte=nurRechtsWald,spielabschnitt=Spielabschnitt.RUNDE_NULL,
            rundeNullRestbestand=mapOf(id to mapOf(BauteilTyp.HAUPTBAHNHOF to 1,BauteilTyp.VIEHHOF to 1,BauteilTyp.FOERSTER to 1)))
        val auswahl=listOf(SpielAktion.HauptbahnhofPlatzieren(id,links),SpielAktion.HauptbahnhofPlatzieren(id,rechts))
        val plan=BotStrategie().entscheiden(s,id,auswahl)!!
        assertEquals(plan,BotStrategie().entscheiden(s,id,auswahl))
        assertEquals(auswahl[1],plan.aktion)
        assertEquals(2,plan.folgePlan.size)
        val sitzung=SpielSitzung(s)
        sitzung.aktionAnwenden(plan.aktion).getOrThrow()
        val phase="${sitzung.zustand.rundenzähler}:${sitzung.zustand.aktiverSpieler}:${sitzung.zustand.zugStatus?.zugId}:${sitzung.zustand.zugStatus?.phase}:${sitzung.zustand.spielabschnitt}"
        sitzung.botFortschritt=BotFortschritt(phase=phase,bauPlan=plan.folgePlan)
        val geladen=Json.decodeFromString<GespeichertesSpiel>(Json.encodeToString(sitzung.alsGespeichertesSpiel(1))).sitzung()
        assertEquals(plan.folgePlan,geladen.botFortschritt.bauPlan)
        val bots=BotKoordinator(geladen)
        assertTrue(bots.schritt());assertTrue(bots.schritt())
        assertEquals(Spielabschnitt.REGULAER,geladen.zustand.spielabschnitt)
        assertEquals(mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.STAMM to 3),KartenAuswertung.abbauErtrag(geladen.zustand.karte!!,id))
    }

    @Test fun neueVerwaltungOhneVersorgungsreserveWirdNichtGebaut() {
        val basis=regulaer()
        val s=basis.copy(spieler=basis.spieler.map { p -> if(p.id==id) p.copy(rohstoffe=p.rohstoffe +
            mapOf(Rohstoff.NAHRUNG to 0,Rohstoff.KOHLE to 0)) else p })
        val e=KartenEcke(6,0)
        val k=s.karte!!.copy(belegung=s.karte!!.belegung.copy(kanten=listOf(
            KantenBelegung(KartenKante.zwischen(KartenEcke(0,0),KartenEcke(2,0))),
            KantenBelegung(KartenKante.zwischen(KartenEcke(2,0),KartenEcke(4,0))),
            KantenBelegung(KartenKante.zwischen(KartenEcke(4,0),e)))))
        val bau=SpielAktion.EckGebaeudeBauen(id,e,EckGebaeudeTyp.BAHNHOF)
        assertTrue(engine.pruefe(s.copy(karte=k),bau).isSuccess)
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(s.copy(karte=k),id,listOf(bau,SpielAktion.ZugBeenden))!!.aktion)
    }

    @Test fun restbestandUndNaechsterAbbauDeckenGemeinsamDieNaechsteVerwaltung() {
        val basis=regulaer()
        val hafen=KartenEcke(6,0)
        val karte=basis.karte!!.copy(belegung=basis.karte!!.belegung.copy(
            ecken=basis.karte!!.belegung.ecken+EckBelegung(hafen,EckGebaeudeTyp.HAFEN,id),
            kanten=listOf(KantenBelegung(KartenKante.zwischen(KartenEcke(0,0),KartenEcke(2,0))),
                KantenBelegung(KartenKante.zwischen(KartenEcke(2,0),KartenEcke(4,0))),
                KantenBelegung(KartenKante.zwischen(KartenEcke(4,0),hafen)))))
        val s=basis.copy(rundenzähler=1,karte=karte,spieler=basis.spieler.map { if(it.id==id)
            it.copy(rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to 2)) else it })
        val feld=karte.gelaendefelder.first { it.gelaende==GelaendeTyp.EBENE &&
            KartenAuswertung.transportWeg(karte,it.position,id)?.anschlussStaerke==3 }.position
        val bau=SpielAktion.AnlageErrichten(id,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF))
        engine.pruefe(s,bau).getOrThrow()
        assertEquals(bau,BotStrategie().entscheiden(s,id,listOf(bau,SpielAktion.ZugBeenden))!!.aktion)
        var probe=engine.anwenden(s,bau).getOrThrow().zustand
        assertEquals(2,probe.spieler.first().rohstoffe[Rohstoff.NAHRUNG])
        assertEquals(3,KartenAuswertung.abbauErtrag(probe.karte!!,id)[Rohstoff.NAHRUNG])
        for(aktion in listOf(SpielAktion.ZugBeenden,SpielAktion.ProzugBeginnen(2),
            SpielAktion.ProzugAbschliessen(2),SpielAktion.ZugBeenden,SpielAktion.ProzugBeginnen(3)))
            probe=engine.anwenden(probe,aktion).getOrThrow().zustand
        assertEquals(id,probe.aktiverSpieler)
        assertEquals(2,probe.spieler.first().rohstoffe[Rohstoff.NAHRUNG])
        for(ecke in listOf(KartenEcke(0,0),hafen)) probe=engine.anwenden(probe,
            SpielAktion.VerwaltungsstandortVersorgen(3,ecke)).getOrThrow().zustand
        assertEquals(1,probe.spieler.first().rohstoffe[Rohstoff.NAHRUNG])
        engine.anwenden(probe,SpielAktion.ProzugAbschliessen(3)).getOrThrow()
        val zuWenig=s.copy(spieler=s.spieler.map { if(it.id==id) it.copy(rohstoffe=it.rohstoffe+mapOf(Rohstoff.NAHRUNG to 0,Rohstoff.BRETTER to 3)) else it })
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(zuWenig,id,listOf(bau,SpielAktion.ZugBeenden))!!.aktion)
    }

    @Test fun zweiBezahlbareViehoefeKoennenDieVersorgungGemeinsamSichern() {
        val basis=regulaer()
        val haefen=listOf(KartenEcke(-6,0),KartenEcke(6,0))
        val k=basis.karte!!.copy(belegung=basis.karte!!.belegung.copy(
            ecken=basis.karte!!.belegung.ecken+haefen.map { EckBelegung(it,EckGebaeudeTyp.HAFEN,id) },
            kanten=(-3..2).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke((it+1)*2,0))) }))
        val s=basis.copy(rundenzähler=1,karte=k,spieler=basis.spieler.map { if(it.id==id)
            it.copy(rohstoffe=it.rohstoffe+mapOf(Rohstoff.NAHRUNG to 1,Rohstoff.BRETTER to 6,Rohstoff.ZIEGEL to 4)) else it })
        fun bauoptionen(stand: SpielZustand)=BotAktionsAuswahl.erlaubteAktionen(stand,id)
            .filter { it is SpielAktion.AnlageErrichten && it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF) || it==SpielAktion.ZugBeenden }
        val erste=BotStrategie().entscheiden(s,id,bauoptionen(s))!!
        assertTrue(erste.begruendung,erste.begruendung.contains("zweite Abbauanlage"))
        var probe=engine.anwenden(s,erste.aktion).getOrThrow().zustand
        val zweite=BotStrategie().entscheiden(probe,id,bauoptionen(probe))!!
        assertTrue(zweite.aktion is SpielAktion.AnlageErrichten)
        probe=engine.anwenden(probe,zweite.aktion).getOrThrow().zustand
        assertEquals(0,probe.spieler.first().rohstoffe.getOrDefault(Rohstoff.BRETTER,0))
        assertEquals(0,probe.spieler.first().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0))
        for(aktion in listOf(SpielAktion.ZugBeenden,SpielAktion.ProzugBeginnen(2),SpielAktion.ProzugAbschliessen(2),
            SpielAktion.ZugBeenden,SpielAktion.ProzugBeginnen(3))) probe=engine.anwenden(probe,aktion).getOrThrow().zustand
        for(ecke in listOf(KartenEcke(0,0))+haefen) probe=engine.anwenden(probe,
            SpielAktion.VerwaltungsstandortVersorgen(3,ecke)).getOrThrow().zustand
        engine.anwenden(probe,SpielAktion.ProzugAbschliessen(3)).getOrThrow()
        for((bretter,ziegel) in listOf(5 to 4,6 to 3)) {
            val knapp=s.copy(spieler=s.spieler.map { if(it.id==id) it.copy(rohstoffe=it.rohstoffe+
                mapOf(Rohstoff.BRETTER to bretter,Rohstoff.ZIEGEL to ziegel)) else it })
            assertEquals("Budget Bretter=$bretter Ziegel=$ziegel",SpielAktion.ZugBeenden,
                BotStrategie().entscheiden(knapp,id,bauoptionen(knapp))!!.aktion)
        }
    }

    @Test fun handelBewahrtMaterialFuerNachgespielteVersorgungsBaufolge() {
        val basis=regulaer()
        val haefen=listOf(KartenEcke(-6,0),KartenEcke(6,0))
        val k=basis.karte!!.copy(belegung=basis.karte!!.belegung.copy(
            ecken=basis.karte!!.belegung.ecken+haefen.map { EckBelegung(it,EckGebaeudeTyp.HAFEN,id) },
            kanten=(-3..2).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke((it+1)*2,0))) }))
        for (profil in BotProfil.entries) {
            val s=basis.copy(rundenzähler=1,karte=k,spieler=basis.spieler.map { if(it.id==id)
                it.copy(botProfil=profil,rohstoffe=it.rohstoffe+mapOf(Rohstoff.NAHRUNG to 1,Rohstoff.BRETTER to 7,Rohstoff.ZIEGEL to 4)) else it.copy(geldkonto=Geld.mark(100)) })
            val reserve=BotStrategie().reserve(s,id)
            assertEquals(6,reserve[Rohstoff.BRETTER]); assertEquals(4,reserve[Rohstoff.ZIEGEL])
            val nahrungsPflicht=KartenAuswertung.verwaltungsStandorte(k,id).sumOf { it.bedarf.getOrDefault(Rohstoff.NAHRUNG,0) }
            var prozug=s.copy(spieler=s.spieler.map { if(it.id==id) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to nahrungsPflicht+1)) else it },
                zugStatus=ZugStatus(1,id,ZugPhase.Prozug))
            prozug=engine.anwenden(prozug,SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand
            for(ecke in listOf(KartenEcke(0,0))+haefen) prozug=engine.anwenden(prozug,
                SpielAktion.VerwaltungsstandortVersorgen(1,ecke)).getOrThrow().zustand
            assertEquals(1,prozug.spieler.first().rohstoffe[Rohstoff.NAHRUNG])
            for (ausgang in listOf(s,prozug)) for ((ware,menge,erlaubt) in listOf(Triple(Rohstoff.BRETTER,1,true),Triple(Rohstoff.BRETTER,2,false),Triple(Rohstoff.ZIEGEL,1,false))) {
                val angebot=HandelsAngebot(HandelsAngebotId(1),fremd,id,
                    geforderteRohstoffe=mapOf(ware to menge),angebotenerGeldbetrag=Geld.mark(menge.toLong()),erstelltInZug=1,erstelltInRunde=1)
                val stand=ausgang.copy(handelsAngebote=listOf(angebot),naechsteAngebotsNummer=2,
                    marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) })
                val verkauf=SpielAktion.HandelsangebotAnnehmen(id,angebot.id)
                engine.anwenden(stand,verkauf).getOrThrow()
                val weiter=if(ausgang.zugStatus!!.phase==ZugPhase.Prozug) SpielAktion.ProzugAbschliessen(1) else SpielAktion.ZugBeenden
                assertEquals("$profil ${ausgang.zugStatus!!.phase} $ware $menge",if(erlaubt) verkauf else weiter,
                    BotStrategie().entscheiden(stand,id,listOf(verkauf,weiter))!!.aktion)
            }
            val knapp=s.copy(spieler=s.spieler.map { if(it.id==id) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.BRETTER to 5)) else it })
            assertEquals("Unbezahlbare Folge erzeugt keine Sechserreserve",3,BotStrategie().reserve(knapp,id)[Rohstoff.BRETTER])
            val bau=BotStrategie().entscheiden(s,id,BotAktionsAuswahl.erlaubteAktionen(s,id)
                .filter { it is SpielAktion.AnlageErrichten || it==SpielAktion.ZugBeenden })!!.aktion
            val nachBau=engine.anwenden(s,bau).getOrThrow().zustand
            assertEquals(3,BotStrategie().reserve(nachBau,id)[Rohstoff.BRETTER])
            assertEquals(2,BotStrategie().reserve(nachBau,id)[Rohstoff.ZIEGEL])
        }
    }

    @Test fun schieneSchliesstEineEchteProduktionslueckeStattZiellosWeiterzubauen() {
        val s=regulaer()
        val ziel=KartenEcke(6,0)
        val k=s.karte!!.copy(belegung=s.karte!!.belegung.copy(
            ecken=s.karte!!.belegung.ecken+EckBelegung(ziel,EckGebaeudeTyp.BAHNHOF,id),
            kanten=listOf(KantenBelegung(KartenKante.zwischen(KartenEcke(0,0),KartenEcke(2,0))),
                KantenBelegung(KartenKante.zwischen(KartenEcke(2,0),KartenEcke(4,0))))))
        val feld=angrenzendeFelder(ziel).first { k.landNachPosition[it]==GelaendeTyp.EBENE &&
            KartenAuswertung.transportWeg(k,it,id)==null }
        val mitAnlage=k.copy(belegung=k.belegung.copy(felder=listOf(
            FeldBelegung(feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF)))))
        val aktion=SpielAktion.SchieneBauen(id,KartenKante.zwischen(KartenEcke(4,0),ziel))
        assertTrue(engine.pruefe(s.copy(karte=mitAnlage),aktion).isSuccess)
        assertEquals(aktion,BotStrategie().entscheiden(s.copy(karte=mitAnlage),id,listOf(aktion,SpielAktion.ZugBeenden))!!.aktion)
    }

    @Test fun aggressiveVorbereitungVerlangtTreibstoffFuerEinenWirklichenAngriff() {
        val basis=regulaer()
        val gleis=KartenKante.zwischen(KartenEcke(0,0),KartenEcke(2,0))
        val k=basis.karte!!.copy(belegung=basis.karte!!.belegung.copy(
            ecken=basis.karte!!.belegung.ecken+EckBelegung(KartenEcke(6,0),EckGebaeudeTyp.HAUPTBAHNHOF,fremd),
            kanten=listOf(KantenBelegung(gleis))))
        val bau=SpielAktion.KriegsEinheitBauen(id,KriegsEinheitTyp.PANZER,gleis)
        fun stand(diesel:Int)=basis.copy(karte=k,spieler=basis.spieler.map { p ->
            if(p.id==id)p.copy(rohstoffe=p.rohstoffe + (Rohstoff.DIESEL to diesel))else p })
        assertTrue(engine.pruefe(stand(2),bau).isSuccess)
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(stand(2),id,listOf(bau,SpielAktion.ZugBeenden))!!.aktion)
        assertEquals(bau,BotStrategie().entscheiden(stand(20),id,listOf(bau,SpielAktion.ZugBeenden))!!.aktion)
    }

    @Test fun verarbeitungsanlageOhneVerfuegbareEinsatzstoffeWirdNichtGebaut() {
        val basis=regulaer()
        val s=basis.copy(spieler=basis.spieler.map { p -> if(p.id==id)p.copy(
            rohstoffe=p.rohstoffe + mapOf(Rohstoff.EISEN to 0,Rohstoff.KOHLE to 0))else p })
        val feld=angrenzendeFelder(KartenEcke(0,0)).first()
        val bau=SpielAktion.AnlageErrichten(id,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.STAHLFABRIK))
        assertTrue(engine.pruefe(s,bau).isSuccess)
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(s,id,listOf(bau,SpielAktion.ZugBeenden))!!.aktion)
    }

    @Test fun waffenstillstandFuehrtNichtZurErneutenKriegserklaerung() {
        val s=regulaer().copy(konflikte=setOf(Konflikt(id,fremd,
            status=KriegsStatus.BEENDET,waffenstillstaende=setOf(SpielerPaar.aus(id,fremd)))))
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(s,id,
            listOf(SpielAktion.KriegErklaeren(id,fremd),SpielAktion.ZugBeenden))!!.aktion)
    }
}
