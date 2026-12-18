package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*

internal data class AnleiheBlatt(
    val emittent: String,
    val nennwert: Geld,
    val zins: Geld,
    val laufzeit: Int,
    val nummer: String? = null,
    val faellig: Int? = null,
    val abgeloest: String? = null,
    val zinssatz: Int? = null,
) {
    @Composable
    fun Papier(preis: Geld?, inhalt: @Composable ColumnScope.() -> Unit) {
        UrkundenPapier {
            Text(if (preis == null) "Anleihe" else "Handelsvertrag über die Anleihe",
                style = MaterialTheme.typography.headlineSmall)
            nummer?.let { Text("Nr. $it") }
            Text("Emittent · $emittent", style = MaterialTheme.typography.titleMedium)
            Text("Nennwert · ${nennwert.zuMarkString()}\nZins je Runde · ${zins.zuMarkString()}\nLaufzeit · $laufzeit Runden")
            zinssatz?.let { Text("Zinssatz · ${Basispunkte(it).zuProzentString()}") }
            faellig?.let { Text("Tilgung in Runde $it") }
            abgeloest?.let { Text("Löst Anleihe $it ab") }
            if (preis != null) Text("Kaufpreis · ${preis.zuMarkString()}", style = MaterialTheme.typography.titleLarge)
            HorizontalDivider()
            inhalt()
        }
    }
}

internal fun Anleihe.blatt(name: String) = AnleiheBlatt(name, nennwert, AnleihenAuswertung.zinszahlung(this),
    laufzeitRunden, id.wert, faelligkeitsRunde, zinssatz = zinsBasispunkte)

/** Ein fehlender Personenname steht für die Geschäftsbank. Der Verkauf eines vorhandenen
 * Papiers benötigt nur den Vertrag, die Emittentenzeichnung bleibt unverändert. */
@Composable
internal fun AnleiheUnterzeichnen(
    blatt: AnleiheBlatt,
    verkaeufer: String?,
    kaeufer: String?,
    preis: Geld,
    emission: Boolean,
    zurueck: () -> Unit,
    nurAngebot: Boolean = false,
    angebotenMit: String = "",
    kaeuferZeichen: String = "",
    eingebettet: Boolean = false,
    abschliessen: (emittent: String, von: String, an: String) -> Unit,
) = key(blatt, verkaeufer, kaeufer, preis, emission, nurAngebot, angebotenMit, kaeuferZeichen) {
    var aussteller by rememberSaveable { mutableStateOf("") }
    var von by rememberSaveable { mutableStateOf(if (verkaeufer == null) AnleiheUnterschriften.BANK else angebotenMit) }
    var an by rememberSaveable { mutableStateOf(if (kaeufer == null) AnleiheUnterschriften.BANK else kaeuferZeichen) }
    var urkunde by rememberSaveable { mutableStateOf(emission) }
    var zweite by rememberSaveable { mutableStateOf(verkaeufer == null || angebotenMit.isNotBlank()) }
    var uebergabe by rememberSaveable { mutableStateOf(false) }
    val verkauf = verkaeufer ?: AnleiheUnterschriften.BANK
    val kauf = kaeufer ?: AnleiheUnterschriften.BANK
    val wert = when { urkunde -> aussteller; zweite -> an; else -> von }
    val gegenzeichnung = !zweite && kaeufer != null && kaeuferZeichen.isBlank()
    val weiter = when {
        urkunde -> "Zum Handelsvertrag"
        nurAngebot -> "Angebot unterschreiben"
        gegenzeichnung -> "Zur Gegenzeichnung"
        else -> "Vertrag abschließen"
    }
    val titel = when {
        uebergabe -> "Gerät übergeben"
        urkunde -> "Anleihe unterzeichnen"
        else -> "Handelsvertrag unterzeichnen"
    }
    val dokument: @Composable () -> Unit = {
        blatt.Papier(if (urkunde) null else preis) {
            if (urkunde) {
                VertragsUnterschriften("Emittent · ${blatt.emittent}", null, 0, aussteller) { aussteller = it }
            } else {
                VertragsUnterschriften("Verkäufer · $verkauf", "Käufer · $kauf", if (zweite) 1 else 0,
                    wert, erstesZeichen = von, zweitesZeichen = an) {
                    if (zweite) an = it else von = it
                }
            }
        }
    }
    val abschluss: @Composable ColumnScope.() -> Unit = {
        Text(when {
            urkunde -> "Emittent · ${blatt.emittent}"
            zweite -> "Käufer · $kauf"
            else -> "Verkäufer · $verkauf"
        }, style = MaterialTheme.typography.headlineSmall)
        if (blatt.abgeloest != null) Text("Alle offenen Zinsen der alten Anleihe entfallen. Die neue Verzinsung beginnt in der nächsten Runde.")
        if (urkunde) {
            Text("Mit deiner Unterschrift bestätigst du Zinsen und Tilgung. Danach unterschreibst du den Verkauf separat.")
        } else {
            Kennzahl("Verkäufer", verkauf)
            Kennzahl("Käufer", kauf)
            Kennzahl("Kaufpreis", preis.zuMarkString())
            if (emission) Text("Die Anleihe ist vom Emittenten unterzeichnet.")
            else if (kaeufer == blatt.emittent) {
                Text("Der Rückkauf tilgt die Anleihe. Alle noch offenen Zinsen entfallen.")
            }
        }
        SpielTaste(weiter, Zeichen.Ende, Modifier.fillMaxWidth(), betont = true, aktiv = Unterschrift.gueltig(wert)) {
            when {
                urkunde -> urkunde = false
                gegenzeichnung && !nurAngebot -> {
                    zweite = true
                    uebergabe = true
                }
                else -> abschliessen(aussteller.trim(), von.trim(), an.trim())
            }
        }
    }
    val weitergeben: @Composable () -> Unit = {
        SpielTaste("Weiter als $kauf", Zeichen.Spieler, betont = true) { uebergabe = false }
    }
    if (eingebettet) {
        androidx.activity.compose.BackHandler(onBack = zurueck)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val anfang = remember { BringIntoViewRequester() }
            LaunchedEffect(titel, zweite) {
                withFrameNanos { }
                anfang.bringIntoView()
            }
            Text(titel, Modifier.bringIntoViewRequester(anfang), style = MaterialTheme.typography.titleLarge)
            if (uebergabe) weitergeben() else {
                dokument()
                abschluss()
            }
            OutlinedButton(onClick = zurueck) { Text("Entwurf ändern") }
        }
    } else SpielVollbildDialog(titel, zurueck, mitNavigation = false,
        darstellung = Darstellung.DOKUMENT, rueckweg = "Entwurf ändern") {
        if (uebergabe) Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            weitergeben()
        } else DokumentBereich(dokument, abschluss)
    }
}
