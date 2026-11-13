package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RohstoffKostenGrafik

import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.google.android.filament.MaterialInstance
import io.github.sceneview.SceneScope
import io.github.sceneview.SceneView
import io.github.sceneview.createEngine
import io.github.sceneview.geometries.Geometry
import io.github.sceneview.material.setColor
import io.github.sceneview.material.setMetallic
import io.github.sceneview.material.setReflectance
import io.github.sceneview.material.setRoughness
import io.github.sceneview.math.Direction
import io.github.sceneview.math.Position
import io.github.sceneview.math.Position2
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.math.Size
import io.github.sceneview.math.colorOf
import io.github.sceneview.node.GeometryNode
import io.github.sceneview.node.TextNode as SceneTextNode
import io.github.sceneview.rememberView
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberEnvironment
import io.github.sceneview.rememberEnvironmentLoader
import io.github.sceneview.rememberFillLightNode
import io.github.sceneview.rememberMainLightNode
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.utils.screenToRay
import io.github.sceneview.utils.worldToScreen
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.sin

private const val BRETT_DICKE = 0.12f
private const val WASSER_GRUND_NIVEAU = -0.04f
private const val HIMMELSRICHTUNG_ABSTAND_ZUM_WASSER = 0.065f
internal const val OBERFLAECHEN_ABSTAND = 0.004f
private const val WASSER_MINDEST_SICHTWEITE = 10_000f
private const val BRETT_RAND = 0.35f
private const val MAX_VERANKERTE_INFOKARTEN = 6
private const val KAMERA_FOKUS_HOEHE = AUFLAGEN_HOEHE * 0.2f
private const val OBJEKT_BASIS_HOEHE = AUFLAGEN_HOEHE + 0.03f
private const val HANDELSLINIEN_BASIS_HOEHE = AUFLAGEN_HOEHE - 0.04f

private val WasserFarbe = Color(0xFF1565A8)
private val NachtWasserFarbe = Color(0xFF061A31)
private val WasserRasterHell = Color(0x1A90A4AE)
private val WasserRasterDunkel = Color(0x0D90A4AE)
private val VorschauFarbe = Color(0xFF0B3D66)
private val TagesHimmelFarbe = Color(0xFF4A90D9)
private val DaemmerungsHimmelFarbe = Color(0xFF5B446A)
private val NachtHimmelFarbe = Color(0xFF020817)
private val SonnenFarbe = Color(0xFFFFD27A)
private val MondFarbe = Color(0xFFDCE8F6)
private val BrettSeitenFarbe = WasserFarbe
private val GrundFarbeHell = WasserRasterHell
private val GrundFarbeDunkel = WasserRasterDunkel

/**
 * Rendert [modell] als interaktives 3D-Spielbrett mit SceneView und Google Filament.
 *
 * Die Grundflaeche besteht aus gleichseitigen Dreiecken mit der geometrischen Hoehe 2.
 * Land wird mit abgeschraegten Kanten dargestellt; Spezialauflagen liegen auf einer getrennten
 * visuellen Ebene. Ein Finger verschiebt die Karte, zwei Finger drehen und zoomen sie.
 *
 * [betrachtungsStatus] enthaelt dieselbe Transformation, die auch die Gesten veraendern. Dadurch
 * kann die Ansicht von aussen beobachtet, ueber Schaltflaechen gesteuert oder gespeichert werden.
 * Beispiel:
 * ```kotlin
 * Spielbrett3D(
 *     modell = Spielbrett3DModell(
 *         hexagon = KartenHexagon(radius = 3),
 *         auflagen = listOf(
 *             DreieckAuflage(
 *                 DreieckPosition(0, 1, DreieckAusrichtung.UNTEN),
 *                 DreieckTyp("Gold", Color(0xFFFFC107)),
 *             ),
 *         ),
 *     ),
 *     betrachtungsStatus = rememberBetrachtungsTransformationsStatus(),
 * )
 * ```
 */
@Composable
fun Spielbrett3D(
    modell: Spielbrett3DModell,
    modifier: Modifier = Modifier,
    betrachtungsStatus: BetrachtungsTransformationsStatus =
        rememberBetrachtungsTransformationsStatus(),
    onDreieckBeruehrt: ((DreieckTreffer) -> Unit)? = null,
    statischeVorschau: Boolean = false,
    himmel: HimmelsDarstellung = HimmelsDarstellung.fuerUhrzeit(12f),
    eingabeAktiv: Boolean = true,
    bauwerkInfoFreiraum: PaddingValues = PaddingValues(),
    aufwertbareEcken: Set<KartenEcke> = emptySet(),
    aenderbareSeewege: Set<String> = emptySet(),
    beweglicheTruppen: Set<String> = emptySet(),
    beiEckgebaeudeAufwerten: ((KartenEcke) -> Unit)? = null,
    beiSeewegRouteAendern: ((String) -> Unit)? = null,
    beiTruppenBewegen: ((List<String>) -> Unit)? = null,
    beiAktivemSeeweg: ((String?) -> Unit)? = null,
) {
    if (LocalInspectionMode.current || statischeVorschau) {
        SpielbrettVorschau(
            modell = modell,
            transformation = betrachtungsStatus.transformation,
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val geometrie = remember(modell.hexagon) {
        berechneSpielbrettGeometrie(modell.hexagon)
    }
    val transformation = betrachtungsStatus.transformation
    val rasterMitte = if (modell.unbegrenztesBearbeitungsRaster) {
        geometrie.unbegrenzterTreffer(
            BrettPunkt(transformation.fokusX, transformation.fokusZ),
        )?.position
    } else {
        null
    }
    val rasterGeometrie = remember(geometrie, rasterMitte) {
        rasterMitte?.let { geometrie.rasterAusschnittUm(it) } ?: geometrie
    }
    val bauwerkHoverZiele = remember(modell, geometrie) {
        erstelleBauwerkHoverZiele(modell, geometrie)
    }
    val bauwerkIndex = remember(bauwerkHoverZiele) {
        buildMap {
            bauwerkHoverZiele.forEach { ziel ->
                if (ziel.schluessel !in this) put(ziel.schluessel, ziel)
            }
        }
    }
    var bauwerkUnterZeiger by remember(geometrie) {
        mutableStateOf<BauwerkHoverZiel?>(null)
    }
    var angehefteteBauwerke by remember(geometrie) {
        mutableStateOf<List<BauwerkHoverZiel>>(emptyList())
    }
    // Remote-Revisionen ersetzen das Modell, nicht aber lokale Kamera-, Hover-
    // oder Pin-Entscheidungen. Existiert ein Objekt weiter, erhält das Fenster
    // dabei seine neuen autoritativen Informationen; verschwindet es, schließt es.
    SideEffect {
        bauwerkUnterZeiger = bauwerkUnterZeiger?.let { vorher ->
            bauwerkIndex[vorher.schluessel]
        }
        val aktualisiert = angehefteteBauwerke.mapNotNull { vorher ->
            bauwerkIndex[vorher.schluessel]
        }
        if (aktualisiert != angehefteteBauwerke) angehefteteBauwerke = aktualisiert
    }
    val engine = rememberSpielbrettEngine()
    val view = rememberView(engine)
    val materialLoader = rememberMaterialLoader(engine)
    val modelLoader = rememberModelLoader(engine)
    val modelle = remember(modelLoader, materialLoader) { SpielbrettModelle(modelLoader, materialLoader) }
    val context = LocalContext.current
    val benoetigteModelle = remember(modell) {
        (listOf(SpielbrettModellAsset.GELAENDE_EBENE) + modell.auflagen.mapNotNull { it.typ.modellAsset } +
            modell.eckObjekte.mapNotNull { it.typ.modellAsset } +
            modell.kantenObjekte.mapNotNull { it.typ.modellAsset } +
            modell.feldObjekte.mapNotNull { it.typ.modellAsset }).toSet()
    }
    LaunchedEffect(modelle, benoetigteModelle) { modelle.laden(context, benoetigteModelle) }
    val environmentLoader = rememberEnvironmentLoader(engine)
    val environment = rememberEnvironment(environmentLoader)
    val cameraNode = rememberCameraNode(engine)
    val lichtVektor = himmel.lichtVektor()
    val sonnenHoehenAnteil = (himmel.lichtHoeheGrad / 58f).coerceIn(0f, 1f)
    val himmelsFarbe = himmel.himmelsFarbe()
    val lichtFarbe = if (himmel.mondSichtbarkeit > himmel.sonnenSichtbarkeit) {
        colorOf(Color(0xFF9CB9E8))
    } else {
        colorOf(lerp(Color(0xFFFFA45B), Color.White, sqrt(sonnenHoehenAnteil)))
    }
    val hauptlichtIntensitaet = if (himmel.mondSichtbarkeit > himmel.sonnenSichtbarkeit) {
        350f + 650f * himmel.mondSichtbarkeit
    } else {
        1_500f + 11_500f * sonnenHoehenAnteil
    }
    val mainLightNode = rememberMainLightNode(engine) {
        intensity = hauptlichtIntensitaet
        lightDirection = Direction(-lichtVektor.x, -lichtVektor.y, -lichtVektor.z)
        color = lichtFarbe
        isShadowCaster = true
    }
    val fillLightNode = rememberFillLightNode(engine) {
        intensity = if (himmel.nachtAnteil > 0f) {
            120f + 180f * himmel.nachtAnteil
        } else {
            700f + 1_300f * sonnenHoehenAnteil
        }
        lightDirection = Direction(
            lichtVektor.x * 0.6f,
            -max(lichtVektor.y, 0.25f),
            lichtVektor.z * 0.6f,
        )
    }
    var ansichtsGroesse by remember { mutableStateOf(IntSize.Zero) }
    val aktuellerBeruehrungsEmpfaenger = rememberUpdatedState(onDreieckBeruehrt)
    val aktuellerSeewegEmpfaenger = rememberUpdatedState(beiAktivemSeeweg)
    val betrachtungsGesten = remember(
        betrachtungsStatus,
        cameraNode,
        geometrie,
        modell.unbegrenztesBearbeitungsRaster,
        bauwerkHoverZiele,
    ) {
        BetrachtungsGesten(betrachtungsStatus) { x, y ->
            val strahl = cameraNode.view?.screenToRay(x, y) ?: return@BetrachtungsGesten
            val angeklicktesBauwerk = bauwerkHoverZiele.findeTreffer(
                ursprungX = strahl.origin.x,
                ursprungY = strahl.origin.y,
                ursprungZ = strahl.origin.z,
                richtungX = strahl.direction.x,
                richtungY = strahl.direction.y,
                richtungZ = strahl.direction.z,
            )
            angehefteteBauwerke = angeklicktesBauwerk
                ?.let { ziel -> bauwerkHoverZiele.angehefteteZieleFuer(ziel) }
                .orEmpty()
            aktuellerSeewegEmpfaenger.value?.invoke(angeklicktesBauwerk?.objektId)
            if (abs(strahl.direction.y) < 0.0001f) return@BetrachtungsGesten
            val faktor = -strahl.origin.y / strahl.direction.y
            if (faktor < 0f) return@BetrachtungsGesten
            val punkt = BrettPunkt(
                x = strahl.origin.x + strahl.direction.x * faktor,
                z = strahl.origin.z + strahl.direction.z * faktor,
            )
            val treffer = if (modell.unbegrenztesBearbeitungsRaster) {
                geometrie.unbegrenzterTreffer(punkt)
            } else {
                geometrie.treffer(punkt)
            }
            treffer?.let {
                aktuellerBeruehrungsEmpfaenger.value?.invoke(it)
            }
        }
    }
    val aktuelleGesten = rememberUpdatedState(betrachtungsGesten)

    val wasserMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(
            color = WasserFarbe,
            metallic = 0.08f,
            roughness = 0.28f,
        )
    }
    val sternenMaterial = remember(materialLoader) {
        materialLoader.createUnlitColorInstance(Color.White.copy(alpha = 0.001f)).apply {
            setDoubleSided(true)
        }
    }
    val sonnenMaterial = remember(materialLoader) {
        materialLoader.createUnlitColorInstance(SonnenFarbe)
    }
    val mondMaterial = remember(materialLoader) {
        materialLoader.createUnlitColorInstance(MondFarbe)
    }
    val grundMaterialien = remember(materialLoader) {
        listOf(
            materialLoader.doppelseitigesMaterial(WasserRasterHell, rauheit = 0.32f),
            materialLoader.doppelseitigesMaterial(WasserRasterDunkel, rauheit = 0.38f),
        )
    }
    val verwendeteTypen = remember(modell.auflagen) {
        modell.auflagen.map(DreieckAuflage::typ).distinct()
    }
    val brettMaterialien = remember(materialLoader) { SpielbrettMaterialien(materialLoader) }
    val auflagenMaterialien = remember(materialLoader, verwendeteTypen) {
        verwendeteTypen.associateWith(brettMaterialien::auflage)
    }
    // Verfügbarkeit ist Snapshot-State: neue Assets invalidieren die Aufteilung, Kameragesten nicht.
    val auflagenAufteilung by remember(modelle, modell.auflagen) {
        derivedStateOf { modell.auflagen.partition { modelle.verfuegbar(it.typ.modellAsset) } }
    }
    val (glbAuflagen, ersatzAuflagen) = auflagenAufteilung
    val gelaendeMeshes = remember(geometrie, ersatzAuflagen) {
        erstelleAbgeschraegteGelaendeMeshes(geometrie, ersatzAuflagen)
    }
    // Die GLB-Böden sind dünner als die bestehende Landstufe. Ein unsichtbar abgedeckter
    // Sockel schließt ihre Seiten bis zum Wasser, ohne eine zweite Geländeoberfläche zu zeichnen.
    val gelaendeSockel = remember(geometrie, glbAuflagen) {
        erstelleAbgeschraegteGelaendeMeshes(geometrie, glbAuflagen,
            oberkante = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE - MODELL_BODEN_DICKE * gelaendeModellSkalierung + 0.001f,
            bevelHoehe = 0f)
    }
    val wasserMesh = remember(geometrie, modell.auflagen, modell.zeigeWasserFlaeche) {
        if (modell.zeigeWasserFlaeche) {
            erstelleAbgeschraegtesWasserMesh(geometrie, modell.auflagen)
        } else {
            null
        }
    }
    val wasserRandMesh = remember(geometrie, modell.zeigeWasserFlaeche) {
        if (modell.zeigeWasserFlaeche) {
            erstelleAbgeschraegtenWasserRand(
                geometrie = geometrie,
                aussenY = WASSER_GRUND_NIVEAU,
            )
        } else {
            null
        }
    }
    val gebirgsPyramidenMesh = remember(geometrie, ersatzAuflagen) {
        erstelleGebirgsPyramidenMesh(geometrie, ersatzAuflagen)
    }
    val gebirgsTyp = remember(modell.auflagen) {
        modell.auflagen.firstOrNull { auflage ->
            auflage.ebene == AuflagenEbene.LAND &&
                auflage.typ.relief == DreieckRelief.GEBIRGE
        }?.typ
    }
    val objektDarstellung = remember(modell.eckObjekte, modell.kantenObjekte, modell.feldObjekte) {
        modell.objektDarstellung()
    }
    val verwendeteObjektTypen = remember(objektDarstellung) {
        (objektDarstellung.ecken.map(EckObjektAuflage::typ) +
            objektDarstellung.kanten.map(KantenObjektAuflage::typ) +
            objektDarstellung.felder.map(FeldObjektAuflage::typ)).distinct()
    }
    val landNachPosition = remember(modell.auflagen) {
        modell.auflagen.filter { it.ebene == AuflagenEbene.LAND }.associateBy { it.position }
    }
    val spezialAuflagen = remember(modell.auflagen) {
        modell.auflagen.filter { it.ebene == AuflagenEbene.SPEZIAL }
    }
    val bebauteFelder = remember(objektDarstellung) {
        objektDarstellung.felder.filter { it.typ.form != SpielObjektForm.MARKIERUNG }
            .map { it.position }.toSet()
    }
    val belegteFelder = remember(objektDarstellung) {
        objektDarstellung.felder.filter {
            it.typ.form != SpielObjektForm.MARKIERUNG || it.typ.modellAsset?.istVorkommen == true
        }.map { it.position }.toSet()
    }
    val rasterMeshes = remember(rasterGeometrie, modell.zeigeBearbeitungsRaster) {
        if (modell.zeigeBearbeitungsRaster) erstelleBearbeitungsRasterMeshes(rasterGeometrie)
        else emptyList()
    }
    val objektMaterialien = remember(materialLoader, verwendeteObjektTypen) {
        verwendeteObjektTypen.associateWith(brettMaterialien::objekt)
    }
    val verwaltungsKernMaterialien = remember(materialLoader, verwendeteObjektTypen) {
        verwendeteObjektTypen
            .filter(SpielObjektTyp::istVerwaltungsstandort)
            .associateWith(brettMaterialien::kern)
    }
    val verwaltungsHaloMaterialien = remember(materialLoader, verwendeteObjektTypen) {
        verwendeteObjektTypen
            .filter(SpielObjektTyp::istVerwaltungsstandort)
            .associateWith(brettMaterialien::halo)
    }

    SideEffect {
        environment.skybox?.setColor(colorOf(himmelsFarbe).toFloatArray())
        environment.indirectLight?.intensity = if (himmel.nachtAnteil > 0f) {
            500f + 700f * (1f - himmel.nachtAnteil)
        } else {
            3_000f + 7_000f * sonnenHoehenAnteil
        }
        wasserMaterial.setColor(lerp(WasserFarbe, NachtWasserFarbe, himmel.nachtAnteil))
        wasserMaterial.setMetallic(0.08f + 0.52f * himmel.nachtAnteil)
        wasserMaterial.setRoughness(0.28f - 0.15f * himmel.nachtAnteil)
        wasserMaterial.setReflectance(0.45f + 0.4f * himmel.nachtAnteil)
        sternenMaterial.setColor(Color.White.copy(alpha = 0.92f * himmel.sterneSichtbarkeit))
        brettMaterialien.aktualisiereNacht(himmel.nachtAnteil)
    }

    val szenengroesse = max(
        max(geometrie.breite, geometrie.tiefe),
        if (modell.unbegrenztesBearbeitungsRaster) 24f else 0f,
    )
    val richtungsGroesse = (szenengroesse * 0.08f).coerceIn(0.75f, 1.25f)
    val richtungsAbstand = richtungsGroesse * 0.65f + WASSER_BEVEL_BREITE
    val (brettMinX, brettMaxX, brettMinZ, brettMaxZ) = remember(geometrie) {
        listOf(
            geometrie.dreiecke.minOf { it.ecken.minOf(BrettPunkt::x) },
            geometrie.dreiecke.maxOf { it.ecken.maxOf(BrettPunkt::x) },
            geometrie.dreiecke.minOf { it.ecken.minOf(BrettPunkt::z) },
            geometrie.dreiecke.maxOf { it.ecken.maxOf(BrettPunkt::z) },
        )
    }
    val brettMitteX = (brettMinX + brettMaxX) / 2f
    val brettMitteZ = (brettMinZ + brettMaxZ) / 2f
    val richtungsPositionen = remember(
        brettMinX,
        brettMaxX,
        brettMinZ,
        brettMaxZ,
        richtungsAbstand,
    ) {
        listOf(
            "N" to Position(x = brettMitteX, z = brettMinZ - richtungsAbstand),
            "O" to Position(x = brettMaxX + richtungsAbstand, z = brettMitteZ),
            "S" to Position(x = brettMitteX, z = brettMaxZ + richtungsAbstand),
            "W" to Position(x = brettMinX - richtungsAbstand, z = brettMitteZ),
        )
    }
    val richtungsBitmaps = remember {
        listOf("N", "O", "S", "W").associateWith { richtung ->
            SceneTextNode.renderTextBitmap(
                text = richtung,
                fontSize = 176f,
                textColor = if (richtung == "N") {
                    0xFFD32F2F.toInt()
                } else {
                    android.graphics.Color.WHITE
                },
                backgroundColor = android.graphics.Color.TRANSPARENT,
                bitmapWidth = 256,
                bitmapHeight = 256,
            )
        }
    }
    val himmelsRadius = max(szenengroesse * 3.2f, 32f)
    val sternenMesh = remember(himmelsRadius) {
        erstelleSternenhimmelMesh(himmelsRadius)
    }
    val wasserAusdehnung = max(szenengroesse * 64f, WASSER_MINDEST_SICHTWEITE)
    val wasserGrundPfad = remember(geometrie, wasserRandMesh, wasserAusdehnung) {
        val halbeAusdehnung = wasserAusdehnung / 2f
        val aussenKontur = listOf(
            Position2(x = -halbeAusdehnung, y = halbeAusdehnung),
            Position2(x = halbeAusdehnung, y = halbeAusdehnung),
            Position2(x = halbeAusdehnung, y = -halbeAusdehnung),
            Position2(x = -halbeAusdehnung, y = -halbeAusdehnung),
        )
        val brettAussparung = (wasserRandMesh?.aussenKontur ?: geometrie.aussenKontur())
            .map { punkt ->
                Position2(x = punkt.x, y = -punkt.z)
            }
        aussenKontur + brettAussparung
    }
    val kameraAbstand = szenengroesse * 1.15f + AUFLAGEN_HOEHE * 2f
    val kameraDistanz = kameraAbstand / transformation.zoom
    val azimut = Math.toRadians(transformation.azimutGrad.toDouble())
    val neigung = Math.toRadians(transformation.neigungGrad.toDouble())
    val horizontalerAbstand = kameraDistanz * cos(neigung).toFloat()
    val fokusPosition = Position(
        x = transformation.fokusX,
        y = KAMERA_FOKUS_HOEHE,
        z = transformation.fokusZ,
    )
    val kameraPosition = Position(
        x = fokusPosition.x + horizontalerAbstand * sin(azimut).toFloat(),
        y = fokusPosition.y + kameraDistanz * sin(neigung).toFloat(),
        z = fokusPosition.z + horizontalerAbstand * cos(azimut).toFloat(),
    )
    val himmelskoerperPosition = Position(
        x = fokusPosition.x + lichtVektor.x * himmelsRadius * 0.88f,
        y = fokusPosition.y + lichtVektor.y * himmelsRadius * 0.88f,
        z = fokusPosition.z + lichtVektor.z * himmelsRadius * 0.88f,
    )
    val sichtbareBauwerkInfos = angehefteteBauwerke.ifEmpty {
        listOfNotNull(bauwerkUnterZeiger)
    }
    val verankerteInfos = if (sichtbareBauwerkInfos.size > MAX_VERANKERTE_INFOKARTEN) emptyList() else sichtbareBauwerkInfos
    // Erst die Info-Ebene liest diesen State. Ihre Frame-Updates bauen die Szene nicht neu auf.
    val bauwerkInfoPositionen = remember {
        mutableStateOf<Map<String, Offset>>(emptyMap())
    }

    SideEffect {
        cameraNode.position = kameraPosition
        cameraNode.lookAt(targetWorldPosition = fokusPosition, smooth = false)
    }

    Box(modifier = modifier.fillMaxSize()) {
        SceneView(
            modifier = Modifier
                .matchParentSize()
                .onSizeChanged { groesse -> ansichtsGroesse = groesse }
                .pointerInput(bauwerkHoverZiele, cameraNode) {
                    awaitPointerEventScope {
                        while (true) {
                            val ereignis = awaitPointerEvent(PointerEventPass.Initial)
                            val aenderung = ereignis.changes.firstOrNull()
                            when (ereignis.type) {
                                PointerEventType.Exit -> {
                                    bauwerkUnterZeiger = null
                                    if (angehefteteBauwerke.isEmpty()) {
                                        aktuellerSeewegEmpfaenger.value?.invoke(null)
                                    }
                                }
                                PointerEventType.Enter,
                                PointerEventType.Move -> if (
                                    aenderung?.type == PointerType.Mouse ||
                                    aenderung?.type == PointerType.Stylus
                                ) {
                                    val strahl = cameraNode.view?.screenToRay(
                                        aenderung.position.x,
                                        aenderung.position.y,
                                    )
                                    bauwerkUnterZeiger = strahl?.let { aktuellerStrahl ->
                                        bauwerkHoverZiele.findeTreffer(
                                            ursprungX = aktuellerStrahl.origin.x,
                                            ursprungY = aktuellerStrahl.origin.y,
                                            ursprungZ = aktuellerStrahl.origin.z,
                                            richtungX = aktuellerStrahl.direction.x,
                                            richtungY = aktuellerStrahl.direction.y,
                                            richtungZ = aktuellerStrahl.direction.z,
                                        )
                                    }
                                    if (angehefteteBauwerke.isEmpty()) {
                                        aktuellerSeewegEmpfaenger.value
                                            ?.invoke(bauwerkUnterZeiger?.objektId)
                                    }
                                }
                            }
                        }
                    }
                }
                .semantics {
                    contentDescription =
                        "Hexagonales 3D-Spielbrett mit ${modell.hexagon.anzahlFelder} " +
                            "Dreiecken und ${modell.auflagen.size} Auflagen"
                },
            engine = engine,
            view = view,
            materialLoader = materialLoader,
            modelLoader = modelLoader,
            environmentLoader = environmentLoader,
            environment = environment,
            mainLightNode = mainLightNode,
            fillLightNode = fillLightNode,
            cameraNode = cameraNode,
            cameraManipulator = null,
            onGestureListener = null,
            onTouchEvent = { ereignis, _ ->
                if (eingabeAktiv) {
                    aktuelleGesten.value.verarbeite(
                        ereignis = ereignis,
                        ansichtsGroesse = ansichtsGroesse,
                        szenengroesse = szenengroesse,
                    )
                } else {
                    true
                }
            },
            onFrame = {
                val neuePositionen = cameraNode.view?.let { ansicht ->
                    verankerteInfos.mapNotNull { ziel ->
                        ansicht.worldToScreen(ziel.infoPosition)?.let { position ->
                            ziel.schluessel to Offset(position.x, position.y)
                        }
                    }.toMap()
                }.orEmpty()
                if (bauwerkInfoPositionen.value != neuePositionen) {
                    bauwerkInfoPositionen.value = neuePositionen
                }
            },
            autoCenterContent = false,
        ) {
            SternenhimmelNode(
                meshDaten = sternenMesh,
                materialInstance = sternenMaterial,
                position = Position(x = fokusPosition.x, z = fokusPosition.z),
            )
            if (himmel.sonnenSichtbarkeit > 0.01f) {
                SphereNode(
                    radius = himmelsRadius * 0.022f,
                    stacks = 10,
                    slices = 14,
                    materialInstance = sonnenMaterial,
                    position = himmelskoerperPosition,
                )
            }
            if (himmel.mondSichtbarkeit > 0.01f) {
                SphereNode(
                    radius = himmelsRadius * 0.018f,
                    stacks = 10,
                    slices = 14,
                    materialInstance = mondMaterial,
                    position = himmelskoerperPosition,
                )
            }

            if (modell.zeigeWasserFlaeche) {
                ShapeNode(
                    polygonPath = wasserGrundPfad,
                    polygonHoles = listOf(4),
                    normal = Direction(z = 1f),
                    materialInstance = wasserMaterial,
                    position = Position(y = WASSER_GRUND_NIVEAU),
                    rotation = Rotation(x = -90f),
                )
                wasserRandMesh?.let { randDaten ->
                    key("wasser-hexagon-bevel") {
                        AbgeschraegtesGelaendeNode(
                            meshDaten = randDaten.mesh,
                            materialInstance = wasserMaterial,
                        )
                    }
                }
                wasserMesh?.let { meshDaten ->
                    key("abgeschraegtes-wasser") {
                        AbgeschraegtesGelaendeNode(
                            meshDaten = meshDaten,
                            materialInstance = wasserMaterial,
                        )
                    }
                }
                richtungsPositionen.forEach { (richtung, position) ->
                    key("himmelsrichtung", richtung) {
                        ImageNode(
                            bitmap = richtungsBitmaps.getValue(richtung),
                            size = Size(x = richtungsGroesse, z = richtungsGroesse),
                            normal = Direction(y = 1f),
                            position = position.copy(
                                y = WASSER_GRUND_NIVEAU + HIMMELSRICHTUNG_ABSTAND_ZUM_WASSER,
                            ),
                            rotation = Rotation(y = transformation.azimutGrad),
                        )
                    }
                }
            }

            rasterMeshes.forEachIndexed { index, mesh ->
                key("bearbeitungsraster", index) {
                    AbgeschraegtesGelaendeNode(mesh, grundMaterialien[index])
                }
            }

            LandModellNodes(geometrie, landNachPosition, belegteFelder, modelle, gelaendeModellSkalierung)

            gelaendeSockel.forEach { (typ, meshDaten) ->
                key("gelaende-sockel", typ) {
                    AbgeschraegtesGelaendeNode(meshDaten, auflagenMaterialien.getValue(typ))
                }
            }
            gelaendeMeshes.forEach { (typ, meshDaten) ->
                key("abgeschraegtes-gelaende", typ) {
                    AbgeschraegtesGelaendeNode(
                        meshDaten = meshDaten,
                        materialInstance = auflagenMaterialien.getValue(typ),
                    )
                }
            }

            if (gebirgsPyramidenMesh != null && gebirgsTyp != null) {
                key("gebirgs-pyramiden") {
                    AbgeschraegtesGelaendeNode(
                        meshDaten = gebirgsPyramidenMesh,
                        materialInstance = auflagenMaterialien.getValue(gebirgsTyp),
                    )
                }
            }

            spezialAuflagen.forEach { auflage ->
                key(auflage.position, auflage.ebene) {
                    val grundDreieck = geometrie.dreieck(auflage.position)
                    CylinderNode(
                        radius = AUFLAGEN_RADIUS,
                        height = SPEZIAL_AUFLAGEN_HOEHE,
                        sideCount = 3,
                        materialInstance = auflagenMaterialien.getValue(auflage.typ),
                        position = Position(
                            x = grundDreieck.mittelpunkt.x,
                            y = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE +
                                SPEZIAL_AUFLAGEN_HOEHE / 2f,
                            z = grundDreieck.mittelpunkt.z,
                        ),
                        rotation = Rotation(
                            y = when (auflage.position.ausrichtung) {
                                DreieckAusrichtung.OBEN -> 90f
                                DreieckAusrichtung.UNTEN -> -90f
                            },
                        ),
                    )
                }
            }

            BrettObjektNodes(objektDarstellung, geometrie, modelle, objektMaterialien, bebauteFelder,
                himmel.nachtAnteil, verwaltungsKernMaterialien, verwaltungsHaloMaterialien)
        }
        // Nach SceneView anwenden: dessen initiales Qualitätsprofil überschreibt View-Optionen.
        // Das Brett braucht keine bildschirmweiten SSAO-/Bloom-Pässe; Schatten bleiben erhalten.
        LaunchedEffect(view) {
            view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply { enabled = false }
            view.bloomOptions = view.bloomOptions.apply { enabled = false }
        }
        BauwerkInfoEbene(
            ziele = sichtbareBauwerkInfos,
            positionen = bauwerkInfoPositionen,
            ansichtsGroesse = ansichtsGroesse,
            freiraum = bauwerkInfoFreiraum,
            aufwertbareEcken = aufwertbareEcken,
            aenderbareSeewege = aenderbareSeewege,
            beweglicheTruppen = beweglicheTruppen,
            beiEckgebaeudeAufwerten = beiEckgebaeudeAufwerten,
            beiSeewegRouteAendern = beiSeewegRouteAendern,
            beiTruppenBewegen = beiTruppenBewegen?.let { empfaenger ->
                { ids ->
                    angehefteteBauwerke = emptyList()
                    bauwerkUnterZeiger = null
                    empfaenger(ids)
                }
            },
            beiSchliessen = { angehefteteBauwerke = emptyList(); bauwerkUnterZeiger = null },
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Composable
internal fun BauwerkInfoEbene(
    ziele: List<BauwerkHoverZiel>,
    positionen: State<Map<String, Offset>>,
    ansichtsGroesse: IntSize,
    freiraum: PaddingValues,
    aufwertbareEcken: Set<KartenEcke>,
    aenderbareSeewege: Set<String>,
    beweglicheTruppen: Set<String>,
    beiEckgebaeudeAufwerten: ((KartenEcke) -> Unit)?,
    beiSeewegRouteAendern: ((String) -> Unit)?,
    beiTruppenBewegen: ((List<String>) -> Unit)?,
    beiSchliessen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dichte = LocalDensity.current
    val layoutRichtung = LocalLayoutDirection.current
    val systemFreiraum = WindowInsets.safeDrawing.asPaddingValues()
    val randPixel = with(dichte) { 8.dp.toPx() }
    val sicherheitsBereich = BauwerkInfoSicherheitsBereich(
        links = max(
            randPixel,
            max(
                with(dichte) { freiraum.calculateLeftPadding(layoutRichtung).toPx() },
                with(dichte) { systemFreiraum.calculateLeftPadding(layoutRichtung).toPx() },
            ),
        ),
        oben = max(
            randPixel,
            max(
                with(dichte) { freiraum.calculateTopPadding().toPx() },
                with(dichte) { systemFreiraum.calculateTopPadding().toPx() },
            ),
        ),
        rechts = max(
            randPixel,
            max(
                with(dichte) { freiraum.calculateRightPadding(layoutRichtung).toPx() },
                with(dichte) { systemFreiraum.calculateRightPadding(layoutRichtung).toPx() },
            ),
        ),
        unten = max(
            randPixel,
            max(
                with(dichte) { freiraum.calculateBottomPadding().toPx() },
                with(dichte) { systemFreiraum.calculateBottomPadding().toPx() },
            ),
        ),
    )
    val verfuegbareBreitePixel = (
        ansichtsGroesse.width - sicherheitsBereich.links - sicherheitsBereich.rechts
        ).coerceAtLeast(0f)
    val verfuegbareHoehePixel = (
        ansichtsGroesse.height - sicherheitsBereich.oben - sicherheitsBereich.unten
        ).coerceAtLeast(0f)
    val kartenBreitePixel = min(
        with(dichte) { 300.dp.toPx() },
        verfuegbareBreitePixel,
    )
    var kartenGroessen by remember {
        mutableStateOf<Map<String, IntSize>>(emptyMap())
    }
    if (kartenBreitePixel <= 0f || verfuegbareHoehePixel <= 0f) return
    val kartenBreite = with(dichte) { kartenBreitePixel.toDp() }
    val maximaleKartenHoehe = with(dichte) { verfuegbareHoehePixel.toDp() }

    val zustand = rememberSaveableStateHolder()
    val zieleNachSchluessel = remember(ziele) { ziele.associateBy { it.schluessel } }
    val schluessel = zieleNachSchluessel.keys
    val truppenAuswahlen = remember { mutableStateMapOf<String, TruppenInfoAuswahl>() }
    var letzteSchluessel by remember { mutableStateOf(emptySet<String>()) }
    SideEffect {
        truppenAuswahlen.entries.removeAll { (key, auswahl) ->
            auswahl.ids != zieleNachSchluessel[key]?.objektIds?.filter { it in beweglicheTruppen }
        }
        if (letzteSchluessel != schluessel) {
            (letzteSchluessel - schluessel).forEach(zustand::removeState)
            kartenGroessen = kartenGroessen.filterKeys { it in schluessel }
            letzteSchluessel = schluessel
        }
    }
    if (ziele.size > MAX_VERANKERTE_INFOKARTEN) {
        val liste = rememberLazyListState()
        LaunchedEffect(ziele.firstOrNull()?.schluessel) { liste.scrollToItem(0) }
        Box(modifier = modifier) {
            Surface(modifier = Modifier.width(kartenBreite).heightIn(max = maximaleKartenHoehe)
                .offset { IntOffset((ansichtsGroesse.width - sicherheitsBereich.rechts - kartenBreitePixel).roundToInt(),
                    sicherheitsBereich.oben.roundToInt()) },
                shape = MaterialTheme.shapes.medium, shadowElevation = 10.dp) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("${ziele.size} Objektdetails", modifier = Modifier.weight(1f))
                        TextButton(onClick = beiSchliessen) { Text("Schließen") }
                    }
                    LazyColumn(state = liste, modifier = Modifier.weight(1f)
                        .semantics { contentDescription = "Angeheftete Objektdetails" },
                        contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ziele, key = { it.schluessel }) { ziel ->
                            zustand.SaveableStateProvider(ziel.schluessel) {
                                BauwerkInfoKarte(
                                    ziel, aufwertbareEcken, aenderbareSeewege, beweglicheTruppen,
                                    beiEckgebaeudeAufwerten, beiSeewegRouteAendern, beiTruppenBewegen,
                                    Modifier.fillMaxWidth().heightIn(max = maximaleKartenHoehe),
                                    truppenAuswahlen[ziel.schluessel],
                                    { truppenAuswahlen[ziel.schluessel] = it })
                            }
                        }
                    }
                }
            }
        }
        return
    }
    Box(modifier = modifier) {
        ziele.forEach { ziel ->
            val position = positionen.value[ziel.schluessel] ?: return@forEach
            key("bauwerk-info-karte", ziel.schluessel) {
                val kartenGroesse = kartenGroessen[ziel.schluessel] ?: IntSize.Zero
                zustand.SaveableStateProvider(ziel.schluessel) {
                    BauwerkInfoKarte(
                        ziel = ziel, aufwertbareEcken = aufwertbareEcken,
                        aenderbareSeewege = aenderbareSeewege, beweglicheTruppen = beweglicheTruppen,
                        beiEckgebaeudeAufwerten = beiEckgebaeudeAufwerten,
                        beiSeewegRouteAendern = beiSeewegRouteAendern, beiTruppenBewegen = beiTruppenBewegen,
                        truppenAuswahl = truppenAuswahlen[ziel.schluessel],
                        beiTruppenAuswahl = { truppenAuswahlen[ziel.schluessel] = it },
                        modifier = Modifier
                            .width(kartenBreite)
                            .heightIn(max = maximaleKartenHoehe)
                            .onSizeChanged { neueGroesse ->
                                if (kartenGroessen[ziel.schluessel] != neueGroesse) {
                                    kartenGroessen = kartenGroessen +
                                        (ziel.schluessel to neueGroesse)
                                }
                            }
                            .offset {
                                begrenzeBauwerkInfoPosition(
                                    anker = position,
                                    kartenGroesse = kartenGroesse,
                                    ansichtsGroesse = ansichtsGroesse,
                                    sicherheitsBereich = sicherheitsBereich,
                                )
                            },
                    )
                }
            }
        }
    }
}

private data class TruppenInfoAuswahl(val ids: List<String>, val anzahl: Int)

@Composable
private fun BauwerkInfoKarte(
    ziel: BauwerkHoverZiel,
    aufwertbareEcken: Set<KartenEcke>,
    aenderbareSeewege: Set<String>,
    beweglicheTruppen: Set<String>,
    beiEckgebaeudeAufwerten: ((KartenEcke) -> Unit)?,
    beiSeewegRouteAendern: ((String) -> Unit)?,
    beiTruppenBewegen: ((List<String>) -> Unit)?,
    modifier: Modifier,
    truppenAuswahl: TruppenInfoAuswahl?,
    beiTruppenAuswahl: (TruppenInfoAuswahl) -> Unit,
) {
    val scrollStatus = rememberScrollState()
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = ziel.typ.farbe.copy(alpha = 0.96f),
        contentColor = if (ziel.typ.farbe.luminance() > 0.48f) {
            Color.Black
        } else {
            Color.White
        },
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(scrollStatus)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = "Objektdetails",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            val infos = ziel.typ.infos.ifEmpty {
                listOf(SpielObjektInfoEintrag("Gebäude", ziel.typ.name))
            }
            infos.forEach { info ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = info.bezeichnung,
                        modifier = Modifier.width(104.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = info.wert, style = MaterialTheme.typography.bodyMedium)
                        info.rohstoffMengen?.let { RohstoffKostenGrafik(it) }
                    }
                }
            }
            ziel.ecke?.takeIf { ecke -> ecke in aufwertbareEcken }?.let { ecke ->
                Button(
                    onClick = { beiEckgebaeudeAufwerten?.invoke(ecke) },
                    enabled = beiEckgebaeudeAufwerten != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Aufwerten")
                }
            }
            ziel.objektId?.takeIf { id -> id in aenderbareSeewege }?.let { id ->
                Button(
                    onClick = { beiSeewegRouteAendern?.invoke(id) },
                    enabled = beiSeewegRouteAendern != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Route ändern")
                }
            }
            val beweglicheIds = ziel.objektIds.filter { id ->
                id in beweglicheTruppen
            }
            if (beweglicheIds.isNotEmpty() && beiTruppenBewegen != null) {
                val anzahl = truppenAuswahl?.takeIf { it.ids == beweglicheIds }?.anzahl
                    ?.coerceIn(1, beweglicheIds.size) ?: beweglicheIds.size
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { beiTruppenAuswahl(TruppenInfoAuswahl(beweglicheIds, anzahl - 1)) },
                        enabled = anzahl > 1,
                    ) { Text("−") }
                    Text("$anzahl von ${beweglicheIds.size}")
                    TextButton(
                        onClick = { beiTruppenAuswahl(TruppenInfoAuswahl(beweglicheIds, anzahl + 1)) },
                        enabled = anzahl < beweglicheIds.size,
                    ) { Text("+") }
                }
                Button(
                    onClick = { beiTruppenBewegen(beweglicheIds.take(anzahl)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (anzahl == 1) "1 Truppe bewegen" else "$anzahl Truppen bewegen")
                }
            }
        }
    }
}

internal data class BauwerkInfoSicherheitsBereich(
    val links: Float,
    val oben: Float,
    val rechts: Float,
    val unten: Float,
)

internal fun begrenzeBauwerkInfoPosition(
    anker: Offset,
    kartenGroesse: IntSize,
    ansichtsGroesse: IntSize,
    sicherheitsBereich: BauwerkInfoSicherheitsBereich,
): IntOffset {
    val maximaleXPosition = (
        ansichtsGroesse.width - kartenGroesse.width - sicherheitsBereich.rechts
        ).coerceAtLeast(sicherheitsBereich.links)
    val maximaleYPosition = (
        ansichtsGroesse.height - kartenGroesse.height - sicherheitsBereich.unten
        ).coerceAtLeast(sicherheitsBereich.oben)
    return IntOffset(
        x = (anker.x - kartenGroesse.width / 2f)
            .coerceIn(sicherheitsBereich.links, maximaleXPosition)
            .roundToInt(),
        y = (anker.y - kartenGroesse.height - 8f)
            .coerceIn(sicherheitsBereich.oben, maximaleYPosition)
            .roundToInt(),
    )
}

private fun HimmelsDarstellung.himmelsFarbe(): Color = if (nachtAnteil > 0f) {
    lerp(DaemmerungsHimmelFarbe, NachtHimmelFarbe, nachtAnteil)
} else {
    val tagesHelligkeit = sqrt((lichtHoeheGrad / 22f).coerceIn(0f, 1f))
    lerp(DaemmerungsHimmelFarbe, TagesHimmelFarbe, tagesHelligkeit)
}

private fun erstelleSternenhimmelMesh(radius: Float): GelaendeMeshDaten {
    val ecken = mutableListOf<GelaendeMeshEcke>()
    val indizes = mutableListOf<Int>()
    repeat(72) { index ->
        val azimutAnteil = ((index + 1) * 0.61803398875f) % 1f
        val hoehenAnteil = ((index + 1) * 0.754877666f) % 1f
        val azimut = 2.0 * Math.PI * azimutAnteil
        val hoehe = Math.toRadians((12f + 68f * hoehenAnteil).toDouble())
        val cosHoehe = cos(hoehe).toFloat()
        val richtung = GelaendeMeshVektor(
            x = sin(azimut).toFloat() * cosHoehe,
            y = sin(hoehe).toFloat(),
            z = -cos(azimut).toFloat() * cosHoehe,
        )
        val rechts = GelaendeMeshVektor(
            x = cos(azimut).toFloat(),
            y = 0f,
            z = sin(azimut).toFloat(),
        )
        val oben = GelaendeMeshVektor(
            x = -sin(azimut).toFloat() * sin(hoehe).toFloat(),
            y = cosHoehe,
            z = cos(azimut).toFloat() * sin(hoehe).toFloat(),
        )
        val mitte = richtung * radius
        val groesse = radius * (0.0018f + 0.0016f * ((index * 37) % 11) / 10f)
        val basis = ecken.size
        val normale = richtung * -1f
        listOf(
            mitte - rechts * groesse - oben * groesse,
            mitte + rechts * groesse - oben * groesse,
            mitte + rechts * groesse + oben * groesse,
            mitte - rechts * groesse + oben * groesse,
        ).forEach { position -> ecken += GelaendeMeshEcke(position, normale) }
        indizes += listOf(basis, basis + 1, basis + 2, basis, basis + 2, basis + 3)
    }
    return GelaendeMeshDaten(ecken, indizes)
}

private operator fun GelaendeMeshVektor.times(faktor: Float) = GelaendeMeshVektor(
    x = x * faktor,
    y = y * faktor,
    z = z * faktor,
)

private operator fun GelaendeMeshVektor.plus(anderer: GelaendeMeshVektor) = GelaendeMeshVektor(
    x = x + anderer.x,
    y = y + anderer.y,
    z = z + anderer.z,
)

private operator fun GelaendeMeshVektor.minus(anderer: GelaendeMeshVektor) = GelaendeMeshVektor(
    x = x - anderer.x,
    y = y - anderer.y,
    z = z - anderer.z,
)

@SuppressLint("RestrictedApi")
@Composable
private fun SceneScope.SternenhimmelNode(
    meshDaten: GelaendeMeshDaten,
    materialInstance: MaterialInstance,
    position: Position,
) {
    val node = remember(engine, meshDaten, materialInstance) {
        val geometrie = Geometry.Builder()
            .vertices(
                meshDaten.ecken.map { ecke ->
                    Geometry.Vertex(
                        position = Position(
                            x = ecke.position.x,
                            y = ecke.position.y,
                            z = ecke.position.z,
                        ),
                        normal = Direction(
                            x = ecke.normale.x,
                            y = ecke.normale.y,
                            z = ecke.normale.z,
                        ),
                    )
                },
            )
            .indices(meshDaten.indizes)
            .build(engine)
        GeometryNode(engine, geometrie, materialInstance)
    }
    SideEffect { node.position = position }
    NodeLifecycle(node, content = null)
}

@SuppressLint("RestrictedApi")
@Composable
private fun SceneScope.AbgeschraegtesGelaendeNode(
    meshDaten: GelaendeMeshDaten,
    materialInstance: MaterialInstance,
) {
    val node = remember(engine, meshDaten, materialInstance) {
        val geometrie = Geometry.Builder()
            .vertices(
                meshDaten.ecken.map { ecke ->
                    Geometry.Vertex(
                        position = Position(
                            x = ecke.position.x,
                            y = ecke.position.y,
                            z = ecke.position.z,
                        ),
                        normal = Direction(
                            x = ecke.normale.x,
                            y = ecke.normale.y,
                            z = ecke.normale.z,
                        ),
                    )
                },
            )
            .indices(meshDaten.indizes)
            .build(engine)
        GeometryNode(
            engine = engine,
            geometry = geometrie,
            materialInstance = materialInstance,
        )
    }
    NodeLifecycle(node, content = null)
}

private data class ObjektAbmessungen(
    val radius: Float,
    val hoehe: Float,
    val seiten: Int,
)

internal data class BauwerkHoverZiel(
    val schluessel: String,
    val typ: SpielObjektTyp,
    val trefferAnfang: Position,
    val trefferEnde: Position,
    val trefferRadius: Float,
    val prioritaet: Int,
    val infoPosition: Position,
    val ecke: KartenEcke? = null,
    val kante: KartenKante? = null,
    val objektId: String? = null,
    val objektIds: List<String> = emptyList(),
) {
    fun trefferWertung(
        ursprungX: Float,
        ursprungY: Float,
        ursprungZ: Float,
        richtungX: Float,
        richtungY: Float,
        richtungZ: Float,
    ): Float? {
        val abstandQuadrat = quadratischerAbstandZwischenStrahlUndStrecke(
            ursprungX = ursprungX,
            ursprungY = ursprungY,
            ursprungZ = ursprungZ,
            richtungX = richtungX,
            richtungY = richtungY,
            richtungZ = richtungZ,
            anfang = trefferAnfang,
            ende = trefferEnde,
        )
        val radiusQuadrat = trefferRadius * trefferRadius
        return if (abstandQuadrat <= radiusQuadrat) {
            abstandQuadrat / radiusQuadrat
        } else {
            null
        }
    }
}

@Composable
private fun SceneScope.BewegtesFrachtschiffNode(
    objekt: KantenObjektAuflage,
    geometrie: SpielbrettGeometrie,
    materialInstance: MaterialInstance,
    modelle: SpielbrettModelle,
) {
    val routenPunkte = remember(objekt.bewegungsRoute, objekt.routenStart, geometrie) {
        objekt.ermittleRoutenPunkte(geometrie)
    }
    if (routenPunkte.size < 2) return
    val uebergang = rememberInfiniteTransition(label = "Frachtschiff ${objekt.objektId}")
    val phase by uebergang.animateFloat(
        initialValue = 0f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = (objekt.bewegungsRoute.size * 2_400).coerceIn(2_400, 24_000),
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "Pendelweg",
    )
    val fortschritt = if (phase <= 1f) phase else 2f - phase
    val skalierterFortschritt = fortschritt * (routenPunkte.size - 1)
    val segmentIndex = min(skalierterFortschritt.toInt(), routenPunkte.size - 2)
    val segmentFortschritt = skalierterFortschritt - segmentIndex
    val anfang = routenPunkte[segmentIndex]
    val ende = routenPunkte[segmentIndex + 1]
    val deltaX = ende.x - anfang.x
    val deltaZ = ende.z - anfang.z
    val asset = objekt.typ.modellAsset
    val faktor = if (asset != null) 0.65f / asset.breite else 1f
    if (!SpielbrettModellNode(
        modelle, asset,
        position = Position(anfang.x + deltaX * segmentFortschritt, WASSER_DREIECK_HOEHE, anfang.z + deltaZ * segmentFortschritt),
        rotation = Rotation(y = -Math.toDegrees(atan2(deltaZ, deltaX).toDouble()).toFloat() + if (phase > 1f) 180f else 0f),
        scale = Scale(faktor), farbe = objekt.typ.farbe,
    )) {
        CubeNode(
            size = Size(x = 0.34f, y = 0.12f, z = 0.16f),
            materialInstance = materialInstance,
            position = Position(
                x = anfang.x + deltaX * segmentFortschritt,
                y = OBJEKT_BASIS_HOEHE + 0.16f,
                z = anfang.z + deltaZ * segmentFortschritt,
            ),
            rotation = Rotation(
                y = -Math.toDegrees(atan2(deltaZ, deltaX).toDouble()).toFloat(),
            ),
        )
    }
}

private fun KantenObjektAuflage.ermittleRoutenPunkte(
    geometrie: SpielbrettGeometrie,
): List<BrettPunkt> {
    var aktuelleEcke = routenStart ?: return emptyList()
    val ersterPunkt = geometrie.punkt(aktuelleEcke) ?: return emptyList()
    val punkte = mutableListOf(ersterPunkt)
    bewegungsRoute.forEach { kante ->
        aktuelleEcke = when (aktuelleEcke) {
            kante.anfang -> kante.ende
            kante.ende -> kante.anfang
            else -> return emptyList()
        }
        punkte += geometrie.punkt(aktuelleEcke) ?: return emptyList()
    }
    return punkte
}

private fun erstelleBauwerkHoverZiele(
    modell: Spielbrett3DModell,
    geometrie: SpielbrettGeometrie,
): List<BauwerkHoverZiel> = buildList {
    modell.kantenObjekte
        .filter { objekt -> objekt.typ.hatHoverInfo }
        .forEach { objekt ->
            val hoverKanten = objekt.bewegungsRoute.ifEmpty { listOf(objekt.position) }
            hoverKanten.forEach route@ { kante ->
                val anfang = geometrie.punkt(kante.anfang) ?: return@route
                val ende = geometrie.punkt(kante.ende) ?: return@route
                val mitteX = (anfang.x + ende.x) / 2f
                val mitteZ = (anfang.z + ende.z) / 2f
                add(
                    BauwerkHoverZiel(
                        schluessel = "kante:$kante:${objekt.typ.name}:${objekt.objektIds.joinToString()}",
                        typ = objekt.typ,
                        trefferAnfang = Position(
                            x = anfang.x,
                            y = OBJEKT_BASIS_HOEHE + 0.12f,
                            z = anfang.z,
                        ),
                        trefferEnde = Position(
                            x = ende.x,
                            y = OBJEKT_BASIS_HOEHE + 0.12f,
                            z = ende.z,
                        ),
                        trefferRadius = 0.30f,
                        prioritaet = if (
                            objekt.typ.form in setOf(
                                SpielObjektForm.PANZER,
                                SpielObjektForm.KRIEGSSCHIFF,
                            )
                        ) 1 else 2,
                        infoPosition = Position(
                            x = mitteX,
                            y = OBJEKT_BASIS_HOEHE + 0.78f,
                            z = mitteZ,
                        ),
                        kante = objekt.position,
                        objektId = objekt.objektId,
                        objektIds = objekt.objektIds,
                    ),
                )
            }
        }

    modell.feldObjekte
        .filter { objekt -> objekt.typ.hatHoverInfo }
        .forEach { objekt ->
            val mitte = geometrie.dreieck(objekt.position).mittelpunkt
            val abmessungen = objekt.typ.feldAbmessungen()
            add(
                BauwerkHoverZiel(
                    schluessel = "feld:${objekt.position}:${objekt.typ.name}",
                    typ = objekt.typ,
                    trefferAnfang = Position(
                        x = mitte.x,
                        y = OBJEKT_BASIS_HOEHE,
                        z = mitte.z,
                    ),
                    trefferEnde = Position(
                        x = mitte.x,
                        y = OBJEKT_BASIS_HOEHE + abmessungen.hoehe,
                        z = mitte.z,
                    ),
                    trefferRadius = max(abmessungen.radius * 1.35f, 0.44f),
                    prioritaet = 1,
                    infoPosition = Position(
                        x = mitte.x,
                        y = OBJEKT_BASIS_HOEHE + abmessungen.hoehe + 0.42f,
                        z = mitte.z,
                    ),
                ),
            )
        }

    modell.eckObjekte
        .filter { objekt -> objekt.typ.hatHoverInfo }
        .forEach { objekt ->
            val punkt = geometrie.punkt(objekt.position) ?: return@forEach
            val abmessungen = objekt.typ.eckAbmessungen()
            add(
                BauwerkHoverZiel(
                    schluessel = "ecke:${objekt.position}:${objekt.typ.name}",
                    typ = objekt.typ,
                    trefferAnfang = Position(
                        x = punkt.x,
                        y = OBJEKT_BASIS_HOEHE,
                        z = punkt.z,
                    ),
                    ecke = objekt.position,
                    trefferEnde = Position(
                        x = punkt.x,
                        y = OBJEKT_BASIS_HOEHE + abmessungen.hoehe,
                        z = punkt.z,
                    ),
                    trefferRadius = max(abmessungen.radius * 1.55f, 0.48f),
                    prioritaet = 0,
                    infoPosition = Position(
                        x = punkt.x,
                        y = OBJEKT_BASIS_HOEHE + abmessungen.hoehe + 0.42f,
                        z = punkt.z,
                    ),
                ),
            )
        }
}

private val SpielObjektTyp.hatHoverInfo: Boolean
    get() = when (form) {
        SpielObjektForm.TEICH,
        SpielObjektForm.MARKIERUNG -> false
        else -> true
    }

internal fun List<BauwerkHoverZiel>.findeTreffer(
    ursprungX: Float,
    ursprungY: Float,
    ursprungZ: Float,
    richtungX: Float,
    richtungY: Float,
    richtungZ: Float,
): BauwerkHoverZiel? = mapNotNull { ziel ->
    ziel.trefferWertung(
        ursprungX = ursprungX,
        ursprungY = ursprungY,
        ursprungZ = ursprungZ,
        richtungX = richtungX,
        richtungY = richtungY,
        richtungZ = richtungZ,
    )?.let { wertung -> ziel to wertung }
}.minWithOrNull(
    compareBy<Pair<BauwerkHoverZiel, Float>> { (ziel, _) -> ziel.prioritaet }
        .thenBy { (_, wertung) -> wertung },
)?.first

internal fun List<BauwerkHoverZiel>.angehefteteZieleFuer(
    ziel: BauwerkHoverZiel,
): List<BauwerkHoverZiel> {
    if (ziel.typ.form != SpielObjektForm.HAUPTBAHNHOF) return listOf(ziel)
    val spieler = ziel.typ.spieler.singleOrNull() ?: return listOf(ziel)
    return filter { kandidat ->
        spieler in kandidat.typ.spieler && kandidat.typ.form != SpielObjektForm.SCHIENE
    }
        .distinctBy(BauwerkHoverZiel::schluessel)
        .sortedBy { if (it.schluessel == ziel.schluessel) 0 else 1 }
}

private fun quadratischerAbstandZwischenStrahlUndStrecke(
    ursprungX: Float,
    ursprungY: Float,
    ursprungZ: Float,
    richtungX: Float,
    richtungY: Float,
    richtungZ: Float,
    anfang: Position,
    ende: Position,
): Float {
    val segmentX = ende.x - anfang.x
    val segmentY = ende.y - anfang.y
    val segmentZ = ende.z - anfang.z
    val strahlLaengeQuadrat =
        richtungX * richtungX + richtungY * richtungY + richtungZ * richtungZ
    val segmentLaengeQuadrat =
        segmentX * segmentX + segmentY * segmentY + segmentZ * segmentZ
    if (strahlLaengeQuadrat <= 0.000001f) return Float.POSITIVE_INFINITY

    fun abstandQuadrat(strahlAnteil: Float, segmentAnteil: Float): Float {
        val strahlX = ursprungX + richtungX * strahlAnteil
        val strahlY = ursprungY + richtungY * strahlAnteil
        val strahlZ = ursprungZ + richtungZ * strahlAnteil
        val segmentPunktX = anfang.x + segmentX * segmentAnteil
        val segmentPunktY = anfang.y + segmentY * segmentAnteil
        val segmentPunktZ = anfang.z + segmentZ * segmentAnteil
        val deltaX = strahlX - segmentPunktX
        val deltaY = strahlY - segmentPunktY
        val deltaZ = strahlZ - segmentPunktZ
        return deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ
    }

    fun strahlAnteilZu(punkt: Position): Float = (
        ((punkt.x - ursprungX) * richtungX +
            (punkt.y - ursprungY) * richtungY +
            (punkt.z - ursprungZ) * richtungZ) /
            strahlLaengeQuadrat
        ).coerceAtLeast(0f)

    var minimum = abstandQuadrat(strahlAnteilZu(anfang), 0f)
    minimum = min(minimum, abstandQuadrat(strahlAnteilZu(ende), 1f))
    if (segmentLaengeQuadrat <= 0.000001f) return minimum

    val segmentAnteilAmUrsprung = (
        ((ursprungX - anfang.x) * segmentX +
            (ursprungY - anfang.y) * segmentY +
            (ursprungZ - anfang.z) * segmentZ) /
            segmentLaengeQuadrat
        ).coerceIn(0f, 1f)
    minimum = min(minimum, abstandQuadrat(0f, segmentAnteilAmUrsprung))

    val ursprungZuAnfangX = ursprungX - anfang.x
    val ursprungZuAnfangY = ursprungY - anfang.y
    val ursprungZuAnfangZ = ursprungZ - anfang.z
    val richtungMalSegment =
        richtungX * segmentX + richtungY * segmentY + richtungZ * segmentZ
    val richtungMalUrsprung =
        richtungX * ursprungZuAnfangX +
            richtungY * ursprungZuAnfangY +
            richtungZ * ursprungZuAnfangZ
    val segmentMalUrsprung =
        segmentX * ursprungZuAnfangX +
            segmentY * ursprungZuAnfangY +
            segmentZ * ursprungZuAnfangZ
    val nenner = strahlLaengeQuadrat * segmentLaengeQuadrat -
        richtungMalSegment * richtungMalSegment
    if (abs(nenner) > 0.000001f) {
        val strahlAnteil = (
            richtungMalSegment * segmentMalUrsprung -
                segmentLaengeQuadrat * richtungMalUrsprung
            ) / nenner
        val segmentAnteil = (
            strahlLaengeQuadrat * segmentMalUrsprung -
                richtungMalSegment * richtungMalUrsprung
            ) / nenner
        if (strahlAnteil >= 0f && segmentAnteil in 0f..1f) {
            minimum = min(minimum, abstandQuadrat(strahlAnteil, segmentAnteil))
        }
    }
    return minimum
}

private fun SpielObjektTyp.eckAbmessungen(): ObjektAbmessungen = when (form) {
    SpielObjektForm.TEICH -> ObjektAbmessungen(0.58f, 0.04f, 32)
    SpielObjektForm.HAUPTBAHNHOF -> ObjektAbmessungen(0.34f, 0.92f, 6)
    SpielObjektForm.BAHNHOF -> ObjektAbmessungen(0.28f, 0.64f, 4)
    SpielObjektForm.GROSSBAHNHOF -> ObjektAbmessungen(0.36f, 0.88f, 4)
    SpielObjektForm.HAFEN -> ObjektAbmessungen(0.30f, 0.54f, 8)
    SpielObjektForm.GROSSHAFEN -> ObjektAbmessungen(0.39f, 0.72f, 8)
    SpielObjektForm.MARKIERUNG -> ObjektAbmessungen(0.46f, 0.12f, 12)
    else -> ObjektAbmessungen(0.28f, 0.55f, 6)
}.let { abmessungen ->
    val asset = modellAsset
    if (asset == null) abmessungen else abmessungen.copy(
        hoehe = max(abmessungen.hoehe,
            asset.hoehe * abmessungen.radius * 2f / max(asset.breite, asset.tiefe)),
    )
}

private fun SpielObjektTyp.feldAbmessungen(): ObjektAbmessungen = when (form) {
    SpielObjektForm.ABBAUEINHEIT -> ObjektAbmessungen(0.32f, 0.46f, 8)
    SpielObjektForm.GESCHAEFTSBANK -> ObjektAbmessungen(0.36f, 0.58f, 4)
    SpielObjektForm.PANZER -> ObjektAbmessungen(0.34f, 0.38f, 4)
    SpielObjektForm.KRIEGSSCHIFF -> ObjektAbmessungen(0.38f, 0.30f, 3)
    SpielObjektForm.MARKIERUNG -> ObjektAbmessungen(0.50f, 0.08f, 12)
    else -> ObjektAbmessungen(0.30f, 0.44f, 6)
}.let { abmessungen ->
    val asset = modellAsset
    if (asset == null) abmessungen else abmessungen.copy(
        hoehe = max(abmessungen.hoehe,
            asset.hoehe * abmessungen.radius * 2f / max(asset.breite, asset.tiefe)),
    )
}

/** Unveränderte Anlagen und Vorkommen werden durch eine Kamerageste nicht erneut komponiert. */
@Composable
private fun SceneScope.BrettObjektNodes(
    darstellung: SpielbrettObjektDarstellung,
    geometrie: SpielbrettGeometrie,
    modelle: SpielbrettModelle,
    objektMaterialien: Map<SpielObjektTyp, MaterialInstance>,
    bebauteFelder: Set<DreieckPosition>,
    nachtAnteil: Float,
    verwaltungsKernMaterialien: Map<SpielObjektTyp, MaterialInstance>,
    verwaltungsHaloMaterialien: Map<SpielObjektTyp, MaterialInstance>,
) {
    darstellung.kanten.forEach { objekt ->
        val anfang = geometrie.punkt(objekt.position.anfang)
        val ende = geometrie.punkt(objekt.position.ende)
        if (anfang != null && ende != null) {
            key(objekt.position, objekt.typ.name, objekt.typ.zustand) {
                val deltaX = ende.x - anfang.x
                val deltaZ = ende.z - anfang.z
                val laenge = hypot(deltaX, deltaZ)
                val markierung = objekt.typ.form == SpielObjektForm.MARKIERUNG
                val seeweg = objekt.typ.form == SpielObjektForm.FRACHTSCHIFF
                if (seeweg && objekt.bewegungsRoute.isNotEmpty()) {
                    BewegtesFrachtschiffNode(
                        objekt = objekt,
                        geometrie = geometrie,
                        materialInstance = objektMaterialien.getValue(objekt.typ),
                        modelle = modelle,
                    )
                } else {
                    val basisHoehe = if (objekt.typ.form == SpielObjektForm.SCHIENE) {
                        HANDELSLINIEN_BASIS_HOEHE
                    } else if (objekt.typ.form == SpielObjektForm.FRACHTSCHIFF || objekt.typ.form == SpielObjektForm.KRIEGSSCHIFF) {
                        WASSER_DREIECK_HOEHE
                    } else {
                        OBJEKT_BASIS_HOEHE
                    }
                    val asset = objekt.typ.modellAsset
                    val strecke = objekt.typ.form == SpielObjektForm.SCHIENE
                    val faktor = if (asset != null) (if (markierung) 0.3f else 0.65f) / max(asset.breite, asset.tiefe) else 1f
                    // Auch GLBs ohne Spielerfarbe-Material behalten eine sichtbare
                    // Besitzer-/Zustandsmarkierung, ohne ihre festen Farben zu verändern.
                    if (!markierung && (objekt.typ.spieler.isNotEmpty() || objekt.typ.zustand != ObjektDarstellungsZustand.INTAKT)) {
                        if (strecke) {
                            CubeNode(size = Size(laenge, 0.018f, 0.28f),
                                materialInstance = objektMaterialien.getValue(objekt.typ),
                                position = Position((anfang.x + ende.x) / 2f, OBJEKT_BASIS_HOEHE, (anfang.z + ende.z) / 2f),
                                rotation = Rotation(y = -Math.toDegrees(atan2(deltaZ, deltaX).toDouble()).toFloat()))
                        } else {
                            CylinderNode(radius = 0.38f, height = 0.018f, sideCount = 24,
                                materialInstance = objektMaterialien.getValue(objekt.typ),
                                position = Position((anfang.x + ende.x) / 2f, basisHoehe, (anfang.z + ende.z) / 2f))
                        }
                    }
                    val modellSichtbar = SpielbrettModellNode(
                        modelle, asset,
                        position = Position((anfang.x + ende.x) / 2f, basisHoehe, (anfang.z + ende.z) / 2f),
                        rotation = Rotation(y = -Math.toDegrees(atan2(deltaZ, deltaX).toDouble()).toFloat()),
                        scale = if (strecke && asset != null) Scale(laenge / asset.breite, 1f, 0.5f) else Scale(faktor),
                        farbe = objekt.typ.farbe,
                    )
                    if (markierung || !modellSichtbar) {
                        CubeNode(
                            size = Size(
                                x = laenge,
                                y = if (markierung) 0.10f else 0.16f,
                                z = if (markierung) 0.16f else 0.12f,
                            ),
                            materialInstance = objektMaterialien.getValue(objekt.typ),
                            position = Position(
                                x = (anfang.x + ende.x) / 2f,
                                y = basisHoehe + if (markierung) 0.08f else 0.12f,
                                z = (anfang.z + ende.z) / 2f,
                            ),
                            rotation = Rotation(
                                y = -Math.toDegrees(atan2(deltaZ, deltaX).toDouble()).toFloat(),
                            ),
                        )
                    }
                }
            }
        }
    }

    darstellung.felder.forEach { objekt ->
        key(objekt.position, objekt.typ.name, objekt.typ.zustand) {
            val mitte = geometrie.dreieck(objekt.position).mittelpunkt
            val (radius, hoehe, seiten) = objekt.typ.feldAbmessungen()
            val asset = objekt.typ.modellAsset
            val vorkommen = asset?.istVorkommen == true
            val hatAnlage = objekt.position in bebauteFelder
            val versatz = if (vorkommen && hatAnlage) 0.62f else 0f
            val faktor = if (asset != null) (if (vorkommen) 0.45f else radius * 2f) / max(asset.breite, asset.tiefe) else 1f
            if (objekt.typ.spieler.isNotEmpty() || objekt.typ.zustand != ObjektDarstellungsZustand.INTAKT) {
                CylinderNode(radius = radius * 1.2f, height = 0.025f, sideCount = 24,
                    materialInstance = objektMaterialien.getValue(objekt.typ),
                    position = Position(mitte.x, OBJEKT_BASIS_HOEHE, mitte.z))
            }
            if (!SpielbrettModellNode(
                modelle, asset,
                position = Position(mitte.x + versatz, OBJEKT_BASIS_HOEHE, mitte.z),
                scale = Scale(faktor), farbe = objekt.typ.farbe,
            )) {
                CylinderNode(
                    radius = radius,
                    height = hoehe,
                    sideCount = seiten,
                    materialInstance = objektMaterialien.getValue(objekt.typ),
                    position = Position(
                        x = mitte.x,
                        y = OBJEKT_BASIS_HOEHE + hoehe / 2f,
                        z = mitte.z,
                    ),
                )
            }
        }
    }

    darstellung.ecken.forEach { objekt ->
        val punkt = geometrie.punkt(objekt.position)
        if (punkt != null) {
            key(objekt.position, objekt.typ.name, objekt.typ.zustand) {
                val (radius, hoehe, seiten) = objekt.typ.eckAbmessungen()
                val leuchtet =
                    objekt.typ.istVerwaltungsstandort && nachtAnteil > 0.04f
                val asset = objekt.typ.modellAsset
                val faktor = if (asset != null) radius * 2f / max(asset.breite, asset.tiefe) else 1f
                if (objekt.typ.spieler.isNotEmpty() || objekt.typ.zustand != ObjektDarstellungsZustand.INTAKT) {
                    CylinderNode(radius = radius * 1.2f, height = 0.025f, sideCount = 24,
                        materialInstance = objektMaterialien.getValue(objekt.typ),
                        position = Position(punkt.x, OBJEKT_BASIS_HOEHE, punkt.z))
                }
                if (!SpielbrettModellNode(
                    modelle, asset, position = Position(punkt.x, OBJEKT_BASIS_HOEHE, punkt.z),
                    scale = Scale(faktor), farbe = objekt.typ.farbe,
                )) {
                    CylinderNode(
                        radius = radius,
                        height = hoehe,
                        sideCount = seiten,
                        materialInstance = if (leuchtet) {
                            verwaltungsKernMaterialien.getValue(objekt.typ)
                        } else {
                            objektMaterialien.getValue(objekt.typ)
                        },
                        position = Position(
                            x = punkt.x,
                            y = OBJEKT_BASIS_HOEHE + hoehe / 2f,
                            z = punkt.z,
                        ),
                    )
                }
                if (objekt.typ.istVerwaltungsstandort) {
                    CylinderNode(
                        radius = radius * 1.34f,
                        height = hoehe * 1.08f,
                        sideCount = 16,
                        materialInstance = verwaltungsHaloMaterialien.getValue(objekt.typ),
                        position = Position(
                            x = punkt.x,
                            y = OBJEKT_BASIS_HOEHE + hoehe / 2f,
                            z = punkt.z,
                        ),
                    )
                }
            }
        }
    }
}

/** Kameraänderungen lassen die vollständige, unveränderte Landmenge in ihrer eigenen Komposition. */
@Composable
private fun SceneScope.LandModellNodes(
    geometrie: SpielbrettGeometrie,
    landNachPosition: Map<DreieckPosition, DreieckAuflage>,
    belegteFelder: Set<DreieckPosition>,
    modelle: SpielbrettModelle,
    gelaendeModellSkalierung: Float,
) {
    // Wasser ist bereits ein gemeinsames Mesh; nur Land benötigt GLB-Instanzen.
    geometrie.dreiecke.forEach { dreieck ->
        val auflage = landNachPosition[dreieck.position] ?: return@forEach
        val asset = auflage.typ.modellAsset
        // Die vorhandenen Motive haben Dekoration in der Feldmitte. Bebautes Gelände
        // erhält den ebenen GLB-Boden, damit Anlagen und Vorkommen frei sichtbar bleiben.
        val freiAsset = if (asset != null && dreieck.position in belegteFelder &&
            modelle.verfuegbar(SpielbrettModellAsset.GELAENDE_EBENE)) SpielbrettModellAsset.GELAENDE_EBENE else asset
        key("gelaende-glb", dreieck.position, freiAsset) {
            SpielbrettModellNode(
                modelle = modelle,
                asset = freiAsset,
                position = Position(dreieck.mittelpunkt.x,
                    OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE - MODELL_BODEN_DICKE * gelaendeModellSkalierung,
                    dreieck.mittelpunkt.z),
                rotation = Rotation(y = gelaendeModellDrehung(dreieck.position.ausrichtung)),
                scale = Scale(gelaendeModellSkalierung),
                bodenFarbe = if (freiAsset != asset) auflage.typ.farbe else null,
            )
        }
    }
}

/** Gleiche GLB-Geometrie und feste Materialien dürfen in einem Draw-Aufruf zusammengefasst werden. */
@Composable
internal fun rememberSpielbrettEngine() = rememberEngine(engineCreator = { egl ->
    createEngine(egl).apply { isAutomaticInstancingEnabled = true }
})

private class BetrachtungsGesten(
    private val status: BetrachtungsTransformationsStatus,
    private val beiTippen: (x: Float, y: Float) -> Unit,
) {
    private var letzteZeigerAnzahl = 0
    private var letzterSchwerpunktX = 0f
    private var letzterSchwerpunktY = 0f
    private var letzteSpannweite = 0f
    private var startX = 0f
    private var startY = 0f
    private var wurdeBewegt = false

    fun verarbeite(
        ereignis: MotionEvent,
        ansichtsGroesse: IntSize,
        szenengroesse: Float,
    ): Boolean {
        when (ereignis.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ereignis.x
                startY = ereignis.y
                wurdeBewegt = false
                merkeAktuellePosition(ereignis)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                wurdeBewegt = true
                merkeAktuellePosition(ereignis)
            }

            MotionEvent.ACTION_MOVE -> {
                val zeigerAnzahl = ereignis.pointerCount
                val schwerpunktX = ereignis.schwerpunktX()
                val schwerpunktY = ereignis.schwerpunktY()
                if (hypot(schwerpunktX - startX, schwerpunktY - startY) > 12f) {
                    wurdeBewegt = true
                }

                if (zeigerAnzahl == letzteZeigerAnzahl) {
                    val deltaX = schwerpunktX - letzterSchwerpunktX
                    val deltaY = schwerpunktY - letzterSchwerpunktY

                    if (zeigerAnzahl == 1) {
                        val welteinheitenProPixel = berechneWelteinheitenProPixel(
                            ansichtsGroesse = ansichtsGroesse,
                            szenengroesse = szenengroesse,
                            zoom = status.zoom,
                        )
                        if (welteinheitenProPixel != null) {
                            status.verschiebeDurchBildschirmgeste(
                                deltaX = deltaX,
                                deltaY = deltaY,
                                welteinheitenProPixel = welteinheitenProPixel,
                            )
                        }
                    } else if (zeigerAnzahl >= 2) {
                        val spannweite = ereignis.spannweite()
                        if (letzteSpannweite > 0f && spannweite > 0f) {
                            status.zoome(spannweite / letzteSpannweite)
                        }

                        status.dreheUmFokus(
                            azimutDeltaGrad = -deltaX * 0.3f,
                            neigungsDeltaGrad = -deltaY * 0.24f,
                        )
                        letzteSpannweite = spannweite
                    }
                }

                letzteZeigerAnzahl = zeigerAnzahl
                letzterSchwerpunktX = schwerpunktX
                letzterSchwerpunktY = schwerpunktY
                if (zeigerAnzahl >= 2 && letzteSpannweite == 0f) {
                    letzteSpannweite = ereignis.spannweite()
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                wurdeBewegt = true
                zuruecksetzen()
            }
            MotionEvent.ACTION_UP -> {
                if (!wurdeBewegt) beiTippen(ereignis.x, ereignis.y)
                zuruecksetzen()
            }
            MotionEvent.ACTION_CANCEL -> zuruecksetzen()
        }
        return true
    }

    private fun merkeAktuellePosition(ereignis: MotionEvent) {
        letzteZeigerAnzahl = ereignis.pointerCount
        letzterSchwerpunktX = ereignis.schwerpunktX()
        letzterSchwerpunktY = ereignis.schwerpunktY()
        letzteSpannweite = if (ereignis.pointerCount >= 2) ereignis.spannweite() else 0f
    }

    private fun zuruecksetzen() {
        letzteZeigerAnzahl = 0
        letzteSpannweite = 0f
    }
}

private fun berechneWelteinheitenProPixel(
    ansichtsGroesse: IntSize,
    szenengroesse: Float,
    zoom: Float,
): Float? {
    val kurzeAnsichtsseite = min(ansichtsGroesse.width, ansichtsGroesse.height)
    return kurzeAnsichtsseite.takeIf { it > 0 }
        ?.let { seite -> szenengroesse / seite / zoom }
}

private fun MotionEvent.schwerpunktX(): Float =
    (0 until pointerCount).sumOf { index -> getX(index).toDouble() }.toFloat() / pointerCount

private fun MotionEvent.schwerpunktY(): Float =
    (0 until pointerCount).sumOf { index -> getY(index).toDouble() }.toFloat() / pointerCount

private fun MotionEvent.spannweite(): Float = if (pointerCount >= 2) {
    hypot(getX(1) - getX(0), getY(1) - getY(0))
} else {
    0f
}

private fun io.github.sceneview.loaders.MaterialLoader.doppelseitigesMaterial(
    farbe: Color,
    rauheit: Float,
): MaterialInstance = createColorInstance(
    color = farbe,
    metallic = 0f,
    roughness = rauheit,
).apply {
    setDoubleSided(true)
}

/**
 * Diese Vorschau projiziert dieselbe berechnete Brettgeometrie mit Compose Canvas aus
 * [transformation] in eine schräge Ansicht. Sie wird im Inspection Mode sowie für kleine,
 * nicht interaktive Kartenvorschauen verwendet; interaktive Ansichten rendern mit SceneView.
 */
@Composable
private fun SpielbrettVorschau(
    modell: Spielbrett3DModell,
    transformation: BetrachtungsTransformation,
    modifier: Modifier = Modifier,
) {
    val geometrie = remember(modell.hexagon) {
        berechneSpielbrettGeometrie(modell.hexagon)
    }
    val rasterMitte = geometrie.unbegrenzterTreffer(
        BrettPunkt(transformation.fokusX, transformation.fokusZ),
    )?.position
    val rasterGeometrie = remember(geometrie, rasterMitte) {
        rasterMitte?.let { geometrie.rasterAusschnittUm(it) } ?: geometrie
    }
    val rahmenGeometrie = if (modell.unbegrenztesBearbeitungsRaster) {
        rasterGeometrie
    } else {
        geometrie
    }
    val gebirgsBinnenkanten = remember(modell.auflagen) {
        ermittleGebirgsBinnenkanten(
            modell.auflagen
                .asSequence()
                .filter { auflage ->
                    auflage.ebene == AuflagenEbene.LAND &&
                        auflage.typ.relief == DreieckRelief.GEBIRGE
                }
                .map(DreieckAuflage::position)
                .asIterable(),
        )
    }

    Canvas(
        modifier = modifier.semantics {
            contentDescription = "Vorschau des 3D-Spielbretts"
        },
    ) {
        drawRect(VorschauFarbe)

        val rand = 24.dp.toPx()
        val nutzbareBreite = (size.width - rand * 2f).coerceAtLeast(1f)
        val nutzbareHoehe = (size.height - rand * 2f).coerceAtLeast(1f)
        val azimut = Math.toRadians(transformation.azimutGrad.toDouble())
        val neigung = Math.toRadians(transformation.neigungGrad.toDouble())
        val sinAzimut = sin(azimut).toFloat()
        val cosAzimut = cos(azimut).toFloat()
        val sinNeigung = sin(neigung).toFloat()
        val cosNeigung = cos(neigung).toFloat()

        fun unskalierteProjektion(punkt: VorschauWeltPunkt): VorschauProjektion {
            val x = punkt.x - transformation.fokusX
            val y = punkt.y
            val z = punkt.z - transformation.fokusZ
            return VorschauProjektion(
                horizontal = x * cosAzimut - z * sinAzimut,
                vertikal =
                    x * -sinNeigung * sinAzimut +
                        y * cosNeigung +
                        z * -sinNeigung * cosAzimut,
                tiefe =
                    x * sinAzimut * cosNeigung +
                        y * sinNeigung +
                        z * cosAzimut * cosNeigung,
            )
        }

        val halbeBrettBreite = (rahmenGeometrie.breite + BRETT_RAND * 2f) / 2f
        val halbeBrettTiefe = (rahmenGeometrie.tiefe + BRETT_RAND * 2f) / 2f
        val maximaleHoehe = when {
            modell.eckObjekte.isNotEmpty() -> OBJEKT_BASIS_HOEHE + 0.92f
            modell.auflagen.any { it.ebene == AuflagenEbene.SPEZIAL } ->
                AUFLAGEN_HOEHE + SPEZIAL_AUFLAGEN_HOEHE
            modell.auflagen.isNotEmpty() -> AUFLAGEN_HOEHE
            else -> 0f
        }
        val begrenzungsPunkte = buildList {
            listOf(-halbeBrettBreite, halbeBrettBreite).forEach { x ->
                listOf(-halbeBrettTiefe, halbeBrettTiefe).forEach { z ->
                    add(unskalierteProjektion(VorschauWeltPunkt(x, -BRETT_DICKE, z)))
                    add(unskalierteProjektion(VorschauWeltPunkt(x, maximaleHoehe, z)))
                }
            }
        }
        val projektionsBreite =
            begrenzungsPunkte.maxOf(VorschauProjektion::horizontal) -
                begrenzungsPunkte.minOf(VorschauProjektion::horizontal)
        val projektionsHoehe =
            begrenzungsPunkte.maxOf(VorschauProjektion::vertikal) -
                begrenzungsPunkte.minOf(VorschauProjektion::vertikal)
        val massstab = min(
            nutzbareBreite / projektionsBreite.coerceAtLeast(0.001f),
            nutzbareHoehe / projektionsHoehe.coerceAtLeast(0.001f),
        ) * transformation.zoom
        val ursprung = Offset(size.width / 2f, size.height / 2f)

        fun VorschauWeltPunkt.alsOffset(): Offset {
            val projektion = unskalierteProjektion(this)
            return Offset(
                x = ursprung.x + projektion.horizontal * massstab,
                y = ursprung.y - projektion.vertikal * massstab,
            )
        }

        fun pfad(punkte: List<VorschauWeltPunkt>): Path = Path().apply {
            val erster = punkte.first().alsOffset()
            moveTo(erster.x, erster.y)
            punkte.drop(1).forEach { punkt ->
                val offset = punkt.alsOffset()
                lineTo(offset.x, offset.y)
            }
            close()
        }

        val obereBrettEcken = listOf(
            VorschauWeltPunkt(-halbeBrettBreite, 0f, -halbeBrettTiefe),
            VorschauWeltPunkt(halbeBrettBreite, 0f, -halbeBrettTiefe),
            VorschauWeltPunkt(halbeBrettBreite, 0f, halbeBrettTiefe),
            VorschauWeltPunkt(-halbeBrettBreite, 0f, halbeBrettTiefe),
        )
        val untereBrettEcken = obereBrettEcken.map { punkt ->
            punkt.copy(y = -BRETT_DICKE)
        }
        if (modell.zeigeWasserFlaeche) {
            drawPath(pfad(untereBrettEcken), BrettSeitenFarbe.abgedunkelt(0.45f))
            obereBrettEcken.indices
                .map { index ->
                    val naechsterIndex = (index + 1) % obereBrettEcken.size
                    val seite = listOf(
                        untereBrettEcken[index],
                        untereBrettEcken[naechsterIndex],
                        obereBrettEcken[naechsterIndex],
                        obereBrettEcken[index],
                    )
                    seite to seite.map { unskalierteProjektion(it).tiefe }.average()
                }
                .sortedBy { (_, tiefe) -> tiefe }
                .forEachIndexed { index, (seite, _) ->
                    drawPath(
                        path = pfad(seite),
                        color = BrettSeitenFarbe.abgedunkelt(0.58f + index * 0.07f),
                    )
                }
            drawPath(pfad(obereBrettEcken), BrettSeitenFarbe)
        }

        if (modell.zeigeBearbeitungsRaster) {
            rasterGeometrie.dreiecke
                .withIndex()
                .sortedBy { (_, dreieck) ->
                    unskalierteProjektion(
                        VorschauWeltPunkt(
                            x = dreieck.mittelpunkt.x,
                            y = OBERFLAECHEN_ABSTAND,
                            z = dreieck.mittelpunkt.z,
                        ),
                    ).tiefe
                }
                .forEach { (index, dreieck) ->
                    val dreieckPfad = pfad(
                        dreieck.ecken.map { punkt ->
                            VorschauWeltPunkt(punkt.x, OBERFLAECHEN_ABSTAND, punkt.z)
                        },
                    )
                    drawPath(
                        path = dreieckPfad,
                        color = if (index % 2 == 0) GrundFarbeHell else GrundFarbeDunkel,
                    )
                    drawPath(
                        path = dreieckPfad,
                        color = Color(0xFFB0BEC5).copy(alpha = 0.48f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
        }

        modell.auflagen
            .sortedBy { auflage ->
                val mitte = geometrie.dreieck(auflage.position).mittelpunkt
                unskalierteProjektion(
                    VorschauWeltPunkt(mitte.x, AUFLAGEN_HOEHE / 2f, mitte.z),
                ).tiefe
            }
            .forEach { auflage ->
                val grundDreieck = geometrie.dreieck(auflage.position)
                val basisHoehe = when (auflage.ebene) {
                    AuflagenEbene.LAND -> 0f
                    AuflagenEbene.SPEZIAL -> AUFLAGEN_HOEHE
                }
                val hoehe = when (auflage.ebene) {
                    AuflagenEbene.LAND -> AUFLAGEN_HOEHE
                    AuflagenEbene.SPEZIAL -> SPEZIAL_AUFLAGEN_HOEHE
                }
                val auflagenGrundEcken = grundDreieck.ecken.map { ecke ->
                    VorschauWeltPunkt(
                        x = ecke.x,
                        y = OBERFLAECHEN_ABSTAND + basisHoehe,
                        z = ecke.z,
                    )
                }
                val auflagenDachEcken = auflagenGrundEcken.map { punkt ->
                    punkt.copy(y = punkt.y + hoehe)
                }
                auflagenGrundEcken.indices
                    .map { index ->
                        val naechsterIndex = (index + 1) % auflagenGrundEcken.size
                        val seite = listOf(
                            auflagenGrundEcken[index],
                            auflagenGrundEcken[naechsterIndex],
                            auflagenDachEcken[naechsterIndex],
                            auflagenDachEcken[index],
                        )
                        seite to seite.map { unskalierteProjektion(it).tiefe }.average()
                    }
                    .sortedBy { (_, tiefe) -> tiefe }
                    .forEachIndexed { index, (seite, _) ->
                        drawPath(
                            path = pfad(seite),
                            color = auflage.typ.farbe.abgedunkelt(0.52f + index * 0.09f),
                        )
                    }
                val dachPfad = pfad(auflagenDachEcken)
                drawPath(path = dachPfad, color = auflage.typ.farbe)
                grundDreieck.position.zuKartenFeld().kanten().forEachIndexed { index, kante ->
                    val naechsterIndex = (index + 1) % auflagenDachEcken.size
                    drawLine(
                        color = Color.White.copy(
                            alpha = if (kante in gebirgsBinnenkanten) 0.35f else 0.72f,
                        ),
                        start = auflagenDachEcken[index].alsOffset(),
                        end = auflagenDachEcken[naechsterIndex].alsOffset(),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }
            }

        modell.kantenObjekte.forEach { objekt ->
            val anfang = geometrie.punkt(objekt.position.anfang) ?: return@forEach
            val ende = geometrie.punkt(objekt.position.ende) ?: return@forEach
            drawLine(
                color = objekt.typ.farbe,
                start = VorschauWeltPunkt(anfang.x, OBJEKT_BASIS_HOEHE, anfang.z).alsOffset(),
                end = VorschauWeltPunkt(ende.x, OBJEKT_BASIS_HOEHE, ende.z).alsOffset(),
                strokeWidth = if (objekt.typ.form == SpielObjektForm.MARKIERUNG) {
                    6.dp.toPx()
                } else {
                    4.dp.toPx()
                },
            )
        }
        modell.feldObjekte.forEach { objekt ->
            val mitte = geometrie.dreieck(objekt.position).mittelpunkt
            drawCircle(
                color = objekt.typ.farbe,
                radius = if (objekt.typ.form == SpielObjektForm.MARKIERUNG) 8.dp.toPx() else 6.dp.toPx(),
                center = VorschauWeltPunkt(mitte.x, OBJEKT_BASIS_HOEHE, mitte.z).alsOffset(),
            )
        }
        modell.eckObjekte.forEach { objekt ->
            val punkt = geometrie.punkt(objekt.position) ?: return@forEach
            drawCircle(
                color = objekt.typ.farbe,
                radius = when (objekt.typ.form) {
                    SpielObjektForm.MARKIERUNG -> 9.dp.toPx()
                    SpielObjektForm.TEICH -> 11.dp.toPx()
                    else -> 7.dp.toPx()
                },
                center = VorschauWeltPunkt(punkt.x, OBJEKT_BASIS_HOEHE, punkt.z).alsOffset(),
            )
        }
    }
}

private data class VorschauWeltPunkt(
    val x: Float,
    val y: Float,
    val z: Float,
)

private data class VorschauProjektion(
    val horizontal: Float,
    val vertikal: Float,
    val tiefe: Float,
)

private fun Color.abgedunkelt(faktor: Float) = Color(
    red = red * faktor,
    green = green * faktor,
    blue = blue * faktor,
    alpha = alpha,
)

@Preview(
    name = "Dreiecks-Spielbrett",
    showBackground = true,
    backgroundColor = 0xFF263238,
    widthDp = 420,
    heightDp = 340,
)
@Composable
private fun Spielbrett3DPreview() {
    val betrachtungsStatus = rememberBetrachtungsTransformationsStatus(
        BetrachtungsTransformation(
            zoom = 0.88f,
            azimutGrad = 32f,
            neigungGrad = 34f,
        ),
    )
    Spielbrett3D(
        modell = Spielbrett3DModell(
            hexagon = KartenHexagon(radius = 6),
            auflagen = listOf(
                DreieckAuflage(
                    position = DreieckPosition(0, 0, DreieckAusrichtung.UNTEN),
                    typ = DreieckTyp("Gold", Color(0xFFFFC107), metallisch = 0.65f),
                ),
                DreieckAuflage(
                    position = DreieckPosition(0, 2, DreieckAusrichtung.OBEN),
                    typ = DreieckTyp("Wasser", Color(0xFF2196F3), rauheit = 0.3f),
                ),
                DreieckAuflage(
                    position = DreieckPosition(1, 1, DreieckAusrichtung.UNTEN),
                    typ = DreieckTyp("Wald", Color(0xFF43A047)),
                ),
                DreieckAuflage(
                    position = DreieckPosition(2, 3, DreieckAusrichtung.OBEN),
                    typ = DreieckTyp("Erz", Color(0xFFAB47BC), metallisch = 0.8f),
                ),
            ),
        ),
        modifier = Modifier.fillMaxSize(),
        betrachtungsStatus = betrachtungsStatus,
    )
}
