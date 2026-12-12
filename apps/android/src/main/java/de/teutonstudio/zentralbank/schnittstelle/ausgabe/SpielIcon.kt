package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.util.TypedValue
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp

/** Nur Raster-Spielicons; Größenklassen verhindern Kopien je Karteninstanz. */
internal object SpielIconCache {
    private data class Schluessel(val ressourcen: Int, val konfiguration: Int, val id: Int, val groesse: Int)
    private val bilder = object : LruCache<Schluessel, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: Schluessel, value: Bitmap): Int = value.allocationByteCount
    }

    @Synchronized
    fun laden(ressourcen: Resources, @DrawableRes id: Int, zielPixel: Int): Bitmap {
        var groesse = 1
        while (groesse < zielPixel && groesse < 2048) groesse *= 2
        val schluessel = Schluessel(System.identityHashCode(ressourcen), ressourcen.configuration.hashCode(), id, groesse)
        bilder.get(schluessel)?.let { return it }
        val grenzen = BitmapFactory.Options().apply { inJustDecodeBounds = true; inScaled = false }
        BitmapFactory.decodeResource(ressourcen, id, grenzen)
        var sample = 1
        while (minOf(grenzen.outWidth, grenzen.outHeight) / (sample * 2) >= groesse) sample *= 2
        val optionen = BitmapFactory.Options().apply { inScaled = false; inSampleSize = sample }
        return requireNotNull(BitmapFactory.decodeResource(ressourcen, id, optionen)) {
            "Spielicon $id ist kein Rasterbild."
        }.also { bilder.put(schluessel, it) }
    }
}

@Composable
internal fun rememberSpielIcon(@DrawableRes id: Int, groesse: Dp): Painter {
    val ressourcen = LocalResources.current
    val konfiguration = ressourcen.configuration.hashCode()
    val istXml = remember(ressourcen, konfiguration, id) {
        val wert = TypedValue()
        ressourcen.getValue(id, wert, true)
        wert.string?.endsWith(".xml") == true
    }
    if (istXml) return painterResource(id)

    val pixel = with(LocalDensity.current) { groesse.roundToPx() }
    val bitmap = remember(ressourcen, konfiguration, id, pixel) { SpielIconCache.laden(ressourcen, id, pixel) }
    return remember(bitmap) { BitmapPainter(bitmap.asImageBitmap()) }
}
