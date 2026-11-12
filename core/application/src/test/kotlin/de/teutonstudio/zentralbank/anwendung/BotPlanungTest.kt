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
        assertEquals(mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.HOLZ to 3),KartenAuswertung.abbauErtrag(geladen.zustand.karte!!,id))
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
