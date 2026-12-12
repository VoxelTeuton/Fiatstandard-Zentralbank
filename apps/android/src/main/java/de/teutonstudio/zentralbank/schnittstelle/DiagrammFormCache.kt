package de.teutonstudio.zentralbank.schnittstelle

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Vico kopiert den Umriss in seinen Zeichenpfad; die gespeicherte Form bleibt unverändert. */
internal class DiagrammFormCache(private val basis: Shape, private val maximum: Int = 64) : Shape {
    private data class Schluessel(val groesse: Size, val richtung: LayoutDirection, val dichte: Float, val schriftSkala: Float)
    private val formen = LinkedHashMap<Schluessel, Outline>(maximum, .75f, true)

    init { require(maximum > 0) }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val schluessel = Schluessel(size, layoutDirection, density.density, density.fontScale)
        return formen[schluessel] ?: basis.createOutline(size, layoutDirection, density).also { form ->
            if (formen.size >= maximum) formen.remove(formen.keys.first())
            formen[schluessel] = form
        }
    }
}
