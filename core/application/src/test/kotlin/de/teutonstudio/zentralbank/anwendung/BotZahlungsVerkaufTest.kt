package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotZahlungsVerkaufTest {
    private val schuldner=SpielerId("schuldner")
    private val kaeufer=SpielerId("kaeufer")
    private val engine=StandardSpielEngine(false)
    private fun start(): SpielZustand {
        val hex=KartenHexagon(radius=6)
        val schuld=Anleihe(AnleiheId("schuld"),schuldner,Geld.mark(100),500,5,emissionsRunde=0)
        val anlagen=listOf(KartenEcke(0,0),KartenEcke(8,0)).flatMap { e ->
            angrenzendeFelder(e).take(2).zip(listOf(BauteilTyp.VIEHHOF,BauteilTyp.KOHLEMINE)).map { (f,t) ->
                FeldBelegung(f,FeldAnlage.Wirtschaftsregion(t)) }
        }
        return SpielZustand(spieler=listOf(
            Spieler(schuldner,"Schuldner",steuerung=SpielerSteuerung.BOT,rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,
                Rohstoff.KOHLE to 30,Rohstoff.BRETTER to 3,Rohstoff.ZIEGEL to 2,Rohstoff.EISEN to 3)),
            Spieler(kaeufer,"Käufer",steuerung=SpielerSteuerung.BOT,geldkonto=Geld.mark(100),
                rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30,Rohstoff.BRETTER to 3,Rohstoff.LEHM to 3))),
            rundenzähler=1,aktiverSpieler=schuldner,zugStatus=ZugStatus(1,schuldner,ZugPhase.Prozug),
            anleihen=mapOf(schuld.id to schuld),bankAnleihen=listOf(schuld.id),
            marktpreise=Rohstoff.entries.associateWith { Geld.mark(3) },
            karte=Spielkarte(formatVersion=3,id="zahlungsverkauf",name="Zahlungsverkauf",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(felder=anlagen,ecken=listOf(
                    EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,schuldner),
                    EckBelegung(KartenEcke(8,0),EckGebaeudeTyp.HAUPTBAHNHOF,kaeufer)))))
    }
    private fun begonnen(s: SpielZustand=start())=engine.anwenden(s,SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand
    @Test fun liquideZahlungenSchuetzenBaustoffeMittelloserSchuldnerDarfSieVerkaufen() {
        val s=begonnen()
        assertEquals(0,BotStrategie().reserve(s,schuldner).getOrDefault(Rohstoff.ZIEGEL,0))
        val gedeckt=s.copy(spieler=s.spieler.map { if(it.id==schuldner) it.copy(geldkonto=Geld.mark(10)) else it })
        assertEquals(2,BotStrategie().reserve(gedeckt,schuldner)[Rohstoff.ZIEGEL])
    }
    @Test fun zweiTeilVerkaeufeWerdenVorInsolvenzAngenommenUndZinsWirdBezahlt() {
        for(profil in BotProfil.entries) {
            var s=begonnen(start().let { it.copy(spieler=it.spieler.map { p -> if(p.id==schuldner) p.copy(botProfil=profil) else p }) })
            for(nummer in 1L..2L) {
                val angebot=HandelsAngebot(HandelsAngebotId(nummer),kaeufer,schuldner,geforderteRohstoffe=mapOf(Rohstoff.ZIEGEL to 1),
                    angebotenerGeldbetrag=Geld.mark(3),erstelltInZug=1,erstelltInRunde=1)
                s=s.copy(handelsAngebote=s.handelsAngebote+angebot,naechsteAngebotsNummer=nummer+1)
                val a=SpielAktion.HandelsangebotAnnehmen(schuldner,angebot.id)
                assertEquals(a,BotStrategie().entscheiden(s,schuldner,listOf(a,SpielAktion.ZahlungsunfaehigkeitFeststellen(schuldner,1)))!!.aktion)
                s=engine.anwenden(s,a).getOrThrow().zustand
                assertEquals(Geld.mark(nummer*3),s.spieler.first().geldkonto)
            }
            val pflicht=s.zugStatus!!.prozug.verbindlichkeiten.single()
            assertEquals(Geld.mark(5),pflicht.betrag)
            s=engine.anwenden(s,SpielAktion.VerbindlichkeitBegleichen(1,pflicht.id)).getOrThrow().zustand
            s=engine.anwenden(s,SpielAktion.ProzugAbschliessen(1)).getOrThrow().zustand
            assertEquals(Geld.mark(1),s.spieler.first().geldkonto)
            assertEquals(Geld.mark(94),s.spieler.last().geldkonto)
            assertTrue(s.ausgeschiedeneSpieler.isEmpty())
        }
    }
    @Test fun ohneOeffentlichenPreisNutztMittelloserVerkaeuferDiePreisvorstellungDesZahlers() {
        val s=begonnen(start().copy(marktpreise=emptyMap()))
        val angebot=BotHandelsPakete.erzeugen(s,schuldner).single { it.angeboteneRohstoffe==mapOf(Rohstoff.ZIEGEL to 2) }
        assertTrue(angebot.geforderterGeldbetrag>Geld.NULL)
        assertEquals(angebot,BotStrategie().entscheiden(s,schuldner,listOf(angebot,SpielAktion.ZahlungsunfaehigkeitFeststellen(schuldner,1)))!!.aktion)
        val anfrage=HandelsAngebot(HandelsAngebotId(1),kaeufer,schuldner,geforderteRohstoffe=mapOf(Rohstoff.ZIEGEL to 2),
            angebotenerGeldbetrag=angebot.geforderterGeldbetrag,erstelltInZug=1,erstelltInRunde=1)
        val angefragt=s.copy(handelsAngebote=listOf(anfrage),naechsteAngebotsNummer=2)
        val verkauf=SpielAktion.HandelsangebotAnnehmen(schuldner,anfrage.id)
        assertEquals(verkauf,BotStrategie().entscheiden(angefragt,schuldner,listOf(verkauf,SpielAktion.ZahlungsunfaehigkeitFeststellen(schuldner,1)))!!.aktion)
        var probe=engine.anwenden(s,angebot).getOrThrow().zustand
        val annehmen=SpielAktion.HandelsangebotAnnehmen(kaeufer,probe.handelsAngebote.single().id)
        probe=engine.anwenden(probe,annehmen).getOrThrow().zustand
        assertEquals(angebot.geforderterGeldbetrag,probe.spieler.first().geldkonto)
        assertEquals(Geld.mark(100)-angebot.geforderterGeldbetrag,probe.spieler.last().geldkonto)
        val beideMittellos=s.copy(spieler=s.spieler.map { it.copy(geldkonto=Geld.NULL) })
        assertTrue(BotHandelsPakete.erzeugen(beideMittellos,schuldner).isEmpty())
    }
    @Test fun fehlendesGeldGibtKeineTatsaechlichBenoetigteNahrungZumVerkaufFrei() {
        val s=start(); val k=s.karte!!
        val farm=angrenzendeFelder(KartenEcke(0,0)).first()
        val knapp=begonnen(s.copy(karte=k.copy(belegung=k.belegung.copy(felder=k.belegung.felder.filter { it.position!=farm })),
            spieler=s.spieler.map { if(it.id==schuldner) it.copy(rohstoffe=it.rohstoffe+(Rohstoff.NAHRUNG to 3)) else it }))
        val angebot=HandelsAngebot(HandelsAngebotId(1),kaeufer,schuldner,geforderteRohstoffe=mapOf(Rohstoff.NAHRUNG to 1),
            angebotenerGeldbetrag=Geld.mark(3),erstelltInZug=1,erstelltInRunde=1)
        val stand=knapp.copy(handelsAngebote=listOf(angebot),naechsteAngebotsNummer=2)
        assertNull(BotStrategie().entscheiden(stand,schuldner,listOf(SpielAktion.HandelsangebotAnnehmen(schuldner,angebot.id))))
    }
    @Test fun koordinatorBezahltZinsUndKaeuferErreichtEchteZiegelproduktion() {
        for(profil in BotProfil.entries) {
            // Zwei Zinsperioden überbrücken, bis der Käufer seinen Brenner tatsächlich betreibt.
            val basis=start(); val s=basis.copy(marktpreise=basis.marktpreise+(Rohstoff.ZIEGEL to Geld.mark(6)),
                spieler=basis.spieler.map { if(it.id==schuldner) it.copy(botProfil=profil) else it })
            val sitzung=SpielSitzung(s)
            val bots=BotKoordinator(sitzung,entscheide={ stand,id,aktionen,ausgeschlossen ->
                BotStrategie().entscheiden(stand,id,aktionen,ausgeschlossen)?.also {
                    println("BOT_ZAHLUNG_SCHRITT profil=$profil runde=${stand.rundenzähler} spieler=$id konto=${stand.spieler.single { p -> p.id==id }.geldkonto} aktion=${it.aktion}")
                }
            })
            var schritte=0
            while(sitzung.zustand.spieler.last().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0)<3 && schritte++<100)
                assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
            assertTrue(sitzung.fachEreignisse.any { it is SpielEreignis.VerbindlichkeitBeglichen })
            assertTrue(sitzung.fachEreignisse.any { it is SpielEreignis.VerarbeitungAusgefuehrt })
            assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            println("BOT_ZAHLUNGSVERKAUF profil=$profil schritte=$schritte runde=${sitzung.zustand.rundenzähler} konto=${sitzung.zustand.spieler.first().geldkonto} ziegel=${sitzung.zustand.spieler.last().rohstoffe[Rohstoff.ZIEGEL]}")
        }
    }
}
