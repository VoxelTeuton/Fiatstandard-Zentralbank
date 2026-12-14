package de.teutonstudio.zentralbank.leistung

import android.app.Application
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.*
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.daten.RaumSpielAblage
import de.teutonstudio.zentralbank.daten.zuordnung.alsSchnellstartSpiel
import de.teutonstudio.zentralbank.datenbank.AppDatabase
import de.teutonstudio.zentralbank.datenbank.GameViewModel
import de.teutonstudio.zentralbank.datenbank.ZentralbankSpeicher
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.modell.*
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class EuropaDreierAppProbeTest {
    @Serializable
    data class Entscheidung(val nr: Int, val vorlagenNr: Int? = null, val runde: Int, val aktion: SpielAktion)

    private lateinit var activity: ActivityScenario<MainActivity>
    private lateinit var model: GameViewModel
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val dateien get() = requireNotNull(context.getExternalFilesDir("europa-app-probe"))
    private val json = Json { ignoreUnknownKeys = true }
    private val fehler = java.util.concurrent.ConcurrentLinkedQueue<String>()
    private val zeiten = mutableListOf<Long>()
    private var beruehrungen = 0
    private var automatisch = 0
    private var nummer = 0
    private var javaHeapMaximum = 0L
    private var nativerHeapMaximum = 0L
    private fun zustand() = requireNotNull(model.spielZustand.value)
    private fun asset(name: String) = instrumentation.context.assets.open("europa-app-probe/" + name)
    private fun nativeNamen(protokoll: String) = protokoll
        .replace("spieler-1", "Ada")
        .replace("spieler-2", "Bruno")
        .replace("spieler-3", "Clara")

    private fun log(text: String) {
        Log.i("EUROPA_NATIVE", text)
        File(dateien, "protokoll.txt").appendText(text + "\n")
    }

    @Test
    fun gespeichertesSpielendeOeffnetRueckblickUndBleibtUnveraendert() {
        check(context.packageName.endsWith(".uitest"))
        val ende = asset("endzustand.json").bufferedReader().use {
            json.decodeFromString<SpielZustand>(nativeNamen(it.readText()))
        }
        val db = AppDatabase.oeffnen(context)
        val ablage = RaumSpielAblage(db)
        val id = runBlocking(Dispatchers.IO) {
            ZentralbankSpeicher(db).insertSpielSatz(ende.alsSchnellstartSpiel().zuSpeicherDaten())
        }
        try {
            val vorher = runBlocking(Dispatchers.IO) {
                ablage.spielSpeichern(GespeichertesSpiel(id, ende))
                requireNotNull(ablage.spielLaden(id)).aktuellerZustand()
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                activity = scenario
                scenario.onActivity { host ->
                    model = ViewModelProvider(host, GameViewModel.GameViewModelFactory(context.applicationContext as Application))[GameViewModel::class.java]
                }
                laden(id)
                warte { sichtbar("Gewonnen · Ada") && sichtbar("Rückblick · Runde 15") }
                warte { sichtbar("Vorschau des 3D-Spielbretts") }
                if (InstrumentationRegistry.getArguments().getString("bilder") == "true") bild("spielende-geladen")
                tippe("Runde 14")
                warte { sichtbar("Rückblick · Runde 14") && sichtbar("Für diese Runde ist keine Karte verfügbar.") }
                tippe("Zum Brett")
                warte { !sichtbar("Zum Brett") && sichtbar("Spielergebnis") }
                tippe("Spielergebnis")
                warte { sichtbar("Rückblick · Runde 14") }
            }
            assertEquals(vorher, runBlocking(Dispatchers.IO) { requireNotNull(ablage.spielLaden(id)).aktuellerZustand() })
        } finally {
            runBlocking(Dispatchers.IO) { ablage.spielLoeschen(id) }
            db.close()
        }
    }

    @Test
    fun dreierpartie() {
        check(context.packageName.endsWith(".uitest"))
        File(dateien, "protokoll.txt").writeText("")
        val start = asset("startzustand.json").bufferedReader().use { json.decodeFromString<SpielZustand>(nativeNamen(it.readText())) }
        val ende = asset("endzustand.json").bufferedReader().use { json.decodeFromString<SpielZustand>(nativeNamen(it.readText())) }
        val liste = asset("entscheidungen.jsonl").bufferedReader().useLines { rows ->
            rows.map { json.decodeFromString<Entscheidung>(nativeNamen(it)) }.toList()
        }
        val db = AppDatabase.oeffnen(context)
        val ablage = RaumSpielAblage(db)
        val vorhandenerStand = InstrumentationRegistry.getArguments().getString("vorhandenerSpielstand")?.toLong()
        val id = vorhandenerStand ?: runBlocking(Dispatchers.IO) {
            ZentralbankSpeicher(db).insertSpielSatz(start.alsSchnellstartSpiel().zuSpeicherDaten()).also {
                ablage.spielSpeichern(GespeichertesSpiel(it, start))
            }
        }
        log(if (vorhandenerStand == null) "Nur Startzustand gespeichert, ID $id, keine Spielereignisse."
            else "Öffne gespeicherten Spielabschluss $id.")
        val meldungen = CoroutineScope(Dispatchers.Default + SupervisorJob())
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                activity = scenario
                scenario.onActivity { host ->
                    model = ViewModelProvider(host, GameViewModel.GameViewModelFactory(context.applicationContext as Application))[GameViewModel::class.java]
                }
                meldungen.launch { model.spielFehler.collect { fehler.add(it); log("App-Meldung: " + it) } }
                try {
                    laden(id)
                    warte { model.spielZustand.value != null && sichtbar("Brett") }
                    assertEquals(46, zustand().karte?.hexagon?.radius)
                    assertEquals(1885, zustand().karte?.gelaendefelder?.size)
                    assertEquals(12696, zustand().karte?.hexagon?.felder()?.count())
                    assertEquals(listOf("Ada", "Bruno", "Clara"), zustand().spieler.map { it.name })
                    assertTrue(zustand().spieler.all { it.steuerung == SpielerSteuerung.MENSCH })
                    if (vorhandenerStand != null) {
                        assertEquals(ende.ergebnis, zustand().ergebnis)
                        assertEquals(ende.karte, zustand().karte)
                        assertEquals(ende.spieler, zustand().spieler)
                        warte { sichtbar("Mehr") && de.teutonstudio.zentralbank.spielbrett
                            .Spielbrett3DInstrumentierung.anzahlGelaendeAufbauten() > 0 }
                        tippe("Zum Brett")
                        tippe("Mehr")
                        tippe("Spielstand beenden")
                        laden(id)
                        warte { sichtbar("Brett") && zustand().ergebnis == ende.ergebnis }
                        log("Gespeichertes Spiel über die Oberfläche geschlossen und wieder geöffnet, Runde ${zustand().rundenzähler}.")
                        return@use
                    }
                    warte { sichtbar("Freie Wirtschaftsregionen: 4") }
                    assertTrue(sichtbar("Viehhof"))
                    val renderer = de.teutonstudio.zentralbank.spielbrett.Spielbrett3DInstrumentierung
                    warte { renderer.anzahlGelaendeAufbauten() > 0 }
                    val gelaendezuBeginn = renderer.anzahlGelaendeAufbauten()
                    bild("start")
                    log("Hauptnavigation und Karte geöffnet.")
                    UiBildzeiten().use { bilder ->
                        try {
                            liste.forEach(::spiele)
                            val aktuell = zustand()
                            assertEquals(ende.ergebnis, aktuell.ergebnis)
                            assertEquals(ende.karte, aktuell.karte)
                            assertEquals(ende.spieler, aktuell.spieler)
                            assertEquals(ende.marktpreise, aktuell.marktpreise)
                            assertEquals(ende.rundenwerte, aktuell.rundenwerte)
                            warte {
                                runBlocking(Dispatchers.IO) { ablage.spielLaden(id)?.aktuellerZustand()?.ergebnis } == ende.ergebnis
                            }
                            log("Ende und Room gespeichert: " + aktuell.ergebnis)
                            assertEquals("Statisches Gelände bleibt über Bau- und Rundenwechsel erhalten",
                                gelaendezuBeginn, renderer.anzahlGelaendeAufbauten())
                            log("Geländeaufbauten während der Partie: $gelaendezuBeginn")
                            val mib = 1024L * 1024L
                            log("Heap-Stichproben maximal: Java ${javaHeapMaximum / mib} MiB, " +
                                "nativ ${nativerHeapMaximum / mib} MiB")
                            SystemClock.sleep(900)
                            bild("spielende")
                            semantik("spielende")
                            val sort = zeiten.sorted()
                            log("Native Aktionslaufzeit ms: Anzahl=" + sort.size + " p95=" + sort[((sort.size - 1) * .95).toInt()] + " max=" + sort.last())
                            log("Zugabschlüsse über die Oberfläche=" + beruehrungen + " automatische Prozugstarts=" + automatisch)
                            tippe("Zum Brett")
                            tippe("Mehr")
                            tippe("Spielstand beenden")
                            laden(id)
                            warte { sichtbar("Brett") && zustand().ergebnis == ende.ergebnis }
                            log("Gespeichertes Spiel über die Oberfläche wieder geöffnet.")
                        } finally {
                            runCatching { bilder.protokolliere("europa_native") }.onFailure { log("FrameMetrics: " + it.message) }
                        }
                    }
                } catch (problem: Throwable) {
                    log("Abbruch bei Aktion " + nummer + ": " + problem)
                    runCatching { bild("fehler") }
                    runCatching { semantik("fehler") }
                    throw problem
                }
            }
        } finally {
            meldungen.cancel()
            db.close()
        }
    }

    private fun spiele(eingabe: Entscheidung) {
        nummer = eingabe.nr
        val aktion = eingabe.aktion
        warte { model.rundenwechselAnzeige.value == null }
        val vorher = zustand()
        val zeit = SystemClock.uptimeMillis()
        when {
            aktion is SpielAktion.ProzugBeginnen && vorher.zugStatus?.prozug?.begonnen == true -> automatisch++
            eingabe.nr == 12 && aktion is SpielAktion.AnlageErrichten -> {
                freieWirtschaftPlatzieren(aktion.feld)
                warte { zustand().karte?.belegung?.felder?.any { it.position == aktion.feld } == true }
                warte { sichtbar("Freie Wirtschaftsregionen: 3") }
                log("Freie Wirtschaftsregion über die Kartenoberfläche platziert.")
            }
            aktion == SpielAktion.ZugBeenden -> {
                tippe("Zug beenden")
                warte {
                    val nachher = zustand()
                    nachher.zugStatus?.zugId != vorher.zugStatus?.zugId || nachher.rundenzähler != vorher.rundenzähler || nachher.ergebnis != vorher.ergebnis
                }
                beruehrungen++
            }
            else -> {
                var angenommen = false
                activity.onActivity { angenommen = model.aktionAnwenden(aktion) }
                if (!angenommen) {
                    SystemClock.sleep(120)
                    error("App verweigert " + aktion + ": " + fehler.toList())
                }
                zeiten += SystemClock.uptimeMillis() - zeit
            }
        }
        if (aktion == SpielAktion.ZugBeenden) {
            val rundenbeginn = SystemClock.uptimeMillis()
            warte { model.rundenwechselAnzeige.value == null }
            log("Zug beendet #" + nummer + " R" + vorher.rundenzähler + " → R" + zustand().rundenzähler +
                ", Touch bis Wirkung ms=" + (rundenbeginn - zeit) + ", Animation ms=" + (SystemClock.uptimeMillis() - rundenbeginn))
        }
        if (aktion is SpielAktion.WaffenstillstandAnbieten) {
            warte { sichtbar("Zugende wartet auf Waffenstillstandsangebote") }
            assertFalse(de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung.kannZugBeenden(zustand()))
            tippe("Ablehnen")
            warte { zustand().konflikte.all { it.waffenstillstandsAngebote.isEmpty() } }
        }
        when (eingabe.vorlagenNr) {
            90 -> {
                assertNull(vorher.marktpreise[Rohstoff.DIESEL])
                assertEquals(Geld.mark(8), zustand().marktpreise[Rohstoff.DIESEL])
                log("Diesel unmittelbar nach erstem Handel: " + zustand().marktpreise[Rohstoff.DIESEL])
            }
            108 -> {
                assertEquals("Clara", zustand().spieler.single { it.id == zustand().aktiverSpieler }.name)
                val quote = AussenhandelsAuswertung.gesamtpreis(zustand(), requireNotNull(zustand().aktiverSpieler), Rohstoff.DIESEL, 3, AussenhandelsArt.EXPORT)
                assertEquals(Geld.cent(1680), quote)
                log("Dieselangebot für Clara im selben Umlauf: 3 Einheiten für " + quote)
                bild("clara-r2")
            }
            170, 243 -> {
                val spieler = (aktion as SpielAktion.SchieneBauen).spieler
                val ecke = if (eingabe.vorlagenNr == 170) KartenEcke(-23, -2) else KartenEcke(-25, 6)
                assertTrue(vorher.belagerungen.any { it.verteidiger == spieler && it.standort == ecke })
                assertTrue(zustand().belagerungen.none { it.standort == ecke })
                log("Ausweichschiene #" + nummer + ": Hauptbahnhof sofort entsetzt.")
            }
        }
        if (nummer == 111) {
            assertNull(zustand().rundenwerte.single { it.runde == 3 }.preisinflation)
            log("R3 ohne Preisgrundlage: Inflation fehlt wie vorgesehen.")
        }
        if (nummer == 341 || nummer == 360) log("Ausgeschieden #" + nummer + ": " + zustand().ausscheidensReihenfolge)
        val runtime = Runtime.getRuntime()
        javaHeapMaximum = maxOf(javaHeapMaximum, runtime.totalMemory() - runtime.freeMemory())
        nativerHeapMaximum = maxOf(nativerHeapMaximum, android.os.Debug.getNativeHeapAllocatedSize())
        if (nummer % 10 == 0) log("Entscheidung " + nummer + " ausgeführt.")
    }

    private fun bild(name: String) {
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            File(dateien, name + ".png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    private fun semantik(name: String) {
        mitKnoten { nodes ->
            File(dateien, name + "-semantik.txt").writeText(nodes.joinToString("\n") {
                it.config.getOrNull(SemanticsProperties.Text).toString() + " " +
                    it.config.getOrNull(SemanticsProperties.ContentDescription) + " " + it.boundsInWindow
            })
        }
    }

    private fun laden(id: Long) {
        warte { sichtbar("Schnellspiel") || sichtbar("Spielstände") }
        if (!sichtbar("Spielstände")) swipe()
        warte { sichtbar("Spielstände") }
        // NavHost blendet standardmäßig 700 ms über; platzierte Knoten können
        // vorher bereits vorhanden sein, während die alte Route noch Eingaben hält.
        SystemClock.sleep(800)
        tippe("Spielstände")
        warte { sichtbar("Testspiel") }
        repeat(5) {
            if (!sichtbar("Spielnummer: $id")) {
                mitKnoten { nodes -> nodes.firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.ScrollBy)?.action }
                    ?.invoke(0f, 520f) }
                SystemClock.sleep(350)
            }
        }
        tippe("Spielnummer: $id")
        warte { sichtbar("✓ Ausgewählt") }
        tippe("Weiter")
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
            val passend = nodes.firstOrNull { passend(it, text) }
            val klick = generateSequence(passend) { it.parent }
                .firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.OnClick)?.action }
            geklickt = klick?.invoke() == true
        }
        assertTrue("Klickaktion fehlt für `$text`", geklickt)
    }

    private fun freieWirtschaftPlatzieren(feld: KartenFeld) {
        tippe("Viehhof")
        warte { !sichtbar("Spielbrett wird vorbereitet …") }
        var treffer: androidx.compose.ui.geometry.Offset? = null
        warte {
            mitKnoten { nodes ->
                val kartenFlaeche = nodes.firstOrNull {
                    it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { name ->
                        name.startsWith("Hexagonales 3D-Spielbrett")
                    }
                }?.boundsInWindow
                val punkt = de.teutonstudio.zentralbank.spielbrett.Spielbrett3DInstrumentierung.feldProjektion?.invoke(feld)
                treffer = if (kartenFlaeche != null && punkt != null) kartenFlaeche.topLeft + punkt else null
            }
            treffer != null
        }
        val punkt = requireNotNull(treffer)
        val start = SystemClock.uptimeMillis()
        for (typ in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), typ, punkt.x, punkt.y, 0)
                .apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            try { assertTrue(instrumentation.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
            if (typ == MotionEvent.ACTION_DOWN) SystemClock.sleep(32)
        }
        warte { !sichtbar("Aktion wird geprüft …") && sichtbar("Platzieren") }
        tippe("Platzieren")
    }

    private fun swipe() {
        var x = 0f
        var hoehe = 0f
        activity.onActivity { host ->
            x = host.window.decorView.width * .32f
            hoehe = host.window.decorView.height.toFloat()
        }
        val start = SystemClock.uptimeMillis()
        for (schritt in 0..15) {
            val typ = when (schritt) {
                0 -> MotionEvent.ACTION_DOWN
                15 -> MotionEvent.ACTION_UP
                else -> MotionEvent.ACTION_MOVE
            }
            val punkt = MotionEvent.obtain(start, SystemClock.uptimeMillis(), typ, x, hoehe * (.85f - schritt * .03f), 0)
            punkt.source = InputDevice.SOURCE_TOUCHSCREEN
            try { assertTrue(instrumentation.uiAutomation.injectInputEvent(punkt, true)) } finally { punkt.recycle() }
            SystemClock.sleep(24)
        }
    }

    private fun warte(bedingung: () -> Boolean) {
        val ende = SystemClock.uptimeMillis() + 25000
        while (SystemClock.uptimeMillis() < ende) {
            if (bedingung()) return
            SystemClock.sleep(50)
        }
        error("Erwarteter Zustand fehlt bei Entscheidung " + nummer + "; " + fehler.toList())
    }
}
