package de.teutonstudio.zentralbank.spielbrett

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable
internal fun rememberNachtFortschritt(runde: Int?, beiAbgeschlossen: () -> Unit): State<Float>? {
    if (runde == null) return null
    val fortschritt = remember(runde) { Animatable(0f) }
    val aktuellerAbschluss by rememberUpdatedState(beiAbgeschlossen)
    LaunchedEffect(runde) {
        fortschritt.animateTo(1f, tween(NACHTANIMATION_DAUER_MILLIS, easing = LinearEasing))
        aktuellerAbschluss()
    }
    return fortschritt.asState()
}

@Composable
internal fun RundenwechselNachtAnzeige(runde: Int, fortschritt: State<Float>) {
    BackHandler {}
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }.safeDrawingPadding(),
    ) {
        Surface(modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            shape = MaterialTheme.shapes.medium) {
            Text("Nacht vor Runde $runde", modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.titleMedium)
        }
        SpielbrettKompass(
            himmel = HimmelsDarstellung.fuerNachtFortschritt(fortschritt.value),
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
        )
        LinearProgressIndicator(
            progress = { fortschritt.value },
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            color = Color(0xFFD7E7FF),
            trackColor = Color.White.copy(alpha = 0.2f),
        )
    }
}
