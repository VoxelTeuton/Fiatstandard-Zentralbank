package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.AngebotBeobachtung.RohstoffHandel
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*

internal fun Map<Rohstoff, Int>.warenText() = entries.joinToString { (art, menge) ->
    "$menge ${art.zuRohstoffe().str.replaceFirstChar(Char::uppercase)}"
}

internal fun leistung(geld: Geld, waren: Map<Rohstoff, Int>) =
    listOf(geld.takeUnless { it.istNull() }?.zuMarkString(), waren.warenText().takeIf { it.isNotBlank() })
        .filterNotNull().joinToString(" und ")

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
                var menge by rememberSaveable(ich.wert, a) { mutableStateOf(a.mindestabnahme?.toString().orEmpty()) }
                var pruefen by rememberSaveable(ich.wert, a.id.wert) { mutableStateOf(false) }
                Text("${a.anbieter.wert} bietet ${leistung(a.angebotenerGeldbetrag, gibt)} für ${leistung(a.geforderterGeldbetrag, nimmt)}")
                if (annehmen) {
                    a.mindestabnahme?.let { minimum ->
                        OutlinedTextField(menge, { menge = it }, label = { Text("Teilmenge ab $minimum") }, singleLine = true)
                    }
                    val teil = menge.toIntOrNull()
                    val gueltig = a.mindestabnahme?.let { teil != null && teil in it..gibt.values.single() } ?: true
                    val preis = if (gueltig && teil != null) a.geforderterGeldbetrag.geteiltDurch(gibt.values.single()) * teil
                        else a.geforderterGeldbetrag
                    if (gueltig && teil != null) Text("Gesamtpreis ${preis.zuMarkString()}")
                    Button(onClick = { pruefen = true }, enabled = gueltig) { Text("Vertrag prüfen") }
                    if (pruefen && gueltig) {
                        val lieferung = VertragsLeistung(a.anbieter.wert, ich.wert, a.angebotenerGeldbetrag,
                            if (teil == null) gibt else gibt.mapValues { teil })
                        val zahlung = VertragsLeistung(ich.wert, a.anbieter.wert, preis, nimmt)
                        var zeichen by rememberSaveable(ich.wert, a.id.wert, teil) { mutableStateOf("") }
                        SpielVollbildDialog("Gegenzeichnung", { pruefen = false }, darstellung = Darstellung.DOKUMENT,
                            rueckweg = "Zum Angebot") {
                            DokumentBereich({
                                VertragsBlatt("Angebot ${a.id.wert}", "Runde ${sicht.runde}",
                                    listOf(lieferung, zahlung).sortedBy { it.waren.isEmpty() })
                            }) {
                                Text(ich.wert, style = MaterialTheme.typography.headlineSmall)
                                Kennzahl("Du gibst", zahlung.text)
                                Kennzahl("Du erhältst", lieferung.text)
                                Leseblatt(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(12.dp)) { VertragsZeichen(ich.wert, zeichen) { zeichen = it } }
                                }
                                SpielTaste("Verbindlich gegenzeichnen", Zeichen.Ende, Modifier.fillMaxWidth(), betont = true) {
                                    pruefen = false
                                    senden(SpielInteraktionsKatalog.zuordnen(SpielAktion.HandelsangebotAnnehmen(ich, a.id, teil, zeichen)))
                                }
                            }
                        }
                    }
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
        ArchivTaste(sicht.handelsbelege)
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
                VertragsZeichen(basis.spieler.wert, zeichen) { zeichen = it }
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
