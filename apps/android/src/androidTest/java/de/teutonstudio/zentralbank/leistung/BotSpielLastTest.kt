package de.teutonstudio.zentralbank.leistung

import android.os.SystemClock
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.anwendung.*
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielui.BotSpielLeiste
import de.teutonstudio.zentralbank.spielui.collectAsReferenzState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class BotSpielLastTest {
    @get:Rule val compose = createComposeRule()

    @Test fun alteAngebotsaufbereitungBlockiertPauseUndNeueAntwortenNicht() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".uitest"))
        val spieler = List(7) { index -> Spieler(SpielerId("p$index"), if (index == 0) "Bot" else "Mensch $index",
            steuerung = if (index == 0) SpielerSteuerung.BOT else SpielerSteuerung.MENSCH) }
        fun angebot(id: Long, menge: Int) = HandelsAngebot(HandelsAngebotId(id), spieler[0].id, spieler[1].id,
            angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to menge), geforderterGeldbetrag = Geld.mark(1),
            erstelltInZug = 1, erstelltInRunde = 1)
        val begonnen = CountDownLatch(1)
        val weiter = CountDownLatch(1)
        val fertigGelesen = CountDownLatch(1)
        val gelesen = AtomicInteger()
        val alteAngebote = object : AbstractList<HandelsAngebot>() {
            override val size = 100000
            override fun get(index: Int): HandelsAngebot {
                gelesen.incrementAndGet()
                begonnen.countDown()
                try { check(weiter.await(30, TimeUnit.SECONDS)) } finally { fertigGelesen.countDown() }
                return angebot(index + 1L, 7)
            }
        }
        val basis = SpielZustand(spieler = spieler, handelsAngebote = alteAngebote)
        var stand by mutableStateOf(basis, referentialEqualityPolicy())
        var status by mutableStateOf(BotStatus())
        val antworten = mutableListOf<SpielAktion>()
        try {
            compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
                BotSpielLeiste(stand, status, beiPause = { status = status.copy(pausiert = it) },
                    beiAntwort = { _, aktion -> antworten += aktion })
            } }
            assertTrue(begonnen.await(10, TimeUnit.SECONDS))
            compose.onNodeWithText("Handelsangebote werden vorbereitet …").assertIsDisplayed()
            compose.onAllNodesWithText("Annehmen").assertCountEquals(0)
            UiBildzeiten().use { bilder ->
                val start = SystemClock.elapsedRealtimeNanos()
                compose.onNodeWithText("Pausieren").performClick()
                compose.onNodeWithText("Fortsetzen").assertIsDisplayed()
                Log.i("UI_LASTTEST", "bot_100000_angebote_blockierter_worker_pause_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
                val neu = angebot(100001, 9000)
                compose.runOnIdle { stand = basis.copy(handelsAngebote = listOf(neu)) }
                antwortenBereit()
                compose.onNodeWithText("An Mensch 1: 9000 bretter gegen 1,00 ℳ").assertIsDisplayed()
                assertEquals(1L, fertigGelesen.count)
                compose.onNodeWithText("Annehmen").performClick()
                compose.runOnIdle { assertEquals(listOf(SpielAktion.HandelsangebotAnnehmen(spieler[1].id, neu.id)), antworten) }
                weiter.countDown()
                assertTrue(fertigGelesen.await(10, TimeUnit.SECONDS))
                compose.waitForIdle()
                compose.onNodeWithText("An Mensch 1: 9000 bretter gegen 1,00 ℳ").assertIsDisplayed()
                compose.onAllNodesWithText("An Mensch 1: 7 bretter gegen 1,00 ℳ").assertCountEquals(0)
                assertEquals(1, gelesen.get())
                bilder.protokolliere("bot_100000_angebote_worker_pause_snapshotwechsel")
            }
        } finally { weiter.countDown() }
    }

    @Test
    fun sechstausendAntwortenBleibenBeiBotaktionenPauseUndWiederaufnahmeBedienbar() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".uitest"))
        val spieler = List(7) { index -> Spieler(SpielerId("p$index"), if (index == 0) "Bot" else "Mensch $index",
            steuerung = if (index == 0) SpielerSteuerung.BOT else SpielerSteuerung.MENSCH,
            geldkonto = Geld.mark(10000), rohstoffe = mapOf(Rohstoff.BRETTER to 2000000,
                Rohstoff.NAHRUNG to if (index == 0) 0 else 10000)) }
        val bot = spieler.first().id
        val hex = KartenHexagon(radius = 3)
        val felder = hex.felder()
        val ecke = felder.first().ecken().first()
        val angebote = List(1000) { index -> HandelsAngebot(HandelsAngebotId(index + 1L), bot,
            angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to index + 1), geforderterGeldbetrag = Geld.mark(1),
            erstelltInZug = 1, erstelltInRunde = 1) }
        val anBot = List(30) { index -> HandelsAngebot(HandelsAngebotId(1001L + index), spieler[1].id, bot,
            angeboteneRohstoffe = mapOf(Rohstoff.NAHRUNG to 2), geforderterGeldbetrag = Geld.mark(3),
            erstelltInZug = 1, erstelltInRunde = 1) }
        var sitzung by mutableStateOf(SpielSitzung(SpielZustand(spieler = spieler, rundenzähler = 1,
            aktiverSpieler = spieler[1].id,
            zugStatus = ZugStatus(1, spieler[1].id, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            handelsAngebote = angebote + anBot, naechsteAngebotsNummer = 1031,
            marktpreise = mapOf(Rohstoff.NAHRUNG to Geld.mark(2)),
            karte = Spielkarte(id = "bot-lasttest", name = "Bot-Lasttest", hexagon = hex,
                gelaendefelder = felder.map { GelaendeFeld(it, GelaendeTyp.EBENE) },
                belegung = KartenBelegung(ecken = listOf(EckBelegung(ecke, EckGebaeudeTyp.HAUPTBAHNHOF, bot)))))))
        var status by mutableStateOf(BotStatus())
        val antworten = mutableListOf<Pair<SpielerId, SpielAktion>>()
        val start = SystemClock.elapsedRealtimeNanos()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            val stand by sitzung.zustandsFluss.collectAsReferenzState()
            BotSpielLeiste(stand, status, beiPause = { pausiert ->
                BotKoordinator(sitzung).pause(pausiert)
                status = BotStatus(false, sitzung.botFortschritt.pausiert, sitzung.botFortschritt.meldung)
            }, beiAntwort = { mensch, aktion ->
                antworten += mensch.id to aktion
                sitzung.aktionAnwenden(aktion).getOrThrow()
            })
        } }
        antwortenBereit()
        compose.onNodeWithText("Pausieren").assertIsDisplayed()
        Log.i("UI_LASTTEST", "bot_angebote_1000_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
        val liste = compose.onNodeWithContentDescription("Handelsangebote der Bots")
        antwortenBereit()
        liste.performScrollToIndex(5999)
        val letztes = "An Mensch 6: 1000 bretter gegen 1,00 ℳ"
        compose.onNodeWithText(letztes).assertIsDisplayed()
        compose.onNodeWithText("Pausieren").performClick()
        compose.onNodeWithText("Fortsetzen").assertIsDisplayed()
        bild("bot-angebote-1000.png")
        compose.runOnIdle { assertTrue(sitzung.botFortschritt.pausiert) }
        compose.onNode(hasText("Annehmen") and hasAnyAncestor(hasText(letztes))).performClick()
        compose.runOnIdle {
            assertEquals(spieler[6].id to SpielAktion.HandelsangebotAnnehmen(spieler[6].id, HandelsAngebotId(1000)), antworten.single())
            assertEquals(HandelsAngebotStatus.ANGENOMMEN, sitzung.zustand.handelsAngebote[999].status)
            assertEquals(2001000, sitzung.zustand.spieler[6].rohstoffe[Rohstoff.BRETTER])
            assertEquals(Geld.mark(9999), sitzung.zustand.spieler[6].geldkonto)
        }
        antwortenBereit()
        liste.performScrollToIndex(5994)
        val vorletztes = "An Mensch 6: 999 bretter gegen 1,00 ℳ"
        compose.onNodeWithText(vorletztes).assertIsDisplayed()
        compose.onNode(hasText("Ablehnen") and hasAnyAncestor(hasText(vorletztes))).performClick()
        compose.runOnIdle {
            assertEquals(HandelsAngebotStatus.ABGELEHNT, sitzung.zustand.handelsAngebote[998].status)
            assertEquals(2, sitzung.fachEreignisse.size)
        }
        val vorher = sitzung
        val datei = File(requireNotNull(context.getExternalFilesDir("ui-lasttest")), "bot-angebote-1000.json")
        datei.writeText(Json.encodeToString(vorher.alsGespeichertesSpiel(987654321)))
        val geladen = Json.decodeFromString<GespeichertesSpiel>(datei.readText()).sitzung()
        assertEquals(vorher.zustand, geladen.zustand)
        assertEquals(vorher.botFortschritt, geladen.botFortschritt)
        assertFalse(BotKoordinator(geladen).schritt())
        compose.runOnIdle { sitzung = geladen }
        compose.onNodeWithText("Fortsetzen").assertIsDisplayed()
        antwortenBereit()
        liste.performScrollToIndex(5988)
        compose.onNodeWithText("An Mensch 6: 998 bretter gegen 1,00 ℳ").assertIsDisplayed()
        compose.onNodeWithText("Fortsetzen").performClick()
        compose.runOnIdle { assertFalse(geladen.botFortschritt.pausiert); status = BotStatus(aktiv = true) }
        val bots = BotKoordinator(geladen)
        val schritte = AtomicInteger()
        val fehler = AtomicReference<Throwable?>()
        val arbeit = Thread({
            try {
                repeat(30) {
                    val vorherigeRevision = geladen.revision
                    if (!bots.schritt()) return@Thread
                    if (geladen.revision > vorherigeRevision) schritte.incrementAndGet()
                    SystemClock.sleep(100)
                }
            } catch (error: Throwable) { fehler.set(error) }
        }, "Bot-UI-Lasttest")
        try {
            UiBildzeiten().use { bilder ->
                arbeit.start()
                compose.waitUntil(30000) { schritte.get() >= 10 || fehler.get() != null }
                fehler.get()?.let { throw it }
                assertTrue("Die Bot-Arbeit muss vor Pause noch laufen", arbeit.isAlive)
                val pauseBeginn = SystemClock.elapsedRealtimeNanos()
                compose.onNodeWithText("Pausieren").assertIsDisplayed().performClick()
                compose.onNodeWithText("Fortsetzen").assertIsDisplayed()
                Log.i("UI_LASTTEST", "bot_1000_angebote_pause_ms=${(SystemClock.elapsedRealtimeNanos() - pauseBeginn) / 1e6}")
                arbeit.join(30000)
                antwortenBereit()
                assertFalse("Bot-Arbeit muss nach Pause enden", arbeit.isAlive)
                fehler.get()?.let { throw it }
                bilder.protokolliere("bot_1000_angebote_aktionen")
            }
            assertTrue("Pause muss während der laufenden Arbeit erreichbar sein", schritte.get() in 10..29)
            assertTrue(geladen.botFortschritt.pausiert)
            assertEquals(schritte.get(), geladen.zustand.handelsAngebote.count { it.id.wert >= 1001 && it.status != HandelsAngebotStatus.OFFEN })
            val revision = geladen.revision
            SystemClock.sleep(300)
            assertFalse(bots.schritt())
            assertEquals(revision, geladen.revision)
            compose.onNodeWithText("An Mensch 6: 998 bretter gegen 1,00 ℳ").assertIsDisplayed()
            datei.writeText(Json.encodeToString(geladen.alsGespeichertesSpiel(987654321)))
            val wiederaufgenommen = Json.decodeFromString<GespeichertesSpiel>(datei.readText()).sitzung()
            assertEquals(geladen.zustand, wiederaufgenommen.zustand)
            assertEquals(geladen.botFortschritt, wiederaufgenommen.botFortschritt)
            assertFalse(BotKoordinator(wiederaufgenommen).schritt())
            compose.runOnIdle {
                sitzung = wiederaufgenommen
                status = BotStatus(false, true, wiederaufgenommen.botFortschritt.meldung)
            }
            compose.onNodeWithText("Fortsetzen").performClick()
            assertTrue(BotKoordinator(wiederaufgenommen).schritt())
            assertEquals(revision + 1, wiederaufgenommen.revision)
            assertEquals(schritte.get() + 1, wiederaufgenommen.zustand.handelsAngebote.count {
                it.id.wert >= 1001 && it.status != HandelsAngebotStatus.OFFEN
            })
            compose.onNodeWithText("Pausieren").performClick()
            assertTrue(wiederaufgenommen.botFortschritt.pausiert)
            Log.i("UI_LASTTEST", "bot_1000_angebote_echte_schritte=${schritte.get()} revision=$revision")
        } finally {
            bots.pause(true)
            arbeit.join(30000)
        }
    }

    @Test
    fun langeStatusmeldungUndGrosseSchriftLassenPauseUndLetztesAngebotErreichbar() {
        val spieler = List(7) { index -> Spieler(SpielerId("p$index"), "Mensch $index",
            steuerung = if (index == 0) SpielerSteuerung.BOT else SpielerSteuerung.MENSCH) }
        val stand = SpielZustand(spieler = spieler, handelsAngebote = List(1000) { index ->
            HandelsAngebot(HandelsAngebotId(index + 1L), spieler[0].id,
                angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to index + 1), geforderterGeldbetrag = Geld.mark(1),
                erstelltInZug = 1, erstelltInRunde = 1)
        })
        var status by mutableStateOf(BotStatus(meldung = "Lange Meldung zum aktuellen Bot-Fortschritt. ".repeat(40)))
        var aktion: SpielAktion? = null
        compose.setContent {
            val dichte = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(dichte.density, fontScale = 2f)) {
                CZBOracleRechnerTheme(darkTheme = true) {
                    Box(Modifier.fillMaxSize()) {
                        BotSpielLeiste(stand, status, { status = status.copy(pausiert = it) },
                            { _, antwort -> aktion = antwort }, Modifier.width(300.dp))
                    }
                }
            }
        }
        compose.onNodeWithText("Pausieren").assertIsDisplayed()
        val liste = compose.onNodeWithContentDescription("Handelsangebote der Bots")
        antwortenBereit()
        liste.performScrollToIndex(6000)
        val text = "An Mensch 6: 1000 bretter gegen 1,00 ℳ"
        compose.onNodeWithText(text).assertIsDisplayed()
        compose.onNodeWithText("Pausieren").performClick()
        compose.onNodeWithText("Fortsetzen").assertIsDisplayed()
        bild("bot-angebote-schrift-200-dunkel.png")
        compose.onNode(hasText("Ablehnen") and hasAnyAncestor(hasText(text))).performClick()
        compose.runOnIdle {
            assertTrue(status.pausiert)
            assertEquals(SpielAktion.HandelsangebotAblehnen(spieler[6].id, HandelsAngebotId(1000)), aktion)
        }
    }


    private fun antwortenBereit() {
        compose.waitUntil(30000) {
            compose.onAllNodesWithText("Handelsangebote werden vorbereitet …").fetchSemanticsNodes().isEmpty()
        }
    }

    private fun bild(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        check(instrumentation.targetContext.packageName.endsWith(".uitest"))
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            File(requireNotNull(instrumentation.targetContext.getExternalFilesDir("ui-lasttest")), name)
                .outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

}
