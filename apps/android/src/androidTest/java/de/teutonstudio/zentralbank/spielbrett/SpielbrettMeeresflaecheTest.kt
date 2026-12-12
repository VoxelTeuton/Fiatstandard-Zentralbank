package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Color as PixelFarbe
import android.os.SystemClock
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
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
        val bankFeld = geometrie.dreiecke.minBy { it.mittelpunkt.let { p ->
            (p.x + 13f) * (p.x + 13f) + (p.z + 9f) * (p.z + 9f)
        } }
        val bank = FeldObjektAuflage(bankFeld.position, SpielObjektTyp(
            "Geschäftsbank", Color.Yellow, SpielObjektForm.GESCHAEFTSBANK,
            bankBestand = GeschaeftsbankBestand(8, Geld.cent(1_234)),
        ))
        val rot = DreieckTyp("Rotes Testland", Color(0xFFE83730))
        val gruen = DreieckTyp("Grünes Testland", Color(0xFF3DE32C))
        val landfelder = land + bankFeld
        var modell by mutableStateOf(Spielbrett3DModell(
            hexagon, landfelder.map { DreieckAuflage(it.position, rot) }, feldObjekte = listOf(bank),
        ))
        val kamera = BetrachtungsTransformationsStatus()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    Spielbrett3D(modell, betrachtungsStatus = kamera, spielDarstellung = true, zeigeAnsichtsmodi = true)
                }
            }
            listOf(
                BetrachtungsTransformation(zoom = 1.65f, neigungGrad = 13f),
                BetrachtungsTransformation(zoom = 2.1f, azimutGrad = 108f, neigungGrad = 18f, fokusX = 1.8f, fokusZ = -0.7f),
            ).forEachIndexed { index, blick ->
                scenario.onActivity {
                    if (index == 1) modell = modell.copy(auflagen = landfelder.map { DreieckAuflage(it.position, gruen) })
                    kamera.setze(blick)
                }
                val ende = SystemClock.uptimeMillis() + 15_000
                var farben: List<Int>? = null
                var bankkarteSichtbar = false
                while (SystemClock.uptimeMillis() < ende) {
                    bankkarteSichtbar = automation.rootInActiveWindow?.zeigtBankkarte() == true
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
                        val bild = automation.takeScreenshot()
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
                    if (bankkarteSichtbar && sichtbar) return@forEachIndexed
                    SystemClock.sleep(120)
                }
                throw AssertionError("Land, Meer oder Bankkarte im Kamerawinkel $blick verdeckt. " +
                    "Pixelfarben $farben, Bankkarte sichtbar: $bankkarteSichtbar")
            }
        }
    }

    private fun AccessibilityNodeInfo.zeigtBankkarte(): Boolean = isVisibleToUser && (
        text?.contains("8 Anleihen") == true || (0 until childCount).any { getChild(it)?.zeigtBankkarte() == true }
    )
}
