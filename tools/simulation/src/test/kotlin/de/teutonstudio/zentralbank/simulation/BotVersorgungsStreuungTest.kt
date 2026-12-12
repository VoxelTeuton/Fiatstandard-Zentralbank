package de.teutonstudio.zentralbank.simulation

import de.teutonstudio.zentralbank.anwendung.*
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

/** Originale Wirtschaftsstarts; keine zusaetzlichen Rohstoffe oder Bauaktionen. */
class BotVersorgungsStreuungTest {
    @Test fun versorgungAufDreiUnveraendertenVorlagenMitFuenfSpielern() {
        for(datei in listOf("europa-1-kompakt.json", "europa-2-klein.json", "europa-3-mittel.json")) {
            val roh=VorlagenSzenario(datei,SzenarioOptionen(spielerAnzahl=5)).startzustand(0)
            val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.entries[i%3]) })
            val sitzung=SpielSitzung(start); val strategie=BotStrategie()
            val bots=BotKoordinator(sitzung,entscheide={ stand,id,aktionen,ausgeschlossen ->
                strategie.entscheiden(stand,id,aktionen,ausgeschlossen)?.also { e ->
                    if(datei=="europa-3-mittel.json" && id==SpielerId("spieler-1")) {
                        val p=stand.spieler.single { it.id==id }; val k=stand.karte!!
                        val frei=k.landNachPosition.keys.filter { it !in k.belegung.felderNachPosition && KartenAuswertung.transportWeg(k,it,id,stand.konflikte)!=null }
                        println("BOT_VORLAGEN_AKTION karte=$datei runde=${stand.rundenzähler} id=$id konto=${p.geldkonto} bestand=${p.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(k,id,stand.konflikte)} freieGelaende=${frei.groupingBy { k.landNachPosition[it] }.eachCount()} freieVorkommen=${frei.mapNotNull { k.vorkommenAn(it) }.groupingBy { it }.eachCount()} aktion=${e.aktion} grund=${e.begruendung}")
                    }
                }
            })
            var schritte=0
            while(sitzung.zustand.rundenzähler<8 && sitzung.zustand.ergebnis==null && schritte<800) {
                val ok=bots.schritt()
                if(!ok) {
                    val v=sitzung.vorschauZustand
                    val id=v.aktiverSpieler!!
                    println("BOT_VORLAGEN_PAUSE stand=${v.spieler.single { it.id==id }} pflichten=${v.zugStatus} preise=${v.marktpreise} aktionen=${de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung.erlaubteAktionen(v,id).aktionen}")
                }
                assertTrue("$datei/$schritte: ${sitzung.botFortschritt}",ok); schritte++
            }
            val s=sitzung.zustand
            println("BOT_VORLAGEN_STREUUNG karte=$datei schritte=$schritte runde=${s.rundenzähler} ausgeschieden=${s.ausgeschiedeneSpieler} ergebnis=${s.ergebnis}")
            for(p in s.spieler) println("BOT_VORLAGEN_SPIELER karte=$datei id=${p.id} konto=${p.geldkonto} bestand=${p.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(s.karte!!,p.id,s.konflikte)}")
            assertTrue(s.rundenzähler==8 || s.ergebnis!=null)
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(s,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
        }
    }
    @Test fun wirtschaftsAufbauMitDreiBisFuenfSpielernUndSechsSeeds() {
        for(anzahl in 3..5) for(seed in 0L..5L) {
            val roh=SzenarioKatalog.szenario("generiert-wirtschaft-$anzahl").startzustand(seed)
            val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,
                botProfil=BotProfil.entries[(i+(seed%3).toInt())%BotProfil.entries.size]) })
            if(anzahl==5) startGrenzen(start,seed)
            val sitzung=SpielSitzung(start)
            val strategie=BotStrategie()
            val bots=BotKoordinator(sitzung,entscheide={ stand,id,aktionen,ausgeschlossen ->
                strategie.entscheiden(stand,id,aktionen,ausgeschlossen)?.also { e ->
                    if(anzahl==5 && (seed==0L || seed==3L && id==SpielerId("spieler-4"))) {
                        val p=stand.spieler.single { it.id==id }
                        println("BOT_STREUUNG_AKTION seed=$seed runde=${stand.rundenzähler} id=$id konto=${p.geldkonto} bestand=${p.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(stand.karte!!,id,stand.konflikte)} aktion=${e.aktion} grund=${e.begruendung}")
                    }
                    if(e.aktion is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.ZahlungsunfaehigkeitFeststellen) {
                        val p=stand.spieler.single { it.id==id }; val k=stand.karte!!
                        val frei=k.landNachPosition.keys.filter { it !in k.belegung.felderNachPosition && KartenAuswertung.transportWeg(k,it,id,stand.konflikte)!=null }
                        println("BOT_STREUUNG_AUSFALL spieler=$anzahl seed=$seed runde=${stand.rundenzähler} id=$id konto=${p.geldkonto} bestand=${p.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(k,id,stand.konflikte)} fehlend=${de.teutonstudio.zentralbank.fachlogik.auswertung.ProzugAuswertung.plan(stand,false)?.fehlendeRohstoffe} freieGelaende=${frei.groupingBy { k.landNachPosition[it] }.eachCount()} freieVorkommen=${frei.mapNotNull { k.vorkommenAn(it) }.groupingBy { it }.eachCount()}")
                    }
                }
            })
            var schritte=0
            while(sitzung.zustand.rundenzähler<12 && sitzung.zustand.ergebnis==null && schritte<800) {
                assertTrue("$anzahl/$seed/$schritte: ${sitzung.botFortschritt.meldung}",bots.schritt())
                schritte++
            }
            val s=sitzung.zustand
            println("BOT_STREUUNG spieler=$anzahl seed=$seed schritte=$schritte runde=${s.rundenzähler} ausgeschieden=${s.ausgeschiedeneSpieler} ergebnis=${s.ergebnis}")
            for(p in s.spieler) println("BOT_STREUUNG_SPIELER spieler=$anzahl seed=$seed id=${p.id} profil=${p.botProfil} bestand=${p.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(s.karte!!,p.id,s.konflikte)}")
            assertTrue("$anzahl/$seed: technische Grenze",s.rundenzähler==12 || s.ergebnis!=null)
            assertFalse(sitzung.botFortschritt.pausiert)
            if(anzahl<5) assertTrue("$anzahl/$seed: bisher versorgte Originalstarts erhalten",s.ausgeschiedeneSpieler.isEmpty())
            if(anzahl==5 && seed==3L) {
                val id=SpielerId("spieler-4")
                assertFalse("Beide anfangs bezahlbaren Versorgungsbauten duerfen nicht vor dem eigenen Zug verkauft werden",id in s.ausgeschiedeneSpieler)
                val ertrag=KartenAuswertung.abbauErtrag(s.karte!!,id,s.konflikte)
                assertTrue(ertrag.getOrDefault(Rohstoff.NAHRUNG,0)>=3)
                assertTrue(ertrag.getOrDefault(Rohstoff.KOHLE,0)>=3)
            }
            val geladen=sitzung.alsGespeichertesSpiel(1).sitzung()
            assertEquals(s,geladen.zustand)
            assertEquals(sitzung.vorschauZustand,geladen.vorschauZustand)
        }
    }
    private fun startGrenzen(s: SpielZustand,seed: Long) {
        val k=s.karte!!
        val land=k.landNachPosition.keys
        val graph=land.flatMap { it.kanten() }.distinct().filter { e ->
            angrenzendeFelder(e).all { it in land } && !k.istSpezialfeldInnenkante(e)
        }.flatMap { listOf(it.anfang to it.ende,it.ende to it.anfang) }.groupBy({it.first},{it.second})
        for(hbf in k.belegung.ecken) {
            val id=hbf.besitzer!!
            val offen=java.util.ArrayDeque<KartenEcke>(); offen.add(hbf.position)
            val besucht=mutableSetOf(hbf.position)
            while(offen.isNotEmpty()) for(n in graph[offen.removeFirst()].orEmpty()) if(besucht.add(n)) offen.add(n)
            val stationen=besucht.count { ort -> k.belegung.ecken.none { kantenAbstand(it.position,ort,2)!=null } }
            val frei=land.filter { KartenAuswertung.transportWeg(k,it,id,s.konflikte)!=null }
            val nahrung=frei.filter { k.landNachPosition[it]==GelaendeTyp.EBENE || k.istTeichfeld(it) }
                .sumOf { KartenAuswertung.transportWeg(k,it,id,s.konflikte)!!.anschlussStaerke }
            val kohle=frei.filter { k.landNachPosition[it]==GelaendeTyp.GEBIRGE && k.vorkommenAn(it)==VorkommensArt.KOHLE }
                .sumOf { KartenAuswertung.transportWeg(k,it,id,s.konflikte)!!.anschlussStaerke }
            println("BOT_STREUUNG_GRENZEN seed=$seed id=$id landnetz=${besucht.size} moeglicheNeueStationen=$stationen maximalesDirektNahrung=$nahrung maximalesDirektKohle=$kohle")
        }
    }
}
