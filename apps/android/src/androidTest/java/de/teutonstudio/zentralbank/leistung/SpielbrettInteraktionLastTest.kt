package de.teutonstudio.zentralbank.leistung

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.BuildConfig
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielbrett.*
import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/** Echte Activity mit natürlicher Renderuhr, ohne Compose-Testuhr. */
class SpielbrettInteraktionLastTest {
    private lateinit var messname: String
    private lateinit var dateiPraefix: String
    @Test
    fun volleKarteMit6144FeldernUnd1024ObjektenReagiertAufKameraUndAuswahl() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        check(context.packageName.endsWith(".uitest"))
        val ausgabe = requireNotNull(context.getExternalFilesDir("ui-lasttest"))
        val debuggable = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (BuildConfig.BUILD_TYPE == "lasttest") {
            assertFalse(BuildConfig.DEBUG)
            assertFalse(debuggable)
        }
        val power = context.getSystemService(android.os.PowerManager::class.java)
        val akku = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
        Log.i("UI_LASTTEST", "spielbrett_messumgebung build=${BuildConfig.BUILD_TYPE} debuggable=$debuggable " +
            "thermal=${power.currentThermalStatus} energiesparen=${power.isPowerSaveMode} akku=${akku?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)}")
        val radius = InstrumentationRegistry.getArguments().getString("kartenRadius")?.toInt() ?: 32
        val hexagon = KartenHexagon(radius = radius)
        val geometrie = berechneSpielbrettGeometrie(hexagon)
        val modell = Spielbrett3DModell(
            hexagon = hexagon,
            auflagen = geometrie.dreiecke.mapIndexed { i, d ->
                val typ = GelaendeTyp.entries[i % GelaendeTyp.entries.size]
                DreieckAuflage(d.position, DreieckTyp(typ.name, Color.Green,
                    modellAsset = SpielbrettModellAsset.fuerGelaende(typ)))
            },
            feldObjekte = geometrie.dreiecke.filterIndexed { i, _ -> i % 6 == 0 }.mapIndexed { i, d ->
                val asset = if (i % 2 == 0) SpielbrettModellAsset.fuerBauteil(BauteilTyp.entries[i % BauteilTyp.entries.size])
                    else SpielbrettModellAsset.fuerVorkommen(VorkommensArt.entries[i % VorkommensArt.entries.size])
                FeldObjektAuflage(d.position, SpielObjektTyp("Objekt $i", Color.Red,
                    SpielObjektForm.ABBAUEINHEIT, modellAsset = asset))
            },
        )
        assertEquals(6 * radius * radius, modell.auflagen.size)
        assertEquals(radius * radius, modell.feldObjekte.size)
        messname = "spielbrett_${modell.auflagen.size}_${modell.feldObjekte.size}"
        dateiPraefix = "spielbrett-${modell.auflagen.size}-${modell.feldObjekte.size}"
        val belegt = modell.feldObjekte.map { it.position }.toSet()
        val fokusFeld = geometrie.dreiecke.filter { it.position !in belegt }
            .minBy { it.mittelpunkt.x * it.mittelpunkt.x + it.mittelpunkt.z * it.mittelpunkt.z }
        val status = BetrachtungsTransformationsStatus(BetrachtungsTransformation(
            fokusX = fokusFeld.mittelpunkt.x, fokusZ = fokusFeld.mittelpunkt.z))
        val treffer = AtomicReference<DreieckTreffer?>()
        val start = SystemClock.elapsedRealtimeNanos()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = false) {
                    Spielbrett3D(modell, betrachtungsStatus = status, onDreieckBeruehrt = treffer::set)
                }
            } }
            instrumentation.waitForIdleSync()
            // GPU-/GLB-Laden läuft asynchron. Der erste Treffer belegt Eingabebereitschaft,
            // nicht den Abschluss sämtlicher Ressourcen-Uploads.
            val ende = SystemClock.uptimeMillis() + 30000
            var x = Float.NaN
            var y = Float.NaN
            while (treffer.get() == null && SystemClock.uptimeMillis() < ende) {
                scenario.onActivity { activity ->
                    oberflaeche(activity.window.decorView)?.takeIf { it.width > 0 && it.height > 0 }?.let { surface ->
                        val ort = IntArray(2)
                        surface.getLocationOnScreen(ort)
                        x = ort[0] + surface.width / 2f
                        y = ort[1] + surface.height / 2f
                    }
                }
                if (x.isFinite() && y.isFinite()) sendeGeste(listOf(x to y), listOf(x to y), 32)
                SystemClock.sleep(100)
            }
            assertNotNull("Die große Karte liefert einen tatsächlichen Feldtreffer", treffer.get())
            val ersterTreffer = requireNotNull(treffer.get())
            assertEquals("Die Kamera trifft die Mitte des bekannten Fokusfeldes", fokusFeld.position, ersterTreffer.position)
            Log.i("UI_LASTTEST", "${messname}_erster_treffer_ms=${(SystemClock.elapsedRealtimeNanos() - start) / 1e6}")
            SystemClock.sleep(3000)
            if (InstrumentationRegistry.getArguments().getString("nativeProfil") == "true") {
                shell("rm -f /data/local/tmp/zentralbank-ui-native.data")
                val bericht = shellMitFehler("simpleperf record --app ${context.packageName} -e cpu-clock -f 1000 " +
                    "--duration 3 -g -o /data/local/tmp/zentralbank-ui-native.data")
                File(ausgabe, "$dateiPraefix-simpleperf.txt").writeText(bericht)
                Log.i("UI_LASTTEST", "native_profil=$bericht")
                check(!bericht.contains("Failed", ignoreCase = true) && !bericht.contains("ERROR") &&
                    !bericht.contains("simpleperf E ")) {
                    "Native Profilaufnahme fehlgeschlagen: $bericht"
                }
                check(shell("stat -c %s /data/local/tmp/zentralbank-ui-native.data").trim().toLong() > 0) {
                    "Native Profilaufnahme enthält keine Daten: $bericht"
                }
            }
            nativeBildratenMessung(ausgabe, "ruhe") { SystemClock.sleep(2000) }
            val vorher = AtomicReference<BetrachtungsTransformation>()
            scenario.onActivity { vorher.set(status.transformation) }
            nativeBildratenMessung(ausgabe, "verschieben") {
                val beobachtet = mutableSetOf<BetrachtungsTransformation>()
                mitUiThreadProfil(dateiPraefix) {
                    repeat(3) {
                        sendeGeste(listOf(x to y), listOf(x + 240f to y + 80f), 500) {
                            scenario.onActivity { beobachtet.add(status.transformation) }
                        }
                        sendeGeste(listOf(x + 240f to y + 80f), listOf(x to y), 500)
                    }
                }
                assertTrue("Die Kamera bewegt sich während der Geste", beobachtet.size >= 4)
            }
            sendeGeste(listOf(x - 120 to y, x + 120 to y), listOf(x - 240 to y + 40, x + 240 to y + 40), 600)
            scenario.onActivity {
                assertTrue(status.zoom > vorher.get().zoom)
                assertNotEquals(vorher.get().neigungGrad, status.neigungGrad)
                status.zuruecksetzen()
                assertEquals(vorher.get(), status.transformation)
            }
            SystemClock.sleep(300)
            treffer.set(null)
            sendeGeste(listOf(x to y), listOf(x to y), 32)
            assertEquals("Zentrierte Kamera trifft wieder dasselbe Feld", ersterTreffer.position, treffer.get()?.position)
            instrumentation.uiAutomation.takeScreenshot()?.let { bild ->
                File(ausgabe, "$dateiPraefix.png").outputStream().use { bild.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bild.recycle()
            }
            // Rohdaten der nativen SurfaceView sichern; Activity-FrameMetrics messen
            // deren GPU-Presentation ausdrücklich nicht.
            val ebenen = shell("dumpsys SurfaceFlinger --list")
            File(ausgabe, "$dateiPraefix-surface-layers.txt").writeText(
                ebenen.lineSequence().filter { it.contains(context.packageName) }.joinToString("\n"))
        }
    }

    private fun oberflaeche(view: View): SurfaceView? {
        if (view is SurfaceView) return view
        if (view is ViewGroup) for (index in 0 until view.childCount) {
            oberflaeche(view.getChildAt(index))?.let { return it }
        }
        return null
    }

    private fun nativeBildratenMessung(ausgabe: File, phase: String, aktion: () -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        shell("dumpsys SurfaceFlinger --timestats -clear -enable")
        try {
            aktion()
        } finally {
            val daten = shell("dumpsys SurfaceFlinger --timestats -dump -disable")
            val schicht = daten.split("layerName = ").drop(1).firstOrNull {
                it.substringBefore('\n').contains("SurfaceView[${context.packageName}/")
            }
            assertNotNull("Native SurfaceView-Bildzeiten müssen vorhanden sein", schicht)
            val bericht = requireNotNull(schicht)
            File(ausgabe, "$dateiPraefix-native-bildzeiten-$phase.txt").writeText("layerName = $bericht")
            val fps = Regex("averageFPS = ([0-9.]+)").find(bericht)?.groupValues?.get(1)?.toDouble()
            val bilder = Regex("totalFrames = ([0-9]+)").find(bericht)?.groupValues?.get(1)?.toInt()
            assertTrue("Native Bilder müssen präsentiert worden sein", bilder != null && bilder > 0)
            assertTrue("Native Bildrate muss auswertbar sein", fps != null && fps > 0)
            val histogramm = NativeBildHistogramm.ausBericht(bericht)
            Log.i("UI_LASTTEST", "${messname}_native phase=$phase bilder=$bilder fps=$fps " +
                "intervalle=${histogramm.intervalle} p50_klasse_ms=${histogramm.p50KlasseMs} " +
                "p95_klasse_ms=${histogramm.p95KlasseMs} p99_klasse_ms=${histogramm.p99KlasseMs} " +
                "max_klasse_ms=${histogramm.maxKlasseMs}")
        }
    }

    private fun sendeGeste(von: List<Pair<Float, Float>>, nach: List<Pair<Float, Float>>, dauer: Long,
        beiBild: () -> Unit = {}) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val start = SystemClock.uptimeMillis()
        fun sende(aktion: Int, anzahl: Int, anteil: Float) {
            val eigenschaften = Array(anzahl) { i -> MotionEvent.PointerProperties().apply {
                id = i; toolType = MotionEvent.TOOL_TYPE_FINGER
            } }
            val koordinaten = Array(anzahl) { i -> MotionEvent.PointerCoords().apply {
                x = von[i].first + (nach[i].first - von[i].first) * anteil
                y = von[i].second + (nach[i].second - von[i].second) * anteil
                pressure = 1f; size = 1f
            } }
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), aktion, anzahl,
                eigenschaften, koordinaten, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
            try { assertTrue(instrumentation.uiAutomation.injectInputEvent(event, true)) }
            finally { event.recycle() }
        }
        sende(MotionEvent.ACTION_DOWN, 1, 0f)
        if (von.size == 2) sende(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, 0f)
        do {
            SystemClock.sleep(16)
            val anteil = ((SystemClock.uptimeMillis() - start).toFloat() / dauer).coerceAtMost(1f)
            sende(MotionEvent.ACTION_MOVE, von.size, anteil)
            beiBild()
        } while (anteil < 1f)
        if (von.size == 2) sende(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, 1f)
        sende(MotionEvent.ACTION_UP, 1, 1f)
    }

    private fun shell(cmd: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd),
    ).bufferedReader().use { it.readText() }

    private fun shellMitFehler(cmd: String): String {
        val streams = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommandRwe(cmd)
        streams[1].close()
        val fehler = AtomicReference<String>()
        val lesen = Thread {
            fehler.set(ParcelFileDescriptor.AutoCloseInputStream(streams[2]).bufferedReader().use { it.readText() })
        }.apply { start() }
        val ausgabe = ParcelFileDescriptor.AutoCloseInputStream(streams[0]).bufferedReader().use { it.readText() }
        lesen.join()
        return ausgabe + fehler.get()
    }
}
