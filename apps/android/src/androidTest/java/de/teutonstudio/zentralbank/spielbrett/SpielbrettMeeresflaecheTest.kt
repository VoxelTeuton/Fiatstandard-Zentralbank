package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Color as PixelFarbe
import android.os.SystemClock
import android.view.View
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import org.junit.Test
import kotlin.math.roundToInt

class SpielbrettMeeresflaecheTest {
    @Test
    fun flacheKamerawinkelZeigenLandUndMeerAufGrosserKarte() {
        val hexagon = KartenHexagon(radius = 38)
        val geometrie = berechneSpielbrettGeometrie(hexagon)
        val land = geometrie.dreiecke.filter { it.mittelpunkt.let { p -> p.x * p.x + p.z * p.z < 28f } }
        val landMitte = land.minBy { it.mittelpunkt.let { p -> p.x * p.x + p.z * p.z } }
        val wasser = geometrie.dreiecke.minBy { it.mittelpunkt.let { p -> (p.x - 10f) * (p.x - 10f) + p.z * p.z } }
        val rot = DreieckTyp("Rotes Testland", Color(0xFFE83730))
        val gruen = DreieckTyp("Grünes Testland", Color(0xFF3DE32C))
        var modell by mutableStateOf(Spielbrett3DModell(hexagon, land.map { DreieckAuflage(it.position, rot) }))
        val kamera = BetrachtungsTransformationsStatus()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent { Spielbrett3D(modell, betrachtungsStatus = kamera, spielDarstellung = true) }
            }
            listOf(
                BetrachtungsTransformation(zoom = 1.65f, neigungGrad = 13f),
                BetrachtungsTransformation(zoom = 2.1f, azimutGrad = 108f, neigungGrad = 18f),
            ).forEachIndexed { index, blick ->
                scenario.onActivity {
                    if (index == 1) modell = modell.copy(auflagen = land.map { DreieckAuflage(it.position, gruen) })
                    kamera.setze(blick)
                }
                val ende = SystemClock.uptimeMillis() + 15_000
                var farben: List<Int>? = null
                while (SystemClock.uptimeMillis() < ende) {
                    var punkte = emptyList<Offset>()
                    scenario.onActivity { activity ->
                        val projektion = Spielbrett3DInstrumentierung.feldProjektion ?: return@onActivity
                        val ursprung = IntArray(2)
                        activity.findViewById<View>(android.R.id.content).getLocationOnScreen(ursprung)
                        punkte = listOf(landMitte, wasser).mapNotNull { dreieck ->
                            projektion(dreieck.position.zuKartenFeld())?.plus(Offset(ursprung[0].toFloat(), ursprung[1].toFloat()))
                        }
                    }
                    if (punkte.size == 2) {
                        val bild = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                        if (bild != null) {
                            farben = punkte.mapNotNull { punkt ->
                                val x = punkt.x.roundToInt()
                                val y = punkt.y.roundToInt()
                                if (x in 0 until bild.width && y in 0 until bild.height) bild.getPixel(x, y) else null
                            }
                            bild.recycle()
                        }
                    }
                    val sichtbar = farben?.takeIf { it.size == 2 }?.let { (landPixel, wasserPixel) ->
                        val landFarbkanal = if (index == 0) PixelFarbe.red(landPixel) else PixelFarbe.green(landPixel)
                        landFarbkanal > PixelFarbe.blue(landPixel) + 35 &&
                            PixelFarbe.blue(wasserPixel) > PixelFarbe.red(wasserPixel) + 35
                    } == true
                    if (sichtbar) return@forEachIndexed
                    SystemClock.sleep(120)
                }
                throw AssertionError("Land oder Meer ist im Kamerawinkel $blick verdeckt. Pixelfarben $farben")
            }
        }
    }
}
