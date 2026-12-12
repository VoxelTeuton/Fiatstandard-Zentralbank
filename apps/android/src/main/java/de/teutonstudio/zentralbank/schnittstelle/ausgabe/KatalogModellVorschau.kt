package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.google.android.filament.Camera
import com.google.android.filament.MaterialInstance
import de.teutonstudio.zentralbank.spielbrett.SpielbrettModellNode
import de.teutonstudio.zentralbank.spielbrett.SpielbrettModelle
import de.teutonstudio.zentralbank.spielbrett.rememberSpielbrettEngine
import io.github.sceneview.RenderQuality
import io.github.sceneview.SceneScope
import io.github.sceneview.SceneView
import io.github.sceneview.SurfaceType
import io.github.sceneview.createModelLoader
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.node.CameraNode
import io.github.sceneview.rememberEnvironment
import io.github.sceneview.rememberEnvironmentLoader
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.safeDestroyModelLoader
import kotlin.math.sqrt

@Composable
internal fun KatalogModellVorschau(
    knoten: List<KatalogKnotenPlatz>,
    drehungen: KatalogDrehungen,
    breite: Dp,
    hoehe: Dp,
    hintergrund: Color,
    modifier: Modifier = Modifier,
) {
    // Alle Knoten teilen sich eine Oberfläche und einen Asset-Pool.
    val engine = rememberSpielbrettEngine()
    val context = LocalContext.current
    val materialLoader = rememberMaterialLoader(engine)
    val sockelFarbe = if (hintergrund.luminance() > 0.5f) Color(0xFF747C85) else Color(0xFF9099A3)
    val sockelMaterial = remember(materialLoader, sockelFarbe) {
        materialLoader.createColorInstance(sockelFarbe, metallic = 0f, roughness = 0.85f)
    }
    val modelLoader = remember(engine, context) { engine.createModelLoader(context) }
    val modelle = remember(modelLoader, materialLoader) { SpielbrettModelle(modelLoader, materialLoader) }
    DisposableEffect(engine, modelLoader, modelle) {
        onDispose {
            modelle.vorAssetFreigabeAufraeumen()
            engine.safeDestroyModelLoader(modelLoader)
        }
    }
    val zellenProKnoten = remember(knoten) { knoten.associateWith { it.modellZellen() } }
    val assets = zellenProKnoten.values.flatten().mapNotNull { it.ziel.eintrag.modell }.toSet()
    LaunchedEffect(modelle, assets) { modelle.laden(context, assets) }

    val umgebungsLoader = rememberEnvironmentLoader(engine)
    val umgebung = rememberEnvironment(umgebungsLoader, isOpaque = false)
    val seitenverhaeltnis = (breite.value / hoehe.value).toDouble()
    val aktuelleProjektion = rememberUpdatedState(seitenverhaeltnis)
    val kamera = remember(engine) {
        object : CameraNode(engine) {
            override fun updateProjection(focalLength: Double, near: Float, far: Float, aspect: Double) {
                val graphAspect = aktuelleProjektion.value
                camera.setProjection(Camera.Projection.ORTHO, -graphAspect, graphAspect, -1.0, 1.0, 0.1, 25.0)
            }
        }.apply { position = Position(0f, 0f, 8f) }
    }
    LaunchedEffect(kamera, seitenverhaeltnis) {
        kamera.camera.setProjection(
            Camera.Projection.ORTHO, -seitenverhaeltnis, seitenverhaeltnis, -1.0, 1.0, 0.1, 25.0,
        )
    }
    DisposableEffect(kamera) { onDispose { kamera.destroy() } }
    val mitte = knoten.single { it.rolle == KatalogKnotenRolle.MITTE }.gruppe.ziele.single().eintrag
    val geladen = modelle.verfuegbar(mitte.modell)
    val weltProDp = 2f / hoehe.value
    Box(modifier.semantics { if (geladen) contentDescription = "3D-Modell von ${mitte.titel}" }) {
        SceneView(
            modifier = Modifier.fillMaxSize(),
            surfaceType = SurfaceType.TextureSurface,
            isOpaque = false,
            engine = engine,
            modelLoader = modelLoader,
            materialLoader = materialLoader,
            environmentLoader = umgebungsLoader,
            environment = umgebung,
            cameraNode = kamera,
            renderQuality = RenderQuality.Performance,
            autoCenterContent = false,
            cameraManipulator = null,
            onGestureListener = null,
        ) {
            for ((platz, zellen) in zellenProKnoten) {
                zellen.forEachIndexed { index, zelle ->
                    val asset = zelle.ziel.eintrag.modell ?: return@forEachIndexed
                    key(platz.schluessel, index, asset) {
                        KatalogVorschauKnoten(zelle, platz.schluessel, drehungen, modelle, sockelMaterial,
                            breite, hoehe, weltProDp)
                    }
                }
            }
        }
        for (zellen in zellenProKnoten.values) {
            for (zelle in zellen) {
                if (!modelle.verfuegbar(zelle.ziel.eintrag.modell)) KatalogModellErsatz(zelle)
            }
        }
    }
}

@Composable
private fun SceneScope.KatalogVorschauKnoten(
    zelle: KatalogModellZelle,
    schluessel: String,
    drehungen: KatalogDrehungen,
    modelle: SpielbrettModelle,
    sockelMaterial: MaterialInstance,
    breite: Dp,
    hoehe: Dp,
    weltProDp: Float,
) {
    val asset = zelle.ziel.eintrag.modell ?: return
    if (!modelle.verfuegbar(asset)) return
    val blick = drehungen.winkel(schluessel).value
    val fussDiagonale = sqrt(asset.breite * asset.breite + asset.tiefe * asset.tiefe)
    val sockelDurchmesser = fussDiagonale * 1.06f
    val dicke = sockelDurchmesser * 0.075f
    val bauteilHoehe = asset.hoehe + dicke
    val diagonale = sqrt(sockelDurchmesser * sockelDurchmesser + bauteilHoehe * bauteilHoehe)
    val groesse = minOf(zelle.breite, zelle.hoehe).value * 0.9f
    val skala = groesse * weltProDp / diagonale
    val boden = (dicke - asset.hoehe) / 2f
    Node(
        position = Position(
            (zelle.x - breite / 2).value * weltProDp,
            (hoehe / 2 - zelle.y).value * weltProDp,
            0f,
        ),
        rotation = Rotation(x = blick.neigung),
        scale = Scale(skala),
    ) {
        CylinderNode(
            radius = sockelDurchmesser / 2f, height = dicke, sideCount = 24,
            materialInstance = sockelMaterial, position = Position(y = boden - dicke / 2f),
        )
        Node(rotation = Rotation(y = blick.drehung)) {
            SpielbrettModellNode(modelle, asset, position = Position(y = boden))
        }
    }
}
