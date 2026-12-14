package de.teutonstudio.zentralbank.spielui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.schnittstelle.theme.*

internal data class VertragsLeistung(
    val von: String, val an: String, val geld: Geld, val waren: Map<Rohstoff, Int>,
) {
    val text get() = leistung(geld, waren)
    val symbol get() = waren.keys.firstOrNull()?.rohstoffIconPfad() ?: R.drawable.katalog_mark

    // Ein Stückpreis ist nur bei einem einzelnen Gut und centgenauer Teilung eindeutig.
    fun stueckpreis(zahlung: VertragsLeistung): Geld? {
        val menge = waren.values.singleOrNull()?.takeIf { it > 0 } ?: return null
        if (!geld.istNull() || zahlung.waren.isNotEmpty() || zahlung.geld <= Geld.NULL) return null
        return zahlung.geld.geteiltDurch(menge).takeIf { it * menge == zahlung.geld }
    }
}

internal fun Handelsbeleg.leistungen(): List<VertragsLeistung> {
    val a = leistung.anbieter.wert
    val b = kaeuferOderPartner.wert
    return listOf(
        VertragsLeistung(a, b, leistung.angebotenerGeldbetrag, leistung.angeboteneRohstoffe),
        VertragsLeistung(b, a, leistung.geforderterGeldbetrag, leistung.geforderteRohstoffe),
    ).sortedBy { it.waren.isEmpty() }
}

@Composable
internal fun UrkundenPapier(inhalt: @Composable ColumnScope.() -> Unit) {
    val farben = blattFarben
    Surface(color = farben.urkunde, contentColor = farben.text, shadowElevation = 6.dp) {
        Column(Modifier.fillMaxWidth().padding(7.dp).border(1.dp, farben.messing).padding(3.dp)
            .border(.75.dp, farben.messing).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            content = inhalt)
    }
}

@Composable
internal fun VertragsBlatt(
    titel: String,
    kontext: String,
    leistungen: List<VertragsLeistung>,
    freigaben: @Composable ColumnScope.() -> Unit = {},
) {
    val ware = leistungen.first()
    val zahlung = leistungen.last()
    val kauf = ware.waren.isNotEmpty() && ware.geld.istNull() && zahlung.waren.isEmpty()
    val preis = ware.stueckpreis(zahlung)
    UrkundenPapier {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val breit = maxWidth >= 500.dp * LocalDensity.current.fontScale
            Column(Modifier.padding(horizontal = if (breit) 16.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(if (breit) 16.dp else 10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(titel, style = MaterialTheme.typography.labelLarge)
                    Text(kontext, style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    HorizontalDivider(Modifier.weight(1f), color = blattFarben.messing)
                    Text(if (kauf) "KAUFVERTRAG" else "HANDELSVERTRAG", letterSpacing = 2.sp,
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                    HorizontalDivider(Modifier.weight(1f), color = blattFarben.messing)
                }
                Text(if (kauf) "${ware.text} für ${ware.an}" else "${ware.von} und ${ware.an}",
                    Modifier.fillMaxWidth().semantics { heading() }, textAlign = TextAlign.Center,
                    style = if (breit) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall)
                leistungen.forEachIndexed { index, teil ->
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth().heightIn(min = if (breit) 68.dp else 52.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val groesse = if (breit) 60.dp else 42.dp
                        Image(rememberSpielIcon(teil.symbol, groesse), null, Modifier.size(groesse))
                        val hinweis = if (index == 0) preis?.let { "${it.zuMarkString()} je Einheit" }
                            else if (kauf) "Gesamtpreis" else null
                        Column(Modifier.weight(1f)) {
                            Text(teil.text, style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = if (breit) 22.sp else 18.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
                            Text("${teil.von} → ${teil.an}")
                            if (!breit && hinweis != null) Text(hinweis, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (breit && hinweis != null) Text(hinweis, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                HorizontalDivider()
                freigaben()
            }
        }
    }
}

@Composable
internal fun Urkunde(beleg: Handelsbeleg) {
    val a = beleg.leistung
    val status = when (a.status) {
        HandelsAngebotStatus.ANGENOMMEN -> "Bestätigt"
        HandelsAngebotStatus.ABGELEHNT -> "Abgelehnt"
        HandelsAngebotStatus.ABGELAUFEN -> "Abgelaufen"
        HandelsAngebotStatus.OFFEN -> "Offen"
        HandelsAngebotStatus.ZURUECKGEZOGEN -> "Zurückgezogen"
    }
    VertragsBlatt("Urkunde ${beleg.nummer}", "Runde ${beleg.runde} · ${beleg.phase}", beleg.leistungen()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val spalten = maxWidth >= 470.dp * LocalDensity.current.fontScale
            FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(a.anbieter.wert to a.kuerzel, beleg.kaeuferOderPartner.wert to beleg.gegenzeichnung).forEach { (name, wert) ->
                    Column(if (spalten) Modifier.weight(1f) else Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val bild = remember(wert) { stiftZeichnung(wert) }
                        if (bild != null) Tintenbild(bild)
                        else Text(if (wert.isBlank()) "Ohne Kürzel" else "Kürzel · $wert", style = MaterialTheme.typography.titleLarge)
                        HorizontalDivider(color = blattFarben.messing)
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(name, fontWeight = FontWeight.Bold)
                            Text(status, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        if (a.status == HandelsAngebotStatus.ANGENOMMEN) {
            Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)
                .border(1.dp, blattFarben.messing).padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Symbol(Zeichen.Ende)
                Text("Beide haben zugestimmt", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun UrkundenArchiv(belege: List<Handelsbeleg>, schliessen: () -> Unit) {
    var nummer by rememberSaveable { mutableStateOf<String?>(null) }
    var offen by rememberSaveable { mutableStateOf(false) }
    val liste = rememberLazyListState()
    val beleg = belege.find { it.nummer == nummer } ?: belege.lastOrNull()
    SpielVollbildDialog("Handelsurkunden", schliessen, darstellung = Darstellung.DOKUMENT, kontext = "Handel · Archiv") {
        BlattBereich { mass ->
            if (beleg == null) {
                Text("Für dich liegen noch keine Handelsurkunden vor.", Modifier.padding(16.dp))
                return@BlattBereich
            }
            BackHandler(!mass.spalten && offen) { offen = false }
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(mass.rand)) {
                if (mass.spalten || !offen) LazyColumn(
                    if (mass.spalten) Modifier.width(mass.seite) else Modifier.fillMaxWidth(),
                    state = liste, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(belege.asReversed(), key = { it.nummer }) { eintrag ->
                        val aktiv = eintrag == beleg
                        Surface(color = if (aktiv) blattFarben.auswahl else blattFarben.kopf,
                            contentColor = if (aktiv) blattFarben.text else Elfenbein, shape = MaterialTheme.shapes.small) {
                            Row(Modifier.fillMaxWidth().selectable(aktiv) { nummer = eintrag.nummer; offen = true }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Symbol(if (aktiv) Zeichen.Ende else Zeichen.Blatt)
                                Column {
                                    Text("${eintrag.nummer} · Runde ${eintrag.runde}", style = MaterialTheme.typography.titleMedium)
                                    Text("${eintrag.leistung.anbieter.wert} · ${eintrag.kaeuferOderPartner.wert}")
                                }
                            }
                        }
                    }
                }
                if (mass.spalten || offen) key(beleg.nummer) {
                    Column(Modifier.weight(1f)) {
                        if (!mass.spalten) SpielTaste("Zum Archiv", Zeichen.Zurueck) { offen = false }
                        Column(Modifier.verticalScroll(rememberScrollState())) { Urkunde(beleg) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ArchivTaste(belege: List<Handelsbeleg>) {
    var offen by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { offen = true }) { Text("Handelsurkunden (${belege.size})") }
    if (offen) UrkundenArchiv(belege) { offen = false }
}
