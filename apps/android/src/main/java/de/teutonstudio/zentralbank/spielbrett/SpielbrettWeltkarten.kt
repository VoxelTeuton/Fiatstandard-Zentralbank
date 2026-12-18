package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.google.android.filament.View
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import dev.romainguy.kotlin.math.Quaternion
import io.github.sceneview.SceneScope
import io.github.sceneview.math.Position
import io.github.sceneview.math.Transform
import io.github.sceneview.node.CameraNode
import io.github.sceneview.utils.worldToScreen
import kotlin.math.abs

/** Die Position ist zugleich der feste Mittelpunkt und Drehpunkt über dem Gebäude. */
internal data class WeltkartenGeometrie(val position: Position, val breite: Float, val hoehe: Float)

internal data class Weltkarte(val geometrie: WeltkartenGeometrie, val inhalt: WeltkartenInhalt)

internal data class WeltkartenBildlage(val rechteck: Rect, val titelRechteck: Rect, val untereMitte: Offset, val tiefe: Float)

@Composable
internal fun SceneScope.WeltkartenNodes(
    karten: Map<KartenOrt, Weltkarte>,
    drehung: State<Quaternion>,
) {
    var bisher by remember(engine, materialLoader) { mutableStateOf(emptyList<KartenOrt?>()) }
    val plaetze = remember(bisher, karten) { weltkartenPlaetze(bisher, karten.keys) }
    SideEffect { bisher = plaetze }
    plaetze.forEachIndexed { index, ort ->
        key(index) {
            WeltkartenNode(ort?.let(karten::get), drehung)
        }
    }
}

/** Ein sichtbarer Standort behält seine Textur auch wenn andere Karten verschwinden
 * oder die Reihenfolge wechselt. Nur freie Plätze werden neu vergeben. */
internal fun weltkartenPlaetze(bisher: List<KartenOrt?>, sichtbar: Set<KartenOrt>): List<KartenOrt?> {
    val neu = sichtbar.toMutableSet()
    val plaetze = bisher.mapTo(mutableListOf()) { ort -> ort?.takeIf(neu::remove) }
    val frei = neu.iterator()
    for (i in plaetze.indices) {
        if (!frei.hasNext()) break
        if (plaetze[i] == null) plaetze[i] = frei.next()
    }
    while (frei.hasNext()) plaetze.add(frei.next())
    return plaetze
}

/** Bildrechtecke werden ausschließlich für Eingabe und Barrierefreiheit berechnet. */
internal fun projiziereWeltkarten(
    view: View,
    kamera: CameraNode,
    karten: Map<KartenOrt, Weltkarte>,
    drehung: Quaternion,
): Map<KartenOrt, WeltkartenBildlage> {
    if (karten.isEmpty()) return emptyMap()
    val ausrichtung = Transform(quaternion = drehung)
    val rechts = ausrichtung.x
    val oben = ausrichtung.y
    val nahgrenze = kamera.near
    return buildMap {
        karten.forEach { (ort, karte) ->
            val (anker, breite) = karte.geometrie
            val tiefe = -kamera.getLocalPosition(anker).z
            if (tiefe <= nahgrenze) return@forEach
            val halbBreit = breite / 2f
            val halbHoch = karte.geometrie.hoehe / 2f
            val mitte = view.worldToScreen(anker) ?: return@forEach
            val rechteMitte = view.worldToScreen(Position(
                anker.x + rechts.x * halbBreit,
                anker.y + rechts.y * halbBreit,
                anker.z + rechts.z * halbBreit,
            )) ?: return@forEach
            val untereMitte = view.worldToScreen(Position(
                anker.x - oben.x * halbHoch,
                anker.y - oben.y * halbHoch,
                anker.z - oben.z * halbHoch,
            )) ?: return@forEach
            // Beide Kanten liegen in der gleichen Bildebene. Ihre projizierten Halblängen ergeben das Rechteck.
            val radiusX = abs(rechteMitte.x - mitte.x) + abs(untereMitte.x - mitte.x)
            val radiusY = abs(rechteMitte.y - mitte.y) + abs(untereMitte.y - mitte.y)
            if (!radiusX.isFinite() || !radiusY.isFinite() || radiusX <= 0f || radiusY <= 0f) return@forEach
            val rechteck = Rect(mitte.x - radiusX, mitte.y - radiusY, mitte.x + radiusX, mitte.y + radiusY)
            val titelRechteck = rechteck.copy(bottom = rechteck.top + rechteck.height *
                WELTKARTE_TITEL_HOEHE / karte.inhalt.texturHoehe)
            put(ort, WeltkartenBildlage(rechteck, titelRechteck, Offset(untereMitte.x, untereMitte.y), tiefe))
        }
    }
}
