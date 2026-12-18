package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.background
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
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
    is SpielAktion.KriegsurkundeBeantworten,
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

internal data class PlanZeile(
    val nummer: Int, val eintrag: PlanEintrag, val aenderung: PlanBestand?,
    val zone: KartenEcke? = null, val ohneVersorgung: Boolean = false,
) {
    val titel get() = eintrag.aktion?.let(::planAktionsText) ?: "Anleihe handeln"
    val geplant get() = eintrag.geplant && !ohneVersorgung
}

/** Erst die Folge auswerten, dann filtern, damit ausgeblendete Schritte keine Summen verfälschen. */
internal fun planZeilen(plan: PhasenPlan, verlauf: PlanVerlauf): List<PlanZeile> {
    verlauf.aktiverBereich(plan)?.let { bereich ->
        val erfasst = verlauf.bereiche.flatMap { it.schritte.keys }.toSet()
        return plan.eintraege.mapIndexedNotNull { index, e ->
            if (e.id !in bereich.schritte && e.id in erfasst) return@mapIndexedNotNull null
            val zone = bereich.zonen[e.id]
            PlanZeile(index + 1, e, bereich.schritte[e.id], zone,
                e.aktion is SpielAktion.VerarbeitungAusfuehren && zone in plan.unversorgt)
        }
    }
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

internal fun BauteilTyp.planName() = when (this) {
    BauteilTyp.GESCHAEFTSBANK -> "Geschäftsbank"
    BauteilTyp.FOERSTER -> "Förster"
    BauteilTyp.ANGLER -> "Fischer"
    BauteilTyp.WINDMUEHLE -> "Windmühle"
    BauteilTyp.BAECKER -> "Bäcker"
    BauteilTyp.GROSSHAFEN -> "Großhafen"
    BauteilTyp.GROSSBAHNHOF -> "Großbahnhof"
    BauteilTyp.LEHMINE -> "Lehmmine"
    BauteilTyp.SYNTHETIK_RAFFINERIE -> "Synthetik-Raffinerie"
    else -> name.lowercase().replaceFirstChar(Char::uppercase)
}

internal fun PlanZeile.kurzname(beleg: Handelsbeleg?, spieler: SpielerId): String {
    val ware = beleg?.leistungen()?.firstOrNull()
    if (ware != null) return "${ware.text} " + if (ware.an == spieler.wert) "von ${ware.von}" else "an ${ware.an}"
    val aktion = eintrag.aktion ?: return titel
    val typ = aktion.zuBauteilTypOderNull()
    if (typ != null && aktion !is SpielAktion.Offshore) {
        val name = typ.planName()
        return when (aktion) {
            is SpielAktion.EckGebaeudeAufwerten -> "Zum $name ausbauen"
            is SpielAktion.HauptbahnhofPlatzieren -> "$name platzieren"
            else -> "$name bauen"
        }
    }
    return titel.substringBefore(" · ").replaceFirstChar(Char::uppercase)
}

internal fun PlanVerlauf.ergebnis(plan: PhasenPlan): PlanBestand? =
    aktiverBereich(plan)?.ende ?: if (plan.eintraege.isEmpty()) anfang else nachSchritt[plan.eintraege.last().id]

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
    beiPruefen: (() -> Unit)? = null,
    beiBereichsauftrag: (Bereichsauftrag) -> Unit = {},
    wlan: Boolean = false,
) {
    val zeilen = remember(plan, verlauf) { planZeilen(plan, verlauf) }
    val gruppen = remember(zeilen) { planGruppen(zeilen) }
    val archiv = remember(belege, plan.spieler) {
        belege.filter { it.leistung.anbieter == plan.spieler || it.kaeuferOderPartner == plan.spieler }.associateBy { it.nummer }
    }
    val fehler = remember(konflikte) { konflikte.groupBy { it.eintragId } }
    var filter by rememberSaveable { mutableStateOf(PlanFilter.ALLE) }
    var status by rememberSaveable { mutableStateOf(PlanStatus.ALLES) }
    var ordnung by rememberSaveable { mutableStateOf(PlanOrdnung.FOLGE) }
    var menu by remember { mutableStateOf(false) }
    var alleWerte by rememberSaveable { mutableStateOf(false) }
    var auswahl by rememberSaveable { mutableStateOf<String?>(null) }
    var detail by rememberSaveable { mutableStateOf(false) }
    var bauplaene by rememberSaveable(plan.zugId, plan.spieler.wert) { mutableStateOf(emptyList<String>()) }
    val bereich = verlauf.aktiverBereich(plan)
    val posten = remember(zeilen, bereich, plan.unversorgt, status, filter, ordnung, bauplaene) {
        planPosten(zeilen, bereich, plan.unversorgt, status, filter, ordnung, bauplaene)
    }
    val sichtbar = remember(posten) { posten.filterIsInstance<PlanPosten.Schritt>().map { it.gruppe } }
    val markiert = auswahl?.let { id -> sichtbar.find { it.bauplanNummer == null && it.schritt(id) != null } }
        ?: sichtbar.firstOrNull { it.bauplanNummer == null }
    val gewaehlt = markiert?.schritt(auswahl) ?: markiert?.erster
    val fixkosten = ordnung == PlanOrdnung.FOLGE && filter != PlanFilter.MILITAER && bereich != null &&
        (bereich.pflichten.any { status.zeigt(it.id.ecke !in plan.unversorgt) } || status.zeigt(true) && bereich.zahlungen.isNotEmpty())
    val betriebe = remember(bereich) { bereich?.laufgrenzen.orEmpty().associate { it.feld to it.typ } }
    var aufgeklappt by rememberSaveable(plan.zugId, plan.spieler.wert, bereich?.name) { mutableStateOf(false) }
    var kostenOrt by remember(bereich) { mutableStateOf<VerwaltungsVerpflichtung?>(null) }
    var trennen by remember(plan) { mutableStateOf<String?>(null) }
    val spalten = remember(zeilen, alleWerte, bereich) {
        if (alleWerte) Rohstoff.entries else {
            val arten = betroffeneRohstoffe(zeilen).toMutableSet()
            bereich?.let { b ->
                arten += b.ertraege.keys
                b.pflichten.forEach { arten += it.bedarf.keys; arten += it.auszahlbarerErtrag.keys }
                arten += b.ende.rohstoffe.filterValues { it < 0 }.keys
            }
            Rohstoff.entries.filter { it in arten }
        }
    }
    if (bereich != null) kostenOrt?.let { FixkostenDialog(bereich, it, it.id.ecke !in plan.unversorgt) { kostenOrt = null } }
    trennen?.let { id ->
        SpielHinweis(onDismissRequest = { trennen = null }, title = { Text("Verbindung entfernen?") },
            text = { Text("Alle freien Schritte des vereinten Bereichs werden verworfen. Andere Bereiche, Fixkosten und unterzeichnete Verträge bleiben erhalten.") },
            confirmButton = { TextButton(onClick = {
                beiBereichsauftrag(Bereichsauftrag(Bereichsauftrag.Art.AUFLOESEN, schritte = setOf(id)))
                trennen = null
            }) { Text("Bereichsplan verwerfen") } },
            dismissButton = { TextButton(onClick = { trennen = null }) { Text("Abbrechen") } })
    }
    val ergebnis = verlauf.ergebnis(plan)
    var bestaetigen by remember(plan) { mutableStateOf(false) }
    val erlaubt = konflikte.isEmpty() && sperre == null
    val liste = rememberLazyListState()
    val horizontal = rememberScrollState()
    val optionen = rememberScrollState()
    val scope = rememberCoroutineScope()
    var sprung by rememberSaveable { mutableStateOf<String?>(null) }
    fun waehlen(zeile: PlanZeile) {
        if (!status.zeigt(zeile.geplant)) status = PlanStatus.ALLES
        if (filter != PlanFilter.ALLE && zeile.eintrag.kategorie() != filter) filter = PlanFilter.ALLE
        zeile.eintrag.bauplan?.id?.let { if (it !in bauplaene) bauplaene = bauplaene + it }
        auswahl = zeile.eintrag.id
        sprung = zeile.eintrag.id
    }

    BlattBereich { mass ->
        BackHandler(!mass.spalten && detail) { detail = false }
        val aktionen: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!mass.spalten && detail) SpielTaste("Zur Liste", Zeichen.Zurueck, Modifier.weight(1f)) { detail = false }
                SpielTaste("Abschluss prüfen", Zeichen.Ende, Modifier.weight(1.5f), betont = true, aktiv = erlaubt) {
                    if (beiPruefen != null) beiPruefen() else bestaetigen = true
                }
            }
        }
        val tabelle: @Composable (Modifier) -> Unit = { modifier ->
            Leseblatt(modifier) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val schrift = LocalDensity.current.fontScale
                    val klein = maxHeight < 380.dp * schrift
                    // Auf schmalen Geräten wird die Liste erst beim Rückweg wieder angelegt.
                    LaunchedEffect(sprung, klein, posten) {
                        val id = sprung ?: return@LaunchedEffect
                        val index = posten.indexOfFirst { it is PlanPosten.Schritt &&
                            it.gruppe.bauplanNummer == null && it.gruppe.schritt(id) != null }
                        if (index >= 0) liste.scrollToItem(index + (if (klein) 1 else 0) +
                            (if (fixkosten) 1 else 0) + (if (sperre != null) 1 else 0))
                        sprung = null
                    }
                    val schmal = maxWidth < 540.dp * schrift
                    val rand = if (schmal) 8.dp else 18.dp
                    val titelBreite = minOf(maxWidth * .50f, maxOf(185.dp * schrift, maxWidth - 96.dp * (spalten.size + 1) * schrift))
                    val spalte = maxOf(76.dp * schrift, minOf(110.dp * schrift, (maxWidth - titelBreite) / (spalten.size + 1)))
                    val matrix = Matrix(spalten, titelBreite, spalte, horizontal, klein)
                    Column {
                        val auswahlLeiste: @Composable RowScope.() -> Unit = {
                            PlanStatus.entries.forEach { option ->
                                FilterChip(status == option, {
                                    status = option
                                    scope.launch { liste.scrollToItem(0) }
                                }, label = { Text(option.titel) })
                            }
                            Box {
                                TextButton(onClick = { menu = true }, modifier = Modifier.testTag("plan_gruppieren")) {
                                    Text(if (ordnung == PlanOrdnung.FOLGE) "Gruppieren ▾" else "${ordnung.titel} ▾")
                                }
                                SpielAuswahlmenue(menu, { menu = false }) {
                                    PlanOrdnung.entries.forEach { option ->
                                        DropdownMenuItem(text = { Text(option.titel) }, onClick = {
                                            ordnung = option
                                            menu = false
                                            scope.launch { liste.scrollToItem(0) }
                                        })
                                    }
                                }
                            }
                        }
                        if (!klein) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = rand),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
                            content = auswahlLeiste)
                        Row(Modifier.fillMaxWidth().horizontalScroll(optionen).padding(horizontal = rand, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (klein) auswahlLeiste()
                            if (verlauf.bereiche.size > 1) verlauf.bereiche.forEach { b ->
                                FilterChip(b == bereich, {
                                    beiBereichsauftrag(Bereichsauftrag(Bereichsauftrag.Art.WAEHLEN, b.ort))
                                    auswahl = null
                                    scope.launch { liste.scrollToItem(0) }
                                }, label = { Text(b.name + if (b.ende.rohstoffe.any { it.value < 0 }) " · Fehlbestand" else "") })
                            }
                            PlanFilter.entries.forEach { option ->
                                val anzahl = remember(gruppen, option, status) { gruppen.count { status.zeigt(it.erster.geplant) &&
                                    (option == PlanFilter.ALLE || it.erster.eintrag.kategorie() == option) } }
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
                            matrix.Zeile("Zugbeginn", verlauf.anfang)
                        }
                        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).testTag("phasenplanung_liste"), state = liste) {
                            if (klein) item("start") { matrix.Kopf(); matrix.Zeile("Zugbeginn", verlauf.anfang) }
                            if (sperre != null) item("fehlbestand") {
                                Text(sperre, Modifier.padding(12.dp), color = blattFarben.warnung, fontWeight = FontWeight.Bold)
                            }
                            if (fixkosten) item("fixkosten") {
                                matrix.Fixkosten(bereich, plan.unversorgt, status, aufgeklappt,
                                    { aufgeklappt = !aufgeklappt }, { kostenOrt = it }, beiBereichsauftrag)
                            }
                            if (posten.isEmpty() && !fixkosten) item("leer") {
                                Text(when {
                                    status == PlanStatus.UNGEPLANT -> "Keine ungeplanten Schritte."
                                    zeilen.isEmpty() -> "Keine freien Aktionen geplant."
                                    else -> "Keine Schritte in dieser Kategorie."
                                },
                                    Modifier.padding(16.dp))
                            }
                            items(posten, key = { it.key }) { position ->
                                when (position) {
                                    is PlanPosten.Kopf -> Text(position.titel, Modifier.fillMaxWidth()
                                        .background(blattFarben.auswahl).padding(12.dp), style = MaterialTheme.typography.titleMedium)
                                    is PlanPosten.Standort -> matrix.Standort(position.ort, position.ort.id.ecke !in plan.unversorgt,
                                        { kostenOrt = position.ort }, beiBereichsauftrag)
                                    is PlanPosten.Zahlung -> matrix.Zahlung(position.pflicht)
                                    is PlanPosten.Schritt -> Unit
                                }
                                if (position !is PlanPosten.Schritt) return@items
                                val gruppe = position.gruppe
                                val zeile = gruppe.erster
                                val eintrag = zeile.eintrag
                                val schaltbar = plan.phase == ZugPhase.Zug && gruppe.schritte.none {
                                    it.ohneVersorgung || it.eintrag.fest || it.eintrag.einigungId != null
                                }
                                val schalter: ((Boolean) -> Unit)? = if (!schaltbar) null else { an ->
                                    beiBereichsauftrag(planAuftrag(an, schritte = gruppe.schritte.mapTo(linkedSetOf()) { it.eintrag.id }))
                                }
                                if (gruppe.bauplanNummer != null) {
                                    val id = requireNotNull(eintrag.bauplan).id
                                    val offen = id in bauplaene
                                    val warnung = gruppe.schritte.any { it.eintrag.id in fehler }
                                    matrix.Zeile(gruppe.bauplanTitel(offen), gruppe.aenderung,
                                        Modifier.testTag("plan_bauplan:$id").background(blattFarben.auswahl)
                                            .clickable(role = Role.Button, onClickLabel = if (offen) "Einklappen" else "Ausklappen") {
                                                bauplaene = bauplaene.umschalten(id)
                                            },
                                        delta = true, werteAnzeigen = !offen,
                                        geplant = gruppe.schritte.any { it.geplant }, schalten = schalter, schalterId = "bauplan:$id",
                                        hinweis = if (warnung) "Gesperrte Schritte" else
                                            "${gruppe.schritte.count { it.geplant }} von ${gruppe.schritte.size} geplant")
                                    return@items
                                }
                                val aktiv = gruppe == markiert
                                val beleg = archiv[eintrag.einigungId]
                                val betrieb = betriebe[gruppe.feld]
                                val titel = if (gruppe.feld != null)
                                    "${betrieb?.planName() ?: "Verarbeitung"} · ${durchlaeufe(gruppe.laeufe)}"
                                else zeile.kurzname(beleg, plan.spieler)
                                val farben = blattFarben
                                val linie = MaterialTheme.colorScheme.primary
                                val gesperrt = gruppe.schritte.firstOrNull { it.eintrag.id in fehler }
                                val untertitel = when {
                                    zeile.ohneVersorgung -> "Ungeplant · Standort nicht versorgt"
                                    !zeile.geplant -> "Ungeplant" + (gruppe.feld?.let { " · ${it.planOrt()}" } ?: "")
                                    plan.rueckabwicklungen.any { it.schritt == eintrag.id } -> "Gegenzeichnung ausstehend"
                                    gesperrt != null -> "Gesperrt · Details ansehen"
                                    gruppe.feld != null && gruppe.schritte.any { it.eintrag.automatisch } ->
                                        "Auto · ${gruppe.feld.planOrt()}"
                                    gruppe.feld != null -> gruppe.feld.planOrt()
                                    eintrag.id in verlauf.geschuetzt -> "Geschützte Verbindung"
                                    eintrag.fest -> listOfNotNull("Fest im Plan", eintrag.einigungId).joinToString(" · ")
                                    (eintrag.aktion as? SpielAktion.EckGebaeudeBauen)?.seeanschluss != null -> "Anschluss über See"
                                    else -> eintrag.bauHinweis() ?: eintrag.einigungId?.let { "Einigung · $it" }
                                }
                                matrix.Zeile("${zeile.nummer}. $titel", gruppe.aenderung,
                                    Modifier.testTag("plan_schritt:${eintrag.id}")
                                        .background(if (aktiv) farben.auswahl else Color.Transparent)
                                        .drawBehind { if (aktiv) drawRect(linie, size = Size(4.dp.toPx(), size.height)) }
                                        .semantics { selected = aktiv }.clickable(role = Role.Button) {
                                            auswahl = (gesperrt ?: gruppe.schritt(auswahl) ?: zeile).eintrag.id
                                            detail = true
                                        },
                                    delta = true, hinweis = untertitel,
                                    geplant = zeile.geplant, schalten = schalter, schalterId = eintrag.id,
                                    entfernen = if (eintrag.bauplan != null && !eintrag.fest && eintrag.id !in verlauf.geschuetzt)
                                        ({ entfernen(eintrag.id) }) else null,
                                    symbol = beleg?.leistungen()?.first()?.symbol ?: (betrieb ?: eintrag.aktion?.zuBauteilTypOderNull())?.bauteilIconPfadOderNull())
                            }
                        }
                        matrix.Zeile("Mit Plan", ergebnis, Modifier.background(blattFarben.auswahl), summe = true)
                        if (!klein || filter != PlanFilter.ALLE) Text(
                            when {
                                status != PlanStatus.ALLES || filter != PlanFilter.ALLE -> "Das Ergebnis umfasst alle geplanten Schritte."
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
                    if (markiert != null && gewaehlt != null) item {
                        VerarbeitungAuswahl(markiert, gewaehlt) { auswahl = it.eintrag.id }
                        PlanDetail(plan, verlauf, zeilen, gewaehlt, archiv[gewaehlt.eintrag.einigungId], bearbeiten,
                            { id -> if (id in verlauf.geschuetzt) trennen = id else entfernen(id) }, ::waehlen,
                            beiBereichsauftrag, wlan)
                    } else if (filter != PlanFilter.ALLE || status != PlanStatus.ALLES) item {
                        SpielTaste("Alle Schritte zeigen", Zeichen.Ebenen) {
                            filter = PlanFilter.ALLE; status = PlanStatus.ALLES; detail = false
                        }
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
                    if (zeilen.any { !it.eintrag.fest }) item {
                        TextButton(onClick = zuruecksetzen) { Text("Freie Schritte verwerfen", color = Elfenbein) }
                    }
                }
            }
            if (mass.spalten) Text("Erst der Abschluss bucht den gesamten Zug.", Modifier.padding(vertical = 12.dp))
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
    if (bestaetigen && erlaubt) AbschlussPruefung(plan, verlauf, { bestaetigen = false }) {
        bestaetigen = false
        schliessen()
        abschliessen()
    }
}

internal data class Matrix(val arten: List<Rohstoff>, val titelBreite: Dp, val breite: Dp, val scroll: ScrollState, val klein: Boolean) {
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
              hinweis: String? = null, symbol: Int? = null, summe: Boolean = false,
              werteAnzeigen: Boolean = true, entfernen: (() -> Unit)? = null,
              geplant: Boolean = true, schalten: ((Boolean) -> Unit)? = null, schalterId: String = "") {
        Row(modifier.fillMaxWidth().heightIn(min = if (klein) 48.dp else if (delta) 76.dp else 54.dp)
            .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val farbe = if (geplant) blattFarben.text else blattFarben.text.copy(alpha = .58f)
            Row(Modifier.width(titelBreite).padding(start = if (schalten == null) 12.dp else 0.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (schalten != null) Checkbox(geplant, schalten, Modifier.testTag("plan_schalter:$schalterId")
                    .semantics { contentDescription = "$titel einplanen" })
                if (symbol != null && titelBreite >= 266.dp) Image(rememberSpielIcon(symbol, 40.dp), null,
                    Modifier.padding(end = 8.dp).size(40.dp).alpha(if (geplant) 1f else .45f))
                Column(Modifier.weight(1f)) {
                    Text(titel, style = MaterialTheme.typography.titleMedium, color = farbe)
                    if (hinweis != null) Text(hinweis, style = MaterialTheme.typography.bodySmall, color = farbe)
                    if (entfernen != null) TextButton(onClick = entfernen, modifier = Modifier.semantics { contentDescription = "$titel entfernen" }) { Text("Entfernen") }
                }
            }
            if (werteAnzeigen) Spalten { art, name ->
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
                        !geplant -> farbe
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
