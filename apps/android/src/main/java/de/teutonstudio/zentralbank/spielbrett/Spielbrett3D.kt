package de.teutonstudio.zentralbank.spielbrett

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
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.google.android.filament.MaterialInstance
import com.google.android.filament.View
import dev.romainguy.kotlin.math.Quaternion
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.KatalogDialog
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.KatalogZiel
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.gebaeudeKatalogziel
import io.github.sceneview.SceneScope
import io.github.sceneview.SceneView
import io.github.sceneview.SurfaceType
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
import io.github.sceneview.node.CameraNode
import io.github.sceneview.node.TextNode as SceneTextNode
import io.github.sceneview.rememberView
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberEnvironment
import io.github.sceneview.rememberEnvironmentLoader
import io.github.sceneview.rememberFillLightNode
import io.github.sceneview.rememberMainLightNode
import io.github.sceneview.createModelLoader
import io.github.sceneview.safeDestroyModelLoader
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.utils.screenToRay
import io.github.sceneview.utils.worldToScreen
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHimmelsmodus
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.enthaelt
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.sin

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
private const val WASSER_KANTEN_HELLIGKEIT = 0.76f
private val WasserRasterHell = Color(0x1A90A4AE)
private val WasserRasterDunkel = Color(0x0D90A4AE)
private val VorschauFarbe = Color(0xFF0B3D66)
private val TagesHimmelFarbe = Color(0xFF4A90D9)
private val DaemmerungsHimmelFarbe = Color(0xFF5B446A)
private val NachtHimmelFarbe = Color(0xFF020817)
private val SonnenFarbe = Color(0xFFFFD27A)
private val MondFarbe = Color(0xFFDCE8F6)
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
    spielDarstellung: Boolean = false,
    szeneAktiv: Boolean = true,
    wirtschaft: WirtschaftsBeobachtung? = null,
    wirtschaftsAktionen: List<SpielAktion> = emptyList(),
    beiWirtschaftsAktion: (SpielAktion) -> Unit = {},
    beiWirtschaftAktiv: (Boolean) -> Unit = {},
    zeigeZentralbank: Boolean = false,
    zeigeAnsichtsmodi: Boolean = false,
    vorgemerkteBaukosten: Map<KartenOrt, Map<Rohstoff, Int>> = emptyMap(),
    beiAnleihenregisterOeffnen: (() -> Unit)? = null,
    wirtschaftsSpieler: SpielerId? = null,
    beiBauwerkBeruehrt: ((KartenOrt) -> Boolean)? = null,
    eingebetteteVorschau: Boolean = false,
    beiPlanungsOrt: ((KartenOrt) -> Unit)? = null,
    gewaehlterPlanungsOrt: KartenOrt? = null,
) {
    if (LocalInspectionMode.current || statischeVorschau) {
        SpielbrettVorschau(
            modell = modell,
            transformation = betrachtungsStatus.transformation,
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val projektionen = rememberSpielbrettProjektionen()
    val geometrie = remember(modell.hexagon) {
        berechneSpielbrettGeometrie(modell.hexagon)
    }
    val szenengroesse = max(
        max(geometrie.breite, geometrie.tiefe),
        if (modell.unbegrenztesBearbeitungsRaster) 24f else 0f,
    )
    val kameraAbstand = szenengroesse * 1.15f + AUFLAGEN_HOEHE * 2f
    val maximalerZoom = maximalerSpielbrettZoom(kameraAbstand)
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
    val hoverZeiger = remember(geometrie) { KartenHoverZeiger() }
    val hoverBild = remember { mutableStateOf<KartenHoverBild?>(null) }
    val dichte = LocalDensity.current.density
    val hoverProjektion = remember(geometrie, modell.auflagen, modell.zeigeWasserFlaeche, spielDarstellung, dichte) {
        if (spielDarstellung) KartenHoverProjektion(
            KartenHoverGeometrie(geometrie, modell.auflagen, modell.zeigeWasserFlaeche), dichte,
        ) else null
    }
    SideEffect {
        if (!spielDarstellung || !eingabeAktiv) {
            hoverZeiger.entfernen()
            hoverBild.value = null
        }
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
    val wirtschaftsAuswahl = remember(geometrie) { WirtschaftsKartenAuswahl() }
    var kartenSichtbarkeit by remember(geometrie) { mutableStateOf<Map<KartenOrt, Boolean>>(emptyMap()) }
    var katalogZiel by remember { mutableStateOf<KatalogZiel?>(null) }
    var abrechnungsOrt by remember(geometrie) { mutableStateOf<KartenOrt.Ecke?>(null) }
    var ansicht by rememberSaveable { mutableStateOf(KartenAnsicht.WIRTSCHAFTLICH) }
    val aktiveAnsicht = ansicht.takeIf { zeigeAnsichtsmodi }
    val vorkommenSichtbar = aktiveAnsicht?.zeigtVorkommen != false
    val wirtschaftsInhalt = wirtschaft.takeIf { aktiveAnsicht == null || aktiveAnsicht == KartenAnsicht.WIRTSCHAFTLICH }
    val aktuelleWirtschaft = rememberUpdatedState(wirtschaftsInhalt)
    val wirtschaftOffen = wirtschaftsInhalt != null && wirtschaftsAuswahl.modus != null
    val wirtschaftsModus = wirtschaftsAuswahl.modus.takeIf { wirtschaftOffen }
    val modusAktiv = rememberUpdatedState(wirtschaftOffen)
    SideEffect { beiWirtschaftAktiv(wirtschaftOffen) }
    val wirtschaftsGebaeude = remember(bauwerkHoverZiele) { bauwerkHoverZiele.wirtschaftsGebaeudeNachOrt() }
    val wirtschaftsModellkarten = remember(wirtschaftsGebaeude) {
        wirtschaftsGebaeude.mapValues { (ort, ziel) -> ziel.alsWirtschaftsModellkarte(ort) }
    }
    val abrechnungsStand = wirtschaft?.let(wirtschaftsAuswahl::stand)
    val wirtschaftsStand = abrechnungsStand.takeIf { wirtschaftsInhalt != null }
    val abrechnungsOrte = remember(abrechnungsStand?.zonen, wirtschaftsGebaeude) {
        buildMap<KartenOrt.Ecke, String> {
            wirtschaftsGebaeude.forEach { (ort, ziel) ->
                if (ort is KartenOrt.Ecke) put(ort, ziel.typ.name)
            }
            abrechnungsStand?.zonen.orEmpty().forEach { zone ->
                put(KartenOrt.Ecke(zone.standort), zone.typ.kartenName())
            }
        }
    }
    val gebaeudekarten = remember(wirtschaftsStand, wirtschaftsModellkarten) {
        wirtschaftsModellkarten + wirtschaftsStand?.gebaeudekarten().orEmpty()
    }
    val bankBestaende = remember(modell.feldObjekte, zeigeAnsichtsmodi) {
        if (!zeigeAnsichtsmodi) emptyMap() else buildMap<KartenOrt, GeschaeftsbankBestand> {
            modell.feldObjekte.forEach { objekt ->
                if (objekt.typ.form == SpielObjektForm.GESCHAEFTSBANK) {
                    put(KartenOrt.Feld(objekt.position.zuKartenFeld()), objekt.typ.bankBestand)
                }
            }
        }
    }
    fun sichtbarInAnsicht(ziel: BauwerkHoverZiel): Boolean =
        aktiveAnsicht?.zeigt(ziel.typ) != false ||
            aktiveAnsicht == KartenAnsicht.WIRTSCHAFTLICH && ziel.kartenOrt() in gebaeudekarten
    val auswahlZiele = remember(bauwerkHoverZiele, aktiveAnsicht, gebaeudekarten, bankBestaende) {
        bauwerkHoverZiele.filter { sichtbarInAnsicht(it) || it.kartenOrt() in bankBestaende }
    }
    val bausperren = wirtschaftsInhalt?.bohrinselBausperren.orEmpty()
    val offeneBaufelder = remember(wirtschaftsAktionen, bausperren) {
        wirtschaftsAktionen.filterIsInstance<SpielAktion.Offshore.BohrinselBauen>().map { it.feld } + bausperren
    }
    val schwebekarten = remember(wirtschaftsInhalt, wirtschaftsModus, wirtschaftsAuswahl.ort,
        wirtschaftsAuswahl.zone, wirtschaftsAuswahl.vorschau, offeneBaufelder, bankBestaende, wirtschaftsSpieler,
        wirtschaftsModellkarten) {
        wirtschaftsInhalt?.let { wirtschaftsAuswahl.karten(it, offeneBaufelder, wirtschaftsSpieler, wirtschaftsModellkarten) }.orEmpty()
            .mapNotNull { karte ->
                val bank = bankBestaende[karte.ort]
                when {
                    bank == null -> karte
                    wirtschaftsModus == WirtschaftsModus.REICHSWIRTSCHAFT -> karte.copy(bankBestand = bank)
                    else -> null
                }
            }
    }
    val aktiverWirtschaftsweg = wirtschaftsInhalt?.let(wirtschaftsAuswahl::weg).orEmpty()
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
    // On large boards, one renderable per terrain type avoids thousands of
    // SceneView nodes and still keeps buildings and deposits as separate models.
    val gebuendeltesLand = spielDarstellung && modell.hexagon.radius >= 32
    val abgeschraegtesGelaende = spielDarstellung || modell.zeigeWasserFlaeche
    val benoetigteModelle = remember(modell, abgeschraegtesGelaende, gebuendeltesLand, zeigeZentralbank) {
        val landModelle = if (gebuendeltesLand) emptyList() else
            listOf(SpielbrettModellAsset.GELAENDE_EBENE.fuerDarstellung(abgeschraegtesGelaende)) +
                modell.auflagen.mapNotNull { it.typ.modellAsset?.fuerDarstellung(abgeschraegtesGelaende) }
        (landModelle +
            modell.eckObjekte.mapNotNull { it.typ.modellAsset } +
            modell.kantenObjekte.mapNotNull { it.typ.modellAsset } +
            modell.feldObjekte.mapNotNull { it.typ.modellAsset } +
            listOfNotNull(SpielbrettModellAsset.ZENTRALBANK.takeIf { zeigeZentralbank })).toSet()
    }
    LaunchedEffect(modelle, benoetigteModelle) { modelle.laden(context, benoetigteModelle) }
    val environmentLoader = rememberEnvironmentLoader(engine)
    val environment = rememberEnvironment(environmentLoader)
    val cameraNode = rememberCameraNode(engine)
    val kartenDrehung = remember(cameraNode) { mutableStateOf(Quaternion()) }
    // Detach the SceneView subtree before releasing the loaders when the board is closed.
    if (!szeneAktiv) return
    if (de.teutonstudio.zentralbank.BuildConfig.DEBUG && spielDarstellung) {
        DisposableEffect(cameraNode, geometrie, wirtschaftsGebaeude) {
            val projektion: (KartenFeld) -> Offset? = { feld ->
                val punkt = geometrie.dreieck(feld.zu3DPosition()).mittelpunkt
                cameraNode.view?.worldToScreen(Position(punkt.x, OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE, punkt.z))
                    ?.let { Offset(it.x, it.y) }
            }
            val wirtschaftsProjektion: (KartenOrt) -> Offset? = { projektionen.weltkarten.value[it]?.untereMitte }
            val weltkartenGeometrie: (KartenOrt) -> WeltkartenGeometrie? = { projektionen.weltkartenDaten[it]?.geometrie }
            val bauwerkProjektion: (KartenOrt) -> Offset? = { ort ->
                wirtschaftsGebaeude[ort]?.let { ziel ->
                    cameraNode.view?.worldToScreen(Position(
                        ziel.infoPosition.x, (ziel.trefferAnfang.y + ziel.trefferEnde.y) / 2f, ziel.infoPosition.z,
                    ))?.let { Offset(it.x, it.y) }
                }
            }
            Spielbrett3DInstrumentierung.wirtschaftsProjektion = wirtschaftsProjektion
            Spielbrett3DInstrumentierung.weltkartenGeometrie = weltkartenGeometrie
            Spielbrett3DInstrumentierung.feldProjektion = projektion
            Spielbrett3DInstrumentierung.bauwerkProjektion = bauwerkProjektion
            onDispose {
                if (Spielbrett3DInstrumentierung.wirtschaftsProjektion === wirtschaftsProjektion) {
                    Spielbrett3DInstrumentierung.wirtschaftsProjektion = null
                }
                if (Spielbrett3DInstrumentierung.weltkartenGeometrie === weltkartenGeometrie) {
                    Spielbrett3DInstrumentierung.weltkartenGeometrie = null
                }
                if (Spielbrett3DInstrumentierung.feldProjektion === projektion) {
                    Spielbrett3DInstrumentierung.feldProjektion = null
                }
                if (Spielbrett3DInstrumentierung.bauwerkProjektion === bauwerkProjektion) {
                    Spielbrett3DInstrumentierung.bauwerkProjektion = null
                }
            }
        }
    }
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
    val aktuellerPlanungsEmpfaenger = rememberUpdatedState(beiPlanungsOrt)
    val aktuellerSeewegEmpfaenger = rememberUpdatedState(beiAktivemSeeweg)
    val aktuellerBauwerkKlick = rememberUpdatedState(beiBauwerkBeruehrt)
    val aktuelleWirtschaftsansicht = rememberUpdatedState(aktiveAnsicht == KartenAnsicht.WIRTSCHAFTLICH)
    val automatischSichtbareKarten = rememberUpdatedState(bankBestaende.keys + schwebekarten.map { it.ort })
    val weltkartenKlick = rememberWeltkartenKlick(eingabeAktiv, wirtschaftsInhalt, wirtschaftsAuswahl,
        wirtschaftOffen, schwebekarten.map { it.ort } + kartenSichtbarkeit.filterValues { it }.keys,
        bankBestaende, beiAnleihenregisterOeffnen, abrechnungsOrte.keys, { abrechnungsOrt = it })
    val aktuellerWeltkartenKlick = rememberUpdatedState(weltkartenKlick)
    val betrachtungsGesten = remember(
        betrachtungsStatus,
        cameraNode,
        geometrie,
        modell.hexagon,
        modell.unbegrenztesBearbeitungsRaster,
        bauwerkHoverZiele,
        auswahlZiele,
        wirtschaftsGebaeude,
    ) {
        BetrachtungsGesten(betrachtungsStatus) { x, y ->
            aktuellerPlanungsEmpfaenger.value?.let { waehleOrt ->
                val strahl = cameraNode.view?.screenToRay(x, y) ?: return@BetrachtungsGesten
                if (abs(strahl.direction.y) < 0.0001f) return@BetrachtungsGesten
                val distanz = (PLANUNGS_RASTER_HOEHE - strahl.origin.y) / strahl.direction.y
                if (distanz >= 0f) {
                    val punkt = BrettPunkt(
                        strahl.origin.x + strahl.direction.x * distanz,
                        strahl.origin.z + strahl.direction.z * distanz,
                    )
                    geometrie.planungsOrt(punkt, modell.hexagon)?.let(waehleOrt)
                }
                return@BetrachtungsGesten
            }
            val pixel = Offset(x, y)
            val kartentreffer = projektionen.weltkarten.value.entries.asSequence()
                .filter { (_, lage) -> lage.rechteck.contains(pixel) }
                .minByOrNull { it.value.tiefe }
            if (kartentreffer != null) {
                val (ort, lage) = kartentreffer
                val inhalt = projektionen.weltkartenDaten[ort]?.inhalt
                if (lage.titelRechteck.contains(pixel)) {
                    if (inhalt?.katalog != null) katalogZiel = inhalt.katalog
                    if (inhalt?.katalog != null || inhalt?.abrechnung == true) return@BetrachtungsGesten
                }
                if (aktuellerWeltkartenKlick.value[ort]?.invoke() == true) return@BetrachtungsGesten
            }
            val strahl = cameraNode.view?.screenToRay(x, y) ?: return@BetrachtungsGesten
            val bodenTreffer by lazy(LazyThreadSafetyMode.NONE) {
                val richtungY = strahl.direction.y
                if (abs(richtungY) < 0.0001f) null else {
                    val faktor = -strahl.origin.y / richtungY
                    if (faktor < 0f) null else {
                        val punkt = BrettPunkt(
                            x = strahl.origin.x + strahl.direction.x * faktor,
                            z = strahl.origin.z + strahl.direction.z * faktor,
                        )
                        if (modell.unbegrenztesBearbeitungsRaster) geometrie.unbegrenzterTreffer(punkt)
                        else geometrie.treffer(punkt)
                    }
                }
            }
            val bauwerkKlick = aktuellerBauwerkKlick.value
            val trefferZiele = if (modusAktiv.value || bauwerkKlick != null) bauwerkHoverZiele else auswahlZiele
            val strahlTreffer = trefferZiele.findeTreffer(
                ursprungX = strahl.origin.x,
                ursprungY = strahl.origin.y,
                ursprungZ = strahl.origin.z,
                richtungX = strahl.direction.x,
                richtungY = strahl.direction.y,
                richtungZ = strahl.direction.z,
            )
            val auswahlWirtschaft = aktuelleWirtschaft.value.takeIf { modusAktiv.value }
            val wirtschaftsGebaeudeWaehlen = bauwerkKlick == null && if (auswahlWirtschaft == null) {
                aktuelleWirtschaftsansicht.value
            } else {
                wirtschaftsAuswahl.modus == WirtschaftsModus.GEBAEUDE
            }
            val angeklicktesBauwerk = if (wirtschaftsGebaeudeWaehlen && strahlTreffer?.kartenOrt() !in wirtschaftsGebaeude) {
                wirtschaftsGebaeude.wirtschaftsGebaeudeTreffer(strahlTreffer, bodenTreffer)
            } else strahlTreffer
            val objektOrt = angeklicktesBauwerk?.kartenOrt()
            if (objektOrt != null && bauwerkKlick?.invoke(objektOrt) == true) {
                return@BetrachtungsGesten
            }
            if (objektOrt != null && objektOrt in wirtschaftsGebaeude) {
                val sichtbar = kartenSichtbarkeit[objektOrt] ?: (objektOrt in automatischSichtbareKarten.value)
                kartenSichtbarkeit = kartenSichtbarkeit + (objektOrt to !sichtbar)
                if (angeklicktesBauwerk.typ.form == SpielObjektForm.GESCHAEFTSBANK) return@BetrachtungsGesten
            }
            if (auswahlWirtschaft != null && objektOrt != null) {
                wirtschaftsAuswahl.waehle(objektOrt, auswahlWirtschaft, angeklicktesBauwerk.objektId)
                return@BetrachtungsGesten
            }
            angehefteteBauwerke = angeklicktesBauwerk
                ?.let { ziel -> bauwerkHoverZiele.angehefteteZieleFuer(ziel) }
                .orEmpty()
            aktuellerSeewegEmpfaenger.value?.invoke(angeklicktesBauwerk?.objektId)
            bodenTreffer?.let {
                if (auswahlWirtschaft == null) {
                    aktuellerBeruehrungsEmpfaenger.value?.invoke(it)
                } else {
                    val zielmodus = if (wirtschaftsAuswahl.modus == WirtschaftsModus.HANDELSWEG) KartenZielModus.KANTE
                        else KartenZielModus.FELD
                    it.zuKartenOrt(zielmodus)?.let { ort -> wirtschaftsAuswahl.waehle(ort, auswahlWirtschaft) }
                }
            }
        }
    }
    val aktuelleGesten = rememberUpdatedState(betrachtungsGesten)

    val wasserMaterial = remember(materialLoader) {
        materialLoader.createColorInstance(color = WasserFarbe, metallic = 0.08f, roughness = 0.28f)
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
    val brettMaterialien = remember(materialLoader) { SpielbrettMaterialien(materialLoader) }
    // Verfügbarkeit ist Snapshot-State: neue Assets invalidieren die Aufteilung, Kameragesten nicht.
    val landModelleVerarbeitet by remember(modelle, modell.auflagen, abgeschraegtesGelaende, gebuendeltesLand) {
        derivedStateOf {
            gebuendeltesLand || modell.auflagen.all {
                modelle.verarbeitet(it.typ.modellAsset?.fuerDarstellung(abgeschraegtesGelaende))
            }
        }
    }
    val objektDarstellung = remember(modell.eckObjekte, modell.kantenObjekte, modell.feldObjekte) {
        modell.objektDarstellung()
    }
    val sichtbareObjekte = remember(objektDarstellung, vorkommenSichtbar, zeigeAnsichtsmodi) {
        if (aktiveAnsicht == null) objektDarstellung else objektDarstellung.copy(
            felder = objektDarstellung.felder.filterNot {
                val asset = it.typ.modellAsset
                asset?.istVorkommen == true && (!vorkommenSichtbar || asset.istOelvorkommen)
            },
        )
    }
    val oelfelder = remember(modell.feldObjekte) {
        modell.feldObjekte.mapNotNull { objekt ->
            val hoehe = when (objekt.typ.modellAsset) {
                SpielbrettModellAsset.VORKOMMEN_WASSEROEL -> WASSER_DREIECK_HOEHE
                SpielbrettModellAsset.VORKOMMEN_ROHOEL -> OBJEKT_BASIS_HOEHE
                else -> return@mapNotNull null
            }
            objekt.position to (hoehe + 0.015f)
        }.toMap()
    }
    val oelflaeche = remember(geometrie, oelfelder, aktiveAnsicht?.zeigtVorkommen) {
        if (aktiveAnsicht?.zeigtVorkommen == true) erstelleOelflaechenMesh(geometrie, oelfelder) else null
    }
    val oelMaterial = remember(materialLoader) {
        materialLoader.doppelseitigesMaterial(Color(0xFF292238), rauheit = 0.22f)
    }
    val belegteFelder = remember(objektDarstellung.felder) {
        objektDarstellung.felder.filter {
            it.typ.form != SpielObjektForm.MARKIERUNG || it.typ.modellAsset?.istVorkommen == true
        }.map { it.position }.toSet()
    }
    val gelaende by key(geometrie, modelle, abgeschraegtesGelaende) {
        produceState<BrettGelaende?>(null, modell.auflagen, modell.zeigeWasserFlaeche,
            landModelleVerarbeitet, gebuendeltesLand) {
            if (!landModelleVerarbeitet) return@produceState
            val (glbAuflagen, ersatzAuflagen) =
                if (gebuendeltesLand) emptyList<DreieckAuflage>() to modell.auflagen
                else modell.auflagen.partition { modelle.verfuegbar(it.typ.modellAsset?.fuerDarstellung(abgeschraegtesGelaende)) }
            // Ein neues Mesh ersetzt das sichtbare Gelände erst nach abgeschlossener Berechnung.
            value = withContext(Dispatchers.Default) {
                val gebirgsAuflagen = ersatzAuflagen.filter {
                    it.ebene == AuflagenEbene.LAND && it.typ.relief == DreieckRelief.GEBIRGE
                }
                BrettGelaende(
                    auflagen = modell.auflagen,
                    ersatz = erstelleAbgeschraegteGelaendeMeshes(geometrie, ersatzAuflagen),
                    sockel = erstelleAbgeschraegteGelaendeMeshes(geometrie, glbAuflagen,
                        oberkante = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE -
                            MODELL_BODEN_DICKE * gelaendeModellSkalierung + 0.001f, bevelHoehe = 0f),
                    wasser = if (modell.zeigeWasserFlaeche) {
                        erstelleWasserMesh(geometrie, modell.auflagen)
                    } else null,
                    gebirge = erstelleGebirgsPyramidenMesh(geometrie, gebirgsAuflagen),
                    gebirgsAuflagen = gebirgsAuflagen,
                )
            }
        }
    }
    LaunchedEffect(gelaende) {
        if (gelaende != null) Spielbrett3DInstrumentierung.gelaendeErzeugt()
    }
    val sichtbareAuflagen = gelaende?.auflagen ?: modell.auflagen
    val auflagenMaterialien = remember(brettMaterialien, sichtbareAuflagen) {
        sichtbareAuflagen.map(DreieckAuflage::typ).distinct().associateWith(brettMaterialien::auflage)
    }
    val wasserRandMesh = remember(geometrie, modell.zeigeWasserFlaeche) {
        if (modell.zeigeWasserFlaeche) {
            erstelleAbgeschraegtenWasserRand(geometrie)
        } else null
    }
    val gebirgsTyp = remember(sichtbareAuflagen) {
        sichtbareAuflagen.firstOrNull { auflage ->
            auflage.ebene == AuflagenEbene.LAND && auflage.typ.relief == DreieckRelief.GEBIRGE
        }?.typ
    }
    val verwendeteObjektTypen = remember(objektDarstellung) {
        (objektDarstellung.ecken.map(EckObjektAuflage::typ) +
            objektDarstellung.kanten.map(KantenObjektAuflage::typ) +
            objektDarstellung.felder.map(FeldObjektAuflage::typ)).distinct()
    }
    val landNachPosition = remember(sichtbareAuflagen) {
        sichtbareAuflagen.filter { it.ebene == AuflagenEbene.LAND }.associateBy { it.position }
    }
    val spezialAuflagen = remember(sichtbareAuflagen) {
        sichtbareAuflagen.filter { it.ebene == AuflagenEbene.SPEZIAL }
    }
    val bebauteFelder = remember(objektDarstellung) {
        objektDarstellung.felder.filter { it.typ.form != SpielObjektForm.MARKIERUNG }
            .map { it.position }.toSet()
    }
    val sichtbarerZentralbankStandort = remember(zeigeZentralbank, geometrie, gelaende?.auflagen, belegteFelder) {
        gelaende?.auflagen?.takeIf { zeigeZentralbank }?.let { zentralbankStandort(geometrie, it, belegteFelder) }
    }
    val gebirgsPyramidenMesh = remember(geometrie, gelaende, sichtbarerZentralbankStandort) {
        val gebirgsAuflagen = gelaende?.gebirgsAuflagen.orEmpty()
        if (sichtbarerZentralbankStandort != null && gebirgsAuflagen.any { it.position == sichtbarerZentralbankStandort.position }) {
            erstelleGebirgsPyramidenMesh(geometrie, gebirgsAuflagen.filterNot {
                it.position == sichtbarerZentralbankStandort.position
            })
        } else gelaende?.gebirge
    }
    val freizuhaltendeFelder = remember(belegteFelder, sichtbarerZentralbankStandort) {
        sichtbarerZentralbankStandort?.let { belegteFelder + it.position } ?: belegteFelder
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
        wasserMaterial.aktualisiereWasser(himmel.nachtAnteil)
        sternenMaterial.setColor(Color.White.copy(alpha = 0.92f * himmel.sterneSichtbarkeit))
        brettMaterialien.aktualisiereNacht(himmel.nachtAnteil)
    }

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
    val wasserGrundPfad = remember(wasserRandMesh, wasserAusdehnung) {
        if (wasserRandMesh == null) return@remember emptyList()
        val halbeAusdehnung = wasserAusdehnung / 2f
        val aussenKontur = listOf(
            Position2(x = -halbeAusdehnung, y = halbeAusdehnung),
            Position2(x = halbeAusdehnung, y = halbeAusdehnung),
            Position2(x = halbeAusdehnung, y = -halbeAusdehnung),
            Position2(x = -halbeAusdehnung, y = -halbeAusdehnung),
        )
        val brettAussparung = wasserRandMesh.aussenKontur
            .map { punkt ->
                Position2(x = punkt.x, y = -punkt.z)
            }
        aussenKontur + brettAussparung
    }
    val kameraDistanz = kameraAbstand / min(transformation.zoom, maximalerZoom)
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
    val objektAuswahl = if (!eingabeAktiv || wirtschaftOffen) emptyList() else angehefteteBauwerke
        .ifEmpty { listOfNotNull(bauwerkUnterZeiger) }
        .filter { sichtbarInAnsicht(it) && it.kartenOrt() !in bankBestaende }
    val sichtbareBauwerkInfos = objektAuswahl.takeUnless { aktiveAnsicht == KartenAnsicht.WIRTSCHAFTLICH }.orEmpty()
    val hoverKarte = bauwerkUnterZeiger?.kartenOrt().takeIf {
        eingabeAktiv && !wirtschaftOffen && angehefteteBauwerke.isEmpty() && it !in kartenSichtbarkeit
    }
    val einzelkarten = remember(kartenSichtbarkeit, hoverKarte, gebaeudekarten) {
        (kartenSichtbarkeit.filterValues { it }.keys + listOfNotNull(hoverKarte)).mapNotNull(gebaeudekarten::get)
    }
    val baukosten = remember(eingabeAktiv, einzelkarten, wirtschaftsGebaeude, aktiveAnsicht, vorgemerkteBaukosten) {
        if (!eingabeAktiv) emptyMap() else buildMap {
            vorgemerkteBaukosten.forEach { (ort, mengen) ->
                if (mengen.values.any { it > 0 }) put(ort, mengen)
            }
            if (aktiveAnsicht == KartenAnsicht.WIRTSCHAFTLICH) {
                einzelkarten.forEach { karte ->
                    val typ = wirtschaftsGebaeude[karte.ort]?.typ
                    if (typ != null && typ.form != SpielObjektForm.HAUPTBAHNHOF && karte.ort !in this &&
                        typ.baukosten.values.any { it > 0 }) {
                        put(karte.ort, typ.baukosten)
                    }
                }
            }
        }
    }
    val weltkarten = rememberBauwerkWeltkarten(
        schwebekarten, einzelkarten, baukosten, bankBestaende, kartenSichtbarkeit,
        wirtschaftsGebaeude, abrechnungsOrte.keys, geometrie, modell.hexagon,
    )
    val infosAmRand = sichtbareBauwerkInfos.any { it.kartenOrt() in wirtschaftsGebaeude }
    val infoAnker = rememberBauwerkInfoAnker(sichtbareBauwerkInfos, infosAmRand)
    val himmelsAnker = remember(geometrie, modell.himmelsausrichtung, modell.zeigeWasserFlaeche, spielDarstellung) {
        if (modell.zeigeWasserFlaeche && spielDarstellung) himmelsAnker(
            modell.himmelsausrichtung, geometrie.ursprung, geometrie.breite / 2f, geometrie.tiefe / 2f,
        ) else emptyList()
    }

    fun projiziereKarten() {
        projektionen.aktualisiere(
            view, cameraNode, weltkarten, kartenDrehung.value, infoAnker, himmelsAnker, aktiverWirtschaftsweg, geometrie,
        )
    }

    SideEffect {
        cameraNode.position = kameraPosition
        cameraNode.lookAt(targetWorldPosition = fokusPosition, smooth = false)
        kartenDrehung.value = weltkartenDrehung(cameraNode.worldQuaternion)
        projiziereKarten()
    }

    var auswahlHoehe by remember { mutableIntStateOf(0) }
    val dichteEinheit = LocalDensity.current
    val layoutRichtung = LocalLayoutDirection.current
    val sichererFreiraum = kartenOverlayFreiraum(bauwerkInfoFreiraum)
    val overlayFreiraum = if (aktiveAnsicht == null) sichererFreiraum else PaddingValues(
        start = sichererFreiraum.calculateStartPadding(layoutRichtung),
        top = sichererFreiraum.calculateTopPadding() + with(dichteEinheit) { auswahlHoehe.toDp() } + 4.dp,
        end = sichererFreiraum.calculateEndPadding(layoutRichtung),
        bottom = sichererFreiraum.calculateBottomPadding(),
    )
    Box(modifier = modifier.fillMaxSize()) {
        SceneView(
            surfaceType = if (eingebetteteVorschau) SurfaceType.TextureSurface else SurfaceType.Surface,
            modifier = Modifier
                .matchParentSize()
                .onSizeChanged { groesse -> ansichtsGroesse = groesse }
                .pointerInput(auswahlZiele, cameraNode, hoverZeiger, spielDarstellung, eingabeAktiv) {
                    awaitPointerEventScope {
                        while (true) {
                            val ereignis = awaitPointerEvent(PointerEventPass.Initial)
                            val aenderung = ereignis.changes.firstOrNull()
                            val schwebt = spielDarstellung && eingabeAktiv && aenderung != null &&
                                (aenderung.type == PointerType.Mouse || aenderung.type == PointerType.Stylus) &&
                                ereignis.changes.none { it.pressed } &&
                                (ereignis.type == PointerEventType.Enter || ereignis.type == PointerEventType.Move)
                            if (aenderung != null && schwebt) {
                                hoverZeiger.aktualisieren(aenderung.position, schwebend = true)
                            } else {
                                hoverZeiger.entfernen()
                                hoverBild.value = null
                            }
                            when (ereignis.type) {
                                PointerEventType.Exit -> {
                                    bauwerkUnterZeiger = null
                                    if (angehefteteBauwerke.isEmpty()) {
                                        aktuellerSeewegEmpfaenger.value?.invoke(null)
                                    }
                                }
                                PointerEventType.Enter,
                                PointerEventType.Move -> if (
                                    eingabeAktiv && ereignis.changes.none { it.pressed } &&
                                    (aenderung?.type == PointerType.Mouse || aenderung?.type == PointerType.Stylus)
                                ) {
                                    val strahl = cameraNode.view?.screenToRay(
                                        aenderung.position.x,
                                        aenderung.position.y,
                                    )
                                    bauwerkUnterZeiger = strahl?.let { aktuellerStrahl ->
                                        auswahlZiele.findeTreffer(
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
                when (ereignis.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE,
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        hoverZeiger.entfernen()
                        hoverBild.value = null
                    }
                }
                if (eingabeAktiv) {
                    aktuelleGesten.value.verarbeite(
                        ereignis = ereignis,
                        ansichtsGroesse = ansichtsGroesse,
                        szenengroesse = szenengroesse,
                        maximalerZoom = maximalerZoom,
                    )
                } else {
                    !eingebetteteVorschau
                }
            },
            onFrame = {
                val hoverAnsicht = cameraNode.view
                val zeiger = hoverZeiger.position.takeIf { spielDarstellung && eingabeAktiv }
                val strahl = zeiger?.let { hoverAnsicht?.screenToRay(it.x, it.y) }?.let {
                    KartenHoverStrahl(GelaendeMeshVektor(it.origin.x, it.origin.y, it.origin.z),
                        GelaendeMeshVektor(it.direction.x, it.direction.y, it.direction.z))
                }
                val neuesHoverBild = hoverProjektion?.bild(zeiger, strahl, ansichtsGroesse) { punkt ->
                    hoverAnsicht?.worldToScreen(Position(punkt.x, punkt.y, punkt.z))?.let { Offset(it.x, it.y) }
                }
                if (hoverBild.value != neuesHoverBild) hoverBild.value = neuesHoverBild
                projiziereKarten()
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
                    position = Position(y = WASSER_AUSSEN_HOEHE),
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
                gelaende?.wasser?.let { meshDaten ->
                    key("wasserflaeche") {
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
                                y = WASSER_AUSSEN_HOEHE + HIMMELSRICHTUNG_ABSTAND_ZUM_WASSER,
                            ),
                            rotation = Rotation(y = transformation.azimutGrad),
                        )
                    }
                }
            }

            if (sichtbarerZentralbankStandort != null) {
                val asset = SpielbrettModellAsset.ZENTRALBANK
                SpielbrettModellNode(
                    modelle, asset,
                    position = Position(
                        x = sichtbarerZentralbankStandort.mittelpunkt.x,
                        y = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE,
                        z = sichtbarerZentralbankStandort.mittelpunkt.z,
                    ),
                    scale = Scale((AUFLAGEN_RADIUS - 2f * GELAENDE_BEVEL_BREITE) /
                        sqrt(asset.breite * asset.breite + asset.tiefe * asset.tiefe)),
                )
            }

            rasterMeshes.forEachIndexed { index, mesh ->
                key("bearbeitungsraster", index) {
                    AbgeschraegtesGelaendeNode(mesh, grundMaterialien[index])
                }
            }

            if (!gebuendeltesLand) {
                LandModellNodes(geometrie, landNachPosition, freizuhaltendeFelder, modelle, gelaendeModellSkalierung, abgeschraegtesGelaende)
            }

            gelaende?.sockel.orEmpty().forEach { (typ, meshDaten) ->
                key("gelaende-sockel", typ) {
                    AbgeschraegtesGelaendeNode(meshDaten, auflagenMaterialien.getValue(typ))
                }
            }
            gelaende?.ersatz.orEmpty().forEach { (typ, meshDaten) ->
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

            if (oelflaeche != null) {
                key("oelvorkommen") { AbgeschraegtesGelaendeNode(oelflaeche, oelMaterial) }
            }
            BrettObjektNodes(sichtbareObjekte, geometrie, modelle, objektMaterialien, bebauteFelder,
                himmel.nachtAnteil, verwaltungsKernMaterialien, verwaltungsHaloMaterialien)
            PlanungsRasterNodes(geometrie, materialLoader, beiPlanungsOrt != null, gewaehlterPlanungsOrt)
            WeltkartenNodes(weltkarten, kartenDrehung)
        }
        if (spielDarstellung && eingabeAktiv) KartenHoverEbene(hoverBild, Modifier.matchParentSize())
        SpielbrettRendererOptionen(view)
        if (wirtschaftsInhalt != null && eingabeAktiv) {
            if (aktiverWirtschaftsweg.isNotEmpty()) Canvas(Modifier.matchParentSize()) {
                val route = wirtschaftsAuswahl.handelsweg(wirtschaftsInhalt)
                val farbe = when (route?.zustand) {
                    de.teutonstudio.zentralbank.fachlogik.beobachtung.HandelswegZustand.BLOCKIERT,
                    de.teutonstudio.zentralbank.fachlogik.beobachtung.HandelswegZustand.UNTERBROCHEN -> Color(0xFFFF6559)
                    de.teutonstudio.zentralbank.fachlogik.beobachtung.HandelswegZustand.OELABHOLUNG -> Color(0xFFFFC45B)
                    else -> Color(0xFF63DDE1)
                }
                projektionen.wirtschaftsweg.value.forEachIndexed { index, (a, b) ->
                    val ende = (route?.nach as? KartenOrt.Ecke)?.position
                    val pfeil = index == projektionen.wirtschaftsweg.value.lastIndex && ende != null && route?.schienenweg == false
                    drawLine(farbe, a, b, strokeWidth = 3.dp.toPx())
                    if (pfeil) {
                        val letzteKante = aktiverWirtschaftsweg.last()
                        val (von, nach) = if (letzteKante.anfang == ende) b to a else a to b
                        val richtung = nach - von
                        val laenge = richtung.getDistance()
                        if (laenge > 1f) {
                            val spitze = von + richtung * 0.8f
                            val einheit = richtung / laenge
                            val quer = Offset(-einheit.y, einheit.x)
                            val basis = spitze - einheit * 10.dp.toPx()
                            drawLine(farbe, spitze, basis + quer * 5.dp.toPx(), 3.dp.toPx())
                            drawLine(farbe, spitze, basis - quer * 5.dp.toPx(), 3.dp.toPx())
                        }
                    }
                }
            }
            if (aktiveAnsicht == null || wirtschaftOffen) {
                WirtschaftsKartenEbene(wirtschaftsInhalt, wirtschaftsAuswahl, overlayFreiraum,
                    wirtschaftsAktionen, beiWirtschaftsAktion, Modifier.matchParentSize(),
                    zeigeAuswahl = aktiveAnsicht == null)
            }
        }
        if (modell.zeigeWasserFlaeche && spielDarstellung) {
            HimmelsrichtungenEbene(projektionen.himmelsrichtungen, ansichtsGroesse, Modifier.matchParentSize())
        }
        val weltkartenInhalte = remember(weltkarten) { weltkarten.mapValues { (_, karte) -> karte.inhalt } }
        WeltkartenSemantik(
            weltkartenInhalte, projektionen.weltkarten,
            { ort -> aktuellerWeltkartenKlick.value[ort]?.invoke() == true },
            { ziel -> katalogZiel = ziel; true }, Modifier.matchParentSize(), klickbareOrte = weltkartenKlick.keys,
        )
        BauwerkInfoEbene(
            ziele = sichtbareBauwerkInfos,
            positionen = projektionen.bauwerke,
            ansichtsGroesse = ansichtsGroesse,
            freiraum = overlayFreiraum,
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
            ansicht = aktiveAnsicht,
            nurRandliste = infosAmRand,
        )
        if (aktiveAnsicht != null && eingabeAktiv) {
            KartenAnsichtsAuswahl(
                ansicht = aktiveAnsicht,
                beiWechsel = {
                    ansicht = it
                    wirtschaftsAuswahl.modus = null
                    bauwerkUnterZeiger = null
                },
                wirtschaft = wirtschaftsInhalt,
                wirtschaftsAuswahl = wirtschaftsAuswahl,
                modifier = Modifier.align(Alignment.TopStart).padding(sichererFreiraum)
                    .onSizeChanged { auswahlHoehe = it.height },
            )
        }
    }
    katalogZiel?.let { ziel -> KatalogDialog(startZiel = ziel) { katalogZiel = null } }
    abrechnungsOrt?.let { ort ->
        val titel = abrechnungsOrte[ort]
        if (titel != null) {
            StandortAbrechnungDialog(
                titel = titel,
                zone = abrechnungsStand?.zonen?.firstOrNull { it.standort == ort.position },
                vorschau = wirtschaftsAuswahl.vorschau && wirtschaft?.naechsterProzug != null,
                stand = abrechnungsStand,
                aktionen = wirtschaftsAktionen,
                beiAktion = beiWirtschaftsAktion,
                beiSchliessen = { abrechnungsOrt = null },
                beiGebaeude = if (wirtschaftsModus == WirtschaftsModus.BAHNHOF && wirtschaftsInhalt != null) {
                    { gebaeude ->
                        wirtschaftsAuswahl.modus = WirtschaftsModus.GEBAEUDE
                        wirtschaftsAuswahl.waehle(gebaeude, wirtschaftsInhalt)
                        abrechnungsOrt = null
                    }
                } else null,
            )
        }
    }
}

private fun MaterialInstance.aktualisiereWasser(nachtAnteil: Float) {
    setColor(lerp(WasserFarbe, NachtWasserFarbe, nachtAnteil))
    setMetallic(0.08f + 0.52f * nachtAnteil)
    setRoughness(0.28f - 0.15f * nachtAnteil)
    setReflectance(0.45f + 0.4f * nachtAnteil)
}

@Composable
private fun SpielbrettRendererOptionen(view: View) {
    // Nach SceneView anwenden, da dessen initiales Profil die Optionen überschreibt.
    LaunchedEffect(view) {
        view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply { enabled = false }
        view.bloomOptions = view.bloomOptions.apply { enabled = false }
    }
}

@Composable
internal fun BauwerkInfoEbene(
    ziele: List<BauwerkHoverZiel>,
    positionen: State<Map<String, SchwebekartenAnker>>,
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
    ansicht: KartenAnsicht? = null,
    nurRandliste: Boolean = false,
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
    val listenBreitePixel = min(
        with(dichte) { 300.dp.toPx() },
        verfuegbareBreitePixel,
    )
    var kartenHoehen by remember {
        mutableStateOf<Map<String, Int>>(emptyMap())
    }
    if (listenBreitePixel <= 0f || verfuegbareHoehePixel <= 0f) return
    val listenBreite = with(dichte) { listenBreitePixel.toDp() }
    val maximaleKartenHoehe = with(dichte) { verfuegbareHoehePixel.toDp() }

    val zustand = rememberSaveableStateHolder()
    val zieleNachSchluessel = remember(ziele) { ziele.associateBy { it.schluessel } }
    val beweglicheIdsNachZiel = rememberBeweglicheTruppenNachZiel(zieleNachSchluessel, beweglicheTruppen)
    val schluessel = zieleNachSchluessel.keys
    val truppenAuswahlen = remember { mutableStateMapOf<String, TruppenInfoAuswahl>() }
    var letzteSchluessel by remember { mutableStateOf(emptySet<String>()) }
    SideEffect {
        truppenAuswahlen.entries.removeAll { (key, auswahl) ->
            auswahl.ids != beweglicheIdsNachZiel[key]
        }
        if (letzteSchluessel != schluessel) {
            (letzteSchluessel - schluessel).forEach(zustand::removeState)
            kartenHoehen = kartenHoehen.filterKeys { it in schluessel }
            letzteSchluessel = schluessel
        }
    }
    val anker = positionen.value
    val angezeigt = if (ziele.size > MAX_VERANKERTE_INFOKARTEN) emptyList() else ziele.filter { it.schluessel in anker }
    val kartenBreiten = remember(ziele, listenBreite) {
        val verfuegbareKartenBreite = (listenBreite - 16.dp).coerceAtLeast(1.dp)
        ziele.associate { ziel ->
            ziel.schluessel to (ziel.kartenBreite() + 64.dp).coerceAtMost(verfuegbareKartenBreite)
        }
    }
    val rahmen = Rect(sicherheitsBereich.links, sicherheitsBereich.oben,
        ansichtsGroesse.width - sicherheitsBereich.rechts, ansichtsGroesse.height - sicherheitsBereich.unten)
    val platziert = buildMap {
        val belegt = mutableListOf<Rect>()
        for (ziel in angezeigt) {
            val hoehe = kartenHoehen[ziel.schluessel] ?: continue
            val groesse = IntSize(with(dichte) { kartenBreiten.getValue(ziel.schluessel).roundToPx() },
                hoehe.coerceAtMost(rahmen.height.toInt()))
            val platz = karteAmAnker(anker.getValue(ziel.schluessel).position, groesse)
            if (platz.overlaps(rahmen) && belegt.none(platz::overlaps)) {
                put(ziel.schluessel, platz)
                belegt.add(platz)
            }
        }
    }
    val ueberlauf = angezeigt.any { it.schluessel in kartenHoehen && it.schluessel !in platziert }
    if (nurRandliste || ziele.size > MAX_VERANKERTE_INFOKARTEN || ueberlauf) {
        val liste = rememberLazyListState()
        LaunchedEffect(ziele.firstOrNull()?.schluessel) { liste.scrollToItem(0) }
        Box(modifier = modifier) {
            Surface(modifier = Modifier.width(listenBreite).heightIn(max = maximaleKartenHoehe)
                .offset { IntOffset((ansichtsGroesse.width - sicherheitsBereich.rechts - listenBreitePixel).roundToInt(),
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
                                    ziel, aufwertbareEcken, aenderbareSeewege, beweglicheIdsNachZiel.getValue(ziel.schluessel),
                                    beiEckgebaeudeAufwerten, beiSeewegRouteAendern, beiTruppenBewegen,
                                    Modifier.width(kartenBreiten.getValue(ziel.schluessel)).heightIn(max = maximaleKartenHoehe),
                                    truppenAuswahlen[ziel.schluessel],
                                    { truppenAuswahlen[ziel.schluessel] = it }, ansicht)
                            }
                        }
                    }
                }
            }
        }
        return
    }
    Box(modifier = modifier) {
        angezeigt.forEach { ziel ->
            val position = platziert[ziel.schluessel]
            key("bauwerk-info-karte", ziel.schluessel) {
                zustand.SaveableStateProvider(ziel.schluessel) {
                    BauwerkInfoKarte(
                        ziel = ziel, aufwertbareEcken = aufwertbareEcken,
                        aenderbareSeewege = aenderbareSeewege, beweglicheIds = beweglicheIdsNachZiel.getValue(ziel.schluessel),
                        beiEckgebaeudeAufwerten = beiEckgebaeudeAufwerten,
                        beiSeewegRouteAendern = beiSeewegRouteAendern, beiTruppenBewegen = beiTruppenBewegen,
                        truppenAuswahl = truppenAuswahlen[ziel.schluessel],
                        beiTruppenAuswahl = { truppenAuswahlen[ziel.schluessel] = it },
                        ansicht = ansicht,
                        modifier = Modifier
                            .width(kartenBreiten.getValue(ziel.schluessel))
                            .heightIn(max = maximaleKartenHoehe)
                            .onSizeChanged { neueGroesse ->
                                if (kartenHoehen[ziel.schluessel] != neueGroesse.height) {
                                    kartenHoehen = kartenHoehen + (ziel.schluessel to neueGroesse.height)
                                }
                            }
                            .alpha(if (position == null) 0f else 1f)
                            .offset { IntOffset(position?.left?.roundToInt() ?: 0, position?.top?.roundToInt() ?: 0) },
                    )
                }
            }
        }
    }
}

/** Projektionsdaten bleiben beim Wiederaufbau der Szene erhalten. Nur die UI-Ebenen lesen sie. */
private class SpielbrettProjektionen {
    var weltkartenDaten = emptyMap<KartenOrt, Weltkarte>()
        private set
    val weltkarten = mutableStateOf<Map<KartenOrt, WeltkartenBildlage>>(emptyMap())
    val wirtschaftsweg = mutableStateOf<List<Pair<Offset, Offset>>>(emptyList())
    val bauwerke = mutableStateOf<Map<String, SchwebekartenAnker>>(emptyMap())
    val himmelsrichtungen = mutableStateOf<List<Pair<String, Offset>>>(emptyList())

    fun aktualisiere(
        view: View,
        kamera: CameraNode,
        weltkarten: Map<KartenOrt, Weltkarte>,
        kartenDrehung: Quaternion,
        infoAnker: Map<String, Pair<Position, Dp>>,
        himmelsAnker: List<Pair<String, Position>>,
        wirtschaftswegKanten: List<KartenKante>,
        geometrie: SpielbrettGeometrie,
    ) {
        himmelsrichtungen.value = himmelsAnker.mapNotNull { (text, welt) ->
            view.worldToScreen(welt)?.let { text to Offset(it.x, it.y) }
        }
        weltkartenDaten = weltkarten
        this.weltkarten.value = projiziereWeltkarten(view, kamera, weltkarten, kartenDrehung)
        bauwerke.value = projiziereAnker(view, kamera, infoAnker)
        wirtschaftsweg.value = wirtschaftswegKanten.mapNotNull { kante ->
            val start = geometrie.punkt(kante.anfang) ?: return@mapNotNull null
            val ende = geometrie.punkt(kante.ende) ?: return@mapNotNull null
            val a = view.worldToScreen(Position(start.x, OBJEKT_BASIS_HOEHE, start.z)) ?: return@mapNotNull null
            val b = view.worldToScreen(Position(ende.x, OBJEKT_BASIS_HOEHE, ende.z)) ?: return@mapNotNull null
            Offset(a.x, a.y) to Offset(b.x, b.y)
        }
    }

    private fun projiziereAnker(
        view: View,
        kamera: CameraNode,
        anker: Map<String, Pair<Position, Dp>>,
    ): Map<String, SchwebekartenAnker> = buildMap {
        val nahgrenze = kamera.near
        anker.forEach { (schluessel, daten) ->
            if (-kamera.getLocalPosition(daten.first).z <= nahgrenze) return@forEach
            val pixel = view.worldToScreen(daten.first) ?: return@forEach
            if (pixel.x.isFinite() && pixel.y.isFinite()) {
                put(schluessel, SchwebekartenAnker(Offset(pixel.x, pixel.y), daten.second))
            }
        }
    }
}

@Composable
private fun rememberSpielbrettProjektionen(): SpielbrettProjektionen = remember { SpielbrettProjektionen() }

@Composable
private fun rememberBauwerkWeltkarten(
    schwebekarten: List<WirtschaftsSchwebekarte>,
    einzelkarten: List<WirtschaftsSchwebekarte>,
    baukosten: Map<KartenOrt, Map<Rohstoff, Int>>,
    bankkarten: Map<KartenOrt, GeschaeftsbankBestand>,
    sichtbarkeit: Map<KartenOrt, Boolean>,
    gebaeude: Map<KartenOrt, BauwerkHoverZiel>,
    abrechnungsOrte: Set<KartenOrt.Ecke>,
    geometrie: SpielbrettGeometrie,
    hexagon: KartenHexagon,
): Map<KartenOrt, Weltkarte> {
    val inhalte = remember(schwebekarten, einzelkarten, baukosten, bankkarten, sichtbarkeit, gebaeude, abrechnungsOrte) {
        buildMap<KartenOrt, WeltkartenInhalt> {
            val wirtschaftskarten = einzelkarten.associateBy { it.ort } + schwebekarten.associateBy { it.ort }
            for (ort in wirtschaftskarten.keys + baukosten.keys + bankkarten.keys) {
                if (sichtbarkeit[ort] == false) continue
                val ziel = gebaeude[ort]
                val wirtschaft = wirtschaftskarten[ort] ?: ziel?.alsWirtschaftsModellkarte(ort)
                val bank = bankkarten[ort] ?: wirtschaft?.bankBestand ?:
                    ziel?.typ?.takeIf { it.form == SpielObjektForm.GESCHAEFTSBANK }?.bankBestand
                val katalog = when {
                    bank != null -> gebaeudeKatalogziel(null, "Geschäftsbank")
                    ziel != null -> gebaeudeKatalogziel(ziel.typ.modellAsset, ziel.typ.name)
                    ort in abrechnungsOrte && wirtschaft != null -> gebaeudeKatalogziel(null, wirtschaft.titel)
                    else -> null
                }
                put(ort, WeltkartenInhalt(
                    wirtschaft, if (bank == null) baukosten[ort].orEmpty() else emptyMap(), bank, katalog,
                    abrechnung = ort in abrechnungsOrte,
                ))
            }
        }
    }
    return remember(inhalte, gebaeude, geometrie, hexagon) {
        buildMap {
            inhalte.forEach { (ort, inhalt) ->
                if (ort is KartenOrt.Feld && !hexagon.enthaelt(ort.position)) return@forEach
                val ziel = gebaeude[ort]
                val basisBreite = ziel?.kartenUmriss?.weltBreite() ?: 0.46f
                val breite = basisBreite * 3f
                val unterkante = if (ziel == null) {
                    geometrie.kartenAnker(ort) ?: return@forEach
                } else Position(ziel.infoPosition.x, ziel.trefferEnde.y + basisBreite * 0.36f, ziel.infoPosition.z)
                val hoehe = breite * inhalt.texturHoehe / WELTKARTE_BITMAP_BREITE
                val position = Position(unterkante.x, unterkante.y + hoehe / 2f, unterkante.z)
                put(ort, Weltkarte(WeltkartenGeometrie(position, breite, hoehe), inhalt))
            }
        }
    }
}

@Composable
private fun rememberWeltkartenKlick(
    eingabeAktiv: Boolean,
    beobachtung: WirtschaftsBeobachtung?,
    auswahl: WirtschaftsKartenAuswahl,
    wirtschaftOffen: Boolean,
    kartenOrte: List<KartenOrt>,
    bankkarten: Map<KartenOrt, GeschaeftsbankBestand>,
    beiAnleihenregisterOeffnen: (() -> Unit)?,
    abrechnungsOrte: Set<KartenOrt.Ecke>,
    beiAbrechnung: (KartenOrt.Ecke) -> Unit,
): Map<KartenOrt, () -> Boolean> = remember(eingabeAktiv, beobachtung, auswahl, wirtschaftOffen,
    kartenOrte, bankkarten, beiAnleihenregisterOeffnen, abrechnungsOrte, beiAbrechnung) {
    if (!eingabeAktiv) return@remember emptyMap()
    buildMap {
        if (wirtschaftOffen && beobachtung != null) {
            kartenOrte.forEach { ort -> put(ort) { auswahl.waehle(ort, beobachtung); true } }
        }
        if (beiAnleihenregisterOeffnen != null) {
            bankkarten.keys.forEach { ort -> put(ort) { beiAnleihenregisterOeffnen(); true } }
        }
        abrechnungsOrte.forEach { ort ->
            put(ort) {
                if (beobachtung != null && auswahl.modus in setOf(WirtschaftsModus.BAHNHOF, WirtschaftsModus.ZONEN)) {
                    auswahl.waehle(ort, beobachtung)
                }
                beiAbrechnung(ort)
                true
            }
        }
    }
}

@Composable
private fun rememberBauwerkInfoAnker(sichtbareInfos: List<BauwerkHoverZiel>, nurRandliste: Boolean): Map<String, Pair<Position, Dp>> =
    remember(sichtbareInfos, nurRandliste) {
        if (nurRandliste || sichtbareInfos.size > MAX_VERANKERTE_INFOKARTEN) emptyMap() else {
            sichtbareInfos.associate { ziel ->
                ziel.schluessel to (ziel.infoPosition to ziel.kartenBreite())
            }
        }
    }

internal fun himmelsAnker(
    ausrichtung: de.teutonstudio.zentralbank.fachlogik.modell.KartenAusrichtung,
    ursprung: BrettPunkt,
    halbBreit: Float,
    halbTief: Float,
): List<Pair<String, Position>> {
    val rand = 0.32f
    fun marke(text: String, x: Float, z: Float) = text to Position(x, 0.025f, z)
    if (ausrichtung.modus == KartenHimmelsmodus.FEST) return listOf(
        marke("N", 0f, -halbTief - rand), marke("O", halbBreit + rand, 0f),
        marke("S", 0f, halbTief + rand), marke("W", -halbBreit - rand, 0f),
    )
    val nord = ausrichtung.modus == KartenHimmelsmodus.NORDPOL
    val pol = ausrichtung.polFeld?.let { grundDreieck(it.zu3DPosition(), ursprung).mittelpunkt }
        ?: BrettPunkt(0f, 0f)
    val randText = if (nord) "S" else "N"
    val links = if (nord) "O ↺" else "W ↺"
    val rechts = if (nord) "W ↻" else "O ↻"
    return listOf(
        (if (nord) "Nordpol" else "Südpol") to Position(pol.x, OBJEKT_BASIS_HOEHE, pol.z),
        marke("$randText · $links", -halbBreit - rand, 0f),
        marke("$randText · $rechts", halbBreit + rand, 0f),
        marke(randText, -halbBreit * 0.48f, -halbTief - rand),
        marke(randText, halbBreit * 0.48f, -halbTief - rand),
        marke(randText, -halbBreit * 0.48f, halbTief + rand),
        marke(randText, halbBreit * 0.48f, halbTief + rand),
    )
}

@Composable
private fun HimmelsrichtungenEbene(
    positionen: androidx.compose.runtime.State<List<Pair<String, Offset>>>,
    groesse: IntSize,
    modifier: Modifier,
) {
    Box(modifier) {
        positionen.value.forEach { (text, punkt) ->
            if (punkt.x.isFinite() && punkt.y.isFinite() && punkt.x in 15f..(groesse.width - 35f) &&
                punkt.y in 10f..(groesse.height - 20f)
            ) {
                Surface(
                    modifier = Modifier.offset { IntOffset(punkt.x.roundToInt() - 10, punkt.y.roundToInt() - 8) },
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(text, Modifier.padding(horizontal = 5.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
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
    beweglicheIds: List<String>,
    beiEckgebaeudeAufwerten: ((KartenEcke) -> Unit)?,
    beiSeewegRouteAendern: ((String) -> Unit)?,
    beiTruppenBewegen: ((List<String>) -> Unit)?,
    modifier: Modifier,
    truppenAuswahl: TruppenInfoAuswahl?,
    beiTruppenAuswahl: (TruppenInfoAuswahl) -> Unit,
    ansicht: KartenAnsicht?,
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
            val infos = ziel.typ.infos.filter { info ->
                info.bezeichnung != "Kosten" &&
                    (ansicht == null || info.bezeichnung !in listOf("Erträge", "Verbrauch"))
            }.ifEmpty {
                listOf(SpielObjektInfoEintrag("Gebäude", ziel.typ.name))
            }
            infos.forEach { info ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = info.bezeichnung,
                        modifier = Modifier.weight(0.42f),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(text = info.wert, modifier = Modifier.weight(0.58f), style = MaterialTheme.typography.bodyMedium)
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
                    Text("$anzahl von ${beweglicheIds.size}", Modifier.weight(1f), textAlign = TextAlign.Center)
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

@Composable
private fun SceneScope.PlanungsRasterNodes(
    geometrie: SpielbrettGeometrie,
    materialLoader: MaterialLoader,
    aktiv: Boolean,
    auswahl: KartenOrt?,
) {
    var raster by remember(geometrie) { mutableStateOf<PlanungsRasterMeshes?>(null) }
    LaunchedEffect(geometrie, aktiv) {
        if (aktiv && raster == null) {
            raster = withContext(Dispatchers.Default) { geometrie.planungsRaster { ensureActive() } }
        }
    }
    val materialien by remember(materialLoader) {
        lazy {
            listOf(
                Color(0xFF79DDFB).copy(alpha = 0.22f),
                Color(0xFF9AE9FF).copy(alpha = 0.40f),
                Color(0xFFFFCF85).copy(alpha = 0.62f),
                Color(0xFFFFDF6B).copy(alpha = 0.92f),
            ).map { farbe ->
                materialLoader.createUnlitColorInstance(farbe).apply {
                    setDepthWrite(false)
                    setDepthCulling(false)
                }
            }
        }
    }
    if (!aktiv) return
    val (feldMaterial, kantenMaterial, eckMaterial, auswahlMaterial) = materialien
    raster?.let {
        AbgeschraegtesGelaendeNode(it.felder, feldMaterial)
        AbgeschraegtesGelaendeNode(it.kanten, kantenMaterial)
        AbgeschraegtesGelaendeNode(it.ecken, eckMaterial)
    }
    val gewaehltesMesh = remember(geometrie, auswahl) { auswahl?.let(geometrie::planungsAuswahl) }
    gewaehltesMesh?.let { AbgeschraegtesGelaendeNode(it, auswahlMaterial) }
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

private data class BrettGelaende(
    val auflagen: List<DreieckAuflage>,
    val ersatz: Map<DreieckTyp, GelaendeMeshDaten>,
    val sockel: Map<DreieckTyp, GelaendeMeshDaten>,
    val wasser: GelaendeMeshDaten?,
    val gebirge: GelaendeMeshDaten?,
    val gebirgsAuflagen: List<DreieckAuflage>,
)

private data class ObjektAbmessungen(
    val radius: Float,
    val hoehe: Float,
    val seiten: Int,
)

private fun SpielbrettModellAsset.massstabFuerGrundflaeche(durchmesser: Float): Float = durchmesser / max(breite, tiefe)

private fun ObjektAbmessungen.schwebekartenUmriss(
    asset: SpielbrettModellAsset?,
    durchmesser: Float = radius * 2f,
    hoehenFaktor: Float = 1f,
): SchwebekartenUmriss {
    if (asset == null) return SchwebekartenUmriss(radius * 2f, radius * 2f, hoehe)
    val massstab = asset.massstabFuerGrundflaeche(durchmesser)
    return SchwebekartenUmriss(asset.breite * massstab, asset.tiefe * massstab, asset.hoehe * massstab * hoehenFaktor)
}

private fun BauwerkHoverZiel?.kartenBreite() = this?.kartenUmriss?.kartenBreite() ?: 116.dp

private fun SpielbrettGeometrie.kartenAnker(ort: KartenOrt): Position? {
    val punkt = when (ort) {
        is KartenOrt.Feld -> dreieck(ort.position.zu3DPosition()).mittelpunkt
        is KartenOrt.Ecke -> punkt(ort.position)
        is KartenOrt.Kante -> {
            val anfang = punkt(ort.position.anfang) ?: return null
            val ende = punkt(ort.position.ende) ?: return null
            BrettPunkt((anfang.x + ende.x) / 2f, (anfang.z + ende.z) / 2f)
        }
    }
    return punkt?.let { Position(it.x, OBJEKT_BASIS_HOEHE + 0.3f, it.z) }
}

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
    val feld: KartenFeld? = null,
    val kartenUmriss: SchwebekartenUmriss? = null,
) {
    fun kartenOrt(): KartenOrt? = when {
        feld != null -> KartenOrt.Feld(feld)
        ecke != null -> KartenOrt.Ecke(ecke)
        kante != null -> KartenOrt.Kante(kante)
        else -> null
    }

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
                val laenge = hypot(ende.x - anfang.x, ende.z - anfang.z)
                val asset = objekt.typ.modellAsset
                val kartenUmriss = when {
                    asset == null -> SchwebekartenUmriss(laenge, 0.12f, 0.16f)
                    objekt.typ.form == SpielObjektForm.SCHIENE ->
                        SchwebekartenUmriss(laenge, asset.tiefe * 0.5f, asset.hoehe)
                    else -> {
                        val massstab = asset.massstabFuerGrundflaeche(0.65f)
                        SchwebekartenUmriss(asset.breite * massstab, asset.tiefe * massstab, asset.hoehe * massstab)
                    }
                }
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
                        kartenUmriss = kartenUmriss,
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
                    feld = objekt.position.zuKartenFeld(),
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
                    kartenUmriss = objekt.typ.feldKartenUmriss(abmessungen),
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
                    kartenUmriss = abmessungen.schwebekartenUmriss(objekt.typ.modellAsset),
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
            asset.hoehe * asset.massstabFuerGrundflaeche(abmessungen.radius * 2f)),
    )
}

private val SpielObjektTyp.bankModellstufe: Int
    get() = if (bankBestand.modellstufe > 0) bankBestand.modellstufe else (bankStufe - 1).coerceAtLeast(0)

private fun SpielObjektTyp.feldHoehenFaktor(): Float =
    if (form == SpielObjektForm.GESCHAEFTSBANK) 1.27f + bankModellstufe * 0.07f else 1f

private fun SpielObjektTyp.feldGrundflaechenDurchmesser(radius: Float): Float =
    if (modellAsset?.istVorkommen == true) 0.45f else radius * 2f

private fun SpielObjektTyp.feldKartenUmriss(abmessungen: ObjektAbmessungen): SchwebekartenUmriss {
    if (form == SpielObjektForm.GESCHAEFTSBANK) {
        val basis = copy(bankStufe = 1, bankBestand = GeschaeftsbankBestand.LEER)
        val basisAsset = modellAsset?.let { SpielbrettModellAsset.GESCHAEFTSBANK }
        return basis.feldAbmessungen().schwebekartenUmriss(basisAsset, hoehenFaktor = basis.feldHoehenFaktor())
    }
    return abmessungen.schwebekartenUmriss(modellAsset, feldGrundflaechenDurchmesser(abmessungen.radius))
}

private fun SpielObjektTyp.feldAbmessungen(): ObjektAbmessungen = when (form) {
    SpielObjektForm.ABBAUEINHEIT -> ObjektAbmessungen(0.32f, 0.46f, 8)
    SpielObjektForm.GESCHAEFTSBANK -> ObjektAbmessungen(0.47f + bankModellstufe * 0.035f, 1f, 4)
    SpielObjektForm.PANZER -> ObjektAbmessungen(0.34f, 0.38f, 4)
    SpielObjektForm.KRIEGSSCHIFF -> ObjektAbmessungen(0.38f, 0.30f, 3)
    SpielObjektForm.MARKIERUNG -> ObjektAbmessungen(0.50f, 0.08f, 12)
    else -> ObjektAbmessungen(0.30f, 0.44f, 6)
}.let { abmessungen ->
    val asset = modellAsset
    if (asset == null) abmessungen else abmessungen.copy(
        hoehe = max(abmessungen.hoehe,
            asset.hoehe * asset.massstabFuerGrundflaeche(abmessungen.radius * 2f) * feldHoehenFaktor()),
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
                    val faktor = asset?.massstabFuerGrundflaeche(if (markierung) 0.3f else 0.65f) ?: 1f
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
            val faktor = asset?.massstabFuerGrundflaeche(objekt.typ.feldGrundflaechenDurchmesser(radius)) ?: 1f
            if (objekt.typ.spieler.isNotEmpty() || objekt.typ.zustand != ObjektDarstellungsZustand.INTAKT) {
                CylinderNode(radius = radius * 1.2f, height = 0.025f, sideCount = 24,
                    materialInstance = objektMaterialien.getValue(objekt.typ),
                    position = Position(mitte.x, OBJEKT_BASIS_HOEHE, mitte.z))
            }
            if (!SpielbrettModellNode(
                modelle, asset,
                position = Position(mitte.x + versatz, OBJEKT_BASIS_HOEHE, mitte.z),
                scale = Scale(faktor, faktor * objekt.typ.feldHoehenFaktor(), faktor),
                farbe = objekt.typ.farbe,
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
                val faktor = asset?.massstabFuerGrundflaeche(radius * 2f) ?: 1f
                if (objekt.typ.spieler.isNotEmpty() || objekt.typ.zustand != ObjektDarstellungsZustand.INTAKT) {
                    CylinderNode(radius = radius * 1.2f, height = 0.025f, sideCount = 24,
                        materialInstance = objektMaterialien.getValue(objekt.typ),
                        position = Position(punkt.x, OBJEKT_BASIS_HOEHE, punkt.z))
                }
                if (asset == null && objekt.typ.zustand == ObjektDarstellungsZustand.ZERSTOERT) {
                    val stein = objektMaterialien.getValue(objekt.typ)
                    CubeNode(
                        size = Size(0.52f, 0.13f, 0.39f), materialInstance = stein,
                        position = Position(punkt.x, OBJEKT_BASIS_HOEHE + 0.06f, punkt.z),
                    )
                    CubeNode(
                        size = Size(0.44f, 0.27f, 0.12f), materialInstance = stein,
                        position = Position(punkt.x - 0.07f, OBJEKT_BASIS_HOEHE + 0.13f, punkt.z - 0.09f),
                        rotation = Rotation(y = 24f),
                    )
                    CubeNode(
                        size = Size(0.14f, 0.18f, 0.31f), materialInstance = stein,
                        position = Position(punkt.x + 0.15f, OBJEKT_BASIS_HOEHE + 0.08f, punkt.z + 0.06f),
                        rotation = Rotation(y = -18f),
                    )
                } else if (!SpielbrettModellNode(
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
    abgeschraegtesGelaende: Boolean,
) {
    // Wasser ist bereits ein gemeinsames Mesh; nur Land benötigt GLB-Instanzen.
    geometrie.dreiecke.forEach { dreieck ->
        val auflage = landNachPosition[dreieck.position] ?: return@forEach
        val asset = auflage.typ.modellAsset?.fuerDarstellung(abgeschraegtesGelaende)
        if (!modelle.verfuegbar(asset)) return@forEach
        val ebenenAsset = SpielbrettModellAsset.GELAENDE_EBENE.fuerDarstellung(abgeschraegtesGelaende)
        // Die vorhandenen Motive haben Dekoration in der Feldmitte. Bebautes Gelände
        // erhält den ebenen GLB-Boden, damit Anlagen und Vorkommen frei sichtbar bleiben.
        val freiAsset = if (asset != null && dreieck.position in belegteFelder &&
            modelle.verfuegbar(ebenenAsset)) ebenenAsset else asset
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

internal fun maximalerSpielbrettZoom(kameraAbstand: Float): Float =
    (kameraAbstand / (3f * GRUNDDREIECK_SEITENLAENGE)).coerceAtLeast(BetrachtungsTransformation.MIN_ZOOM)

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
        maximalerZoom: Float,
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
                            zoom = min(status.zoom, maximalerZoom),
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
                            status.zoome(spannweite / letzteSpannweite, maximalerZoom)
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
    val wasserRand = remember(geometrie, modell.zeigeWasserFlaeche) {
        if (modell.zeigeWasserFlaeche) erstelleAbgeschraegtenWasserRand(geometrie) else null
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
        drawRect(if (wasserRand != null) WasserFarbe else VorschauFarbe)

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

        val brettRand = if (wasserRand != null) WASSER_BEVEL_BREITE else BRETT_RAND
        val halbeBrettBreite = rahmenGeometrie.breite / 2f + brettRand
        val halbeBrettTiefe = rahmenGeometrie.tiefe / 2f + brettRand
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
                    add(unskalierteProjektion(VorschauWeltPunkt(x, WASSER_AUSSEN_HOEHE, z)))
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

        wasserRand?.mesh?.ecken?.chunked(4)?.forEach { seite ->
            val punkte = seite.map { ecke -> ecke.position.let { VorschauWeltPunkt(it.x, it.y, it.z) } }
            drawPath(pfad(punkte), WasserFarbe.abgedunkelt(WASSER_KANTEN_HELLIGKEIT))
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
                val istLand = auflage.ebene == AuflagenEbene.LAND
                val dachHoehe = OBERFLAECHEN_ABSTAND + basisHoehe + hoehe
                val bevelBeginn = auflagenGrundEcken.map { punkt ->
                    punkt.copy(y = dachHoehe - if (istLand) GELAENDE_BEVEL_HOEHE else 0f)
                }
                val dachEcken = if (istLand) grundDreieck.eingerueckteEcken(GELAENDE_BEVEL_BREITE) else grundDreieck.ecken
                val auflagenDachEcken = dachEcken.map { punkt -> VorschauWeltPunkt(punkt.x, dachHoehe, punkt.z) }
                val seiten = buildList {
                    auflagenGrundEcken.indices.forEach { index ->
                        val naechsterIndex = (index + 1) % auflagenGrundEcken.size
                        add(listOf(
                            auflagenGrundEcken[index],
                            auflagenGrundEcken[naechsterIndex],
                            bevelBeginn[naechsterIndex],
                            bevelBeginn[index],
                        ) to auflage.typ.farbe.abgedunkelt(0.52f + index * 0.09f))
                        if (istLand) add(listOf(
                            bevelBeginn[index],
                            bevelBeginn[naechsterIndex],
                            auflagenDachEcken[naechsterIndex],
                            auflagenDachEcken[index],
                        ) to auflage.typ.farbe.abgedunkelt(0.72f + index * 0.07f))
                    }
                }
                seiten.sortedBy { (seite, _) -> seite.map { unskalierteProjektion(it).tiefe }.average() }
                    .forEach { (seite, farbe) ->
                        drawPath(pfad(seite), farbe)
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
