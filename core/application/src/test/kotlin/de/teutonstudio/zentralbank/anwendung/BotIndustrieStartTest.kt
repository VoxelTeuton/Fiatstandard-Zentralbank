package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotIndustrieStartTest {
    private val bot=SpielerId("industrie")
    private val partner=SpielerId("lieferant")
    private val ort=KartenEcke(0,0)
    private val fremd=KartenEcke(8,0)
    private val eigen=angrenzendeFelder(ort)
    private val andere=angrenzendeFelder(fremd)
    private val engine=StandardSpielEngine(false)
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=6)
        return SpielZustand(spieler=listOf(Spieler(bot,"Industrie",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
            rohstoffe=mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 3,Rohstoff.BRETTER to 6,Rohstoff.ZIEGEL to 6,Rohstoff.LEHM to 6)),
            Spieler(partner,"Lieferant",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
                rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 6))),
            rundenzähler=1,aktiverSpieler=bot,zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(5) },
            karte=Spielkarte(formatVersion=4,id="industriestart",name="Industriestart",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,when(it) {
                    eigen[0],andere[0] -> GelaendeTyp.EBENE
                    eigen[1] -> GelaendeTyp.WALD
                    else -> GelaendeTyp.GEBIRGE
                }) },vorkommen=listOf(eigen[2],andere[1]).map { RohstoffVorkommen(it,VorkommensArt.KOHLE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(ort,EckGebaeudeTyp.HAUPTBAHNHOF,bot),EckBelegung(fremd,EckGebaeudeTyp.HAUPTBAHNHOF,partner)),
                    felder=listOf(FeldBelegung(eigen[4],FeldAnlage.Wirtschaftsregion(BauteilTyp.SCHREINER)),
                        FeldBelegung(andere[0],FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF)),
                        FeldBelegung(andere[1],FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE))))))
    }
    private fun plan(s: SpielZustand)=BotIndustrieStartPlaner().planen(s,bot,BotAktionsAuswahl.erlaubteAktionen(s,bot))
    @Test fun alleProfileKaufenEchteKohleUndBauenForesterUndBrennerOhneErfundeneBestaende() {
        for(profil in BotProfil.entries) {
            val basis=start(); var s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            val kopie=s
            val geplant=requireNotNull(plan(s)).first
            assertEquals(kopie,s)
            assertTrue(geplant is SpielAktion.HandelsangebotErstellen)
            val kauf=geplant as SpielAktion.HandelsangebotErstellen
            assertEquals(mapOf(Rohstoff.KOHLE to 3),kauf.geforderteRohstoffe)
            assertEquals(Geld.mark(15),kauf.angebotenerGeldbetrag)
            assertEquals(kauf,BotStrategie().entscheiden(s,bot,BotAktionsAuswahl.erlaubteAktionen(s,bot))!!.aktion)
            s=engine.anwenden(s,kauf).getOrThrow().zustand
            val annahme=SpielAktion.HandelsangebotAnnehmen(partner,s.handelsAngebote.single().id)
            assertEquals(annahme,BotStrategie().entscheiden(s,partner,listOf(annahme,SpielAktion.HandelsangebotAblehnen(partner,s.handelsAngebote.single().id)))!!.aktion)
            s=engine.anwenden(s,annahme).getOrThrow().zustand
            assertEquals(Geld.mark(85),s.spieler.first().geldkonto)
            assertEquals(Geld.mark(115),s.spieler.last().geldkonto)
            for(typ in listOf(BauteilTyp.FOERSTER,BauteilTyp.ZIEGELBRENNER)) {
                val a=BotStrategie().entscheiden(s,bot,BotAktionsAuswahl.erlaubteAktionen(s,bot))!!.aktion
                assertEquals(FeldAnlage.Wirtschaftsregion(typ),(a as SpielAktion.AnlageErrichten).anlage)
                s=engine.anwenden(s,a).getOrThrow().zustand
            }
            assertEquals(6,s.spieler.first().rohstoffe[Rohstoff.KOHLE])
            assertEquals(6,BotStrategie().reserve(s,bot)[Rohstoff.KOHLE])
            s=engine.anwenden(s,SpielAktion.ZugBeenden).getOrThrow().zustand
            assertEquals(6,BotStrategie().reserve(s,bot)[Rohstoff.KOHLE])
            val anfrage=HandelsAngebot(HandelsAngebotId(2),partner,bot,geforderteRohstoffe=mapOf(Rohstoff.KOHLE to 1),
                angebotenerGeldbetrag=Geld.mark(5),erstelltInZug=s.zugStatus!!.zugId,erstelltInRunde=s.rundenzähler)
            val stand=s.copy(handelsAngebote=s.handelsAngebote+anfrage,naechsteAngebotsNummer=3)
            assertNull(BotStrategie().entscheiden(stand,bot,listOf(SpielAktion.HandelsangebotAnnehmen(bot,anfrage.id))))
        }
    }
    @Test fun fehlendeEinsaetzeBauplaetzeOderBezahlbarerLieferantVerhindernDiePlanung() {
        val s=start(); val k=s.karte!!
        val ohneLehm=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.LEHM to 0)) else it })
        val ohneGeld=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.mark(10)) else it })
        val ohneFutterplatz=s.copy(karte=k.copy(gelaendefelder=k.gelaendefelder.map { if(it.position==eigen[0]) it.copy(gelaende=GelaendeTyp.GEBIRGE) else it }))
        val ohneLieferung=s.copy(spieler=s.spieler.map { if(it.id==partner) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.KOHLE to 0)) else it })
        for(stand in listOf(ohneLehm,ohneGeld,ohneFutterplatz,ohneLieferung)) assertNull(plan(stand))
    }
    @Test fun bekannteRueckzahlungImFolgezeitraumVerhindertDenIndustriestart() {
        val s=start(); val schuld=Anleihe(AnleiheId("faellig"),bot,Geld.mark(120),500,2,emissionsRunde=0)
        assertNull(plan(s.copy(anleihen=mapOf(schuld.id to schuld),bankAnleihen=listOf(schuld.id))))
    }
    @Test fun lieferantBehaeltVorSeinemZugBaustoffeFuerZweiNoetigeVersorgungsanlagen() {
        val s=start(); val k=s.karte!!
        val stand=s.copy(karte=k.copy(belegung=k.belegung.copy(felder=emptyList())),
            spieler=s.spieler.map { if(it.id==partner) it.copy(rohstoffe=mapOf(Rohstoff.NAHRUNG to 4,
                Rohstoff.KOHLE to 3,Rohstoff.BRETTER to 6,Rohstoff.ZIEGEL to 8)) else it })
        val reserve=BotStrategie().reserve(stand,partner)
        assertEquals(6,reserve[Rohstoff.BRETTER]); assertEquals(4,reserve[Rohstoff.ZIEGEL])
        val angebot=HandelsAngebot(HandelsAngebotId(1),bot,partner,geforderteRohstoffe=mapOf(Rohstoff.BRETTER to 3),
            angebotenerGeldbetrag=Geld.mark(15),erstelltInZug=1,erstelltInRunde=1)
        val anfrage=stand.copy(handelsAngebote=listOf(angebot),naechsteAngebotsNummer=2)
        assertNull(BotStrategie().entscheiden(anfrage,partner,listOf(SpielAktion.HandelsangebotAnnehmen(partner,angebot.id))))
    }
}
