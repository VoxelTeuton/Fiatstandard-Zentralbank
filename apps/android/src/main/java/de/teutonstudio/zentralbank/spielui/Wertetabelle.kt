package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt

/** Nutzt dieselbe Sichtbarkeit wie die Legende und liest nur die sichtbaren Zeitpunkte aus. */
@Composable
internal fun Wertetabelle(
    titel: String,
    anzahl: Int,
    reihen: List<String>,
    zeitpunkt: (Int) -> String = { "Runde $it" },
    wert: (Int, Int) -> String?,
) {
    var offen by rememberSaveable(titel) { mutableStateOf(false) }
    TextButton(onClick = { offen = true }, enabled = anzahl > 0 && reihen.isNotEmpty()) {
        Text(if (reihen.size == 1) "Wertetabelle · 1 Reihe" else "Wertetabelle · ${reihen.size} Reihen")
    }
    if (!offen) return
    SpielVollbildDialog(titel, { offen = false }, darstellung = Darstellung.TABELLE, rueckweg = "Zum Diagramm") {
        BlattBereich {
            Leseblatt(Modifier.align(Alignment.TopCenter).widthIn(max = 780.dp).fillMaxWidth()) {
                LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                    items(anzahl) { abstand ->
                        val index = anzahl - abstand - 1
                        Text(zeitpunkt(index), Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.titleLarge)
                        reihen.forEachIndexed { spalte, name ->
                            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 6.dp)) {
                                Text(name, Modifier.weight(1f))
                                Text(wert(index, spalte) ?: "Keine Angabe", Modifier.weight(1f), textAlign = TextAlign.End,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"))
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
