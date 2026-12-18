package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp

internal enum class KatalogSzenario(val titel: String) {
    BELAGERUNG("Beispiel · Belagerung eines Bahnhofs"),
    WIRTSCHAFTSTRENNUNG("Beispiel · Wirtschaftstrennung"),
}

internal enum class KatalogTrennungsbeispiel(val titel: String) {
    SCHIENENBLOCKADE("Schienenblockade"),
    HAFENBLOCKADE("Hafenblockade"),
    ZWEI_HAEFEN("Hafen–Hafen"),
    BOHRINSELGRUPPE("Hafen–Bohrinselgruppe"),
}

internal enum class KatalogStrecke { DIREKT, UMWEG }

internal enum class KatalogStandortStatus(val titel: String) {
    ANGESCHLOSSEN("Angeschlossen"),
    ABGETRENNT("Abgetrennt"),
    BELAGERT("Belagert"),
    RUINE("Neutrale Ruine"),
    OHNE_FRACHTER("Ohne Frachter"),
    VERBUNDEN("Verbunden"),
}

internal data class KatalogSzenarioSchritt(
    val titel: String,
    val erklaerung: String,
    val blockiert: Set<KatalogStrecke>,
    val status: KatalogStandortStatus,
    val bestand: String = "",
    val volleRunden: Int? = null,
)

private val eineSperre = setOf(KatalogStrecke.DIREKT)
private val beideSperren = KatalogStrecke.entries.toSet()
private const val LETZTER_GEMEINSAMER_SCHRITT = 3

internal fun KatalogSzenario.schritte(
    sperreAufheben: Boolean = false,
    beispiel: KatalogTrennungsbeispiel = KatalogTrennungsbeispiel.SCHIENENBLOCKADE,
): List<KatalogSzenarioSchritt> = when (this) {
    KatalogSzenario.BELAGERUNG -> buildList {
        val dauer = EckGebaeudeTyp.BAHNHOF.belagerungsRunden
        add(KatalogSzenarioSchritt(
            "Eine Schiene bleibt frei",
            "Der erste feindliche Panzer blockiert die direkte Strecke. Über die andere angeschlossene Schiene erreicht der Bahnhof weiterhin den Hauptbahnhof.",
            eineSperre, KatalogStandortStatus.ANGESCHLOSSEN,
        ))
        add(KatalogSzenarioSchritt(
            "Die Belagerung beginnt",
            "In Runde 1 besetzt ein zweiter feindlicher Panzer am Bahnhof die letzte freie Zufahrt zum Hauptbahnhof. Der Standort ist jetzt belagert und der normale Ertrag fällt aus.",
            beideSperren, KatalogStandortStatus.BELAGERT, "Belagerungsbestand leer", volleRunden = 0,
        ))
        add(KatalogSzenarioSchritt(
            "Erster Rundenwechsel",
            "Der Wechsel schließt die angefangene Runde ab. Der Bahnhof ist weiter belagert. Der Zähler für volle Runden steht noch auf null.",
            beideSperren, KatalogStandortStatus.BELAGERT, "Belagerungsbestand leer", volleRunden = 0,
        ))
        add(KatalogSzenarioSchritt(
            "Die erste volle Runde zählt",
            "Die Kohlemine am Bahnhof hätte eine Kohle geliefert. Diese wird jetzt im Belagerungsbestand gesammelt.",
            beideSperren, KatalogStandortStatus.BELAGERT, "Belagerungsbestand · 1 Kohle", volleRunden = 1,
        ))
        if (sperreAufheben) {
            add(KatalogSzenarioSchritt(
                "Eine Schiene wird freigegeben",
                "Der zweite Panzer gibt die Schiene frei. Der Abschnitt ist wieder befahrbar. Fortschritt und gesammelte Kohle verfallen sofort.",
                eineSperre, KatalogStandortStatus.ANGESCHLOSSEN, "Belagerungsbestand verworfen",
            ))
        } else {
            for (runde in 2 until dauer) {
                add(KatalogSzenarioSchritt(
                    "Der Bestand wächst",
                    "Die Sperre bleibt bestehen. Für jede weitere volle Runde kommt im Beispiel eine Kohle hinzu.",
                    beideSperren, KatalogStandortStatus.BELAGERT, "Belagerungsbestand · $runde Kohle", volleRunden = runde,
                ))
            }
            add(KatalogSzenarioSchritt(
                "Der Bahnhof wird zur Ruine",
                "Zu Beginn von Runde ${dauer + 2} erhält der führende Belagerer die gesammelte Kohle. Die Siegesmeldung enthält ein Friedensangebot. Bei Ablehnung geht der Krieg weiter.",
                beideSperren, KatalogStandortStatus.RUINE, "Ausgezahlt · $dauer Kohle", volleRunden = dauer,
            ))
        }
    }

    KatalogSzenario.WIRTSCHAFTSTRENNUNG -> when (beispiel) {
        KatalogTrennungsbeispiel.SCHIENENBLOCKADE -> schienentrennung
        KatalogTrennungsbeispiel.HAFENBLOCKADE -> hafentrennung
        KatalogTrennungsbeispiel.ZWEI_HAEFEN -> hafenverbindung
        KatalogTrennungsbeispiel.BOHRINSELGRUPPE -> bohrinselverbindung
    }
}

private val schienentrennung = listOf(
    KatalogSzenarioSchritt(
        "Die Zone ist angeschlossen",
        "Die Versorgung und der Ertrag des Bahnhofs werden mit dem Reichslager verrechnet.",
        emptySet(), KatalogStandortStatus.ANGESCHLOSSEN, "Örtliches Lager leer",
    ),
    KatalogSzenarioSchritt(
        "Der Umweg bleibt offen",
        "Ein feindlicher Panzer sperrt die direkte Strecke. Der freie Umweg hält die Zone mit dem Hauptbahnhof verbunden.",
        eineSperre, KatalogStandortStatus.ANGESCHLOSSEN, "Örtliches Lager leer",
    ),
    KatalogSzenarioSchritt(
        "Die Zone verliert ihren Anschluss",
        "Auch der Umweg ist gesperrt. Die Panzer stehen auf entfernten Kanten. Der Bahnhof bleibt intakt, und seine Anlagen gehören weiter zu seiner Zone.",
        beideSperren, KatalogStandortStatus.ABGETRENNT, "Örtliches Lager leer",
    ),
    KatalogSzenarioSchritt(
        "Die Zone versorgt sich örtlich",
        "Der Metzger verarbeitet 1 Fleisch vom Viehhof zu 1 Nahrung. Zwei Kohleminen liefern 2 Kohle. Nach der Versorgung des Bahnhofs bleiben 1 Wolle und 1 Kohle im örtlichen Lager.",
        beideSperren, KatalogStandortStatus.ABGETRENNT, "Örtliches Lager · 1 Kohle und 1 Wolle",
    ),
    KatalogSzenarioSchritt(
        "Die direkte Strecke ist wieder frei",
        "Der Bahnhof ist wieder angeschlossen. Kohle und Wolle stehen sofort im gemeinsamen Plan bereit.",
        setOf(KatalogStrecke.UMWEG), KatalogStandortStatus.ANGESCHLOSSEN, "Örtliches Lager · 1 Kohle und 1 Wolle",
    ),
    KatalogSzenarioSchritt(
        "Gemeinsamer Bestand",
        "Alle verbundenen Standorte können Kohle und Wolle gemeinsam verwenden.",
        setOf(KatalogStrecke.UMWEG), KatalogStandortStatus.ANGESCHLOSSEN, "Ins Reichslager übertragen · 1 Kohle und 1 Wolle",
    ),
)

private val hafentrennung = listOf(
    KatalogSzenarioSchritt("Der Frachter hält die Zone angeschlossen",
        "Der rechte Hafen liefert über den linken Hafen zum Hauptbahnhof. Die Zone nutzt das Reichslager.",
        emptySet(), KatalogStandortStatus.ANGESCHLOSSEN),
    KatalogSzenarioSchritt("Ein Kriegsschiff sperrt den Hafen",
        "Das feindliche Kriegsschiff besetzt eine Seekante am rechten Hafen. Die einzige Seeverbindung fällt aus. Der Hafen bleibt intakt, und seine Zone nutzt ihr örtliches Lager.",
        eineSperre, KatalogStandortStatus.ABGETRENNT),
    KatalogSzenarioSchritt("Der Hafen ist wieder frei",
        "Das Kriegsschiff fährt ab. Der Frachter nimmt die Verbindung wieder auf. Die Bereiche nutzen ihre Bestände wieder gemeinsam.",
        emptySet(), KatalogStandortStatus.ANGESCHLOSSEN),
)

private val hafenverbindung = listOf(
    KatalogSzenarioSchritt("Zwei Häfen mit freien Liegeplätzen",
        "Beide Häfen gehören demselben Spieler. Zwischen ihnen gibt es einen Wasserweg. Der linke Hafen ist per Schiene an den Hauptbahnhof angeschlossen.",
        emptySet(), KatalogStandortStatus.OHNE_FRACHTER),
    KatalogSzenarioSchritt("Der Frachter fährt zum Hauptbahnhof",
        "Die Frachtrichtung führt vom rechten zum linken Hafen. Von dort gelangen die Waren über die Schiene weiter zum Hauptbahnhof.",
        emptySet(), KatalogStandortStatus.VERBUNDEN),
    KatalogSzenarioSchritt("Die Frachtrichtung wird umgedreht",
        "Der Frachter fährt jetzt vom linken zum rechten Hafen. Für die rechte Zone fehlt damit der Transportweg zum Hauptbahnhof.",
        emptySet(), KatalogStandortStatus.ABGETRENNT),
)

private val bohrinselverbindung = listOf(
    KatalogSzenarioSchritt("Benachbarte Bohrinseln bilden eine Gruppe",
        "Die beiden eigenen Bohrinseln teilen eine Feldkante. Zusammen bilden sie eine Bohrinselgruppe. Ohne Frachter bleibt das geförderte Rohöl auf den Inseln.",
        emptySet(), KatalogStandortStatus.OHNE_FRACHTER),
    KatalogSzenarioSchritt("Ein Frachter bedient beide Inseln",
        "Ein Ölauftrag verbindet die ganze Gruppe mit dem eigenen Hafen. Der Frachter bringt je Zug insgesamt bis zu fünf Rohöl zum Hafen.",
        emptySet(), KatalogStandortStatus.VERBUNDEN),
    KatalogSzenarioSchritt("Eine zweite Gruppe braucht einen weiteren Frachter",
        "Die abseits liegende Bohrinsel hat keine gemeinsame Feldkante mit der ersten Gruppe. Für den Transport aus beiden Gruppen sind zwei Frachtschiffe nötig.",
        emptySet(), KatalogStandortStatus.VERBUNDEN),
)

@Composable
internal fun KatalogSzenarioAnsicht(szenario: KatalogSzenario) {
    var sperreAufheben by rememberSaveable { mutableStateOf(false) }
    var schrittIndizes by rememberSaveable { mutableStateOf(IntArray(KatalogTrennungsbeispiel.entries.size)) }
    var beispiel by rememberSaveable { mutableStateOf(KatalogTrennungsbeispiel.SCHIENENBLOCKADE) }
    val schritte = remember(szenario, sperreAufheben, beispiel) { szenario.schritte(sperreAufheben, beispiel) }
    val schrittIndex = schrittIndizes[beispiel.ordinal].coerceIn(schritte.indices)
    val schritt = schritte[schrittIndex]
    fun schrittWechseln(index: Int) {
        schrittIndizes = schrittIndizes.copyOf().apply { this[beispiel.ordinal] = index }
    }
    fun verlaufWaehlen(aufheben: Boolean) {
        if (sperreAufheben == aufheben) return
        schrittWechseln(schrittIndex.coerceAtMost(LETZTER_GEMEINSAMER_SCHRITT))
        sperreAufheben = aufheben
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(szenario.titel, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (szenario == KatalogSzenario.WIRTSCHAFTSTRENNUNG) {
                Text("Partie mit Zonenwirtschaft", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KatalogTrennungsbeispiel.entries.forEach { option ->
                        FilterChip(
                            selected = beispiel == option,
                            onClick = { beispiel = option },
                            label = { Text(option.titel) },
                        )
                    }
                }
            }

            KatalogSzenarioBrett(szenario, beispiel, schritt, schrittIndex)

            if (szenario == KatalogSzenario.BELAGERUNG) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !sperreAufheben,
                        onClick = { verlaufWaehlen(aufheben = false) },
                        label = { Text("Sperre halten") },
                    )
                    FilterChip(
                        selected = sperreAufheben,
                        onClick = { verlaufWaehlen(aufheben = true) },
                        label = { Text("Schiene freigeben") },
                    )
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = if (schritt.status in setOf(KatalogStandortStatus.BELAGERT, KatalogStandortStatus.RUINE)) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(schritt.status.titel, Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium)
                }
                schritt.volleRunden?.let { runden ->
                    val dauer = EckGebaeudeTyp.BAHNHOF.belagerungsRunden
                    Text("$runden/$dauer volle Runden", Modifier.padding(vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium)
                }
            }
            Text(schritt.titel, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            Text(schritt.erklaerung, style = MaterialTheme.typography.bodyMedium)
            if (schritt.bestand.isNotEmpty()) {
                Text(schritt.bestand, style = MaterialTheme.typography.labelLarge)
            }
            Text("Schritt ${schrittIndex + 1} von ${schritte.size}", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { schrittWechseln(schrittIndex - 1) }, enabled = schrittIndex > 0) { Text("Zurück") }
                OutlinedButton(onClick = { schrittWechseln(schrittIndex + 1) }, enabled = schrittIndex < schritte.lastIndex) { Text("Weiter") }
            }
        }
    }
}
