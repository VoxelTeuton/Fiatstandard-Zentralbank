package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import de.teutonstudio.zentralbank.anwendung.BotHandelsergebnis
import de.teutonstudio.zentralbank.anwendung.Vertragszeichen
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*

@Composable
internal fun BotVertrag(
    stand: SpielZustand,
    angebot: HandelsAngebot,
    letzteChance: Boolean,
    zurueck: () -> Unit,
    ausListe: Boolean = false,
    senden: (String, SpielAktion, (Boolean) -> Unit) -> Unit,
) {
    val bot = stand.spieler.single { it.id == angebot.anbieter }
    val mensch = stand.spieler.single { it.id == (angebot.empfaenger ?: stand.aktiverSpieler) }
    val frei = remember(SpielUiReferenz(stand), mensch.id) { stand.frei(mensch.id) }
    val konditionen = remember(SpielUiReferenz(stand), mensch.id) { stand.konditionen(mensch.id) }
    val markt = angebot.empfaenger == null
    val unterzeichnet = Vertragszeichen.gueltig(angebot.kuerzel)
    val botZug = stand.aktiverSpieler == bot.id
    val spaeter = botZug && !letzteChance
    val minimum = angebot.mindestabnahme
    var anzahl by rememberSaveable(angebot.id.wert) { mutableStateOf(minimum?.toString().orEmpty()) }
    val teil = if (minimum == null) null else anzahl.toIntOrNull()?.takeIf {
        it in minimum..angebot.angeboteneRohstoffe.values.single()
    }
    val lieferung = VertragsLeistung(bot.name, mensch.name, angebot.angebotenerGeldbetrag,
        if (teil == null) angebot.angeboteneRohstoffe else angebot.angeboteneRohstoffe.mapValues { teil })
    val betrag = if (teil == null) angebot.geforderterGeldbetrag else
        angebot.geforderterGeldbetrag.geteiltDurch(angebot.angeboteneRohstoffe.values.single()) * teil
    val zahlung = VertragsLeistung(mensch.name, bot.name, betrag, angebot.geforderteRohstoffe)
    val gedeckt = (minimum == null || teil != null) &&
        frei.deckt(angebot.copy(mindestabnahme = null, geforderterGeldbetrag = betrag))
    var aendern by rememberSaveable(angebot.id.wert) { mutableStateOf(false) }
    var zeichen by rememberSaveable(angebot.id.wert) { mutableStateOf("") }
    var wartet by remember { mutableStateOf(false) }
    var fehler by remember { mutableStateOf(false) }
    fun antwort(aktion: SpielAktion) {
        if (wartet) return
        wartet = true
        fehler = false
        senden(mensch.name, aktion) { ok ->
            wartet = false
            fehler = !ok
        }
    }
    if (aendern) {
        // Ein öffentlicher Eintrag bleibt bei einem privaten Gegenvorschlag für Dritte erhalten.
        val basis = SpielAktion.HandelsangebotErstellen(mensch.id, bot.id, zahlung.waren, lieferung.waren,
            zahlung.geld, lieferung.geld, gegenangebotZu = angebot.id.takeUnless { markt })
        Handelsentwurf(basis, frei, { aendern = false }, konditionen, botAnfrage = true) { neu, fertig ->
            senden(mensch.name, neu, fertig)
        }
        return
    }
    val anfrage = angebot.gegenangebotZu?.let { id -> stand.handelsAngebote.find { it.id == id } }
    val zusage = anfrage != null && anfrage.angeboteneRohstoffe == angebot.geforderteRohstoffe &&
        anfrage.geforderteRohstoffe == angebot.angeboteneRohstoffe &&
        anfrage.angebotenerGeldbetrag == angebot.geforderterGeldbetrag &&
        anfrage.geforderterGeldbetrag == angebot.angebotenerGeldbetrag
    val titel = when {
        zusage -> "Von ${bot.name} unterzeichnet"
        letzteChance -> "Letzte Chance vor Zugende"
        markt -> "Marktplatz · ${bot.name}"
        angebot.gegenangebotZu != null -> "Gegenangebot von ${bot.name}"
        else -> "Angebot von ${bot.name}"
    }
    SpielVollbildDialog(titel, zurueck, mitNavigation = false, mitBestand = false, darstellung = Darstellung.DOKUMENT,
        schliessbar = !wartet && (markt || spaeter || ausListe), rueckweg = if (ausListe) "Zur Liste" else null) {
        AngebotsBereich(frei, {
            VertragsBlatt("Angebot ${angebot.id.wert}", "Runde ${angebot.erstelltInRunde}",
                listOf(lieferung, zahlung).sortedBy { it.waren.isEmpty() }) {
                if (unterzeichnet) VertragsUnterschriften(bot.name, mensch.name, aktuell = 1, wert = zeichen, aktiv = !wartet,
                    erstesZeichen = angebot.kuerzel) { zeichen = it }
            }
        }) {
            Text("Freigabe · ${mensch.name}", style = MaterialTheme.typography.headlineSmall)
            if (minimum != null) {
                OutlinedTextField(anzahl, {
                    anzahl = it
                    zeichen = ""
                }, label = { Text("Teilmenge ab $minimum") }, enabled = !wartet, singleLine = true,
                    isError = !gedeckt)
            }
            Kennzahl("Du gibst", zahlung.text)
            Kennzahl("Du erhältst", lieferung.text)
            konditionen.Vergleich(zahlung, lieferung)
            Text(when {
                zusage -> "${bot.name} stimmt deinen Bedingungen zu. Mit deiner Unterschrift wird der Handel verbindlich."
                markt -> "Für alle Spieler bis zum Rundenende verfügbar. Ein Gegenangebot geht direkt an ${bot.name}."
                letzteChance -> "Das Angebot verfällt, sobald ${bot.name} den Zug beendet."
                spaeter -> "Mit „Später“ spielt ${bot.name} weiter. Vor Zugende erscheint das Angebot noch einmal."
                else -> "Bitte entscheide jetzt über das Gegenangebot."
            })
            if (fehler) Text("Der Vertrag wurde nicht bestätigt. Bitte prüfe die Angaben.", color = Gold)
            if (!unterzeichnet) Text("Die Unterschrift von ${bot.name} fehlt. Bitte fordere ein neues Angebot an.", color = Gold)
            SpielTaste("Gegenzeichnen", Zeichen.Ende, Modifier.fillMaxWidth(), betont = true,
                aktiv = unterzeichnet && gedeckt && !wartet && Vertragszeichen.gueltig(zeichen)) {
                antwort(SpielAktion.HandelsangebotAnnehmen(mensch.id, angebot.id, teil, zeichen.trim()))
            }
            if (bot.steuerung == SpielerSteuerung.BOT) SpielTaste("Gegenangebot", Zeichen.Blatt, Modifier.fillMaxWidth(), aktiv = !wartet) {
                zeichen = ""
                aendern = true
            }
            if (!markt) {
                OutlinedButton(onClick = { antwort(SpielAktion.HandelsangebotAblehnen(mensch.id, angebot.id)) },
                    enabled = !wartet, modifier = Modifier.fillMaxWidth()) { Text("Ablehnen", color = Elfenbein) }
                if (botZug) TextButton(onClick = zurueck, enabled = !wartet, modifier = Modifier.fillMaxWidth()) {
                    Text(if (letzteChance) "Verfallen lassen und Zug beenden" else "Später", color = Elfenbein)
                }
            }
        }
    }
}

@Composable
internal fun BotAntwort(ergebnis: BotHandelsergebnis, schliessen: () -> Unit) {
    when (ergebnis) {
        is BotHandelsergebnis.Gegenangebot -> Unit // Das Blatt selbst ist im Spielstand hinterlegt.
        is BotHandelsergebnis.Abgelehnt -> SpielHinweis(onDismissRequest = schliessen,
            title = { Text("Angebot abgelehnt") }, text = { Text(ergebnis.grund) },
            confirmButton = { TextButton(onClick = schliessen) { Text("Schließen") } })
        is BotHandelsergebnis.Vereinbart -> SpielVollbildDialog("Angebot angenommen", schliessen,
            mitNavigation = false, darstellung = Darstellung.DOKUMENT) {
            DokumentBereich({ Urkunde(ergebnis.beleg) }) {
                Text("Beide Parteien haben unterschrieben. Der Handel ist fest im Zugplan.")
                SpielTaste("Weiter", Zeichen.Ende, Modifier.fillMaxWidth(), betont = true, beiKlick = schliessen)
            }
        }
    }
}
