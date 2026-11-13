package de.teutonstudio.zentralbank.schnittstelle

import androidx.compose.ui.graphics.Color

internal data class SaeulenFarbenIndex(val farben: List<Color>, val serieZuFarbe: IntArray)

internal fun saeulenFarbenIndex(serienFarben: List<Color>): SaeulenFarbenIndex {
    val farben = linkedMapOf<Color, Int>()
    val zuordnung = IntArray(serienFarben.size)
    serienFarben.forEachIndexed { serie, farbe ->
        zuordnung[serie] = farben.getOrPut(farbe) { farben.size }
    }
    return SaeulenFarbenIndex(farben.keys.toList(), zuordnung)
}
