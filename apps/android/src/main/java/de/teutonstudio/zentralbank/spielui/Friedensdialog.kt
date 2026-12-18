package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben

internal val LocalBelagerungen = compositionLocalOf<Map<KartenEcke, String>> { emptyMap() }
internal val LocalFriedensurkunde = compositionLocalOf<((String) -> Unit)?> { null }

internal fun belagerungsinfos(liste: List<Belagerung>, runde: Int, typ: (KartenEcke) -> EckGebaeudeTyp?) =
    liste.mapNotNull { b ->
        val gebaeude = typ(b.standort) ?: return@mapNotNull null
        val ziel = gebaeude.belagerungsRunden + b.zusatzRunden
        val rest = ziel - b.fortschrittRunden
        val ende = maxOf(runde, b.begonnenInRunde + 1) + rest
        b.standort to "Belagerung · ${b.fortschrittRunden}/$ziel · noch $rest volle Runden · Abschluss zu Beginn von Runde $ende"
    }.toMap()

internal fun beitrittshinweise(kriege: Collection<Konflikt>, id: SpielerId?, runde: Int): List<String> =
    kriege.flatMap { krieg ->
        krieg.sperren.filter { it.spieler == id && runde < it.freiAb }.map {
            val seite = if (it.seite == KriegsSeite.AGGRESSOREN) "Angreifer" else "Verteidiger"
            "${krieg.id.wert} · Wiederbeitritt als $seite ab Runde ${it.freiAb} (noch ${it.freiAb - runde} Runden)"
        }
    }

internal fun Kriegsurkunde.titel() = when (art) {
    Friedensart.MILITAERSIEG -> "Militärischer Sieg"
    Friedensart.UNENTSCHIEDEN -> "Unentschiedener Krieg"
    Friedensart.AUSTRITT -> "Austritt aus der Kriegsallianz"
    Friedensart.ANGEBOT -> "Belagerung gewonnen"
}

// Eine neue Fassung oder die erste Aufforderung zur Gegenzeichnung wird erneut zugestellt.
internal fun Kriegsurkunde.meldungFuer(id: SpielerId) =
    "${vertrag.id.wert}:$fassung:" + when {
        stand == Friedensstand.ABGELEHNT -> "abgelehnt"
        stand == Friedensstand.GEGENSTANDSLOS -> "erledigt"
        art != Friedensart.ANGEBOT || stand == Friedensstand.VOLLZOGEN -> "ergebnis"
        id == siege.first().sieger -> "angebot"
        stand == Friedensstand.ANGEBOTEN -> "antwort"
        else -> "meldung"
    }

private fun String.anzeigen() = lowercase().replaceFirstChar { it.uppercase() }
    .replace("Gross", "Groß").replace('_', ' ')

@Composable
internal fun Friedenspapier(u: Kriegsurkunde, archiv: AnleihenArchiv) {
    val v = u.vertrag
    fun namen(ids: Set<SpielerId>) = ids.sortedBy { it.wert }.joinToString(", ", transform = archiv::name)
    UrkundenPapier {
        Text("Runde ${u.runde}  ·  ${v.krieg.wert}  ·  ${v.id.wert}", style = MaterialTheme.typography.labelLarge)
        Text(u.titel(), style = MaterialTheme.typography.headlineMedium)
        for (s in u.siege) {
            Text("${s.typ.name.anzeigen()} (${s.standort.x}/${s.standort.y}) · ${s.dauer} volle Runden",
                style = MaterialTheme.typography.titleMedium)
            Text("${archiv.name(s.sieger)} hat die Belagerung gegen ${archiv.name(s.verteidiger)} gewonnen.")
            if (s.typ == EckGebaeudeTyp.HAUPTBAHNHOF) Text("Hauptbahnhof und Lagerbestände bleiben erhalten.")
            Text("Kriegsbeute · " + s.beute.entries.joinToString(" · ") { (r, q) ->
                "$q ${r.name.anzeigen()}"
            }.ifBlank { "Keine" })
        }
        HorizontalDivider(color = blattFarben.messing)
        Text(if (u.art == Friedensart.AUSTRITT) "Austrittsurkunde" else "Friedensvertrag",
            style = MaterialTheme.typography.titleLarge)
        if (u.art == Friedensart.AUSTRITT) {
            Text("${namen(v.ausscheidendeTeilnehmer)} scheidet ohne Reparationen aus dem Krieg aus. " +
                "Wiederbeitritt auf derselben Seite ab Runde ${u.runde + 15}.")
        } else {
            if (v.gewinner.isNotEmpty()) Text("Sieger · ${namen(v.gewinner)}")
            if (v.verlierer.isNotEmpty()) Text("Verlierer · ${namen(v.verlierer)}")
            if (v.unentschiedeneTeilnehmer.isNotEmpty()) Text("Ohne Reparationen · ${namen(v.unentschiedeneTeilnehmer)}")
        }
        val summe = v.schuldUebertragungen.fold(Geld.NULL) { total, anteil -> total + anteil.betrag }
        Text("Reparationen · ${summe.zuMarkString()}", style = MaterialTheme.typography.titleMedium)
        for (anteil in v.schuldUebertragungen) {
            Text("${archiv.name(anteil.verlierer)} übernimmt ${anteil.betrag.zuMarkString()} Anleiheschulden.")
        }
        for ((anleihe, glaeubiger) in u.forderungen) {
            val zins = anleihe.zinsBasispunkte
            Text("${archiv.name(anleihe.emittent)} an ${archiv.konto(glaeubiger)} · ${anleihe.nennwert.zuMarkString()} · " +
                "${zins / 100},${(zins % 100).toString().padStart(2, '0')} % · ${anleihe.laufzeitRunden} Runden")
        }
        HorizontalDivider(color = blattFarben.messing)
        Text(when (u.stand) {
            Friedensstand.ENTWURF -> "Entwurf · ${archiv.name(u.siege.first().sieger)} kann Frieden anbieten."
            Friedensstand.ANGEBOTEN -> "Angeboten · Der Frieden erfordert alle Unterschriften."
            Friedensstand.ABGELEHNT -> "Abgelehnt von ${u.abgelehntVon?.let(archiv::name)}. Der Krieg ging weiter."
            Friedensstand.GEGENSTANDSLOS -> "Dieses Angebot ist überholt."
            Friedensstand.VOLLZOGEN -> "Verbindlich seit Runde ${v.abgeschlossenInRunde}. Die Partie geht weiter."
        })
        if (u.fassung > 1) Text("Fassung ${u.fassung} · Die Konditionen wurden neu berechnet.")
        u.unterschriften.forEach { (id, zeichen) ->
            Text("Unterzeichnet · ${archiv.name(id)}")
            SignaturBild(zeichen)
        }
    }
}

@Composable
internal fun Friedensdialog(
    u: Kriegsurkunde,
    archiv: AnleihenArchiv,
    betrachter: SpielerId?,
    lokaleSpieler: Set<SpielerId>,
    antwort: (SpielAktion.KriegsurkundeBeantworten) -> Unit,
    schliessen: () -> Unit,
) {
    SpielVollbildDialog(u.titel(), schliessen, modifier = Modifier.testTag("friedensurkunde"),
        darstellung = Darstellung.DOKUMENT, mitNavigation = false, mitBestand = false) {
        key(u.vertrag.id.wert, u.fassung, betrachter?.wert) {
            val offen = if (betrachter == null) emptyList() else u.vertrag.beteiligteSpieler.filter {
                (it == betrachter || it in lokaleSpieler) && u.darfZeichnen(it)
            }
            var auswahl by rememberSaveable { mutableStateOf<String?>(null) }
            val id = offen.find { it.wert == auswahl } ?: offen.find { it == betrachter } ?: offen.firstOrNull()
            DokumentBereich({ Friedenspapier(u, archiv) }) {
                if (id != null) key(id.wert) {
                    var zeichen by rememberSaveable { mutableStateOf("") }
                    UrkundenPapier {
                        Text(if (u.offen) "Vertrag unterzeichnen" else "Ergebnis bestätigen",
                            style = MaterialTheme.typography.titleLarge)
                        Text(if (u.offen) "Bis zur letzten Zustimmung bleibt der Krieg bestehen."
                            else "Deine Unterschrift bestätigt das bereits verbindliche Ergebnis.")
                        Text("Unterschrift von ${archiv.name(id)}", style = MaterialTheme.typography.titleMedium)
                        for (andere in offen) if (andere != id) {
                            OutlinedButton(onClick = { auswahl = andere.wert }) {
                                Text("Weiter als ${archiv.name(andere)}")
                            }
                        }
                        VertragsUnterschriften(archiv.name(id), null, 0, zeichen) { zeichen = it }
                        Button(onClick = {
                            antwort(SpielAktion.KriegsurkundeBeantworten(id, u.vertrag.id, u.fassung, zeichen = zeichen))
                        }, enabled = Unterschrift.gueltig(zeichen)) {
                            Text(when (u.stand) {
                                Friedensstand.ENTWURF -> "Frieden anbieten"
                                Friedensstand.ANGEBOTEN -> "Frieden annehmen"
                                else -> "Ergebnis bestätigen"
                            })
                        }
                        if (u.offen) OutlinedButton(onClick = {
                            antwort(SpielAktion.KriegsurkundeBeantworten(id, u.vertrag.id, u.fassung, ablehnen = true))
                        }) { Text(if (u.stand == Friedensstand.ENTWURF) "Krieg fortsetzen" else "Ablehnen") }
                    }
                }
                OutlinedButton(onClick = schliessen) { Text("Zurück zum Spiel") }
            }
        }
    }
}
