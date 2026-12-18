package de.teutonstudio.zentralbank.leistung

import android.app.Application
import android.graphics.Bitmap
import java.io.File
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.*
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.anwendung.BotKoordinator
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.daten.RaumSpielAblage
import de.teutonstudio.zentralbank.daten.zuordnung.alsSchnellstartSpiel
import de.teutonstudio.zentralbank.daten.zuordnung.zuSpielZustand
import de.teutonstudio.zentralbank.datenbank.AppDatabase
import de.teutonstudio.zentralbank.datenbank.GameViewModel
import de.teutonstudio.zentralbank.datenbank.ZentralbankSpeicher
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Unveränderte MainActivity-Navigation, ViewModel, Bot-Job und persistente Room-Ablage. */
class KoordinatorSpeicherLastTest {
    private lateinit var activity: ActivityScenario<MainActivity>
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Test
    fun pausiertenBotZugNachLadenManuellAbschliessen() {
        val context = instrumentation.targetContext
        check(context.packageName.endsWith(".uitest"))
        val db = AppDatabase.oeffnen(context)
        val ablage = RaumSpielAblage(db)
        val basis = Kuestenprobe.start()
        val start = basis.copy(warenkorb = basis.inflationsWarenkorb, spieler = basis.spieler.map {
            if (it.id == Kuestenprobe.bruno) it.copy(steuerung = SpielerSteuerung.BOT) else it
        })
        val sitzung = SpielSitzung(start)
        sitzung.planungsAktionAnwenden(Kuestenprobe.angebot).getOrThrow()
        sitzung.planungsAktionAnwenden(Kuestenprobe.annahme).getOrThrow()
        BotKoordinator(sitzung).pause(true)
        val id = runBlocking(Dispatchers.IO) {
            ZentralbankSpeicher(db).insertSpielSatz(start.alsSchnellstartSpiel().zuSpeicherDaten()).also {
                ablage.spielSpeichern(sitzung.alsGespeichertesSpiel(it))
            }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                activity = scenario
                laden(id)
                tippe("Zugplan öffnen")
                tippe("Abschluss prüfen")
                warte { sichtbar("Zug abschließen?") }
                tippe("Zug beenden")
                warte {
                    val neu = runBlocking(Dispatchers.IO) { ablage.spielLaden(id)!!.sitzung() }
                    neu.zustand.aktiverSpieler == Kuestenprobe.clara && !neu.botFortschritt.pausiert &&
                        neu.zustand.handelsbelege.size == 1
                }
            }
        } finally {
            runBlocking(Dispatchers.IO) { ablage.spielLoeschen(id) }
            db.close()
        }
    }

    @Test
    fun grosseHistorieLaesstSichMitBotPauseBeendenUndUeberDieNavigationWiederLaden() {
        val context = instrumentation.targetContext
        check(context.packageName.endsWith(".uitest"))
        val db = AppDatabase.oeffnen(context)
        val ablage = RaumSpielAblage(db)
        val wirtschaft = GrosseWirtschaftPartie.erstellen()
        val basis = wirtschaft.zuSpielZustand()
        val bot = basis.spieler.first().id
        val mensch = basis.spieler[1].id
        val hex = KartenHexagon(radius = 32)
        val start = basis.copy(spieler = basis.spieler.mapIndexed { index, spieler ->
            spieler.copy(steuerung = if (index == 0) SpielerSteuerung.BOT else SpielerSteuerung.MENSCH)
        }, aktiverSpieler = mensch,
            zugStatus = ZugStatus(1, mensch, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)),
            karte = Spielkarte(id = "koordinator-lasttest", name = "Koordinator-Lasttest", hexagon = hex,
                gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }),
            handelsAngebote = List(30) { index -> HandelsAngebot(HandelsAngebotId(index + 1L), mensch, bot,
                angebotenerGeldbetrag = Geld.mark(1), geforderteRohstoffe = mapOf(Rohstoff.NAHRUNG to 2),
                erstelltInZug = 1, erstelltInRunde = basis.rundenzähler) }, naechsteAngebotsNummer = 31)
        val ereignisse = List(50000) { index ->
            SpielEreignis.WarenkorbGeaendert(mapOf(Rohstoff.BRETTER to (index % 9 + 1)))
        }
        val sitzung = SpielSitzung(start, ereignisse)
        BotKoordinator(sitzung).pause(true)
        val id = runBlocking(Dispatchers.IO) {
            ZentralbankSpeicher(db).insertSpielSatz(wirtschaft.zuSpeicherDaten()).also {
                ablage.spielSpeichern(sitzung.alsGespeichertesSpiel(it))
            }
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                activity = scenario
                lateinit var viewModel: GameViewModel
                scenario.onActivity { host -> viewModel = ViewModelProvider(host,
                    GameViewModel.GameViewModelFactory(context.applicationContext as Application))[GameViewModel::class.java] }
                warte { viewModel.spielstaende.value.any { it.id == id && it.istLadbar } }
                laden(id)
                warte { sichtbar("Fortsetzen") }
                assertEquals(6144, viewModel.spielZustand.value?.karte?.gelaendefelder?.size)
                assertEquals(1000, viewModel.aktuellesSpielOderNull?.rundenListe?.size)
                assertEquals(30000, requireNotNull(viewModel.aktuellesSpielOderNull).zuSpeicherDaten()
                    .second.filterIsInstance<de.teutonstudio.zentralbank.datenbank.HandelsDaten>().size)
                assertEquals(sitzung.zustand, viewModel.spielZustand.value)
                SystemClock.sleep(3000)
                val luecken = mutableListOf<Double>()
                val handler = Handler(Looper.getMainLooper())
                var letzteZeit = 0L
                val puls = object : Runnable {
                    override fun run() {
                        val jetzt = SystemClock.elapsedRealtimeNanos()
                        if (letzteZeit != 0L) luecken += (jetzt - letzteZeit) / 1e6
                        letzteZeit = jetzt
                        handler.postDelayed(this, 16)
                    }
                }
                instrumentation.runOnMainSync { handler.post(puls) }
                try {
                    UiBildzeiten().use { bilder ->
                        tippe("Fortsetzen")
                        warte { viewModel.spielZustand.value?.handelsAngebote?.count { it.status != HandelsAngebotStatus.OFFEN } == 30 }
                        val pause = SystemClock.elapsedRealtimeNanos()
                        tippe("Pausieren")
                        warte { sichtbar("Fortsetzen") && viewModel.botStatus.value.pausiert }
                        Log.i("UI_LASTTEST", "koordinator_50000_pause_ms=${(SystemClock.elapsedRealtimeNanos() - pause) / 1e6}")
                        val anzahl = requireNotNull(viewModel.spielZustand.value).handelsAngebote.count { it.status != HandelsAngebotStatus.OFFEN }
                        warte {
                            val gespeichert = runBlocking(Dispatchers.IO) { ablage.spielLaden(id) }
                            val fort = gespeichert?.arbeitsbereiche?.get("__bot_laufzeit_v1")?.inhalt?.let {
                                kotlinx.serialization.json.Json.decodeFromJsonElement(de.teutonstudio.zentralbank.anwendung.BotFortschritt.serializer(), it)
                            }
                            fort?.pausiert == true && gespeichert.ereignisse.size >= 50000 + anzahl
                        }
                        SystemClock.sleep(2000)
                        bilder.protokolliere("koordinator_50000_bot_pause_speichern")
                    }
                } finally { instrumentation.runOnMainSync { handler.removeCallbacks(puls) } }
                assertTrue(luecken.isNotEmpty())
                Log.i("UI_LASTTEST", "koordinator_50000_main_puls_ms_p95=${luecken.sorted()[((luecken.size - 1) * .95).toInt()]} max=${luecken.max()} anzahl=${luecken.size}")
                val gespeichert = runBlocking(Dispatchers.IO) { requireNotNull(ablage.spielLaden(id)) }
                assertEquals(viewModel.spielZustand.value, gespeichert.aktuellerZustand())
                assertEquals(50030, gespeichert.ereignisse.size)
                assertEquals(ereignisse, gespeichert.ereignisse.take(50000))
                val vorBeenden = gespeichert.sitzung()
                tippe("Schließen")
                tippe("Mehr")
                tippe("Spielstand beenden")
                warte { sichtbar("Spielstände") }
                laden(id)
                warte { sichtbar("Fortsetzen") }
                assertEquals(vorBeenden.zustand, viewModel.spielZustand.value)
                assertTrue(viewModel.botStatus.value.pausiert)
                val nachLaden = runBlocking(Dispatchers.IO) { requireNotNull(ablage.spielLaden(id)) }
                assertEquals(vorBeenden.fachEreignisse, nachLaden.sitzung().fachEreignisse)
                tippe("Schließen")
                tippe("Mehr")
                tippe("Spielstand beenden")
                warte { sichtbar("Spielstände") }
            }
        } finally {
            runBlocking(Dispatchers.IO) { ablage.spielLoeschen(id) }
            db.close()
        }
    }

    private fun laden(id: Long) {
        warte { sichtbar("Spielstände") }
        // NavHost blendet standardmäßig 700 ms über; platzierte Knoten können
        // vorher bereits vorhanden sein, während die alte Route noch Eingaben hält.
        SystemClock.sleep(800)
        tippe("Spielstände")
        warte { sichtbar("Spielnummer: $id") }
        tippe("Spielnummer: $id")
        warte { sichtbar("Im WLAN fortsetzen") }
        tippe("Weiter")
        tippe("Bots")
    }

    private fun mitKnoten(aktion: (List<SemanticsNode>) -> Unit) {
        activity.onActivity {
            val nodes = mutableListOf<SemanticsNode>()
            fun sammeln(node: SemanticsNode) {
                if (!node.layoutInfo.isPlaced || node.layoutInfo.isDeactivated) return
                nodes += node
                node.children.forEach(::sammeln)
            }
            fun besuchen(view: View) {
                if (view is ViewRootForTest) sammeln(view.semanticsOwner.unmergedRootSemanticsNode)
                if (view is ViewGroup) for (index in 0 until view.childCount) besuchen(view.getChildAt(index))
            }
            android.view.inspector.WindowInspector.getGlobalWindowViews().forEach(::besuchen)
            aktion(nodes)
        }
    }

    private fun passend(node: SemanticsNode, text: String) =
        (node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } ||
            text in node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()) &&
            node.boundsInWindow.let { it.width > 0f && it.height > 0f }

    private fun sichtbar(text: String): Boolean {
        var sichtbar = false
        mitKnoten { sichtbar = it.any { node -> passend(node, text) } }
        return sichtbar
    }

    private fun tippe(text: String) {
        warte { sichtbar(text) }
        var geklickt = false
        mitKnoten { nodes ->
            val passend = nodes.lastOrNull { passend(it, text) }
            val klick = generateSequence(passend) { it.parent }
                .firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.OnClick)?.action }
            geklickt = klick?.invoke() == true
        }
        assertTrue("Klickaktion fehlt für `$text`", geklickt)
    }

    private fun warte(bedingung: () -> Boolean) {
        val ende = SystemClock.uptimeMillis() + 45000
        while (SystemClock.uptimeMillis() < ende) {
            if (bedingung()) return
            SystemClock.sleep(30)
        }
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            File(requireNotNull(context.getExternalFilesDir("ui-lasttest")), "koordinator-fehler.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
        mitKnoten { nodes ->
            File(requireNotNull(context.getExternalFilesDir("ui-lasttest")), "koordinator-fehler-semantik.txt")
                .writeText(nodes.joinToString("\n") { "${it.config.getOrNull(SemanticsProperties.Text)} ${it.config.getOrNull(SemanticsProperties.ContentDescription)} ${it.boundsInWindow}" })
        }
        assertTrue("Erwarteter Zustand wurde nicht erreicht", bedingung())
    }
}
