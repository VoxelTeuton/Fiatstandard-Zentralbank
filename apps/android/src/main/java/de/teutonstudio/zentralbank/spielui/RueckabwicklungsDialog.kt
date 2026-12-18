package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*

@Composable
internal fun Rueckabwicklung(
    plan: PhasenPlan, entwurf: Rueckabwicklungsvertrag, wlan: Boolean, senden: (Bereichsauftrag) -> Unit,
) {
    val offen = plan.rueckabwicklungen.firstOrNull { it.schritt == entwurf.schritt }
    var lesen by rememberSaveable(entwurf.schritt) { mutableStateOf(false) }
    if (offen == null) {
        SpielTaste("Rückabwicklungsvertrag", Zeichen.Blatt) { lesen = true }
    } else {
        Text("Rückabwicklung · Die Unterschrift von ${offen.gegenpartei?.wert} fehlt.")
        if (!wlan) SpielTaste("Gerät zur Gegenzeichnung übergeben", Zeichen.Spieler) { lesen = true }
        TextButton(onClick = { senden(Bereichsauftrag(Bereichsauftrag.Art.ABBRECHEN,
            schritte = setOf(entwurf.schritt))) }) { Text("Anfrage zurückziehen", color = Gold) }
    }
    if (lesen) RueckabwicklungsDialog(offen ?: entwurf, senden) { lesen = false }
}

@Composable
internal fun RueckabwicklungsDialog(
    vertrag: Rueckabwicklungsvertrag, senden: (Bereichsauftrag) -> Unit, schliessen: () -> Unit,
) {
    val zweite = vertrag.unterschrift.isNotEmpty()
    val name = vertrag.antragsteller.wert
    val partner = vertrag.gegenpartei?.wert ?: AnleiheUnterschriften.BANK
    var zeichen by rememberSaveable(vertrag.schritt, zweite) { mutableStateOf("") }
    fun antwort(art: Bereichsauftrag.Art) {
        schliessen()
        senden(Bereichsauftrag(art, schritte = setOf(vertrag.schritt), unterschrift = zeichen.trim()))
    }
    SpielVollbildDialog("Rückabwicklungsvertrag", schliessen, mitNavigation = false, mitBestand = false,
        darstellung = Darstellung.DOKUMENT, rueckweg = "Zurück") {
        DokumentBereich({
            UrkundenPapier {
                Text("Rückabwicklungsvertrag", style = MaterialTheme.typography.headlineSmall)
                Text(vertrag.gegenstand, style = MaterialTheme.typography.titleMedium)
                Text("Wir heben diesen Vertrag gemeinsam auf. Die vereinbarten Leistungen entfallen in diesem Zug.")
                VertragsUnterschriften(name, partner, if (zweite) 1 else 0, zeichen,
                    erstesZeichen = vertrag.unterschrift) { zeichen = it }
            }
        }) {
            Text("Unterschrift · ${if (zweite) partner else name}", style = MaterialTheme.typography.headlineSmall)
            Text("Erst beide Unterschriften entfernen den Vertrag aus dem Zugplan.")
            if (vertrag.partner == KontoId.Bank) Text("Die Geschäftsbank zeichnet automatisch gegen.")
            SpielTaste(if (zweite) "Gegenzeichnen und aufheben" else "Rückabwicklung unterzeichnen", Zeichen.Ende,
                Modifier.fillMaxWidth(), betont = true, aktiv = Unterschrift.gueltig(zeichen)) {
                antwort(if (zweite) Bereichsauftrag.Art.GEGENZEICHNEN else Bereichsauftrag.Art.RUECKABWICKLUNG)
            }
            if (zweite) SpielTaste("Ablehnen", Zeichen.Schliessen, Modifier.fillMaxWidth()) {
                antwort(Bereichsauftrag.Art.ABBRECHEN)
            }
        }
    }
}
