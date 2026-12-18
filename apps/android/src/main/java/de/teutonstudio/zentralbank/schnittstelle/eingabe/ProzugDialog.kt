package de.teutonstudio.zentralbank.schnittstelle.eingabe

import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkDialogTitel
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkAbschnitt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.heightIn
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.schnittstelle.domain.ProzugAnzeigeZustand

@Composable
fun ProzugDialog(
    zustand: ProzugAnzeigeZustand,
    onHandel: () -> Unit,
    onAussenhandel: () -> Unit,
    onAnleihe: () -> Unit,
    onVarianteAnwenden: (List<SpielAktion.ProzugVariantenSchritt>) -> Unit,
    onFehlendenRohstoffKaufen: (Rohstoff, Int) -> Unit,
) {
    val vorauswahl = zustand.varianten.indexOfFirst { it.titel == "Alles versorgen" }
        .takeIf { it >= 0 } ?: 0
    var ausgewaehlt by remember(zustand.zugId, zustand.varianten) {
        mutableStateOf(vorauswahl)
    }
    SpielHinweis(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        title = { RegelwerkDialogTitel("${zustand.spielerName} · Runde ${zustand.runde} · Prozug", RegelwerkAbschnitt.SPIELZUG) },
        text = {
            ProzugInhalt(
                zustand = zustand,
                ausgewaehlt = ausgewaehlt,
                beiAuswahl = { ausgewaehlt = it },
                onHandel = onHandel,
                onAussenhandel = onAussenhandel,
                onAnleihe = onAnleihe,
                onVarianteAnwenden = onVarianteAnwenden,
                onFehlendenRohstoffKaufen = onFehlendenRohstoffKaufen,
            )
        },
        confirmButton = {},
    )
}

@Composable
fun ProzugInhalt(
    zustand: ProzugAnzeigeZustand,
    ausgewaehlt: Int,
    beiAuswahl: (Int) -> Unit,
    onHandel: () -> Unit,
    onAussenhandel: () -> Unit,
    onAnleihe: () -> Unit,
    onVarianteAnwenden: (List<SpielAktion.ProzugVariantenSchritt>) -> Unit,
    onFehlendenRohstoffKaufen: (Rohstoff, Int) -> Unit,
) {
    val variante = zustand.varianten.getOrNull(ausgewaehlt)
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 600.dp)) {
        item(key = "stand") {
            Column {
                Text(zustand.fortschritt, fontWeight = FontWeight.Bold)
                Text("Geld: ${zustand.geld}")
                Text("Bestand: ${zustand.rohstoffbestand}")
            }
        }
        item(key = "abbau") {
            Abschnitt("Automatischer Abbau") {
                if (zustand.abbauErtraege.isEmpty()) Text("Noch keine Abbauerträge gutgeschrieben.")
            }
        }
        items(zustand.abbauErtraege, contentType = { "ertrag" }) { Text(it) }
        item(key = "varianten") {
            Abschnitt("Versorgungsvarianten") {
                if (zustand.varianten.isEmpty()) Text("Keine Variante verfügbar.")
            }
        }
        itemsIndexed(zustand.varianten, key = { index, _ -> "variante:$index" }, contentType = { _, _ -> "variante" }) { index, eintrag ->
            TextButton(onClick = { beiAuswahl(index) }) {
                Text(if (index == ausgewaehlt) "● ${eintrag.titel}" else "○ ${eintrag.titel}")
            }
        }
        item(key = "vorschau") {
            variante?.let { auswahl ->
                Column {
                    Abschnitt("Vorschau") {
                        Text("${auswahl.versorgteStandorte} von ${auswahl.gesamtStandorte} Standorten")
                        Text("Ausgaben: ${auswahl.ausgaben}")
                        Text("Einnahmen: ${auswahl.einnahmen}")
                        Text("Entfallende Erträge: ${auswahl.entgangeneErtraege}")
                        Text("Restbestand: ${auswahl.restbestand}")
                        Text("Pflichtzahlungen: ${auswahl.zahlungen}")
                        if (auswahl.fehlendeRohstoffe.isNotEmpty()) {
                            Text("Fehlende Rohstoffe", fontWeight = FontWeight.SemiBold)
                            auswahl.fehlendeRohstoffe.forEach { (rohstoff, menge) ->
                                TextButton(onClick = { onFehlendenRohstoffKaufen(rohstoff, menge) }) {
                                    Text("$menge ${rohstoff.zuRohstoffe().str} kaufen")
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "zahlungen") {
            Abschnitt("Fällige Verbindlichkeiten") {
                if (zustand.verbindlichkeiten.isEmpty()) Text("Keine fälligen Zahlungen.")
            }
        }
        items(zustand.verbindlichkeiten, key = { "zahlung:${it.id}" }, contentType = { "zahlung" }) { eintrag ->
            Column {
                Text(eintrag.text)
                Text(if (eintrag.bezahlt) "Bezahlt" else "Wird mit der Variante bezahlt")
            }
        }
        items(zustand.defizite, contentType = { "defizit" }) { Text(it, fontWeight = FontWeight.SemiBold) }
        item(key = "liquiditaet") {
            Column {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text("Liquidität beschaffen", fontWeight = FontWeight.Bold)
                TextButton(onClick = onHandel) { Text("Rohstoff / Anleihe handeln") }
                TextButton(onClick = onAussenhandel) { Text("Außenhandel") }
                TextButton(onClick = onAnleihe) { Text("Anleihe emittieren") }
            }
        }
        if (!zustand.kannAbschliessen) items(zustand.sperrgruende) { Text(it) }
        item(key = "abschluss") {
            Button(
                enabled = variante?.ausfuehrbar == true,
                onClick = { variante?.let { onVarianteAnwenden(it.schritte) } },
                modifier = Modifier.padding(top = 12.dp),
            ) { Text("Auswahl in Planung übernehmen") }
        }
    }
}

@Composable
private fun Abschnitt(
    titel: String,
    inhalt: @Composable () -> Unit,
) {
    Text(
        text = titel,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
    )
    inhalt()
}
