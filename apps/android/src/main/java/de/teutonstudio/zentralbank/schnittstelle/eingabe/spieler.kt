package de.teutonstudio.zentralbank.schnittstelle.eingabe

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.datenbank.Ausland
import de.teutonstudio.zentralbank.datenbank.Geschäftsbank
import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel
import de.teutonstudio.zentralbank.datenbank.toZahlungsmittel
import de.teutonstudio.zentralbank.schnittstelle.ModiPad5
import de.teutonstudio.zentralbank.schnittstelle.TextCard

internal const val MAXIMALE_SPIELER_ANZAHL = 7


@Composable
fun SpielerAnzahlAuswahl(
    maxAnzahl: Int = MAXIMALE_SPIELER_ANZAHL,
    anzahl: MutableIntState = remember { mutableIntStateOf(maxAnzahl) },
) {
    Row(modifier = ModiPad5.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
    TextCard("Spieler Anzahl: ", darfKlick = false) { }
    LazyRow() { items(maxAnzahl+1) {
        if (it !in (0..2)) { TextCard(it.toString()) { anzahl.intValue = it } }
    } } }
}

@Composable
fun SpielerDaten(
    spieler: MutableState<Pair<String, Zahlungsmittel>>,
    passwort: MutableState<String>? = null,
) {
    val eingabeBetrag = remember { mutableIntStateOf(spieler.value.second.toIntOderNull()) }
    LaunchedEffect(eingabeBetrag.intValue) { spieler.value = spieler.value.first to eingabeBetrag.intValue.toZahlungsmittel() }
    Card( modifier = ModiPad5) { Row(verticalAlignment = Alignment.CenterVertically, modifier = ModiPad5) {
        Image(painter = painterResource(id = R.drawable.siedler), contentDescription = null)
        Column() {
            TextField( // Name des Spielers
                value = spieler.value.first,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                onValueChange = { spieler.value = it to spieler.value.second },
                label = { Text("Name des Spielers") },
                modifier = ModiPad5,
            )
            ZahlungsmittelEingabe("Startguthaben des Spielers", eingabeBetrag)
            passwort?.let { passwortEingabe ->
                TextField(
                    value = passwortEingabe.value,
                    onValueChange = { passwortEingabe.value = it },
                    label = { Text("Passwort des Spielers") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = ModiPad5,
                )
            }
        } }
    }
}

private fun spielerDaten(idx: Int): MutableState<Pair<String, Zahlungsmittel>> = mutableStateOf(Pair("Spieler $idx", Zahlungsmittel()))
@Composable
fun definiereSpieler(
    gültig: MutableState<Boolean>,
    spieler: MutableMap<String, Zahlungsmittel>,
    passwoerter: MutableMap<String, String>? = null,
    botProfile: MutableMap<Int, de.teutonstudio.zentralbank.fachlogik.modell.BotProfil>? = null,
) {
    val maxSpieler = MAXIMALE_SPIELER_ANZAHL
    val spielerAnzahl = remember { mutableIntStateOf(spieler.size) }
    val spielerWerte = remember { List(maxSpieler) {
        val liste = spieler.toList()
        if (it in liste.indices) mutableStateOf(liste[it])
        else spielerDaten(it+1)
    }.toMutableList() }
    val spielerPasswoerter = remember {
        val namen = spieler.keys.toList()
        MutableList(maxSpieler) { index ->
            mutableStateOf(namen.getOrNull(index)?.let { passwoerter?.get(it) }.orEmpty())
        }
    }
    val istGültig by remember {
        derivedStateOf {
            val namen = spielerWerte.take(spielerAnzahl.intValue).map { it.value.first.trim() }
            namen.all { it.isNotBlank() } &&
                namen.size == namen.filter { it != Geschäftsbank.name && it != Ausland.name }.toSet().size &&
                (passwoerter == null || spielerPasswoerter
                    .take(spielerAnzahl.intValue)
                    .withIndex().all { (index, eingabe) -> botProfile?.containsKey(index) == true || eingabe.value.isNotBlank() })
        }
    }
    LaunchedEffect(istGültig) {
        gültig.value = istGültig
    }
    LaunchedEffect(spielerWerte, spielerPasswoerter) {
        snapshotFlow {
            spielerWerte.take(spielerAnzahl.intValue).map { it.value } to
                spielerPasswoerter.take(spielerAnzahl.intValue).map { it.value }
        }.collect { (werte, passwortWerte) ->
            spieler.clear()
            passwoerter?.clear()
            werte.forEachIndexed { index, wert ->
                val name = wert.first.trim()
                spieler[name] = wert.second
                passwoerter?.set(name, passwortWerte[index])
            }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SpielerAnzahlAuswahl(maxSpieler,spielerAnzahl)
        if (botProfile != null) {
            val nurBots = (0 until spielerAnzahl.intValue).all { it in botProfile }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Nur Bots (Zuschauen)")
                Switch(modifier = Modifier.testTag("nur_bots"), checked = nurBots, onCheckedChange = { eingeschaltet ->
                    if (eingeschaltet) {
                        (0 until maxSpieler).forEach { index ->
                            if (index !in botProfile) botProfile[index] = de.teutonstudio.zentralbank.fachlogik.modell.BotProfil.VORSICHTIG
                        }
                    } else {
                        // Beim Wechsel zurück bleibt die bisherige Auswahl der anderen Plätze erhalten.
                        botProfile.remove(0)
                    }
                })
            }
            if (nurBots) Text("Drei bis sieben Bots spielen selbstständig. Du kannst zuschauen und pausieren.")
        }
        LazyColumn(horizontalAlignment = Alignment.CenterHorizontally) {
            items(spielerAnzahl.intValue) {
                if (botProfile != null) {
                    val index = it
                    Row {
                        androidx.compose.material3.Checkbox(checked = index in botProfile, onCheckedChange = { bot ->
                            if (bot) botProfile[index] = de.teutonstudio.zentralbank.fachlogik.modell.BotProfil.VORSICHTIG
                            else botProfile.remove(index)
                        })
                        Text("Bot")
                        if (index in botProfile) {
                            val profil = botProfile.getValue(index)
                            androidx.compose.material3.TextButton(onClick = {
                                val profile = de.teutonstudio.zentralbank.fachlogik.modell.BotProfil.entries
                                botProfile[index] = profile[(profil.ordinal + 1) % profile.size]
                            }) { Text(when (profil) {
                                de.teutonstudio.zentralbank.fachlogik.modell.BotProfil.VORSICHTIG -> "Vorsichtig"
                                de.teutonstudio.zentralbank.fachlogik.modell.BotProfil.WIRTSCHAFTSORIENTIERT -> "Wirtschaftsorientiert"
                                de.teutonstudio.zentralbank.fachlogik.modell.BotProfil.AGGRESSIV -> "Aggressiv"
                            }) }
                        }
                    }
                }
                SpielerDaten(
                    spielerWerte[it],
                    if (passwoerter != null && botProfile?.containsKey(it) != true) spielerPasswoerter[it] else null,
                )
            }
        }
    }
}

@Preview
@Composable
private fun SpielerPreview() {
    val gültig = remember { mutableStateOf(true) }
    val siedler = mutableMapOf<String, Zahlungsmittel>(
        "TestSpieler1" to 100.toZahlungsmittel(),
        "TestSpieler2" to 150.toZahlungsmittel(),
        "TestSpieler3" to 500.toZahlungsmittel(),
    )
    definiereSpieler(gültig,siedler)
}
