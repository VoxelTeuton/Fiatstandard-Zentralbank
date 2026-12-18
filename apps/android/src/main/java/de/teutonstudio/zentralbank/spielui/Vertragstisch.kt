package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import de.teutonstudio.zentralbank.anwendung.Vertragszeichen
import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.json.Json
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.beobachtung.AngebotBeobachtung.RohstoffHandel
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.Rohstoffleiste

internal fun Map<Rohstoff, Int>.warenText() = entries.joinToString { (art, menge) ->
    "$menge ${art.zuRohstoffe().str.replaceFirstChar(Char::uppercase)}"
}

internal fun leistung(geld: Geld, waren: Map<Rohstoff, Int>) =
    listOf(geld.takeUnless { it.istNull() }?.zuMarkString(), waren.warenText().takeIf { it.isNotBlank() })
        .filterNotNull().joinToString(" und ")

private val angebotsSpeicher = Saver<SpielAktion.HandelsangebotErstellen?, String>(
    save = { it?.let { angebot -> Json.encodeToString(SpielAktion.HandelsangebotErstellen.serializer(), angebot) } },
    restore = { Json.decodeFromString(SpielAktion.HandelsangebotErstellen.serializer(), it) },
)

@Composable
internal fun angebotsEntwurf(ich: SpielerId, zug: Long?) =
    rememberSaveable(ich.wert, zug, stateSaver = angebotsSpeicher) {
        mutableStateOf<SpielAktion.HandelsangebotErstellen?>(null)
    }

@Composable
internal fun AngebotsBereich(
    frei: FreierBestand,
    dokument: @Composable () -> Unit,
    seite: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Rohstoffleiste("Frei verfügbar", frei.geld.zuMarkString()) { frei.rohstoffe.getOrDefault(it, 0) }
        DokumentBereich(dokument, seite)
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
    var entwurf by angebotsEntwurf(ich, sicht.zug?.zugId)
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
                        SpielVollbildDialog("Gegenzeichnung", { pruefen = false }, mitNavigation = false, mitBestand = false, darstellung = Darstellung.DOKUMENT,
                            rueckweg = "Zum Angebot") {
                            AngebotsBereich(frei, {
                                VertragsBlatt("Angebot ${a.id.wert}", "Runde ${sicht.runde}",
                                    listOf(lieferung, zahlung).sortedBy { it.waren.isEmpty() }) {
                                    VertragsUnterschriften(a.anbieter.wert, ich.wert, aktuell = 1, wert = zeichen) { zeichen = it }
                                }
                            }) {
                                Text(ich.wert, style = MaterialTheme.typography.headlineSmall)
                                Kennzahl("Du gibst", zahlung.text)
                                Kennzahl("Du erhältst", lieferung.text)
                                sicht.konditionen().Vergleich(zahlung, lieferung)
                                SpielTaste("Verbindlich gegenzeichnen", Zeichen.Ende, Modifier.fillMaxWidth(),
                                    betont = true, aktiv = Vertragszeichen.gueltig(zeichen)) {
                                    pruefen = false
                                    senden(SpielInteraktionsKatalog.zuordnen(SpielAktion.HandelsangebotAnnehmen(ich, a.id, teil, zeichen.trim())))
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
        ArchivTaste(sicht.handelsbelege, sicht.archiv())
    }
    entwurf?.let { basis ->
        Handelsentwurf(basis, frei, { entwurf = null }, sicht.konditionen()) { neu, fertig ->
            entwurf = null
            senden(SpielInteraktionsKatalog.zuordnen(neu))
            fertig(true)
        }
    }
}

@Composable
internal fun Handelsentwurf(
    basis: SpielAktion.HandelsangebotErstellen,
    frei: FreierBestand,
    abbrechen: () -> Unit,
    konditionen: Handelskonditionen? = null,
    botAnfrage: Boolean = false,
    senden: (SpielAktion.HandelsangebotErstellen, (Boolean) -> Unit) -> Unit,
) {
    var ausgabe by rememberSaveable(basis) { mutableStateOf(basis.angebotenerGeldbetrag.eingabe()) }
    var einnahme by rememberSaveable(basis) { mutableStateOf(basis.geforderterGeldbetrag.eingabe()) }
    var minimum by rememberSaveable(basis) { mutableStateOf(basis.mindestabnahme?.toString().orEmpty()) }
    var pruefen by rememberSaveable(basis) { mutableStateOf(false) }
    var alle by rememberSaveable(basis) { mutableStateOf(false) }
    val speicher = Saver<Map<Rohstoff, String>, ArrayList<String>>(
        save = { werte -> Rohstoff.entries.mapTo(arrayListOf()) { werte[it].orEmpty() } },
        restore = { werte -> Rohstoff.entries.zip(werte).toMap() },
    )
    var geben by rememberSaveable(basis, stateSaver = speicher) {
        mutableStateOf(basis.angeboteneRohstoffe.mapValues { it.value.toString() })
    }
    var nehmen by rememberSaveable(basis, stateSaver = speicher) {
        mutableStateOf(basis.geforderteRohstoffe.mapValues { it.value.toString() })
    }
    fun bestand(werte: Map<Rohstoff, String>) = werte.filterValues { it.isNotBlank() }.mapValues {
        it.value.toInt().also { menge -> require(menge > 0) }
    }
    val angebot = runCatching {
        basis.copy(angebotenerGeldbetrag = geldEingabe(ausgabe.ifBlank { "0" }),
            geforderterGeldbetrag = geldEingabe(einnahme.ifBlank { "0" }),
            angeboteneRohstoffe = bestand(geben), geforderteRohstoffe = bestand(nehmen),
            kuerzel = "", mindestabnahme = minimum.takeIf { it.isNotBlank() }?.toInt())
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
    val von = basis.spieler.wert
    val an = basis.empfaenger?.wert ?: "Offener Markt"
    if (pruefen && moeglich) {
        VertragsPruefung(angebot, von, an, gemeinsam = false, zurueck = { pruefen = false }, konditionen = { konditionen },
            botAnfrage = botAnfrage) { neu, _, fertig ->
            senden(neu, fertig)
        }
        return
    }
    SpielVollbildDialog("Vertrag mit $an", abbrechen, darstellung = Darstellung.DOKUMENT, rueckweg = "Abbrechen") {
        EntscheidungsBereich(liste = {
            Leseblatt(Modifier.fillMaxWidth()) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Leistung und Gegenleistung", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(ausgabe, { ausgabe = it }, Modifier.weight(1f).testTag("vertrag:preis"),
                            label = { Text("Ich gebe ℳ") }, singleLine = true)
                        OutlinedTextField(einnahme, { einnahme = it }, Modifier.weight(1f),
                            label = { Text("Ich erhalte ℳ") }, singleLine = true)
                    }
                    val vorbelegt = basis.geforderteRohstoffe.keys + basis.angeboteneRohstoffe.keys
                    Rohstoff.entries.sortedByDescending { it in vorbelegt }.forEach { art ->
                        if (!alle && art !in vorbelegt && geben[art].isNullOrEmpty() && nehmen[art].isNullOrEmpty()) return@forEach
                        val ware = art.zuRohstoffe().str
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(geben[art].orEmpty(), { geben = geben + (art to it) }, Modifier.weight(1f),
                                label = { Text("− $ware") }, singleLine = true)
                            OutlinedTextField(nehmen[art].orEmpty(), { nehmen = nehmen + (art to it) }, Modifier.weight(1f),
                                label = { Text("+ $ware") }, singleLine = true)
                        }
                    }
                    TextButton(onClick = { alle = !alle }) {
                        Text(if (alle) "Nur ausgewählte Waren" else "Weitere Waren hinzufügen")
                    }
                    OutlinedTextField(minimum, { minimum = it }, Modifier.fillMaxWidth(),
                        label = { Text("Mindestabnahme bei Teilverkauf") }, singleLine = true)
                }
            }
        }, detail = {
            Text("$von · $an", style = MaterialTheme.typography.headlineSmall)
            Kennzahl("Frei verfügbar", frei.geld.zuMarkString())
            if (angebot != null) {
                Kennzahl("Du gibst", leistung(angebot.angebotenerGeldbetrag, angebot.angeboteneRohstoffe).ifEmpty { "–" })
                Kennzahl("Du erhältst", leistung(angebot.geforderterGeldbetrag, angebot.geforderteRohstoffe).ifEmpty { "–" })
            }
            Text(if (moeglich) "Deine Leistung bleibt bis zur Antwort reserviert."
                else "Prüfe die Beträge, Mengen und deinen freien Bestand.")
        }, aktionen = {
            SpielTaste("Vertrag prüfen", Zeichen.Blatt, Modifier.fillMaxWidth(), betont = true,
                aktiv = moeglich) { pruefen = true }
        })
    }
}
