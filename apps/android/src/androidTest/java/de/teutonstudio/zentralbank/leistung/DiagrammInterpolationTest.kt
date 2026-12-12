package de.teutonstudio.zentralbank.leistung

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.unit.Density
import com.patrykandpatrick.vico.compose.cartesian.CartesianDrawingContext
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import de.teutonstudio.zentralbank.schnittstelle.DichteabhaengigerLinienInterpolator
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class DiagrammInterpolationTest {
    private val context = Proxy.newProxyInstance(
        CartesianDrawingContext::class.java.classLoader,
        arrayOf(CartesianDrawingContext::class.java),
    ) { _, methode, _ ->
        when (methode.name) {
            "getDensity" -> Density(1f)
            "getLayerBounds" -> Rect(0f, 0f, 500f, 100f)
            else -> error("Unerwarteter Kontextzugriff: ${methode.name}")
        }
    } as CartesianDrawingContext

    @Test
    fun waagerechteAbschnitteBehaltenAuchMitPunktenDasExakteRaster() {
        for (richtung in listOf(-1, 1)) for (gepunktet in listOf(false, true)) {
            val punkte = List(20000) { index ->
                Offset(if (richtung > 0) index * .01f else 220 - index * .01f,
                    when { index < 7000 -> 20f; index < 13000 -> 70f; else -> 40f })
            }
            for (ausschnitt in listOf(punkte.indices, 5000..16000, 9000..10000)) {
                val referenz = Path()
                val optimiert = Path()
                LineCartesianLayer.Interpolator.Sharp.interpolate(context, referenz, punkte, ausschnitt)
                DichteabhaengigerLinienInterpolator.interpolate(context, optimiert, punkte, ausschnitt)
                fun raster(path: Path): IntArray {
                    val bitmap = android.graphics.Bitmap.createBitmap(240, 100, android.graphics.Bitmap.Config.ARGB_8888)
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.RED
                        style = android.graphics.Paint.Style.STROKE
                        strokeWidth = 2f
                        strokeCap = android.graphics.Paint.Cap.ROUND
                        if (gepunktet) pathEffect = android.graphics.DashPathEffect(floatArrayOf(2f, 4f), 0f)
                    }
                    android.graphics.Canvas(bitmap).drawPath(path.asAndroidPath(), paint)
                    return IntArray(240 * 100).also { bitmap.getPixels(it, 0, 240, 0, 0, 240, 100); bitmap.recycle() }
                }
                assertArrayEquals("richtung=$richtung gepunktet=$gepunktet ausschnitt=$ausschnitt", raster(referenz), raster(optimiert))
            }
        }
    }

    @Test
    fun dichteLinieBehaeltAllePunkteUndZoomStelltBisherigeKurveWiederHer() {
        for (richtung in listOf(-1, 1)) {
            val punkte = List(2000) { Offset(it * richtung.toFloat(), if (it % 2 == 0) 10f else 20f) }
            val dicht = Path()
            DichteabhaengigerLinienInterpolator.interpolate(context, dicht, punkte, punkte.indices)
            val koordinaten = dicht.asAndroidPath().approximate(0.01f).toList().chunked(3).map { Offset(it[1], it[2]) }
            assertEquals(punkte, koordinaten)

            val gezoomt = punkte.map { it.copy(x = it.x * 20) }
            val referenz = Path()
            val zoom = Path()
            val ausschnitt = 500..599
            LineCartesianLayer.Interpolator.cubic(0.5f).interpolate(context, referenz, gezoomt, ausschnitt)
            DichteabhaengigerLinienInterpolator.interpolate(context, zoom, gezoomt, ausschnitt)
            assertArrayEquals(referenz.asAndroidPath().approximate(0.01f), zoom.asAndroidPath().approximate(0.01f), 0.001f)

            val leer = Path()
            DichteabhaengigerLinienInterpolator.interpolate(context, leer, punkte, IntRange.EMPTY)
            assertTrue(leer.isEmpty)
        }
    }
}
