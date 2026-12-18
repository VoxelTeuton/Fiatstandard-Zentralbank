package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotFrueheVersorgungsReserveTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private val engine=StandardSpielEngine(false)
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=4)
        val leer=Spielkarte(formatVersion=4,id="fruehe-versorgung",name="Fruehe Versorgung",hexagon=hex,
            gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) })
        val frei=KartenAuswertung.felderImEinzugsgebiet(leer,KartenEcke(0,0),3)
            .sortedWith(compareBy({it.zeile},{it.spalte},{it.haelfte})).take(2)
        return SpielZustand(spieler=listOf(Spieler(mensch,"Kaeufer",geldkonto=Geld.mark(100)),
            Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
                rohstoffe=mapOf(Rohstoff.NAHRUNG to 6,Rohstoff.KOHLE to 6,Rohstoff.BRETTER to 6,Rohstoff.ZIEGEL to 4))),
            rundenzähler=1,aktiverSpieler=mensch,
            zugStatus=ZugStatus(1,mensch,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            karte=leer.copy(gelaendefelder=hex.felder().map { GelaendeFeld(it,if(it==frei.last()) GelaendeTyp.GEBIRGE else GelaendeTyp.EBENE) },
                vorkommen=listOf(RohstoffVorkommen(frei.last(),VorkommensArt.KOHLE)),
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot)),
                    felder=hex.felder().filter { it !in frei }.map { FeldBelegung(it,FeldAnlage.Geschaeftsbank) })))
    }
    @Test fun zweiBezahlbareVersorgungsbautenBleibenSchonVorDemEigenenZugReserviert() {
        for(profil in BotProfil.entries) {
            val s=start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(botProfil=profil) else p }) }
            val reserve=BotStrategie().reserve(s,bot)
            assertEquals(6,reserve[Rohstoff.BRETTER])
            assertEquals(4,reserve[Rohstoff.ZIEGEL])
        }
    }
    @Test fun ohneVollstaendigeBezahlbareVersorgungEntstehtKeinePaarReserve() {
        val s=start()
        val ohneKohle=s.copy(karte=s.karte!!.copy(vorkommen=emptyList()))
        val nurEinBau=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.BRETTER to 3)) else it })
        for(stand in listOf(ohneKohle,nurEinBau)) {
            assertEquals(3,BotStrategie().reserve(stand,bot)[Rohstoff.BRETTER])
            assertEquals(2,BotStrategie().reserve(stand,bot)[Rohstoff.ZIEGEL])
        }
        val anleihe=Anleihe(AnleiheId("zins"),bot,Geld.mark(100),100,1,emissionsRunde=0)
        val zahlungOffen=s.copy(anleihen=mapOf(anleihe.id to anleihe),bankAnleihen=listOf(anleihe.id),
            spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.NULL) else it })
        assertEquals(Geld.mark(1),BotStrategie().freiwilligeGeldReserve(zahlungOffen,bot))
        assertEquals(0,BotStrategie().reserve(zahlungOffen,bot).getOrDefault(Rohstoff.BRETTER,0))
    }
    @Test fun handelsantwortErhaeltBeideBautenUndDreiEchteVerwaltungszyklen() {
        for(profil in BotProfil.entries) {
            var stand=start().let { s -> s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it }) }
            stand=engine.anwenden(stand,SpielAktion.HandelsangebotErstellen(mensch,bot,
                geforderteRohstoffe=mapOf(Rohstoff.BRETTER to 3),angebotenerGeldbetrag=Geld.mark(30))).getOrThrow().zustand
            val angebot=stand.handelsAngebote.single().id
            val annehmen=SpielAktion.HandelsangebotAnnehmen(bot,angebot)
            engine.anwenden(stand,annehmen).getOrThrow()
            val ablehnen=SpielAktion.HandelsangebotAblehnen(bot,angebot)
            assertEquals(ablehnen,BotStrategie().entscheiden(stand,bot,listOf(annehmen,ablehnen))!!.aktion)
            stand=engine.anwenden(stand,ablehnen).getOrThrow().zustand
            val sitzung=SpielSitzung(stand); val bots=BotKoordinator(sitzung)
            repeat(3) { zyklus ->
                val zug=sitzung.zustand.zugStatus!!
                if(zug.phase==ZugPhase.Prozug) {
                    sitzung.aktionAnwenden(SpielAktion.ProzugBeginnen(zug.zugId)).getOrThrow()
                    sitzung.aktionAnwenden(SpielAktion.ProzugAbschliessen(zug.zugId)).getOrThrow()
                }
                sitzung.aktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
                var schritte=0
                while(sitzung.zustand.aktiverSpieler==bot && schritte++<40)
                    assertTrue("$profil/$zyklus: ${sitzung.botFortschritt.meldung}",bots.schritt())
                assertEquals(mensch,sitzung.zustand.aktiverSpieler)
                assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
                val ertrag=KartenAuswertung.abbauErtrag(sitzung.zustand.karte!!,bot,sitzung.zustand.konflikte)
                assertEquals(3,ertrag[Rohstoff.NAHRUNG]); assertEquals(3,ertrag[Rohstoff.KOHLE])
            }
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
        }
    }
}
