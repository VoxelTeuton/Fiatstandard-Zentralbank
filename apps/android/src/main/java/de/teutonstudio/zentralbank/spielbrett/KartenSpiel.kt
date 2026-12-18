package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.planung.geplanteBewegung
import de.teutonstudio.zentralbank.fachlogik.planung.GeplanteBewegung
import de.teutonstudio.zentralbank.fachlogik.auswertung.FlottenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.Seeanschluss
import de.teutonstudio.zentralbank.fachlogik.auswertung.TruppenWege
import androidx.activity.compose.BackHandler
import de.teutonstudio.zentralbank.spielui.SpielUiReferenz
import androidx.compose.foundation.Image
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.background
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RohstoffKostenGrafik
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.ereignis.KartenAenderungsGrund
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.AnlagenZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.WirtschaftsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.ProzugStatus
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.bauteilIconPfadOderNull
import kotlinx.serialization.json.Json

private val kartenEntwurfJson = Json { classDiscriminator = "art"; ignoreUnknownKeys = true }

private fun KartenOrt?.alsEntwurfText(): String? = this?.let {
    kartenEntwurfJson.encodeToString(KartenOrt.serializer(), it)
}

private fun entwurfOrt(text: String?): KartenOrt? = text?.let {
    runCatching { kartenEntwurfJson.decodeFromString(KartenOrt.serializer(), it) }.getOrNull()
}

internal enum class SpielKartenWerkzeug(
    val beschriftung: String,
    val ziel: KartenZielModus,
    val startBauteil: BauteilTyp? = null,
    val startKriegsEinheit: KriegsEinheitTyp? = null,
) {
    HAUPTBAHNHOF("Hauptbahnhof", KartenZielModus.ECKE, BauteilTyp.HAUPTBAHNHOF),
    BAHNHOF("Bahnhof", KartenZielModus.ECKE, BauteilTyp.BAHNHOF),
    HAFEN("Hafen", KartenZielModus.ECKE, BauteilTyp.HAFEN),
    FRACHTER_BAUEN("Frachter bauen", KartenZielModus.ECKE),
    FRACHTSCHIFF("Frachtschiff", KartenZielModus.ECKE, BauteilTyp.FRACHTSCHIFF),
    AUFWERTEN("Aufwerten", KartenZielModus.ECKE),
    ECKE_BELAGERN("Belagern", KartenZielModus.ECKE),
    ECKE_ZERSTOEREN("Zerstören", KartenZielModus.ECKE),
    ECKE_REPARIEREN("Reparieren", KartenZielModus.ECKE),
    ECKE_ENTFERNEN("Entfernen", KartenZielModus.ECKE),
    SCHIENE("Handelslinie", KartenZielModus.KANTE, BauteilTyp.EISENBAHNLINIE),
    PANZER_BAUEN(
        "Panzer bauen",
        KartenZielModus.KANTE,
        startKriegsEinheit = KriegsEinheitTyp.PANZER,
    ),
    KRIEGSSCHIFF_BAUEN(
        "Kriegsschiff bauen",
        KartenZielModus.KANTE,
        startKriegsEinheit = KriegsEinheitTyp.KRIEGSSCHIFF,
    ),
    TRUPPE_BEWEGEN("Truppe bewegen", KartenZielModus.KANTE),
    TRUPPE_ENTFERNEN("Truppe entfernen", KartenZielModus.KANTE),
    KANTE_ZERSTOEREN("Zerstören", KartenZielModus.KANTE),
    KANTE_REPARIEREN("Reparieren", KartenZielModus.KANTE),
    KANTE_ENTFERNEN("Entfernen", KartenZielModus.KANTE),
    GESCHAEFTSBANK("Geschäftsbank", KartenZielModus.FELD, BauteilTyp.GESCHAEFTSBANK),
    VIEHHOF("Viehhof", KartenZielModus.FELD, BauteilTyp.VIEHHOF),
    ANGLER("Fischer", KartenZielModus.FELD, BauteilTyp.ANGLER),
    METZGER("Metzger", KartenZielModus.FELD, BauteilTyp.METZGER),
    ACKERBAU("Ackerbau", KartenZielModus.FELD, BauteilTyp.ACKERBAU),
    WINDMUEHLE("Windmühle", KartenZielModus.FELD, BauteilTyp.WINDMUEHLE),
    BAECKER("Bäcker", KartenZielModus.FELD, BauteilTyp.BAECKER),
    ZIEGELBRENNER(
        "Ziegelbrenner",
        KartenZielModus.FELD,
        BauteilTyp.ZIEGELBRENNER,
    ),
    LEHMINE("Lehmmine", KartenZielModus.FELD, BauteilTyp.LEHMINE),
    FOERSTER("Förster", KartenZielModus.FELD, BauteilTyp.FOERSTER),
    SCHREINER("Schreiner", KartenZielModus.FELD, BauteilTyp.SCHREINER),
    BOHRTURM("Bohrturm", KartenZielModus.FELD, BauteilTyp.BOHRTURM),
    RAFFINERIE("Raffinerie", KartenZielModus.FELD, BauteilTyp.RAFFINERIE),
    SYNTHETIK_RAFFINERIE(
        "Synthetik-Raffinerie",
        KartenZielModus.FELD,
        BauteilTyp.SYNTHETIK_RAFFINERIE,
    ),
    KOHLEMINE("Kohlemine", KartenZielModus.FELD, BauteilTyp.KOHLEMINE),
    STAHLFABRIK("Stahlfabrik", KartenZielModus.FELD, BauteilTyp.STAHLFABRIK),
    EISENMINE("Eisenmine", KartenZielModus.FELD, BauteilTyp.EISENMINE),
    LAGER("Lager", KartenZielModus.FELD, BauteilTyp.LAGER),
    FELD_ZERSTOEREN("Zerstören", KartenZielModus.FELD),
    FELD_REAKTIVIEREN("Reaktivieren", KartenZielModus.FELD),
    FELD_ENTFERNEN("Entfernen", KartenZielModus.FELD),
}

private val planbareWerkzeuge: List<SpielKartenWerkzeug> =
    SpielKartenWerkzeug.entries.filter { eintrag ->
        eintrag.startBauteil != null &&
            eintrag != SpielKartenWerkzeug.HAUPTBAHNHOF
    }

private val militaerWerkzeuge = setOf(
    SpielKartenWerkzeug.PANZER_BAUEN, SpielKartenWerkzeug.KRIEGSSCHIFF_BAUEN,
    SpielKartenWerkzeug.TRUPPE_BEWEGEN, SpielKartenWerkzeug.TRUPPE_ENTFERNEN,
    SpielKartenWerkzeug.ECKE_BELAGERN,
)

internal fun planbareWerkzeugeAmOrt(ort: KartenOrt): List<SpielKartenWerkzeug> {
    val ziel = when (ort) {
        is KartenOrt.Ecke -> KartenZielModus.ECKE
        is KartenOrt.Kante -> KartenZielModus.KANTE
        is KartenOrt.Feld -> KartenZielModus.FELD
    }
    return planbareWerkzeuge.filter { it.ziel == ziel }
}

internal val planbareBauteilTypen: Set<BauteilTyp> =
    planbareWerkzeuge.mapNotNullTo(mutableSetOf(), SpielKartenWerkzeug::startBauteil)

internal fun direkteKartenAuswahlAktiv(
    spielabschnitt: Spielabschnitt,
    kompakteZentrale: Boolean,
    planungsmodus: Boolean,
    bauteilVorgewaehlt: Boolean,
    seewegWirdBearbeitet: Boolean,
    truppenWerdenBewegt: Boolean,
): Boolean =
    spielabschnitt == Spielabschnitt.RUNDE_NULL ||
        planungsmodus || !kompakteZentrale || bauteilVorgewaehlt ||
        seewegWirdBearbeitet || truppenWerdenBewegt

private val KompakteKopfleistenHoehe = 146.dp

@Composable
fun KartenSpielBildschirm(
    zustand: SpielZustand,
    beiEreignis: (SpielEreignis) -> Unit,
    beiRueckgaengig: () -> Unit,
    beiWiederholen: () -> Unit,
    modifier: Modifier = Modifier,
    kompakteZentrale: Boolean = false,
    vorgewaehltesBauteil: BauteilTyp? = null,
    beiBauauftragBeendet: () -> Unit = {},
    beiBauAusFinanzmitteln: ((SpielEreignis, Map<Rohstoff, Int>) -> Boolean)? = null,
    beiBauplanAusLager: ((List<List<SpielEreignis>>) -> Boolean)? = null,
    beiBauplanAusFinanzmitteln: ((List<List<SpielEreignis>>, Map<Rohstoff, Int>) -> Boolean)? = null,
    vorgewaehltesWerkzeug: String? = null,
    entwurfErsterOrt: String? = null,
    entwurfZielOrt: String? = null,
    entwurfTruppen: List<String> = emptyList(),
    beiKartenWerkzeugAusgewaehlt: (String, BauteilTyp?) -> Unit = { _, _ -> },
    beiKartenTeilzustandAenderung: (String?, String?, List<String>) -> Unit = { _, _, _ -> },
    nachtFortschritt: androidx.compose.runtime.State<Float>? = null,
    szeneAktiv: Boolean = true,
    bestaetigterProzug: ProzugStatus? = null,
    beiWirtschaftsAktion: (SpielAktion) -> Unit = {},
    pflichtFokus: Pair<Int, KartenEcke>? = null,
    spielrandFreiraum: PaddingValues = PaddingValues(),
    beiAnleihenregisterOeffnen: (() -> Unit)? = null,
    startaufstellungAktiv: Boolean = true,
    startleisteOffen: Boolean = true,
    startaufstellungFehler: String? = null,
    beiBeschaffung: ((Rohstoff, Int) -> Unit)? = null,
    bauhandel: Bauhandel? = null,
    geplanteBewegungen: List<GeplanteBewegung> = emptyList(),
    bau: Bauzustand = remember(zustand.aktiverSpieler, zustand.zugStatus?.zugId, zustand.zugStatus?.phase) { Bauzustand() },
) {
    val karte = zustand.karte
    if (karte == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Dieser ältere Spielstand enthält noch keine Spielkarte.")
        }
        return
    }
    val aktiverSpieler = zustand.aktiverSpieler ?: zustand.ergebnis?.gewinner
    if (aktiverSpieler == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Es ist kein aktiver Spieler vorhanden.")
        }
        return
    }
    val rundeNull = zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL
    // Ein neuer autoritativer Stand ersetzt den Entwurf, etwa beim Spielerwechsel.
    var startaufstellung by remember(zustand.takeIf { rundeNull }) { mutableStateOf(Startaufstellung(zustand)) }
    var startbauFehler by remember(zustand.takeIf { rundeNull }) { mutableStateOf<String?>(null) }
    val startbestandZustand = startaufstellung.zustand
    val wirtschaftsAntwort = androidx.compose.runtime.produceState<
        Triple<SpielZustand, WirtschaftsBeobachtung?, List<SpielAktion>>?
    >(null, zustand, aktiverSpieler, bestaetigterProzug) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            Triple(
                zustand,
                WirtschaftsAuswertung.fuerSpieler(zustand, aktiverSpieler, bestaetigterProzug),
                AktionsAuswertung.wirtschaftsAktionen(zustand, aktiverSpieler),
            )
        }
    }.value?.takeIf { it.first === zustand }
    val wirtschaft = wirtschaftsAntwort?.second
    val wirtschaftsAktionen = wirtschaftsAntwort?.third.orEmpty()
    val aktiverSpielerIndex = zustand.spieler.indexOfFirst { it.id == aktiverSpieler }
        .coerceAtLeast(0)
    val zeitfenster = spielzugZeitfenster(
        spielerIndex = aktiverSpielerIndex,
        spielerAnzahl = zustand.spieler.size.coerceAtLeast(1),
    )
    val himmel = HimmelsDarstellung.fuerSpielzug(zeitfenster)
    val betrachtungsStatus = LocalPartieKamera.current ?: rememberBetrachtungsTransformationsStatus()
    val nachtAnsicht = rememberBetrachtungsTransformationsStatus()
    val nachtFlug = nachtFortschritt?.takeUnless { betrachtungsStatus.istDraufsicht }
    if (nachtFlug != null) {
        val nacht = nachtFlug.value
        val blick = betrachtungsStatus.transformation
        val uebergang = (minOf(nacht, 1f - nacht) * 5f).coerceIn(0f, 1f)
        SideEffect {
            nachtAnsicht.setze(blick.copy(
                zoom = blick.zoom + (0.82f - blick.zoom) * uebergang,
                azimutGrad = blick.azimutGrad + 20f * uebergang,
                neigungGrad = blick.neigungGrad + (42f - blick.neigungGrad) * uebergang,
            ))
        }
    }

    LaunchedEffect(pflichtFokus) {
        val ecke = pflichtFokus?.second ?: return@LaunchedEffect
        val hexagon = zustand.karte?.hexagon ?: return@LaunchedEffect
        berechneSpielbrettGeometrie(hexagon).punkt(ecke)?.let { punkt ->
            betrachtungsStatus.setzeFokus(punkt.x, punkt.z)
        }
    }

    var wirtschaftOffen by remember { mutableStateOf(false) }
    val kopfleistenFreiraum = maxOf(KompakteKopfleistenHoehe, spielrandFreiraum.calculateTopPadding())
    val seitenleistenFreiraum = spielrandFreiraum.calculateStartPadding(LocalLayoutDirection.current)
    val rundeNullRestbestand = if (rundeNull && startbestandZustand.aktiverSpieler == aktiverSpieler &&
        startbestandZustand.spielabschnitt == Spielabschnitt.RUNDE_NULL
    ) {
        startbestandZustand.rundeNullRestbestand?.let { it[aktiverSpieler].orEmpty() }
            ?: mapOf(BauteilTyp.HAUPTBAHNHOF to 1)
    } else {
        emptyMap()
    }
    val freieWirtschaft = if (rundeNull) startbestandZustand.rundeNullFreieWirtschaftseinheiten.getOrDefault(aktiverSpieler, 0) else 0
    val rundeNullWerkzeuge = SpielKartenWerkzeug.entries.filter { eintrag ->
        val bauteil = eintrag.startBauteil
        bauteil != null && bauteil != BauteilTyp.LAGER &&
            (!bauteil.benoetigtNahrungskette || startbestandZustand.karte?.nahrungskette == true) &&
            (rundeNullRestbestand.getOrDefault(bauteil, 0) > 0 ||
            (freieWirtschaft > 0 && bauteil.art == BauteilArt.WIRTSCHAFTSREGION))
    }
    var werkzeug by remember(
        zustand.spielabschnitt,
        aktiverSpieler,
    ) {
        mutableStateOf(
            if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
                rundeNullWerkzeuge.firstOrNull() ?: SpielKartenWerkzeug.HAUPTBAHNHOF
            } else {
                SpielKartenWerkzeug.BAHNHOF
            },
        )
    }
    val startWerkzeug = werkzeug.takeIf { it in rundeNullWerkzeuge } ?: rundeNullWerkzeuge.firstOrNull()
    val startaufstellungFertig = rundeNull && startaufstellung.platzierungen.isNotEmpty() &&
        (startbestandZustand.spielabschnitt != Spielabschnitt.RUNDE_NULL ||
            startbestandZustand.aktiverSpieler != aktiverSpieler)
    val startbauEntfernen: (KartenOrt) -> Boolean = { ort ->
        if (startaufstellung.platzierungen.none { it.ort == ort }) false else {
            val vorher = startaufstellung.platzierungen.size
            startaufstellung = startaufstellung.ohne(zustand, ort)
            val abhaengig = vorher - startaufstellung.platzierungen.size - 1
            startbauFehler = if (abhaengig > 0) "Abhängige Startbauten wurden ebenfalls entfernt ($abhaengig)." else null
            true
        }
    }
    var ausgewaehltesZiel by remember { mutableStateOf<KartenOrt?>(null) }
    var seewegStart by remember { mutableStateOf<KartenOrt.Ecke?>(null) }
    var seewegBearbeitungId by remember { mutableStateOf<String?>(null) }
    var aktiverSeewegId by remember { mutableStateOf<String?>(null) }
    var truppenStart by remember { mutableStateOf<KartenOrt.Kante?>(null) }
    var ausgewaehlteTruppenIds by remember { mutableStateOf(emptyList<String>()) }
    var werkzeugVorTruppenbewegung by remember { mutableStateOf<SpielKartenWerkzeug?>(null) }
    var werkzeugVorHoverAufwertung by remember { mutableStateOf<SpielKartenWerkzeug?>(null) }
    val planungsmodus = bau.offen && !rundeNull && zustand.ergebnis == null
    val geplanteBauten = bau.auftraege
    val kartenleiste = LocalKartenleiste.current
    val militaerAnsicht = kartenleiste?.steuerung?.ansicht == KartenAnsicht.MILITAERISCH
    val einheitenAktiv = militaerAnsicht && !planungsmodus && !rundeNull &&
        zustand.zugStatus?.phase in listOf(ZugPhase.Zug, ZugPhase.Epizug) && zustand.ergebnis == null
    var einheit by remember(einheitenAktiv) { mutableStateOf<SpielKartenWerkzeug?>(null) }

    val bauplanQuelle = BauplanQuelle(zustand, geplanteBauten)
    val bauplanPruefung = rememberBauplanPruefung(bauplanQuelle)
    val bauplanAktuell = bauplanPruefung?.istAktuell(bauplanQuelle) == true
    val planungsErgebnis = bauplanPruefung?.projektion ?: Result.success(zustand)
    val planungsZustand = planungsErgebnis.getOrElse { zustand }
    val aktuell = bauplanPruefung?.takeIf { bauplanAktuell }
    val angezeigteKarte = when {
        rundeNull -> startbestandZustand.karte ?: karte
        planungsmodus -> planungsZustand.karte ?: karte
        else -> karte
    }
    val hervorgehobeneRoute = rememberHervorgehobeneSeewegRoute(angezeigteKarte, aktiverSeewegId)
    val bankZinsenJeAnleihe = remember(zustand.bankAnleihen, zustand.anleihen, zustand.rundenzähler) {
        zustand.bankZinsenJeAnleihe()
    }
    val festeBankBestaende = remember(zustand.bankUndOffshoreRegelnAktiv, zustand.anleiheBankstandorte,
        zustand.anleihen, zustand.rundenzähler) {
        if (zustand.bankUndOffshoreRegelnAktiv) zustand.bankBestaendeNachStandort() else null
    }
    val modellQuelle = KartenModellQuelle(angezeigteKarte, zustand.spieler.map { it.id },
        if (planungsmodus) null else ausgewaehltesZiel ?: seewegStart ?: truppenStart,
        hervorgehobeneRoute, zustand.konflikte,
        bankZinsenJeAnleihe, festeBankBestaende,
        zustand.spieler.mapNotNull { s -> s.farbe?.let { s.id to it } }.toMap())
    val militaer = remember(SpielUiReferenz(angezeigteKarte), zustand.konflikte, zustand.belagerungen, zustand.rundenzähler,
        zustand.letzteLandschlachten, zustand.spieler.map { it.id to it.farbe }, zustand.zugStatus?.prozug?.oelabholungen) {
        MilitaerLage.lokal(zustand, angezeigteKarte)
    }
    val vorbereitet by rememberKartenSpielModell(modellQuelle)
    val brettModell = vorbereitet?.modell
    val kartenDatenAktuell = (!planungsmodus || bauplanAktuell) && vorbereitet?.eingabenAktuell(modellQuelle) == true
    val bauAktiv = planungsmodus && kartenDatenAktuell && szeneAktiv && nachtFortschritt == null
    val pruefung = pruefeBauort(aktuell?.projektion?.getOrNull()?.takeIf { bauAktiv && !bau.details }, bau)
    val ebene = if (planungsmodus) BauEbene(bau, pruefung, bauAktiv, spielrandFreiraum) else null
    LaunchedEffect(vorbereitet) {
        if (vorbereitet?.neuBerechnet == true) Spielbrett3DInstrumentierung.modellErzeugt()
    }

    val beendeTruppenbewegung: () -> Unit = {
        truppenStart = null
        ausgewaehlteTruppenIds = emptyList()
        werkzeugVorTruppenbewegung?.let { vorher -> werkzeug = vorher }
        werkzeugVorTruppenbewegung = null
    }

    LaunchedEffect(planungsmodus) {
        if (planungsmodus) {
            beendeTruppenbewegung()
            ausgewaehltesZiel = null
            seewegStart = null
            seewegBearbeitungId = null
            werkzeugVorHoverAufwertung = null
        }
    }

    LaunchedEffect(
        rundeNull,
        vorgewaehltesBauteil,
        vorgewaehltesWerkzeug,
        entwurfErsterOrt,
        entwurfZielOrt,
        entwurfTruppen,
    ) {
        if (rundeNull) return@LaunchedEffect
        val externesWerkzeug = vorgewaehltesWerkzeug
            ?.let { name -> SpielKartenWerkzeug.entries.firstOrNull { it.name == name } }
            ?: vorgewaehltesBauteil?.let { bauteil ->
                SpielKartenWerkzeug.entries.firstOrNull { eintrag -> eintrag.startBauteil == bauteil }
            }
        externesWerkzeug?.let {
            bau.minimieren()
            werkzeug = it
            werkzeugVorHoverAufwertung = null
            ausgewaehltesZiel = entwurfOrt(entwurfZielOrt)
            seewegStart = entwurfOrt(entwurfErsterOrt) as? KartenOrt.Ecke
            truppenStart = entwurfOrt(entwurfErsterOrt) as? KartenOrt.Kante
            ausgewaehlteTruppenIds = entwurfTruppen
            seewegBearbeitungId = null
        } ?: run {
            if (zustand.spielabschnitt == Spielabschnitt.REGULAER) {
                werkzeug = SpielKartenWerkzeug.BAHNHOF
                ausgewaehltesZiel = null
                seewegStart = null
                truppenStart = null
                ausgewaehlteTruppenIds = emptyList()
                seewegBearbeitungId = null
            }
        }
    }

    LaunchedEffect(rundeNull, ausgewaehltesZiel, seewegStart, truppenStart, ausgewaehlteTruppenIds) {
        if (rundeNull || planungsmodus || einheit != null) return@LaunchedEffect
        beiKartenTeilzustandAenderung(
            (seewegStart ?: truppenStart).alsEntwurfText(),
            ausgewaehltesZiel.alsEntwurfText(),
            ausgewaehlteTruppenIds,
        )
    }

    val aufwertungAusHover: (KartenEcke) -> Unit = aufwerten@ { ecke ->
        val ort = KartenOrt.Ecke(ecke)
        val ausbau = when (angezeigteKarte.belegung.eckenNachPosition[ecke]?.typ) {
            EckGebaeudeTyp.BAHNHOF -> BauteilTyp.GROSSBAHNHOF
            EckGebaeudeTyp.HAFEN -> BauteilTyp.GROSSHAFEN
            else -> return@aufwerten
        }
        if (planungsmodus || kompakteZentrale && !rundeNull && beiBauplanAusLager != null) {
            bau.oeffnen(ausbau)
            bau.tippen(ort)
            return@aufwerten
        }
        werkzeugVorHoverAufwertung = werkzeug
        werkzeug = SpielKartenWerkzeug.AUFWERTEN
        ausgewaehltesZiel = ort
    }
    val beendeHoverAufwertung: () -> Unit = {
        werkzeugVorHoverAufwertung?.let { vorher -> werkzeug = vorher }
        werkzeugVorHoverAufwertung = null
    }
    val aktionsZiel = ausgewaehltesZiel.takeIf { !planungsmodus && !rundeNull && nachtFortschritt == null && szeneAktiv && zustand.ergebnis == null }
    val aktionsPruefung = if (aktionsZiel != null) rememberKartenAktionsPruefung(
        KartenAktionsQuelle(zustand, werkzeug, aktionsZiel,
            seewegStart, seewegBearbeitungId, truppenStart, ausgewaehlteTruppenIds),
    ) else null
    val bewegungen = remember(geplanteBewegungen, aktionsPruefung) {
        val entwurf = aktionsPruefung?.lager?.getOrNull()?.let { zustand.geplanteBewegung(it) }
        if (entwurf == null) geplanteBewegungen else geplanteBewegungen + entwurf
    }
    val baukostenVorschau = remember(aktionsZiel, aktionsPruefung) {
        buildMap {
            if (aktionsZiel != null && aktionsPruefung?.bauteil != null) {
                put(aktionsZiel, aktionsPruefung.bauteil.kosten)
            }
        }
    }
    val aktionSchliesst: () -> Unit = {
        einheit = null
        ausgewaehltesZiel = null
        seewegStart = null
        seewegBearbeitungId = null
        beendeTruppenbewegung()
        beendeHoverAufwertung()
    }
    val baubestaetigung = aktionsZiel != null && zustand.spielabschnitt == Spielabschnitt.REGULAER &&
        (aktionsPruefung?.bauteil != null || aktionsPruefung == null &&
            (werkzeug.startBauteil != null || werkzeug == SpielKartenWerkzeug.AUFWERTEN))
    val bestaetigen: @Composable (Modifier) -> Unit = { bestaetigungsModifier ->
        val ziel = requireNotNull(aktionsZiel)
        KartenAktionBestaetigung(
            titel = werkzeug.beschriftung,
            ziel = ziel,
            pruefung = aktionsPruefung,
            kartenDatenAktuell = kartenDatenAktuell,
            bauAufDerKarte = baubestaetigung,
            beiAbbrechen = aktionSchliesst,
            beiBestaetigen = { ereignis ->
                beiEreignis(ereignis)
                aktionSchliesst()
                beiBauauftragBeendet()
            },
            beiFinanziertBauen = beiBauAusFinanzmitteln?.let { bauen ->
                { ereignis, fehlend ->
                    if (bauen(ereignis, fehlend)) {
                        aktionSchliesst()
                        beiBauauftragBeendet()
                    }
                }
            },
            modifier = bestaetigungsModifier,
        )
    }

    Column(
        modifier = modifier.fillMaxSize().padding(if (kompakteZentrale) 0.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!kompakteZentrale) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Spielkarte", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
                            "Runde 0 · ${aktiverSpieler.wert} platziert Startbauwerke " +
                                "(${rundeNullRestbestand.values.sum() + freieWirtschaft} verbleibend)"
                        } else {
                            "Aktiver Spieler: ${aktiverSpieler.wert}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = planungsmodus,
                        enabled = zustand.spielabschnitt == Spielabschnitt.REGULAER &&
                            vorgewaehltesBauteil == null,
                        onClick = { bau.oeffnen() },
                        label = { Text("Planen") },
                    )
                    FilterChip(
                        selected = !planungsmodus,
                        onClick = { bau.minimieren() },
                        label = { Text("Spielen") },
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val breiteAnsicht = maxWidth >= 840.dp
            var auswahlOffen by rememberSaveable(aktiverSpieler.wert) { mutableStateOf(true) }
            val startUnten = maxWidth <= maxHeight
            val startBreite = minOf(320.dp, maxWidth * .46f)
            val planRandUnten = spielrandFreiraum.calculateBottomPadding() + 8.dp
            val werkzeugleiste: @Composable (Modifier) -> Unit = { leistenModifier ->
                if (rundeNull) StartbauLeiste(
                    offen = auswahlOffen,
                    umschalten = { auswahlOffen = !auswahlOffen },
                    modifier = leistenModifier,
                    werkzeug = startWerkzeug,
                    werkzeuge = rundeNullWerkzeuge,
                    beiWerkzeug = { werkzeug = it; startbauFehler = null },
                    restbestand = rundeNullRestbestand,
                    freieWirtschaft = freieWirtschaft,
                    anzahl = startaufstellung.platzierungen.size,
                    fehlermeldung = startbauFehler ?: startaufstellungFehler,
                    bestaetigenAktiv = startaufstellungFertig && nachtFortschritt == null &&
                        szeneAktiv && startaufstellungAktiv && beiBauplanAusLager != null,
                    beiBestaetigen = {
                        if (beiBauplanAusLager?.invoke(startaufstellung.platzierungen.map { listOf(it.ereignis) }) == true) {
                            startaufstellung = Startaufstellung(zustand)
                            beiBauauftragBeendet()
                        }
                    },
                ) else SpielWerkzeugleiste(
                    modifier = leistenModifier,
                    werkzeug = werkzeug,
                    militaerAktiv = einheitenAktiv,
                    beiWerkzeug = { neu ->
                        beendeTruppenbewegung()
                        werkzeug = neu
                        beiKartenWerkzeugAusgewaehlt(neu.name, neu.startBauteil)
                        ausgewaehltesZiel = null
                        seewegStart = null
                        seewegBearbeitungId = null
                    },
                    beiRueckgaengig = beiRueckgaengig,
                    beiWiederholen = beiWiederholen,
                )
            }
            val brett: @Composable (Modifier) -> Unit = { brettModifier ->
                val epizugAktiv = zustand.zugStatus?.phase in listOf(ZugPhase.Zug, ZugPhase.Epizug)
                val berechtigungen = rememberKartenDetailBerechtigungen(angezeigteKarte.belegung,
                    aktiverSpieler, planungsmodus, epizugAktiv, ausgewaehlteTruppenIds.isNotEmpty())
                val aufwertbareEcken = berechtigungen.aufwertbareEcken
                val aenderbareSeewege = berechtigungen.aenderbareSeewege
                val beweglicheTruppen = berechtigungen.beweglicheTruppen
                val direkteAuswahlAktiv = direkteKartenAuswahlAktiv(
                    spielabschnitt = zustand.spielabschnitt,
                    kompakteZentrale = kompakteZentrale,
                    planungsmodus = planungsmodus,
                    bauteilVorgewaehlt = vorgewaehltesBauteil != null || einheit != null,
                    seewegWirdBearbeitet = seewegBearbeitungId != null,
                    truppenWerdenBewegt = ausgewaehlteTruppenIds.isNotEmpty(),
                )
                val inseln = if (planungsmodus) planungsZustand.bohrinseln else zustand.bohrinseln
                val offshoreBrett = remember(brettModell, inseln, wirtschaft?.handelswege) {
                    brettModell?.mitOffshore(wirtschaft, inseln)
                }
                Box(modifier = brettModifier) {
                    if (offshoreBrett != null) Spielbrett3D(
                        modell = offshoreBrett,
                        spielernamen = zustand.spieler.associate { it.id.wert to it.name },
                        letzterZug = aktiverSpielerIndex == zustand.spieler.lastIndex,
                        militaer = militaer.takeIf { kartenDatenAktuell },
                        geplanteBewegungen = bewegungen,
                        wirtschaft = wirtschaft.takeUnless { direkteAuswahlAktiv },
                        wirtschaftsSpieler = aktiverSpieler,
                        wirtschaftsAktionen = wirtschaftsAktionen,
                        beiWirtschaftsAktion = beiWirtschaftsAktion,
                        beiWirtschaftAktiv = { wirtschaftOffen = it },
                        spielDarstellung = true,
                        zeigeZentralbank = true,
                        zeigeAnsichtsmodi = true,
                        vorgemerkteBaukosten = baukostenVorschau,
                        beiAnleihenregisterOeffnen = beiAnleihenregisterOeffnen.takeUnless { direkteAuswahlAktiv },
                        beiBankOeffnen = if (zustand.bankUndOffshoreRegelnAktiv && !direkteAuswahlAktiv)
                            rememberBankauswahl(zustand, beiAnleihenregisterOeffnen, zustand::bankdetails) else null,
                        modifier = Modifier.fillMaxSize(),
                        betrachtungsStatus = if (nachtFlug == null) betrachtungsStatus else nachtAnsicht,
                        himmel = nachtFortschritt?.value?.let { HimmelsDarstellung.fuerNachtFortschritt(it) } ?: himmel,
                        eingabeAktiv = nachtFortschritt == null && zustand.ergebnis == null &&
                            (!rundeNull || startaufstellungAktiv),
                        szeneAktiv = szeneAktiv,
                        kameraRandUnten = if (kompakteZentrale) spielrandFreiraum.calculateBottomPadding() else 56.dp,
                        bauwerkInfoFreiraum = if (kompakteZentrale) {
                            PaddingValues(
                                start = seitenleistenFreiraum,
                                top = kopfleistenFreiraum,
                                end = 0.dp,
                                bottom = spielrandFreiraum.calculateBottomPadding() + when {
                                    planungsmodus || vorgewaehltesBauteil != null -> 56.dp
                                    else -> 0.dp
                                },
                            )
                        } else {
                            PaddingValues(bottom = 56.dp)
                        },
                        aufwertbareEcken = if (kartenDatenAktuell) aufwertbareEcken else emptySet(),
                        aenderbareSeewege = if (kartenDatenAktuell) aenderbareSeewege else emptySet(),
                        beweglicheTruppen = if (kartenDatenAktuell) beweglicheTruppen else emptySet(),
                        beiEckgebaeudeAufwerten = if (kartenDatenAktuell) aufwertungAusHover else null,
                        beiSeewegRouteAendern = route@ { id ->
                            if (!kartenDatenAktuell) return@route
                            werkzeug = SpielKartenWerkzeug.FRACHTSCHIFF
                            seewegBearbeitungId = id
                            seewegStart = null
                            ausgewaehltesZiel = null
                        },
                        beiAktivemSeeweg = { id -> if (kartenDatenAktuell) aktiverSeewegId = id },
                        beiTruppenBewegen = truppen@ { ids ->
                            if (!kartenDatenAktuell) return@truppen
                            val start = truppenBewegungsStart(angezeigteKarte.belegung.kriegseinheiten, ids, aktiverSpieler)
                                ?: return@truppen
                            werkzeugVorTruppenbewegung = werkzeug
                            werkzeug = SpielKartenWerkzeug.TRUPPE_BEWEGEN
                            truppenStart = KartenOrt.Kante(start)
                            ausgewaehlteTruppenIds = ids
                            ausgewaehltesZiel = null
                        },
                        beiBauwerkBeruehrt = if (rundeNull && startleisteOffen) {
                            { ort -> kartenDatenAktuell && startbauEntfernen(ort) }
                        } else null,
                        bauEbene = ebene,
                        beiPlanungsOrt = if (planungsmodus) { ort ->
                            if (bauAktiv) bau.tippen(ort, ebene?.ringOffen == true)
                        } else null,
                        onDreieckBeruehrt = beruehrung@ { treffer ->
                            if (!kartenDatenAktuell) return@beruehrung
                            if (rundeNull) {
                                if (!startleisteOffen) return@beruehrung
                                val werkzeug = startWerkzeug ?: return@beruehrung
                                val ziel = treffer.zuKartenOrt(werkzeug.ziel) ?: return@beruehrung
                                if (!startbauEntfernen(ziel)) startaufstellung.platziere(werkzeug, ziel).fold(
                                    onSuccess = {
                                        startaufstellung = it
                                        startbauFehler = null
                                    },
                                    onFailure = { startbauFehler = it.message ?: "Hier ist keine Startplatzierung möglich." },
                                )
                                return@beruehrung
                            }
                            if (direkteAuswahlAktiv) {
                                val ziel = treffer.zuKartenOrt(werkzeug.ziel)
                                    ?: return@beruehrung
                                if (werkzeug == SpielKartenWerkzeug.FRACHTSCHIFF) {
                                    val hafen = ziel as KartenOrt.Ecke
                                    val freieEcke = zustand.mk3 && seewegBearbeitungId == null &&
                                        zustand.karte?.belegung?.eckenNachPosition?.get(hafen.position) == null
                                    if (seewegStart == null && !freieEcke) {
                                        ausgewaehltesZiel = null
                                        seewegStart = hafen
                                    } else {
                                        ausgewaehltesZiel = hafen
                                    }
                                } else if (
                                    werkzeug == SpielKartenWerkzeug.TRUPPE_BEWEGEN &&
                                    ausgewaehlteTruppenIds.isNotEmpty()
                                ) {
                                    val kante = ziel as KartenOrt.Kante
                                    ausgewaehltesZiel = kante
                                } else {
                                    ausgewaehltesZiel = ziel
                                }
                            }
                        },
                    )
                    if (!kartenDatenAktuell) Surface(modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)) {
                        Text(vorbereitet?.takeIf { it.quelle == modellQuelle }?.fehler ?: "Spielbrett wird vorbereitet …", Modifier.padding(12.dp))
                    }
                    if (direkteAuswahlAktiv && !rundeNull && !planungsmodus && !baubestaetigung) {
                        Surface(
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = planRandUnten).padding(horizontal = 8.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        ) {
                            if (einheit != null) {
                                TextButton(onClick = aktionSchliesst) { Text("Kante wählen · Abbrechen") }
                            } else if (vorgewaehltesBauteil != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        if (werkzeug == SpielKartenWerkzeug.FRACHTSCHIFF) {
                                            if (zustand.mk3 && seewegBearbeitungId == null)
                                                "Freie Küste für einen neuen Hafen, eigenen Hafen für eine Route oder denselben Hafen zum Schiffbau wählen"
                                            else "Frachtschiff: ${if (seewegStart == null) "ersten" else "zweiten"} Hafen wählen"
                                        } else {
                                            "${werkzeug.beschriftung}: ${werkzeug.ziel.name.lowercase()} auf der Karte wählen"
                                        },
                                        modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                    TextButton(onClick = {
                                        ausgewaehltesZiel = null
                                        seewegStart = null
                                        beiBauauftragBeendet()
                                    }) {
                                        Text("Auftrag abbrechen")
                                    }
                                }
                            } else if (seewegBearbeitungId != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        "Route ändern: ${if (seewegStart == null) "ersten" else "zweiten"} Hafen wählen",
                                        modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                    TextButton(onClick = {
                                        ausgewaehltesZiel = null
                                        seewegStart = null
                                        seewegBearbeitungId = null
                                    }) {
                                        Text("Abbrechen")
                                    }
                                }
                            } else {
                                if (ausgewaehlteTruppenIds.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            "${ausgewaehlteTruppenIds.size} Truppen bewegen: " +
                                                "Zielkante wählen · günstigste Route wird berechnet",
                                            modifier = Modifier.padding(
                                                start = 10.dp,
                                                top = 6.dp,
                                                bottom = 6.dp,
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                        TextButton(onClick = beendeTruppenbewegung) {
                                            Text("Abbrechen")
                                        }
                                    }
                                } else {
                                    Text(
                                        "Tippen: ${werkzeug.ziel.name.lowercase()} wählen · " +
                                            "Ein Finger: verschieben · Zwei Finger: drehen/zoomen",
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                    if (baubestaetigung) {
                        bestaetigen(Modifier.align(Alignment.BottomCenter).padding(bottom = planRandUnten).padding(horizontal = 8.dp)
                            .widthIn(max = 420.dp).fillMaxWidth())
                    }
                }
            }
            if (kompakteZentrale) {
                // Die freie Fläche ist der 3D-Viewport. Den vom Spieler gesetzten Zoom und Fokus nie überschreiben.
                val rechts = when {
                    rundeNull && startleisteOffen && auswahlOffen && !startUnten -> startBreite + 12.dp
                    else -> 0.dp
                }
                val untenFrei = when {
                    rundeNull && startleisteOffen && auswahlOffen && startUnten -> maxHeight * .35f
                    else -> 0.dp
                }
                brett(Modifier.fillMaxSize().background(blattFarben.grund).padding(end = rechts, bottom = untenFrei))
            } else if (breiteAnsicht) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!planungsmodus) werkzeugleiste(Modifier.widthIn(max = 360.dp).fillMaxSize())
                    brett(Modifier.weight(1f).fillMaxSize())
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!planungsmodus) werkzeugleiste(Modifier.fillMaxWidth().heightIn(max = 300.dp))
                    brett(Modifier.weight(1f).fillMaxWidth())
                }
            }
            if (kompakteZentrale && rundeNull && startleisteOffen) {
                val startRand = Modifier
                    .align(if (startUnten) Alignment.BottomCenter else Alignment.TopEnd)
                    .padding(top = kopfleistenFreiraum, end = 8.dp, bottom = planRandUnten)
                Surface(
                    modifier = if (startUnten) {
                        startRand.padding(start = 8.dp).widthIn(max = 640.dp)
                            .heightIn(max = maxHeight * .45f).fillMaxWidth()
                    } else {
                        startRand.widthIn(max = startBreite).fillMaxWidth()
                    },
                    shape = MaterialTheme.shapes.large,
                    tonalElevation = 6.dp,
                ) {
                    werkzeugleiste(Modifier.padding(10.dp))
                }
            }
            val rand = Modifier.align(Alignment.BottomCenter).padding(bottom = planRandUnten, start = 8.dp, end = 8.dp)
            if (ebene != null) {
                Bauleiste(ebene, aktuell, zustand,
                    beiBeschaffung, bauhandel, beiBauplanAusLager, beiBauplanAusFinanzmitteln, rand,
                    schmal = maxWidth < 700.dp, kamera = betrachtungsStatus)
            } else if (kompakteZentrale && !rundeNull && kartenleiste == null && !wirtschaftOffen) {
                Button(onClick = { bau.oeffnen() }, modifier = rand) { Text("Bauen") }
            } else if (einheitenAktiv && einheit == null && aktionsZiel == null &&
                ausgewaehlteTruppenIds.isEmpty() && vorgewaehltesBauteil == null) {
                EinheitenAuswahl(rand) { neu ->
                    werkzeug = neu
                    einheit = neu
                }
            }
        }
    }

    if (aktionsZiel != null && !baubestaetigung) bestaetigen(Modifier)
}

@Composable
internal fun Bauvorschau(
    ort: KartenOrt,
    ereignis: SpielEreignis?,
    kosten: Map<Rohstoff, Int>,
    fehlt: Map<Rohstoff, Int>,
    vorschau: SpielZustand?,
) {
    Text(ort.anzeigeText(), style = MaterialTheme.typography.bodySmall)
    if (ereignis.istBinnenhafenbau(vorschau?.karte)) Text(BINNENHAFEN_WARNUNG, color = blattFarben.warnung)
    if (ereignis is SpielEreignis.SeewegEingerichtet) {
        Text("${ereignis.id} · (${ereignis.hafenA.x}, ${ereignis.hafenA.y}) ↔ (${ereignis.hafenB.x}, ${ereignis.hafenB.y})")
    }
    val oel = (ereignis as? SpielEreignis.OffshoreAusgefuehrt)?.aktion
    if (oel is SpielAktion.Offshore.OelauftragSetzen)
        Text("${oel.vorhandenerFrachter} · Rohöl ab dem nächsten Zug abholen")
    if (ereignis is SpielEreignis.EckGebaeudeGebaut && ereignis.typ == EckGebaeudeTyp.HAFEN) {
        Text(ereignis.seeanschluss?.let {
            "Anschluss über See · ${it.frachter} · Gegenhafen (${it.gegenhafen.x}, ${it.gegenhafen.y})"
        } ?: "Anschluss über Schiene")
    }
    if (kosten.isNotEmpty()) {
        Text("Baukosten · ${kosten.alsKostenText()}", style = MaterialTheme.typography.bodySmall)
        RohstoffKostenGrafik(kosten)
    }
    if (fehlt.isNotEmpty()) Text("Es fehlen ${fehlt.alsKostenText()}", color = blattFarben.warnung)
    if (ereignis is SpielEreignis.EckGebaeudeAufgewertet && vorschau != null) {
        AusbauErtraege(vorschau, ereignis)
    }
}

@Composable
internal fun AusbauErtraege(stand: SpielZustand, ausbau: SpielEreignis.EckGebaeudeAufgewertet) {
    val zone by androidx.compose.runtime.produceState<de.teutonstudio.zentralbank.fachlogik.beobachtung.ZonenBeobachtung?>(
        null, stand, ausbau,
    ) {
        value = null
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val wirtschaft = WirtschaftsAuswertung.fuerSpieler(stand, ausbau.spieler)
            (wirtschaft?.naechsterProzug ?: wirtschaft?.aktuell)?.zonen?.find { it.standort == ausbau.ecke }
        }
    }
    zone?.let { standort ->
        Text("Nach dem Ausbau · Standort", style = MaterialTheme.typography.titleSmall)
        standort.gebaeude.forEach { gebaeude ->
            val karte = gebaeude.alsKarte(standort)
            Text(listOfNotNull(karte.titel, karte.status).joinToString(" · "))
            if (gebaeude.minus.isNotEmpty()) {
                Text("Verbrauch", style = MaterialTheme.typography.labelSmall)
                AbrechnungsSymbole("Verbrauch", gebaeude.minus)
            }
            Text("Ertrag", style = MaterialTheme.typography.labelSmall)
            AbrechnungsSymbole("Ertrag", gebaeude.plus)
        }
    }
}

@Composable
private fun KartenAktionBestaetigung(
    titel: String,
    ziel: KartenOrt,
    pruefung: GepruefteKartenAktion?,
    kartenDatenAktuell: Boolean,
    bauAufDerKarte: Boolean,
    beiAbbrechen: () -> Unit,
    beiBestaetigen: (SpielEreignis) -> Unit,
    beiFinanziertBauen: ((SpielEreignis, Map<Rohstoff, Int>) -> Unit)?,
    modifier: Modifier,
) {
    val lagerEreignis = pruefung?.lager?.getOrNull()
    val finanziertesEreignis = pruefung?.finanziert?.getOrNull()
    val bewegung = pruefung?.bewegung
    if (bewegung != null) {
        BewegungsDialog(bewegung, if (bewegung.anzahl == 1) titel else "Truppen bewegen", "Bestätigen",
            aktiv = kartenDatenAktuell && lagerEreignis != null,
            fehler = pruefung.lager.exceptionOrNull()?.message,
            beiAbbrechen = beiAbbrechen,
            beiBestaetigen = { lagerEreignis?.let(beiBestaetigen) })
        return
    }
    val statusText: @Composable () -> Unit = {
        val hinweis = when {
            pruefung == null -> "Aktion wird geprüft …"
            lagerEreignis != null -> pruefung.hinweis
            else -> pruefung.lager.exceptionOrNull()?.message ?: "Die Aktion ist nicht erlaubt."
        }
        Text(hinweis, color = if (pruefung != null && lagerEreignis == null) {
            MaterialTheme.colorScheme.error
        } else MaterialTheme.colorScheme.onSurface)
    }
    if (bauAufDerKarte) {
        BackHandler(onBack = beiAbbrechen)
        Surface(modifier, shape = MaterialTheme.shapes.large, tonalElevation = 6.dp, shadowElevation = 4.dp) {
            Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(titel, style = MaterialTheme.typography.titleMedium)
                val ereignis = lagerEreignis ?: finanziertesEreignis
                Bauvorschau(ziel, ereignis, pruefung?.bauteil?.kosten.orEmpty(), pruefung?.fehlende.orEmpty(),
                    pruefung?.ausbau ?: pruefung?.quelle?.zustand)
                if (ereignis !is SpielEreignis.EckGebaeudeGebaut || lagerEreignis == null) statusText()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = beiAbbrechen) { Text("Abbrechen") }
                    OutlinedButton(
                        enabled = kartenDatenAktuell && lagerEreignis != null,
                        onClick = { lagerEreignis?.let(beiBestaetigen) },
                    ) { Text("Aus dem Lager bauen") }
                    Button(
                        enabled = kartenDatenAktuell && finanziertesEreignis != null && beiFinanziertBauen != null,
                        onClick = {
                            if (finanziertesEreignis != null) {
                                beiFinanziertBauen?.invoke(finanziertesEreignis, pruefung.fehlende)
                            }
                        },
                    ) { Text("Aus Finanzmitteln bauen") }
                }
            }
        }
    } else {
        SpielHinweis(
            onDismissRequest = beiAbbrechen,
            title = { Text(titel) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(ziel.anzeigeText())
                    if (lagerEreignis.istBinnenhafenbau(pruefung?.quelle?.zustand?.karte))
                        Text(BINNENHAFEN_WARNUNG, color = blattFarben.warnung)
                    statusText()
                }
            },
            dismissButton = { TextButton(onClick = beiAbbrechen) { Text("Abbrechen") } },
            confirmButton = {
                TextButton(
                    enabled = kartenDatenAktuell && lagerEreignis != null,
                    onClick = { lagerEreignis?.let(beiBestaetigen) },
                ) { Text("Bestätigen") }
            },
        )
    }
}

internal fun fehlendeBauRohstoffe(
    zustand: SpielZustand,
    bauteil: BauteilTyp,
): Map<Rohstoff, Int> = fehlendeBauRohstoffe(zustand, bauteil.kosten)

internal fun fehlendeBauRohstoffe(
    zustand: SpielZustand,
    kosten: Map<Rohstoff, Int>,
): Map<Rohstoff, Int> {
    val aktiverSpieler = zustand.spieler.firstOrNull { spieler ->
        spieler.id == zustand.aktiverSpieler
    } ?: return kosten
    return kosten.mapNotNull { (rohstoff, menge) ->
        val fehlen = menge - aktiverSpieler.rohstoffe.getOrDefault(rohstoff, 0)
        if (fehlen > 0) rohstoff to fehlen else null
    }.toMap()
}

internal fun bauRohstoffKosten(bauteile: Iterable<BauteilTyp>): Map<Rohstoff, Int> =
    summiereRohstoffKosten(bauteile.map(BauteilTyp::kosten))

internal fun summiereRohstoffKosten(
    kosten: Iterable<Map<Rohstoff, Int>>,
): Map<Rohstoff, Int> =
    kosten
        .flatMap(Map<Rohstoff, Int>::entries)
        .groupingBy { eintrag -> eintrag.key }
        .fold(0) { summe, eintrag -> summe + eintrag.value }
        .toSortedMap(compareBy(Rohstoff::ordinal))

internal fun marktpreisSumme(
    kosten: Map<Rohstoff, Int>,
    marktpreise: Map<Rohstoff, Geld>,
): Geld? {
    if (kosten.any { (rohstoff, menge) -> menge > 0 && rohstoff !in marktpreise }) return null
    return kosten.entries.fold(Geld.NULL) { summe, (rohstoff, menge) ->
        summe + (marktpreise[rohstoff] ?: Geld.NULL) * menge
    }
}

internal fun SpielZustand.mitZusaetzlichenRohstoffen(
    mengen: Map<Rohstoff, Int>,
): SpielZustand {
    if (mengen.isEmpty()) return this
    val aktiver = aktiverSpieler ?: return this
    return copy(
        spieler = spieler.map { bestand ->
            if (bestand.id != aktiver) {
                bestand
            } else {
                bestand.copy(
                    rohstoffe = (bestand.rohstoffe.keys + mengen.keys).associateWith { rohstoff ->
                        bestand.rohstoffe.getOrDefault(rohstoff, 0) + mengen.getOrDefault(rohstoff, 0)
                    }.filterValues { menge -> menge > 0 },
                )
            }
        },
    )
}

internal fun Rohstoff.bauName(): String = kartenName()

internal fun Map<Rohstoff, Int>.alsKostenText(): String = if (isEmpty()) {
    "keine"
} else {
    entries.joinToString { (rohstoff, menge) -> "$menge × ${rohstoff.bauName()}" }
}

internal fun Geld?.alsPreisText(): String = this?.zuMarkString() ?: "nicht verfügbar"

@Composable
private fun StartbauLeiste(
    offen: Boolean,
    umschalten: () -> Unit,
    modifier: Modifier,
    werkzeug: SpielKartenWerkzeug?,
    werkzeuge: List<SpielKartenWerkzeug>,
    beiWerkzeug: (SpielKartenWerkzeug) -> Unit,
    restbestand: Map<BauteilTyp, Int>,
    freieWirtschaft: Int,
    anzahl: Int,
    fehlermeldung: String?,
    bestaetigenAktiv: Boolean,
    beiBestaetigen: () -> Unit,
) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val pflichten = anzahl + restbestand.values.sum() + freieWirtschaft
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Startaufstellung", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = umschalten) { Text(if (offen) "Einklappen" else "Auswahl") }
        }
        if (pflichten > 0) LinearProgressIndicator(progress = { anzahl.toFloat() / pflichten }, modifier = Modifier.fillMaxWidth())
        Text("$anzahl platziert · ${restbestand.values.sum() + freieWirtschaft} offen",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall)
        if (!offen) return@Column
        if (freieWirtschaft > 0) Text("Freie Wirtschaftsregionen: $freieWirtschaft",
            style = MaterialTheme.typography.bodySmall)
        if (werkzeug != null) {
            werkzeuge.groupBy { it.ziel }.forEach { (ort, gruppe) ->
                Text(when (ort) {
                    KartenZielModus.ECKE -> "Standorte"
                    KartenZielModus.KANTE -> "Verbindungen"
                    else -> "Wirtschaft"
                }, style = MaterialTheme.typography.labelLarge)
                WerkzeugChips(gruppe, werkzeug, beiWerkzeug, restbestand)
            }
        }
        Text("Antippen zum Bauen. Erneut antippen zum Entfernen.",
            style = MaterialTheme.typography.bodySmall)
        fehlermeldung?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Button(onClick = beiBestaetigen, enabled = bestaetigenAktiv,
            modifier = Modifier.fillMaxWidth().testTag("startaufstellung-bestaetigen")) {
            Text("Aufstellung bestätigen")
        }
    }
}

@Composable
private fun SpielWerkzeugleiste(
    modifier: Modifier,
    werkzeug: SpielKartenWerkzeug,
    militaerAktiv: Boolean,
    beiWerkzeug: (SpielKartenWerkzeug) -> Unit,
    beiRueckgaengig: () -> Unit,
    beiWiederholen: () -> Unit,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val sichtbareWerkzeuge = if (militaerAktiv) SpielKartenWerkzeug.entries else SpielKartenWerkzeug.entries - militaerWerkzeuge
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = beiRueckgaengig) { Text("Rückgängig") }
            OutlinedButton(onClick = beiWiederholen) { Text("Wiederholen") }
        }
        Text("Ecke", style = MaterialTheme.typography.titleSmall)
        WerkzeugChips(
            werkzeuge = sichtbareWerkzeuge.filter { it.ziel == KartenZielModus.ECKE }
                .filterNot {
                    it == SpielKartenWerkzeug.HAUPTBAHNHOF ||
                        it == SpielKartenWerkzeug.AUFWERTEN
                },
            ausgewaehlt = werkzeug,
            beiWerkzeug = beiWerkzeug,
        )
        Text("Kante", style = MaterialTheme.typography.titleSmall)
        WerkzeugChips(
            werkzeuge = sichtbareWerkzeuge.filter {
                it.ziel == KartenZielModus.KANTE &&
                    it != SpielKartenWerkzeug.TRUPPE_BEWEGEN
            },
            ausgewaehlt = werkzeug,
            beiWerkzeug = beiWerkzeug,
        )
        Text("Feld", style = MaterialTheme.typography.titleSmall)
        WerkzeugChips(
            werkzeuge = sichtbareWerkzeuge.filter {
                it.ziel == KartenZielModus.FELD
            },
            ausgewaehlt = werkzeug,
            beiWerkzeug = beiWerkzeug,
        )
    }
}

@Composable
private fun WerkzeugChips(
    werkzeuge: List<SpielKartenWerkzeug>,
    ausgewaehlt: SpielKartenWerkzeug,
    beiWerkzeug: (SpielKartenWerkzeug) -> Unit,
    mengen: Map<BauteilTyp, Int> = emptyMap(),
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        werkzeuge.forEach { eintrag ->
            FilterChip(
                modifier = Modifier.heightIn(min = 48.dp),
                selected = ausgewaehlt == eintrag,
                onClick = { beiWerkzeug(eintrag) },
                leadingIcon = eintrag.startBauteil?.bauteilIconPfadOderNull()?.let { iconPfad ->
                    {
                        Image(
                            painter = painterResource(iconPfad),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                },
                label = {
                    val menge = eintrag.startBauteil?.let { mengen[it] }
                    val beschriftung = if (menge == null) {
                        eintrag.beschriftung
                    } else {
                        "${eintrag.beschriftung} · $menge"
                    }
                    Text(beschriftung)
                },
            )
        }
    }
}

internal fun SpielKartenWerkzeug.erstelleEreignis(
    zustand: SpielZustand,
    ziel: KartenOrt,
    seewegStart: KartenOrt.Ecke?,
    seewegBearbeitungId: String?,
    truppenStart: KartenOrt.Kante?,
    truppenIds: List<String>,
): SpielEreignis {
    val spieler = requireNotNull(zustand.aktiverSpieler) { "Es ist kein Spieler aktiv." }
    return when (this) {
        SpielKartenWerkzeug.HAUPTBAHNHOF -> SpielEreignis.HauptbahnhofPlatziert(
            spieler,
            (ziel as KartenOrt.Ecke).position,
        )
        SpielKartenWerkzeug.BAHNHOF -> eckGebaeude(spieler, ziel, EckGebaeudeTyp.BAHNHOF)
        SpielKartenWerkzeug.HAFEN -> {
            val ort = (ziel as KartenOrt.Ecke).position
            val gleis = zustand.karte?.belegung?.kanten.orEmpty().any {
                it.zustand == BauwerkZustand.INTAKT && (it.position.anfang == ort || it.position.ende == ort)
            }
            if (!zustand.mk3 || gleis || zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL)
                eckGebaeude(spieler, ziel, EckGebaeudeTyp.HAFEN)
            else hafenUeberSee(zustand, ort, seewegStart?.position)
        }
        SpielKartenWerkzeug.FRACHTER_BAUEN -> SpielEreignis.FrachtschiffGebaut(spieler, (ziel as KartenOrt.Ecke).position)
        SpielKartenWerkzeug.FRACHTSCHIFF -> {
            val hafenB = ziel as KartenOrt.Ecke
            if (zustand.mk3 && seewegBearbeitungId == null && seewegStart == null) {
                return hafenUeberSee(zustand, hafenB.position, null)
            }
            val hafenA = requireNotNull(seewegStart) { "Bitte zuerst den Starthafen wählen." }
            if (seewegBearbeitungId != null) {
                return SpielEreignis.SeewegRouteGeaendert(
                    spieler = spieler,
                    id = seewegBearbeitungId,
                    hafenA = hafenA.position,
                    hafenB = hafenB.position,
                )
            }
            if (zustand.mk3) {
                if (hafenA == hafenB) return SpielEreignis.FrachtschiffGebaut(spieler, hafenA.position)
                if (zustand.karte?.belegung?.eckenNachPosition?.get(hafenB.position) == null)
                    return hafenUeberSee(zustand, hafenB.position, hafenA.position)
                val frei = FlottenAuswertung.freieFrachter(zustand, spieler)
                val frachter = frei.firstOrNull { it.heimathafen == hafenA.position }
                    ?: frei.firstOrNull { it.heimathafen == hafenB.position }
                    ?: error("An einem der beiden Häfen wird ein freier Frachter benötigt.")
                return SpielEreignis.SeewegEingerichtet(frachter.id, spieler, hafenA.position, hafenB.position, FrachtRichtung.BEIDE)
            }
            val vorhandeneIds = zustand.karte?.belegung?.seewege.orEmpty().mapTo(mutableSetOf()) {
                it.id
            }
            val id = generateSequence(1) { nummer -> nummer + 1 }
                .map { nummer -> "frachtschiff-${spieler.wert}-$nummer" }
                .first { kandidat -> kandidat !in vorhandeneIds }
            SpielEreignis.SeewegEingerichtet(
                id = id,
                spieler = spieler,
                hafenA = hafenA.position,
                hafenB = hafenB.position,
                richtung = FrachtRichtung.BEIDE,
            )
        }
        SpielKartenWerkzeug.AUFWERTEN -> {
            val ecke = (ziel as KartenOrt.Ecke).position
            val bisher = requireNotNull(zustand.karte?.belegung?.eckenNachPosition?.get(ecke)) {
                "Auf der gewählten Ecke steht kein Gebäude."
            }
            val zu = when (bisher.typ) {
                EckGebaeudeTyp.BAHNHOF -> EckGebaeudeTyp.GROSSBAHNHOF
                EckGebaeudeTyp.HAFEN -> EckGebaeudeTyp.GROSSHAFEN
                else -> error("Dieses Gebäude kann nicht aufgewertet werden.")
            }
            SpielEreignis.EckGebaeudeAufgewertet(spieler, ecke, zu)
        }
        SpielKartenWerkzeug.ECKE_BELAGERN ->
            bauwerkZustand(spieler, ziel, BauwerkZustand.BELAGERT, KartenAenderungsGrund.BELAGERUNG)
        SpielKartenWerkzeug.ECKE_ZERSTOEREN,
        SpielKartenWerkzeug.KANTE_ZERSTOEREN ->
            bauwerkZustand(spieler, ziel, BauwerkZustand.ZERSTOERT, KartenAenderungsGrund.BELAGERUNG)
        SpielKartenWerkzeug.ECKE_REPARIEREN -> {
            val ecke = (ziel as KartenOrt.Ecke).position
            if (zustand.karte?.belegung?.eckenNachPosition?.get(ecke)?.zustand == BauwerkZustand.ZERSTOERT) {
                SpielEreignis.VerwaltungsruineRepariert(spieler, ecke)
            } else bauwerkZustand(spieler, ziel, BauwerkZustand.INTAKT, KartenAenderungsGrund.SPIELERAKTION)
        }
        SpielKartenWerkzeug.KANTE_REPARIEREN ->
            bauwerkZustand(spieler, ziel, BauwerkZustand.INTAKT, KartenAenderungsGrund.SPIELERAKTION)
        SpielKartenWerkzeug.ECKE_ENTFERNEN,
        SpielKartenWerkzeug.KANTE_ENTFERNEN,
        SpielKartenWerkzeug.FELD_ENTFERNEN -> SpielEreignis.KartenBelegungEntfernt(spieler, ziel, schienenerstattung = ziel is KartenOrt.Kante)
        SpielKartenWerkzeug.SCHIENE -> SpielEreignis.SchieneGebaut(
            spieler,
            (ziel as KartenOrt.Kante).position,
        )
        SpielKartenWerkzeug.PANZER_BAUEN,
        SpielKartenWerkzeug.KRIEGSSCHIFF_BAUEN -> {
            val typ = if (this == SpielKartenWerkzeug.PANZER_BAUEN) {
                KriegsEinheitTyp.PANZER
            } else {
                KriegsEinheitTyp.KRIEGSSCHIFF
            }
            val vorhandeneIds = zustand.karte?.belegung?.kriegseinheiten.orEmpty()
                .mapTo(mutableSetOf()) { einheit -> einheit.id }
            val namensTeil = typ.name.lowercase()
            val id = generateSequence(1) { nummer -> nummer + 1 }
                .map { nummer -> "$namensTeil-${spieler.wert}-$nummer" }
                .first { kandidat -> kandidat !in vorhandeneIds }
            SpielEreignis.KriegsEinheitGebaut(
                id = id,
                spieler = spieler,
                typ = typ,
                kante = (ziel as KartenOrt.Kante).position,
            )
        }
        SpielKartenWerkzeug.TRUPPE_BEWEGEN -> {
            val start = requireNotNull(truppenStart) { "Bitte zuerst eine Truppenkante wählen." }
            require(truppenIds.isNotEmpty()) {
                "Die zu bewegenden Truppen müssen im Hoverfenster gewählt werden."
            }
            val einheitenNachId = zustand.karte?.belegung?.kriegseinheitenNachId.orEmpty()
            val einheiten = truppenIds.map { id ->
                einheitenNachId[id] ?: error("Die gewählte Truppe $id wurde nicht gefunden.")
            }
            require(einheiten.all { einheit -> einheit.position == start.position }) {
                "Die gewählten Truppen stehen nicht mehr auf derselben Startkante."
            }
            require(einheiten.all { einheit -> einheit.besitzer == spieler }) {
                "Nur eigene Truppen dürfen bewegt werden."
            }
            TruppenWege.bewegung(zustand, spieler, truppenIds, (ziel as KartenOrt.Kante).position,
                nurKostenvorschau = true)
        }
        SpielKartenWerkzeug.TRUPPE_ENTFERNEN -> {
            val kante = (ziel as KartenOrt.Kante).position
            val einheit = zustand.karte?.belegung?.kriegseinheiten
                .orEmpty()
                .firstOrNull { belegung ->
                    belegung.position == kante && belegung.besitzer == spieler
                }
                ?: error("Auf der gewählten Kante steht keine eigene Truppe.")
            SpielEreignis.KriegsEinheitEntfernt(spieler = spieler, id = einheit.id)
        }
        SpielKartenWerkzeug.GESCHAEFTSBANK -> SpielEreignis.NeutraleAnlageErrichtet(
            spieler,
            (ziel as KartenOrt.Feld).position,
            FeldAnlage.Geschaeftsbank,
        )
        SpielKartenWerkzeug.VIEHHOF,
        SpielKartenWerkzeug.ANGLER,
        SpielKartenWerkzeug.METZGER,
        SpielKartenWerkzeug.ACKERBAU,
        SpielKartenWerkzeug.WINDMUEHLE,
        SpielKartenWerkzeug.BAECKER,
        SpielKartenWerkzeug.ZIEGELBRENNER,
        SpielKartenWerkzeug.LEHMINE,
        SpielKartenWerkzeug.FOERSTER,
        SpielKartenWerkzeug.SCHREINER,
        SpielKartenWerkzeug.BOHRTURM,
        SpielKartenWerkzeug.RAFFINERIE,
        SpielKartenWerkzeug.SYNTHETIK_RAFFINERIE,
        SpielKartenWerkzeug.KOHLEMINE,
        SpielKartenWerkzeug.STAHLFABRIK,
        SpielKartenWerkzeug.LAGER,
        SpielKartenWerkzeug.EISENMINE -> SpielEreignis.NeutraleAnlageErrichtet(
            spieler,
            (ziel as KartenOrt.Feld).position,
            FeldAnlage.Wirtschaftsregion(requireNotNull(startBauteil)),
        )
        SpielKartenWerkzeug.FELD_ZERSTOEREN -> SpielEreignis.FeldAnlagenZustandGeaendert(
            spieler,
            (ziel as KartenOrt.Feld).position,
            AnlagenZustand.ZERSTOERT,
            KartenAenderungsGrund.BELAGERUNG,
        )
        SpielKartenWerkzeug.FELD_REAKTIVIEREN -> SpielEreignis.FeldAnlagenZustandGeaendert(
            spieler,
            (ziel as KartenOrt.Feld).position,
            AnlagenZustand.AKTIV,
            KartenAenderungsGrund.SPIELERAKTION,
        )
    }
}

private fun hafenUeberSee(
    zustand: SpielZustand,
    ort: KartenEcke,
    starthafen: KartenEcke?,
): SpielEreignis.EckGebaeudeGebaut {
    val spieler = requireNotNull(zustand.aktiverSpieler)
    require(KartenAuswertung.istHafenstandort(requireNotNull(zustand.karte), ort)) {
        "Eine freie Küstenecke mit je zwei zusammenhängenden Land- und Wasserfeldern wählen."
    }
    val optionen = FlottenAuswertung.freieFrachter(zustand, spieler)
        .filter { starthafen == null || it.heimathafen == starthafen }
        .distinctBy { it.heimathafen }
        .map { schiff ->
            SpielEreignis.EckGebaeudeGebaut(spieler, ort, EckGebaeudeTyp.HAFEN,
                Seeanschluss(schiff.heimathafen, schiff.id))
        }
    require(optionen.isNotEmpty()) {
        if (starthafen == null) "Für den Hafenbau über See zuerst an einem eigenen Hafen einen freien Frachter bereitstellen."
        else "Am gewählten Starthafen fehlt ein freier Frachter."
    }
    if (optionen.size == 1) return optionen.single()
    // Bei direkter Küstenwahl müssen Wasserweg und Liegeplatz zum selben Heimathafen passen.
    val probe = zustand.mitZusaetzlichenRohstoffen(fehlendeBauRohstoffe(zustand, BauteilTyp.HAFEN))
    return optionen.firstOrNull { SpielRegelwerk.wendeAn(probe, it).isSuccess } ?: optionen.first()
}

private fun eckGebaeude(
    spieler: de.teutonstudio.zentralbank.fachlogik.modell.SpielerId,
    ziel: KartenOrt,
    typ: EckGebaeudeTyp,
): SpielEreignis = SpielEreignis.EckGebaeudeGebaut(
    spieler = spieler,
    ecke = (ziel as KartenOrt.Ecke).position,
    typ = typ,
)

private fun bauwerkZustand(
    spieler: de.teutonstudio.zentralbank.fachlogik.modell.SpielerId,
    ziel: KartenOrt,
    zustand: BauwerkZustand,
    grund: KartenAenderungsGrund,
): SpielEreignis = SpielEreignis.KartenBauwerkZustandGeaendert(
    spieler = spieler,
    ort = ziel,
    zustand = zustand,
    grund = grund,
)

internal fun KartenOrt.anzeigeText(): String = when (this) {
    is KartenOrt.Ecke -> "Ecke (${position.x}, ${position.y})"
    is KartenOrt.Kante ->
        "Kante (${position.anfang.x}, ${position.anfang.y}) – " +
            "(${position.ende.x}, ${position.ende.y})"
    is KartenOrt.Feld ->
        "Feld (${position.zeile}, ${position.spalte}, ${position.haelfte.name.lowercase()})"
}
