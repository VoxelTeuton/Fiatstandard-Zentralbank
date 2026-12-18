package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import io.github.sceneview.SceneScope
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.math.Size

/** Maße im lokalen GLB-Koordinatensystem. Die Zeiger drehen um ihre Basis,
 * mit einem kleinen Tiefenversatz vor der jeweiligen Zifferblattfläche. */
@Composable
internal fun SceneScope.Bahnhofsuhr(
    mitte: Position,
    faktor: Float,
    stunde: Float,
    drehung: Float = 0f,
    rechteckig: Boolean = false,
) {
    val winkel = zeigerwinkel(stunde)
    val tinte = remember(materialLoader) { materialLoader.createUnlitColorInstance(Color(0xFF14232D)) }
    val laenge = if (rechteckig) .053f else .060f
    repeat(4) { seite ->
        val flaeche = when {
            !rechteckig -> .138f
            seite % 2 == 0 -> .135f
            else -> .155f
        }
        Node(position = mitte, rotation = Rotation(y = drehung + seite * 90f), scale = Scale(faktor)) {
            CubeNode(size = Size(.005f, laenge, .007f), center = Position(y = laenge * .5f),
                position = Position(x = flaeche + .010f), rotation = Rotation(x = -winkel.minuten),
                materialInstance = tinte, apply = { isShadowCaster = false; isTouchable = false })
            CubeNode(size = Size(.005f, laenge * .72f, .011f), center = Position(y = laenge * .36f),
                position = Position(x = flaeche + .004f), rotation = Rotation(x = -winkel.stunden),
                materialInstance = tinte, apply = { isShadowCaster = false; isTouchable = false })
        }
    }
}
