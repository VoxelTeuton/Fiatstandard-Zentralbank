package de.teutonstudio.zentralbank.leistung

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.*
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.MutableCartesianChartRanges
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.MutableCartesianLayerDimensions
import com.patrykandpatrick.vico.compose.cartesian.marker.ColumnCartesianLayerMarkerTarget
import de.teutonstudio.zentralbank.schnittstelle.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Rastervergleich mit dem unveränderten Vico-Layer, einschließlich Randüberschneidungen. */
class GleichbreiteSaeulenRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun zwanzigtausendEinzelsaeulenVergleichenDenLayerOhneAchsenUndLinien() {
        val legende = List(20000) { DiagrammLegendenEintrag("$it", "$it", if (it % 2 == 0) Color.Red else Color.Blue) }
        val modell = CartesianChartModel(ColumnCartesianLayerModel.build {
            repeat(20000) { series(listOf(0), listOf(it % 17 - 8)) }
        })
        var durchlauf by mutableIntStateOf(0)
        val zeiten = mutableListOf<Long>()
        compose.setContent { CZBOracleRechnerTheme(darkTheme = true) {
            key(durchlauf) {
                val provider = rememberSaeulenMitGepunkteterAktuellerRunde(legende, 0)
                val basis = if (durchlauf % 2 == 0) remember(provider) {
                    object : ColumnCartesianLayer(provider) {
                        override fun CartesianMeasuringContext.getCumulatedThickness(count: Int): Float = (8.dp * count).pixels
                    }
                } else rememberEmissionsSaeulenMitGepunkteterAktuellerRunde(legende, 0)
                val gemessen = remember(basis) {
                    object : ColumnCartesianLayer(provider) {
                        override fun updateDimensions(context: CartesianMeasuringContext, dimensions: MutableCartesianLayerDimensions, model: ColumnCartesianLayerModel) =
                            basis.updateDimensions(context, dimensions, model)
                        override fun updateChartRanges(chartRanges: MutableCartesianChartRanges, model: ColumnCartesianLayerModel) =
                            basis.updateChartRanges(chartRanges, model)
                        override val markerTargets get() = basis.markerTargets
                        override fun draw(context: CartesianDrawingContext, model: ColumnCartesianLayerModel) {
                            val start = System.nanoTime()
                            basis.draw(context, model)
                            zeiten += System.nanoTime() - start
                        }
                    }
                }
                val zoom = rememberVicoZoomState(initialZoom = remember { Zoom.fixed(.05f) })
                CartesianChartHost(rememberCartesianChart(gemessen), modell,
                    Modifier.size(400.dp, 220.dp).testTag("saeulen-messung"), zoomState = zoom)
            }
        } }
        for (index in 0..3) {
            compose.runOnIdle { durchlauf = index }
            compose.waitForIdle()
            compose.runOnIdle { zeiten.clear() }
            UiBildzeiten().use { messung ->
                realeScrollGesten(compose, wiederholungen = 2,
                    zielBereich = compose.onNodeWithTag("saeulen-messung").fetchSemanticsNode().boundsInRoot, horizontal = true)
                compose.waitForIdle()
                val werte = compose.runOnIdle { zeiten.sorted() }
                assertTrue("Tatsächliche Zeichenaufrufe: $index", werte.size >= 10)
                android.util.Log.i("UI_LASTTEST", "emissions_saeulen_layer_cpu durchlauf=$index referenz=${index % 2 == 0} " +
                    "bilder=${werte.size} median_ms=${werte[werte.size / 2] / 1e6} p95_ms=${werte[((werte.size - 1) * .95).toInt()] / 1e6}")
                messung.protokolliere("emissions_saeulen_layer_${index}_${if (index % 2 == 0) "referenz" else "optimiert"}")
            }
        }
    }

    @Test fun normaleUndGepunkteteSaeulenBleibenBeiZoomScrollUndRtlPixelgleich() {
        val farben = listOf(Color.Red, Color.Green, Color.Blue)
        val legende = List(96) { DiagrammLegendenEintrag("$it", "$it", farben[it % 3]) }
        val modell = CartesianChartModel(ColumnCartesianLayerModel.build {
            repeat(96) { index -> series(listOf((index / 24).toDouble()), listOf((index % 17 - 8).toDouble())) }
        })
        data class Fall(val rtl: Boolean, val vergroessert: Boolean, val ende: Boolean)
        var fall by mutableStateOf(Fall(false, false, false))
        var optimiert by mutableStateOf(false)
        var dargestellterLayer: ColumnCartesianLayer? = null
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            CompositionLocalProvider(LocalLayoutDirection provides if (fall.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                key(fall) {
                    val layer = if (optimiert) rememberEmissionsSaeulenMitGepunkteterAktuellerRunde(legende, 2, 7.5.dp)
                    else rememberColumnCartesianLayer(columnProvider = rememberSaeulenMitGepunkteterAktuellerRunde(legende, 2, 7.5.dp))
                    SideEffect { dargestellterLayer = layer }
                    val anfangsZoom = remember { if (fall.vergroessert) Zoom.fixed(.2f) else Zoom.Content }
                    val zoom = rememberVicoZoomState(initialZoom = anfangsZoom)
                    val scroll = rememberVicoScrollState(initialScroll = if (fall.ende) Scroll.Absolute.End else Scroll.Absolute.Start)
                    CartesianChartHost(rememberCartesianChart(layer), modell,
                        Modifier.size(280.dp, 180.dp).testTag("saeulen-vergleich"), scrollState = scroll, zoomState = zoom)
                }
            }
        } }
        fun bild(): IntArray {
            compose.waitForIdle()
            val bitmap = compose.onNodeWithTag("saeulen-vergleich").captureToImage().asAndroidBitmap()
            return IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
        }
        fun marker() = compose.runOnIdle {
            requireNotNull(dargestellterLayer).markerTargets.mapValues { (_, ziele) ->
                ziele.map { ziel -> Triple(ziel.x, ziel.canvasX, (ziel as ColumnCartesianLayerMarkerTarget).columns.toList()) }
            }
        }
        for (rtl in listOf(false, true)) for (gross in listOf(false, true)) for (ende in listOf(false, true)) {
            val aktuell = Fall(rtl, gross, ende)
            compose.runOnIdle { fall = aktuell; optimiert = false }
            val vorher = bild()
            val vorherigeMarker = marker()
            assertTrue("Referenz enthält gezeichnete Säulen: $aktuell", vorher.toSet().size > 1)
            compose.runOnIdle { optimiert = true }
            assertArrayEquals("Raster bleibt unverändert: $aktuell", vorher, bild())
            assertEquals("Marker bleiben unverändert: $aktuell", vorherigeMarker, marker())
        }
    }
}
