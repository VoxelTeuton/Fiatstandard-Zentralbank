package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotStartKohleDeckungTest {
    @Test fun zweiErreichbareKohleflaechenKoennenNachDemKomplettenStartDieVerwaltungDecken() {
        val bot=SpielerId("bot"); val mensch=SpielerId("mensch")
        val links=KartenEcke(-8,0); val rechts=KartenEcke(8,0)
        val kohleLinks=angrenzendeFelder(links).first { it.ecken().any { e -> e.x < -8 } }
        val kohleRechts=angrenzendeFelder(rechts).filter { it.ecken().any { e -> e.x>8 } }.take(2)
        val kohle=(listOf(kohleLinks)+kohleRechts).toSet()
        val hex=KartenHexagon(radius=7)
        val ausstattung=mapOf(BauteilTyp.HAUPTBAHNHOF to 1,BauteilTyp.BAHNHOF to 1,BauteilTyp.EISENBAHNLINIE to 6,BauteilTyp.VIEHHOF to 1)
        val s=SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,
            rohstoffe=mapOf(Rohstoff.BRETTER to 6,Rohstoff.ZIEGEL to 4,Rohstoff.NAHRUNG to 10,Rohstoff.KOHLE to 10)),
            Spieler(mensch,"Mensch",rohstoffe=mapOf(Rohstoff.NAHRUNG to 10,Rohstoff.KOHLE to 10))),
            spielabschnitt=Spielabschnitt.RUNDE_NULL,rundeNullRestbestand=mapOf(bot to ausstattung,mensch to ausstattung),
            karte=Spielkarte(formatVersion=4,id="kohlezukunft",name="Kohlezukunft",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,if(it in kohle) GelaendeTyp.GEBIRGE else GelaendeTyp.EBENE) },
                vorkommen=kohle.map { RohstoffVorkommen(it,VorkommensArt.KOHLE) }))
        val erlaubt=BotAktionsAuswahl.erlaubteAktionen(s,bot).filter {
            it !is SpielAktion.HauptbahnhofPlatzieren || it.ecke in setOf(links,rechts) }
        val plan=requireNotNull(BotStartPlaner().planen(s,s.spieler.first(),erlaubt))
        assertEquals(SpielAktion.HauptbahnhofPlatzieren(bot,rechts),plan.aktion)
        val engine=StandardSpielEngine(false)
        var probe=s
        for(a in listOf(plan.aktion)+plan.folgePlan) probe=engine.anwenden(probe,a).getOrThrow().zustand
        assertTrue(probe.rundeNullRestbestand?.get(bot).orEmpty().values.all { it==0 })
        assertEquals(0,KartenAuswertung.abbauErtrag(probe.karte!!,bot).getOrDefault(Rohstoff.KOHLE,0))
        assertEquals(10,probe.spieler.first().rohstoffe[Rohstoff.KOHLE])
        val menschPlan=requireNotNull(BotStartPlaner().planen(probe,probe.spieler.last(),BotAktionsAuswahl.erlaubteAktionen(probe,mensch)))
        for(a in listOf(menschPlan.aktion)+menschPlan.folgePlan) probe=engine.anwenden(probe,a).getOrThrow().zustand
        assertEquals(Spielabschnitt.REGULAER,probe.spielabschnitt)
        assertEquals(bot,probe.aktiverSpieler)
        fun prozugAbwickeln() {
            val zug=probe.zugStatus!!.zugId
            probe=engine.anwenden(probe,SpielAktion.ProzugBeginnen(zug)).getOrThrow().zustand
            val pflichten=probe.zugStatus!!.prozug.verwaltungsVerpflichtungen
            for(pflicht in pflichten) if(pflicht.id !in probe.zugStatus!!.prozug.versorgteStandorte)
                probe=engine.anwenden(probe,SpielAktion.VerwaltungsstandortVersorgen(zug,pflicht.id.ecke)).getOrThrow().zustand
            probe=engine.anwenden(probe,SpielAktion.ProzugAbschliessen(zug)).getOrThrow().zustand
        }
        prozugAbwickeln()
        for(feld in kohleRechts) probe=engine.anwenden(probe,SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE))).getOrThrow().zustand
        assertEquals(6,KartenAuswertung.abbauErtrag(probe.karte!!,bot)[Rohstoff.KOHLE])
        val bedarf=KartenAuswertung.verwaltungsStandorte(probe.karte!!,bot).sumOf { it.bedarf.getOrDefault(Rohstoff.KOHLE,0) }
        assertEquals(4,bedarf)
        val bestand=probe.spieler.first().rohstoffe.getOrDefault(Rohstoff.KOHLE,0)
        probe=engine.anwenden(probe,SpielAktion.ZugBeenden).getOrThrow().zustand
        prozugAbwickeln()
        probe=engine.anwenden(probe,SpielAktion.ZugBeenden).getOrThrow().zustand
        prozugAbwickeln()
        assertEquals(bestand+2,probe.spieler.first().rohstoffe[Rohstoff.KOHLE])
        assertTrue(probe.ausgeschiedeneSpieler.isEmpty())
        println("BOT_START_KOHLE standort=$rechts ertrag=6 bedarf=4 kohlezuwachs=2")
    }
}
