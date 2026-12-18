package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotAbsatzBauTest {
    private val bot=SpielerId("anbieter")
    private val kunde=SpielerId("kunde")
    private fun start(): Pair<SpielZustand,SpielAktion.AnlageErrichten> {
        val hex=KartenHexagon(radius=7)
        val leer=Spielkarte(formatVersion=4,id="absatz",name="Absatz",hexagon=hex,
            gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) })
        val hbf=KartenEcke(0,0); val fremd=KartenEcke(10,0)
        val eigene=KartenAuswertung.felderImEinzugsgebiet(leer,hbf,3)
            .filter { KartenAuswertung.felderImEinzugsgebiet(leer,fremd,3).contains(it).not() }
            .sortedWith(compareBy({it.zeile},{it.spalte},{it.haelfte}))
        val fremde=angrenzendeFelder(fremd).last()
        val typen=listOf(BauteilTyp.VIEHHOF,BauteilTyp.KOHLEMINE,BauteilTyp.KOHLEMINE,BauteilTyp.FOERSTER)
        val anlagen=eigene.zip(typen).toMap()+(eigene.last() to BauteilTyp.SCHREINER)+(fremde to BauteilTyp.KOHLEMINE)
        val feld=eigene[typen.size]
        val s=SpielZustand(spieler=listOf(Spieler(bot,"Anbieter",steuerung=SpielerSteuerung.BOT,botProfil=BotProfil.WIRTSCHAFTSORIENTIERT,geldkonto=Geld.mark(100),
            rohstoffe=mapOf(Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2)),
            Spieler(kunde,"Kunde",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),rohstoffe=mapOf(Rohstoff.NAHRUNG to 3,Rohstoff.KOHLE to 3))),
            rundenzähler=1,aktiverSpieler=bot,marktpreise=Rohstoff.entries.associateWith { Geld.mark(5) },
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=leer.copy(gelaendefelder=hex.felder().map { GelaendeFeld(it,when(anlagen[it]) {
                BauteilTyp.FOERSTER -> GelaendeTyp.WALD
                BauteilTyp.KOHLEMINE -> GelaendeTyp.GEBIRGE
                else -> GelaendeTyp.EBENE
            }) },vorkommen=anlagen.filterValues { it==BauteilTyp.KOHLEMINE }.keys.map { RohstoffVorkommen(it,VorkommensArt.KOHLE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(hbf,EckGebaeudeTyp.HAUPTBAHNHOF,bot),EckBelegung(fremd,EckGebaeudeTyp.HAUPTBAHNHOF,kunde)),
                    felder=hex.felder().filter { it!=feld }.map { f -> FeldBelegung(f,anlagen[f]?.let { FeldAnlage.Wirtschaftsregion(it) } ?: FeldAnlage.Geschaeftsbank) })))
        return s to SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF))
    }
    @Test fun zweiFinanzierteLieferzyklenRechtfertigenZusaetzlicheNahrungsproduktion() {
        val (s,bau)=start()
        assertEquals(3,KartenAuswertung.abbauErtrag(s.karte!!,bot)[Rohstoff.NAHRUNG])
        assertNotNull(BotBauPlaner(s,s.spieler.first()).bewerten(bau))
        val nurZweiBezahlt=s.copy(spieler=s.spieler.map { if(it.id==kunde) it.copy(geldkonto=Geld.mark(30)) else it })
        assertNotNull("Ein schon nach zwei Lieferungen rentabler Bau braucht keine dritte bezahlbare Lieferung",
            BotBauPlaner(nurZweiBezahlt,nurZweiBezahlt.spieler.first()).bewerten(bau))
        val ohneKunde=s.copy(spieler=s.spieler.map { if(it.id==kunde) it.copy(steuerung=SpielerSteuerung.MENSCH) else it })
        for(profil in BotProfil.entries) {
            val stand=ohneKunde.copy(spieler=ohneKunde.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            assertNull("Bereits gedeckte Eigenversorgung braucht echten Absatz",BotBauPlaner(stand,stand.spieler.first()).bewerten(bau))
        }
    }
    @Test fun dritterBezahlterZyklusKannBauTrotzEinesAltenLieferpaketsAmortisieren() {
        val (basis,bau)=start()
        fun stand(geld: Geld)=basis.copy(spieler=basis.spieler.map {
            when(it.id) {
                bot -> it.copy(rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to 3))
                kunde -> it.copy(geldkonto=geld)
                else -> it
            }
        })
        val bezahlt=stand(Geld.mark(45))
        assertNotNull("Erst sechs zusaetzlich erzeugte Nahrung in drei Lieferungen tragen die Baukosten",
            BotBauPlaner(bezahlt,bezahlt.spieler.first()).bewerten(bau))
        val knapp=stand(Geld.cent(4499))
        assertNull("Ohne voll bezahlbare dritte Lieferung ist der Mehrabsatz nicht nachgewiesen",
            BotBauPlaner(knapp,knapp.spieler.first()).bewerten(bau))
    }
    @Test fun unmittelbarAusfuehrbareEigenversorgungDesKundenIstKeinGesicherterAbsatz() {
        val (basis,bau)=start();val k=basis.karte!!
        val feld=k.belegung.felder.first { it.anlage==FeldAnlage.Geschaeftsbank &&
            KartenAuswertung.transportWeg(k,it.position,kunde)?.anschlussStaerke==3 &&
            KartenAuswertung.transportWeg(k,it.position,bot)==null }.position
        val s=basis.copy(spieler=basis.spieler.map { if(it.id==kunde) it.copy(
            rohstoffe=it.rohstoffe+mapOf(Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2)) else it },
            karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.filter { it.position!=feld })))
        val engine=StandardSpielEngine(false)
        var probe=engine.anwenden(s,SpielAktion.ZugBeenden).getOrThrow().zustand
        val zug=probe.zugStatus!!.zugId
        if(!probe.zugStatus!!.prozug.begonnen) probe=engine.anwenden(probe,SpielAktion.ProzugBeginnen(zug)).getOrThrow().zustand
        probe=engine.anwenden(probe,SpielAktion.VerwaltungsstandortVersorgen(zug,KartenEcke(10,0))).getOrThrow().zustand
        probe=engine.anwenden(probe,SpielAktion.ProzugAbschliessen(zug)).getOrThrow().zustand
        val eigenBau=SpielAktion.AnlageErrichten(kunde,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF))
        val versorgt=engine.anwenden(probe,eigenBau).getOrThrow().zustand
        assertEquals(3,KartenAuswertung.abbauErtrag(versorgt.karte!!,kunde)[Rohstoff.NAHRUNG])
        assertNull("Der Kunde kann seinen Bedarf schon vor der ersten prognostizierten Lieferung selbst decken",
            BotBauPlaner(s,s.spieler.first()).bewerten(bau))
        val sitzung=SpielSitzung(s);val bots=BotKoordinator(sitzung)
        var schritte=0
        while(sitzung.zustand.karte!!.belegung.felderNachPosition[feld]==null && schritte++<40) {
            assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
        }
        assertEquals(FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF),
            sitzung.zustand.karte!!.belegung.felderNachPosition[feld]?.anlage)
        assertNull("Der Anbieter soll keinen zweiten Viehhof fuer diesen schon selbstversorgten Kunden bauen",
            sitzung.zustand.karte!!.belegung.felderNachPosition[bau.feld])
        assertFalse(sitzung.botFortschritt.pausiert)
        assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
        val materialFehlt=s.copy(spieler=s.spieler.map { if(it.id==kunde) it.copy(
            rohstoffe=it.rohstoffe+(Rohstoff.BRETTER to 2)) else it })
        assertNotNull("Ein nur geometrisch moeglicher, unbezahlbarer Bau darf echten Absatz nicht entfernen",
            BotBauPlaner(materialFehlt,materialFehlt.spieler.first()).bewerten(bau))
    }
    @Test fun fehlendesGeldBestandAlteKapazitaetUndFaelligeSchuldVerhindernUnnoetigenBau() {
        val (s,bau)=start(); val k=s.karte!!
        val alteKapazitaet=k.belegung.felder.first { it.anlage==FeldAnlage.Geschaeftsbank &&
            KartenAuswertung.transportWeg(k,it.position,bot)?.anschlussStaerke==3 }.position
        val anleihe=Anleihe(AnleiheId("kundenschuld"),kunde,Geld.mark(100),100,1,emissionsRunde=0)
        val konkurrenz=Spieler(SpielerId("konkurrenz"),"Konkurrenz",rohstoffe=mapOf(Rohstoff.NAHRUNG to 3))
        val faelle=listOf(
            s.copy(spieler=s.spieler.map { if(it.id==kunde) it.copy(geldkonto=Geld.mark(20)) else it }),
            s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to 6)) else it }),
            s.copy(spieler=s.spieler.map { if(it.id==kunde) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to 0)) else it }),
            s.copy(anleihen=mapOf(anleihe.id to anleihe),bankAnleihen=listOf(anleihe.id)),
            s.copy(marktpreise=s.marktpreise-Rohstoff.BRETTER),
            s.copy(spieler=s.spieler+konkurrenz,naechsteAngebotsNummer=2,handelsAngebote=listOf(HandelsAngebot(
                HandelsAngebotId(1),konkurrenz.id,kunde,angeboteneRohstoffe=mapOf(Rohstoff.NAHRUNG to 3),
                geforderterGeldbetrag=Geld.mark(1),erstelltInZug=1,erstelltInRunde=1))),
            s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map {
                if(it.position==alteKapazitaet) it.copy(anlage=FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF)) else it }))))
        for((index,stand) in faelle.withIndex()) assertNull("Gegenfall $index",BotBauPlaner(stand,stand.spieler.first()).bewerten(bau))
    }
    @Test fun verarbeiterErhaeltNahrungsflaecheBeiGleichwertigerAlternativeUndFinanzierterNachfrage() {
        val (basis,bau)=start(); val k=basis.karte!!
        val alt=k.belegung.felder.first { it.anlage==FeldAnlage.Geschaeftsbank &&
            KartenAuswertung.transportWeg(k,it.position,bot)?.anschlussStaerke==3 }.position
        val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.LEHM to 3)) else it },
            karte=k.copy(gelaendefelder=k.gelaendefelder.map { if(it.position==alt) it.copy(gelaende=GelaendeTyp.WUESTE) else it },
                belegung=k.belegung.copy(felder=k.belegung.felder.filter { it.position!=alt })))
        val brenner=bau.copy(anlage=FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER))
        assertNull(BotBauPlaner(s,s.spieler.first()).bewerten(brenner))
        assertNotNull(BotBauPlaner(s,s.spieler.first()).bewerten(brenner.copy(feld=alt)))
        val keinKunde=s.copy(spieler=s.spieler.map { if(it.id==kunde) it.copy(geldkonto=Geld.NULL) else it })
        assertNotNull(BotBauPlaner(keinKunde,keinKunde.spieler.first()).bewerten(brenner))
        val keineAlternative=s.copy(karte=s.karte!!.copy(belegung=s.karte!!.belegung.copy(felder=s.karte!!.belegung.felder+FeldBelegung(alt,FeldAnlage.Geschaeftsbank))))
        assertNotNull(BotBauPlaner(keineAlternative,keineAlternative.spieler.first()).bewerten(brenner))
        val andereQuelle=s.copy(karte=s.karte!!.copy(vorkommen=s.karte!!.vorkommen+RohstoffVorkommen(alt,VorkommensArt.ROHOEL)))
        assertNotNull("Marktnahrung darf keinen anderen Rohstoffstandort verdraengen",
            BotBauPlaner(andereQuelle,andereQuelle.spieler.first()).bewerten(brenner))
    }
    @Test fun koordinatorBautUndVerkauftSechsNeuErzeugteNahrungInZweiLieferzyklen() {
        koordinatorLieferungen(0)
    }
    @Test fun koordinatorAmortisiertNachAltemVorratMitDreiWirklichenLieferungen() {
        koordinatorLieferungen(3)
    }
    private fun koordinatorLieferungen(alterVorrat: Int) {
        for(profil in BotProfil.entries) {
            val (basis,bau)=start()
            val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil,
                rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to alterVorrat)) else it })
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            fun lieferungen()=sitzung.zustand.handelsAngebote.filter { it.status==HandelsAngebotStatus.ANGENOMMEN }
                .mapNotNull { a -> when {
                    a.anbieter==bot && a.empfaenger==kunde && a.angeboteneRohstoffe.keys==setOf(Rohstoff.NAHRUNG) &&
                        a.geforderteRohstoffe.isEmpty() && a.angebotenerGeldbetrag==Geld.NULL ->
                            a.angeboteneRohstoffe.getValue(Rohstoff.NAHRUNG) to a.geforderterGeldbetrag
                    a.anbieter==kunde && a.empfaenger==bot && a.geforderteRohstoffe.keys==setOf(Rohstoff.NAHRUNG) &&
                        a.angeboteneRohstoffe.isEmpty() && a.geforderterGeldbetrag==Geld.NULL ->
                            a.geforderteRohstoffe.getValue(Rohstoff.NAHRUNG) to a.angebotenerGeldbetrag
                    else -> null
                } }
            var schritte=0
            val ziel=6+alterVorrat
            while(lieferungen().sumOf { it.first }<ziel && schritte++<240 && sitzung.zustand.ergebnis==null) {
                val ok=bots.schritt(); assertTrue(sitzung.botFortschritt.meldung,ok)
            }
            assertEquals(FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF),sitzung.zustand.karte!!.belegung.felderNachPosition[bau.feld]!!.anlage)
            assertEquals(ziel,lieferungen().sumOf { it.first })
            assertEquals(Geld.mark(ziel*5L),lieferungen().fold(Geld.NULL) { summe,a -> summe+a.second })
            assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
            assertFalse(sitzung.botFortschritt.pausiert)
            val geladen=sitzung.alsGespeichertesSpiel(1).sitzung()
            assertEquals(sitzung.zustand,geladen.zustand)
            assertEquals(sitzung.vorschauZustand,geladen.vorschauZustand)
            println("BOT_ABSATZ profil=$profil schritte=$schritte alterVorrat=$alterVorrat nahrung=$ziel erloes=${ziel*5} baukosten=25")
        }
    }
}
