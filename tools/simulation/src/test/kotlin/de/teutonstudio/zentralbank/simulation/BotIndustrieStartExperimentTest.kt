package de.teutonstudio.zentralbank.simulation

import de.teutonstudio.zentralbank.anwendung.*
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

/** Kontrollierter Startversuch; die drei Startentscheidungen sind bewusst vorgegeben. */
class BotIndustrieStartExperimentTest {
    @Test fun frueherBrennerMitGekaufterUebergangskohleWirdMitEchterEngineErprobt() {
        for(seed in listOf(42L,43L)) {
            val roh=SzenarioKatalog.szenario("generiert-wirtschaft-3").startzustand(seed)
            val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,
                botProfil=BotProfil.entries[(i+(seed%3).toInt())%BotProfil.entries.size]) })
            val id=start.spieler.first().id; val lieferant=start.spieler[1].id
            val engine=StandardSpielEngine(false)
            val strategie=BotStrategie()
            val verlauf=mutableListOf<SpielEreignis>()
            var s=start
            fun anwenden(a: SpielAktion) {
                val schritt=engine.anwenden(s,a).getOrThrow(); s=schritt.zustand; verlauf+=schritt.ereignisse
            }
            val zug=s.zugStatus!!.zugId
            anwenden(SpielAktion.ProzugBeginnen(zug))
            for(pflicht in s.zugStatus!!.prozug.verwaltungsVerpflichtungen)
                if(pflicht.id !in s.zugStatus!!.prozug.versorgteStandorte)
                    anwenden(SpielAktion.VerwaltungsstandortVersorgen(zug,pflicht.id.ecke))
            anwenden(SpielAktion.ProzugAbschliessen(zug))
            val preis=BotPreisAuswertung.fairerGesamtpreis(s,id,Rohstoff.KOHLE,3)!!
            anwenden(SpielAktion.HandelsangebotErstellen(id,lieferant,
                geforderteRohstoffe=mapOf(Rohstoff.KOHLE to 3),angebotenerGeldbetrag=preis))
            val angebot=s.handelsAngebote.last()
            val annahme=SpielAktion.HandelsangebotAnnehmen(lieferant,angebot.id)
            assertEquals(annahme,strategie.entscheiden(s,lieferant,listOf(annahme,
                SpielAktion.HandelsangebotAblehnen(lieferant,angebot.id)))!!.aktion)
            anwenden(annahme)
            for(typ in listOf(BauteilTyp.SCHREINER,BauteilTyp.ZIEGELBRENNER)) {
                val bauten=AktionsAuswertung
                    .erlaubteAktionenVomTyp(s,id,SpielAktion.AnlageErrichten::class).aktionen
                    .filterIsInstance<SpielAktion.AnlageErrichten>()
                    .filter { it.anlage==FeldAnlage.Wirtschaftsregion(typ) }
                anwenden(requireNotNull(strategie.entscheiden(s,id,bauten)).aktion)
            }
            val sitzung=SpielSitzung(start,verlauf)
            val bots=BotKoordinator(sitzung,entscheide={ stand,spieler,aktionen,ausgeschlossen ->
                strategie.entscheiden(stand,spieler,aktionen,ausgeschlossen)?.also { e ->
                    println("BOT_INDUSTRIE_SCHRITT seed=$seed runde=${stand.rundenzähler} spieler=$spieler bestand=${stand.spieler.single { it.id==spieler }.rohstoffe} aktion=${e.aktion} grund=${e.begruendung}")
                }
            })
            var schritte=0
            while(sitzung.zustand.rundenzähler<6 && sitzung.zustand.ergebnis==null && schritte++<300)
                assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            val ende=sitzung.zustand
            val ertrag=KartenAuswertung.abbauErtrag(ende.karte!!,id,ende.konflikte)
            println("BOT_BRENNEREXPERIMENT seed=$seed schritte=$schritte runde=${ende.rundenzähler} ertrag=$ertrag ausgeschieden=${ende.ausgeschiedeneSpieler} ereignisse=${sitzung.fachEreignisse.groupingBy { it.javaClass.simpleName }.eachCount()}")
            for(r in listOf(Rohstoff.STAMM,Rohstoff.NAHRUNG,Rohstoff.KOHLE)) assertTrue("$seed/$r: $ertrag",ertrag.getOrDefault(r,0)>=3)
            assertTrue(ende.ausgeschiedeneSpieler.isEmpty())
            assertTrue(sitzung.fachEreignisse.any { it is SpielEreignis.VerarbeitungAusgefuehrt })
            assertEquals(ende,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
        }
    }
}
