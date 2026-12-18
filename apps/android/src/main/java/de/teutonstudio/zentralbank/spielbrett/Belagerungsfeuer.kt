package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.sceneview.SceneScope
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

private const val SALVE_MS = 3200
internal const val ROHR_LAENGE = .76f
internal const val ROHR_HOEHE = .48f

internal data class Schussbahn(
    val muendung: BrettPunkt,
    val einschlag: BrettPunkt,
    val kurs: Float,
    val versatz: Float,
)

internal fun schussbahn(
    anfang: BrettPunkt, ende: BrettPunkt, zumAnfang: Boolean, faktor: Float, torAbstand: Float,
): Schussbahn {
    val achse = (ende - anfang).einheit()
    val turm = (anfang + ende) * .5f + achse * (TURM_X * faktor)
    val richtung = if (zumAnfang) achse * -1f else achse
    val ziel = if (zumAnfang) anfang else ende
    val kurs = Math.toDegrees(atan2(-richtung.z, richtung.x).toDouble()).toFloat()
    // Die sechs Zufahrten feuern nacheinander. Jede Station hat einen eigenen Taktbeginn.
    val versatz = (kurs / 360f + ziel.x * .317f + ziel.z * .173f).mod(1f)
    return Schussbahn(turm + richtung * (ROHR_LAENGE * faktor), ziel - richtung * torAbstand, kurs, versatz)
}

/** Reine Darstellung. Ein Zyklus hat keinen Einfluss auf den Belagerungsfortschritt. */
@Composable
internal fun SceneScope.Belagerungsfeuer(
    anfang: BrettPunkt, ende: BrettPunkt, zumAnfang: Boolean, basisHoehe: Float,
    faktor: Float, torAbstand: Float, materialien: SpielbrettMaterialien,
) {
    val bahn = remember(anfang, ende, zumAnfang, faktor, torAbstand) {
        schussbahn(anfang, ende, zumAnfang, faktor, torAbstand)
    }
    val animation = rememberInfiniteTransition(label = "Belagerung")
    val phase = animation.animateFloat(0f, 1f, infiniteRepeatable(
        tween(SALVE_MS, easing = LinearEasing)), label = "Schuss")
    val zeit = (phase.value + bahn.versatz) % 1f * (SALVE_MS / 1000f)
    val y = basisHoehe + faktor * ROHR_HOEHE
    val weg = bahn.einschlag - bahn.muendung
    val flugzeit = .09f + hypot(weg.x, weg.z) * .22f
    val t = (zeit / flugzeit).coerceIn(0f, 1f)
    val kugel = bahn.muendung + weg * t
    val treffer = ((zeit - flugzeit) / .23f).coerceIn(0f, 1f)
    val rauch = ((zeit - flugzeit - .06f) / .76f).coerceIn(0f, 1f)

    // Die kleinen Meshes bleiben zwischen den Salven erhalten.
    @Composable
    fun partikel(ort: BrettPunkt, hoehe: Float, radius: Float, streckung: Float, farbe: Color) {
        val r = radius.coerceAtLeast(.0001f)
        SphereNode(radius = 1f, stacks = 5, slices = 7, materialInstance = materialien.unbeleuchtet(farbe),
            position = Position(ort.x, hoehe, ort.z), rotation = Rotation(y = bahn.kurs),
            scale = Scale(r * streckung, r, r),
            apply = { isShadowCaster = false; isTouchable = false })
    }
    partikel(bahn.muendung, y, .085f * (1f - zeit / .13f), 1.65f, Color(0xFFFFB528))
    partikel(kugel, y, if (t < 1f) .036f else 0f, 2.2f, Color(0xFFFFF5C4))
    partikel(bahn.einschlag, y + .09f * treffer, .15f * sin(treffer * Math.PI.toFloat()), 1f, Color(0xFFFF721F))
    // Zwei helle Splitter fliegen seitlich aus dem Einschlag und fallen auf das Gleisbett.
    val funken = ((zeit - flugzeit) / .37f).coerceIn(0f, 1f)
    val seitlich = weg.einheit().quer() * (.26f * funken)
    val hoehe = y + .95f * funken - 1.18f * funken * funken
    val radius = .034f * sin(funken * Math.PI.toFloat())
    partikel(bahn.einschlag + seitlich, hoehe, radius, 1f, Color(0xFFFFEE96))
    partikel(bahn.einschlag - seitlich * .74f, hoehe + .06f * funken, radius, 1f, Color(0xFFFFCB60))
    partikel(bahn.einschlag + BrettPunkt(.10f, -.06f) * rauch, y + .38f * rauch,
        .125f * sin(rauch * Math.PI.toFloat()), 1.18f, Color(0x92929392))
}
