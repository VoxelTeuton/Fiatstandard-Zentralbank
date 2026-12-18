package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.roundToInt

internal const val DREHSCHRITT = 15

// Erst nach der Animation normalisieren, damit z. B. 358° über 360° einrastet.
internal fun rastwinkel(grad: Float): Float = (grad / DREHSCHRITT).roundToInt() * DREHSCHRITT.toFloat()

/** Vorzeichenbehaftete Drehung der Fingerachse, auf dem Bildschirm im Uhrzeigersinn positiv. */
internal fun drehwinkel(vorher: Offset, nachher: Offset): Float {
    val kreuz = vorher.x * nachher.y - vorher.y * nachher.x
    val skalar = vorher.x * nachher.x + vorher.y * nachher.y
    return Math.toDegrees(atan2(kreuz, skalar).toDouble()).toFloat()
}

@Composable
internal fun rememberKartenDrehung(status: BetrachtungsTransformationsStatus): KartenDrehung {
    val scope = rememberCoroutineScope()
    val drehung = remember(status, scope) { KartenDrehung(status, scope) }
    DisposableEffect(drehung) { onDispose { drehung.abschliessen() } }
    return drehung
}

internal class KartenDrehung(
    private val status: BetrachtungsTransformationsStatus,
    private val scope: CoroutineScope,
) {
    val winkel get() = status.azimutGrad
    val draufsicht get() = status.istDraufsicht
    private var animation: Job? = null
    private var ziel: Float? = null
    private var zwischenwert = 0f

    fun unterbrechen() {
        animation?.cancel()
        ziel = null
    }

    fun abschliessen() {
        val ende = ziel ?: if (draufsicht) rastwinkel(winkel) else return
        unterbrechen()
        setzeWinkel(ende)
    }

    fun einrasten() {
        // Auf dem Brett bleibt der per Geste frei gewählte Blickwinkel erhalten.
        if (draufsicht) animiere(winkel, rastwinkel(winkel))
    }

    fun schritt(nachRechts: Boolean) {
        // Schnelles Tippen zählt vom letzten Ziel aus, auch während die Kamera noch dreht.
        val start = if (ziel == null) winkel else zwischenwert
        val basis = ziel ?: if (draufsicht) rastwinkel(winkel) else winkel
        val ende = basis + if (nachRechts) DREHSCHRITT else -DREHSCHRITT
        animiere(start, ende)
    }

    private fun animiere(von: Float, bis: Float) {
        unterbrechen()
        if (von == bis) return
        ziel = bis
        zwischenwert = von
        animation = scope.launch {
            animate(von, bis, animationSpec = tween(180, easing = FastOutSlowInEasing)) { wert, _ ->
                zwischenwert = wert
                setzeWinkel(wert)
            }
            ziel = null
        }
    }

    private fun setzeWinkel(grad: Float) {
        status.setze(status.transformation.copy(azimutGrad = grad))
    }
}
