package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.OffenesWaffenstillstandsangebot
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId

@Composable
internal fun WaffenstillstandsAnzeige(
    offene: List<OffenesWaffenstillstandsangebot>,
    namen: Map<SpielerId, String>,
    darfHandeln: (SpielerId, SpielAktion) -> Boolean,
    beiEntscheidung: (SpielerId, SpielAktion) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (offene.isEmpty()) return
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, tonalElevation = 6.dp) {
        Column(
            Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("Diplomatie · ${offene.size} offen", style = MaterialTheme.typography.labelLarge)
            Text("Zugende wartet auf Waffenstillstandsangebote", style = MaterialTheme.typography.titleSmall)
            offene.sortedWith(compareBy({ namen[it.an] ?: it.an.wert }, { namen[it.von] ?: it.von.wert })).forEach { angebot ->
                androidx.compose.material3.HorizontalDivider()
                Text("${namen[angebot.von] ?: angebot.von.wert} an ${namen[angebot.an] ?: angebot.an.wert}")
                Text("Antwort von ${namen[angebot.an] ?: angebot.an.wert} ausstehend", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val aktionen = listOf(
                        Triple(angebot.an, angebot.annehmen(), "Annehmen"),
                        Triple(angebot.an, angebot.ablehnen(), "Ablehnen"),
                        Triple(angebot.von, angebot.zurueckziehen(), "Zurückziehen"),
                    )
                    aktionen.forEach { (spieler, aktion, titel) ->
                        if (darfHandeln(spieler, aktion)) {
                            TextButton(onClick = { beiEntscheidung(spieler, aktion) }) { Text(titel) }
                        }
                    }
                }
            }
        }
    }
}
