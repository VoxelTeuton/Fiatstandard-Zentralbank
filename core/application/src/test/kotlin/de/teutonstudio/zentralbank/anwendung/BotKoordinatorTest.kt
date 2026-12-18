package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import org.junit.Assert.*
import org.junit.Test

class BotKoordinatorTest {
    private val bot = SpielerId("bot")
    private val mensch = SpielerId("mensch")
    private fun start(n: Int = 3): SpielZustand = SpielZustand(
        spieler = (0 until n).map { i -> Spieler(if (i == 0) bot else if (i == 1) mensch else SpielerId("p$i"), "Spieler $i",
            steuerung = if (i == 0) SpielerSteuerung.BOT else SpielerSteuerung.MENSCH) },
        zugStatus = ZugStatus(1, bot, ZugPhase.Prozug),
    )

    @Test fun botBestaetigtMilitaersiegNurEinmalUndKannDenFreiwilligenFriedenAblehnen() {
        for (verbindlich in listOf(true, false)) {
            val krieg = Konflikt(mensch, bot)
            val typ = if (verbindlich) EckGebaeudeTyp.HAUPTBAHNHOF else EckGebaeudeTyp.BAHNHOF
            val sieg = Belagerungssieg(krieg.id, KartenEcke(0, 0), typ, mensch, bot, typ.belagerungsRunden, emptyMap())
            val s = start(2)
            val basis = s.copy(spieler = s.spieler.map { if (it.id == bot) it.copy(botProfil = BotProfil.AGGRESSIV) else it },
                aktiverSpieler = mensch, zugStatus = ZugStatus(5, mensch, ZugPhase.Zug),
                rundenzähler = 9, konflikte = setOf(krieg), offeneSiege = listOf(sieg)).neuesRegelprofil()
            val sitzung = GespeichertesSpiel(1, basis, listOf(
                de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.BelagerungGewonnen(krieg.id))).sitzung()
            val u = sitzung.zustand.kriegsurkunden.single()
            sitzung.planungsAktionAnwenden(SpielAktion.KriegsurkundeBeantworten(
                mensch, u.vertrag.id, u.fassung, zeichen = "M")).getOrThrow()
            val bots = BotKoordinator(sitzung)
            assertTrue(bots.schritt())
            val ergebnis = sitzung.zustand.kriegsurkunden.single()
            assertEquals(verbindlich, sitzung.zustand.konflikte.isEmpty())
            if (verbindlich) assertEquals(krieg.teilnehmer, ergebnis.unterschriften.keys)
            else assertEquals(bot, ergebnis.abgelehntVon)
            val geladen = sitzung.alsGespeichertesSpiel(1).sitzung()
            assertFalse(BotKoordinator(geladen).schritt())
            assertFalse(geladen.botFortschritt.pausiert)
            assertEquals(ergebnis, geladen.zustand.kriegsurkunden.single())
        }
    }

    @Test fun fortsetzenNachLadenReserviertKeinenUngebuchtenErtrag() {
        val ertrag = mapOf(Rohstoff.BRETTER to 2)
        val ort = VerwaltungsVerpflichtung(VerwaltungsVerpflichtungId(1, KartenEcke(2, 4)),
            EckGebaeudeTyp.HAUPTBAHNHOF, emptyMap(), auszahlbarerErtrag = ertrag)
        val s = SpielSitzung(start().copy(
            zugStatus = ZugStatus(1, bot, ZugPhase.Zug, ProzugStatus(begonnen = true,
                verwaltungsVerpflichtungen = listOf(ort))),
            marktpreise = mapOf(Rohstoff.BRETTER to Geld.mark(2)),
        ).neuesRegelprofil())
        assertTrue(s.zustand.frei(bot).rohstoffe.isEmpty())
        assertEquals(ertrag, s.vorschauZustand.frei(bot).rohstoffe)
        assertTrue(s.planAuswertung(bot)!!.verlauf!!.sperren.isEmpty())
        BotKoordinator(s).pause(true)
        val geladen = Json.decodeFromString<GespeichertesSpiel>(Json.encodeToString(s.alsGespeichertesSpiel(1))).sitzung()
        val bots = BotKoordinator(geladen)
        assertFalse(bots.schritt(interaktiv = true))
        bots.pause(false)
        val weiter = bots.schritt(interaktiv = true)
        assertTrue(geladen.botFortschritt.meldung, weiter)
        assertFalse(geladen.botFortschritt.pausiert)
        assertNull(geladen.botFortschritt.handelsblatt)
        assertTrue(geladen.zustand.handelsAngebote.isEmpty())
        assertEquals(mensch, geladen.zustand.aktiverSpieler)
        assertEquals(ertrag, geladen.zustand.frei(bot).rohstoffe)
    }

    @Test fun antwortEinesMenschenBlockiertNurBisZurEntscheidung() {
        val krieg = KriegId("angebot")
        val basis = start().copy(
            zugStatus = ZugStatus(1, bot, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            konflikte = setOf(Konflikt(bot, mensch, krieg)),
        )
        val sitzung = SpielSitzung(basis)
        sitzung.planungsAktionAnwenden(SpielAktion.WaffenstillstandAnbieten(bot, krieg, mensch)).getOrThrow()
        val wartend = BotKoordinator(sitzung)
        val revision = sitzung.revision
        assertFalse(wartend.schritt())
        assertFalse(sitzung.botFortschritt.pausiert)
        assertTrue(sitzung.botFortschritt.wartetAufMenschen)
        assertEquals(revision, sitzung.revision)
        val wiederDa = sitzung.alsGespeichertesSpiel(1).sitzung()
        assertTrue(wiederDa.botFortschritt.wartetAufMenschen)
        wiederDa.planungsAktionAnwenden(SpielAktion.WaffenstillstandAblehnen(mensch, krieg, bot)).getOrThrow()
        val fortsetzen = BotKoordinator(wiederDa) { _, _, aktionen, _ ->
            BotEntscheidung(aktionen.single { it == SpielAktion.ZugBeenden }, "Abschluss nach Antwort")
        }
        assertTrue(fortsetzen.schritt())
        assertFalse(wiederDa.botFortschritt.wartetAufMenschen)
        assertEquals(mensch, wiederDa.zustand.aktiverSpieler)
    }

    @Test fun dreiUndSiebenSpielerUebergebenAnDenMenschenOhneDessenZugAuszufuehren() {
        for (n in listOf(3, 7)) {
            val sitzung = SpielSitzung(start(n))
            val koordinator = BotKoordinator(sitzung)
            repeat(5) { koordinator.schritt() }
            assertEquals(mensch, sitzung.zustand.aktiverSpieler)
            val ereignisse = sitzung.fachEreignisse
            assertFalse(koordinator.schritt())
            assertEquals(ereignisse, sitzung.fachEreignisse)
            assertFalse(sitzung.botFortschritt.pausiert)
        }
    }
    @Test fun speichernZwischenPlanungUndAbschlussWiederholtKeineBuchung() {
        val s = SpielSitzung(start())
        val bots = BotKoordinator(s)
        assertTrue(bots.schritt())
        val json = Json.encodeToString(s.alsGespeichertesSpiel(1))
        val geladen = Json.decodeFromString<GespeichertesSpiel>(json).sitzung()
        assertEquals(s.botFortschritt, geladen.botFortschritt)
        val neu = BotKoordinator(geladen)
        repeat(4) { neu.schritt() }
        val frisch = SpielSitzung(start())
        repeat(5) { BotKoordinator(frisch).schritt() }
        assertEquals(frisch.zustand, geladen.zustand)
        assertEquals(frisch.fachEreignisse, geladen.fachEreignisse)
    }
    @Test fun pauseUndUnbekannteStrategieErzeugenKeineSpielaktion() {
        val s = SpielSitzung(start())
        val bots = BotKoordinator(s)
        bots.pause(true)
        assertFalse(bots.schritt())
        assertTrue(s.fachEreignisse.isEmpty())
        bots.pause(false)
        assertTrue(bots.schritt())
        val unbekannt = SpielSitzung(start().let { it.copy(spieler = it.spieler.map { p -> p.copy(botStrategieVersion = 999) }) })
        assertFalse(BotKoordinator(unbekannt).schritt())
        assertTrue(unbekannt.botFortschritt.pausiert)
        assertTrue(unbekannt.fachEreignisse.isEmpty())
    }
    private fun handel(preis: Geld): SpielZustand {
        val hex = KartenHexagon(radius = 3)
        val felder = hex.felder()
        val ecke = felder.first().ecken().first()
        val s = start().copy(spieler = listOf(
            Spieler(bot, "Bot", geldkonto = Geld.mark(100), steuerung = SpielerSteuerung.BOT),
            Spieler(mensch, "Mensch", rohstoffe = mapOf(Rohstoff.NAHRUNG to 9)),
            Spieler(SpielerId("dritter"), "Dritter")),
            karte = Spielkarte(id = "handel", name = "Handel", hexagon = hex,
                gelaendefelder = felder.map { GelaendeFeld(it, GelaendeTyp.EBENE) },
                belegung = KartenBelegung(ecken = listOf(EckBelegung(ecke, EckGebaeudeTyp.HAUPTBAHNHOF, bot)))),
            aktiverSpieler = mensch,
            zugStatus = ZugStatus(1, mensch, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            marktpreise = mapOf(Rohstoff.NAHRUNG to Geld.mark(2)))
        return StandardSpielEngine(false).anwenden(s, SpielAktion.HandelsangebotErstellen(mensch, bot,
            angeboteneRohstoffe = mapOf(Rohstoff.NAHRUNG to 2), geforderterGeldbetrag = preis)).getOrThrow().zustand
    }
    @Test fun botReagiertImMenschenzugUndBeachtetPreisUndPflichtreserve() {
        val gut = SpielSitzung(handel(Geld.mark(3)))
        assertTrue(BotKoordinator(gut).schritt())
        assertEquals(2, gut.zustand.spieler.first().rohstoffe[Rohstoff.NAHRUNG])
        assertEquals(mensch, gut.zustand.aktiverSpieler)
        assertEquals(HandelsAngebotStatus.ANGENOMMEN, gut.zustand.handelsAngebote.single().status)
        val schlecht = SpielSitzung(handel(Geld.mark(9)))
        assertTrue(BotKoordinator(schlecht).schritt())
        assertEquals(HandelsAngebotStatus.ABGELEHNT, schlecht.zustand.handelsAngebote.single().status)
        assertEquals(Geld.mark(100), schlecht.zustand.spieler.first().geldkonto)
    }
    @Test fun aktionsgrenzeSchliesstLegalAbStattEineNiederlageZuErfinden() {
        val s = SpielSitzung(start())
        val key = "${s.zustand.rundenzähler}:${s.zustand.aktiverSpieler}:${s.zustand.zugStatus?.zugId}:${s.zustand.zugStatus?.phase}:${s.zustand.spielabschnitt}"
        s.botFortschritt = s.botFortschritt.copy(phase = key, schritte = 64)
        assertTrue(BotKoordinator(s).schritt())
        assertNull(s.zustand.ergebnis)
        assertEquals(ZugPhase.Epizug, s.zustand.zugStatus!!.phase)
    }
    @Test fun aktionsgrenzeOhneLegalemAbschlussPausiertOhneInsolvenz() {
        val s = SpielSitzung(start().copy(zugStatus = ZugStatus(1, bot, ZugPhase.Prozug,
            ProzugStatus(begonnen = true, verwaltungsVerpflichtungen = listOf(VerwaltungsVerpflichtung(
                VerwaltungsVerpflichtungId(1, KartenEcke(2, 4)), EckGebaeudeTyp.HAUPTBAHNHOF,
                mapOf(Rohstoff.NAHRUNG to 3)))))))
        val key = "${s.zustand.rundenzähler}:${s.zustand.aktiverSpieler}:${s.zustand.zugStatus?.zugId}:${s.zustand.zugStatus?.phase}:${s.zustand.spielabschnitt}"
        s.botFortschritt = s.botFortschritt.copy(phase = key, schritte = 64)
        assertFalse(BotKoordinator(s).schritt())
        assertTrue(s.botFortschritt.pausiert)
        assertTrue(s.fachEreignisse.isEmpty())
        assertNull(s.zustand.ergebnis)
    }
    @Test fun einGutesVerkaufsangebotVerbrauchtKeineVersorgungsreserve() {
        val basis = handel(Geld.mark(3)).let { s -> s.copy(handelsAngebote = emptyList(), spieler = s.spieler.map {
            if (it.id == bot) it.copy(rohstoffe = mapOf(Rohstoff.NAHRUNG to 6)) else it
        }) }
        val angeboten = StandardSpielEngine(false).anwenden(basis,
            SpielAktion.HandelsangebotErstellen(mensch, bot, geforderteRohstoffe = mapOf(Rohstoff.NAHRUNG to 4),
                angebotenerGeldbetrag = Geld.mark(20))).getOrThrow().zustand
        val sitzung = SpielSitzung(angeboten)
        assertTrue(BotKoordinator(sitzung).schritt())
        assertEquals(HandelsAngebotStatus.ABGELEHNT, sitzung.zustand.handelsAngebote.single().status)
        assertEquals(6, sitzung.zustand.spieler.first().rohstoffe[Rohstoff.NAHRUNG])
    }
    @Test fun fremdeUnbestaetigtePlanungIstKeineWareFuerEineBotReaktion() {
        val basis = handel(Geld.mark(3)).let { s -> s.copy(spieler = s.spieler.map {
            if (it.id == mensch) it.copy(rohstoffe = emptyMap(), geldkonto = Geld.mark(10))
            else if (it.id.wert == "dritter") it.copy(rohstoffe = mapOf(Rohstoff.NAHRUNG to 2)) else it
        }) }
        val sitzung = SpielSitzung(basis)
        sitzung.planungsAktionAnwenden(SpielAktion.RohstoffHandeln(mensch, SpielerId("dritter"),
            Rohstoff.NAHRUNG, 2, Geld.mark(1))).getOrThrow()
        BotKoordinator(sitzung).schritt()
        assertEquals(0, sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.NAHRUNG, 0))
        assertTrue(sitzung.fachEreignisse.none { it is de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.HandelsangebotAngenommen })
    }

    @Test fun pauseWaehrendBerechnungVerwirftDieUeberholteEntscheidung() {
        val sitzung = SpielSitzung(start())
        val gestartet = java.util.concurrent.CountDownLatch(1)
        val freigabe = java.util.concurrent.CountDownLatch(1)
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val bots = BotKoordinator(sitzung, entscheide = { s, id, aktionen, aus ->
                gestartet.countDown()
                check(freigabe.await(5, java.util.concurrent.TimeUnit.SECONDS))
                BotStrategie().entscheiden(s, id, aktionen, aus)
            })
            val lauf = executor.submit<Boolean> { bots.schritt() }
            assertTrue(gestartet.await(2, java.util.concurrent.TimeUnit.SECONDS))
            bots.pause(true)
            freigabe.countDown()
            lauf.get(2, java.util.concurrent.TimeUnit.SECONDS)
            assertTrue(sitzung.botFortschritt.pausiert)
            assertTrue(sitzung.fachEreignisse.isEmpty())
        } finally { freigabe.countDown(); executor.shutdownNow() }
    }
    @Test fun strategieFehlerPausiertSichtbarOhneSpielverlust() {
        val sitzung = SpielSitzung(start())
        val bots = BotKoordinator(sitzung, entscheide = { _, _, _, _ -> error("Testdiagnose") })
        assertFalse(bots.schritt())
        assertTrue(sitzung.botFortschritt.pausiert)
        assertTrue(sitzung.botFortschritt.meldung.contains("Testdiagnose"))
        assertTrue(sitzung.fachEreignisse.isEmpty())
        assertNull(sitzung.zustand.ergebnis)
    }

    @Test fun reineBotPartienMitDreiBisSiebenSpielernLaufenUeberDenRundenwechsel() {
        for (anzahl in 3..7) {
            val basis = start(anzahl).let { s -> s.copy(spieler = s.spieler.mapIndexed { index, p ->
                p.copy(steuerung = SpielerSteuerung.BOT, botProfil = BotProfil.entries[index % 3])
            }) }
            val sitzung = SpielSitzung(basis)
            val bots = BotKoordinator(sitzung)
            val anfangsRunde = sitzung.zustand.rundenzähler
            repeat(anzahl * 4) { assertTrue(sitzung.botFortschritt.meldung, bots.schritt()) }
            assertTrue(sitzung.zustand.rundenzähler >= anfangsRunde + 2)
            assertFalse(sitzung.botFortschritt.pausiert)
            assertFalse(sitzung.botFortschritt.wartetAufMenschen)
            bots.pause(true)
            val stand = sitzung.zustand
            assertFalse(bots.schritt())
            assertEquals(stand, sitzung.zustand)
            val geladen = Json.decodeFromString<GespeichertesSpiel>(Json.encodeToString(sitzung.alsGespeichertesSpiel(1))).sitzung()
            assertTrue(geladen.botFortschritt.pausiert)
            assertTrue(geladen.zustand.spieler.all { it.steuerung == SpielerSteuerung.BOT })
            BotKoordinator(geladen).pause(false)
            assertTrue(BotKoordinator(geladen).schritt())
        }
    }

}
