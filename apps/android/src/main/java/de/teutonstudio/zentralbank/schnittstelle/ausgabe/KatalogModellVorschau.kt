package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import de.teutonstudio.zentralbank.spielbrett.SpielbrettModellAsset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LocalPinnableContainer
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

internal val LocalKatalogVorschau = staticCompositionLocalOf<KatalogVorschau?> { null }

/** Nur auf den Doppelseiten. Die Textur bleibt beim Wischen stehen und scrollt mit dem Text. */
internal class KatalogVorschau(liste: LazyListState, id: String, gelaende: Boolean) {
    private val geladen = mutableStateOf(false)
    val aktiv = derivedStateOf {
        if (liste.isScrollInProgress) return@derivedStateOf false
        val fenster = liste.layoutInfo
        val block = fenster.visibleItemsInfo.firstOrNull { it.key == id } ?: return@derivedStateOf false
        if (!gelaende || geladen.value) return@derivedStateOf true
        // Am Seitenrand zunächst die statische Karte zeigen, bis der größte Teil sichtbar ist.
        val oben = maxOf(fenster.viewportStartOffset, block.offset)
        val unten = minOf(fenster.viewportEndOffset, block.offset + block.size)
        unten - oben >= minOf(block.size, fenster.viewportSize.height) * 2 / 3
    }

    @Composable
    fun bereit(): Boolean {
        // Keine Szene beim Vorladen oder mitten in einer Wischbewegung anlegen.
        if (!geladen.value && !aktiv.value) return false
        if (!geladen.value) SideEffect { geladen.value = true }
        // Die höchstens sechs Szenen bleiben bis zum Verlassen des Gebäudepaars erhalten.
        val container = LocalPinnableContainer.current
        DisposableEffect(container) {
            val halt = container?.pin()
            onDispose { halt?.release() }
        }
        return true
    }
}

@Composable
internal fun KatalogModellVorschau(
    knoten: List<KatalogKnotenPlatz>,
    drehungen: KatalogDrehungen,
    breite: Dp,
    hoehe: Dp,
    hintergrund: Color,
    modifier: Modifier = Modifier,
) {
    val zellenProKnoten = remember(knoten) { knoten.associateWith { it.modellZellen() } }
    val vorschau = LocalKatalogVorschau.current
    if (vorschau != null && !vorschau.bereit()) {
        Box(modifier) {
            for (zellen in zellenProKnoten.values) for (zelle in zellen) KatalogModellErsatz(zelle)
        }
        return
    }
    val mitte = knoten.singleOrNull { it.rolle == KatalogKnotenRolle.MITTE }?.gruppe?.ziele?.single()
    val gleise = remember(mitte) { mitte?.standort?.let(::KatalogGleise) }
    fun anschluesse(zelle: KatalogModellZelle) = gleise?.takeIf { zelle.ziel == mitte }
    val assets = zellenProKnoten.values.flatten().flatMap { zelle ->
        anschluesse(zelle)?.modelle ?: listOfNotNull(zelle.ziel.eintrag.modell)
    }.toSet()
    val weltProDp = 2f / hoehe.value
    ModellSzene(assets, breite, hoehe, modifier, schrittweise = mitte != null, vorschau = vorschau, darstellung = { modelle ->
        val sockelFarbe = if (hintergrund.luminance() > 0.5f) Color(0xFF747C85) else Color(0xFF9099A3)
        val sockelMaterial = remember(materialLoader, sockelFarbe) {
            materialLoader.createColorInstance(sockelFarbe, metallic = 0f, roughness = 0.85f)
        }
        for ((platz, zellen) in zellenProKnoten) {
            zellen.forEachIndexed { index, zelle ->
                val asset = zelle.ziel.eintrag.modell ?: return@forEachIndexed
                key(platz.schluessel, index, asset) {
                    KatalogVorschauKnoten(zelle, platz.schluessel, drehungen, modelle, sockelMaterial,
                        breite, hoehe, weltProDp, anschluesse(zelle))
                }
            }
        }
    }, vordergrund = { modelle, bereit ->
        val geladen = when {
            gleise != null -> gleise.modelle.all(modelle::verfuegbar)
            mitte != null -> modelle.verfuegbar(mitte.eintrag.modell)
            else -> assets.all(modelle::verfuegbar)
        }
        for (zellen in zellenProKnoten.values) {
            for (zelle in zellen) {
                val sichtbar = if (anschluesse(zelle) != null) geladen else modelle.verfuegbar(zelle.ziel.eintrag.modell)
                if (!bereit || !sichtbar) KatalogModellErsatz(zelle)
            }
        }
        if (geladen) Box(Modifier.matchParentSize().semantics {
            contentDescription = if (mitte != null) "3D-Modell von ${mitte.eintrag.titel}"
                else "3D-Modelle der Wirtschaftsübersicht"
        })
    })
}

/** Gemeinsame orthografische Szene für Katalog und Lager. Pro Fenster nur ein Modellpool. */
@Composable
internal fun ModellSzene(
    assets: Set<SpielbrettModellAsset>,
    breite: Dp,
    hoehe: Dp,
    modifier: Modifier,
    schrittweise: Boolean = false,
    vorschau: KatalogVorschau? = null,
    darstellung: @Composable SceneScope.(SpielbrettModelle) -> Unit,
    vordergrund: @Composable BoxScope.(SpielbrettModelle, Boolean) -> Unit,
) {
    val engine = rememberSpielbrettEngine()
    val context = LocalContext.current
    val materialLoader = rememberMaterialLoader(engine)
    val modelLoader = remember(engine, context) { engine.createModelLoader(context) }
    val modelle = remember(modelLoader, materialLoader) { SpielbrettModelle(modelLoader, materialLoader) }
    DisposableEffect(engine, modelLoader, modelle) {
        onDispose {
            modelle.vorAssetFreigabeAufraeumen()
            engine.safeDestroyModelLoader(modelLoader)
        }
    }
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
    val bereit = schrittweise || assets.all(modelle::verarbeitet)
    Box(modifier) {
        val anlauf = if (vorschau != null) remember(engine) { mutableIntStateOf(2) } else null
        if (bereit) SceneView(
            modifier = Modifier.fillMaxSize(),
            surfaceType = SurfaceType.TextureSurface,
            isRendering = vorschau?.aktiv?.value ?: true,
            onFrame = {
                if (anlauf != null && anlauf.intValue > 0 && assets.all(modelle::verarbeitet)) anlauf.intValue--
            },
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
            darstellung(modelle)
        }
        vordergrund(modelle, bereit && (anlauf == null || anlauf.intValue == 0))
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
    gleise: KatalogGleise?,
) {
    val asset = zelle.ziel.eintrag.modell ?: return
    if (gleise != null && !gleise.modelle.all(modelle::verfuegbar)) return
    if (gleise == null && !modelle.verfuegbar(asset)) return
    val blick = drehungen.winkel(schluessel).value
    val fussDiagonale = sqrt(asset.breite * asset.breite + asset.tiefe * asset.tiefe)
    val sockelDurchmesser = gleise?.durchmesser ?: (fussDiagonale * 1.06f)
    val modellHoehe = gleise?.hoehe ?: asset.hoehe
    val dicke = sockelDurchmesser * 0.075f
    val bauteilHoehe = modellHoehe + dicke
    val diagonale = sqrt(sockelDurchmesser * sockelDurchmesser + bauteilHoehe * bauteilHoehe)
    val groesse = minOf(zelle.breite, zelle.hoehe).value * 0.9f
    val skala = groesse * weltProDp / diagonale
    val boden = (dicke - modellHoehe) / 2f
    Node(
        position = Position(
            (zelle.x - breite / 2).value * weltProDp,
            (hoehe / 2 - zelle.y).value * weltProDp,
            0f,
        ),
        rotation = Rotation(x = if (gleise == null) blick.neigung else (blick.neigung + 18f).coerceAtMost(80f)),
        scale = Scale(skala),
    ) {
        CylinderNode(
            radius = sockelDurchmesser / 2f, height = dicke, sideCount = 24,
            materialInstance = sockelMaterial, position = Position(y = boden - dicke / 2f),
        )
        Node(rotation = Rotation(y = blick.drehung)) {
            if (gleise != null) KatalogStandort(gleise, modelle, boden)
            else SpielbrettModellNode(modelle, asset, position = Position(y = boden))
        }
    }
}
