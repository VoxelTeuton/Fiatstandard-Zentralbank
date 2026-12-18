package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Die Position der festen Zeile im gesamten Fußbereich ist die Höhe der Aktionsleiste.
private val UnterleistenBeginn = HorizontalAlignmentLine(::minOf)

internal fun Modifier.festeUnterleiste() = layout { messbar, grenzen ->
    val zeile = messbar.measure(grenzen)
    layout(zeile.width, zeile.height, mapOf(UnterleistenBeginn to 0)) { zeile.place(0, 0) }
}

@Composable
internal fun SpielrandLayout(
    kopfleiste: @Composable () -> Unit,
    seitenleiste: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    unterleiste: (@Composable () -> Unit)? = null,
    spielbrett: @Composable BoxScope.(PaddingValues, Dp) -> Unit,
) {
    SubcomposeLayout(modifier.fillMaxSize()) { constraints ->
        val breite = constraints.maxWidth
        val hoehe = constraints.maxHeight
        val leistenConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val kopf = subcompose("kopf", kopfleiste).single().measure(leistenConstraints)
        val unten = unterleiste?.let { subcompose("unten", it).single().measure(leistenConstraints) }
        val fussHoehe = unten?.height ?: 0
        val aktionsHoehe = (unten?.get(UnterleistenBeginn) ?: 0).coerceIn(0, fussHoehe).toDp()
        val abstand = 12.dp.roundToPx()
        val seitenbereichOben = (kopf.height + abstand).coerceAtMost(hoehe)
        val seitenbereichHoehe = (hoehe - seitenbereichOben - fussHoehe).coerceAtLeast(0)
        val seite = subcompose("seite", seitenleiste).single().measure(
            leistenConstraints.copy(maxHeight = seitenbereichHoehe),
        )
        val freiraum = PaddingValues(start = (seite.width + abstand).toDp(), top = seitenbereichOben.toDp(), bottom = fussHoehe.toDp())
        val brett = subcompose("brett") {
            Box(Modifier.fillMaxSize()) { spielbrett(freiraum, aktionsHoehe) }
        }.single().measure(constraints)

        layout(breite, hoehe) {
            brett.place(0, 0)
            kopf.placeRelative(0, 0)
            unten?.placeRelative(0, hoehe - fussHoehe)
            seite.placeRelative(0, seitenbereichOben + (seitenbereichHoehe - seite.height) / 2)
        }
    }
}
