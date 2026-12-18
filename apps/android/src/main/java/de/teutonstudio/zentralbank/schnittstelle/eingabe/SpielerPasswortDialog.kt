package de.teutonstudio.zentralbank.schnittstelle.eingabe

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt
import de.teutonstudio.zentralbank.spielui.Darstellung
import de.teutonstudio.zentralbank.spielui.SpielVollbildDialog

@Composable
fun SpielerPasswortDialog(
    spielerNamen: List<String>,
    beiAbbruch: () -> Unit,
    beiBestaetigen: (Map<String, String>) -> Boolean,
    anzeigeName: (String) -> String = { it },
    wartetAufAntwort: Boolean = false,
) {
    // Freigaben nur während dieses Vorgangs im Speicher halten.
    val namen = spielerNamen.distinct()
    val eingaben = remember(namen) { mutableMapOf<String, String>() }
    var index by remember(namen) { mutableIntStateOf(0) }
    var fehler by remember(namen) { mutableStateOf(false) }
    val id = namen.getOrNull(index) ?: return
    val name = anzeigeName(id)
    var passwort by remember(namen, index) { mutableStateOf("") }

    SpielVollbildDialog("Geräteübergabe", beiAbbruch, mitNavigation = false, mitBestand = false, darstellung = Darstellung.DOKUMENT, rueckweg = "Abbrechen") {
        Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Leseblatt(Modifier.widthIn(max = 440.dp).fillMaxWidth()) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(name, style = MaterialTheme.typography.headlineSmall)
                    if (wartetAufAntwort) {
                        Text("Freigabe wird geprüft …")
                        return@Column
                    }
                    key(id) {
                        OutlinedTextField(
                            value = passwort,
                            onValueChange = { passwort = it; fehler = false },
                            label = { Text("Passwort von $name") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            isError = fehler,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (fehler) Text("Mindestens ein Passwort ist falsch.", color = MaterialTheme.colorScheme.error)
                    Button(onClick = {
                        eingaben[id] = passwort
                        passwort = ""
                        if (index < namen.lastIndex) {
                            index++
                        } else {
                            val gueltig = beiBestaetigen(eingaben.toMap())
                            eingaben.clear()
                            if (!gueltig) {
                                index = 0
                                fehler = true
                            }
                        }
                    }, enabled = passwort.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                        Text(if (index == namen.lastIndex) "Bestätigen" else "Weitergeben")
                    }
                }
            }
        }
    }
}
