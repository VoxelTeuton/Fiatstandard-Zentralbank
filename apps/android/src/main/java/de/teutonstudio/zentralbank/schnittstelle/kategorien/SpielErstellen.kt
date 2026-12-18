package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenKatalog
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.start.SpielVorlagen
import de.teutonstudio.zentralbank.schnittstelle.eingabe.SpielerEinrichtung
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielanlageSeite.*
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import de.teutonstudio.zentralbank.spielbrett.Spielbrett3D
import de.teutonstudio.zentralbank.spielbrett.zu3DModell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun Gruendungswahl(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(selected, onClick, label, modifier, colors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    ))
}

@Composable
internal fun SpielErstellen(
    entwurf: SpielanlageEntwurf,
    nachAbbruch: () -> Unit,
    erstelleSpiel: (Spiel, (Boolean) -> Unit) -> Unit,
    nachAbschluß: () -> Unit,
) {
    LaunchedEffect(entwurf.seite) {
        if (entwurf.seite == FERTIG) nachAbschluß()
    }
    PartieEinrichtung(entwurf, nachAbbruch) { karte ->
        erstelleSpiel(entwurf.spielDaten(karte), entwurf::abgeschlossen)
    }
}

@Composable
internal fun PartieEinrichtung(
    entwurf: SpielanlageEntwurf,
    nachAbbruch: () -> Unit,
    fehler: String? = null,
    starten: (KartenVorlage) -> Unit,
) {
    val seite = entwurf.seite
    val wlan = entwurf.gastgeber != null
    val wartet = seite == WIRD_ANGELEGT || seite == FERTIG
    val detail = seite == KARTENWAHL || seite == AUSSTATTUNG || seite == WIRTSCHAFT
    val zurueck = { if (seite == SPIELER) nachAbbruch() else entwurf.zurueck() }
    BackHandler { zurueck() }

    // Nur den Vorschlag laden. Die komplette Sammlung wird erst bei "Karte ändern" benötigt.
    val datei = entwurf.vorschlagDatei
    var ladefehler by remember(datei) { mutableStateOf(false) }
    LaunchedEffect(datei, ladefehler) {
        if (datei != null && !ladefehler && entwurf.karte == null) {
            try {
                entwurf.vorgeschlagen(withContext(Dispatchers.IO) { KartenRessourcen.vorlage(datei) })
            } catch (abbruch: CancellationException) {
                throw abbruch
            } catch (_: Exception) {
                ladefehler = true
            }
        }
    }

    val titel = when (seite) {
        SPIELER -> if (wlan) "1 von 2 · Gastgeber" else "1 von 2 · Spieler"
        KARTENWAHL -> "Karte ändern"
        AUSSTATTUNG -> "Startausstattung"
        WIRTSCHAFT -> "Wirtschaft"
        else -> "2 von 2 · Karte und Start"
    }
    val aktiv = when (seite) {
        SPIELER -> entwurf.spielerGueltig
        START -> entwurf.karte != null
        KARTENWAHL -> entwurf.kartenEntwurf != null
        AUSSTATTUNG -> true
        WIRTSCHAFT -> entwurf.wirtschaftEntwurf.fehler == null
        else -> false
    }
    Column(Modifier.fillMaxSize().background(blattFarben.grund).imePadding().padding(horizontal = 12.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (this@BoxWithConstraints.maxWidth >= 630.dp * LocalDensity.current.fontScale) {
                    MarkSiegel(klein = true)
                    Text(if (wlan) "Netzwerkpartie" else "Partie gründen", Modifier.weight(1f),
                        color = Elfenbein, style = MaterialTheme.typography.titleLarge)
                }
                Text(titel, color = Gold, style = MaterialTheme.typography.titleMedium)
            }
        }
        if (!detail) LinearProgressIndicator(progress = { if (seite == SPIELER) .5f else 1f },
            color = Gold, trackColor = Elfenbein.copy(alpha = .16f), modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Leseblatt(Modifier.weight(1f).fillMaxWidth()) {
            if (fehler != null && seite == START) {
                Text(fehler, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
            }
            when (seite) {
                SPIELER -> SpielerEinrichtung(entwurf)
                START -> KarteUndStart(entwurf, ladefehler) { ladefehler = false }
                KARTENWAHL -> KartenAuswahl(entwurf.kartenEntwurf, { entwurf.kartenEntwurf = it })
                AUSSTATTUNG -> StartausstattungBearbeiten(entwurf)
                WIRTSCHAFT -> WirtschaftBearbeiten(entwurf)
                WIRD_ANGELEGT, FERTIG -> Column(Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                    CircularProgressIndicator()
                    Text(if (wlan) "Lobby wird geöffnet …" else "Spiel wird erstellt …")
                }
            }
        }
        if (!wartet) {
            if (seite == SPIELER && !aktiv) {
                Text(if (wlan) "Lobbyname, Spielername und Passwort ausfüllen." else "Bitte die Spielernamen prüfen.",
                    Modifier.padding(top = 6.dp), color = Gold, style = MaterialTheme.typography.bodyMedium)
            }
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                SpielTaste(if (detail) "Abbrechen" else "Zurück", Zeichen.Zurueck, beiKlick = zurueck)
                val aktion = when {
                    detail -> "Übernehmen"
                    seite == SPIELER -> "Weiter"
                    wlan -> "Lobby öffnen"
                    else -> "Partie starten"
                }
                SpielTaste(aktion, if (detail) Zeichen.Ende else Zeichen.Weiter, betont = true, aktiv = aktiv) {
                    when (seite) {
                        SPIELER -> entwurf.weiter()
                        START -> entwurf.starten(starten)
                        else -> entwurf.uebernehmen()
                    }
                }
            }
        }
    }
}

@Composable
private fun KarteUndStart(entwurf: SpielanlageEntwurf, ladefehler: Boolean, erneut: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val breit = maxWidth >= 850.dp * LocalDensity.current.fontScale && maxHeight >= 320.dp
        if (breit) {
            Row(Modifier.fillMaxSize()) {
                Startkarte(entwurf, ladefehler, erneut, Modifier.weight(1.35f).fillMaxHeight())
                Zusammenfassung(entwurf, Modifier.weight(1f).verticalScroll(rememberScrollState()))
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Startkarte(entwurf, ladefehler, erneut, Modifier.fillMaxWidth().height(this@BoxWithConstraints.maxWidth.coerceIn(260.dp, 420.dp)))
                Zusammenfassung(entwurf, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Startkarte(entwurf: SpielanlageEntwurf, ladefehler: Boolean, erneut: () -> Unit, modifier: Modifier) {
    val karte = entwurf.karte
    Column(modifier.background(blattFarben.auswahl).padding(14.dp)) {
        val stufe = karte?.let { KartenKatalog.aufloesung(it.id) }
        val familie = karte?.let { KartenKatalog.familie(it.id) }
        Text(if (stufe != null && familie != null) "${familie.titel} · ${stufe.titel}" else karte?.name ?: "Spielkarte",
            style = MaterialTheme.typography.titleLarge)
        Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            when {
                karte != null -> Spielbrett3D(remember(karte) { karte.zu3DModell() }, statischeVorschau = true)
                ladefehler -> TextButton(onClick = erneut) { Text("Karte konnte nicht geladen werden. Erneut versuchen") }
                else -> CircularProgressIndicator()
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stufe?.empfehlung ?: if (karte == null) "" else "Eigene Karte",
                style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { entwurf.bearbeiten(KARTENWAHL) }) { Text("Karte ändern") }
        }
    }
}

@Composable
private fun Zusammenfassung(entwurf: SpielanlageEntwurf, modifier: Modifier) {
    val host = entwurf.gastgeber
    val bots = entwurf.aktivePlaetze.count { it.botProfil != null }
    val menschen = entwurf.spieleranzahl - bots
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Startabschnitt(if (host == null) "Spieler" else "Gastgeber", Zeichen.Spieler,
            if (host != null) "${host.name.trim()} · ${host.lobbyName.trim()}\nBis zu ${entwurf.spieleranzahl} Spieler"
            else listOfNotNull(
                if (menschen == 0) null else if (menschen == 1) "1 Mensch" else "$menschen Menschen",
                if (bots == 0) null else if (bots == 1) "1 Bot" else "$bots Bots",
            ).joinToString(" · "), "spieler_aendern", entwurf::zurueck)
        if (host != null) {
            var offen by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { offen = true }) { Text("Spielvorlage · ${host.vorlage.name}") }
                SpielAuswahlmenue(expanded = offen, onDismissRequest = { offen = false }) {
                    SpielVorlagen.alle.forEach { vorlage ->
                        DropdownMenuItem(text = { Text(vorlage.name) }, onClick = { host.vorlage = vorlage; offen = false })
                    }
                }
            }
        }
        HorizontalDivider()
        Startabschnitt("Startausstattung", Zeichen.Lager, entwurf.ausstattung.kurztext(host != null), "ausstattung_aendern") {
            entwurf.bearbeiten(AUSSTATTUNG)
        }
        HorizontalDivider()
        val wirtschaft = entwurf.wirtschaft
        val anzahl = wirtschaft.warenkorb.count { it.value > 0 }
        val abweichend = wirtschaft.weichtVomStandardAb()
        Startabschnitt("Wirtschaft", Zeichen.Finanzen,
            "Leitzins ${wirtschaft.leitzins} % · Inflationsziel ${wirtschaft.ziel} %\n" +
                "Warenkorb mit $anzahl ${if (anzahl == 1) "Rohstoff" else "Rohstoffen"}" +
                if (abweichend) " · Angepasst" else "", "wirtschaft_aendern") {
            entwurf.bearbeiten(WIRTSCHAFT)
        }
        if (host != null) Text("Der Spielstand entsteht, wenn alle bereit sind und du in der Lobby startest.",
            style = MaterialTheme.typography.bodySmall)
    }
}

private fun Startausstattung.kurztext(wlan: Boolean): String {
    val teile = gebaeude.gemeinsam
    val linien = teile[BauteilTyp.EISENBAHNLINIE] ?: 0
    val weitere = teile.filterKeys { it != BauteilTyp.EISENBAHNLINIE && it != BauteilTyp.HAUPTBAHNHOF }
    return listOf(
        if (geld.jeSpieler) "Geld je Spieler" else "${geld.gemeinsam.alsDezimaltext()} Mark",
        if (rohstoffe.jeSpieler) "Rohstoffe je Spieler" else rohstoffe.gemeinsam.entries
            .joinToString(" · ", limit = 3, truncated = "…") { (typ, menge) ->
                "$menge ${typ.zuRohstoffe().str.replaceFirstChar(Char::uppercase)}"
            }.ifEmpty { "Keine Startrohstoffe" },
        if (gebaeude.jeSpieler) "Gebäude je Spieler" else buildString {
            append("1 Hauptbahnhof · $linien ")
            append(if (linien == 1) "Eisenbahnlinie" else "Eisenbahnlinien")
            if (weitere.isNotEmpty()) append(" · ${weitere.values.sumOf { it.toLong() }} weitere Gebäude")
            if (wlan || weitere.keys.none { it.art == BauteilArt.WIRTSCHAFTSREGION }) {
                append(" · ${SpielVorlagen.FREIE_WIRTSCHAFTSEINHEITEN} freie Wirtschaftseinheiten")
            }
        },
    ).joinToString(" · ")
}

@Composable
private fun Startabschnitt(titel: String, zeichen: Zeichen, inhalt: String, tag: String, aendern: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Symbol(zeichen)
            Text(titel, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            TextButton(onClick = aendern, modifier = Modifier.testTag(tag).semantics {
                contentDescription = "$titel ändern"
            }) { Text("Ändern") }
        }
        Text(inhalt, style = MaterialTheme.typography.bodyMedium)
    }
}

@Preview(showBackground = true)
@Composable
private fun SpielErstellenPreview() {
    SpielErstellen(remember { SpielanlageEntwurf() }, {}, { _, _ -> }, {})
}
