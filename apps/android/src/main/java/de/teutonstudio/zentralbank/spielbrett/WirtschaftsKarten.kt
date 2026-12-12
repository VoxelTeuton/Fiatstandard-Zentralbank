package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.spielui.SpielInteraktionsKatalog
import kotlin.math.roundToInt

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

    fun handelsweg(inhalt: WirtschaftsBeobachtung): WirtschaftsHandelsweg? {
        if (modus != WirtschaftsModus.HANDELSWEG) return null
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
    ): List<WirtschaftsSchwebekarte> {
        val stand = stand(inhalt)
        val station = stand.zonen.firstOrNull { it.standort == zone }
        return when (modus) {
            WirtschaftsModus.REICHSWIRTSCHAFT -> {
                val eigeneInseln = inhalt.bohrinseln.filter { reich == null || it.besitzer == reich }
                    .mapTo(hashSetOf<KartenOrt>()) { KartenOrt.Feld(it.feld) }
                stand.gebaeudekarten(stand.inselFluesse.filter { it.ort in eigeneInseln }).values.toList()
            }
            WirtschaftsModus.ZONEN -> stand.zonen.map(ZonenBeobachtung::alsKarte)
            WirtschaftsModus.BAHNHOF -> station?.let { listOf(it.alsKarte()) } ?: stand.zonen.map(ZonenBeobachtung::alsKarte)
            WirtschaftsModus.GEBAEUDE -> {
                val zone = stand.zonen.firstOrNull { zone -> zone.gebaeude.any { it.ort == ort } }
                val gewaehlt = zone?.gebaeude?.firstOrNull { it.ort == ort }
                    ?: stand.inselFluesse.firstOrNull { it.ort == ort }
                when {
                    gewaehlt != null -> listOf(gewaehlt.alsKarte(zone))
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

private fun ZonenBeobachtung.wennEigenversorgung(): String = when {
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

private fun GebaeudeWirtschaft.alsKarte(zone: ZonenBeobachtung? = null): WirtschaftsSchwebekarte {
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
            WirtschaftsBuchung.MOEGLICH -> null
            WirtschaftsBuchung.RUHT -> "Ruht"
        },
        ertragsart = when {
            plus.isEmpty() -> null
            verarbeitung -> WirtschaftsVorgang.OPTIONAL
            else -> WirtschaftsVorgang.AUTOMATISCH
        },
        verbrauchsart = verbrauchsart,
        bezugszeit = if (verarbeitung && buchung == WirtschaftsBuchung.MOEGLICH) "je Lauf" else "je Prozug",
    )
}

internal fun EckGebaeudeTyp.kartenName(): String = name.kartenName()

private fun String.kartenName(): String = when (this) {
    "GROSSBAHNHOF" -> "Großbahnhof"
    "GROSSHAFEN" -> "Großhafen"
    "GESCHAEFTSBANK" -> "Geschäftsbank"
    "FOERSTER" -> "Förster"
    "SYNTHETIK_RAFFINERIE" -> "Synthetik-Raffinerie"
    else -> if (all { it.isUpperCase() || it == '_' }) lowercase().replaceFirstChar(Char::uppercase) else this
}

private fun ZonenVersorgung.titel(): String = when (this) {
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

/** Versucht nur Positionen in Ankernähe. Die restlichen Karten gehören in dieselbe Randliste. */
internal fun schwebekartenPosition(
    anker: Offset,
    groesse: IntSize,
    rahmen: Rect,
    belegt: List<Rect>,
    abstand: Float,
    weiterePositionen: Boolean = false,
): Rect? {
    if (!rahmen.contains(anker) || groesse.width > rahmen.width || groesse.height > rahmen.height) return null
    val x = anker.x - groesse.width / 2f
    val y = anker.y - groesse.height - abstand
    val versatz = groesse.width * 0.55f + abstand
    val naechstePositionen = listOf(
        Offset(x, y), Offset(x - versatz, y), Offset(x + versatz, y), Offset(x, anker.y + abstand),
    )
    val kandidaten = if (!weiterePositionen) naechstePositionen else naechstePositionen + listOf(
        Offset(x, y - groesse.height - abstand),
        Offset(x - versatz, anker.y + abstand), Offset(x + versatz, anker.y + abstand),
        Offset(x - groesse.width - abstand, y), Offset(x + groesse.width + abstand, y),
    )
    return kandidaten.asSequence().map { punkt ->
        val links = punkt.x.coerceIn(rahmen.left, rahmen.right - groesse.width)
        val oben = punkt.y.coerceIn(rahmen.top, rahmen.bottom - groesse.height)
        Rect(links, oben, links + groesse.width, oben + groesse.height)
    }.firstOrNull { kandidat -> belegt.none { it.inflate(abstand).overlaps(kandidat) } }
}

@Composable
internal fun WirtschaftsKartenEbene(
    inhalt: WirtschaftsBeobachtung,
    auswahl: WirtschaftsKartenAuswahl,
    schwebekarten: List<WirtschaftsSchwebekarte>,
    positionen: State<Map<KartenOrt, Offset>>,
    freiraum: PaddingValues,
    aktionen: List<SpielAktion>,
    beiAktion: (SpielAktion) -> Unit,
    modifier: Modifier = Modifier,
    zeigeAuswahl: Boolean = true,
    beiAnleihenregisterOeffnen: (() -> Unit)? = null,
) {
    val richtung = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val modus = auswahl.modus
    val ort = auswahl.ort
    val stand = auswahl.stand(inhalt)
    val zone = stand.zonen.firstOrNull { it.standort == auswahl.zone }
    val route = auswahl.handelsweg(inhalt)
    val zonendetail = zone != null && modus in setOf(WirtschaftsModus.ZONEN, WirtschaftsModus.BAHNHOF)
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
    val detail = (inselBauGesperrt && modus == WirtschaftsModus.GEBAEUDE) || modus == WirtschaftsModus.REICHSERTRAG || modus == WirtschaftsModus.HANDELSWEG ||
        zonendetail || (insel != null && modus == WirtschaftsModus.GEBAEUDE) || kontext.isNotEmpty()
    val randListenZustand = rememberLazyListState()
    LaunchedEffect(zonendetail, zone?.standort) {
        if (zonendetail) randListenZustand.scrollToItem(0)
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
        val rahmen = Rect(links.toFloat(), oberkante.toFloat(), (breite - rechts).toFloat(), (hoehe - unten).toFloat())
        val anker = positionen.value
        val reichsuebersicht = modus == WirtschaftsModus.REICHSWIRTSCHAFT
        val gemessen = schwebekarten.filter { karte -> anker[karte.ort]?.let(rahmen::contains) == true }
            .associateWith { karte ->
                val kompakt = reichsuebersicht && karte.bankBestand == null
                val kartenBreite = minOf(nutzbar, (if (kompakt) 144.dp else 176.dp).roundToPx())
                subcompose(karte.ort) {
                    Wirtschaftskarte(karte, beiAnleihenregisterOeffnen) { auswahl.waehle(karte.ort, inhalt) }
                }.single().measure(Constraints.fixedWidth(kartenBreite).copy(maxHeight = Constraints.Infinity))
            }
        fun platziere(flaeche: Rect): Map<WirtschaftsSchwebekarte, Rect> {
            val belegt = mutableListOf<Rect>()
            return buildMap {
                gemessen.forEach { (karte, element) ->
                    val position = schwebekartenPosition(anker.getValue(karte.ort), IntSize(element.width, element.height),
                        flaeche, belegt, 6.dp.toPx(), weiterePositionen = reichsuebersicht)
                    if (position != null) {
                        put(karte, position)
                        belegt.add(position)
                    }
                }
            }
        }
        val erste = platziere(rahmen)
        val brauchtRand = detail || erste.size < schwebekarten.size
        val breiteAnsicht = nutzbar >= 560.dp.roundToPx()
        val randBreite = if (breiteAnsicht) 260.dp.roundToPx() else nutzbar
        val randHoehe = if (breiteAnsicht) rahmen.height.roundToInt() else (rahmen.height * 0.43f).roundToInt()
        val flaeche = when {
            !brauchtRand -> rahmen
            breiteAnsicht -> rahmen.copy(right = rahmen.right - randBreite - 8.dp.toPx())
            else -> rahmen.copy(bottom = (rahmen.bottom - randHoehe - 8.dp.toPx()).coerceAtLeast(rahmen.top))
        }
        val platziert = if (brauchtRand) platziere(flaeche) else erste
        val rand = if (brauchtRand && randHoehe > 0) subcompose("details") {
            Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 6.dp, shadowElevation = 4.dp) {
                LazyColumn(Modifier.fillMaxWidth().testTag("wirtschafts-randliste"), state = randListenZustand, contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (modus == WirtschaftsModus.REICHSERTRAG) item {
                        WirtschaftsKartenpaar(WirtschaftsSchwebekarte(
                            KartenOrt.Ecke(KartenEcke(0, 0)), "Reichsertragssaldo",
                            stand.reichsSaldo.filterValues { it > 0 },
                            stand.reichsSaldo.filterValues { it < 0 }.mapValues { -it.value },
                        ))
                    }
                    if (zonendetail) item { ZonenDetail(requireNotNull(zone), auswahl) }
                    if (modus == WirtschaftsModus.BAHNHOF && zone != null) {
                        items(zone.gebaeude.filter { it.ort is KartenOrt.Feld }, key = { "station:${it.ort}" }) { bau ->
                            TextButton(onClick = {
                                auswahl.modus = WirtschaftsModus.GEBAEUDE
                                auswahl.waehle(bau.ort, inhalt)
                            }) { Text(bau.name.kartenName()) }
                        }
                    }
                    if (modus == WirtschaftsModus.HANDELSWEG) {
                        item { Text(route?.zustand?.titel() ?: "Handelsweg wählen", style = MaterialTheme.typography.titleSmall) }
                        if (route != null) item {
                            if (route.schienenweg) Text("Schiene · in beide Richtungen")
                            else Text("${route.von.kartenName()} → ${route.nach.kartenName()}")
                        }
                        items(inhalt.handelswege.filterNot(WirtschaftsHandelsweg::schienenweg), key = { it.id }) { weg ->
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
                    items(schwebekarten.filterNot(platziert::containsKey), key = { it.ort.toString() }) { karte ->
                        Wirtschaftskarte(karte, beiAnleihenregisterOeffnen) { auswahl.waehle(karte.ort, inhalt) }
                    }
                }
            }
        }.single().measure(Constraints(minWidth = randBreite, maxWidth = randBreite, maxHeight = randHoehe)) else null
        layout(breite, hoehe) {
            toolbar?.place(breite - rechts - toolbar.width, oben)
            platziert.forEach { (karte, position) ->
                gemessen.getValue(karte).place(position.left.roundToInt(), position.top.roundToInt())
            }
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
        DropdownMenu(expanded = offen, onDismissRequest = { offen = false }) {
            WirtschaftsMenueEintraege(inhalt, auswahl) { offen = false }
        }
    }
}

@Composable
internal fun WirtschaftsMenueEintraege(
    inhalt: WirtschaftsBeobachtung,
    auswahl: WirtschaftsKartenAuswahl,
    beiAuswahl: () -> Unit,
) {
    WirtschaftsModus.entries.forEach { modus ->
        DropdownMenuItem(text = { Text(modus.titel) }, onClick = {
            auswahl.modus = modus
            auswahl.zone = null
            beiAuswahl()
        })
    }
    if (inhalt.naechsterProzug != null && auswahl.modus != null) {
        HorizontalDivider()
        DropdownMenuItem(text = { Text(if (auswahl.vorschau) "Aktueller Zug" else "Vorschau nächster Prozug") },
            onClick = { auswahl.vorschau = !auswahl.vorschau; beiAuswahl() })
    }
    if (auswahl.modus != null) DropdownMenuItem(text = { Text("Wirtschaft ausblenden") }, onClick = {
        auswahl.modus = null
        beiAuswahl()
    })
}

@Composable
private fun ZonenDetail(zone: ZonenBeobachtung, auswahl: WirtschaftsKartenAuswahl) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(zone.typ.kartenName(), style = MaterialTheme.typography.titleSmall)
        Text(zone.grund ?: zone.versorgung.titel())
        if (zone.grund != null && zone.zustand != ZonenVerbindung.BELAGERT) Text(zone.versorgung.titel())
        Text(zone.wennEigenversorgung())
        if (zone.laufenderFehlbedarf.isNotEmpty()) RohstoffSymbole(zone.laufenderFehlbedarf, "Laufender Fehlbedarf")
        if (zone.lager.isNotEmpty()) RohstoffSymbole(zone.lager, "Zonenlager")
        if (zone.fehlend.isNotEmpty()) RohstoffSymbole(zone.fehlend, "Fehlende Rohstoffe")
        if (zone.gebaeude.none { it.plus.isNotEmpty() }) Text("Keine Produktion")
        zone.belagerer?.let { Text("Führender Belagerer · ${it.wert}") }
        if (zone.belagerer != null) RohstoffSymbole(zone.gespeicherterErtrag, "Gesammelter Ertrag")
        if (auswahl.modus == WirtschaftsModus.ZONEN) {
            TextButton(onClick = { auswahl.zone = null; auswahl.ort = null }) { Text("Alle Zonen") }
        }
    }
}

@Composable
private fun Wirtschaftskarte(karte: WirtschaftsSchwebekarte, beiAnleihenregisterOeffnen: (() -> Unit)?, beiAuswahl: () -> Unit) {
    val bestand = karte.bankBestand
    if (bestand != null) BankAnleihenKarte(bestand, beiAnleihenregisterOeffnen)
    else WirtschaftsKartenpaar(karte, beiAuswahl)
}

@Composable
internal fun WirtschaftsKartenpaar(karte: WirtschaftsSchwebekarte, beiAuswahl: (() -> Unit)? = null) {
    val klick = if (beiAuswahl == null) Modifier else Modifier.clickable(onClick = beiAuswahl)
    Column(Modifier.fillMaxWidth().then(klick).testTag("wirtschafts-kartenpaar"),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (karte.hatErtrag || karte.hatVerbrauch) {
            karte.bezugszeit?.let { Text(it.replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.labelSmall) }
        }
        if (karte.hatErtrag) {
            WirtschaftsRohstoffKarte("+", "Ertrag", karte.plus, Color(0xFF18A34A), karte.ertragsart, karte.titel, karte.status)
        }
        if (karte.hatVerbrauch) {
            WirtschaftsRohstoffKarte("−", "Verbrauch", karte.minus, Color(0xFFDE3535), karte.verbrauchsart,
                karte.titel.takeUnless { karte.hatErtrag }, karte.status.takeUnless { karte.hatErtrag })
        }
        if (karte.bezugszeit != null && karte.hatErtrag.xor(karte.hatVerbrauch)) {
            Text(if (karte.hatErtrag) "Verbrauch —" else "Ertrag —",
                style = MaterialTheme.typography.labelSmall)
        }
        if (!karte.hatErtrag && !karte.hatVerbrauch) {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small) {
                Column(Modifier.padding(7.dp)) {
                    Text(karte.titel, style = MaterialTheme.typography.labelMedium)
                    karte.status?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                    if (karte.bezugszeit != null) Text("Verbrauch — · Ertrag —", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun WirtschaftsRohstoffKarte(
    vorzeichen: String,
    zweck: String,
    mengen: Map<Rohstoff, Int>,
    rahmen: Color,
    vorgang: WirtschaftsVorgang?,
    titel: String? = null,
    status: String? = null,
) {
    Surface(Modifier.fillMaxWidth().testTag("wirtschaftsfluss:$zweck"), shape = MaterialTheme.shapes.small,
        border = BorderStroke(2.dp, rahmen), color = lerp(MaterialTheme.colorScheme.surface, rahmen, 0.18f),
        contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.padding(horizontal = 7.dp, vertical = 3.dp)) {
            titel?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
            status?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text("$vorzeichen $zweck", style = MaterialTheme.typography.labelLarge)
                vorgang?.let {
                    Text(it.titel, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            RohstoffSymbole(mengen, zweck)
        }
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

private fun Rohstoff.kartenName(): String = when (this) {
    Rohstoff.ROHOEL -> "Rohöl"
    Rohstoff.SCHWEROEL -> "Schweröl"
    else -> name.kartenName()
}

private fun KartenOrt.kartenName(): String = when (this) {
    is KartenOrt.Feld -> "Bohrinsel"
    is KartenOrt.Ecke -> "Hafen (${position.x}, ${position.y})"
    is KartenOrt.Kante -> "Handelslinie"
}

private fun wirtschaftsAktionText(aktion: SpielAktion, stand: WirtschaftsStand): String =
    if (aktion is SpielAktion.Offshore.OelauftragSetzen) {
        val hafen = stand.zonen.firstOrNull { it.standort == aktion.hafen }?.typ?.kartenName() ?: "Hafen"
        val schiff = aktion.vorhandenerFrachter ?: "neuer Frachter"
        "Ölauftrag · $hafen (${aktion.hafen.x}, ${aktion.hafen.y}) · $schiff"
    } else SpielInteraktionsKatalog.zuordnen(aktion).beschriftung
