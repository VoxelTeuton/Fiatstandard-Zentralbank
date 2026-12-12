package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

internal data class SchwebekartenAnker(val position: Offset, val breite: Dp)

internal fun karteAmAnker(anker: Offset, groesse: IntSize): Rect {
    val halbeBreite = groesse.width / 2f
    return Rect(anker.x - halbeBreite, anker.y - groesse.height, anker.x + halbeBreite, anker.y)
}

internal data class SchwebekartenUmriss(
    val breite: Float,
    val tiefe: Float,
    val hoehe: Float,
) {
    fun weltBreite(): Float = (maxOf(breite, tiefe) * 0.86f).coerceIn(0.24f, 1.05f)

    /** Fester Bildschirmmaßstab anhand der Modelldiagonale. */
    fun kartenBreite(): Dp {
        val diagonale = hypot(hypot(breite, tiefe), hoehe)
        return (72f + 49f * diagonale).coerceIn(108f, 176f).dp
    }
}
