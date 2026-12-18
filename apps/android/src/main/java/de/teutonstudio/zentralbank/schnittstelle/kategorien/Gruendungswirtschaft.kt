package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rohstoffIconPfad
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben

@Composable
internal fun WirtschaftBearbeiten(entwurf: SpielanlageEntwurf) {
    var zentralbank by rememberSaveable { mutableStateOf(false) }
    val werte = entwurf.wirtschaftEntwurf
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically) {
            Gruendungswahl(!zentralbank, { zentralbank = false }, { Text("Inflationswarenkorb") })
            Gruendungswahl(zentralbank, { zentralbank = true }, { Text("Zentralbank") })
            TextButton(onClick = { entwurf.wirtschaftEntwurf = Gruendungswirtschaft() }) { Text("Standardwerte") }
        }
        HorizontalDivider()
        werte.fehler?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 6.dp))
        }
        if (zentralbank) {
            Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Zinsfeld("Leitzinssatz", werte.leitzins) { entwurf.wirtschaftEntwurf = werte.copy(leitzins = it) }
                Zinsfeld("Inflationsziel", werte.ziel) { entwurf.wirtschaftEntwurf = werte.copy(ziel = it) }
                OutlinedTextField(werte.inflationsRunden, { entwurf.wirtschaftEntwurf = werte.copy(inflationsRunden = it) },
                    Modifier.fillMaxWidth().testTag("inflationsrunden"), singleLine = true,
                    label = { Text("Runden für den Inflationsdurchschnitt") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Text("Die Zentralbank gewichtet jede prozentuale Preisänderung mit der Menge im Warenkorb. " +
                    "Zu Beginn zählen alle bereits vergleichbaren Runden.",
                    style = MaterialTheme.typography.bodyMedium)
                Zinsfeld("Normale Abweichung", werte.normal) { entwurf.wirtschaftEntwurf = werte.copy(normal = it) }
                Zinsfeld("Starke Abweichung", werte.stark) { entwurf.wirtschaftEntwurf = werte.copy(stark = it) }
                if (entwurf.gastgeber != null) {
                    Zinsfeld("Leitzinsschritt", werte.schritt) { entwurf.wirtschaftEntwurf = werte.copy(schritt = it) }
                    OutlinedTextField(werte.stufen, { entwurf.wirtschaftEntwurf = werte.copy(stufen = it) },
                        Modifier.fillMaxWidth(), label = { Text("Eigene Zinsstufen (optional)") },
                        supportingText = { Text("Ersetzen die Standardschwellen und den Zinsschritt. Beispiel 0,5/1 2/2") })
                }
            }
        } else {
            var auswahl by rememberSaveable { mutableStateOf<Rohstoff?>(null) }
            Text("Dieser Warenkorb bestimmt die Preisinflation für alle Spieler.",
                Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
            LazyVerticalGrid(GridCells.Adaptive(218.dp * LocalDensity.current.fontScale),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Rohstoff.entries, key = { it.name }) { typ ->
                    val menge = werte.warenkorb[typ] ?: 0
                    Surface(onClick = { auswahl = typ },
                        color = if (menge == 0) MaterialTheme.colorScheme.surface else blattFarben.auswahl,
                        shape = MaterialTheme.shapes.small, modifier = Modifier.testTag("warenkorb_${typ.name}")) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Image(rememberSpielIcon(typ.rohstoffIconPfad(), 36.dp), null, Modifier.size(36.dp))
                            Text(typ.zuRohstoffe().str.replaceFirstChar(Char::uppercase), Modifier.weight(1f))
                            Text(menge.toString(), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
            auswahl?.let { typ ->
                MengenDialog(typ.zuRohstoffe().str.replaceFirstChar(Char::uppercase),
                    (werte.warenkorb[typ] ?: 0).toLong(), abbrechen = { auswahl = null }) { menge ->
                    entwurf.wirtschaftEntwurf = werte.copy(warenkorb = werte.warenkorb + (typ to menge.toInt()))
                    auswahl = null
                }
            }
        }
    }
}

@Composable
private fun Zinsfeld(titel: String, wert: String, aendern: (String) -> Unit) {
    OutlinedTextField(wert, aendern, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(titel) }, suffix = { Text("%") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}
