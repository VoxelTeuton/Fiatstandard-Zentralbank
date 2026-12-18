package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.spielbrett.*
import io.github.sceneview.SceneScope
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import kotlin.math.hypot

/** Die Drehscheibe zeigt dieselben Tore und Kaianlagen wie die Karte mit den Ertragsringen. */
internal class KatalogGleise(typ: EckGebaeudeTyp) {
    private val brett = KatalogEinzug(typ).modell(null)
    private val plan = berechneSpielbrettGeometrie(brett.hexagon).gleisplan(brett)
    val station = plan.stationen.values.single()
    val halle = requireNotNull(station.halle)
    val modelle = (listOfNotNull(halle.modell, halle.aufsatz) + station.kais.map { it.modell }).toSet()
    val durchmesser = 2.7f
    val hoehe = (halle.modell.hoehe + (halle.aufsatz?.hoehe ?: 0f)) * halle.massstab
    // Nur die freien Enden am Sockelrand kürzen. Die Gleisbögen in der Halle bleiben erhalten.
    val gleise = plan.copy(strecken = plan.strecken.mapValues { (_, strecke) ->
        strecke.copy(punkte = strecke.punkte.map { punkt ->
            val abstand = hypot(punkt.ort.x, punkt.ort.z)
            if (abstand <= 1.27f) punkt else punkt.copy(ort = punkt.ort * (1.27f / abstand))
        })
    })
    val meshes = gleise.meshes()
}

@Composable
internal fun SceneScope.KatalogStandort(gleise: KatalogGleise, modelle: SpielbrettModelle, boden: Float) {
    val station = gleise.station
    val halle = gleise.halle
    val materialien = remember(materialLoader) { SpielbrettMaterialien(materialLoader) }
    Node(position = Position(y = boden - halle.boden)) {
        gleise.meshes.forEach { (art, mesh) ->
            key(art) { AbgeschraegtesGelaendeNode(mesh, materialien.gleis(art)) }
        }
    }
    val winkel = Rotation(y = halle.drehung)
    val faktor = halle.massstab
    SpielbrettModellNode(modelle, halle.modell, Position(y = boden), winkel, Scale(faktor), station.farbe)
    halle.aufsatz?.let { aufsatz ->
        val basis = boden + halle.modell.hoehe * faktor
        SpielbrettModellNode(modelle, aufsatz, Position(y = basis), winkel, Scale(faktor), station.farbe)
        if (aufsatz == SpielbrettModellAsset.HALLE_UHRTURM) {
            Bahnhofsuhr(Position(y = basis + .123f * faktor), faktor, 10.15f, halle.drehung)
        }
    }
    for (kai in station.kais) key(kai.kante, kai.rechts) {
        val ort = kai.modellVersatz
        SpielbrettModellNode(modelle, kai.modell, Position(ort.x, boden, ort.z),
            Rotation(y = kai.drehung), Scale(kai.laengsfaktor, 1f, 1f), station.farbe)
    }
}
