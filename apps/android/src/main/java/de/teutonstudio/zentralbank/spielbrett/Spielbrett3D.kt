package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.planung.GeplanteBewegung
import android.annotation.SuppressLint
import android.view.MotionEvent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import dev.romainguy.kotlin.math.Quaternion
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.KatalogDialog
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.KatalogZiel
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.gebaeudeKatalogziel
import io.github.sceneview.SceneScope
import io.github.sceneview.SceneView
import io.github.sceneview.SurfaceType
import io.github.sceneview.createEngine
import io.github.sceneview.geometries.Geometry
import io.github.sceneview.geometries.UvCoordinate
import io.github.sceneview.material.setColor
import io.github.sceneview.math.Direction
import io.github.sceneview.math.Position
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
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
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
private const val BRETT_RAND = 0.35f
private const val MAX_VERANKERTE_INFOKARTEN = 6
// Begrenzt die bei einer lokalen Rodung neu zu erzeugende Geometrie.
private const val MOTIVE_PRO_GRUPPE = 1536
private const val KAMERA_FOKUS_HOEHE = AUFLAGEN_HOEHE * 0.2f
internal const val OBJEKT_BASIS_HOEHE = AUFLAGEN_HOEHE + 0.03f

private val WasserFarbe = Color(0xFF1565A8)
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
    spielernamen: Map<String, String> = emptyMap(),
    letzterZug: Boolean = false,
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
    bauEbene: BauEbene? = null,
    beiBankOeffnen: ((KartenFeld) -> Unit)? = null,
    militaer: MilitaerLage? = null,
    geplanteBewegungen: List<GeplanteBewegung> = emptyList(),
    vorschauAktiv: State<Boolean>? = null,
    kameraRandUnten: Dp = bauwerkInfoFreiraum.calculateBottomPadding(),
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
    val letzterBautipp = remember(geometrie) { mutableStateOf<KartenHoverBild?>(null) }
    val hoverBild = remember(geometrie) { mutableStateOf<KartenHoverBild?>(null) }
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
    val gleisplan = rememberGleisplan(geometrie, modell)
    val zuglinien = remember(spielDarstellung, gleisplan.strecken, gleisplan.stationen) {
        if (spielDarstellung) gleisplan.zuglinien() else emptyList()
    }
    val gleisMeshes by produceState(emptyMap<Gleismaterial, GelaendeMeshDaten>(), gleisplan) {
        value = withContext(Dispatchers.Default) { gleisplan.meshes { ensureActive() } }
    }
    val bauwerkHoverZiele = remember(modell, geometrie, gleisplan) {
        erstelleBauwerkHoverZiele(modell, geometrie, gleisplan)
    }
    val bauwerkIndex = remember(bauwerkHoverZiele) {
        buildMap {
            bauwerkHoverZiele.forEach { ziel ->
                if (ziel.schluessel !in this) put(ziel.schluessel, ziel)
            }
        }
    }
    val wirtschaftsAuswahl = rememberSaveable(geometrie, saver = wirtschaftsAuswahlSpeicher) { WirtschaftsKartenAuswahl() }
    var kartenSichtbarkeit by remember(geometrie) { mutableStateOf<Map<KartenOrt, Boolean>>(emptyMap()) }
    var katalogZiel by remember { mutableStateOf<KatalogZiel?>(null) }
    var abrechnungsOrt by remember(geometrie) { mutableStateOf<KartenOrt.Ecke?>(null) }
    var ansicht by rememberSaveable { mutableStateOf(KartenAnsicht.WIRTSCHAFTLICH) }
    val aktiveAnsicht = ansicht.takeIf { zeigeAnsichtsmodi }
    val vorkommenSichtbar = bauEbene != null || aktiveAnsicht?.zeigtVorkommen != false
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
    val wasserweg = wirtschaftsInhalt?.let(wirtschaftsAuswahl::handelsweg)?.takeUnless { it.schienenweg }
    val wasserfahrt = remember(wasserweg, gleisplan) {
        wasserweg?.takeIf { it.kanten.isNotEmpty() }?.let { weg ->
            gleisplan.seewegPunkte(weg.kanten, weg.seewegStart()).takeIf { it.isNotEmpty() }?.let(::Fahrspur)
        }
    }
    val wegSegmente = remember(aktiverWirtschaftsweg, wasserfahrt, gleisplan, geometrie) {
        if (wasserfahrt != null) return@remember wasserfahrt.punkte
            .positionen(WASSER_DREIECK_HOEHE).zipWithNext()
        aktiverWirtschaftsweg.flatMap { kante ->
            val gleis = gleisplan.strecken[kante]
            if (gleis != null) {
                gleis.positionen().zipWithNext()
            } else if (kante in gleisplan.seewege) {
                // Auch der gemischte Weg einer Zone folgt auf See derselben Mittellinie.
                gleisplan.seewege.getValue(kante).positionen(WASSER_DREIECK_HOEHE).zipWithNext()
            } else {
                val a = geometrie.punkt(kante.anfang) ?: return@flatMap emptyList()
                val b = geometrie.punkt(kante.ende) ?: return@flatMap emptyList()
                val hoehe = OBJEKT_BASIS_HOEHE
                listOf(Position(a.x, hoehe, a.z) to Position(b.x, hoehe, b.z))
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
    // Spiel und interaktive Kartenvorschau teilen dieselbe Landschaft. Nur die
    // Katalogbeispiele und das Bearbeitungsraster behalten ihre festen GLB-Motive.
    val gebuendeltesLand = spielDarstellung || (eingebetteteVorschau && modell.wirtschaftsringe.isNotEmpty()) ||
        (!eingebetteteVorschau && !modell.zeigeBearbeitungsRaster)
    val abgeschraegtesGelaende = spielDarstellung || modell.zeigeWasserFlaeche
    val benoetigteModelle = remember(modell, abgeschraegtesGelaende, gebuendeltesLand, zeigeZentralbank, zuglinien) {
        val landModelle = if (gebuendeltesLand) emptyList() else
            listOf(SpielbrettModellAsset.GELAENDE_EBENE.fuerDarstellung(abgeschraegtesGelaende)) +
                modell.auflagen.mapNotNull { it.typ.modellAsset?.fuerDarstellung(abgeschraegtesGelaende) }
        val bahnModelle = if (zuglinien.isEmpty()) emptyList() else zugmodelle
        (landModelle + modell.eckObjekte.flatMap { it.benoetigteModelle(gleisplan) } +
            bahnModelle +
            modell.kantenObjekte.filterNot { it.typ.form == SpielObjektForm.SCHIENE }.mapNotNull { it.typ.modellAsset } +
            modell.feldObjekte.mapNotNull { it.typ.modellAsset } +
            listOfNotNull(SpielbrettModellAsset.ZENTRALBANK.takeIf { zeigeZentralbank })).toSet()
    }
    LaunchedEffect(modelle, benoetigteModelle) { modelle.laden(context, benoetigteModelle) }
    val environmentLoader = rememberEnvironmentLoader(engine)
    val environment = rememberEnvironment(environmentLoader)
    val cameraNode = rememberCameraNode(engine) { focalLength = BRENNWEITE_MM }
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
    if (letzterZug) LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) { HimmelsDarstellung.nachtVorbereiten() }
    }
    val lichtVektor = himmel.richtung
    val sonnenHoehenAnteil = (himmel.lichtHoeheGrad / 58f).coerceIn(0f, 1f)
    val himmelsFarbe = himmel.himmelsFarbe()
    val lichtFarbe = if (himmel.mondSichtbarkeit > himmel.sonnenSichtbarkeit) {
        colorOf(Color(0xFF9CB9E8))
    } else {
        colorOf(lerp(Color(0xFFFFA45B), Color.White, sqrt(sonnenHoehenAnteil)))
    }
    val tageslicht = 1_500f + 11_500f * sonnenHoehenAnteil * himmel.sonnenSichtbarkeit
    val hauptlichtIntensitaet = tageslicht + (145f - tageslicht) * himmel.nachtAnteil
    val mainLightNode = rememberMainLightNode(engine) {
        intensity = hauptlichtIntensitaet
        lightDirection = Direction(-lichtVektor.x, -lichtVektor.y, -lichtVektor.z)
        color = lichtFarbe
        isShadowCaster = true
    }
    val fillLightNode = rememberFillLightNode(engine) {
        isShadowCaster = false
        val tag = 700f + 1_300f * sonnenHoehenAnteil
        intensity = tag + (45f - tag) * himmel.nachtAnteil
        lightDirection = Direction(
            lichtVektor.x * 0.6f,
            -max(lichtVektor.y, 0.25f),
            lichtVektor.z * 0.6f,
        )
    }
    var ansichtsGroesse by remember { mutableStateOf(IntSize.Zero) }
    val ortUnterZeiger = rememberUpdatedState<(Offset) -> KartenHoverBild?> { pixel ->
        val ansicht = cameraNode.view
        val strahl = ansicht?.screenToRay(pixel.x, pixel.y)?.let {
            KartenHoverStrahl(GelaendeMeshVektor(it.origin.x, it.origin.y, it.origin.z),
                GelaendeMeshVektor(it.direction.x, it.direction.y, it.direction.z))
        }
        hoverProjektion?.bild(pixel, strahl, ansichtsGroesse) { punkt ->
            ansicht?.worldToScreen(Position(punkt.x, punkt.y, punkt.z))?.let { Offset(it.x, it.y) }
        }
    }
    val aktuellerBeruehrungsEmpfaenger = rememberUpdatedState(onDreieckBeruehrt)
    val aktuellerPlanungsEmpfaenger = rememberUpdatedState(beiPlanungsOrt)
    val aktuellerSeewegEmpfaenger = rememberUpdatedState(beiAktivemSeeweg)
    val aktuellerBauwerkKlick = rememberUpdatedState(beiBauwerkBeruehrt)
    val aktuelleWirtschaftsansicht = rememberUpdatedState(aktiveAnsicht == KartenAnsicht.WIRTSCHAFTLICH)
    val automatischSichtbareKarten = rememberUpdatedState(bankBestaende.keys + schwebekarten.map { it.ort })
    val weltkartenKlick = rememberWeltkartenKlick(eingabeAktiv, wirtschaftsInhalt, wirtschaftsAuswahl,
        wirtschaftOffen, schwebekarten.map { it.ort } + kartenSichtbarkeit.filterValues { it }.keys,
        bankBestaende, beiBankOeffnen, beiAnleihenregisterOeffnen, abrechnungsOrte.keys, { abrechnungsOrt = it })
    val aktuellerWeltkartenKlick = rememberUpdatedState(weltkartenKlick)
    val drehung = rememberKartenDrehung(betrachtungsStatus)
    val betrachtungsGesten = remember(
        betrachtungsStatus,
        drehung,
        cameraNode,
        geometrie,
        modell.hexagon,
        modell.unbegrenztesBearbeitungsRaster,
        bauwerkHoverZiele,
        auswahlZiele,
        wirtschaftsGebaeude,
    ) {
        BetrachtungsGesten(betrachtungsStatus, drehung) { x, y ->
            // Ohne Bauauswahl bleibt der Tipp bis zur nächsten Geste sichtbar.
            if (aktuellerPlanungsEmpfaenger.value == null) hoverZeiger.aktualisieren(Offset(x, y), schwebend = true)
            aktuellerPlanungsEmpfaenger.value?.let { waehleOrt ->
                val treffer = ortUnterZeiger.value(Offset(x, y))
                letzterBautipp.value = treffer
                treffer?.let {
                    waehleOrt(it.ort)
                    return@BetrachtungsGesten
                }
                // Ein Tipp knapp außerhalb des Kartenrandes kann eine äußere Kante treffen.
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
                // Das Bankgebäude schaltet die Tafel um. Nur die Tafel öffnet die Filialdetails.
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
    val aktuelleGesten = rememberUpdatedState(betrachtungsGesten.takeIf { eingabeAktiv })

    val wasser = remember(materialLoader, modell.zeigeWasserFlaeche) {
        if (modell.zeigeWasserFlaeche) WasserAnimation(materialLoader) else null
    }
    val sternenMaterial = remember(materialLoader) {
        materialLoader.createUnlitColorInstance(Color.White.copy(alpha = 0.001f)).apply {
            setCullingMode(Material.CullingMode.NONE)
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
    val panzerZiele = remember(geometrie, objektDarstellung.kanten, objektDarstellung.ecken, militaer?.kriege, militaer?.belagerungen) {
        geometrie.panzerZiele(objektDarstellung, militaer?.kriege.orEmpty(), militaer?.belagerungen.orEmpty())
    }
    val oelfelder = remember(modell.feldObjekte) {
        modell.feldObjekte.mapNotNull { objekt ->
            if (objekt.typ.modellAsset?.istOelvorkommen != true) return@mapNotNull null
            objekt.position to (objekt.typ.feldBasisHoehe + 0.015f)
        }.toMap()
    }
    val oelflaeche = remember(geometrie, oelfelder, vorkommenSichtbar, zeigeAnsichtsmodi) {
        if (zeigeAnsichtsmodi && vorkommenSichtbar) erstelleOelflaechenMesh(geometrie, oelfelder) else null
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
                    boden = erstelleAbgeschraegteGelaendeMeshes(geometrie, ersatzAuflagen.map { it.mitBodenton() }),
                    sockel = erstelleAbgeschraegteGelaendeMeshes(geometrie, glbAuflagen,
                        oberkante = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE -
                            MODELL_BODEN_DICKE * gelaendeModellSkalierung + 0.001f, bevelHoehe = 0f),
                    wasser = if (modell.zeigeWasserFlaeche) {
                        erstelleWasserMeshes(geometrie, modell.auflagen)
                    } else null,
                    gebirgsAuflagen = gebirgsAuflagen,
                    details = geometrie.landschaftsdetails(ersatzAuflagen).chunked(MOTIVE_PRO_GRUPPE),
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
    val freizuhaltendeFelder = remember(belegteFelder, sichtbarerZentralbankStandort) {
        sichtbarerZentralbankStandort?.let { belegteFelder + it.position } ?: belegteFelder
    }
    val freieBerge = remember(gelaende, freizuhaltendeFelder) {
        gelaende?.gebirgsAuflagen.orEmpty().filterNot { it.position in freizuhaltendeFelder }
    }
    val gleiseImGebirge = remember(gelaende, gleisplan.strecken.keys) {
        val ecken = gelaende?.gebirgsEcken.orEmpty()
        gleisplan.strecken.keys.filterTo(hashSetOf()) { it.anfang in ecken || it.ende in ecken }
    }
    val bebauteGebirgsecken = remember(gelaende, objektDarstellung.ecken) {
        val ecken = gelaende?.gebirgsEcken.orEmpty()
        objektDarstellung.ecken.asSequence()
            .filter { it.typ.form != SpielObjektForm.MARKIERUNG && it.position in ecken }
            .mapTo(hashSetOf()) { it.position }
    }
    val gebirge by produceState<GebirgsMesh?>(null, geometrie, freieBerge, gleiseImGebirge, bebauteGebirgsecken) {
        value = withContext(Dispatchers.Default) {
            erstelleGebirgsMesh(geometrie, freieBerge, gleiseImGebirge, bebauteGebirgsecken)
        }
    }
    val bauflaechen = remember(geometrie, objektDarstellung, sichtbarerZentralbankStandort, gleisplan) {
        geometrie.bauflaechen(objektDarstellung, bebauteFelder, sichtbarerZentralbankStandort, gleisplan)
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

    SideEffect {
        environment.skybox?.setColor(colorOf(himmelsFarbe).toFloatArray())
        // Auch im Schatten und bei flachem Licht um 6 Uhr bleibt das Gelände lesbar.
        // Der erste und letzte Frame der Nacht schließen ohne Helligkeitssprung an.
        val streulicht = max(4_000f, 3_000f + 7_000f * sonnenHoehenAnteil)
        environment.indirectLight?.intensity = streulicht + (235f - streulicht) * himmel.nachtAnteil
        wasser?.beleuchten(himmel.nachtAnteil)
        modelle.licht.aktualisieren(himmel)
        sternenMaterial.setColor(Color.White.copy(alpha = 0.92f * himmel.sterneSichtbarkeit))
    }

    val richtungsGroesse = (szenengroesse * 0.08f).coerceIn(0.75f, 1.25f)
    val richtungsAbstand = richtungsGroesse * 0.65f + BRETT_RAND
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
    val sichererFreiraum = kartenOverlayFreiraum(bauwerkInfoFreiraum)
    // Aufklappbare Leisten verschieben nur die Infokarten. Für die Draufsicht und
    // ihre Gesten bleibt der Ausschnitt zwischen Kopf und fester Fußzeile gleich.
    val kameraFreiraum = if (spielDarstellung && betrachtungsStatus.istDraufsicht) {
        kartenOverlayFreiraum(bauwerkInfoFreiraum, kameraRandUnten - LocalAktionsleistenHoehe.current)
    } else sichererFreiraum
    val kamera = spielbrettKamera(
        transformation, szenengroesse, ansichtsGroesse, kameraFreiraum,
    )
    // SceneView bindet den Touch-Listener einmalig, noch vor der ersten Größenmessung.
    val aktuelleKamera = rememberUpdatedState(kamera)
    val fokusPosition = kamera.fokus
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
    val alleKarten = rememberBauwerkWeltkarten(
        schwebekarten, einzelkarten, baukosten, bankBestaende, kartenSichtbarkeit,
        wirtschaftsGebaeude, abrechnungsOrte.keys, geometrie, modell.hexagon, transformation,
    )
    val laeufe = LocalVerarbeitung.current?.takeIf { spielDarstellung && eingabeAktiv }
    val grenzen = remember(laeufe) {
        laeufe.orEmpty().associateBy<de.teutonstudio.zentralbank.fachlogik.planung.Laufgrenze, KartenOrt> { KartenOrt.Feld(it.feld) }
    }
    val kompakt = betrachtungsStatus.istDraufsicht && spielDarstellung && eingabeAktiv
    val weltkarten = if (kompakt || laeufe != null) emptyMap() else alleKarten
    val kurzkarten = if (kompakt && laeufe == null) alleKarten else emptyMap()
    val namen = remember(modell.eckObjekte, spielernamen) {
        modell.eckObjekte.mapNotNull { objekt ->
            if (objekt.typ.form != SpielObjektForm.HAUPTBAHNHOF) return@mapNotNull null
            val name = spielernamen[objekt.typ.spieler.singleOrNull()] ?: return@mapNotNull null
            KartenOrt.Ecke(objekt.position) to (name to objekt.typ.farbe)
        }.toMap()
    }
    val anzeigeOrte = remember(grenzen, kurzkarten, namen) { grenzen.keys + kurzkarten.keys + namen.keys }
    val anzeigepunkte = remember(geometrie, anzeigeOrte) { mutableStateOf<Map<KartenOrt, GebaeudeAnker>>(emptyMap()) }
    val infosAmRand = sichtbareBauwerkInfos.any { it.kartenOrt() in wirtschaftsGebaeude }
    val infoAnker = rememberBauwerkInfoAnker(sichtbareBauwerkInfos, infosAmRand)
    val himmelsAnker = remember(geometrie, modell.himmelsausrichtung, modell.zeigeWasserFlaeche, spielDarstellung) {
        if (modell.zeigeWasserFlaeche && spielDarstellung) himmelsAnker(
            modell.himmelsausrichtung, geometrie.ursprung, geometrie.breite / 2f, geometrie.tiefe / 2f,
        ) else emptyList()
    }

    val auswahlEcke = when {
        !eingabeAktiv -> null
        bauEbene != null -> (bauEbene.bau.von ?: bauEbene.bau.ort) as? KartenOrt.Ecke
        wirtschaftOffen -> (wirtschaftsAuswahl.ort as? KartenOrt.Ecke)?.takeIf { wirtschaftsAuswahl.schiff == null }
        else -> angehefteteBauwerke.firstOrNull()?.kartenOrt() as? KartenOrt.Ecke
    }
    val hafen = auswahlEcke?.position?.takeIf { gleisplan.stationen[it]?.hafen == true }
    val hatFrachtwege = remember(modell.kantenObjekte, modell.weitereFrachtpfade) {
        modell.weitereFrachtpfade.isNotEmpty() || modell.kantenObjekte.any {
            it.typ.form == SpielObjektForm.FRACHTSCHIFF && it.bewegungsRoute.isNotEmpty()
        }
    }
    val pfadModus = when {
        wirtschaftsModus == WirtschaftsModus.HANDELSWEG -> PfadModus.HANDELSNETZ
        aktiveAnsicht == KartenAnsicht.MILITAERISCH -> PfadModus.MILITAER
        aktiveAnsicht == KartenAnsicht.WIRTSCHAFTLICH && hatFrachtwege -> PfadModus.WIRTSCHAFT
        hafen != null && hatFrachtwege -> PfadModus.HAFENAUSWAHL
        else -> null
    }
    val pfadkarte = pfadModus?.let {
        vorbereitetePfadkarte(modell, geometrie, gleisplan, militaer,
            if (it == PfadModus.MILITAER) geplanteBewegungen else emptyList(), it, hafen)
    }
    val pfade = remember(pfadkarte, view, dichte) {
        pfadkarte?.let { PfadProjektion(it, dichte) }
    }

    val bauAnker = remember(geometrie, bauEbene?.bau?.ort, bauEbene?.bau?.von) {
        bauEbene?.anker(geometrie).orEmpty()
    }
    val bauPunkte = remember(bauAnker) { mutableStateOf<Baupunkte>(emptyMap()) }
    val ringe = if (aktiveAnsicht == KartenAnsicht.WIRTSCHAFTLICH || eingebetteteVorschau)
        modell.wirtschaftsringe else emptyList()
    val flaechenSchluessel = remember(geometrie, ringe) { Any() }
    val einzugsgebiete by key(flaechenSchluessel) {
        produceState(WirtschaftsFlaechen()) {
            if (ringe.isNotEmpty()) value = withContext(Dispatchers.Default) { wirtschaftsflaechen(ringe, geometrie) }
        }
    }
    val wegblick = if (wegSegmente.isNotEmpty() || ringe.isNotEmpty()) remember(view) { mutableStateOf<PfadBlick?>(null) } else null

    fun projiziereKarten() {
        if (bauAnker.isNotEmpty()) {
            bauPunkte.value = buildMap {
                bauAnker.forEach { (ort, punkte) ->
                    // Beim Schwenken muss eine Wasserfläche auf ihrer tatsächlichen Höhe bleiben.
                    val hoehe = letzterBautipp.value?.takeIf { it.ort == ort }?.hoehe
                        ?: (ort as? KartenOrt.Feld)?.let { oelfelder[it.position.zu3DPosition()] }
                        ?: PLANUNGS_RASTER_HOEHE
                    val pixel = punkte.mapNotNull { p ->
                        val position = Position(p.x, hoehe, p.z)
                        if (-cameraNode.getLocalPosition(position).z <= cameraNode.near) null
                        else view.worldToScreen(position)?.let { Offset(it.x, it.y) }
                    }
                    if (pixel.size == punkte.size) put(ort, pixel)
                }
            }
        }
        if (anzeigeOrte.isNotEmpty()) {
            anzeigepunkte.value = buildMap {
                for (ort in anzeigeOrte) {
                    val ziel = wirtschaftsGebaeude[ort]
                    val pos = ziel?.let { Position(it.infoPosition.x, it.trefferEnde.y, it.infoPosition.z) }
                        ?: geometrie.kartenAnker(ort) ?: continue
                    if (-cameraNode.getLocalPosition(pos).z <= cameraNode.near) continue
                    val p = view.worldToScreen(pos) ?: continue
                    val rand = view.worldToScreen(Position(pos.x + (ziel?.trefferRadius ?: .3f), pos.y, pos.z))
                    val radius = rand?.let { kotlin.math.hypot(it.x - p.x, it.y - p.y) } ?: 0f
                    put(ort, GebaeudeAnker(Offset(p.x, p.y), maxOf(8f * dichte, radius)))
                }
            }
        }
        projektionen.aktualisiere(
            view, cameraNode, weltkarten, kartenDrehung.value, infoAnker, himmelsAnker,
        )
    }

    SideEffect {
        // Im Hochformat kann die Gesamtsicht großer Karten die normale Sichtweite überschreiten.
        if (betrachtungsStatus.istDraufsicht && kamera.position.y + 1f >= cameraNode.far) {
            cameraNode.far = kamera.position.y * 2f
        }
        cameraNode.position = kamera.position
        cameraNode.lookAt(targetWorldPosition = fokusPosition, upDirection = kamera.oben, smooth = false)
        kartenDrehung.value = if (betrachtungsStatus.istDraufsicht) cameraNode.worldQuaternion
            else weltkartenDrehung(cameraNode.worldQuaternion)
        projiziereKarten()
    }

    val leiste = LocalKartenleiste.current
    var eigeneLeistenHoehe by remember { mutableIntStateOf(0) }
    val dichteEinheit = LocalDensity.current
    val layoutRichtung = LocalLayoutDirection.current
    val overlayFreiraum = if (leiste != null || aktiveAnsicht == null || !eingabeAktiv) sichererFreiraum else PaddingValues(
        start = sichererFreiraum.calculateStartPadding(layoutRichtung),
        top = sichererFreiraum.calculateTopPadding(),
        end = sichererFreiraum.calculateEndPadding(layoutRichtung),
        bottom = sichererFreiraum.calculateBottomPadding() + with(dichteEinheit) { eigeneLeistenHoehe.toDp() } + 4.dp,
    )
    // Nur beim ersten Laden auf die vollständige Vorschau warten. Beim Blättern muss
    // die SceneView erhalten bleiben, solange Filament die Texturen der Richtungszeichen bindet.
    val vorschauBereit = !eingebetteteVorschau || (gelaende != null && benoetigteModelle.all(modelle::verarbeitet))
    var vorschauGezeigt by remember(engine) { mutableStateOf(false) }
    if (!vorschauBereit && !vorschauGezeigt) {
        if (vorschauAktiv != null) {
            SpielbrettVorschau(modell, transformation, modifier.fillMaxSize())
            return
        }
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator()
        }
        return
    }
    if (eingebetteteVorschau && !vorschauGezeigt) SideEffect { vorschauGezeigt = true }
    SpielbrettEbenen(modifier) {
        // Die Textur kann auch nach dem ersten onFrame noch durchsichtig sein.
        // Die statische Karte bleibt darunter, bis die 3D-Ansicht sie verdeckt.
        if (vorschauAktiv != null) SpielbrettVorschau(modell, transformation, Modifier.matchParentSize())
        SceneView(
            surfaceType = if (eingebetteteVorschau) SurfaceType.TextureSurface else SurfaceType.Surface,
            isRendering = vorschauBereit && vorschauAktiv?.value != false,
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
                            "Dreiecken und ${modell.auflagen.size} Auflagen" +
                            if (betrachtungsStatus.istDraufsicht) " in der Draufsicht" else ""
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
                aktuelleGesten.value?.verarbeite(ereignis, aktuelleKamera.value) ?: !eingebetteteVorschau
            },
            onFrame = {
                if (aktiveAnsicht != null && de.teutonstudio.zentralbank.BuildConfig.BUILD_TYPE != "release") {
                    Spielbrett3DInstrumentierung.beiKartenbild?.invoke(aktiveAnsicht, modelle.anzahlAktiverVorkommen())
                }
                wasser?.aktualisieren(if (de.teutonstudio.zentralbank.BuildConfig.DEBUG)
                    Spielbrett3DInstrumentierung.festeWasserzeitNanos ?: it else it)
                // Netz, Bewegungsbefehle und die gewählte Route mit demselben Kamerabild zeichnen.
                if (pfade != null || wegblick != null) {
                    view.pfadBlick()?.let { blick ->
                        pfade?.aktualisiere(blick)
                        wegblick?.value = blick
                    }
                }
                val neuesHoverBild = hoverZeiger.position.takeIf { spielDarstellung && eingabeAktiv }
                    ?.let(ortUnterZeiger.value)
                if (hoverBild.value != neuesHoverBild) hoverBild.value = neuesHoverBild
                projiziereKarten()
            },
            autoCenterContent = false,
        ) {
            if (!betrachtungsStatus.istDraufsicht) SternenhimmelNode(
                meshDaten = sternenMesh,
                materialInstance = sternenMaterial,
                position = Position(x = fokusPosition.x, z = fokusPosition.z),
            )
            if (!betrachtungsStatus.istDraufsicht && himmel.sonnenSichtbarkeit > 0.01f) {
                SphereNode(
                    radius = himmelsRadius * 0.022f,
                    stacks = 10,
                    slices = 14,
                    materialInstance = sonnenMaterial,
                    position = himmelskoerperPosition,
                )
            }
            if (!betrachtungsStatus.istDraufsicht && himmel.mondSichtbarkeit > 0.01f) {
                SphereNode(
                    radius = himmelsRadius * 0.018f,
                    stacks = 10,
                    slices = 14,
                    materialInstance = mondMaterial,
                    position = himmelskoerperPosition,
                )
            }

            if (wasser != null) {
                gelaende?.wasser?.let { flaechen ->
                    AbgeschraegtesGelaendeNode(flaechen.meer, wasser.meer, schattenWerfen = false)
                    flaechen.binnen?.let { AbgeschraegtesGelaendeNode(it, wasser.binnen, schattenWerfen = false) }
                    flaechen.kueste?.let { kueste ->
                        kueste.sand?.let {
                            AbgeschraegtesGelaendeNode(it, brettMaterialien.landschaft(Color(0xFFF4D28D)), false)
                        }
                        kueste.felsen?.let {
                            AbgeschraegtesGelaendeNode(it, brettMaterialien.landschaft(Color(0xFF646269)), false)
                        }
                        Brandung(kueste, wasser.brandung)
                    }
                }
                richtungsPositionen.forEach { (richtung, position) ->
                    key("himmelsrichtung", richtung) {
                        ImageNode(
                            bitmap = richtungsBitmaps.getValue(richtung),
                            size = Size(x = richtungsGroesse, z = richtungsGroesse),
                            normal = Direction(y = 1f),
                            position = position.copy(
                                y = WASSER_DREIECK_HOEHE + HIMMELSRICHTUNG_ABSTAND_ZUM_WASSER,
                            ),
                            rotation = Rotation(y = transformation.azimutGrad),
                        ) {
                            // Die Textur bleibt gebunden. Auf der Karte reichen die projizierten Richtungsmarken.
                            SideEffect { parentNode.isVisible = !betrachtungsStatus.istDraufsicht }
                        }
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
                    scale = Scale((2f * ZENTRALBANK_RADIUS) /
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
            gelaende?.boden.orEmpty().forEach { (typ, meshDaten) ->
                key("abgeschraegtes-gelaende", typ) {
                    AbgeschraegtesGelaendeNode(
                        meshDaten = meshDaten,
                        materialInstance = brettMaterialien.auflage(typ),
                    )
                }
            }

            gebirge?.let { mesh ->
                if (gebirgsTyp != null) {
                    AbgeschraegtesGelaendeNode(mesh.fels, auflagenMaterialien.getValue(gebirgsTyp))
                    mesh.schiefer?.let { AbgeschraegtesGelaendeNode(it, brettMaterialien.landschaft(Color(0xFF5C626A))) }
                    mesh.schnee?.let { AbgeschraegtesGelaendeNode(it, brettMaterialien.landschaft(Color(0xFFE6F4FA))) }
                }
            }
            VegetationsNodes(gelaende?.details.orEmpty(), bauflaechen, brettMaterialien)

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
            einzugsgebiete.meshes.forEach { (farbe, mesh) ->
                key("einzugsgebiet", farbe) {
                    val ton = if (eingebetteteVorschau) farbe.copy(alpha = .68f) else farbe
                    AbgeschraegtesGelaendeNode(mesh, brettMaterialien.unbeleuchtet(ton), schattenWerfen = false)
                }
            }
            gleisMeshes.forEach { (material, mesh) ->
                key("gleis", material) { AbgeschraegtesGelaendeNode(mesh, brettMaterialien.gleis(material)) }
            }
            if (zuglinien.isNotEmpty() && gleisMeshes.isNotEmpty()) {
                Zugverkehr(zuglinien, gleisplan, modelle, brettMaterialien, himmel.fensterlicht())
            }
            BrettObjektNodes(sichtbareObjekte, geometrie, modelle, objektMaterialien, bebauteFelder, panzerZiele,
                himmel.nachtAnteil, himmel.uhrzeitStunde, verwaltungsKernMaterialien, gleisplan, brettMaterialien, pfade?.schiffsorte, wasser?.brandung, letzterZug || himmel.nachtAnteil > 0f || himmel.sonnenSichtbarkeit == 0f)
            WeltkartenNodes(weltkarten, kartenDrehung)
        }
        if (wegblick != null && einzugsgebiete.meshes.isNotEmpty()) {
            WirtschaftsFaktoren(einzugsgebiete, freizuhaltendeFelder, wegblick, Modifier.matchParentSize(),
                vorschau = eingebetteteVorschau)
        }
        pfade?.Ebene(Modifier.matchParentSize().testTag(when (pfadModus) {
            PfadModus.MILITAER -> "militaerkarte"
            PfadModus.HANDELSNETZ -> "handelsnetz"
            else -> "frachtwege"
        }))
        if (spielDarstellung && eingabeAktiv) KartenHoverEbene(hoverBild, Modifier.matchParentSize())
        SpielbrettRendererOptionen(view, himmel.fensterlicht() > .02f)
        if (wirtschaftsInhalt != null && eingabeAktiv) {
            if (wegblick != null && wegSegmente.isNotEmpty()) Canvas(Modifier.matchParentSize()) {
                val route = wirtschaftsAuswahl.handelsweg(wirtschaftsInhalt)
                val farbe = when (route?.zustand) {
                    de.teutonstudio.zentralbank.fachlogik.beobachtung.HandelswegZustand.BLOCKIERT,
                    de.teutonstudio.zentralbank.fachlogik.beobachtung.HandelswegZustand.UNTERBROCHEN -> Color(0xFFFF6559)
                    de.teutonstudio.zentralbank.fachlogik.beobachtung.HandelswegZustand.OELABHOLUNG -> Color(0xFFFFC45B)
                    else -> Color(0xFF63DDE1)
                }
                val blick = wegblick.value ?: return@Canvas
                for ((start, ziel) in wegSegmente) {
                    val a = blick.punkt(start) ?: continue
                    val b = blick.punkt(ziel) ?: continue
                    drawLine(farbe, a, b, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                }
                if (wasserfahrt != null) {
                    val von = blick.punkt(wasserfahrt.position(.70f).ort, WASSER_DREIECK_HOEHE) ?: return@Canvas
                    val spitze = blick.punkt(wasserfahrt.position(.71f).ort, WASSER_DREIECK_HOEHE) ?: return@Canvas
                    val richtung = spitze - von
                    val laenge = richtung.getDistance()
                    if (laenge > .01f) {
                        val einheit = richtung / laenge
                        val quer = Offset(-einheit.y, einheit.x)
                        val basis = spitze - einheit * 10.dp.toPx()
                        drawLine(farbe, spitze, basis + quer * 5.dp.toPx(), 3.dp.toPx())
                        drawLine(farbe, spitze, basis - quer * 5.dp.toPx(), 3.dp.toPx())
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
        if (anzeigeOrte.isNotEmpty()) {
            GebaeudeAnzeigen(anzeigepunkte, overlayFreiraum, grenzen, kurzkarten, namen,
                wirtschaftsAktionen, beiWirtschaftsAktion,
                { ort -> aktuellerWeltkartenKlick.value[ort]?.invoke() == true },
                { ziel -> katalogZiel = ziel }, Modifier.matchParentSize())
        }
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
        if (eingabeAktiv) bauEbene?.Zeichnen(bauPunkte, Modifier.matchParentSize())
        if (aktiveAnsicht != null && eingabeAktiv) {
            val steuerung = remember(aktiveAnsicht, wirtschaftsInhalt, wirtschaftsAuswahl, drehung) {
                KartenSteuerung(aktiveAnsicht, beiWechsel = {
                    ansicht = it
                    wirtschaftsAuswahl.modus = null
                    bauwerkUnterZeiger = null
                }, wirtschaftsInhalt, wirtschaftsAuswahl, drehung)
            }
            if (leiste != null) {
                DisposableEffect(leiste, steuerung) {
                    leiste.steuerung = steuerung
                    onDispose { if (leiste.steuerung === steuerung) leiste.steuerung = null }
                }
            } else {
                // Ein einzeln eingebettetes Brett hat keinen Spielrahmen.
                KartenUnterleiste(steuerung, Modifier.align(Alignment.BottomCenter).padding(sichererFreiraum)
                    .onSizeChanged { eigeneLeistenHoehe = it.height }) { kartentasten ->
                    Row(Modifier.fillMaxWidth().background(blattFarben.kopf)
                        .horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp)) {
                        kartentasten()
                    }
                }
            }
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

// Eigene Kompositionsgrenze für Szene und Einblendungen. Andernfalls übersteigt
// die gemeinsame Methode auf Android die zuverlässig nutzbaren DEX-Register.
@Composable
private fun SpielbrettEbenen(modifier: Modifier, inhalt: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize(), content = inhalt)
}

@Composable
private fun SpielbrettRendererOptionen(view: View, lichtschein: Boolean) {
    // Nach SceneView anwenden, da dessen initiales Profil die Optionen überschreibt.
    LaunchedEffect(view) {
        view.setShadowingEnabled(true)
        view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply { enabled = false }
    }
    LaunchedEffect(view, lichtschein) {
        view.bloomOptions = view.bloomOptions.apply {
            enabled = lichtschein
            strength = .38f
            levels = 5
            threshold = true
        }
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
    val bauwerke = mutableStateOf<Map<String, SchwebekartenAnker>>(emptyMap())
    val himmelsrichtungen = mutableStateOf<List<Pair<String, Offset>>>(emptyList())

    fun aktualisiere(
        view: View,
        kamera: CameraNode,
        weltkarten: Map<KartenOrt, Weltkarte>,
        kartenDrehung: Quaternion,
        infoAnker: Map<String, Pair<Position, Dp>>,
        himmelsAnker: List<Pair<String, Position>>,
    ) {
        himmelsrichtungen.value = himmelsAnker.mapNotNull { (text, welt) ->
            view.worldToScreen(welt)?.let { text to Offset(it.x, it.y) }
        }
        weltkartenDaten = weltkarten
        this.weltkarten.value = projiziereWeltkarten(view, kamera, weltkarten, kartenDrehung)
        bauwerke.value = projiziereAnker(view, kamera, infoAnker)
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
    blick: BetrachtungsTransformation,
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
    // Bei steilem Blick verdeckt die Tafel sonst die anklickbare Bank. Bis zur
    // Draufsicht wandert sie entlang der Bildschirmhochachse über das Gebäude.
    val bankVersatz = if (bankkarten.isNotEmpty() && blick.neigungGrad > 45f) {
        kartenVersatz(0f, -(blick.neigungGrad - 45f) / 45f, blick.azimutGrad)
    } else null
    return remember(inhalte, gebaeude, geometrie, hexagon, bankVersatz) {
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
                val mitte = Position(unterkante.x, unterkante.y + hoehe / 2f, unterkante.z)
                val position = if (inhalt.bank != null && ziel != null && bankVersatz != null) {
                    val abstand = hoehe / 2f + ziel.trefferRadius
                    Position(mitte.x + bankVersatz.x * abstand, mitte.y, mitte.z + bankVersatz.z * abstand)
                } else mitte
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
    beiBankOeffnen: ((KartenFeld) -> Unit)?,
    beiAnleihenregisterOeffnen: (() -> Unit)?,
    abrechnungsOrte: Set<KartenOrt.Ecke>,
    beiAbrechnung: (KartenOrt.Ecke) -> Unit,
): Map<KartenOrt, () -> Boolean> = remember(eingabeAktiv, beobachtung, auswahl, wirtschaftOffen,
    kartenOrte, bankkarten, beiBankOeffnen, beiAnleihenregisterOeffnen, abrechnungsOrte, beiAbrechnung) {
    if (!eingabeAktiv) return@remember emptyMap()
    buildMap {
        if (wirtschaftOffen && beobachtung != null) {
            kartenOrte.forEach { ort -> put(ort) { auswahl.waehle(ort, beobachtung); true } }
        }
        for (ort in bankkarten.keys) {
            if (beiBankOeffnen != null && ort is KartenOrt.Feld) {
                put(ort) { beiBankOeffnen(ort.position); true }
            } else if (beiAnleihenregisterOeffnen != null) {
                put(ort) { beiAnleihenregisterOeffnen(); true }
            }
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
            val siege = de.teutonstudio.zentralbank.spielui.LocalBelagerungen.current
            ziel.ecke?.let { siege[it] }?.let { Text(it, fontWeight = FontWeight.Bold) }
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
            val anzahl = if (beweglicheIds.isEmpty()) ziel.objektIds.size.coerceAtLeast(1)
                else truppenAuswahl?.takeIf { it.ids == beweglicheIds }?.anzahl
                    ?.coerceIn(1, beweglicheIds.size) ?: beweglicheIds.size
            ziel.typ.form.truppenTyp?.let { KostenJeKante(it, anzahl) }
            if (beweglicheIds.isNotEmpty() && beiTruppenBewegen != null) {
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

@SuppressLint("RestrictedApi")
@Composable
internal fun SceneScope.AbgeschraegtesGelaendeNode(
    meshDaten: GelaendeMeshDaten,
    materialInstance: MaterialInstance,
    schattenWerfen: Boolean = true,
) {
    val node = remember(engine, meshDaten, materialInstance, schattenWerfen) {
        // SceneViews beleuchtetes Farbmaterial verlangt auch bei einfarbigen Flächen UV0.
        val brauchtUv = VertexBuffer.VertexAttribute.UV0 in materialInstance.material.requiredAttributes
        val geometrie = Geometry.Builder()
            .vertices(
                meshDaten.ecken.map { ecke ->
                    Geometry.Vertex(
                        uvCoordinate = if (brauchtUv) UvCoordinate(ecke.position.x, ecke.position.z) else null,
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
        ).apply {
            isShadowReceiver = true
            isShadowCaster = schattenWerfen
        }
    }
    NodeLifecycle(node, content = null)
}

// Auch auf großen Karten liegen nur zwei Gruppen gleichzeitig als Rohdaten vor.
private val vegetationsBerechnung = Dispatchers.Default.limitedParallelism(2)

/** Bei einem Bau ändern sich nur die Gruppen mit tatsächlich verdeckten Pflanzen. */
@SuppressLint("RestrictedApi")
@Composable
private fun SceneScope.VegetationsNodes(
    gruppen: List<List<Landschaftsdetail>>,
    bauflaechen: Map<DreieckPosition, List<Bauflaeche>>,
    materialien: SpielbrettMaterialien,
) {
    gruppen.forEachIndexed { index, gruppe ->
        val sichtbar = remember(gruppe, bauflaechen) { gruppe.ausserhalbVon(bauflaechen) }
        val puffer by produceState(emptyMap<Color, VegetationsPuffer>(), sichtbar) {
            value = withContext(vegetationsBerechnung) {
                sichtbar.vegetationsMeshes().mapValues { VegetationsPuffer(it.value) }
            }
        }
        puffer.forEach { (farbe, daten) ->
            key(index, farbe) {
                val material = materialien.landschaft(farbe)
                val node = remember(engine, daten, material) { daten.knoten(engine, material) }
                NodeLifecycle(node, content = null)
            }
        }
    }
}

private class BrettGelaende(
    val auflagen: List<DreieckAuflage>,
    val boden: Map<DreieckTyp, GelaendeMeshDaten>,
    val sockel: Map<DreieckTyp, GelaendeMeshDaten>,
    val wasser: WasserMeshes?,
    val gebirgsAuflagen: List<DreieckAuflage>,
    val details: List<List<Landschaftsdetail>>,
) {
    val gebirgsEcken = gebirgsAuflagen.flatMapTo(hashSetOf()) { it.position.zuKartenFeld().ecken() }
}

internal data class ObjektAbmessungen(
    val radius: Float,
    val hoehe: Float,
    val seiten: Int,
)

internal fun SpielbrettModellAsset.massstabFuerGrundflaeche(durchmesser: Float): Float = durchmesser / max(breite, tiefe)

private fun ObjektAbmessungen.schwebekartenUmriss(
    asset: SpielbrettModellAsset?,
    durchmesser: Float = radius * 2f,
): SchwebekartenUmriss {
    if (asset == null) return SchwebekartenUmriss(radius * 2f, radius * 2f, hoehe)
    val massstab = asset.massstabFuerGrundflaeche(durchmesser)
    return SchwebekartenUmriss(asset.breite * massstab, asset.tiefe * massstab, asset.hoehe * massstab)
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
    val trefferPfade: List<List<Position>> = emptyList(),
    val kais: List<Hafenkai> = emptyList(),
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
        fun abstand(a: Position, b: Position) = quadratischerAbstandZwischenStrahlUndStrecke(
            ursprungX = ursprungX,
            ursprungY = ursprungY,
            ursprungZ = ursprungZ,
            richtungX = richtungX,
            richtungY = richtungY,
            richtungZ = richtungZ,
            anfang = a,
            ende = b,
        )
        val abstandQuadrat = if (trefferPfade.isEmpty()) abstand(trefferAnfang, trefferEnde)
            else trefferPfade.minOf { pfad -> (1..pfad.lastIndex).minOf { abstand(pfad[it - 1], pfad[it]) } }
        val radiusQuadrat = trefferRadius * trefferRadius
        var wert = abstandQuadrat / radiusQuadrat
        // Jeder Steg ist Teil desselben Hafens. Freie Bereiche zwischen den
        // Stegen bleiben für die Auswahl der Schienen und Schiffe zugänglich.
        for (kai in kais) {
            fun punkt(r: Float, y: Float) = Position(
                trefferAnfang.x + kai.versatz.x + kai.richtung.x * r, y,
                trefferAnfang.z + kai.versatz.z + kai.richtung.z * r,
            )
            val radius = .13f
            val innen = punkt(.50f, OBJEKT_BASIS_HOEHE)
            val aussen = punkt(kai.kopf, WASSER_DREIECK_HOEHE + .13f)
            wert = minOf(wert, abstand(innen, aussen) / (radius * radius))
            if (kai.kran) {
                val kran = punkt(kai.kranPosition, OBJEKT_BASIS_HOEHE)
                val spitze = punkt(kai.kranPosition, OBJEKT_BASIS_HOEHE + .55f)
                wert = minOf(wert, abstand(kran, spitze) / (radius * radius))
            }
        }
        return wert.takeIf { it <= 1f }
    }
}

@Composable
private fun SceneScope.FrachtschiffNode(
    objekt: KantenObjektAuflage,
    fahrt: Frachtschifffahrt,
    schiffsorte: Schiffsorte?,
    zeitversetzt: Boolean,
    schaum: MaterialInstance?,
    materialInstance: MaterialInstance,
    modelle: SpielbrettModelle,
) {
    val zeitMillis = if (fahrt.pendelt) {
        val uebergang = rememberInfiniteTransition(label = "Frachtschiff ${objekt.objektId}")
        uebergang.animateFloat(
            initialValue = 0f,
            targetValue = fahrt.dauerMillis.toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = fahrt.dauerMillis, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "Pendelweg",
        ).value
    } else 0f
    val (ort, kurs) = fahrt.position(zeitMillis, zeitversetzt)
    if (schiffsorte != null && objekt.objektId != null) {
        SideEffect { schiffsorte.setze(objekt.objektId, ort) }
    }
    val asset = objekt.typ.modellAsset
    if (schaum != null) Brandung(schiffssaum, schaum, Position(ort.x, 0f, ort.z), kurs)
    val faktor = if (asset != null) FRACHTER_LAENGE / asset.breite else 1f
    if (!SpielbrettModellNode(
        modelle, asset,
        position = Position(ort.x, WASSER_DREIECK_HOEHE, ort.z),
        rotation = Rotation(y = kurs),
        scale = Scale(faktor), farbe = objekt.typ.farbe,
    )) {
        CubeNode(
            size = Size(x = FRACHTER_LAENGE, y = .12f, z = .16f),
            materialInstance = materialInstance,
            position = Position(ort.x, WASSER_DREIECK_HOEHE + .06f, ort.z),
            rotation = Rotation(y = kurs),
        )
    }
}

@Composable
private fun rememberGleisplan(geometrie: SpielbrettGeometrie, modell: Spielbrett3DModell): Gleisplan =
    remember(geometrie, modell.kantenObjekte, modell.eckObjekte, modell.auflagen, modell.weitereFrachtpfade) {
        geometrie.gleisplan(modell)
    }

private fun EckObjektAuflage.station(plan: Gleisplan) = when (typ.form) {
    SpielObjektForm.MARKIERUNG, SpielObjektForm.TEICH -> null
    else -> plan.stationen[position]
}

private fun EckObjektAuflage.benoetigteModelle(plan: Gleisplan): List<SpielbrettModellAsset> {
    val station = station(plan)
    val halle = station?.halle ?: return listOfNotNull(typ.modellAsset?.ohneFestesGleis())
    return listOfNotNull(halle.modell, halle.aufsatz) + station.kais.map { it.modell }
}

private fun List<Gleispunkt>.positionen(hoehe: Float) = map { Position(it.ort.x, hoehe, it.ort.z) }
private fun Gleisstrecke.positionen() = punkte.positionen(GLEIS_OBERKANTE)

internal fun erstelleBauwerkHoverZiele(
    modell: Spielbrett3DModell,
    geometrie: SpielbrettGeometrie,
    gleisplan: Gleisplan,
): List<BauwerkHoverZiel> = buildList {
    modell.kantenObjekte
        .filter { objekt -> objekt.typ.hatHoverInfo }
        .forEach { objekt ->
            val schiff = objekt.typ.form == SpielObjektForm.FRACHTSCHIFF
            val fahrt = if (schiff) objekt.frachtschifffahrt(geometrie, gleisplan) else null
            val hoverKanten = if (fahrt?.pendelt == true) fahrt.abschnitte.map { it.kante } else listOf(objekt.position)
            hoverKanten.forEachIndexed route@ { index, kante ->
                val teil = fahrt?.abschnitte?.get(index)
                val anfang = teil?.hin?.first()?.ort ?: geometrie.punkt(kante.anfang) ?: return@route
                val ende = if (fahrt?.pendelt == false) anfang
                    else teil?.hin?.last()?.ort ?: geometrie.punkt(kante.ende) ?: return@route
                val hoehe = if (schiff) WASSER_DREIECK_HOEHE + .12f else OBJEKT_BASIS_HOEHE + .12f
                val mitteX = (anfang.x + ende.x) / 2f
                val mitteZ = (anfang.z + ende.z) / 2f
                val laenge = hypot(ende.x - anfang.x, ende.z - anfang.z)
                val asset = objekt.typ.modellAsset
                val gleis = if (objekt.typ.form == SpielObjektForm.SCHIENE) {
                    gleisplan.strecken.getValue(kante).positionen()
                } else null
                val kartenUmriss = when {
                    gleis != null -> SchwebekartenUmriss(laenge, 0.28f, GLEIS_OBERKANTE - OBJEKT_BASIS_HOEHE)
                    asset == null -> SchwebekartenUmriss(laenge, 0.12f, 0.16f)
                    else -> {
                        val massstab = asset.massstabFuerGrundflaeche(0.65f)
                        SchwebekartenUmriss(asset.breite * massstab, asset.tiefe * massstab, asset.hoehe * massstab)
                    }
                }
                add(
                    BauwerkHoverZiel(
                        schluessel = "kante:$kante:${objekt.typ.name}:${objekt.objektIds.joinToString()}",
                        typ = objekt.typ,
                        trefferPfade = when {
                            gleis != null -> listOf(gleis)
                            teil != null && fahrt.pendelt -> listOf(gleisplan.seewege.getValue(kante).positionen(hoehe))
                            else -> emptyList()
                        },
                        trefferAnfang = gleis?.first() ?: Position(
                            x = anfang.x,
                            y = hoehe,
                            z = anfang.z,
                        ),
                        trefferEnde = gleis?.last() ?: Position(
                            x = ende.x,
                            y = hoehe,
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
            val mitte = geometrie.dreieck(objekt.position).platz(objekt.typ).ort
            val abmessungen = objekt.typ.feldAbmessungen()
            add(
                BauwerkHoverZiel(
                    schluessel = "feld:${objekt.position}:${objekt.typ.name}",
                    typ = objekt.typ,
                    feld = objekt.position.zuKartenFeld(),
                    trefferAnfang = Position(
                        x = mitte.x,
                        y = objekt.typ.feldBasisHoehe,
                        z = mitte.z,
                    ),
                    trefferEnde = Position(
                        x = mitte.x,
                        y = objekt.typ.feldBasisHoehe + abmessungen.hoehe,
                        z = mitte.z,
                    ),
                    trefferRadius = max(abmessungen.radius * 1.35f, 0.44f),
                    prioritaet = 1,
                    infoPosition = Position(
                        x = mitte.x,
                        y = objekt.typ.feldBasisHoehe + abmessungen.hoehe + 0.42f,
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
            val station = objekt.station(gleisplan)
            val halle = station?.halle
            val hoehe = if (halle == null) abmessungen.hoehe else max(
                (halle.modell.hoehe + (halle.aufsatz?.hoehe ?: 0f)) * halle.massstab,
                if (station.kais.isEmpty()) 0f else 0.65f,
            )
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
                        y = OBJEKT_BASIS_HOEHE + hoehe,
                        z = punkt.z,
                    ),
                    kais = station?.kais.orEmpty(),
                    trefferRadius = if (station?.hafen == true) station.radius + 0.04f
                        else halle?.torAbstand ?: max(abmessungen.radius * 1.55f, 0.48f),
                    prioritaet = 0,
                    infoPosition = Position(
                        x = punkt.x,
                        y = OBJEKT_BASIS_HOEHE + hoehe + 0.42f,
                        z = punkt.z,
                    ),
                    kartenUmriss = if (halle == null) abmessungen.schwebekartenUmriss(objekt.typ.modellAsset)
                        else SchwebekartenUmriss(halle.modell.breite * halle.massstab,
                            halle.modell.tiefe * halle.massstab, hoehe),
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

internal fun SpielObjektTyp.eckAbmessungen(): ObjektAbmessungen = when (form) {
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

internal val SpielObjektTyp.feldBasisHoehe: Float
    get() = when (modellAsset) {
        SpielbrettModellAsset.BOHRINSEL, SpielbrettModellAsset.VORKOMMEN_WASSEROEL -> WASSER_DREIECK_HOEHE
        else -> OBJEKT_BASIS_HOEHE
    }

internal fun SpielObjektTyp.feldGrundflaechenDurchmesser(radius: Float): Float =
    if (modellAsset?.istVorkommen == true) 0.45f else radius * 2f

private fun SpielObjektTyp.feldKartenUmriss(abmessungen: ObjektAbmessungen): SchwebekartenUmriss {
    if (form == SpielObjektForm.GESCHAEFTSBANK) {
        // Die lesbare Tafelbreite bleibt unabhängig von der Größe und Stufe der Bank.
        return abmessungen.schwebekartenUmriss(SpielbrettModellAsset.GESCHAEFTSBANK, durchmesser = 0.94f)
    }
    return abmessungen.schwebekartenUmriss(modellAsset, feldGrundflaechenDurchmesser(abmessungen.radius))
}

internal fun SpielObjektTyp.feldAbmessungen(): ObjektAbmessungen = when (form) {
    SpielObjektForm.ABBAUEINHEIT -> ObjektAbmessungen(0.32f, 0.46f, 8)
    SpielObjektForm.GESCHAEFTSBANK -> ObjektAbmessungen(0.30f + bankModellstufe * 0.015f, 0.58f, 4)
    SpielObjektForm.PANZER -> ObjektAbmessungen(0.34f, 0.38f, 4)
    SpielObjektForm.KRIEGSSCHIFF -> ObjektAbmessungen(0.38f, 0.30f, 3)
    SpielObjektForm.MARKIERUNG -> ObjektAbmessungen(0.50f, 0.08f, 12)
    else -> ObjektAbmessungen(0.30f, 0.44f, 6)
}.let { abmessungen ->
    val asset = modellAsset
    if (asset == null) abmessungen else abmessungen.copy(
        hoehe = max(abmessungen.hoehe,
            asset.hoehe * asset.massstabFuerGrundflaeche(abmessungen.radius * 2f)),
    )
}

/** Die Markierung liegt unter dem Schiff. Punkte verbinden die letzte befahrbare
 * Ecke mit der Plattform, ohne eine weitere Wasserkante vorzutäuschen. */
@Composable
private fun SceneScope.SeewegLinie(punkte: List<Gleispunkt>, insel: BrettPunkt?, material: MaterialInstance) {
    if (punkte.isEmpty()) return
    val hoehe = WASSER_DREIECK_HOEHE + .018f
    val band = remember(punkte) { punkte.seewegMarkierung() }
    AbgeschraegtesGelaendeNode(band, material, schattenWerfen = false)
    if (insel != null) {
        val ende = punkte.last().ort
        for (i in 1..5) {
            val p = ende + (insel - ende) * (i / 6f)
            CylinderNode(radius = .052f, height = .014f, sideCount = 10, materialInstance = material,
                position = Position(p.x, hoehe, p.z))
        }
    }
}

/** Unveränderte Anlagen und Vorkommen werden durch eine Kamerageste nicht erneut komponiert. */
@Composable
private fun SceneScope.BrettObjektNodes(
    darstellung: SpielbrettObjektDarstellung,
    geometrie: SpielbrettGeometrie,
    modelle: SpielbrettModelle,
    objektMaterialien: Map<SpielObjektTyp, MaterialInstance>,
    bebauteFelder: Set<DreieckPosition>,
    panzerZiele: Map<KantenObjektAuflage, PanzerZiel>,
    nachtAnteil: Float,
    stunde: Float,
    verwaltungsKernMaterialien: Map<SpielObjektTyp, MaterialInstance>,
    gleisplan: Gleisplan,
    brettMaterialien: SpielbrettMaterialien,
    schiffsorte: Schiffsorte?,
    schaum: MaterialInstance?,
    lichtBereit: Boolean,
) {
    val bahnsteigMaterial = brettMaterialien.gleis(bahnsteigBeton)
    val versetzt = remember(darstellung.kanten) { zeitversetzteFrachter(darstellung.kanten) }
    darstellung.kanten.forEach { objekt ->
        if (objekt.typ.form == SpielObjektForm.SCHIENE) return@forEach
        val strecke = gleisplan.strecken[objekt.position]
        if (strecke != null && objekt.typ.form == SpielObjektForm.MARKIERUNG) {
            val auswahl = remember(strecke) { strecke.markierung() }
            AbgeschraegtesGelaendeNode(auswahl, objektMaterialien.getValue(objekt.typ))
            return@forEach
        }
        val anfang = geometrie.punkt(objekt.position.anfang)
        val ende = geometrie.punkt(objekt.position.ende)
        if (anfang != null && ende != null) {
            key(objekt.position, objekt.typ.modellAsset, objekt.typ.name, objekt.typ.zustand) {
                val deltaX = ende.x - anfang.x
                val deltaZ = ende.z - anfang.z
                val laenge = hypot(deltaX, deltaZ)
                val markierung = objekt.typ.form == SpielObjektForm.MARKIERUNG
                val seeweg = objekt.typ.form == SpielObjektForm.FRACHTSCHIFF
                val fahrt = if (seeweg) remember(objekt, geometrie, gleisplan) {
                    objekt.frachtschifffahrt(geometrie, gleisplan, gesamteRoute = objekt.seewegMarkierung != null)
                } else null
                if (fahrt != null) {
                    objekt.seewegMarkierung?.let { markierung ->
                        val linie = remember(objekt, gleisplan) {
                            objekt.routenStart?.let { gleisplan.seewegPunkte(objekt.bewegungsRoute, it) }.orEmpty()
                        }
                        SeewegLinie(linie, markierung.insel?.let { geometrie.dreieck(it).mittelpunkt },
                            brettMaterialien.unbeleuchtet(markierung.farbe))
                    }
                    FrachtschiffNode(
                        objekt = objekt,
                        fahrt = fahrt,
                        schiffsorte = schiffsorte,
                        zeitversetzt = objekt.objektId in versetzt,
                        schaum = schaum,
                        materialInstance = objektMaterialien.getValue(objekt.typ),
                        modelle = modelle,
                    )
                } else {
                    val basisHoehe = when {
                        seeweg || objekt.typ.form == SpielObjektForm.KRIEGSSCHIFF -> WASSER_DREIECK_HOEHE
                        objekt.typ.form == SpielObjektForm.PANZER &&
                            gleisplan.strecken[objekt.position]?.brueckenmitte != null -> GLEIS_OBERKANTE
                        else -> OBJEKT_BASIS_HOEHE
                    }
                    val asset = objekt.typ.modellAsset
                    val faktor = asset?.massstabFuerGrundflaeche(if (markierung) 0.3f else FAHRZEUG_LAENGE) ?: 1f
                    if (schaum != null && (seeweg || objekt.typ.form == SpielObjektForm.KRIEGSSCHIFF)) {
                        Brandung(schiffssaum, schaum, Position((anfang.x + ende.x) / 2f, .004f, (anfang.z + ende.z) / 2f),
                            -Math.toDegrees(atan2(deltaZ, deltaX).toDouble()).toFloat())
                    }
                    // Auch GLBs ohne Spielerfarbe-Material behalten eine sichtbare
                    // Besitzer-/Zustandsmarkierung, ohne ihre festen Farben zu verändern.
                    if (!markierung && (objekt.typ.spieler.isNotEmpty() || objekt.typ.zustand != ObjektDarstellungsZustand.INTAKT)) {
                        CylinderNode(radius = 0.38f, height = 0.018f, sideCount = 24,
                            materialInstance = objektMaterialien.getValue(objekt.typ),
                            position = Position((anfang.x + ende.x) / 2f, basisHoehe, (anfang.z + ende.z) / 2f))
                    }
                    val ziel = panzerZiele[objekt]
                    val modellSichtbar = SpielbrettModellNode(
                        modelle, asset,
                        position = Position((anfang.x + ende.x) / 2f, basisHoehe, (anfang.z + ende.z) / 2f),
                        rotation = Rotation(y = -Math.toDegrees(atan2(deltaZ, deltaX).toDouble()).toFloat()),
                        scale = Scale(faktor),
                        farbe = objekt.typ.farbe,
                        turmdrehung = ziel?.turmdrehung ?: 0f,
                    )
                    if (modellSichtbar && ziel?.belagerung != null) {
                        val standort = ziel.belagerung
                        val halle = gleisplan.stationen[standort]?.halle
                        Belagerungsfeuer(anfang, ende, standort == objekt.position.anfang,
                            basisHoehe, faktor, halle?.torAbstand ?: .42f, brettMaterialien)
                    }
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
        key(objekt.position, objekt.typ.modellAsset, objekt.typ.name, objekt.typ.zustand) {
            val (mitte, drehung) = remember(geometrie, objekt, objekt.position in bebauteFelder) {
                geometrie.dreieck(objekt.position).platz(objekt.typ, objekt.position in bebauteFelder)
            }
            val (radius, hoehe, seiten) = objekt.typ.feldAbmessungen()
            val asset = objekt.typ.modellAsset
            val faktor = asset?.massstabFuerGrundflaeche(objekt.typ.feldGrundflaechenDurchmesser(radius)) ?: 1f
            if (objekt.typ.spieler.isNotEmpty() || objekt.typ.zustand != ObjektDarstellungsZustand.INTAKT) {
                CylinderNode(radius = radius * 1.2f, height = 0.025f, sideCount = 24,
                    materialInstance = objektMaterialien.getValue(objekt.typ),
                    position = Position(mitte.x, objekt.typ.feldBasisHoehe, mitte.z))
            }
            if (!SpielbrettModellNode(
                modelle, asset,
                position = Position(mitte.x, objekt.typ.feldBasisHoehe, mitte.z),
                rotation = Rotation(y = drehung),
                scale = Scale(faktor),
                farbe = objekt.typ.farbe,
            )) {
                CylinderNode(
                    radius = radius,
                    height = hoehe,
                    sideCount = seiten,
                    rotation = Rotation(y = drehung),
                    materialInstance = objektMaterialien.getValue(objekt.typ),
                    position = Position(
                        x = mitte.x,
                        y = objekt.typ.feldBasisHoehe + hoehe / 2f,
                        z = mitte.z,
                    ),
                )
            }
        }
    }

    darstellung.ecken.forEach { objekt ->
        val punkt = geometrie.punkt(objekt.position)
        if (punkt != null) {
            key(objekt.position, objekt.typ.modellAsset, objekt.typ.name, objekt.typ.zustand) {
                val (radius, hoehe, seiten) = objekt.typ.eckAbmessungen()
                val leuchtet =
                    objekt.typ.istVerwaltungsstandort && lichtBereit && objekt.typ.zustand != ObjektDarstellungsZustand.ZERSTOERT
                val station = objekt.station(gleisplan)
                val halle = station?.halle
                val asset = halle?.modell ?: objekt.typ.modellAsset?.ohneFestesGleis()
                val faktor = halle?.massstab ?: asset?.massstabFuerGrundflaeche(radius * 2f) ?: 1f
                val boden = halle?.boden ?: if (station == null) OBJEKT_BASIS_HOEHE else BAHNSTEIG_HOEHE - 0.002f
                if (station != null || objekt.typ.spieler.isNotEmpty() || objekt.typ.zustand != ObjektDarstellungsZustand.INTAKT) {
                    val kaiDicke = 0.022f
                    val hoeheSockel = when {
                        station == null -> 0.025f
                        station.hafen -> boden - WASSER_DREIECK_HOEHE - kaiDicke
                        else -> 0.14f
                    }
                    val mitteY = when {
                        station == null -> OBJEKT_BASIS_HOEHE
                        station.hafen -> WASSER_DREIECK_HOEHE + hoeheSockel / 2
                        else -> (halle?.boden ?: OBJEKT_BASIS_HOEHE) - hoeheSockel / 2
                    }
                    CylinderNode(radius = station?.let { it.radius + 0.04f } ?: (radius * 1.2f),
                        height = hoeheSockel, sideCount = 24, materialInstance = objektMaterialien.getValue(objekt.typ),
                        position = Position(punkt.x, mitteY, punkt.z))
                    if (station?.hafen == true) {
                        CylinderNode(radius = station.radius + 0.04f, height = kaiDicke, sideCount = 24,
                            materialInstance = bahnsteigMaterial,
                            position = Position(punkt.x, boden - kaiDicke / 2f, punkt.z))
                        station.kais.forEach { kai ->
                            key(kai.kante, kai.rechts, kai.modell) {
                                val ort = punkt + kai.modellVersatz
                                SpielbrettModellNode(modelle, kai.modell, Position(ort.x, boden, ort.z),
                                    Rotation(y = kai.drehung), Scale(kai.laengsfaktor, 1f, 1f), objekt.typ.farbe)
                            }
                        }
                    } else if (station != null && halle == null) {
                        CylinderNode(radius = station.radius, height = boden - OBJEKT_BASIS_HOEHE, sideCount = 24,
                            materialInstance = bahnsteigMaterial,
                            position = Position(punkt.x, (OBJEKT_BASIS_HOEHE + boden) / 2, punkt.z))
                    }
                }
                if (halle != null) {
                    val drehung = Rotation(y = halle.drehung)
                    val sichtbar = SpielbrettModellNode(
                        modelle, halle.modell, Position(punkt.x, boden, punkt.z),
                        drehung, Scale(faktor), objekt.typ.farbe,
                    )
                    if (!sichtbar) {
                        // Auch während des Ladens darf kein massiver Sockel die Schienen verdecken.
                        CylinderNode(radius = station.radius, height = 0.06f, sideCount = 6,
                            materialInstance = objektMaterialien.getValue(objekt.typ),
                            position = Position(punkt.x, boden + 0.37f * faktor, punkt.z))
                    } else if (halle.aufsatz != null) {
                        val basis = Position(punkt.x, boden + halle.modell.hoehe * faktor, punkt.z)
                        val bereit = SpielbrettModellNode(
                            modelle, halle.aufsatz, basis, drehung, Scale(faktor), objekt.typ.farbe,
                        )
                        if (bereit && halle.aufsatz == SpielbrettModellAsset.HAFEN_FEUER &&
                            objekt.typ.zustand != ObjektDarstellungsZustand.ZERSTOERT) {
                            Hafenfeuer(basis, faktor, modelle.licht, nachtAnteil)
                        }
                        if (bereit && halle.aufsatz == SpielbrettModellAsset.HALLE_UHRTURM) {
                            Bahnhofsuhr(Position(basis.x, basis.y + .123f * faktor, basis.z), faktor, stunde, halle.drehung)
                        }
                    }
                } else if (asset == null && objekt.typ.zustand == ObjektDarstellungsZustand.ZERSTOERT) {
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
                    modelle, asset, position = Position(punkt.x, boden, punkt.z),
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
                } else if (asset == SpielbrettModellAsset.SPIEL_GROSSBAHNHOF ||
                    asset == SpielbrettModellAsset.SPIEL_HAUPTBAHNHOF) {
                    // Freistehende Stationen verwenden die viereckigen Zifferblätter aus station().
                    Bahnhofsuhr(Position(punkt.x - .42f * faktor, boden + .88f * faktor, punkt.z - .14f * faktor),
                        faktor, stunde, rechteckig = true)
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

private const val BRENNWEITE_MM = 28.0
private const val SENSORHOEHE_MM = 24f

private data class SpielbrettKamera(
    val position: Position,
    val fokus: Position,
    val oben: Direction,
    val maximalerZoom: Float,
    val massstab: Float?,
    val kartenMitte: Offset? = null,
) {
    fun welteinheitenProPixel(zoom: Float): Float? = massstab?.div(min(zoom, maximalerZoom))
}

@Composable
private fun spielbrettKamera(
    blick: BetrachtungsTransformation,
    szenengroesse: Float,
    groesse: IntSize,
    freiraum: PaddingValues,
): SpielbrettKamera {
    if (blick.neigungGrad == BetrachtungsTransformation.DRAUFSICHT_GRAD) {
        val richtung = LocalLayoutDirection.current
        val frei = with(LocalDensity.current) {
            Rect(
                freiraum.calculateLeftPadding(richtung).toPx(),
                freiraum.calculateTopPadding().toPx(),
                groesse.width - freiraum.calculateRightPadding(richtung).toPx(),
                groesse.height - freiraum.calculateBottomPadding().toPx(),
            )
        }
        // Filaments perspektivische Kamera bildet die komplette Sensorhöhe ab.
        // Den Kartenmittelpunkt zwischen die Leisten rücken, ohne den gespeicherten Fokus zu ändern.
        // Der Umkreis hält alle sechs Ecken bei jeder Drehung im Bild, ohne Zoomwechsel.
        val massstab = 1.08f * szenengroesse / frei.minDimension.coerceAtLeast(1f)
        val abstand = massstab * groesse.height.coerceAtLeast(1) * BRENNWEITE_MM.toFloat() / SENSORHOEHE_MM
        val maximalerZoom = maximalerSpielbrettZoom(abstand)
        val zoom = min(blick.zoom, maximalerZoom)
        val versatz = kartenVersatz(
            (groesse.width * .5f - frei.center.x) * massstab / zoom,
            (groesse.height * .5f - frei.center.y) * massstab / zoom,
            blick.azimutGrad,
        )
        val fokus = Position(
            x = blick.fokusX + versatz.x,
            y = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE,
            z = blick.fokusZ + versatz.z,
        )
        // Bei senkrechtem Blick wäre die übliche Y-Achse parallel zur Blickrichtung.
        val oben = kartenVersatz(0f, -1f, blick.azimutGrad)
        return SpielbrettKamera(fokus.copy(y = fokus.y + abstand / zoom), fokus,
            Direction(x = oben.x, z = oben.z), maximalerZoom, massstab, frei.center)
    }

    val abstand = szenengroesse * 1.15f + AUFLAGEN_HOEHE * 2f
    val maximalerZoom = maximalerSpielbrettZoom(abstand)
    val zoom = min(blick.zoom, maximalerZoom)
    val distanz = abstand / zoom
    val azimut = Math.toRadians(blick.azimutGrad.toDouble())
    val neigung = Math.toRadians(blick.neigungGrad.toDouble())
    val horizontal = distanz * cos(neigung).toFloat()
    val fokus = Position(blick.fokusX, KAMERA_FOKUS_HOEHE, blick.fokusZ)
    val position = Position(
        x = fokus.x + horizontal * sin(azimut).toFloat(),
        y = fokus.y + distanz * sin(neigung).toFloat(),
        z = fokus.z + horizontal * cos(azimut).toFloat(),
    )
    val seite = min(groesse.width, groesse.height)
    return SpielbrettKamera(position, fokus, Direction(y = 1f), maximalerZoom,
        if (seite > 0) szenengroesse / seite else null)
}

private class BetrachtungsGesten(
    private val status: BetrachtungsTransformationsStatus,
    private val drehung: KartenDrehung,
    private val beiTippen: (x: Float, y: Float) -> Unit,
) {
    private var letzteMitte = Offset.Zero
    private var letzteAchse = Offset.Zero
    private var ersterZeiger = -1
    private var wurdeBewegt = false

    fun verarbeite(ereignis: MotionEvent, kamera: SpielbrettKamera): Boolean {
        when (ereignis.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                letzteMitte = ereignis.punkt(0)
                wurdeBewegt = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                wurdeBewegt = true
                if (ereignis.pointerCount == 2) {
                    drehung.unterbrechen()
                    merkeFinger(ereignis, 0, 1)
                }
            }
            MotionEvent.ACTION_MOVE -> when (ereignis.pointerCount) {
                1 -> ziehe(ereignis, kamera)
                2 -> zweiFinger(ereignis, kamera)
            }
            MotionEvent.ACTION_POINTER_UP -> when (ereignis.pointerCount) {
                3 -> {
                    val uebrig = (0..2).filter { it != ereignis.actionIndex }
                    merkeFinger(ereignis, uebrig[0], uebrig[1])
                }
                2 -> {
                    drehung.einrasten()
                    letzteMitte = ereignis.punkt(1 - ereignis.actionIndex)
                }
            }
            MotionEvent.ACTION_UP -> {
                ziehe(ereignis, kamera)
                if (!wurdeBewegt) beiTippen(ereignis.x, ereignis.y)
            }
            MotionEvent.ACTION_CANCEL -> if (ereignis.pointerCount >= 2) drehung.einrasten()
        }
        return true
    }

    private fun ziehe(ereignis: MotionEvent, kamera: SpielbrettKamera) {
        val punkt = ereignis.punkt(0)
        val delta = punkt - letzteMitte
        val schwelle = if (ereignis.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) 2f else 12f
        if (!wurdeBewegt && delta.getDistance() < schwelle) return
        wurdeBewegt = true
        letzteMitte = punkt
        val massstab = kamera.welteinheitenProPixel(status.zoom) ?: return
        status.verschiebeDurchBildschirmgeste(delta.x, delta.y, massstab)
    }

    private fun merkeFinger(ereignis: MotionEvent, erster: Int, zweiter: Int) {
        ersterZeiger = ereignis.getPointerId(erster)
        letzteMitte = (ereignis.punkt(erster) + ereignis.punkt(zweiter)) / 2f
        letzteAchse = ereignis.punkt(zweiter) - ereignis.punkt(erster)
    }

    private fun zweiFinger(ereignis: MotionEvent, kamera: SpielbrettKamera) {
        val erster = ereignis.findPointerIndex(ersterZeiger)
        if (erster < 0) return
        val vorher = letzteAchse
        val von = letzteMitte
        merkeFinger(ereignis, erster, 1 - erster)
        val alt = vorher.getDistance()
        val neu = letzteAchse.getDistance()
        if (alt < 1f || neu < 1f) return

        val mitte = kamera.kartenMitte
        if (mitte == null) {
            val delta = letzteMitte - von
            status.zoome(neu / alt, kamera.maximalerZoom)
            status.dreheUmFokus(-delta.x * .3f, -delta.y * .24f)
        } else {
            // Der Kartenpunkt zwischen den Fingern bleibt beim Drehen und Zoomen unter ihnen.
            fun versatz(punkt: Offset): BrettPunkt {
                val abstand = (punkt - mitte) * requireNotNull(kamera.welteinheitenProPixel(status.zoom))
                return kartenVersatz(abstand.x, abstand.y, status.azimutGrad)
            }
            val anker = versatz(von)
            status.zoome(neu / alt, kamera.maximalerZoom)
            status.dreheUmFokus(drehwinkel(vorher, letzteAchse), 0f)
            val danach = versatz(letzteMitte)
            status.setzeFokus(status.fokusX + anker.x - danach.x, status.fokusZ + anker.z - danach.z)
        }
    }

    private fun MotionEvent.punkt(index: Int) = Offset(getX(index), getY(index))
}

private fun io.github.sceneview.loaders.MaterialLoader.doppelseitigesMaterial(
    farbe: Color,
    rauheit: Float,
): MaterialInstance = createColorInstance(
    color = farbe,
    metallic = 0f,
    roughness = rauheit,
).apply {
    // Das Farbmaterial unterstützt keine doppelseitige Beleuchtung, aber sichtbare Rückseiten.
    setCullingMode(Material.CullingMode.NONE)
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
    val feldOrte = remember(geometrie, modell.feldObjekte) {
        val bebaut = modell.feldObjekte.filter { it.typ.form != SpielObjektForm.MARKIERUNG }.mapTo(hashSetOf()) { it.position }
        modell.feldObjekte.map { geometrie.dreieck(it.position).platz(it.typ, it.position in bebaut).ort }
    }
    val gleisplan = rememberGleisplan(geometrie, modell)
    val binnen = remember(geometrie, modell.zeigeWasserFlaeche, modell.auflagen) {
        if (modell.zeigeWasserFlaeche) binnenmeerDreiecke(geometrie, modell.auflagen) else emptySet()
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
        drawRect(if (modell.zeigeWasserFlaeche) WasserFarbe else VorschauFarbe)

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

        val halbeBrettBreite = rahmenGeometrie.breite / 2f + BRETT_RAND
        val halbeBrettTiefe = rahmenGeometrie.tiefe / 2f + BRETT_RAND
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
                    add(unskalierteProjektion(VorschauWeltPunkt(x, WASSER_DREIECK_HOEHE, z)))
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

        for (feld in binnen) {
            val punkte = geometrie.dreieck(feld).ecken.map { VorschauWeltPunkt(it.x, WASSER_DREIECK_HOEHE, it.z) }
            drawPath(pfad(punkte), Color(0xFF2C8986))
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
                        strokeWidth = min(1.5.dp.toPx(), massstab * .09f),
                    )
                }
            }

        fun zeichneGleis(strecke: Gleisstrecke, farbe: Color, breite: Float) {
            val pfad = Path()
            strecke.punkte.forEachIndexed { index, punkt ->
                val p = VorschauWeltPunkt(punkt.ort.x, GLEIS_OBERKANTE, punkt.ort.z).alsOffset()
                if (index == 0) pfad.moveTo(p.x, p.y) else pfad.lineTo(p.x, p.y)
            }
            drawPath(pfad, farbe, style = Stroke(width = breite))
        }
        gleisplan.stationen.values.forEach { station ->
            station.kais.forEach { kai ->
                val innen = station.mitte + kai.versatz + kai.richtung * .42f
                val ende = station.mitte + kai.versatz + kai.richtung * kai.kopf
                drawLine(station.farbe,
                    VorschauWeltPunkt(innen.x, OBJEKT_BASIS_HOEHE, innen.z).alsOffset(),
                    VorschauWeltPunkt(ende.x, WASSER_DREIECK_HOEHE + 0.13f, ende.z).alsOffset(),
                    strokeWidth = if (kai.kran) 6.dp.toPx() else 3.dp.toPx())
            }
        }
        gleisplan.strecken.values.forEach { zeichneGleis(it, it.farbe, 4.dp.toPx()) }
        modell.kantenObjekte.forEach { objekt ->
            if (objekt.typ.form == SpielObjektForm.SCHIENE) return@forEach
            val strecke = gleisplan.strecken[objekt.position]
            if (strecke != null && objekt.typ.form == SpielObjektForm.MARKIERUNG) {
                zeichneGleis(strecke, objekt.typ.farbe, 6.dp.toPx())
                return@forEach
            }
            if (objekt.typ.form == SpielObjektForm.FRACHTSCHIFF) {
                val fahrt = objekt.frachtschifffahrt(geometrie, gleisplan, gesamteRoute = objekt.seewegMarkierung != null)
                if (fahrt != null) {
                    objekt.seewegMarkierung?.let { markierung ->
                        val pfad = Path()
                        val linie = objekt.routenStart?.let { gleisplan.seewegPunkte(objekt.bewegungsRoute, it) }.orEmpty()
                        linie.forEachIndexed { index, punkt ->
                            val p = VorschauWeltPunkt(punkt.ort.x, WASSER_DREIECK_HOEHE, punkt.ort.z).alsOffset()
                            if (index == 0) pfad.moveTo(p.x, p.y) else pfad.lineTo(p.x, p.y)
                        }
                        drawPath(pfad, markierung.farbe, style = Stroke(width = 2.dp.toPx()))
                    }
                    val halt = fahrt.hin.punkte.first()
                    fun rumpf(weg: Float) = halt.versetzt(weg, 0f).let {
                        VorschauWeltPunkt(it.x, WASSER_DREIECK_HOEHE + .12f, it.z).alsOffset()
                    }
                    drawLine(objekt.typ.farbe, rumpf(-FRACHTER_LAENGE / 2), rumpf(FRACHTER_LAENGE / 2),
                        strokeWidth = 4.dp.toPx())
                    return@forEach
                }
            }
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
        modell.feldObjekte.forEachIndexed { index, objekt ->
            val mitte = feldOrte[index]
            // Auch auf kleinen Vorschauen soll ein Vorkommen in sein Dreieck passen.
            val markierung = objekt.typ.form == SpielObjektForm.MARKIERUNG
            drawCircle(
                color = objekt.typ.farbe,
                radius = when {
                    markierung && objekt.typ.modellAsset != null -> min(8.dp.toPx(), massstab * .36f)
                    markierung -> 8.dp.toPx()
                    else -> 6.dp.toPx()
                },
                center = VorschauWeltPunkt(mitte.x, objekt.typ.feldBasisHoehe, mitte.z).alsOffset(),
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
