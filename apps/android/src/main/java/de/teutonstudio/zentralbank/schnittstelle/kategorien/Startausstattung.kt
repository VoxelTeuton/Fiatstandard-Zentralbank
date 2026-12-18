package de.teutonstudio.zentralbank.schnittstelle.kategorien

import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.daten.zuordnung.zuBauteilTyp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.anzeigeText
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.*
import de.teutonstudio.zentralbank.schnittstelle.eingabe.startBauteilGruppen
import de.teutonstudio.zentralbank.schnittstelle.farbe
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben

private enum class Kategorie(val titel: String) {
    GELD("Geld"), ROHSTOFFE("Rohstoffe"), GEBAEUDE("Gebäude")
}

@Composable
internal fun StartausstattungBearbeiten(entwurf: SpielanlageEntwurf) {
    var kategorie by rememberSaveable { mutableStateOf(Kategorie.GELD) }
    val werte = entwurf.ausstattungEntwurf
    val namen = if (entwurf.gastgeber == null) entwurf.aktivePlaetze.map { it.name.trim() } else emptyList()
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically) {
            Kategorie.entries.forEach { tab ->
                Gruendungswahl(selected = kategorie == tab, onClick = { kategorie = tab }, label = { Text(tab.titel) })
            }
            TextButton(onClick = { entwurf.ausstattungEntwurf = Startausstattung() }) { Text("Standardwerte") }
        }
        HorizontalDivider()
        key(kategorie) {
            when (kategorie) {
                Kategorie.GELD -> Vergleichstabelle(namen, werte.geld, geldSpalten, geld = true) {
                    entwurf.ausstattungEntwurf = werte.copy(geld = it)
                }
                Kategorie.ROHSTOFFE -> Vergleichstabelle(namen, werte.rohstoffe, rohstoffSpalten) {
                    entwurf.ausstattungEntwurf = werte.copy(rohstoffe = it)
                }
                Kategorie.GEBAEUDE -> Vergleichstabelle(namen, werte.gebaeude, gebaeudeSpalten, gebaeude = true) {
                    entwurf.ausstattungEntwurf = werte.copy(gebaeude = it)
                }
            }
        }
    }
}

private data class Spalte<T>(
    val id: String,
    val name: String,
    val icon: Int,
    val farbe: Color,
    val fest: Boolean = false,
    val lesen: (T) -> Long,
    val setzen: (T, Long) -> T,
)

private val geldSpalten = listOf(Spalte<Long>("geld", "Mark", R.drawable.katalog_mark, Color(0xFFBD8D28),
    lesen = { it }, setzen = { _, wert -> wert }))

private fun <T> mengenspalte(typ: T, id: String, name: String, icon: Int, farbe: Color, fest: Boolean = false) =
    Spalte<Map<T, Int>>(id, name.replaceFirstChar(Char::uppercase), icon, farbe, fest,
        lesen = { (it[typ] ?: 0).toLong() },
        setzen = { werte, wert -> if (wert == 0L) werte - typ else werte + (typ to wert.toInt()) })

private val rohstoffSpalten = Rohstoff.entries.map { typ ->
    mengenspalte(typ, typ.name, typ.zuRohstoffe().str, typ.rohstoffIconPfad(), typ.farbe)
}

private val gebaeudeSpalten = startBauteilGruppen.values.flatten().map { teil ->
    val typ = teil.zuBauteilTyp()
    mengenspalte(typ, typ.name, teil.anzeigeText, teil.zuPfad(), teil.farbe, typ == BauteilTyp.HAUPTBAHNHOF)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T> Vergleichstabelle(
    namen: List<String>,
    verteilung: Verteilung<T>,
    spalten: List<Spalte<T>>,
    geld: Boolean = false,
    gebaeude: Boolean = false,
    aendern: (Verteilung<T>) -> Unit,
) {
    val zeilen = if (verteilung.jeSpieler) namen else listOf("Für alle")
    val scroll = rememberScrollState()
    var zeile by rememberSaveable { mutableIntStateOf(0) }
    var spalte by rememberSaveable { mutableIntStateOf(-1) }
    // Eine einzige Tabelle. Alle Zeilen haben denselben horizontalen Ausschnitt.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val schrift = LocalDensity.current.fontScale
        val links = (maxWidth * .32f).coerceIn(84.dp, 160.dp)
        val breite = if (geld) minOf(200.dp, maxWidth - links)
            else ((maxWidth - links) / spalten.size).coerceIn(80.dp * schrift, 120.dp * schrift)
        val kopf = if (geld) "Startguthaben" else "Spieler"
        LazyColumn(Modifier.fillMaxSize().testTag("vergleichstabelle")) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp),
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    if (namen.isNotEmpty()) {
                        Gruendungswahl(!verteilung.jeSpieler, { aendern(verteilung.umschalten(false)) }, { Text("Für alle") })
                        Gruendungswahl(verteilung.jeSpieler, { aendern(verteilung.umschalten(true)) }, { Text("Je Spieler") })
                    }
                    Text(when {
                        geld -> "Betrag zum Ändern antippen."
                        breite * spalten.size > this@BoxWithConstraints.maxWidth - links + 1.dp -> "Menge antippen · Seitlich wischen für weitere Spalten"
                        else -> "Menge zum Ändern antippen."
                    },
                        Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
            stickyHeader {
                Row(Modifier.fillMaxWidth().background(blattFarben.auswahl),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(kopf, Modifier.width(links).padding(6.dp), style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.horizontalScroll(scroll)) {
                        spalten.forEach { feld ->
                            Column(Modifier.width(breite).padding(vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Image(rememberSpielIcon(feld.icon, 36.dp), null, Modifier.size(36.dp))
                                Text(feld.name, style = MaterialTheme.typography.labelSmall,
                                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            items(zeilen.size) { index ->
                val name = zeilen[index]
                Row(Modifier.fillMaxWidth().testTag("ausstattung_zeile_$index"),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.width(links).padding(6.dp), style = MaterialTheme.typography.titleSmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.horizontalScroll(scroll)) {
                        spalten.forEachIndexed { nummer, feld ->
                            val wert = feld.lesen(verteilung[index])
                            val text = if (geld) wert.alsDezimaltext() else wert.toString()
                            Box(
                                Modifier.width(breite).padding(3.dp)
                                    .background(feld.farbe.copy(alpha = if (wert == 0L) .08f else .26f), RoundedCornerShape(6.dp))
                                    .clickable(enabled = !feld.fest) { zeile = index; spalte = nummer }
                                    .heightIn(min = 48.dp)
                                    .semantics { contentDescription = "$name · ${feld.name}" }
                                    .testTag("menge_${index}_${feld.id}"),
                                contentAlignment = Alignment.Center,
                            ) { Text(text, style = MaterialTheme.typography.titleMedium) }
                        }
                    }
                }
                HorizontalDivider()
            }
            if (gebaeude) item {
                Text("Ein Hauptbahnhof ist fest vorgegeben. " +
                    if (namen.isEmpty()) "In Runde 0 sind zusätzlich fünf Wirtschaftseinheiten frei wählbar."
                    else "Ohne vorgegebene Wirtschaftsregionen sind in Runde 0 fünf Wirtschaftseinheiten frei wählbar.",
                    Modifier.padding(8.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    if (spalte in spalten.indices && zeile in zeilen.indices) {
        val feld = spalten[spalte]
        val zeilenwert = verteilung[zeile]
        MengenDialog("${feld.name} · ${zeilen[zeile]}", feld.lesen(zeilenwert), geld,
            mitCent = namen.isEmpty(), abbrechen = { spalte = -1 }) { wert ->
            aendern(verteilung.ersetzen(zeile, feld.setzen(zeilenwert, wert)))
            spalte = -1
        }
    }
}

@Composable
internal fun MengenDialog(
    titel: String,
    anfang: Long,
    geld: Boolean = false,
    mitCent: Boolean = false,
    abbrechen: () -> Unit,
    setzen: (Long) -> Unit,
) {
    fun anzeigen(wert: Long) = if (geld) wert.alsDezimaltext() else wert.toString()
    val schritt = if (geld) Geld.CENT_PRO_MARK else 1L
    val maximum = if (geld && mitCent) Long.MAX_VALUE else Int.MAX_VALUE * schritt
    var text by rememberSaveable { mutableStateOf(anzeigen(anfang)) }
    val wert = (if (geld) text.hundertstel() else text.toLongOrNull())
        ?.takeIf { it in 0..maximum && (!geld || mitCent || it % schritt == 0L) }
    SpielHinweis(
        onDismissRequest = abbrechen, title = { Text(titel) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = wert != null && wert > 0, onClick = {
                        text = anzeigen((requireNotNull(wert) - schritt).coerceAtLeast(0))
                    }, modifier = Modifier.semantics { contentDescription = "Verringern" }) { Text("−") }
                    OutlinedTextField(text, { text = it }, Modifier.weight(1f).testTag("mengenwert"),
                        label = { Text(if (geld) "Mark" else "Menge") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType =
                            if (geld && mitCent) KeyboardType.Decimal else KeyboardType.Number),
                        isError = wert == null)
                    IconButton(enabled = wert != null && wert <= maximum - schritt,
                        onClick = { text = anzeigen(requireNotNull(wert) + schritt) },
                        modifier = Modifier.semantics { contentDescription = "Erhöhen" }) { Text("+") }
                }
                if (wert == null) Text(if (geld && mitCent) "Betrag ab 0 mit bis zu zwei Nachkommastellen eingeben."
                    else "Ganze Zahl ab 0 eingeben.", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = abbrechen) { Text("Abbrechen") } },
        confirmButton = { Button(onClick = { setzen(requireNotNull(wert)) }, enabled = wert != null) { Text("OK") } },
    )
}
