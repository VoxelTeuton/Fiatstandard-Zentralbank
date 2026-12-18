package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielAuswahlmenue
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.spielui.SpielInteraktionsKatalog
import de.teutonstudio.zentralbank.spielui.SpielVollbildDialog
import kotlinx.serialization.json.Json

internal enum class WirtschaftsModus(val titel: String) {
    REICHSWIRTSCHAFT("Reichswirtschaft"),
    ZONEN("Reichskreise"),
    GEBAEUDE("Gebäudeinfo"),
    BAHNHOF("Bahnhofsinfo"),
    HANDELSWEG("Handelsweginfo"),
    REICHSERTRAG("Reichsertragssaldo"),
}

internal data class WirtschaftsSchwebekarte(
    val ort: KartenOrt,
    val titel: String,
    val plus: Map<Rohstoff, Int>,
    val minus: Map<Rohstoff, Int>,
    val status: String? = null,
    val ertragsart: WirtschaftsVorgang? = null,
    val verbrauchsart: WirtschaftsVorgang? = null,
    val bankBestand: GeschaeftsbankBestand? = null,
    val bezugszeit: String? = null,
) {
    val hatErtrag: Boolean get() = plus.values.any { it > 0 }
    val hatVerbrauch: Boolean get() = minus.values.any { it > 0 }
}

internal enum class WirtschaftsVorgang(val titel: String) {
    OPTIONAL("Optional"),
    PFLICHT("Pflicht"),
    AUTOMATISCH("Automatisch"),
}

private val WirtschaftsgebaeudeFormen = setOf(
    SpielObjektForm.ABBAUEINHEIT, SpielObjektForm.GESCHAEFTSBANK, SpielObjektForm.HAUPTBAHNHOF,
    SpielObjektForm.BAHNHOF, SpielObjektForm.GROSSBAHNHOF, SpielObjektForm.HAFEN, SpielObjektForm.GROSSHAFEN,
)

internal fun List<BauwerkHoverZiel>.wirtschaftsGebaeudeNachOrt(): Map<KartenOrt, BauwerkHoverZiel> = buildMap {
    for (ziel in this@wirtschaftsGebaeudeNachOrt) {
        val ort = ziel.kartenOrt() ?: continue
        if (ziel.typ.form in WirtschaftsgebaeudeFormen && ziel.typ.modellAsset?.istVorkommen != true) {
            putIfAbsent(ort, ziel)
        }
    }
}

internal fun Map<KartenOrt, BauwerkHoverZiel>.wirtschaftsGebaeudeTreffer(
    strahlTreffer: BauwerkHoverZiel?,
    bodenTreffer: DreieckTreffer?,
): BauwerkHoverZiel? {
    if (strahlTreffer?.kartenOrt() in this || bodenTreffer == null) return strahlTreffer
    val ecke = bodenTreffer.zuKartenOrt(KartenZielModus.ECKE)
    val feld = bodenTreffer.zuKartenOrt(KartenZielModus.FELD)
    return this[ecke] ?: this[feld] ?: strahlTreffer
}

internal fun BauwerkHoverZiel.alsWirtschaftsModellkarte(ort: KartenOrt): WirtschaftsSchwebekarte =
    WirtschaftsSchwebekarte(ort, typ.name, emptyMap(), emptyMap(), status = when (typ.zustand) {
        ObjektDarstellungsZustand.BELAGERT -> "Belagert"
        ObjektDarstellungsZustand.ZERSTOERT -> "Zerstört"
        ObjektDarstellungsZustand.VERLASSEN -> "Verlassen"
        ObjektDarstellungsZustand.INTAKT, ObjektDarstellungsZustand.AUSGEWAEHLT -> null
    })

internal val wirtschaftsAuswahlSpeicher = mapSaver(
    save = { auswahl: WirtschaftsKartenAuswahl ->
        mapOf(
            "modus" to auswahl.modus?.name,
            "ort" to auswahl.ort?.let { Json.encodeToString(KartenOrt.serializer(), it) },
            "zone" to auswahl.zone?.let { Json.encodeToString(KartenEcke.serializer(), it) },
            "schiff" to auswahl.schiff,
            "vorschau" to auswahl.vorschau,
        )
    },
    restore = { werte ->
        WirtschaftsKartenAuswahl().apply {
            modus = (werte["modus"] as? String)?.let { WirtschaftsModus.valueOf(it) }
            ort = (werte["ort"] as? String)?.let { Json.decodeFromString(KartenOrt.serializer(), it) }
            zone = (werte["zone"] as? String)?.let { Json.decodeFromString(KartenEcke.serializer(), it) }
            schiff = werte["schiff"] as? String
            vorschau = werte["vorschau"] == true
        }
    },
)

internal class WirtschaftsKartenAuswahl {
    var modus by mutableStateOf<WirtschaftsModus?>(null)
    var ort by mutableStateOf<KartenOrt?>(null)
    var zone by mutableStateOf<KartenEcke?>(null)
    var schiff by mutableStateOf<String?>(null)
    var vorschau by mutableStateOf(false)

    fun waehle(ort: KartenOrt, inhalt: WirtschaftsBeobachtung, schiff: String? = null) {
        this.ort = ort
        this.schiff = schiff
        if (modus == WirtschaftsModus.ZONEN || modus == WirtschaftsModus.BAHNHOF) {
            zone = stand(inhalt).zonen.firstOrNull { zone ->
                ort == KartenOrt.Ecke(zone.standort) || zone.gebaeude.any { it.ort == ort }
            }?.standort
        }
    }

    fun stand(inhalt: WirtschaftsBeobachtung): WirtschaftsStand =
        if (vorschau) inhalt.naechsterProzug ?: inhalt.aktuell else inhalt.aktuell

    fun hafenwege(inhalt: WirtschaftsBeobachtung): List<WirtschaftsHandelsweg> {
        if (modus != WirtschaftsModus.HANDELSWEG || ort !is KartenOrt.Ecke || schiff != null) return emptyList()
        return inhalt.handelswege.filter { !it.schienenweg && (it.von == ort || it.nach == ort) }
    }

    fun handelsweg(inhalt: WirtschaftsBeobachtung): WirtschaftsHandelsweg? {
        if (modus != WirtschaftsModus.HANDELSWEG) return null
        val amHafen = hafenwege(inhalt)
        if (amHafen.isNotEmpty()) return amHafen.singleOrNull()
        return inhalt.handelswege.firstOrNull { it.id == schiff } ?: inhalt.handelswege.firstOrNull {
            ort == it.von || ort == it.nach || (ort as? KartenOrt.Kante)?.position in it.kanten
        }
    }

    fun weg(inhalt: WirtschaftsBeobachtung): List<KartenKante> = when (modus) {
        WirtschaftsModus.HANDELSWEG -> handelsweg(inhalt)?.kanten ?: listOfNotNull((ort as? KartenOrt.Kante)?.position)
        WirtschaftsModus.BAHNHOF -> stand(inhalt).zonen.firstOrNull { it.standort == zone }?.weg.orEmpty()
        else -> emptyList()
    }

    fun karten(
        inhalt: WirtschaftsBeobachtung,
        offeneBaufelder: List<KartenFeld>,
        reich: SpielerId? = null,
        modellkarten: Map<KartenOrt, WirtschaftsSchwebekarte> = emptyMap(),
    ): List<WirtschaftsSchwebekarte> {
        val stand = stand(inhalt)
        return when (modus) {
            WirtschaftsModus.REICHSWIRTSCHAFT -> {
                val eigeneInseln = inhalt.bohrinseln.filter { reich == null || it.besitzer == reich }
                    .mapTo(hashSetOf<KartenOrt>()) { KartenOrt.Feld(it.feld) }
                stand.gebaeudekarten(stand.inselFluesse.filter { it.ort in eigeneInseln }).values.toList()
            }
            WirtschaftsModus.ZONEN, WirtschaftsModus.BAHNHOF -> stand.zonen.map(ZonenBeobachtung::alsKarte)
            WirtschaftsModus.GEBAEUDE -> {
                val zone = stand.zonen.firstOrNull { zone -> zone.gebaeude.any { it.ort == ort } }
                val gewaehlt = zone?.gebaeude?.firstOrNull { it.ort == ort }
                    ?: stand.inselFluesse.firstOrNull { it.ort == ort }
                val modellkarte = modellkarten[ort]
                when {
                    gewaehlt != null -> listOf(gewaehlt.alsKarte(zone))
                    modellkarte != null -> listOf(modellkarte)
                    (ort as? KartenOrt.Feld)?.position in offeneBaufelder ->
                        listOf(WirtschaftsSchwebekarte(requireNotNull(ort), "Bohrinsel-Bauplatz", emptyMap(), emptyMap()))
                    else -> offeneBaufelder.map { WirtschaftsSchwebekarte(KartenOrt.Feld(it), "Bohrinsel-Bauplatz", emptyMap(), emptyMap()) }
                }
            }
            else -> emptyList()
        }.sortedByDescending { it.ort == ort }
    }
}

private fun ZonenBeobachtung.alsKarte() = WirtschaftsSchwebekarte(
    KartenOrt.Ecke(standort), typ.kartenName(), saldo.filterValues { it > 0 },
    saldo.filterValues { it < 0 }.mapValues { -it.value },
    when (zustand) {
        ZonenVerbindung.ANGESCHLOSSEN -> wennEigenversorgung()
        ZonenVerbindung.ABGETRENNT -> "Abgetrennt · ${wennEigenversorgung()}"
        ZonenVerbindung.BELAGERT -> "Belagert"
    },
)

internal fun ZonenBeobachtung.wennEigenversorgung(): String = when {
    eigenversorgung -> "Selbstversorger"
    lagerdecktFehlbedarf -> "Lager deckt Bedarf"
    zustand == ZonenVerbindung.ABGETRENNT -> versorgung.titel()
    else -> "Reichsversorgung nötig"
}

internal fun WirtschaftsStand.gebaeudekarten(
    inseln: List<GebaeudeWirtschaft> = inselFluesse,
): Map<KartenOrt, WirtschaftsSchwebekarte> = buildMap {
    zonen.forEach { zone -> zone.gebaeude.forEach { putIfAbsent(it.ort, it.alsKarte(zone)) } }
    inseln.forEach { putIfAbsent(it.ort, it.alsKarte()) }
}

private val bauteileNachName = BauteilTyp.entries.associateBy(BauteilTyp::name)

internal fun GebaeudeWirtschaft.alsKarte(zone: ZonenBeobachtung? = null): WirtschaftsSchwebekarte {
    val verarbeitung = bauteileNachName[name]?.produktionsArt == ProduktionsArt.VERARBEITUNG
    val verbrauchsart = when {
        minus.isEmpty() -> null
        verarbeitung || ort is KartenOrt.Feld -> WirtschaftsVorgang.OPTIONAL
        zone == null || zone.versorgung == ZonenVersorgung.GESPERRT -> null
        zone.versorgung == ZonenVersorgung.SELBSTVERSORGER -> WirtschaftsVorgang.AUTOMATISCH
        zone.versorgungOptional -> WirtschaftsVorgang.OPTIONAL
        else -> WirtschaftsVorgang.PFLICHT
    }
    return WirtschaftsSchwebekarte(
        ort, name.kartenName(), plus, minus,
        when (buchung) {
            WirtschaftsBuchung.GEBUCHT -> "Gebucht"
            WirtschaftsBuchung.GEPLANT -> "Geplant"
            WirtschaftsBuchung.VORSCHAU -> "Vorschau"
            WirtschaftsBuchung.MOEGLICH -> if (name == BauteilTyp.METZGER.name) "Fleisch oder Fisch" else null
            WirtschaftsBuchung.RUHT -> "Ruht"
        },
        ertragsart = when {
            plus.isEmpty() -> null
            verarbeitung -> WirtschaftsVorgang.OPTIONAL
            else -> WirtschaftsVorgang.AUTOMATISCH
        },
        verbrauchsart = verbrauchsart,
        bezugszeit = if (verarbeitung && buchung == WirtschaftsBuchung.MOEGLICH) "je Lauf" else "je Zug",
    )
}

internal fun EckGebaeudeTyp.kartenName(): String = name.kartenName()

private fun String.kartenName(): String = when (this) {
    "GROSSBAHNHOF" -> "Großbahnhof"
    "GROSSHAFEN" -> "Großhafen"
    "GESCHAEFTSBANK" -> "Geschäftsbank"
    "FOERSTER" -> "Förster"
    "ANGLER" -> "Fischer"
    "WINDMUEHLE" -> "Windmühle"
    "BAECKER" -> "Bäcker"
    "SYNTHETIK_RAFFINERIE" -> "Synthetik-Raffinerie"
    else -> if (all { it.isUpperCase() || it == '_' }) lowercase().replaceFirstChar(Char::uppercase) else this
}

internal fun ZonenVersorgung.titel(): String = when (this) {
    ZonenVersorgung.SELBSTVERSORGER -> "Selbstversorger"
    ZonenVersorgung.VERSORGT -> "Versorgt"
    ZonenVersorgung.DECKBAR -> "Versorgung möglich"
    ZonenVersorgung.UNTERVERSORGT -> "Unterversorgt"
    ZonenVersorgung.GESPERRT -> "Kein Betrieb"
}

internal fun HandelswegZustand.titel(): String = when (this) {
    HandelswegZustand.OFFEN -> "Offen"
    HandelswegZustand.BLOCKIERT -> "Blockiert"
    HandelswegZustand.OELABHOLUNG -> "Frachter holt Rohöl"
    HandelswegZustand.UNTERBROCHEN -> "Unterbrochen"
}

@Composable
internal fun WirtschaftsKartenEbene(
    inhalt: WirtschaftsBeobachtung,
    auswahl: WirtschaftsKartenAuswahl,
    freiraum: PaddingValues,
    aktionen: List<SpielAktion>,
    beiAktion: (SpielAktion) -> Unit,
    modifier: Modifier = Modifier,
    zeigeAuswahl: Boolean = true,
) {
    val richtung = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val modus = auswahl.modus
    val ort = auswahl.ort
    val stand = auswahl.stand(inhalt)
    val zone = stand.zonen.firstOrNull { it.standort == auswahl.zone }
    val route = auswahl.handelsweg(inhalt)
    val hafenwege = auswahl.hafenwege(inhalt)
    val insel = inhalt.bohrinseln.firstOrNull { KartenOrt.Feld(it.feld) == ort }
    val kontext = if (modus == null || modus == WirtschaftsModus.ZONEN ||
        auswahl.vorschau && inhalt.naechsterProzug != null) emptyList() else aktionen.filter {
        when (it) {
            is SpielAktion.Offshore -> KartenOrt.Feld(it.feld) == ort
            is SpielAktion.VerwaltungsstandortVersorgen -> zone?.standort == it.ecke || KartenOrt.Ecke(it.ecke) == ort
            is SpielAktion.VerarbeitungAusfuehren -> KartenOrt.Feld(it.feld) == ort ||
                (modus == WirtschaftsModus.BAHNHOF && zone?.gebaeude.orEmpty().any { bau -> bau.ort == KartenOrt.Feld(it.feld) })
            else -> false
        }
    }
    val inselBauGesperrt = (ort as? KartenOrt.Feld)?.position in inhalt.bohrinselBausperren
    val detail = modus == WirtschaftsModus.HANDELSWEG || kontext.isNotEmpty() ||
        modus == WirtschaftsModus.GEBAEUDE && (inselBauGesperrt || insel != null)

    if (modus == WirtschaftsModus.REICHSERTRAG) {
        SpielVollbildDialog("Reichsertragssaldo", { auswahl.modus = null }, Modifier.testTag("reichsertrag-vollbild")) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                item { AbrechnungsMengen("Saldo", stand.reichsSaldo, vorzeichen = true) }
            }
        }
    }

    SubcomposeLayout(modifier.testTag("wirtschafts-karten-ebene")) { constraints ->
        val breite = constraints.maxWidth
        val hoehe = constraints.maxHeight
        val links = maxOf(8.dp, freiraum.calculateLeftPadding(richtung), insets.calculateLeftPadding(richtung)).roundToPx()
        val rechts = maxOf(8.dp, freiraum.calculateRightPadding(richtung), insets.calculateRightPadding(richtung)).roundToPx()
        val oben = maxOf(8.dp, freiraum.calculateTopPadding(), insets.calculateTopPadding()).roundToPx()
        val unten = maxOf(8.dp, freiraum.calculateBottomPadding(), insets.calculateBottomPadding()).roundToPx()
        val nutzbar = (breite - links - rechts).coerceAtLeast(0)
        val nutzHoehe = (hoehe - oben - unten).coerceAtLeast(0)
        if (nutzbar == 0 || nutzHoehe == 0) return@SubcomposeLayout layout(breite, hoehe) {}
        val toolbar = if (zeigeAuswahl) subcompose("auswahl") { WirtschaftsAuswahlLeiste(inhalt, auswahl) }
            .single().measure(Constraints(maxWidth = nutzbar, maxHeight = nutzHoehe)) else null
        val oberkante = (oben + (toolbar?.let { it.height + 8.dp.roundToPx() } ?: 0)).coerceAtMost(hoehe - unten)
        val platzUnterToolbar = hoehe - unten - oberkante
        val breiteAnsicht = nutzbar >= 560.dp.roundToPx()
        val randBreite = if (breiteAnsicht) 260.dp.roundToPx() else nutzbar
        val randHoehe = if (breiteAnsicht) platzUnterToolbar else platzUnterToolbar * 43 / 100
        val rand = if (detail && randHoehe > 0) subcompose("details") {
            Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 6.dp, shadowElevation = 4.dp) {
                LazyColumn(Modifier.fillMaxWidth().testTag("wirtschafts-randliste"), contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (modus == WirtschaftsModus.HANDELSWEG) {
                        item {
                            val titel = if (hafenwege.size > 1) "${hafenwege.size} Frachtrouten am Hafen"
                                else route?.zustand?.titel() ?: "Handelsweg wählen"
                            Text(titel, style = MaterialTheme.typography.titleSmall)
                        }
                        if (route != null) item {
                            if (route.schienenweg) Text("Schiene · in beide Richtungen")
                            else Text("${route.von.kartenName()} → ${route.nach.kartenName()}")
                        }
                        items(hafenwege.ifEmpty { inhalt.handelswege.filterNot(WirtschaftsHandelsweg::schienenweg) },
                            key = { it.id }) { weg ->
                            TextButton(onClick = { auswahl.waehle(weg.von, inhalt, weg.id) }) {
                                Text("${weg.von.kartenName()} → ${weg.nach.kartenName()} · ${weg.zustand.titel()}")
                            }
                        }
                    }
                    if (inselBauGesperrt && modus == WirtschaftsModus.GEBAEUDE) item {
                        Text("Entferne vor dem Bau die überzähligen Ölaufträge der verbundenen Gruppen.")
                    }
                    if (insel != null && modus == WirtschaftsModus.GEBAEUDE) item {
                        Text("Insellager", style = MaterialTheme.typography.titleSmall)
                        RohstoffSymbole(mapOf(Rohstoff.ROHOEL to insel.rohoel), "Insellager")
                    }
                    items(kontext, key = { it.toString() }) { aktion ->
                        TextButton(onClick = { beiAktion(aktion) }) { Text(wirtschaftsAktionText(aktion, stand)) }
                    }
                }
            }
        }.single().measure(Constraints(minWidth = randBreite, maxWidth = randBreite, maxHeight = randHoehe)) else null
        layout(breite, hoehe) {
            toolbar?.place(breite - rechts - toolbar.width, oben)
            rand?.place(breite - rechts - rand.width, if (breiteAnsicht) oberkante else hoehe - unten - rand.height)
        }
    }
}

@Composable
private fun WirtschaftsAuswahlLeiste(inhalt: WirtschaftsBeobachtung, auswahl: WirtschaftsKartenAuswahl) {
    var offen by remember { mutableStateOf(false) }
    Box {
        FilledTonalButton(onClick = { offen = true }, modifier = Modifier.testTag("wirtschafts-modus")) {
            val titel = auswahl.modus?.titel ?: "Wirtschaft"
            Text(if (auswahl.vorschau && inhalt.naechsterProzug != null) "$titel · Vorschau" else titel,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SpielAuswahlmenue(expanded = offen, onDismissRequest = { offen = false }) {
            WirtschaftsEintraege(inhalt, auswahl) { titel, _, waehlen ->
                DropdownMenuItem(text = { Text(titel) }, onClick = { waehlen(); offen = false })
            }
        }
    }
}

@Composable
internal fun WirtschaftsEintraege(
    inhalt: WirtschaftsBeobachtung,
    auswahl: WirtschaftsKartenAuswahl,
    eintrag: @Composable (titel: String, aktiv: Boolean, waehlen: () -> Unit) -> Unit,
) {
    WirtschaftsModus.entries.forEach { modus ->
        eintrag(modus.titel, auswahl.modus == modus) {
            auswahl.modus = modus
            auswahl.zone = null
        }
    }
    if (auswahl.modus != null) {
        if (inhalt.naechsterProzug != null) {
            eintrag(if (auswahl.vorschau) "Aktueller Zug" else "Vorschau nächster Zug", false) {
                auswahl.vorschau = !auswahl.vorschau
            }
        }
        eintrag("Wirtschaft ausblenden", false) { auswahl.modus = null }
    }
}

@Composable
private fun RohstoffSymbole(mengen: Map<Rohstoff, Int>, zweck: String) {
    val positiv = mengen.filterValues { it > 0 }
    val beschreibung = positiv.entries.joinToString { "${it.value} ${it.key.kartenName()}" }
    FlowRow(
        Modifier.semantics { contentDescription = if (positiv.isEmpty()) "$zweck · keine Rohstoffe" else "$zweck · $beschreibung" },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (positiv.isEmpty()) Text("—")
        Rohstoff.entries.forEach { rohstoff ->
            val menge = positiv.getOrDefault(rohstoff, 0)
            repeat(menge / 5) { RohstoffSymbol(rohstoff, buendel = true) }
            repeat(menge % 5) { RohstoffSymbol(rohstoff, buendel = false) }
        }
    }
}

@Composable
private fun RohstoffSymbol(rohstoff: Rohstoff, buendel: Boolean) {
    Box(Modifier.size(width = if (buendel) 30.dp else 22.dp, height = 24.dp), contentAlignment = Alignment.TopCenter) {
        Image(rememberSpielIcon(rohstoff.rohstoffIconPfad(), 20.dp), null, Modifier.size(20.dp))
        if (buendel) Icon(
            androidx.compose.ui.res.painterResource(R.drawable.rohstoff_fuenfer), null,
            Modifier.align(Alignment.BottomCenter).size(width = 28.dp, height = 6.dp),
        )
    }
}

internal fun Rohstoff.kartenName(): String = zuRohstoffe().str.replaceFirstChar(Char::uppercase)

private fun KartenOrt.kartenName(): String = when (this) {
    is KartenOrt.Feld -> "Bohrinsel"
    is KartenOrt.Ecke -> "Hafen (${position.x}, ${position.y})"
    is KartenOrt.Kante -> "Handelslinie"
}

internal fun wirtschaftsAktionText(aktion: SpielAktion, stand: WirtschaftsStand): String =
    if (aktion is SpielAktion.Offshore.OelauftragSetzen) {
        val hafen = stand.zonen.firstOrNull { it.standort == aktion.hafen }?.typ?.kartenName() ?: "Hafen"
        val schiff = aktion.vorhandenerFrachter ?: "neuer Frachter"
        "Ölauftrag · $hafen (${aktion.hafen.x}, ${aktion.hafen.y}) · $schiff"
    } else SpielInteraktionsKatalog.zuordnen(aktion).beschriftung
