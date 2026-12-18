package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface AnleiheAuftrag {
    data class Aktion(val wert: SpielAktion) : AnleiheAuftrag
    data class Verkauf(val wert: SpielEreignis.AnleiheVerkauft) : AnleiheAuftrag
}

internal typealias AnleiheBuchung = (AnleiheAuftrag, (Boolean) -> Unit) -> Unit

internal fun Geld.alsEingabe() = eingabe().replace('.', ',')
internal fun String.alsMark(): Geld? = takeIf { it.length <= 60 && it.all { c -> c.isDigit() || c in ",." } }
    ?.let { runCatching { geldEingabe(it) }.getOrNull() }

private data class Zins(val punkte: Int, val betrag: Geld)

private fun zins(nominal: Geld?, eingabe: String, prozent: Boolean): Zins? {
    val betrag = eingabe.alsMark() ?: return null
    if (nominal == null || nominal <= Geld.NULL) return null
    return runCatching {
        if (prozent) {
            val punkte = betrag.centWert.intValueExact()
            Zins(punkte, AnleihenAuswertung.zinsAufCent(nominal, punkte))
        } else Zins(AnleihenAuswertung.zinsInBasispunkten(nominal, betrag), betrag)
    }.getOrNull()
}

@Composable
internal fun AnleiheFeld(titel: String, wert: String, tag: String, ganz: Boolean = false, aendern: (String) -> Unit) {
    OutlinedTextField(wert, aendern, Modifier.widthIn(min = 168.dp, max = 280.dp).testTag(tag),
        singleLine = true, label = { Text(titel) },
        keyboardOptions = KeyboardOptions(keyboardType = if (ganz) KeyboardType.Number else KeyboardType.Decimal))
}

@Composable
internal fun KaeuferWahl(
    kandidaten: List<SpielerBeobachtung>, bank: Boolean, auswahl: SpielerId?, waehlen: (SpielerId?) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (bank) FilterChip(auswahl == null, { waehlen(null) }, label = { Text("Geschäftsbank") })
        kandidaten.forEach { person ->
            FilterChip(auswahl == person.id, { waehlen(person.id) }, label = { Text(person.name) })
        }
    }
}

@Composable
internal fun Prueftaste(
    titel: String, hinweis: String?, pruefen: () -> String?, weiter: () -> Unit,
) {
    val fokus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var wartet by remember { mutableStateOf(false) }
    var fehler by remember { mutableStateOf<String?>(null) }
    (hinweis ?: fehler)?.let { Text(it, color = blattFarben.warnung, style = MaterialTheme.typography.titleMedium) }
    SpielTaste(if (wartet) "Wird geprüft …" else titel, Zeichen.Pruefen, betont = true,
        aktiv = !wartet && hinweis == null) {
        fokus.clearFocus()
        wartet = true
        scope.launch {
            fehler = withContext(Dispatchers.Default) { pruefen() }
            wartet = false
            if (fehler == null) weiter()
        }
    }
}

@Composable
internal fun AnleiheKonditionen(
    sicht: SpielBeobachtung, stand: SpielZustand?, rahmen: Bankrahmen, alt: AnleiheBeobachtung?,
    vorlage: Map<String, String>, buchen: (AnleiheAuftrag) -> Unit,
) {
    val ich = rahmen.spieler
    val kandidaten = remember(SpielUiReferenz(stand ?: sicht), sicht.spieler) {
        sicht.gegner.filter { p -> !p.ausgeschieden && stand?.spieler?.any {
            it.id == p.id && it.steuerung == SpielerSteuerung.MENSCH
        } == true }
    }
    var partner by rememberSaveable { mutableStateOf<String?>(null) }
    val kaeufer = kandidaten.find { it.id.wert == partner }
    val bank = partner == null
    var wert by rememberSaveable { mutableStateOf(vorlage["nominal"] ?: alt?.nennwert?.alsEingabe().orEmpty()) }
    var dauer by rememberSaveable { mutableStateOf(vorlage["dauer"] ?: (alt?.laufzeitRunden ?: 1).toString()) }
    val leitzins = rahmen.leitzins.coerceAtLeast(0)
    var zinsText by rememberSaveable { mutableStateOf(vorlage["zins"] ?: Geld.cent(leitzins.toLong()).alsEingabe()) }
    // Bei reinem Einheitenwechsel bleibt der zuletzt eingegebene Wert die Rechengrundlage.
    var quelleProzent by rememberSaveable { mutableStateOf("zins" !in vorlage) }
    var prozent by rememberSaveable { mutableStateOf(quelleProzent) }
    val nominal = wert.alsMark()?.takeIf { it > Geld.NULL }
    val laufzeit = dauer.toIntOrNull()?.takeIf { it > 0 && it < Int.MAX_VALUE - sicht.runde }
    val zins = zins(nominal, zinsText, quelleProzent)
    val zinsAnzeige = if (quelleProzent == prozent) zinsText else if (prozent)
        zins?.let { Geld.cent(it.punkte.toLong()).alsEingabe() }.orEmpty() else zins?.betrag?.alsEingabe().orEmpty()
    val deckung = kaeufer?.let { stand?.frei(it.id)?.geld ?: it.geld }
    val bankSperre = if (bank) rahmen.sperre(alt) else null
    val sperre = when {
        partner != null && kaeufer == null -> "Bitte einen verfügbaren Käufer wählen."
        bankSperre != null -> bankSperre
        nominal == null -> "Bitte einen positiven Nennwert mit höchstens zwei Nachkommastellen eingeben."
        laufzeit == null -> "Bitte eine gültige Laufzeit in ganzen Runden ab 1 eingeben."
        zins == null -> "Bitte einen gültigen, nicht negativen Zins mit höchstens zwei Nachkommastellen eingeben."
        bank -> rahmen.pruefe(alt, nominal, zins.punkte, zins.betrag, laufzeit)
        deckung != null && nominal > deckung -> "Dem Käufer fehlen ${(nominal - deckung).zuMarkString()}."
        else -> null
    }
    val aktion = if (nominal == null || zins == null || laufzeit == null || sperre != null) null
        else if (alt == null) SpielAktion.AnleiheEmittieren(ich.id, nominal, zins.punkte, laufzeit,
            zins.betrag, kaeufer?.let { KontoId.Spieler(it.id) } ?: KontoId.Bank)
        else SpielAktion.AnleiheAufstocken(ich.id, alt.id, nominal, zins.punkte, laufzeit, zinsbetrag = zins.betrag)
    var zeichnen by rememberSaveable(aktion) { mutableStateOf(false) }
    if (zeichnen && aktion != null && nominal != null && zins != null && laufzeit != null) {
        val blatt = AnleiheBlatt(ich.name, nominal, zins.betrag, laufzeit, faellig = sicht.runde + laufzeit + 1,
            abgeloest = alt?.id?.wert, zinssatz = zins.punkte)
        AnleiheUnterzeichnen(blatt, ich.name, kaeufer?.name, nominal, true, { zeichnen = false },
            eingebettet = true) { e, v, k ->
            val zeichnung = AnleiheZeichnung(e, AnleiheUnterschriften(v, k))
            buchen(AnleiheAuftrag.Aktion(when (aktion) {
                is SpielAktion.AnleiheEmittieren -> aktion.copy(zeichnung = zeichnung)
                is SpielAktion.AnleiheAufstocken -> aktion.copy(zeichnung = zeichnung)
                else -> error("Keine Emission")
            }))
        }
        return
    }
    if (alt == null && kandidaten.isNotEmpty()) {
        Text("Erster Erwerber", style = MaterialTheme.typography.titleMedium)
        KaeuferWahl(kandidaten, true, kaeufer?.id) { partner = it?.wert }
    }
    if (bank) {
        val max = rahmen.laufzeit(alt)
        val frist = when {
            max == 0 -> "Kein nutzbarer Platz"
            sicht.finanzierung?.freieAltplaetze != null -> "Ab 1 Runde"
            else -> "1 bis $max Runden"
        }
        Kennzahl("Marktwert · 10 % je Anleihe", "${ich.marktwert.zuMarkString()} · ${rahmen.grenze.zuMarkString()}")
        Kennzahl("Mindestnennwert", rahmen.minimum(alt).zuMarkString())
        Kennzahl(if (alt?.bankstandort != null) "Bisheriger Bankplatz" else "Laufzeit", frist)
        if (alt?.bankstandort == null) rahmen.angebote.groupBy { it.maxLaufzeit }.forEach { (runden, filialen) ->
            Text("Bis $runden Runden · ${filialen.sumOf { it.frei }} von ${filialen.sumOf { it.plaetze }} Plätzen frei")
        }
        if (ich.marktwertFehlendePreise.isNotEmpty()) Text("Fehlende Marktpreise · " +
            ich.marktwertFehlendePreise.joinToString { it.name.lowercase() })
    } else {
        Kennzahl("Frei beim Käufer", deckung?.zuMarkString() ?: "–")
        Text("Ab 0,01 ℳ Nennwert, 0 % Zins und einer Runde Laufzeit.")
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilterChip(prozent, { prozent = true }, label = { Text("Zins in %") })
        FilterChip(!prozent, { prozent = false }, label = { Text("Mark je Runde") })
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AnleiheFeld("Nennwert (ℳ)", wert, "nennwert") { wert = it }
        AnleiheFeld(if (prozent) "Zinssatz (%)" else "Zins je Runde (ℳ)", zinsAnzeige, "zins") {
            quelleProzent = prozent
            zinsText = it
        }
        AnleiheFeld("Laufzeit (Runden)", dauer, "laufzeit", ganz = true) { dauer = it }
    }
    if (bank) Kennzahl("Mindestzins je Runde", Basispunkte(leitzins).zuProzentString() + " · " +
        (nominal?.let { AnleihenAuswertung.zinsAufCent(it, leitzins).zuMarkString() } ?: "–"))
    zins?.let { Kennzahl("Zins je Runde", "${Basispunkte(it.punkte).zuProzentString()} · ${it.betrag.zuMarkString()}") }
    if (nominal != null) {
        val delta = nominal - (alt?.nennwert ?: Geld.NULL)
        HorizontalDivider()
        if (alt != null) {
            Kennzahl("Ablösung", alt.nennwert.zuMarkString())
            Kennzahl("Entfallende Zinsen", alt.offeneZinsen.zuMarkString())
            when (rahmen.zahlungen[alt.id]?.id?.art) {
                VerbindlichkeitArt.UNVERMOEGEN -> Text("Auch der noch unbezahlte Rundenzins der alten Anleihe entfällt.")
                VerbindlichkeitArt.RUECKKAUF -> Text("Die vorgemerkte Tilgung wird durch die Ablösung ersetzt.")
                null -> Unit
            }
        }
        if (delta < Geld.NULL) Kennzahl("Teiltilgung aus Eigenkapital", (-delta).zuMarkString())
        else Kennzahl("Auszahlung", delta.zuMarkString())
        Kennzahl("Danach frei verfügbar", (rahmen.verfuegbar(alt) + delta).zuMarkString())
        if (laufzeit != null && zins != null) {
            val summe = zins.betrag * laufzeit
            Kennzahl("Zinsen · Runde ${sicht.runde + 1} bis ${sicht.runde + laufzeit}", summe.zuMarkString())
            Kennzahl("Tilgung · Runde ${sicht.runde + laufzeit + 1}", nominal.zuMarkString())
            Kennzahl("Gesamtzahlung", (nominal + summe).zuMarkString())
        }
    }
    key(aktion, SpielUiReferenz(stand ?: sicht)) {
        Prueftaste("Anleihe prüfen", sperre, {
            if (stand == null || aktion == null) null
            else AnleihenAuswertung.pruefeEntwurf(stand, aktion).exceptionOrNull()?.message
        }) { zeichnen = true }
    }
}
