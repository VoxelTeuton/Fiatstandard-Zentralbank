package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotBauBeschaffungTest {
    private val bot=SpielerId("bot")
    private val lieferant=SpielerId("lieferant")
    private val engine=StandardSpielEngine(false)
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=6)
        val hbf=KartenEcke(0,0)
        val nahrung=angrenzendeFelder(hbf).take(2).toSet()
        val kohle=angrenzendeFelder(KartenEcke(8,0)).filter { it.ecken().any { e -> e.x>8 } }.take(2).toSet()
        return SpielZustand(spieler=listOf(Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
            rohstoffe=mapOf(Rohstoff.BRETTER to 5,Rohstoff.ZIEGEL to 2,Rohstoff.STAHL to 3,Rohstoff.NAHRUNG to 20,Rohstoff.KOHLE to 20)),
            Spieler(lieferant,"Lieferant",steuerung=SpielerSteuerung.BOT,rohstoffe=mapOf(Rohstoff.STAHL to 1))),
            rundenzähler=1,aktiverSpieler=bot,marktpreise=Rohstoff.entries.associateWith { Geld.mark(1) },
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(formatVersion=3,id="baubeschaffung",name="Baubeschaffung",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(hbf,EckGebaeudeTyp.HAUPTBAHNHOF,bot)),
                    kanten=listOf(KantenBelegung(KartenKante.zwischen(hbf,KartenEcke(2,0)))),
                    felder=hex.felder().map { f -> FeldBelegung(f,when(f) {
                        in nahrung -> FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF)
                        in kohle -> FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE)
                        else -> FeldAnlage.Geschaeftsbank
                    }) })))
    }
    private fun plan(s: SpielZustand)=BotBauBeschaffung().planen(s,bot,BotAktionsAuswahl.erlaubteAktionen(s,bot))
    @Test fun projektVorschauBehaeltGenauDieBaukandidatenDerNormalenBotAuswahl() {
        val basis = start()
        val karte = requireNotNull(basis.karte)
        val frei = basis.copy(karte = karte.copy(belegung = karte.belegung.copy(felder = emptyList())))
        for (s in listOf(basis, frei, frei.copy(spieler = frei.spieler.map { it.copy(rohstoffe = emptyMap()) }))) {
            val erwartet = BotAktionsAuswahl.erlaubteAktionen(s, bot).filter {
                it is SpielAktion.AnlageErrichten || it is SpielAktion.EckGebaeudeBauen || it is SpielAktion.SchieneBauen
            }
            assertEquals(erwartet, BotAktionsAuswahl.erlaubteAufbauAktionen(s, bot))
        }
    }
    @Test fun gezielteAnfrageBeschafftDieFehlendeStahleinheitVonEinemWirklichLieferfaehigenBot() {
        val s=start()
        assertNull(BotBauPlaner(s,s.spieler.first()).schienenProjekt(BotAktionsAuswahl.erlaubteAktionen(s,bot)))
        val a=requireNotNull(plan(s)).first as SpielAktion.HandelsangebotErstellen
        assertEquals(mapOf(Rohstoff.STAHL to 1),a.geforderteRohstoffe)
        assertEquals(lieferant,a.empfaenger)
        var probe=engine.anwenden(s,a).getOrThrow().zustand
        val angebot=probe.handelsAngebote.single()
        probe=engine.anwenden(probe,SpielAktion.HandelsangebotAnnehmen(lieferant,angebot.id)).getOrThrow().zustand
        assertEquals(4,probe.spieler.first().rohstoffe[Rohstoff.STAHL])
        assertNotNull(BotBauPlaner(probe,probe.spieler.first()).schienenProjekt(BotAktionsAuswahl.erlaubteAktionen(probe,bot)))
        assertEquals(3,s.spieler.first().rohstoffe[Rohstoff.STAHL])
    }
    @Test fun fehlendeLieferungFehlendesRestmaterialUndFehlenderMehrertragVerhindernDieAnfrage() {
        val s=start()
        assertNull(plan(s.copy(spieler=s.spieler.map { if(it.id==lieferant) it.copy(rohstoffe=emptyMap()) else it })))
        assertNull(plan(s.copy(spieler=s.spieler.map { if(it.id==lieferant) it.copy(steuerung=SpielerSteuerung.MENSCH) else it })))
        assertNull(plan(s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.NULL) else it })))
        assertNull(plan(s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.BRETTER to 3)) else it })))
        val k=s.karte!!
        val zerstoert=k.belegung.felder.map {
            if(it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE)) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it }
        assertNull(plan(s.copy(karte=k.copy(belegung=k.belegung.copy(felder=zerstoert)))))
    }
    @Test fun vorhandenesGuenstigesAngebotWirdFuerDasProjektAngenommenUndNichtDoppeltAngefragt() {
        val s=start().copy(handelsAngebote=listOf(HandelsAngebot(HandelsAngebotId(1),lieferant,bot,
            angeboteneRohstoffe=mapOf(Rohstoff.STAHL to 1),geforderterGeldbetrag=Geld.mark(1),erstelltInZug=1,erstelltInRunde=1)),naechsteAngebotsNummer=2)
        assertEquals(SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1)),requireNotNull(plan(s)).first)
        val teuer=s.copy(handelsAngebote=s.handelsAngebote.map { it.copy(geforderterGeldbetrag=Geld.mark(100)) })
        val nurAnnahme=listOf(SpielAktion.HandelsangebotAnnehmen(bot,HandelsAngebotId(1)))
        assertNull(BotBauBeschaffung().planen(teuer,bot,nurAnnahme))
        val ohneAngebot=start()
        val anfrage=requireNotNull(plan(ohneAngebot)).first
        val offen=engine.anwenden(ohneAngebot,anfrage).getOrThrow().zustand
        assertNull(plan(offen))
    }
    @Test fun gleichwertigeLieferungenPruefenDasselbeErfolgloseProjektNurEinmalUndNeueKarteErneut() {
        val basis=start()
        val angebote=(1L..2L).map { n -> HandelsAngebot(HandelsAngebotId(n),lieferant,bot,
            angeboteneRohstoffe=mapOf(Rohstoff.STAHL to 1),geforderterGeldbetrag=Geld.mark(1),erstelltInZug=1,erstelltInRunde=1) }
        val s=basis.copy(handelsAngebote=angebote,naechsteAngebotsNummer=3)
        val aktionen=angebote.map { SpielAktion.HandelsangebotAnnehmen(bot,it.id) }
        val k=s.karte!!
        val ohneErtrag=s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map {
            if(it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE)) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it })))
        var pruefungen=0
        val planer=BotBauBeschaffung { stand,id ->
            pruefungen++
            val erlaubt=de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung.erlaubteAktionenVomTyp(stand,id,SpielAktion.SchieneBauen::class).aktionen
            BotBauPlaner(stand,stand.spieler.single { it.id==id }).schienenProjekt(erlaubt)
        }
        for(a in aktionen) engine.anwenden(ohneErtrag,a).getOrThrow()
        assertNull(planer.planen(ohneErtrag,bot,aktionen))
        assertEquals("Gleicher Käuferbestand und gleiches Geld nach zwei legalen Lieferungen",1,pruefungen)
        assertEquals(aktionen.first(),requireNotNull(planer.planen(s,bot,aktionen)).first)
        assertEquals("Ein neuer Kartenstand darf kein altes negatives Ergebnis übernehmen",2,pruefungen)
    }
    @Test fun unterschiedlicheRestkontenWerdenGetrenntUndUnbezahlbareKaeufeVorabVerworfen() {
        val basis=start()
        val k=basis.karte!!
        val angebote=listOf(Geld.cent(50),Geld.mark(1)).mapIndexed { i,preis -> HandelsAngebot(HandelsAngebotId(i+1L),lieferant,bot,
            angeboteneRohstoffe=mapOf(Rohstoff.STAHL to 1),geforderterGeldbetrag=preis,erstelltInZug=1,erstelltInRunde=1) }
        val s=basis.copy(handelsAngebote=angebote,naechsteAngebotsNummer=3,
            karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.map {
                if(it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE)) it.copy(zustand=AnlagenZustand.ZERSTOERT) else it })))
        val aktionen=angebote.map { SpielAktion.HandelsangebotAnnehmen(bot,it.id) }
        var pruefungen=0
        val planer=BotBauBeschaffung { stand,id ->
            pruefungen++
            val erlaubt=de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung.erlaubteAktionenVomTyp(stand,id,SpielAktion.SchieneBauen::class).aktionen
            BotBauPlaner(stand,stand.spieler.single { it.id==id }).schienenProjekt(erlaubt)
        }
        assertNull(planer.planen(s,bot,aktionen))
        assertEquals(2,pruefungen)
        val arm=s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.NULL) else it })
        assertNull(planer.planen(arm,bot,aktionen))
        assertEquals("Unbezahlbare Käufe brauchen keine Bauprüfung",2,pruefungen)
    }
    @Test fun koordinatorBeschafftStahlBautDreiSchienenUndNeuenBahnhofBeiAllenProfilen() {
        for(profil in BotProfil.entries) {
            val s=start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==bot) p.copy(botProfil=profil) else p }) }
            val sitzung=SpielSitzung(s); val bots=BotKoordinator(sitzung)
            var schritte=0
            while(sitzung.zustand.karte!!.belegung.ecken.size<2 && schritte++<100) assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(2,sitzung.vorschauZustand.karte!!.belegung.ecken.size)
            assertEquals(2,KartenAuswertung.abbauErtrag(sitzung.vorschauZustand.karte!!,bot)[Rohstoff.KOHLE])
            while(sitzung.zustand.aktiverSpieler==bot && schritte++<120) assertTrue(bots.schritt())
            assertEquals(4,sitzung.zustand.karte!!.belegung.kanten.size)
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_BAUBESCHAFFUNG profil=$profil schritte=$schritte bahnhof=2 kohle=2")
        }
    }
}
