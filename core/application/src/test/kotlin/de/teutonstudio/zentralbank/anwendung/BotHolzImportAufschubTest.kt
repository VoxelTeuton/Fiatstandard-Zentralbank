package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotHolzImportAufschubTest {
    private val bot=SpielerId("bot")
    private val mensch=SpielerId("mensch")
    private val engine=StandardSpielEngine(false)
    private fun start(): Pair<SpielZustand,KartenFeld> {
        val hex=KartenHexagon(radius=5)
        val felder=hex.felder().filter { it.ecken().all { e -> e.x<=6 } }
        val leer=Spielkarte(formatVersion=4,id="holzaufschub",name="Holzaufschub",hexagon=hex,
            gelaendefelder=felder.map { GelaendeFeld(it,GelaendeTyp.EBENE) })
        val nahe=KartenAuswertung.felderImEinzugsgebiet(leer,KartenEcke(0,0),3)
            .sortedWith(compareBy({it.zeile},{it.spalte},{it.haelfte}))
        val wald=nahe.first(); val frei=nahe[1]
        val s=SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
            rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30,Rohstoff.SCHWEROEL to 30,Rohstoff.LEHM to 3,Rohstoff.ZIEGEL to 2)),
            Spieler(mensch,"Andere")),rundenzähler=1,aktiverSpieler=bot,auslandskonto=Geld.mark(1000),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=leer.copy(gelaendefelder=felder.map { GelaendeFeld(it,if(it==wald) GelaendeTyp.WALD else GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot),
                    EckBelegung(KartenEcke(6,0),EckGebaeudeTyp.HAFEN,bot)),
                    kanten=(0..2).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke(it*2+2,0))) },
                    felder=felder.filter { it!=frei }.map { FeldBelegung(it,when (it) {
                        wald -> FeldAnlage.Wirtschaftsregion(BauteilTyp.FOERSTER)
                        nahe[2] -> FeldAnlage.Wirtschaftsregion(BauteilTyp.SCHREINER)
                        else -> FeldAnlage.Geschaeftsbank
                    }) })))
        return s to frei
    }
    private fun bretterHerstellen(stand: SpielZustand): SpielZustand {
        val feld = stand.karte!!.belegung.felder.single { it.anlage == FeldAnlage.Wirtschaftsregion(BauteilTyp.SCHREINER) }.position
        return engine.anwenden(stand, SpielAktion.VerarbeitungAusfuehren(3, feld, 3)).getOrThrow().zustand
    }
    private fun holzImport()=SpielAktion.MitAuslandHandeln(bot,Rohstoff.BRETTER,1,Geld.cent(130),AussenhandelsArt.IMPORT)
    @Test fun sichererEigenerHolzzyklusVerhindertVorzeitigenBauimport() {
        val (s,_)=start()
        engine.anwenden(s,holzImport()).getOrThrow()
        assertEquals(3,BotStrategie().reserve(s,bot)[Rohstoff.BRETTER])
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(s,bot,listOf(holzImport(),SpielAktion.ZugBeenden))!!.aktion)
    }
    @Test fun einHolzFuerEineFrueherProduzierendeFarmDarfTrotzEigenemNachschubGekauftWerden() {
        val (basis,_)=start()
        val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+
            mapOf(Rohstoff.BRETTER to 2,Rohstoff.ZIEGEL to 3)) else it },
            marktpreise=basis.marktpreise+(Rohstoff.NAHRUNG to Geld.mark(5)))
        assertEquals(6,BotBauPlaner(s,s.spieler.first()).sichererHolzNachschub())
        assertEquals(holzImport(),BotStrategie().entscheiden(s,bot,listOf(holzImport(),SpielAktion.ZugBeenden))!!.aktion)
    }
    private fun frueherBauStart(): Pair<SpielZustand,KartenFeld> {
        val (basis,feld)=start()
        return basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+
            mapOf(Rohstoff.BRETTER to 2,Rohstoff.ZIEGEL to 3)) else it },
            marktpreise=basis.marktpreise+(Rohstoff.NAHRUNG to Geld.mark(5))) to feld
    }
    @Test fun lokalerHolzkaufOhneHafenErfindetKeineAusgleichsexporteUndPausiertNicht() {
        val (basis, _) = frueherBauStart()
        val karte = requireNotNull(basis.karte)
        val angebot = HandelsAngebot(HandelsAngebotId(1), mensch, bot,
            angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to 1), geforderterGeldbetrag = Geld.mark(1),
            erstelltInZug = 0, erstelltInRunde = 1)
        val s = basis.copy(
            karte = karte.copy(belegung = karte.belegung.copy(ecken = karte.belegung.ecken.filter {
                it.typ != EckGebaeudeTyp.HAFEN
            })),
            spieler = basis.spieler.map { if (it.id == mensch) it.copy(rohstoffe = mapOf(Rohstoff.BRETTER to 1)) else it },
            handelsAngebote = listOf(angebot), naechsteAngebotsNummer = 2,
        )
        val kauf = SpielAktion.HandelsangebotAnnehmen(bot, angebot.id)
        assertFalse(KartenAuswertung.kannAussenhandelBetreiben(s.karte!!, bot))
        engine.anwenden(s, kauf).getOrThrow()
        assertNull(BotBauPlaner(s, s.spieler.first()).holzKaufVorziehen(kauf))
        val entscheidung = requireNotNull(BotStrategie().entscheiden(s, bot, listOf(kauf, SpielAktion.ZugBeenden)))
        engine.anwenden(s, entscheidung.aktion).getOrThrow()
        val sitzung = SpielSitzung(s)
        val ok = BotKoordinator(sitzung).schritt()
        assertTrue(sitzung.botFortschritt.meldung, ok)
        assertFalse(sitzung.botFortschritt.pausiert)
    }
    @Test fun gepruefterFrueherVersorgungsbauDarfSeinenEigenenImportbedarfSenken() {
        val (basis,_)=frueherBauStart()
        val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.mark(30),
            rohstoffe=it.rohstoffe+mapOf(Rohstoff.NAHRUNG to 4,Rohstoff.KOHLE to 4)) else it })
        assertNotNull(BotBauPlaner(s,s.spieler.first()).holzKaufVorziehen(holzImport()))
        assertEquals(holzImport(),BotStrategie().entscheiden(s,bot,listOf(holzImport(),SpielAktion.ZugBeenden))!!.aktion)
        val gekauft=engine.anwenden(s,holzImport()).getOrThrow().zustand
        val bau=BotStrategie().entscheiden(gekauft,bot,BotAktionsAuswahl.erlaubteAktionen(gekauft,bot))!!.aktion
        assertTrue(bau is SpielAktion.AnlageErrichten)
        val gebaut=engine.anwenden(gekauft,bau).getOrThrow().zustand
        assertTrue(gebaut.spieler.first().geldkonto>=BotStrategie().bauImportGeldPuffer(gebaut,bot))
        val knapp=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.mark(2)) else it })
        assertNotNull(BotBauPlaner(knapp,knapp.spieler.first()).holzKaufVorziehen(holzImport()))
        assertEquals("Kuenftiger Erloes ersetzt keine heutige Importliquiditaet",SpielAktion.ZugBeenden,
            BotStrategie().entscheiden(knapp,bot,listOf(holzImport(),SpielAktion.ZugBeenden))!!.aktion)
    }
    @Test fun frueherBauBrauchtPositivenAbwickelbarenVorsprungUndBezahlbarenKauf() {
        val (s,feld)=frueherBauStart()
        val schuld=Anleihe(AnleiheId("fruehe-faelligkeit"),bot,Geld.mark(100),100,1,emissionsRunde=0)
        val k=s.karte!!
        val blockiert=s.copy(konflikte=setOf(Konflikt(bot,mensch)),karte=k.copy(belegung=k.belegung.copy(
            kriegseinheiten=listOf(KriegsEinheitBelegung("zeitwert-blockade",KriegsEinheitTyp.KRIEGSSCHIFF,mensch,
                ort=KartenOrt.Kante(KartenKante.zwischen(KartenEcke(6,0),KartenEcke(8,0)))))) ))
        val faelle=listOf(
            s.copy(marktpreise=s.marktpreise+(Rohstoff.NAHRUNG to Geld.cent(1))),
            s.copy(marktpreise=s.marktpreise+(Rohstoff.NAHRUNG to Geld.cent(29))),
            s.copy(marktpreise=s.marktpreise-Rohstoff.NAHRUNG),
            blockiert,
            s.copy(anleihen=mapOf(schuld.id to schuld),bankAnleihen=listOf(schuld.id)),
            s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder+FeldBelegung(feld,FeldAnlage.Geschaeftsbank)))))
        for((index,stand) in faelle.withIndex()) {
            assertNull("Kein tragfaehiger Zeitvorteil $index",BotBauPlaner(stand,stand.spieler.first()).holzKaufVorziehen(holzImport()))
            assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(stand,bot,listOf(holzImport(),SpielAktion.ZugBeenden))!!.aktion)
        }
        // Das Auslandskonto darf gemaess Fachregel negativ werden. Es ist
        // kein fiktives Liquiditaetslimit fuer einen ansonsten erlaubten Export.
        val auslandLeer=s.copy(auslandskonto=Geld.NULL)
        assertNotNull(BotBauPlaner(auslandLeer,auslandLeer.spieler.first()).holzKaufVorziehen(holzImport()))
    }
    @Test fun auchEchteInlandsangeboteUndBestaetigteBotlieferungenKoennenDenBauVorziehen() {
        val (basis,_)=frueherBauStart()
        val angebot=HandelsAngebot(HandelsAngebotId(1),mensch,bot,angeboteneRohstoffe=mapOf(Rohstoff.BRETTER to 1),
            geforderterGeldbetrag=Geld.mark(1),erstelltInZug=0,erstelltInRunde=1)
        val s=basis.copy(spieler=basis.spieler.map { if(it.id==mensch) it.copy(rohstoffe=mapOf(Rohstoff.BRETTER to 1)) else it },
            naechsteAngebotsNummer=2,handelsAngebote=listOf(angebot))
        val annahme=SpielAktion.HandelsangebotAnnehmen(bot,angebot.id)
        assertEquals(annahme,BotStrategie().entscheiden(s,bot,listOf(annahme,SpielAktion.ZugBeenden))!!.aktion)
        val lieferant=basis.copy(spieler=basis.spieler.map { if(it.id==mensch) it.copy(steuerung=SpielerSteuerung.BOT,
            rohstoffe=mapOf(Rohstoff.BRETTER to 1)) else it })
        val anfrage=SpielAktion.HandelsangebotErstellen(bot,mensch,geforderteRohstoffe=mapOf(Rohstoff.BRETTER to 1),angebotenerGeldbetrag=Geld.mark(1))
        assertEquals(anfrage,BotStrategie().entscheiden(lieferant,bot,listOf(anfrage,SpielAktion.ZugBeenden))!!.aktion)
        val mittellos=lieferant.copy(spieler=lieferant.spieler.map { if(it.id==mensch) it.copy(rohstoffe=emptyMap()) else it })
        assertNull(BotBauPlaner(mittellos,mittellos.spieler.first()).holzKaufVorziehen(anfrage))
        assertNull(BotBauPlaner(basis,basis.spieler.first()).holzKaufVorziehen(anfrage))
    }
    @Test fun gleichwertigerFrueherBauNutztDieGuenstigsteBestaetigteHolzlieferung() {
        val (basis,_)=frueherBauStart()
        val anfrage=SpielAktion.HandelsangebotErstellen(bot,mensch,geforderteRohstoffe=mapOf(Rohstoff.BRETTER to 1),angebotenerGeldbetrag=Geld.mark(1))
        val annahme=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
        for(profil in BotProfil.entries) {
            val lieferant=basis.copy(spieler=basis.spieler.map {
                if(it.id==bot) it.copy(botProfil=profil) else it.copy(steuerung=SpielerSteuerung.BOT,rohstoffe=mapOf(Rohstoff.BRETTER to 1)) })
            for(preis in listOf(Geld.cent(120),Geld.cent(80))) {
                val s=lieferant.copy(naechsteAngebotsNummer=2,handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),mensch,bot,
                    angeboteneRohstoffe=mapOf(Rohstoff.BRETTER to 1),geforderterGeldbetrag=preis,erstelltInZug=0,erstelltInRunde=1)))
                val erwartet=if(preis>Geld.mark(1)) anfrage else annahme
                val entscheidung=BotStrategie().entscheiden(s,bot,listOf(holzImport(),anfrage,annahme,SpielAktion.ZugBeenden))!!
                assertEquals("$profil bei Angebot $preis",erwartet,entscheidung.aktion)
                var gekauft=engine.anwenden(s,entscheidung.aktion).getOrThrow().zustand
                if(entscheidung.aktion==anfrage) {
                    val antwort=SpielAktion.HandelsangebotAnnehmen(mensch,HandelsAngebotId(s.naechsteAngebotsNummer))
                    assertEquals(antwort,BotStrategie().entscheiden(gekauft,mensch,listOf(antwort,
                        SpielAktion.HandelsangebotAblehnen(mensch,antwort.angebot)))!!.aktion)
                    gekauft=engine.anwenden(gekauft,antwort).getOrThrow().zustand
                }
                assertEquals(Geld.mark(100)-minOf(preis,Geld.mark(1)),gekauft.spieler.first().geldkonto)
                val bau=BotStrategie().entscheiden(gekauft,bot,BotAktionsAuswahl.erlaubteAktionen(gekauft,bot))!!.aktion
                assertTrue(bau is SpielAktion.AnlageErrichten)
                engine.anwenden(gekauft,bau).getOrThrow()
            }
            val entscheidung=BotStrategie().entscheiden(lieferant,bot,listOf(holzImport(),anfrage,SpielAktion.ZugBeenden))!!
            assertEquals(anfrage,entscheidung.aktion)
            val menschlicherLieferant=lieferant.copy(spieler=lieferant.spieler.map {
                if(it.id==mensch) it.copy(steuerung=SpielerSteuerung.MENSCH) else it })
            assertEquals(holzImport(),BotStrategie().entscheiden(menschlicherLieferant,bot,
                listOf(holzImport(),anfrage,SpielAktion.ZugBeenden))!!.aktion)
        }
    }
    @Test fun zweiUnabhaengigGespielteBaufolgenBestaetigenDenFrueherenErtrag() {
        fun naechstePhase(s: SpielZustand): SpielZustand {
            var stand=s
            for(a in listOf(SpielAktion.ZugBeenden,SpielAktion.ProzugBeginnen(2),SpielAktion.ProzugAbschliessen(2),
                SpielAktion.ZugBeenden,SpielAktion.ProzugBeginnen(3))) stand=engine.anwenden(stand,a).getOrThrow().zustand
            for(v in stand.zugStatus!!.prozug.verwaltungsVerpflichtungen)
                if(v.id !in stand.zugStatus!!.prozug.versorgteStandorte)
                    stand=engine.anwenden(stand,SpielAktion.VerwaltungsstandortVersorgen(3,v.id.ecke)).getOrThrow().zustand
            return engine.anwenden(bretterHerstellen(stand),SpielAktion.ProzugAbschliessen(3)).getOrThrow().zustand
        }
        for(profil in BotProfil.entries) {
            val (basis,feld)=frueherBauStart()
            val s=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            val nachweis=requireNotNull(BotBauPlaner(s,s.spieler.first()).holzKaufVorziehen(holzImport()))
            assertEquals(Geld.cent(915),nachweis.vorteil)
            assertEquals(holzImport(),BotStrategie().entscheiden(s,bot,BotAktionsAuswahl.erlaubteAktionen(s,bot))!!.aktion)
            val gekauft=engine.anwenden(s,holzImport()).getOrThrow().zustand
            val bau=SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF))
            assertEquals(bau,nachweis.bau)
            assertEquals(bau,BotStrategie().entscheiden(gekauft,bot,BotAktionsAuswahl.erlaubteAktionen(gekauft,bot))!!.aktion)
            var frueher=naechstePhase(engine.anwenden(gekauft,bau).getOrThrow().zustand)
            val spaeter=engine.anwenden(naechstePhase(s),bau).getOrThrow().zustand
            assertEquals(3,frueher.spieler.first().rohstoffe.getValue(Rohstoff.NAHRUNG)-spaeter.spieler.first().rohstoffe.getValue(Rohstoff.NAHRUNG))
            assertEquals(1,frueher.spieler.first().rohstoffe.getValue(Rohstoff.BRETTER)-spaeter.spieler.first().rohstoffe.getValue(Rohstoff.BRETTER))
            for((r,q) in listOf(Rohstoff.NAHRUNG to 3,Rohstoff.BRETTER to 1)) {
                val preis=AussenhandelsAuswertung.gesamtpreis(frueher,bot,r,q,AussenhandelsArt.EXPORT)
                frueher=engine.anwenden(frueher,SpielAktion.MitAuslandHandeln(bot,r,q,preis,AussenhandelsArt.EXPORT)).getOrThrow().zustand
            }
            assertEquals(spaeter.spieler.first().rohstoffe,frueher.spieler.first().rohstoffe)
            assertEquals(spaeter.karte!!.belegung.felder.map { it.position to it.anlage },frueher.karte!!.belegung.felder.map { it.position to it.anlage })
            val vorteil=frueher.spieler.first().geldkonto-spaeter.spieler.first().geldkonto
            assertTrue(vorteil>Geld.NULL)
            assertTrue(frueher.ausgeschiedeneSpieler.isEmpty()); assertTrue(spaeter.ausgeschiedeneSpieler.isEmpty())
            println("BOT_BRETTERZEITWERT profil=$profil vorschau=${nachweis.vorteil} realerVorsprung=$vorteil")
        }
    }
    @Test fun nurTatsaechlichErreichbarerUndAusreichenderNachschubWirdAngerechnet() {
        val (s,_)=start(); val k=s.karte!!
        val wald=k.belegung.felder.single { it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.FOERSTER) }.position
        val schwach=k.belegung.felder.first { KartenAuswertung.transportWeg(k,it.position,bot)?.anschlussStaerke==1 }.position
        val weniger=s.copy(karte=k.copy(gelaendefelder=k.gelaendefelder.map {
            when(it.position) { wald -> it.copy(gelaende=GelaendeTyp.EBENE); schwach -> it.copy(gelaende=GelaendeTyp.WALD); else -> it }
        },belegung=k.belegung.copy(felder=k.belegung.felder.map {
            when(it.position) { wald -> it.copy(anlage=FeldAnlage.Geschaeftsbank); schwach -> it.copy(anlage=FeldAnlage.Wirtschaftsregion(BauteilTyp.FOERSTER)); else -> it }
        })))
        assertEquals(2,BotBauPlaner(weniger,weniger.spieler.first()).sichererHolzNachschub())
        val ohneSchreiner = s.copy(karte = k.copy(belegung = k.belegung.copy(felder = k.belegung.felder.filterNot {
            it.anlage == FeldAnlage.Wirtschaftsregion(BauteilTyp.SCHREINER)
        })))
        val ruine=s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map {
            if(it.position==wald) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it })))
        val unversorgt=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to 0)) else it })
        val schuld=Anleihe(AnleiheId("rueckzahlung"),bot,Geld.mark(100),100,1,emissionsRunde=0)
        val unterfinanziert=s.copy(anleihen=mapOf(schuld.id to schuld),bankAnleihen=listOf(schuld.id),
            spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.mark(99)) else it })
        for(stand in listOf(ohneSchreiner,ruine,unversorgt,unterfinanziert)) assertEquals(0,BotBauPlaner(stand,stand.spieler.first()).sichererHolzNachschub())
        for(stand in listOf(weniger,ruine,unversorgt))
            assertEquals(holzImport(),BotStrategie().entscheiden(stand,bot,listOf(holzImport(),SpielAktion.ZugBeenden))!!.aktion)
        val einsFehlt=weniger.copy(spieler=weniger.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.BRETTER to 2)) else it })
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(einsFehlt,bot,listOf(holzImport(),SpielAktion.ZugBeenden))!!.aktion)
    }
    @Test fun inlandskaeufeWerdenNichtZumTeurenErsatzAberGuenstigeAngeboteBleibenMoeglich() {
        val (basis,_)=start()
        val s=basis.copy(spieler=basis.spieler.map { if(it.id==mensch) it.copy(rohstoffe=mapOf(Rohstoff.BRETTER to 3)) else it })
        for(preis in listOf(Geld.cent(50),Geld.mark(1))) {
            val stand=s.copy(naechsteAngebotsNummer=2,handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),mensch,bot,
                angeboteneRohstoffe=mapOf(Rohstoff.BRETTER to 1),geforderterGeldbetrag=preis,erstelltInZug=0,erstelltInRunde=1)))
            val kauf=SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1))
            engine.anwenden(stand,kauf).getOrThrow()
            assertEquals(if(preis==Geld.cent(50)) kauf else SpielAktion.ZugBeenden,
                BotStrategie().entscheiden(stand,bot,listOf(kauf,SpielAktion.ZugBeenden))!!.aktion)
        }
        val anfrage=SpielAktion.HandelsangebotErstellen(bot,mensch,geforderteRohstoffe=mapOf(Rohstoff.BRETTER to 1),angebotenerGeldbetrag=Geld.mark(1))
        assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(s,bot,listOf(anfrage,SpielAktion.ZugBeenden))!!.aktion)
    }
    @Test fun wartenLiefertEchtesBauholzUndErhaeltDasGeldBisZumBau() {
        for(profil in BotProfil.entries) {
            val (basis,feld)=start()
            var stand=basis.copy(spieler=basis.spieler.map { if(it.id==bot) it.copy(botProfil=profil) else it })
            assertEquals(SpielAktion.ZugBeenden,BotStrategie().entscheiden(stand,bot,listOf(holzImport(),SpielAktion.ZugBeenden))!!.aktion)
            for(a in listOf(SpielAktion.ZugBeenden,SpielAktion.ProzugBeginnen(2),SpielAktion.ProzugAbschliessen(2),
                SpielAktion.ZugBeenden,SpielAktion.ProzugBeginnen(3))) stand=engine.anwenden(stand,a).getOrThrow().zustand
            for(v in stand.zugStatus!!.prozug.verwaltungsVerpflichtungen)
                if(v.id !in stand.zugStatus!!.prozug.versorgteStandorte)
                    stand=engine.anwenden(stand,SpielAktion.VerwaltungsstandortVersorgen(3,v.id.ecke)).getOrThrow().zustand
            stand=engine.anwenden(bretterHerstellen(stand),SpielAktion.ProzugAbschliessen(3)).getOrThrow().zustand
            assertEquals(6,stand.spieler.first().rohstoffe[Rohstoff.BRETTER])
            assertEquals(Geld.mark(100),stand.spieler.first().geldkonto)
            val bau=SpielAktion.AnlageErrichten(bot,feld,FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER))
            assertEquals(bau,BotStrategie().entscheiden(stand,bot,listOf(bau,holzImport(),SpielAktion.ZugBeenden))!!.aktion)
            val gebaut=engine.anwenden(stand,bau).getOrThrow().zustand
            assertEquals(Geld.mark(100),gebaut.spieler.first().geldkonto)
            assertEquals(3,gebaut.spieler.first().rohstoffe.getOrDefault(Rohstoff.BRETTER,0))
            assertTrue(gebaut.ausgeschiedeneSpieler.isEmpty())
            assertEquals(gebaut,SpielSitzung(gebaut).alsGespeichertesSpiel(1).sitzung().zustand)
        }
    }
}
