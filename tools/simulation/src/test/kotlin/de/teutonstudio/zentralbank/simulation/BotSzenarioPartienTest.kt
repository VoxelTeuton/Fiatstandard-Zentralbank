package de.teutonstudio.zentralbank.simulation

import de.teutonstudio.zentralbank.anwendung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotSzenarioPartienTest {
    @Test fun wirtschaftHandelSchuldenUndKriegMitZweiSeeds() {
        val fehler=mutableListOf<String>()
        for (karte in listOf("generiert-wirtschaft-3","generiert-handel-3","generiert-schulden-3","generiert-vollstaendig-3")) {
            for(seed in listOf(42L,43L)) {
                val roh=SzenarioKatalog.szenario(karte).startzustand(seed)
                val start=roh.copy(spieler=roh.spieler.mapIndexed { i,p -> p.copy(steuerung=SpielerSteuerung.BOT,
                    botProfil=BotProfil.entries[(i+(seed%3).toInt())%BotProfil.entries.size]) })
                val sitzung=SpielSitzung(start)
                val strategie=BotStrategie()
                val haefenProtokolliert=mutableSetOf<SpielerId>()
                val trace=karte=="generiert-vollstaendig-3"
                val bots=BotKoordinator(sitzung,entscheide={ stand,id,aktionen,ausgeschlossen ->
                    strategie.entscheiden(stand,id,aktionen,ausgeschlossen)?.also { e ->
                        if(e.aktion is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.ZahlungsunfaehigkeitFeststellen && karte=="generiert-schulden-3") {
                            val k=stand.karte!!
                            println("BOT_SCHULDEN_RETTUNG seed=$seed runde=${stand.rundenzähler} spieler=$id bankplaetze=${de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung.freieGeschaeftsbankPlaetze(stand,id)} hafenpunkte=${de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung.aussenhandelsHafenpunkte(k,id,stand.konflikte)} finanzierung=${aktionen.filter { it is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnleiheEmittieren || it is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnleiheAufstocken || it is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.MitAuslandHandeln }}")
                        }
                        if(karte=="generiert-schulden-3" && seed==43L) {
                            val p=stand.spieler.single { it.id==id }
                            println("BOT_SCHULDEN43 runde=${stand.rundenzähler} spieler=$id phase=${stand.zugStatus?.phase} konto=${p.geldkonto} rohstoffe=${p.rohstoffe} ertrag=${de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung.abbauErtrag(stand.karte!!,id,stand.konflikte)} aktion=${e.aktion} grund=${e.begruendung}")
                        }
                        if(trace) {
                            val p=stand.spieler.single { it.id==id }
                            if(stand.zugStatus?.phase==ZugPhase.Epizug && haefenProtokolliert.add(id))
                                println("BOT_HAFEN seed=$seed spieler=$id punkte=${de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung.aussenhandelsHafenpunkte(stand.karte!!,id,stand.konflikte)} importkandidaten=${aktionen.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.MitAuslandHandeln>().count { it.art==de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.IMPORT }}")
                            println("BOT_KRIEG seed=$seed runde=${stand.rundenzähler} spieler=$id phase=${stand.zugStatus?.phase} konto=${p.geldkonto} rohstoffe=${p.rohstoffe} aktion=${e.aktion} grund=${e.begruendung}")
                            if(stand.zugStatus?.phase==ZugPhase.Epizug) println("BOT_KRIEG_BAU seed=$seed angebot=${aktionen.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten>().groupingBy { it.anlage }.eachCount()}")
                        }
                    }
                })
                var schritte=0
                while(schritte<500 && sitzung.zustand.rundenzähler<8 && sitzung.zustand.ergebnis==null) {
                    val ok=bots.schritt(); schritte++
                    if(!ok) break
                }
                val s=sitzung.zustand
                println("BOT_SZENARIO karte=$karte seed=$seed schritte=$schritte runde=${s.rundenzähler} beendet=${s.ergebnis!=null} pausiert=${sitzung.botFortschritt.pausiert} meldung=${sitzung.botFortschritt.meldung}")
                println("BOT_SZENARIO_WIRTSCHAFT karte=$karte seed=$seed spieler=${s.spieler.map { Triple(it.id,it.geldkonto,it.rohstoffe) }} ereignisse=${sitzung.fachEreignisse.groupingBy { it.javaClass.simpleName }.eachCount()}")
                if(karte in listOf("generiert-wirtschaft-3","generiert-handel-3")) {
                    assertTrue("$karte/$seed: Industrieaufbau darf keinen Spieler von seiner Versorgung abschneiden",s.ausgeschiedeneSpieler.isEmpty())
                    assertTrue("$karte/$seed: Verarbeitung muss ohne vorgegebene Startaktionen stattfinden",
                        sitzung.fachEreignisse.any { it is de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.VerarbeitungAusgefuehrt })
                }
                if(karte=="generiert-vollstaendig-3" && seed==42L)
                    assertTrue("Industriekohle darf den spaeteren Holzlieferanten nicht von seiner Versorgung abschneiden",s.ausgeschiedeneSpieler.isEmpty())
                if(karte=="generiert-vollstaendig-3" && seed==43L)
                    assertFalse("Marktnahrung darf die spaetere Oelversorgung nicht durch einen verlagerten Brenner abschneiden",
                        sitzung.fachEreignisse.any { it is de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.Schuldenstrich })
                if(karte=="generiert-schulden-3" && seed==43L) {
                    assertEquals("Aufbau darf die beiden schuldenfreien Bots nicht von Nahrung abschneiden",8,s.rundenzähler)
                    assertTrue("Frueher Ziegelhandel muss mindestens die erste echte Zinszahlung finanzieren",
                        sitzung.fachEreignisse.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.VerbindlichkeitBeglichen>()
                            .any { it.verbindlichkeit.anleihe==AnleiheId("szenario-schuld-1") })
                    for(p in s.spieler.drop(1)) {
                        assertFalse(p.id in s.ausgeschiedeneSpieler)
                        val ertrag=de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung.abbauErtrag(s.karte!!,p.id,s.konflikte)
                        for(r in listOf(Rohstoff.STAMM,Rohstoff.NAHRUNG,Rohstoff.KOHLE))
                            assertTrue("${p.id}/$r: $ertrag",ertrag.getOrDefault(r,0)>=3)
                        val brenner=de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
                            .verarbeitungsStandorte(s.karte!!,p.id,s.konflikte).filter { it.typ==BauteilTyp.ZIEGELBRENNER }.map { it.feld }
                        assertTrue("${p.id}: Brenner muss tatsaechlich betrieben werden",
                            sitzung.fachEreignisse.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.VerarbeitungAusgefuehrt>()
                                .any { it.feld in brenner })
                    }
                }
                if(sitzung.botFortschritt.pausiert) fehler+="$karte/$seed: ${sitzung.botFortschritt.meldung}"
                val geladen=sitzung.alsGespeichertesSpiel(1).sitzung()
                assertEquals("$karte/$seed",s,geladen.zustand)
                assertEquals("Vorschau $karte/$seed",sitzung.vorschauZustand,geladen.vorschauZustand)
            }
        }
        assertTrue(fehler.joinToString("\n"),fehler.isEmpty())
    }
}
