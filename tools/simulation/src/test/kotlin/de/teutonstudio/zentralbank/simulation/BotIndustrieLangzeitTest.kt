package de.teutonstudio.zentralbank.simulation

import de.teutonstudio.zentralbank.anwendung.*
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotIndustrieLangzeitTest {
    @Test fun automatischeIndustrieMitZweiSeedsBleibtUeberVierundzwanzigRundenSpielbar() {
        for(karte in listOf("generiert-wirtschaft-3","generiert-handel-3")) for(seed in listOf(42L,43L)) {
            spielen(karte,seed)
        }
    }
    @Test fun unveraenderteLehmhaltigeSzenarienWerdenLangfristigGespielt() {
        val auswahl=(3..5).flatMap { anzahl -> (0L until GelaendeTyp.entries.size.toLong()).map { seed -> "generiert-wirtschaft-$anzahl" to seed } }
            .filter { (karte,seed) -> SzenarioKatalog.szenario(karte).startzustand(seed).karte!!.vorkommen.any { it.art==VorkommensArt.LEHM } }.take(2)
        assertEquals("Zwei originale Karten mit Lehmvorkommen",2,auswahl.size)
        for((karte,seed) in auswahl) {
            println("BOT_LEHM_AUSWAHL karte=$karte seed=$seed")
            val s=spielen(karte,seed).zustand
            for(v in s.karte!!.vorkommen.filter { it.art==VorkommensArt.LEHM }) {
                val anlage=s.karte!!.belegung.felderNachPosition[v.position]?.anlage
                assertTrue("$karte/$seed: Lehmquelle darf nicht durch einen Verarbeiter ueberbaut sein",
                    anlage==null || anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE))
            }
        }
    }
    private fun spielen(karte: String,seed: Long): SpielSitzung {
        val roh=SzenarioKatalog.szenario(karte).startzustand(seed)
        val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,
            botProfil=BotProfil.entries[(i+(seed%3).toInt())%BotProfil.entries.size]) })
        val sitzung=SpielSitzung(start)
        val strategie=BotStrategie()
        val bots=BotKoordinator(sitzung,entscheide={ stand,id,aktionen,ausgeschlossen ->
            strategie.entscheiden(stand,id,aktionen,ausgeschlossen)?.also { e ->
                val a=e.aktion as? de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten
                if(a?.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE))
                    println("BOT_LEHMMINE karte=$karte seed=$seed runde=${stand.rundenzähler} spieler=$id bestand=${stand.spieler.single { it.id==id }.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(stand.karte!!,id,stand.konflikte)}")
            }
        })
        val protokolliert=mutableSetOf<Int>()
        var schritte=0
        while(sitzung.zustand.rundenzähler<24 && sitzung.zustand.ergebnis==null && schritte++<1500) {
            assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            val s=sitzung.zustand; val r=s.rundenzähler
            if(r in listOf(8,16) && protokolliert.add(r)) protokoll(karte,seed,sitzung,schritte)
        }
        protokoll(karte,seed,sitzung,schritte)
        val s=sitzung.zustand
        assertEquals("$karte/$seed",24,s.rundenzähler)
        assertTrue("$karte/$seed",s.ausgeschiedeneSpieler.isEmpty())
        assertFalse(sitzung.botFortschritt.pausiert)
        assertTrue(sitzung.fachEreignisse.any { it is SpielEreignis.VerarbeitungAusgefuehrt })
        val geladen=sitzung.alsGespeichertesSpiel(1).sitzung()
        assertEquals(s,geladen.zustand); assertEquals(sitzung.vorschauZustand,geladen.vorschauZustand)
        return sitzung
    }
    private fun protokoll(karte: String,seed: Long,sitzung: SpielSitzung,schritte: Int) {
        val s=sitzung.zustand; val k=s.karte!!
        println("BOT_INDUSTRIE_LANG karte=$karte seed=$seed runde=${s.rundenzähler} schritte=$schritte vorkommen=${k.vorkommen.groupingBy { it.art }.eachCount()} ereignisse=${sitzung.fachEreignisse.groupingBy { it.javaClass.simpleName }.eachCount()}")
        for(p in s.spieler) {
            val frei=k.landNachPosition.keys.filter { it !in k.belegung.felderNachPosition &&
                KartenAuswertung.transportWeg(k,it,p.id,s.konflikte)!=null }.mapNotNull { k.vorkommenAn(it) }.groupingBy { it }.eachCount()
            val industrie=KartenAuswertung.verarbeitungsStandorte(k,p.id,s.konflikte).map { Triple(it.typ,it.feld,k.vorkommenAn(it.feld)) }
            println("BOT_INDUSTRIE_LANG_SPIELER karte=$karte seed=$seed runde=${s.rundenzähler} spieler=${p.id} konto=${p.geldkonto} bestand=${p.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(k,p.id,s.konflikte)} freieVorkommen=$frei industrie=$industrie")
        }
    }
}
