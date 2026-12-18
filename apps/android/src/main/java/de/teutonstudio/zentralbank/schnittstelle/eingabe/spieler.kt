package de.teutonstudio.zentralbank.schnittstelle.eingabe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.BotProfil
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerFarbe
import de.teutonstudio.zentralbank.schnittstelle.erhalteSpielerFarbe
import de.teutonstudio.zentralbank.schnittstelle.kategorien.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*

@Composable
internal fun SpielerEinrichtung(entwurf: SpielanlageEntwurf) {
    val host = entwurf.gastgeber
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val breit = maxWidth >= 820.dp * LocalDensity.current.fontScale
        val auswahl: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier.background(blattFarben.auswahl).padding(if (breit) 22.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (host == null) "Spieleranzahl" else "Maximale Spieler", style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SPIELERANZAHL.forEach { anzahl ->
                        Gruendungswahl(
                            selected = entwurf.spieleranzahl == anzahl,
                            onClick = { entwurf.anzahlAendern(anzahl) },
                            label = { Text(anzahl.toString()) },
                            modifier = Modifier.testTag("anzahl_$anzahl"),
                        )
                    }
                }
                if (host == null) {
                    HorizontalDivider()
                    Text("Besetzung", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Besetzung.entries.forEach { modus ->
                            Gruendungswahl(
                                selected = entwurf.besetzung == modus,
                                onClick = { entwurf.besetzen(modus) },
                                label = { Text(modus.titel) },
                            )
                        }
                    }
                    Text(when (entwurf.besetzung) {
                        Besetzung.MENSCHEN -> "Gebt das Gerät nach jedem Zug weiter."
                        Besetzung.GEGEN_BOTS -> "Du spielst auf Platz 1 gegen die Bots."
                        Besetzung.ZUSCHAUEN -> "Schau zu, wie die Bots gegeneinander spielen."
                        null -> "Ihr spielt gemeinsam mit Bots auf diesem Gerät."
                    }, style = MaterialTheme.typography.bodyMedium)
                } else {
                    GastgeberFeld("Lobbyname", host.lobbyName) { host.lobbyName = it }
                    Text("Ab drei Spielern könnt ihr starten. Mitspieler wählen beim Beitritt ihren Namen und ihre Farbe.")
                }
            }
        }
        val plaetze: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier.padding(if (breit) 22.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (host == null) {
                    Text("Spieler am Tisch", style = MaterialTheme.typography.titleLarge)
                    entwurf.aktivePlaetze.forEachIndexed { index, platz ->
                        SpielerZeile(index, platz, entwurf.namensfehler(platz))
                    }
                } else {
                    Text("Dein Profil", style = MaterialTheme.typography.titleLarge)
                    GastgeberFeld("Dein Spielername", host.name) { host.name = it }
                    GastgeberFeld("Dein Passwort", host.passwort, passwort = true) { host.passwort = it }
                    Text("Spielerfarbe", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpielerFarbe.entries.forEach { farbe ->
                            Gruendungswahl(
                                selected = host.farbe == farbe, onClick = { host.farbe = farbe },
                                label = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.size(13.dp).background(erhalteSpielerFarbe(farbe.ordinal), CircleShape))
                                        Text(farbe.name.lowercase().replace("ue", "ü").replaceFirstChar(Char::uppercase))
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        val scroll = Modifier.verticalScroll(rememberScrollState()).testTag("spielereinrichtung")
        if (breit) {
            val spaltenbreite = minOf(400.dp, maxWidth * .38f)
            Row(Modifier.fillMaxSize()) {
                auswahl(Modifier.width(spaltenbreite).fillMaxHeight().verticalScroll(rememberScrollState()))
                plaetze(Modifier.weight(1f).then(scroll))
            }
        } else {
            Column(Modifier.fillMaxSize().then(scroll)) {
                auswahl(Modifier.fillMaxWidth())
                plaetze(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun GastgeberFeld(label: String, wert: String, passwort: Boolean = false, eingabe: (String) -> Unit) {
    var bearbeitet by rememberSaveable { mutableStateOf(false) }
    val fehler = bearbeitet && wert.isBlank()
    OutlinedTextField(
        value = wert, onValueChange = { bearbeitet = true; eingabe(it) },
        modifier = Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(label) }, isError = fehler,
        keyboardOptions = if (passwort) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        visualTransformation = if (passwort) PasswordVisualTransformation() else VisualTransformation.None,
        supportingText = when {
            fehler -> { { Text("Bitte ausfüllen.") } }
            passwort -> { { Text("Für die Wiederverbindung und spätere Fortsetzung.") } }
            else -> null
        },
    )
}

@Composable
private fun SpielerZeile(index: Int, platz: Spielerplatz, fehler: String?) {
    val sitz = "Platz ${index + 1}"
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val schmal = maxWidth < 430.dp * LocalDensity.current.fontScale
        val name: @Composable (Modifier) -> Unit = { modifier ->
            OutlinedTextField(
                value = platz.name, onValueChange = { platz.name = it }, singleLine = true,
                label = { Text(sitz) }, isError = fehler != null,
                supportingText = if (fehler == null) null else { { Text(fehler) } },
                modifier = modifier.testTag("spieler_name_$index"),
            )
        }
        val rolle: @Composable () -> Unit = {
            Box {
                var offen by remember { mutableStateOf(false) }
                val titel = platz.botProfil?.let { "Bot · ${it.bezeichnung()}" } ?: "Mensch"
                OutlinedButton(
                    onClick = { offen = true },
                    modifier = Modifier.testTag("spieler_rolle_$index").semantics { contentDescription = "$sitz, $titel" },
                ) {
                    Text(titel)
                    Spacer(Modifier.width(6.dp))
                    Symbol(Zeichen.Weiter, 15.dp)
                }
                SpielAuswahlmenue(expanded = offen, onDismissRequest = { offen = false }) {
                    DropdownMenuItem(text = { Text("Mensch") }, onClick = { platz.botProfil = null; offen = false })
                    BotProfil.entries.forEach { profil ->
                        DropdownMenuItem(text = { Text("Bot · ${profil.bezeichnung()}") },
                            onClick = { platz.botProfil = profil; offen = false })
                    }
                }
            }
        }
        if (schmal) {
            Column {
                name(Modifier.fillMaxWidth())
                rolle()
                HorizontalDivider()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(shape = CircleShape, color = erhalteSpielerFarbe(index), contentColor = Elfenbein) {
                    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        Text((index + 1).toString(), style = MaterialTheme.typography.titleMedium)
                    }
                }
                name(Modifier.weight(1f))
                rolle()
            }
        }
    }
}

private fun BotProfil.bezeichnung() = when (this) {
    BotProfil.VORSICHTIG -> "Vorsichtig"
    BotProfil.WIRTSCHAFTSORIENTIERT -> "Wirtschaftsorientiert"
    BotProfil.AGGRESSIV -> "Aggressiv"
}
