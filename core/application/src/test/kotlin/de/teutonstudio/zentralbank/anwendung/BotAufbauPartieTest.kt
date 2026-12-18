package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.*
import org.junit.Test

class BotAufbauPartieTest {
    @Test fun sechsVorgegebeneWirtschaftsanlagenWerdenVollstaendigPlatziert() {
        val text = requireNotNull(javaClass.getResource("/bot/begrenzte-vorkommen.json")).readText()
        val basis = Json { classDiscriminator = "art"; ignoreUnknownKeys = true }.decodeFromString<SpielZustand>(text)
        val ausstattung = mapOf(BauteilTyp.HAUPTBAHNHOF to 1, BauteilTyp.BAHNHOF to 1,
            BauteilTyp.EISENBAHNLINIE to 6, BauteilTyp.VIEHHOF to 1, BauteilTyp.LEHMINE to 1,
            BauteilTyp.FOERSTER to 1, BauteilTyp.BOHRTURM to 1, BauteilTyp.KOHLEMINE to 1, BauteilTyp.EISENMINE to 1)
        val start = basis.copy(rundeNullRestbestand = basis.spieler.associate { it.id to ausstattung })
        for (neuPlanenNachLaden in listOf(false, true)) {
            var sitzung = SpielSitzung(start)
            var bots = BotKoordinator(sitzung)
            repeat(42) { schritt ->
                if (neuPlanenNachLaden && schritt == 7) {
                    bots.pause(true)
                    sitzung = Json.decodeFromString<GespeichertesSpiel>(
                        Json.encodeToString(sitzung.alsGespeichertesSpiel(1))).sitzung()
                    // Auch ältere Speicherstände ohne verbleibenden Gesamtplan
                    // müssen die noch ausstehenden Anlagen neu planen können.
                    sitzung.botFortschritt = sitzung.botFortschritt.copy(bauPlan = emptyList())
                    bots = BotKoordinator(sitzung)
                    bots.pause(false)
                }
                val ok = bots.schritt()
                assertTrue(sitzung.botFortschritt.meldung, ok)
            }
            assertEquals(Spielabschnitt.REGULAER, sitzung.zustand.spielabschnitt)
            val anlagen = sitzung.zustand.karte!!.belegung.felder
                .map { (it.anlage as FeldAnlage.Wirtschaftsregion).bauteil }.groupingBy { it }.eachCount()
            assertEquals(ausstattung.filterKeys { it.art == BauteilArt.WIRTSCHAFTSREGION }.mapValues { 3 }, anlagen)
            assertEquals(18, sitzung.zustand.karte!!.belegung.kanten.size)
            assertEquals(6, sitzung.zustand.karte!!.belegung.ecken.size)
            assertFalse(sitzung.botFortschritt.pausiert)
        }
    }

    @Test fun botsPlatzierenStartausstattungAufAllenVorlagen() {
        for (datei in de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen.vorlagenDateien) {
            val start = de.teutonstudio.zentralbank.fachlogik.start.erstelleStandardSpiel(listOf("Bot", "Mensch", "Dritter"))
                .let { s -> s.copy(
                    karte = de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen.vorlage(datei).alsSpielkarte(),
                    spieler = s.spieler.mapIndexed { index, p -> if (index == 0) p.copy(steuerung = SpielerSteuerung.BOT) else p }).neuesRegelprofil() }
            val sitzung = SpielSitzung(start)
            val bots = BotKoordinator(sitzung)
            repeat(15) { schritt ->
                val ok = bots.schritt()
                assertTrue("$datei Schritt $schritt: ${sitzung.botFortschritt.meldung}", ok)
            }
            assertFalse(sitzung.botFortschritt.pausiert)
            assertEquals(start.spieler[1].id, sitzung.zustand.aktiverSpieler)
        }
    }

    @Test fun botsPlatzierenDieFreieStandardStartausstattung() {
        val start = de.teutonstudio.zentralbank.fachlogik.start.erstelleStandardSpiel(listOf("Bot", "Mensch", "Dritter"))
            .let { s -> s.copy(spieler = s.spieler.mapIndexed { index, p ->
                if (index == 0) p.copy(steuerung = SpielerSteuerung.BOT) else p
            }) }
        val sitzung = SpielSitzung(start)
        val bots = BotKoordinator(sitzung)
        repeat(15) { assertTrue(sitzung.botFortschritt.meldung, bots.schritt()) }
        assertFalse(sitzung.botFortschritt.pausiert)
        assertEquals(start.spieler[1].id, sitzung.zustand.aktiverSpieler)
        val karte = requireNotNull(sitzung.zustand.karte)
        assertEquals(1, karte.belegung.ecken.size)
        assertEquals(9, karte.belegung.kanten.size)
        assertEquals(5, karte.belegung.felder.size)
    }

    @Test fun dreiBotsErhaltenStartertragUndErreichbareKohlevorkommen() {
        val text = requireNotNull(javaClass.getResource("/bot/begrenzte-vorkommen.json")).readText()
        val start = Json { classDiscriminator="art";ignoreUnknownKeys=true }.decodeFromString<SpielZustand>(text)
        val sitzung = SpielSitzung(start)
        val bots=BotKoordinator(sitzung)
        repeat(33) { assertTrue(sitzung.botFortschritt.meldung,bots.schritt()) }
        assertEquals(Spielabschnitt.REGULAER,sitzung.zustand.spielabschnitt)
        val karte=sitzung.zustand.karte!!
        for(p in start.spieler) {
            val ertrag=KartenAuswertung.abbauErtrag(karte,p.id)
            assertTrue(ertrag.toString(),ertrag.getOrDefault(Rohstoff.NAHRUNG,0)>0)
            assertTrue(ertrag.toString(),ertrag.getOrDefault(Rohstoff.STAMM,0)>0)
            // Direkter Kohlezugang darf einen sofort angeschlossenen Lehmertrag
            // ersetzen. Vollständigkeit und spätere Versorgung werden getrennt geprüft.
            assertTrue("${p.id}: Kohle muss ohne weiteres Schienenprojekt erschließbar sein",
                karte.landNachPosition.keys.any { feld -> karte.vorkommenAn(feld) == VorkommensArt.KOHLE &&
                    KartenAuswertung.transportWeg(karte, feld, p.id, sitzung.zustand.konflikte) != null })
        }
        assertEquals(9,karte.belegung.felder.size)
        assertEquals(18,karte.belegung.kanten.size)
        assertEquals(6,karte.belegung.ecken.size)
    }

    @Test fun siebenBotsPlanenDieGesamteStartausstattung() {
        val hex=KartenHexagon(radius=7)
        val spieler=(0..6).map { Spieler(SpielerId("b$it"),"Bot $it",steuerung=SpielerSteuerung.BOT) }
        val ausstattung=mapOf(BauteilTyp.HAUPTBAHNHOF to 1,BauteilTyp.BAHNHOF to 1,
            BauteilTyp.EISENBAHNLINIE to 6,BauteilTyp.VIEHHOF to 1,BauteilTyp.LEHMINE to 1,BauteilTyp.FOERSTER to 1)
        val s=SpielZustand(spieler=spieler,spielabschnitt=Spielabschnitt.RUNDE_NULL,
            rundeNullRestbestand=spieler.associate { it.id to ausstattung },
            karte=Spielkarte(formatVersion=3,id="sieben",name="Sieben",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,
                    if(it.haelfte==DreieckHaelfte.OBEN)GelaendeTyp.WALD else GelaendeTyp.EBENE) }))
        val sitzung=SpielSitzung(s);val bots=BotKoordinator(sitzung)
        repeat(77) { val ok=bots.schritt();assertTrue(sitzung.botFortschritt.meldung,ok) }
        assertEquals(Spielabschnitt.REGULAER,sitzung.zustand.spielabschnitt)
        for(p in spieler) {
            val ertrag=KartenAuswertung.abbauErtrag(sitzung.zustand.karte!!,p.id)
            for(r in listOf(Rohstoff.NAHRUNG,Rohstoff.STAMM,Rohstoff.LEHM)) assertTrue("${p.id}: $ertrag",ertrag.getOrDefault(r,0)>0)
        }
        assertFalse(sitzung.botFortschritt.pausiert)
    }

    @Test fun insolvenzInVorschauWirdVorDemNaechstenBotAtomarGebucht() {
        val id=SpielerId("bot")
        val spieler=listOf(Spieler(id,"Bot",steuerung=SpielerSteuerung.BOT),Spieler(SpielerId("mensch"),"Mensch"))
        val s=SpielZustand(spieler=spieler,zugStatus=ZugStatus(1,id,ZugPhase.Prozug,
            ProzugStatus(begonnen=true,verwaltungsVerpflichtungen=listOf(VerwaltungsVerpflichtung(
                VerwaltungsVerpflichtungId(1,KartenEcke(0,0)),EckGebaeudeTyp.HAUPTBAHNHOF,mapOf(Rohstoff.NAHRUNG to 3))))))
        val sitzung=SpielSitzung(s)
        sitzung.planungsAktionAnwenden(SpielAktion.ZahlungsunfaehigkeitFeststellen(id,1)).getOrThrow()
        assertTrue(sitzung.vorschauZustand.ergebnis!=null || sitzung.vorschauZustand.aktiverSpieler!=id)
        assertTrue(BotKoordinator(sitzung).schritt())
        assertEquals(sitzung.zustand,sitzung.vorschauZustand)
        assertFalse(sitzung.botFortschritt.pausiert)
        assertTrue(sitzung.fachEreignisse.isNotEmpty())
    }
}
