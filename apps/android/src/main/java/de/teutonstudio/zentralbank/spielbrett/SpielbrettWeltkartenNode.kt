package de.teutonstudio.zentralbank.spielbrett

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.romainguy.kotlin.math.Quaternion
import dev.romainguy.kotlin.math.RotationsOrder
import io.github.sceneview.SceneScope
import io.github.sceneview.math.Direction
import io.github.sceneview.math.Position
import io.github.sceneview.math.Scale
import io.github.sceneview.math.Size
import io.github.sceneview.math.Transform
import io.github.sceneview.node.ImageNode
import kotlin.math.atan2
import kotlin.math.hypot

internal fun weltkartenDrehung(kameraDrehung: Quaternion): Quaternion {
    // Das lokale +Z der Kamera zeigt zum Betrachter und wird zur Vorderseite der Tafel.
    val normale = Transform(quaternion = kameraDrehung).z
    val horizont = hypot(normale.x, normale.z)
    val azimut = if (horizont > 0.000001f) atan2(normale.x, normale.z) else 0f
    val neigung = atan2(-normale.y, horizont)
    return Quaternion.fromEuler(yaw = azimut, pitch = neigung, order = RotationsOrder.YXZ)
}

private class WeltkartenPlatz {
    var hatTextur = false
}

@SuppressLint("RestrictedApi")
@Composable
internal fun SceneScope.WeltkartenNode(
    inhalt: WeltkartenInhalt?,
    position: Position,
    breite: Float,
    drehung: State<Quaternion>,
) {
    val platz = remember(engine, materialLoader) { WeltkartenPlatz() }
    // Ein belegter Platz behält seine Textur, bis die Szene den Platz freigibt.
    if (inhalt == null && !platz.hatTextur) return

    val context = LocalContext.current
    val bitmap = remember(inhalt, context) { inhalt?.zeichneWeltkarte(context) }
    val node = remember(engine, materialLoader, drehung) {
        val hoehe = WELTKARTE_BITMAP_HOEHE.toFloat() / WELTKARTE_BITMAP_BREITE
        ImageNode(
            materialLoader = materialLoader,
            bitmap = requireNotNull(bitmap),
            size = Size(x = 1f, y = hoehe),
            center = Position(),
            normal = Direction(z = 1f),
        ).apply {
            isTouchable = false
            isShadowCaster = false
            isShadowReceiver = false
            isVisible = false
            onFrame = {
                if (isVisible) {
                    val blick = drehung.value
                    if (blick != quaternion) quaternion = blick
                }
            }
        }
    }
    SideEffect {
        platz.hatTextur = true
        if (bitmap == null) {
            node.isVisible = false
        } else {
            if (node.bitmap !== bitmap) {
                node.bitmap = bitmap
                node.texture.generateMipmaps(engine)
            }
            val bisher = node.position
            if (bisher.x != position.x || bisher.y != position.y || bisher.z != position.z) {
                node.position = position
            }
            if (node.scale.x != breite) node.scale = Scale(breite)
            node.isVisible = true
        }
    }
    NodeLifecycle(node, content = null)
}
