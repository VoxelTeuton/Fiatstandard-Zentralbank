package de.teutonstudio.zentralbank.leistung

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.*
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielbrett.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Echte Activity und native Szene; sichtbare Compose-Details statt nur Modell-Callbacks. */
class SpielbrettRevisionLastTest {
    private lateinit var activity: ActivityScenario<MainActivity>
    @Test
    fun tausendBesitzerobjekteAktualisierenOffeneDetailsBeiWiederholtenModellRevisionen() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        check(context.packageName.endsWith(".uitest"))
        val hexagon = KartenHexagon(radius = 32)
        val geometrie = berechneSpielbrettGeometrie(hexagon)
        val farben = listOf(Color.Red, Color.Blue, Color.Green, Color.Yellow, Color.Magenta, Color.Cyan, Color.Gray)
        val ebenenTyp = DreieckTyp("Ebene", Color.Green, modellAsset = SpielbrettModellAsset.GELAENDE_EBENE)
        val objekte = geometrie.dreiecke.filterIndexed { i, _ -> i % 6 == 0 }.mapIndexed { i, feld ->
            FeldObjektAuflage(feld.position, SpielObjektTyp("Bauwerk $i", farben[i % farben.size],
                SpielObjektForm.HAUPTBAHNHOF, spieler = setOf("Spieler ${i % 7}"),
                infos = listOf(SpielObjektInfoEintrag("Gebäude", "Bauwerk $i"),
                    SpielObjektInfoEintrag("Stand", "Revision 0"))))
        }
        val ziel = objekte.minBy { objekt -> geometrie.dreieck(objekt.position).mittelpunkt.let { it.x * it.x + it.z * it.z } }
        val fokus = geometrie.dreieck(ziel.position).mittelpunkt
        val ecke = ziel.position.zuKartenFeld().ecken().first()
        val verwaltung = EckObjektAuflage(ecke, SpielObjektTyp("Verwaltung", Color.Blue,
            SpielObjektForm.HAUPTBAHNHOF, infos = listOf(SpielObjektInfoEintrag("Gebäude", "Verwaltung"))))
        var modell by mutableStateOf(Spielbrett3DModell(hexagon,
            auflagen = geometrie.dreiecke.map { DreieckAuflage(it.position, ebenenTyp) },
            feldObjekte = objekte, eckObjekte = listOf(verwaltung)))
        assertEquals(6144, modell.auflagen.size)
        assertEquals(1024, modell.feldObjekte.size)
        var himmel by mutableStateOf(HimmelsDarstellung.fuerUhrzeit(12f))
        var angefordert by mutableIntStateOf(0)
        val komponiert = AtomicInteger(-1)
        val kamera = BetrachtungsTransformationsStatus(BetrachtungsTransformation(zoom = 5f,
            fokusX = fokus.x, fokusZ = fokus.z))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            activity = scenario
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = false) {
                    Spielbrett3D(modell, betrachtungsStatus = kamera, himmel = himmel)
                    SideEffect { komponiert.set(angefordert) }
                }
            } }
            warte { komponiert.get() == 0 }
            var x = Float.NaN
            var y = Float.NaN
            val oeffnen = SystemClock.elapsedRealtimeNanos()
            val ende = SystemClock.uptimeMillis() + 30000
            var versuch = 0
            while (!sichtbar(ziel.typ.name) && SystemClock.uptimeMillis() < ende) {
                scenario.onActivity { activity -> surface(activity.window.decorView)?.let { view ->
                    val ort = IntArray(2)
                    view.getLocationOnScreen(ort)
                    x = ort[0] + view.width / 2f
                    y = ort[1] + view.height / 2f
                } }
                if (x.isFinite()) tippe(x, y - listOf(0f, 15f, 30f, 45f)[versuch++ % 4])
                SystemClock.sleep(100)
            }
            instrumentation.uiAutomation.takeScreenshot()?.let { bild ->
                File(requireNotNull(context.getExternalFilesDir("ui-lasttest")), "spielbrett-revisionen-start.png").outputStream().use {
                    bild.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                bild.recycle()
            }
            assertTrue("Die Details des anvisierten Bauwerks müssen sichtbar sein", sichtbar(ziel.typ.name))
            assertTrue(sichtbar("Revision 0"))
            Log.i("UI_LASTTEST", "spielbrett_details_1024_oeffnen_ms=${(SystemClock.elapsedRealtimeNanos() - oeffnen) / 1e6}")
            SystemClock.sleep(2000)
            val zeiten = mutableListOf<Double>()
            val letzteRevision = 30
            UiBildzeiten().use { bilder ->
                mitUiThreadProfil("spielbrett-metadaten") {
                    for (revision in 1..letzteRevision) {
                        val start = SystemClock.elapsedRealtimeNanos()
                        scenario.onActivity {
                            modell = modell.copy(feldObjekte = modell.feldObjekte.map { feld ->
                                feld.copy(typ = feld.typ.copy(infos = listOf(
                                    SpielObjektInfoEintrag("Gebäude", feld.typ.name),
                                    SpielObjektInfoEintrag("Stand", "Revision $revision"))))
                            })
                            angefordert = revision
                        }
                        warte { komponiert.get() == revision && sichtbar("Revision $revision") && !sichtbar("Revision ${revision - 1}") }
                        assertTrue(sichtbar(ziel.typ.name))
                        zeiten += (SystemClock.elapsedRealtimeNanos() - start) / 1e6
                    }
                }
                bilder.protokolliere("spielbrett_1024_metadaten")
            }
            assertEquals(6144, modell.auflagen.size)
            assertEquals(1024, modell.feldObjekte.size)
            Log.i("UI_LASTTEST", "spielbrett_1024_metadaten_revisionen=${zeiten.size} median_ms=${zeiten.sorted()[zeiten.size / 2]} max_ms=${zeiten.max()}")
            val gruppe = objekte.filter { it.typ.spieler == ziel.typ.spieler }
            assertTrue(sichtbar("${gruppe.size} Objektdetails"))
            val letztes = gruppe.last()
            var scrolls = 0
            while (!sichtbar(letztes.typ.name) && scrolls++ < 60) {
                var gescrollt = false
                mitKnoten { nodes ->
                    val liste = nodes.single { "Angeheftete Objektdetails" in
                        it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
                    gescrollt = liste.config.getOrNull(SemanticsActions.ScrollBy)?.action
                        ?.invoke(0f, liste.boundsInWindow.height * .8f) == true
                }
                assertTrue("Die Sammlung muss scrollbar sein", gescrollt)
                SystemClock.sleep(200)
            }
            assertTrue("Letzter Besitzereintrag muss sichtbar sein", sichtbar(letztes.typ.name))
            assertFalse("Anfang muss aus der sichtbaren Liste verschwinden", sichtbar(ziel.typ.name))
            scenario.onActivity {
                modell = modell.copy(feldObjekte = modell.feldObjekte.map { feld ->
                    feld.copy(typ = feld.typ.copy(infos = listOf(
                        SpielObjektInfoEintrag("Gebäude", feld.typ.name),
                        SpielObjektInfoEintrag("Stand", "Revision ${letzteRevision + 1}"))))
                })
                angefordert = letzteRevision + 1
            }
            warte { komponiert.get() == letzteRevision + 1 && sichtbar("Revision ${letzteRevision + 1}") && !sichtbar("Revision $letzteRevision") }
            assertTrue(sichtbar(letztes.typ.name))
            assertFalse("Metadatenänderungen dürfen nicht zum Anfang springen", sichtbar(ziel.typ.name))
            // Nacht zuerst, Verwaltungs-Halo erst in einer späteren Modellrevision.
            scenario.onActivity { himmel = HimmelsDarstellung.fuerNachtFortschritt(.5f); angefordert = letzteRevision + 2 }
            warte { komponiert.get() == letzteRevision + 2 }
            scenario.onActivity {
                modell = modell.copy(eckObjekte = listOf(verwaltung.copy(typ = verwaltung.typ.copy(istVerwaltungsstandort = true))))
                angefordert = letzteRevision + 3
            }
            warte { komponiert.get() == letzteRevision + 3 && sichtbar("Revision ${letzteRevision + 1}") }
            SystemClock.sleep(500)
            assertTrue("Letzter Eintrag muss auch nach der Nachtumstellung sichtbar bleiben", sichtbar(letztes.typ.name))
            mitKnoten { nodes ->
                File(requireNotNull(context.getExternalFilesDir("ui-lasttest")), "spielbrett-revisionen-semantik.txt")
                    .writeText(nodes.joinToString("\n") { node ->
                        "${node.id}: ${node.config.getOrNull(SemanticsProperties.Text)} ${node.config.getOrNull(SemanticsProperties.ContentDescription)} ${node.boundsInWindow} parent=${node.parent?.id}"
                    })
            }
            instrumentation.uiAutomation.takeScreenshot()?.let { bild ->
                File(requireNotNull(context.getExternalFilesDir("ui-lasttest")), "spielbrett-revisionen-nacht.png").outputStream().use {
                    bild.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                bild.recycle()
            }
            var schliessenX = Float.NaN
            var schliessenY = Float.NaN
            mitKnoten { nodes ->
                val button = nodes.single { it.config.getOrNull(SemanticsProperties.Text)
                    .orEmpty().any { text -> text.text == "Schließen" } }
                schliessenX = button.boundsInWindow.center.x
                schliessenY = button.boundsInWindow.center.y
            }
            tippe(schliessenX, schliessenY)
            warte { !sichtbar(letztes.typ.name) }
            assertFalse(sichtbar(letztes.typ.name))
        }
    }

    private fun sichtbar(text: String): Boolean {
        var gefunden = false
        mitKnoten { nodes -> gefunden = nodes.any { node ->
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } &&
                node.boundsInWindow.let { bounds ->
                    bounds.width > 0f && bounds.height > 0f &&
                        generateSequence(node.parent) { it.parent }.all { ancestor ->
                            val clip = ancestor.boundsInWindow
                            bounds.left >= clip.left - .5f && bounds.top >= clip.top - .5f &&
                                bounds.right <= clip.right + .5f && bounds.bottom <= clip.bottom + .5f
                        }
                }
        } }
        return gefunden
    }

    /** Auf dem UI-Thread die tatsächlich platzierte, beschnittene Semantik lesen.
     * Kein ComposeTestRule: Die kontinuierliche native Szene erreicht dessen Idle nicht. */
    private fun mitKnoten(aktion: (List<SemanticsNode>) -> Unit) {
        activity.onActivity { host ->
            val nodes = mutableListOf<SemanticsNode>()
            fun sammel(node: SemanticsNode) {
                if (!node.layoutInfo.isPlaced || node.layoutInfo.isDeactivated) return
                nodes += node
                node.children.forEach(::sammel)
            }
            fun besuche(view: View) {
                if (view is ViewRootForTest) sammel(view.semanticsOwner.unmergedRootSemanticsNode)
                if (view is ViewGroup) for (i in 0 until view.childCount) besuche(view.getChildAt(i))
            }
            besuche(host.window.decorView)
            aktion(nodes)
        }
    }

    private fun warte(bedingung: () -> Boolean) {
        val ende = SystemClock.uptimeMillis() + 30000
        while (SystemClock.uptimeMillis() < ende) {
            if (bedingung()) return
            SystemClock.sleep(20)
        }
        assertTrue("UI-Zustand wurde nicht rechtzeitig sichtbar", bedingung())
    }

    private fun surface(view: View): SurfaceView? {
        if (view is SurfaceView && view.width > 0 && view.height > 0) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) surface(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun tippe(x: Float, y: Float) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val start = SystemClock.uptimeMillis()
        for (aktion in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), aktion, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            try { assertTrue(instrumentation.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
            if (aktion == MotionEvent.ACTION_DOWN) SystemClock.sleep(32)
        }
    }
}
