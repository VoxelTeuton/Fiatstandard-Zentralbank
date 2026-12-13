package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.AngebotBeobachtung.RohstoffHandel
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*

internal fun Map<Rohstoff, Int>.warenText() = entries.joinToString { (art, menge) ->
    "$menge ${art.name.lowercase().replace('_', ' ')}"
}

private fun leistung(geld: Geld, waren: Map<Rohstoff, Int>) =
    listOf(geld.takeUnless { it.istNull() }?.zuMarkString(), waren.warenText().takeIf { it.isNotBlank() })
        .filterNotNull().joinToString(" und ")

@Composable
internal fun Urkunde(beleg: Handelsbeleg) {
    val angebot = beleg.leistung
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${beleg.nummer} · Runde ${beleg.runde} · ${beleg.phase}", style = MaterialTheme.typography.titleMedium)
            Text("${angebot.anbieter.wert} gibt ${leistung(angebot.angebotenerGeldbetrag, angebot.angeboteneRohstoffe)}")
            Text("${beleg.kaeuferOderPartner.wert} gibt ${leistung(angebot.geforderterGeldbetrag, angebot.geforderteRohstoffe)}")
            Text("Gezeichnet von ${angebot.kuerzel.ifBlank { angebot.anbieter.wert }} und " +
                beleg.gegenzeichnung.ifBlank { beleg.kaeuferOderPartner.wert })
        }
    }
}

@Composable
internal fun Vertragstisch(
    sicht: SpielBeobachtung,
    aktionen: List<SpielAktion>,
    senden: (SpielInteraktion) -> Unit,
) {
    val ich = sicht.betrachtenderSpieler
    val frei = sicht.freiVerfuegbar ?: return
    var entwurf by remember(ich, sicht.zug?.zugId) { mutableStateOf<SpielAktion.HandelsangebotErstellen?>(null) }
    val offen = sicht.angebote.filterIsInstance<RohstoffHandel>().filter {
        it.status == HandelsAngebotStatus.OFFEN.name && (it.empfaenger == ich || it.empfaenger == null || it.anbieter == ich)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Handelsverträge", style = MaterialTheme.typography.titleMedium)
        Text("Verfügbar ${frei.geld.zuMarkString()} · ${frei.rohstoffe.filterValues { it > 0 }.warenText()}")
        val fehlt = (BauteilTyp.FRACHTSCHIFF.kosten.getValue(Rohstoff.STAHL) - (frei.rohstoffe[Rohstoff.STAHL] ?: 0)).coerceAtLeast(0)
        if (fehlt > 0 && sicht.freieFrachter.isEmpty()) Text("Für einen neuen Frachter fehlen $fehlt Stahl.")
        sicht.gegner.filterNot { it.ausgeschieden }.forEach { partner ->
            OutlinedButton(onClick = {
                entwurf = SpielAktion.HandelsangebotErstellen(ich, partner.id,
                    geforderteRohstoffe = mapOf(Rohstoff.STAHL to fehlt.coerceAtLeast(1)))
            }, modifier = Modifier.testTag("vertrag:${partner.id.wert}")) {
                Text("Angebot an ${partner.name}")
            }
        }
        offen.forEach { a ->
            key(a.id) {
                val gibt = a.angeboteneRohstoffe.associate { it.rohstoff to it.menge }
                val nimmt = a.geforderteRohstoffe.associate { it.rohstoff to it.menge }
                val annehmen = aktionen.filterIsInstance<SpielAktion.HandelsangebotAnnehmen>().any { it.angebot == a.id }
                val antwort = aktionen.firstOrNull {
                    (it is SpielAktion.HandelsangebotAblehnen && it.angebot == a.id) ||
                        (it is SpielAktion.HandelsangebotZurueckziehen && it.angebot == a.id)
                }
                var menge by remember(a) { mutableStateOf(a.mindestabnahme?.toString().orEmpty()) }
                var zeichen by remember { mutableStateOf("") }
                Text("${a.anbieter.wert} bietet ${leistung(a.angebotenerGeldbetrag, gibt)} für ${leistung(a.geforderterGeldbetrag, nimmt)}")
                if (annehmen) {
                    a.mindestabnahme?.let { minimum ->
                        OutlinedTextField(menge, { menge = it }, label = { Text("Teilmenge ab $minimum") }, singleLine = true)
                    }
                    val teil = menge.toIntOrNull()
                    val gueltig = a.mindestabnahme?.let { teil != null && teil in it..gibt.values.single() } ?: true
                    if (gueltig && teil != null) Text("Gesamtpreis ${(a.geforderterGeldbetrag.geteiltDurch(gibt.values.single()) * teil).zuMarkString()}")
                    OutlinedTextField(zeichen, { zeichen = it.take(24) }, label = { Text("Kürzel (optional)") }, singleLine = true)
                    Button(onClick = {
                        senden(SpielInteraktionsKatalog.zuordnen(SpielAktion.HandelsangebotAnnehmen(ich, a.id, teil, zeichen)))
                    }, enabled = gueltig) { Text("Verbindlich gegenzeichnen") }
                }
                Row {
                    if (antwort != null) TextButton(onClick = { senden(SpielInteraktionsKatalog.zuordnen(antwort)) }) {
                        Text(if (a.anbieter == ich) "Zurückziehen" else "Ablehnen")
                    }
                    if (a.empfaenger == ich && antwort != null) TextButton(onClick = {
                        entwurf = SpielAktion.HandelsangebotErstellen(ich, a.anbieter, nimmt, gibt,
                            a.geforderterGeldbetrag, a.angebotenerGeldbetrag, gegenangebotZu = a.id)
                    }) { Text("Gegenangebot") }
                }
            }
        }
        sicht.handelsbelege.lastOrNull()?.let { Urkunde(it) }
    }
    entwurf?.let { basis ->
        Handelsentwurf(basis, frei, { entwurf = null }) {
            entwurf = null
            senden(SpielInteraktionsKatalog.zuordnen(it))
        }
    }
}

@Composable
private fun Handelsentwurf(
    basis: SpielAktion.HandelsangebotErstellen,
    frei: FreierBestand,
    abbrechen: () -> Unit,
    senden: (SpielAktion.HandelsangebotErstellen) -> Unit,
) {
    var ausgabe by remember { mutableStateOf(basis.angebotenerGeldbetrag.eingabe()) }
    var einnahme by remember { mutableStateOf(basis.geforderterGeldbetrag.eingabe()) }
    var minimum by remember { mutableStateOf("") }
    var zeichen by remember { mutableStateOf("") }
    val geben = remember { mutableStateMapOf<Rohstoff, String>().apply { putAll(basis.angeboteneRohstoffe.mapValues { it.value.toString() }) } }
    val nehmen = remember { mutableStateMapOf<Rohstoff, String>().apply { putAll(basis.geforderteRohstoffe.mapValues { it.value.toString() }) } }
    fun bestand(werte: Map<Rohstoff, String>) = werte.filterValues { it.isNotBlank() }.mapValues {
        it.value.toInt().also { menge -> require(menge > 0) }
    }
    val angebot = runCatching {
        basis.copy(angebotenerGeldbetrag = geldEingabe(ausgabe.ifBlank { "0" }),
            geforderterGeldbetrag = geldEingabe(einnahme.ifBlank { "0" }),
            angeboteneRohstoffe = bestand(geben), geforderteRohstoffe = bestand(nehmen),
            kuerzel = zeichen, mindestabnahme = minimum.takeIf { it.isNotBlank() }?.toInt())
    }.getOrNull()
    val moeglich = angebot != null && angebot.angebotenerGeldbetrag in Geld.NULL..frei.geld &&
        angebot.geforderterGeldbetrag >= Geld.NULL &&
        (angebot.angebotenerGeldbetrag > Geld.NULL || angebot.angeboteneRohstoffe.isNotEmpty()) &&
        (angebot.geforderterGeldbetrag > Geld.NULL || angebot.geforderteRohstoffe.isNotEmpty()) &&
        angebot.angeboteneRohstoffe.all { (art, q) -> q <= frei.rohstoffe.getOrDefault(art, 0) } &&
        (angebot.mindestabnahme?.let { m ->
            val q = angebot.angeboteneRohstoffe.values.singleOrNull()
            q != null && m in 1..q && angebot.angebotenerGeldbetrag.istNull() &&
                angebot.geforderteRohstoffe.isEmpty() && angebot.geforderterGeldbetrag.geteiltDurch(q) * q == angebot.geforderterGeldbetrag
        } ?: true)
    AlertDialog(onDismissRequest = abbrechen, title = { Text("Vertrag mit ${basis.empfaenger?.wert}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Frei ${frei.geld.zuMarkString()} · Die eigene Leistung wird bis zur Antwort reserviert.")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(ausgabe, { ausgabe = it }, Modifier.weight(1f).testTag("vertrag:preis"), label = { Text("Ich gebe ℳ") }, singleLine = true)
                    OutlinedTextField(einnahme, { einnahme = it }, Modifier.weight(1f), label = { Text("Ich erhalte ℳ") }, singleLine = true)
                }
                OutlinedTextField(zeichen, { zeichen = it.take(24) }, label = { Text("Kürzel (optional)") }, singleLine = true)
                OutlinedTextField(minimum, { minimum = it }, label = { Text("Mindestabnahme bei Teilverkauf") }, singleLine = true)
                Rohstoff.entries.sortedByDescending { it in basis.geforderteRohstoffe || it in basis.angeboteneRohstoffe }.forEach { art ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(geben[art].orEmpty(), { geben[art] = it }, Modifier.weight(1f),
                            label = { Text("− ${art.name.lowercase()}") }, singleLine = true)
                        OutlinedTextField(nehmen[art].orEmpty(), { nehmen[art] = it }, Modifier.weight(1f),
                            label = { Text("+ ${art.name.lowercase()}") }, singleLine = true)
                    }
                }
            }
        },
        confirmButton = { Button(enabled = moeglich, onClick = { senden(requireNotNull(angebot)) }) { Text("Zeichnen und anbieten") } },
        dismissButton = { TextButton(onClick = abbrechen) { Text("Abbrechen") } })
}
