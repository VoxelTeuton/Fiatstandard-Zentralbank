package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*

internal enum class PlanFilter(val titel: String, val zeichen: Zeichen) {
    ALLE("Alle", Zeichen.Pruefen),
    WIRTSCHAFT("Wirtschaftlich", Zeichen.Finanzen),
    MILITAER("Militärisch", Zeichen.Schild),
}

internal fun PlanEintrag.kategorie() = when (aktion) {
    is SpielAktion.KriegsEinheitBauen, is SpielAktion.KriegsEinheitEinsetzen,
    is SpielAktion.KriegsEinheitBewegen, is SpielAktion.KriegsEinheitenBewegen,
    is SpielAktion.KriegErklaeren, is SpielAktion.KriegsAllianzBeitreten,
    is SpielAktion.KriegKapitulieren, is SpielAktion.FriedensvertragAnnehmen,
    is SpielAktion.UnabhaengigenFriedenSchliessen, is SpielAktion.Offshore.BohrinselUeberfallen,
    is SpielAktion.LagerAktion.Pluendern -> PlanFilter.MILITAER
    else -> PlanFilter.WIRTSCHAFT
}

internal fun PlanBestand.differenz(vorher: PlanBestand) = PlanBestand(
    geld - vorher.geld,
    Rohstoff.entries.associateWith { rohstoffe.getOrDefault(it, 0) - vorher.rohstoffe.getOrDefault(it, 0) }
        .filterValues { it != 0 },
)

internal data class PlanZeile(val nummer: Int, val eintrag: PlanEintrag, val aenderung: PlanBestand?) {
    val titel get() = eintrag.aktion?.let(::planAktionsText) ?: "Anleihe handeln"
}

/** Erst die Folge auswerten, dann filtern, damit ausgeblendete Schritte keine Summen verfälschen. */
internal fun planZeilen(plan: PhasenPlan, verlauf: PlanVerlauf): List<PlanZeile> {
    var vorher: PlanBestand? = verlauf.anfang
    return plan.eintraege.mapIndexed { index, eintrag ->
        val nachher = verlauf.nachSchritt[eintrag.id]
        val delta = vorher?.let { nachher?.differenz(it) }
        vorher = nachher
        PlanZeile(index + 1, eintrag, delta)
    }
}

internal fun betroffeneRohstoffe(zeilen: List<PlanZeile>) =
    Rohstoff.entries.filter { art -> zeilen.any { it.aenderung?.rohstoffe?.containsKey(art) == true } }

internal fun PlanZeile.kurzname(beleg: Handelsbeleg?, spieler: SpielerId): String {
    val ware = beleg?.leistungen()?.firstOrNull()
    if (ware != null) return "${ware.text} " + if (ware.an == spieler.wert) "von ${ware.von}" else "an ${ware.an}"
    val aktion = eintrag.aktion ?: return titel
    val typ = aktion.zuBauteilTypOderNull()
    if (typ != null && aktion !is SpielAktion.Offshore) {
        val name = when (typ) {
            BauteilTyp.GESCHAEFTSBANK -> "Geschäftsbank"
            BauteilTyp.FOERSTER -> "Förster"
            BauteilTyp.ANGLER -> "Fischer"
            BauteilTyp.GROSSHAFEN -> "Großhafen"
            BauteilTyp.GROSSBAHNHOF -> "Großbahnhof"
            BauteilTyp.LEHMINE -> "Lehmmine"
            BauteilTyp.SYNTHETIK_RAFFINERIE -> "Synthetik-Raffinerie"
            else -> typ.name.lowercase().replaceFirstChar(Char::uppercase)
        }
        return when (aktion) {
            is SpielAktion.EckGebaeudeAufwerten -> "Zum $name ausbauen"
            is SpielAktion.HauptbahnhofPlatzieren -> "$name platzieren"
            else -> "$name bauen"
        }
    }
    return titel.substringBefore(" · ").replaceFirstChar(Char::uppercase)
}

internal fun PlanVerlauf.ergebnis(plan: PhasenPlan): PlanBestand? =
    if (plan.eintraege.isEmpty()) anfang else nachSchritt[plan.eintraege.last().id]

@Composable
internal fun PlanTabelle(
    plan: PhasenPlan,
    verlauf: PlanVerlauf,
    belege: List<Handelsbeleg>,
    konflikte: List<PlanKonflikt>,
    sperre: String?,
    bearbeiten: (String) -> Unit,
    entfernen: (String) -> Unit,
    zuruecksetzen: () -> Unit,
    abschliessen: () -> Unit,
    schliessen: () -> Unit,
    angebote: (@Composable () -> Unit)? = null,
) {
    val zeilen = remember(plan, verlauf) { planZeilen(plan, verlauf) }
    val archiv = remember(belege, plan.spieler) {
        belege.filter { it.leistung.anbieter == plan.spieler || it.kaeuferOderPartner == plan.spieler }.associateBy { it.nummer }
    }
    val fehler = remember(konflikte) { konflikte.groupBy { it.eintragId } }
    var filter by rememberSaveable { mutableStateOf(PlanFilter.ALLE) }
    var alleWerte by rememberSaveable { mutableStateOf(false) }
    var auswahl by rememberSaveable { mutableStateOf<String?>(null) }
    var detail by rememberSaveable { mutableStateOf(false) }
    val sichtbar = remember(zeilen, filter) { zeilen.filter { filter == PlanFilter.ALLE || it.eintrag.kategorie() == filter } }
    val gewaehlt = sichtbar.find { it.eintrag.id == auswahl } ?: sichtbar.firstOrNull()
    val spalten = remember(zeilen, alleWerte) { if (alleWerte) Rohstoff.entries else betroffeneRohstoffe(zeilen) }
    val ergebnis = verlauf.ergebnis(plan)
    var bestaetigen by remember(plan) { mutableStateOf(false) }
    val erlaubt = konflikte.isEmpty() && sperre == null
    val liste = rememberLazyListState()
    val horizontal = rememberScrollState()
    val optionen = rememberScrollState()
    val scope = rememberCoroutineScope()
    var sprung by rememberSaveable { mutableStateOf<String?>(null) }
    fun waehlen(zeile: PlanZeile) {
        if (zeile !in sichtbar) filter = PlanFilter.ALLE
        auswahl = zeile.eintrag.id
        sprung = zeile.eintrag.id
    }

    BlattBereich { mass ->
        BackHandler(!mass.spalten && detail) { detail = false }
        val aktionen: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!mass.spalten && detail) SpielTaste("Zur Liste", Zeichen.Zurueck, Modifier.weight(1f)) { detail = false }
                SpielTaste("Abschluss prüfen", Zeichen.Ende, Modifier.weight(1.5f), betont = true, aktiv = erlaubt) {
                    bestaetigen = true
                }
            }
        }
        val tabelle: @Composable (Modifier) -> Unit = { modifier ->
            Leseblatt(modifier) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val schrift = LocalDensity.current.fontScale
                    val klein = maxHeight < 380.dp * schrift
                    // Auf schmalen Geräten wird die Liste erst beim Rückweg wieder angelegt.
                    LaunchedEffect(sprung, klein, sichtbar) {
                        val id = sprung ?: return@LaunchedEffect
                        val index = sichtbar.indexOfFirst { it.eintrag.id == id }
                        if (index >= 0) liste.scrollToItem(index + if (klein) 1 else 0)
                        sprung = null
                    }
                    val schmal = maxWidth < 540.dp * schrift
                    val rand = if (schmal) 8.dp else 18.dp
                    val titelBreite = minOf(maxWidth * .50f, maxOf(185.dp * schrift, maxWidth - 96.dp * (spalten.size + 1) * schrift))
                    val spalte = maxOf(76.dp * schrift, minOf(110.dp * schrift, (maxWidth - titelBreite) / (spalten.size + 1)))
                    val matrix = Matrix(spalten, titelBreite, spalte, horizontal, klein)
                    Column {
                        if (!klein) Text("${plan.phase} planen", Modifier.padding(start = rand, top = 14.dp),
                            style = if (schmal) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium)
                        Row(Modifier.fillMaxWidth().horizontalScroll(optionen).padding(horizontal = rand, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PlanFilter.entries.forEach { option ->
                                val anzahl = remember(zeilen, option) { zeilen.count { option == PlanFilter.ALLE || it.eintrag.kategorie() == option } }
                                FilterChip(filter == option, {
                                    filter = option
                                    scope.launch { liste.scrollToItem(0) }
                                }, modifier = Modifier.heightIn(min = 48.dp), label = { Text("${option.titel} · $anzahl") },
                                    leadingIcon = { Symbol(if (filter == option) Zeichen.Ende else option.zeichen, 18.dp) })
                            }
                            TextButton(onClick = {
                                alleWerte = !alleWerte
                                scope.launch { horizontal.scrollTo(0) }
                            }) { Text(if (alleWerte) "Nur Änderungen" else "Alle Werte") }
                        }
                        if (!klein) {
                            matrix.Kopf()
                            matrix.Zeile("Phasenbeginn", verlauf.anfang)
                        }
                        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).testTag("phasenplanung_liste"), state = liste) {
                            if (klein) item("start") { matrix.Kopf(); matrix.Zeile("Phasenbeginn", verlauf.anfang) }
                            if (sichtbar.isEmpty()) item("leer") {
                                Text(if (zeilen.isEmpty()) "Noch keine Aktionen geplant." else "Keine Schritte in dieser Kategorie.",
                                    Modifier.padding(16.dp))
                            }
                            items(sichtbar, key = { "schritt:${it.eintrag.id}" }) { zeile ->
                                val eintrag = zeile.eintrag
                                val aktiv = zeile == gewaehlt
                                val beleg = archiv[eintrag.einigungId]
                                val farben = blattFarben
                                val linie = MaterialTheme.colorScheme.primary
                                val untertitel = when {
                                    eintrag.id in fehler -> "Gesperrt · Details ansehen"
                                    eintrag.fest -> listOfNotNull("Fest im Plan", eintrag.einigungId).joinToString(" · ")
                                    (eintrag.aktion as? SpielAktion.EckGebaeudeBauen)?.seeanschluss != null -> "Anschluss über See"
                                    else -> eintrag.einigungId?.let { "Einigung · $it" }
                                }
                                matrix.Zeile("${zeile.nummer}. ${zeile.kurzname(beleg, plan.spieler)}", zeile.aenderung,
                                    Modifier.testTag("plan_schritt:${eintrag.id}")
                                        .background(if (aktiv) farben.auswahl else Color.Transparent)
                                        .drawBehind { if (aktiv) drawRect(linie, size = Size(4.dp.toPx(), size.height)) }
                                        .semantics { selected = aktiv }.clickable(role = Role.Button) {
                                            auswahl = eintrag.id
                                            detail = true
                                        },
                                    delta = true, hinweis = untertitel,
                                    symbol = beleg?.leistungen()?.first()?.symbol ?: eintrag.aktion?.zuBauteilTypOderNull()?.bauteilIconPfadOderNull())
                            }
                        }
                        matrix.Zeile("Mit Plan", ergebnis, Modifier.background(blattFarben.auswahl), summe = true)
                        if (!klein || filter != PlanFilter.ALLE) Text(
                            when {
                                filter != PlanFilter.ALLE -> "Anfang und Ergebnis umfassen alle Schritte."
                                !erlaubt -> "Der Abschluss ist gesperrt."
                                zeilen.any { it.aenderung == null } -> "Für einzelne Schritte fehlen Zwischenstände."
                                zeilen.any { it.eintrag.fest } -> "Unterzeichnete Verträge bleiben fest im Plan."
                                else -> "Alle Änderungen sind eine Vorschau."
                            }, Modifier.padding(horizontal = rand, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        val details: @Composable ColumnScope.() -> Unit = {
            val eintrag = gewaehlt?.eintrag
            key(eintrag?.id) {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (gewaehlt != null) item {
                        PlanDetail(plan, verlauf, zeilen, gewaehlt, archiv[gewaehlt.eintrag.einigungId], bearbeiten, entfernen, ::waehlen)
                    } else if (filter != PlanFilter.ALLE) item {
                        SpielTaste("Alle Schritte zeigen", Zeichen.Ebenen) { filter = PlanFilter.ALLE; detail = false }
                    }
                    sperre?.let {
                        item { Text(it, color = Gold) }
                        if (angebote != null) item { angebote() }
                    }
                    items(konflikte.sortedBy { it.eintragId != eintrag?.id }) { konflikt ->
                        val ursache = zeilen.find { it.eintrag.id == konflikt.eintragId }
                        Leseblatt(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                KonfliktHinweis(konflikt)
                                if (ursache != null && ursache != gewaehlt) TextButton(onClick = { waehlen(ursache) }) {
                                    Text("Zu Schritt ${ursache.nummer}")
                                }
                            }
                        }
                    }
                    if (plan.eintraege.any { !it.fest }) item {
                        TextButton(onClick = zuruecksetzen) { Text("Freie Schritte verwerfen", color = Elfenbein) }
                    }
                }
            }
            if (mass.spalten) Text("Erst der Abschluss bucht die gesamte Phase.", Modifier.padding(vertical = 12.dp))
        }
        if (mass.spalten) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(mass.rand)) {
                tabelle(Modifier.weight(1f))
                Column(Modifier.fillMaxHeight().width(mass.seite)) { details(); aktionen() }
            }
        } else Column(Modifier.fillMaxSize()) {
            if (detail) details() else {
                Box(Modifier.weight(1f)) { tabelle(Modifier.fillMaxWidth()) }
                if (!erlaubt || gewaehlt != null) SpielTaste(if (erlaubt) "Schrittdetails" else "Sperre ansehen",
                    Zeichen.Blatt, Modifier.fillMaxWidth()) { detail = true }
            }
            aktionen()
        }
    }
    if (bestaetigen && erlaubt) AbschlussPruefung(plan, ergebnis, { bestaetigen = false }) {
        bestaetigen = false
        schliessen()
        abschliessen()
    }
}

private data class Matrix(val arten: List<Rohstoff>, val titelBreite: Dp, val breite: Dp, val scroll: ScrollState, val klein: Boolean) {
    @Composable
    private fun Spalten(inhalt: @Composable (Rohstoff?, String) -> Unit) {
        Row(Modifier.horizontalScroll(scroll)) {
            inhalt(null, "Mark")
            arten.forEach { inhalt(it, it.zuRohstoffe().str.replaceFirstChar(Char::uppercase)) }
        }
    }

    @Composable
    fun Kopf() {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Planschritt", Modifier.width(titelBreite).padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
            Spalten { art, name ->
                Column(Modifier.width(breite).padding(end = 10.dp), horizontalAlignment = Alignment.End) {
                    if (!klein) {
                        if (art == null) MarkSymbol() else Image(rememberSpielIcon(art.rohstoffIconPfad(), 32.dp), null, Modifier.size(32.dp))
                    }
                    Text(name, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        HorizontalDivider()
    }

    @Composable
    fun Zeile(titel: String, werte: PlanBestand?, modifier: Modifier = Modifier, delta: Boolean = false,
              hinweis: String? = null, symbol: Int? = null, summe: Boolean = false) {
        Row(modifier.fillMaxWidth().heightIn(min = if (klein) 48.dp else if (delta) 76.dp else 54.dp)
            .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.width(titelBreite).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (symbol != null && titelBreite >= 240.dp) Image(rememberSpielIcon(symbol, 44.dp), null, Modifier.size(44.dp))
                Column {
                    Text(titel, style = MaterialTheme.typography.titleMedium)
                    if (hinweis != null) Text(hinweis, style = MaterialTheme.typography.bodySmall)
                }
            }
            Spalten { art, name ->
                val zahl = if (art == null) werte?.geld?.kurz() else werte?.rohstoffe?.getOrDefault(art, 0)?.toString()
                val wert = when {
                    zahl == null -> "…"
                    delta && zahl == "0" -> "–"
                    delta && !zahl.startsWith("-") -> "+$zahl"
                    else -> zahl
                }
                val gesprochen = when {
                    zahl == null -> "nicht verfügbar"
                    wert == "–" -> "unverändert"
                    wert.startsWith("+") -> "plus $zahl"
                    wert.startsWith("-") -> "minus ${wert.drop(1)}"
                    else -> wert
                }
                Text(wert, Modifier.width(breite).padding(end = 12.dp).semantics { contentDescription = "$name, $gesprochen" },
                    textAlign = TextAlign.End, fontWeight = if (summe) FontWeight.Bold else FontWeight.Medium,
                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"), color = when {
                        wert.startsWith("-") -> blattFarben.warnung
                        wert.startsWith("+") -> MaterialTheme.colorScheme.primary
                        else -> blattFarben.text
                    })
            }
        }
        if (!summe) HorizontalDivider()
    }
}

internal fun Geld.kurz() = zuMarkString().removeSuffix(" ℳ").removeSuffix(",00")
