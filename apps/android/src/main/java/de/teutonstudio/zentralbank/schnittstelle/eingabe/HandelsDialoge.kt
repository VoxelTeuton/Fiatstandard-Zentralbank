package de.teutonstudio.zentralbank.schnittstelle.eingabe

import de.teutonstudio.zentralbank.spielui.AnleiheBlatt
import de.teutonstudio.zentralbank.spielui.AnleiheUnterzeichnen
import de.teutonstudio.zentralbank.spielui.blatt
import de.teutonstudio.zentralbank.daten.zuordnung.zuGeld
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheUnterschriften
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheZeichnung
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung
import de.teutonstudio.zentralbank.fachlogik.modell.frei
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkDialogTitel
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkAbschnitt
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.material3.Button
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielAuswahlmenue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.spielui.geldEingabe
import de.teutonstudio.zentralbank.spielui.bankangeboteFuerDialog
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.datenbank.Anleihe
import de.teutonstudio.zentralbank.datenbank.AnleiheAnzeige
import de.teutonstudio.zentralbank.datenbank.AnleiheStatus
import de.teutonstudio.zentralbank.datenbank.Anleihenhandel
import de.teutonstudio.zentralbank.datenbank.Ausland
import de.teutonstudio.zentralbank.datenbank.Geschäftsbank
import de.teutonstudio.zentralbank.datenbank.JuristischePerson
import de.teutonstudio.zentralbank.datenbank.RohstoffHandel
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel
import de.teutonstudio.zentralbank.datenbank.toZahlungsmittel
import de.teutonstudio.zentralbank.datenbank.zuMark
import java.util.Locale
import kotlin.math.abs

private enum class AnleiheVorgang {
    EMISSION,
    VERKAUF,
    RUECKKAUF,
}

data class HandelsFormularZustand(
    val besitzer: String?,
    val erwerber: String?,
    val gegenstandArt: String,
    val gegenstand: String?,
    val menge: Int?,
    val gesamtpreis: Int?,
)

data class AnleiheFormularZustand(
    val emittent: String?,
    val nennwert: Int?,
    val zins: Int?,
    val laufzeit: Int?,
    val nennwertText: String = nennwert?.toString().orEmpty(),
    val zinsText: String = zins?.toString().orEmpty(),
)

private fun AnleiheAnzeige.blatt() = AnleiheBlatt(schuldiger.name, sondervermoegen.zuGeld(),
    unvermoegen.zuGeld(), laufzeit, faellig = faelligkeit)

private data class AnleiheAuswahl(
    val vorgang: AnleiheVorgang,
    val anleihe: AnleiheAnzeige? = null,
    val papier: AnleiheBlatt? = anleihe?.blatt(),
    val besitzer: JuristischePerson? = anleihe?.aktuellerBesitzer,
) {
    fun bezeichnung(): String = when (vorgang) {
        AnleiheVorgang.EMISSION -> "Neue Anleihe emittieren"
        AnleiheVorgang.VERKAUF -> "Besitz verkaufen · ${papier?.emittent} · ${papier?.nennwert?.zuMarkString()}"
        AnleiheVorgang.RUECKKAUF -> "Eigene Anleihe zurückkaufen · bei ${besitzer?.name} · ${papier?.nennwert?.zuMarkString()}"
    } + (papier?.nummer?.let { " · $it" } ?: "")
}

private sealed interface HandelsgutAuswahl {
    data class Rohstoff(val rohstoff: Rohstoffe) : HandelsgutAuswahl
    data class AnleiheWert(val anleihe: AnleiheAnzeige) : HandelsgutAuswahl

    fun bezeichnung(): String = when (this) {
        is Rohstoff -> rohstoff.str
        is AnleiheWert ->
            "${anleihe.schuldiger.name} · ${anleihe.sondervermoegen.zuMark()} · " +
                "fällig R${anleihe.faelligkeit}"
    }
}

private fun relativeProzentabweichung(
    aktuellerWert: Double?,
    referenzwert: Double?,
): Double? {
    if (aktuellerWert == null || referenzwert == null || referenzwert == 0.0) return null
    return (aktuellerWert / referenzwert - 1.0) * 100.0
}

private fun prozentText(wert: Double): String {
    val normalisiert = if (abs(wert) < 0.05) 0.0 else wert
    return if (normalisiert == 0.0) {
        "0,0 %"
    } else {
        String.format(Locale.GERMANY, "%+.1f %%", normalisiert)
    }
}

private fun prozentwertText(wert: Double): String =
    String.format(Locale.GERMANY, "%.1f %%", wert)

@Composable
private fun AbweichungsText(
    label: String,
    abweichung: Double?,
) {
    val farbe = when {
        abweichung == null || abs(abweichung) < 0.05 -> MaterialTheme.colorScheme.onSurfaceVariant
        abweichung > 0.0 -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    Text(
        text = "$label: ${abweichung?.let(::prozentText) ?: "–"}",
        color = farbe,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
fun HandelDialog(
    spiel: Spiel,
    onDismiss: () -> Unit,
    onCreateRohstoff: (RohstoffHandel) -> Unit,
    onCreateAnleihe: (Anleihenhandel) -> Unit,
    initialerRohstoff: Rohstoffe? = null,
    initialerBesitzer: JuristischePerson? = null,
    initialerErwerber: JuristischePerson? = null,
    initialerGesamtpreis: Zahlungsmittel? = null,
    initialeMenge: Int = 1,
    alsDialog: Boolean = true,
    vertragsParteien: Set<String> = emptySet(),
    handelnder: String? = null,
    beiAnleihen: (() -> Unit)? = null,
    beiZustandAenderung: (HandelsFormularZustand) -> Unit = {},
) {
    val rohstoffPersonen = remember(spiel.spielerListe) {
        spiel.spielerListe.map { it as JuristischePerson } + Ausland
    }
    val anleihePersonen = remember(spiel.spielerListe) {
        spiel.spielerListe.map { it as JuristischePerson } + Geschäftsbank
    }
    var besitzer by remember(rohstoffPersonen, initialerBesitzer) {
        mutableStateOf(
            initialerBesitzer?.takeIf { person -> person in rohstoffPersonen }
                ?: rohstoffPersonen.firstOrNull()
        )
    }
    var erwerber by remember(rohstoffPersonen, initialerErwerber) {
        mutableStateOf(
            initialerErwerber?.takeIf { person -> person in rohstoffPersonen }
                ?: rohstoffPersonen.firstOrNull { person -> person != besitzer }
                ?: rohstoffPersonen.firstOrNull()
        )
    }
    var handelsgut by remember(initialerRohstoff) {
        mutableStateOf<HandelsgutAuswahl>(
            HandelsgutAuswahl.Rohstoff(initialerRohstoff ?: Rohstoffe.entries.first())
        )
    }
    // Modellrückmeldungen enthalten nur gültige Zahlen. Sie dürfen noch unvollständige
    // Texte nicht während der Eingabe zurücksetzen; der Event-Host isoliert die Formulare.
    var menge by rememberSaveable { mutableStateOf(initialeMenge.coerceAtLeast(1).toString()) }
    var gesamtpreis by rememberSaveable {
        mutableStateOf(
            initialerGesamtpreis?.toIntOderNull()?.takeIf { preis -> preis > 0 }?.toString().orEmpty()
        )
    }
    val personen = when (handelsgut) {
        is HandelsgutAuswahl.Rohstoff -> rohstoffPersonen
        is HandelsgutAuswahl.AnleiheWert -> anleihePersonen
    }

    val aktuelleRunde = (spiel.aktuelleRunde - 1).coerceAtLeast(0)
    val anleihen = spiel.anleihen
    val handelbareAnleihen = remember(anleihen, spiel.aktuellerZeitpunkt) { anleihen
        .filter { eintrag ->
            spiel.erhalteAnleiheStatus(eintrag) == AnleiheStatus.OFFEN &&
                aktuelleRunde !in eintrag.handelsverlauf
        }
        .sortedWith(
            compareBy<AnleiheAnzeige> { it.schuldiger.name }
                .thenBy { it.faelligkeit }
                .thenBy { it.sondervermoegen.toIntOderNull() }
        )
    }
    val mengeWert = menge.toIntOrNull()
    val preisWert = gesamtpreis.toIntOrNull()
    val letzterMarktpreis = when (val auswahl = handelsgut) {
        is HandelsgutAuswahl.Rohstoff ->
            spiel.aktuelleMarktpreise[auswahl.rohstoff]
                ?.takeUnless { preis -> preis.toDoubleOderNull() == 0.0 }
        is HandelsgutAuswahl.AnleiheWert ->
            auswahl.anleihe.handelsverlauf.maxByOrNull { (runde, _) -> runde }?.value?.preis
    }
    val vertragswertJeEinheit = when (handelsgut) {
        is HandelsgutAuswahl.Rohstoff -> if (
            preisWert != null && mengeWert != null && mengeWert > 0
        ) {
            preisWert.toDouble() / mengeWert
        } else {
            null
        }
        is HandelsgutAuswahl.AnleiheWert -> preisWert?.toDouble()
    }
    val marktpreisabweichung = relativeProzentabweichung(
        aktuellerWert = vertragswertJeEinheit,
        referenzwert = letzterMarktpreis?.toDoubleOderNull(),
    )
    val fehler = when {
        besitzer == null || erwerber == null -> "Es sind keine Handelspartner vorhanden."
        besitzer !in personen || erwerber !in personen ->
            "Die gewählten Handelspartner dürfen dieses Handelsgut nicht handeln."
        besitzer == erwerber -> "Verkäufer und Erwerber müssen verschieden sein."
        handelsgut is HandelsgutAuswahl.Rohstoff && handelnder != null &&
            handelnder != besitzer?.name && handelnder != erwerber?.name ->
            "$handelnder muss als Verkäufer oder Erwerber beteiligt sein."
        handelsgut is HandelsgutAuswahl.Rohstoff && (mengeWert == null || mengeWert <= 0) ->
            "Die Menge muss größer als 0 sein."
        preisWert == null || preisWert <= 0 -> "Der Gesamtpreis muss größer als 0 sein."
        else -> null
    }
    LaunchedEffect(besitzer, erwerber, handelsgut, menge, gesamtpreis) {
        beiZustandAenderung(
            HandelsFormularZustand(
                besitzer = besitzer?.name,
                erwerber = erwerber?.name,
                gegenstandArt = if (handelsgut is HandelsgutAuswahl.Rohstoff) "ROHSTOFF" else "ANLEIHE",
                gegenstand = when (val auswahl = handelsgut) {
                    is HandelsgutAuswahl.Rohstoff -> auswahl.rohstoff.name
                    is HandelsgutAuswahl.AnleiheWert ->
                        "${auswahl.anleihe.emittiert}:${auswahl.anleihe.schuldiger.name}"
                },
                menge = mengeWert,
                gesamtpreis = preisWert,
            ),
        )
    }

    val formular: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                if (beiAnleihen != null) androidx.compose.material3.TextButton(onClick = beiAnleihen) { Text("Anleihen verwalten") }
                Text("Laufende Runde: ${aktuelleRunde + 1}")
                PersonenAuswahl("Verkäufer", personen, besitzer) { neuerBesitzer ->
                    besitzer = neuerBesitzer
                    val ausgewaehlteAnleihe = handelsgut as? HandelsgutAuswahl.AnleiheWert
                    if (ausgewaehlteAnleihe != null &&
                        ausgewaehlteAnleihe.anleihe.aktuellerBesitzer != neuerBesitzer
                    ) {
                        handelsgut = HandelsgutAuswahl.Rohstoff(Rohstoffe.entries.first())
                    }
                    if (handelsgut is HandelsgutAuswahl.Rohstoff) {
                        if (neuerBesitzer !in rohstoffPersonen) {
                            besitzer = rohstoffPersonen.firstOrNull()
                        }
                        if (erwerber !in rohstoffPersonen || erwerber == besitzer) {
                            erwerber = rohstoffPersonen.firstOrNull { person -> person != besitzer }
                        }
                    }
                }
                PersonenAuswahl("Erwerber", personen, erwerber) { erwerber = it }
                HandelsgutAuswahlFeld(
                    auswahl = handelsgut,
                    handelbareAnleihen = if (beiAnleihen == null) handelbareAnleihen else emptyList(),
                    onSelect = { neueAuswahl ->
                        handelsgut = neueAuswahl
                        val erlaubtePersonen = when (neueAuswahl) {
                            is HandelsgutAuswahl.Rohstoff -> rohstoffPersonen
                            is HandelsgutAuswahl.AnleiheWert -> anleihePersonen
                        }
                        besitzer = when (neueAuswahl) {
                            is HandelsgutAuswahl.Rohstoff ->
                                besitzer?.takeIf { person -> person in erlaubtePersonen }
                                    ?: erlaubtePersonen.firstOrNull()
                            is HandelsgutAuswahl.AnleiheWert ->
                                neueAuswahl.anleihe.aktuellerBesitzer
                        }
                        if (erwerber !in erlaubtePersonen || erwerber == besitzer) {
                            erwerber = erlaubtePersonen.firstOrNull { person -> person != besitzer }
                        }
                    },
                )
                if (handelsgut is HandelsgutAuswahl.Rohstoff) {
                    Zahlenfeld("Menge (Stk)", menge) { menge = it }
                }
                Zahlenfeld("Gesamtpreis (ℳ)", gesamtpreis) { gesamtpreis = it }
                letzterMarktpreis?.let { marktpreis ->
                    val bezug = if (handelsgut is HandelsgutAuswahl.Rohstoff) " je Stück" else ""
                    Text(
                        text = "Letzter Marktpreis: ${marktpreis.zuMark()}$bezug",
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    AbweichungsText(
                        label = "Abweichung im Vertrag",
                        abweichung = marktpreisabweichung,
                    )
                }
                Text(
                    text = if (handelsgut is HandelsgutAuswahl.Rohstoff) {
                        "Der Handel wird in der laufenden Runde bezahlt. " +
                            "Der daraus berechnete Rohstoffpreis gilt ab der Folgerunde."
                    } else {
                        "Die Anleihe wechselt mit der Zahlung in der laufenden Runde den Besitzer."
                    },
                    modifier = Modifier.padding(top = 12.dp),
                )
                fehler?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
    }
    var anleihePruefen by rememberSaveable { mutableStateOf(false) }
    val papier = (handelsgut as? HandelsgutAuswahl.AnleiheWert)?.anleihe
    if (anleihePruefen && papier != null && preisWert != null && fehler == null) {
        val von = requireNotNull(besitzer)
        val an = requireNotNull(erwerber)
        AnleiheUnterzeichnen(papier.blatt(), von.takeUnless { it == Geschäftsbank }?.name,
            an.takeUnless { it == Geschäftsbank }?.name, Geld.mark(preisWert.toLong()), false,
            { anleihePruefen = false }) { _, v, k ->
            anleihePruefen = false
            onCreateAnleihe(Anleihenhandel(von, an, papier.anleihe, preisWert.toZahlungsmittel(),
                AnleiheUnterschriften(v, k)))
        }
    }
    val vertrag = handelsgut is HandelsgutAuswahl.Rohstoff &&
        besitzer?.name in vertragsParteien && erwerber?.name in vertragsParteien
    val speichern: @Composable () -> Unit = {
            Button(
                enabled = fehler == null,
                onClick = {
                    when (val auswahl = handelsgut) {
                        is HandelsgutAuswahl.Rohstoff -> onCreateRohstoff(
                            RohstoffHandel(
                                besitzer = requireNotNull(besitzer),
                                erwerber = requireNotNull(erwerber),
                                betrag = requireNotNull(preisWert).toZahlungsmittel(),
                                anzahl = requireNotNull(mengeWert),
                                rohstoff = auswahl.rohstoff,
                            )
                        )
                        is HandelsgutAuswahl.AnleiheWert -> anleihePruefen = true
                    }
                },
            ) { Text(if (vertrag) "Vertrag prüfen" else "Speichern") }
    }
    if (alsDialog) {
        SpielHinweis(
            onDismissRequest = onDismiss,
            title = { RegelwerkDialogTitel("Handel erfassen", when { handelsgut is HandelsgutAuswahl.AnleiheWert -> RegelwerkAbschnitt.ANLEIHEN; besitzer == Ausland || erwerber == Ausland -> RegelwerkAbschnitt.AUSSENHANDEL; else -> RegelwerkAbschnitt.HANDEL }) },
            text = formular,
            confirmButton = speichern,
            dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        )
    } else {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f, fill = false)) { formular() }
            Box(Modifier.fillMaxWidth().padding(top = 8.dp)) { speichern() }
        }
    }
}

@Composable
fun AnleiheDialog(
    spiel: Spiel,
    aktuellerSpielerName: String,
    onDismiss: () -> Unit,
    onCreate: (Anleihenhandel) -> Unit,
    alsDialog: Boolean = true,
    initialerNennwert: Int? = null,
    initialerZins: Int? = null,
    initialeLaufzeit: Int? = null,
    bankzustand: SpielZustand? = null,
    nennwertText: String? = null,
    zinsText: String? = null,
    beiEmission: ((List<String>, SpielAktion.AnleiheEmittieren) -> Unit)? = null,
    beiUebertragung: ((List<String>, SpielEreignis) -> Unit)? = null,
    beiZustandAenderung: (AnleiheFormularZustand) -> Unit = {},
) {
    val aktuellerSpieler = remember(spiel.spielerListe, aktuellerSpielerName) {
        spiel.spielerListe.firstOrNull { spieler -> spieler.name == aktuellerSpielerName }
    }
    val personen = remember(spiel.spielerListe) {
        spiel.spielerListe.map { it as JuristischePerson } + Geschäftsbank
    }
    val bots = bankzustand?.spieler.orEmpty().filter { it.steuerung == SpielerSteuerung.BOT }.map { it.name }
    val moeglicheKaeufer = remember(personen, aktuellerSpieler, bots) {
        personen.filter { person -> person != aktuellerSpieler && person.name !in bots }
    }
    val aktuelleRunde = (spiel.aktuelleRunde - 1).coerceAtLeast(0)
    val anleihen = spiel.anleihen
    val auswahlOptionen = remember(anleihen, aktuellerSpieler, spiel.aktuellerZeitpunkt, bankzustand, beiUebertragung != null) {
        if (aktuellerSpieler == null) {
            emptyList()
        } else if (bankzustand != null && beiUebertragung != null) {
            val ich = bankzustand.spieler.firstOrNull { it.name == aktuellerSpieler.name }?.id
            val namen = bankzustand.spieler.associate { it.id to it.name }
            listOf(AnleiheAuswahl(AnleiheVorgang.EMISSION)) + bankzustand.anleihen.values.mapNotNull { papier ->
                val konto = AnleihenAuswertung.besitzer(bankzustand, papier.id)
                val inhaber = when (konto) {
                    KontoId.Bank -> Geschäftsbank
                    is KontoId.Spieler -> personen.firstOrNull { it.name == namen[konto.id] && it.name !in bots }
                    else -> null
                } ?: return@mapNotNull null
                val art = when {
                    inhaber == aktuellerSpieler -> AnleiheVorgang.VERKAUF
                    papier.emittent == ich && bankzustand.rundenzähler < papier.faelligkeitsRunde -> AnleiheVorgang.RUECKKAUF
                    else -> return@mapNotNull null
                }
                AnleiheAuswahl(art, papier = papier.blatt(namen[papier.emittent] ?: papier.emittent.wert), besitzer = inhaber)
            }
        } else {
            val handelbareAnleihen = anleihen.filter { eintrag ->
                spiel.erhalteAnleiheStatus(eintrag) == AnleiheStatus.OFFEN &&
                    aktuelleRunde !in eintrag.handelsverlauf
            }
            listOf(AnleiheAuswahl(AnleiheVorgang.EMISSION)) +
                handelbareAnleihen
                    .filter { eintrag -> eintrag.aktuellerBesitzer == aktuellerSpieler }
                    .map { eintrag -> AnleiheAuswahl(AnleiheVorgang.VERKAUF, eintrag) } +
                handelbareAnleihen
                    .filter { eintrag ->
                        eintrag.schuldiger == aktuellerSpieler &&
                            eintrag.aktuellerBesitzer != aktuellerSpieler
                    }
                    .map { eintrag -> AnleiheAuswahl(AnleiheVorgang.RUECKKAUF, eintrag) }
        }
    }
    var auswahlIndex by rememberSaveable(aktuellerSpielerName) { mutableStateOf(0) }
    val auswahl = auswahlOptionen.getOrNull(auswahlIndex)
    var auswahlGeoeffnet by remember { mutableStateOf(false) }
    var erwerberName by rememberSaveable(aktuellerSpielerName) { mutableStateOf(Geschäftsbank.name) }
    val erwerber = moeglicheKaeufer.firstOrNull { it.name == erwerberName }
    var nennwert by rememberSaveable { mutableStateOf(nennwertText ?: initialerNennwert?.toString().orEmpty()) }
    var zins by rememberSaveable { mutableStateOf(zinsText ?: initialerZins?.toString() ?: "0") }
    var preis by rememberSaveable { mutableStateOf("") }
    var laufzeit by rememberSaveable { mutableStateOf(initialeLaufzeit?.toString() ?: "1") }

    val vorgang = auswahl?.vorgang ?: AnleiheVorgang.EMISSION
    val ausgewaehlteAnleihe = auswahl?.papier
    val verkaeufer = when (vorgang) {
        AnleiheVorgang.EMISSION,
        AnleiheVorgang.VERKAUF -> aktuellerSpieler
        AnleiheVorgang.RUECKKAUF -> auswahl?.besitzer
    }
    val kaeufer = when (vorgang) {
        AnleiheVorgang.EMISSION,
        AnleiheVorgang.VERKAUF -> erwerber
        AnleiheVorgang.RUECKKAUF -> aktuellerSpieler
    }
    val centgenau = bankzustand != null && beiEmission != null
    val nominal = runCatching { geldEingabe(nennwert) }.getOrNull()?.takeIf { it > Geld.NULL }
    val zahlung = runCatching { geldEingabe(zins) }.getOrNull()
    val punkte = if (nominal != null && zahlung != null)
        (zahlung.centWert * 10_000.toBigInteger() / nominal.centWert).takeIf { it.bitLength() <= 31 }?.toInt()
        else null
    val nennwertWert = nennwert.toIntOrNull()
    val zinsWert = zins.toIntOrNull()
    val preisWert = if (vorgang == AnleiheVorgang.EMISSION) {
        nennwertWert
    } else {
        preis.toIntOrNull()
    }
    val bankRueckkauf = vorgang == AnleiheVorgang.RUECKKAUF && verkaeufer == Geschäftsbank
    val handelspreis = when {
        bankRueckkauf -> ausgewaehlteAnleihe?.nennwert
        ausgewaehlteAnleihe?.nummer != null -> runCatching { geldEingabe(preis) }.getOrNull()
        else -> preisWert?.let { Geld.mark(it.toLong()) }
    }
    val laufzeitWert = laufzeit.toIntOrNull()
    val rueckkaufGeld = if (vorgang == AnleiheVorgang.RUECKKAUF && bankzustand != null)
        bankzustand.aktiverSpieler?.let { bankzustand.frei(it).geld } else null
    val bankkauf = kaeufer == Geschäftsbank && vorgang != AnleiheVorgang.RUECKKAUF
    val emittent = ausgewaehlteAnleihe?.emittent ?: aktuellerSpieler?.name
    val angebote = if (bankkauf) bankangeboteFuerDialog(bankzustand, emittent) else null
    val freiePlaetze = remember(angebote) {
        angebote?.filter { it.frei > 0 }?.groupBy { it.maxLaufzeit }
            ?.mapValues { (_, banken) -> banken.sumOf { it.frei } }
    }
    val dauer = ausgewaehlteAnleihe?.laufzeit ?: laufzeitWert
    val anleiheZinssatz = when (vorgang) {
        AnleiheVorgang.EMISSION -> if (
            nominal != null && zahlung != null
        ) {
            zahlung.centWert.toDouble() / nominal.centWert.toDouble() * 100.0
        } else {
            null
        }
        AnleiheVorgang.VERKAUF,
        AnleiheVorgang.RUECKKAUF -> ausgewaehlteAnleihe?.let { eintrag ->
            val nennwert = eintrag.nennwert.centWert.toDouble()
            if (nennwert == 0.0) null else eintrag.zins.centWert.toDouble() / nennwert * 100.0
        }
    }
    val leitzins = spiel.leitzinssatz(aktuelleRunde)?.toDouble()
    val leitzinsabweichung = relativeProzentabweichung(
        aktuellerWert = anleiheZinssatz,
        referenzwert = leitzins,
    )
    val fehler = when {
        aktuellerSpieler == null || auswahl == null -> "Der aktive Spieler ist nicht verfügbar."
        verkaeufer == null || kaeufer == null -> "Es sind keine passenden Beteiligten vorhanden."
        verkaeufer == kaeufer -> "Verkäufer und Käufer müssen verschieden sein."
        vorgang == AnleiheVorgang.EMISSION && (nominal == null || !centgenau && nennwertWert == null) ->
            "Der Nennwert muss größer als 0 sein."
        vorgang == AnleiheVorgang.EMISSION && (zahlung == null || !centgenau && zinsWert == null) ->
            "Der Zins darf nicht negativ sein."
        vorgang == AnleiheVorgang.EMISSION && punkte == null -> "Der Zinssatz ist zu groß."
        vorgang != AnleiheVorgang.EMISSION && (handelspreis == null || handelspreis <= Geld.NULL) -> "Der Preis muss größer als 0 sein."
        rueckkaufGeld != null && handelspreis != null && rueckkaufGeld < handelspreis ->
            "Für den Rückkauf fehlen ${(handelspreis - rueckkaufGeld).zuMarkString()}."
        vorgang == AnleiheVorgang.EMISSION && (laufzeitWert == null || laufzeitWert <= 0) ->
            "Die Laufzeit muss größer als 0 sein."
        freiePlaetze != null && freiePlaetze.isEmpty() -> "Kein freier Geschäftsbankplatz."
        freiePlaetze != null && dauer != null && freiePlaetze.keys.none { it >= dauer } ->
            "Die verfügbaren Geschäftsbanken erlauben höchstens ${freiePlaetze.keys.max()} Runden."
        else -> null
    }
    LaunchedEffect(aktuellerSpieler, nennwert, zins, laufzeit) {
        beiZustandAenderung(
            AnleiheFormularZustand(
                emittent = aktuellerSpieler?.name,
                nennwert = nennwertWert,
                zins = zinsWert,
                nennwertText = nennwert,
                zinsText = zins,
                laufzeit = laufzeitWert,
            ),
        )
    }

    val formular: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text("Runde: ${aktuelleRunde + 1}")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    OutlinedButton(
                        onClick = { auswahlGeoeffnet = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Emittent: ${aktuellerSpieler?.name ?: "–"}\n" +
                                (auswahl?.bezeichnung() ?: "Keine Anleihe verfügbar")
                        )
                    }
                    SpielAuswahlmenue(
                        expanded = auswahlGeoeffnet,
                        onDismissRequest = { auswahlGeoeffnet = false },
                    ) {
                        // DropdownMenu fragt intrinsische Maße ab; die Lazy-Liste braucht feste Grenzen.
                        LazyColumn(Modifier.width(360.dp).height(minOf(400.dp, (auswahlOptionen.size * 72f).dp))) {
                            items(auswahlOptionen, contentType = { "anleihe" }) { option ->
                                DropdownMenuItem(
                                    text = { Text(option.bezeichnung()) },
                                    onClick = {
                                        auswahlIndex = auswahlOptionen.indexOf(option)
                                        erwerberName = Geschäftsbank.name
                                        auswahlGeoeffnet = false
                                    },
                                )
                            }
                        }
                    }
                }

                when (vorgang) {
                    AnleiheVorgang.EMISSION -> {
                        PersonenAuswahl("Erster Erwerber", moeglicheKaeufer, erwerber) {
                            erwerberName = it.name
                        }
                        Zahlenfeld("Sondervermögen / Nennwert (ℳ)", nennwert, dezimal = centgenau) { nennwert = it }
                        Zahlenfeld("Unvermögen / Zahlung je Runde (ℳ)", zins, dezimal = centgenau) { zins = it }
                        Zahlenfeld("Laufzeit (Runden)", laufzeit) { laufzeit = it }
                        Text(
                            text = "Zinsen ab der nächsten Runde. Nach der letzten Zinsrunde wird der Nennwert fällig.",
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                    AnleiheVorgang.VERKAUF,
                    AnleiheVorgang.RUECKKAUF -> {
                        val eintrag = ausgewaehlteAnleihe
                        Text("Schuldiger: ${eintrag?.emittent ?: "–"}")
                        Text("Aktueller Besitzer: ${auswahl?.besitzer?.name ?: "–"}")
                        Text("Nennwert: ${eintrag?.nennwert?.zuMarkString() ?: "–"}")
                        Text("Zins je Runde: ${eintrag?.zins?.zuMarkString() ?: "–"}")
                        if (vorgang == AnleiheVorgang.VERKAUF) {
                            PersonenAuswahl("Käufer", moeglicheKaeufer, erwerber) { erwerberName = it.name }
                        } else {
                            Text("Rückkäufer: ${aktuellerSpieler?.name ?: "–"}")
                        }
                        if (bankRueckkauf) {
                            Text("Vorzeitiger Rückkauf zum Nennwert · ${eintrag?.nennwert?.zuMarkString()}")
                        } else Zahlenfeld(
                            if (vorgang == AnleiheVorgang.VERKAUF) {
                                "Verkaufspreis (ℳ)"
                            } else {
                                "Rückkaufpreis (ℳ)"
                            },
                            preis, dezimal = eintrag?.nummer != null,
                        ) { preis = it }
                    }
                }
                Text(
                    text = "Anleihezins: ${anleiheZinssatz?.let(::prozentwertText) ?: "–"}",
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (!freiePlaetze.isNullOrEmpty()) {
                    Text("Freie Bankplätze · " + freiePlaetze.entries.joinToString(" · ") { (grenze, anzahl) ->
                        "$anzahl × bis $grenze Runden"
                    })
                }
                Text("Leitzins: ${leitzins?.let(::prozentwertText) ?: "–"}")
                AbweichungsText(
                    label = "Abweichung zum Leitzins",
                    abweichung = leitzinsabweichung,
                )
                fehler?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
    }
    var pruefen by rememberSaveable { mutableStateOf(false) }
    if (pruefen && fehler == null) {
        val von = requireNotNull(verkaeufer)
        val an = requireNotNull(kaeufer)
        val emission = vorgang == AnleiheVorgang.EMISSION
        val blatt = ausgewaehlteAnleihe ?: AnleiheBlatt(von.name, requireNotNull(nominal),
            requireNotNull(zahlung), requireNotNull(laufzeitWert))
        val betrag = if (emission) blatt.nennwert else requireNotNull(handelspreis)
        AnleiheUnterzeichnen(blatt, von.takeUnless { it == Geschäftsbank }?.name,
            an.takeUnless { it == Geschäftsbank }?.name, betrag, emission, { pruefen = false }) { e, v, k ->
            pruefen = false
            val zeichen = AnleiheUnterschriften(v, k)
            fun id(name: String) = requireNotNull(bankzustand).spieler.single { it.name == name }.id
            fun konto(person: JuristischePerson) = if (person == Geschäftsbank) KontoId.Bank else KontoId.Spieler(id(person.name))
            val namen = listOf(von.name, an.name)
            when {
                emission && bankzustand != null && beiEmission != null -> beiEmission(namen,
                    SpielAktion.AnleiheEmittieren(id(von.name), blatt.nennwert, requireNotNull(punkte),
                        blatt.laufzeit, blatt.zins, konto(an), zeichnung = AnleiheZeichnung(e, zeichen)))
                blatt.nummer != null && beiUebertragung != null -> {
                    val nr = AnleiheId(blatt.nummer)
                    val ereignis = if (vorgang == AnleiheVorgang.RUECKKAUF)
                        SpielEreignis.AnleiheFreiwilligZurueckgekauft(nr, id(an.name), betrag, zeichen)
                    else SpielEreignis.AnleiheVerkauft(nr, id(von.name), konto(an), betrag, an == Geschäftsbank, zeichen)
                    beiUebertragung(namen, ereignis)
                }
                else -> {
                    val papier = auswahl?.anleihe?.anleihe ?: Anleihe(von, requireNotNull(nennwertWert).toZahlungsmittel(),
                        requireNotNull(zinsWert).toZahlungsmittel(), blatt.laufzeit)
                    val summe = if (bankRueckkauf) papier.sondervermögen else requireNotNull(preisWert).toZahlungsmittel()
                    onCreate(Anleihenhandel(von, an, papier, summe, zeichen, e))
                }
            }
        }
    }
    val speichern: @Composable () -> Unit = {
        Button(enabled = fehler == null, onClick = { pruefen = true }) { Text("Speichern") }
    }
    if (alsDialog) {
        SpielHinweis(
            onDismissRequest = onDismiss,
            title = { RegelwerkDialogTitel("Anleihe erfassen", RegelwerkAbschnitt.ANLEIHEN) },
            text = formular,
            confirmButton = speichern,
            dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        )
    } else {
        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f, fill = false)) { formular() }
            Box(Modifier.fillMaxWidth().padding(top = 8.dp)) { speichern() }
        }
    }
}

@Composable
private fun PersonenAuswahl(
    label: String,
    optionen: List<JuristischePerson>,
    auswahl: JuristischePerson?,
    onSelect: (JuristischePerson) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("$label: ${auswahl?.name ?: "–"}")
        }
        SpielAuswahlmenue(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            optionen.forEach { person ->
                DropdownMenuItem(
                    text = { Text(person.name) },
                    onClick = {
                        onSelect(person)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun HandelsgutAuswahlFeld(
    auswahl: HandelsgutAuswahl,
    handelbareAnleihen: List<AnleiheAnzeige>,
    onSelect: (HandelsgutAuswahl) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Handelsgut: ${auswahl.bezeichnung()}")
        }
        SpielAuswahlmenue(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            LazyColumn(Modifier.width(360.dp).height(400.dp)) {
                item(key = "rohstoffe") {
                    DropdownMenuItem(
                        text = { Text("Rohstoffe", fontWeight = FontWeight.Bold) },
                        enabled = false,
                        onClick = {},
                    )
                }
                items(Rohstoffe.entries.toList(), key = { "rohstoff:${it.name}" }, contentType = { "rohstoff" }) { rohstoff ->
                    DropdownMenuItem(
                        text = { Text(rohstoff.str) },
                        onClick = {
                            onSelect(HandelsgutAuswahl.Rohstoff(rohstoff))
                            expanded = false
                        },
                    )
                }
                if (handelbareAnleihen.isNotEmpty()) {
                    item(key = "anleihen") {
                        DropdownMenuItem(
                            text = { Text("Anleihen", fontWeight = FontWeight.Bold) },
                            enabled = false,
                            onClick = {},
                        )
                    }
                    itemsIndexed(handelbareAnleihen, key = { index, _ -> "anleihe:$index" }, contentType = { _, _ -> "anleihe" }) { _, anleihe ->
                        DropdownMenuItem(
                            text = { Text(HandelsgutAuswahl.AnleiheWert(anleihe).bezeichnung()) },
                            onClick = {
                                onSelect(HandelsgutAuswahl.AnleiheWert(anleihe))
                                expanded = false
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Zahlenfeld(
    label: String,
    wert: String,
    dezimal: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = wert,
        onValueChange = { neu ->
            if (if (dezimal) neu.matches(Regex("[0-9]*([,.][0-9]{0,2})?")) else neu.all(Char::isDigit)) onValueChange(neu)
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = if (dezimal) KeyboardType.Decimal else KeyboardType.Number),
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}
