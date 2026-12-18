package de.teutonstudio.zentralbank.spielui

import androidx.activity.compose.BackHandler
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import de.teutonstudio.zentralbank.schnittstelle.theme.SpielHinweis
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import de.teutonstudio.zentralbank.fachlogik.modell.Handelsbeleg
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

const val SPIEL_EVENT_SCHEMA_VERSION = 1
const val MAXIMALE_SPIEL_EVENTS = 64

@Serializable
enum class EventDatenseite(val titel: String, val untertitel: String? = null) {
    // Die Namen sind auch Schlüssel gespeicherter Arbeitsbereiche.
    SALDO("Eigenkapital", "Saldo"),
    SCHULDEN("Fremdkapital", "Anleihen"),
    WAEHRUNGSPOLITIK("Währungspolitik"),
    MARKTPLATZ("Inlandsbilanz", "Handel zwischen Spielern"),
    AUSSENHANDEL("Auslandsbilanz", "Importe und Exporte"),
    PREISE("Preise", "Markt, Import und Export");

    internal val handel get() = this == MARKTPLATZ || this == AUSSENHANDEL || this == PREISE
}

@Serializable
sealed interface SpielEventInhalt {
    @Serializable
    @SerialName("phase")
    data class Phase(
        val zugId: Long,
        val phase: String,
        val ausgewaehlterBereich: String? = null,
        val ausgewaehlteVariante: String? = null,
        val geladeneEintraege: List<String> = emptyList(),
    ) : SpielEventInhalt

    @Serializable
    @SerialName("datenseite")
    data class Datenseite(
        val seite: EventDatenseite,
        val scrollAnker: String? = null,
        val filter: Map<String, String> = emptyMap(),
        val sichtbareDiagrammreihen: Set<String> = emptySet(),
    ) : SpielEventInhalt

    @Serializable
    @SerialName("handel")
    data class Handelsentwurf(
        val besitzer: String? = null,
        val erwerber: String? = null,
        val gegenstandArt: String = "ROHSTOFF",
        val gegenstand: String? = null,
        val menge: Int = 1,
        val gesamtpreisCent: String = "0",
    ) : SpielEventInhalt

    @Serializable
    @SerialName("anleihe")
    data class Anleiheentwurf(
        val emittent: String? = null,
        val nennwertCent: String = "0",
        val zinsBasispunkte: Int = 0,
        val laufzeitRunden: Int = 1,
        val zinsText: String? = null,
    ) : SpielEventInhalt

    @Serializable
    @SerialName("aktion")
    data class Aktionsentwurf(
        val aktionsart: String,
        val felder: Map<String, String> = emptyMap(),
        val auswahl: List<String> = emptyList(),
    ) : SpielEventInhalt

    @Serializable
    @SerialName("karte")
    data class Kartenentwurf(
        val werkzeug: String,
        val ersterOrt: String? = null,
        val zielOrt: String? = null,
        val ausgewaehlteTruppen: List<String> = emptyList(),
        val geplanterBau: String? = null,
        val ortsauswahlAktiv: Boolean = false,
    ) : SpielEventInhalt
}

@Serializable
data class SpielEvent(
    val id: String,
    val inhalt: SpielEventInhalt,
    val basisRevision: Long? = null,
    val veraendert: Boolean = false,
    val ungueltig: Boolean = false,
    val meldung: String? = null,
) {
    val istPhase: Boolean get() = inhalt is SpielEventInhalt.Phase
}

@Serializable
data class SpielEventArbeitsbereich(
    val aktivesEventId: String? = null,
    val events: List<SpielEvent> = emptyList(),
    val geleseneUrkunden: Set<String> = emptySet(),
) {
    fun nurDatenseiten(): SpielEventArbeitsbereich {
        val seiten = events.filter { it.inhalt is SpielEventInhalt.Datenseite }
        return copy(aktivesEventId = aktivesEventId?.takeIf { id -> seiten.any { it.id == id } }, events = seiten)
    }
}

object SpielEventArbeitsbereichCodec {
    private val json = Json {
        classDiscriminator = "art"
        encodeDefaults = true
        ignoreUnknownKeys = false
    }

    fun kodieren(arbeitsbereich: SpielEventArbeitsbereich): JsonElement =
        json.parseToJsonElement(json.encodeToString(arbeitsbereich))

    fun dekodieren(eventSchemaVersion: Int, inhalt: JsonElement): Result<SpielEventArbeitsbereich> = runCatching {
        require(eventSchemaVersion == SPIEL_EVENT_SCHEMA_VERSION) {
            "Unbekannte Event-Schemaversion $eventSchemaVersion."
        }
        if (inhalt is JsonObject && inhalt.isEmpty()) return@runCatching SpielEventArbeitsbereich()
        val bereich = json.decodeFromJsonElement(SpielEventArbeitsbereich.serializer(), inhalt)
        // Kartenentwürfe speichern die Werkzeug- und Bauteilnamen als freie Zeichenketten.
        bereich.copy(events = bereich.events.map { event ->
            val karte = event.inhalt as? SpielEventInhalt.Kartenentwurf ?: return@map event
            if (karte.werkzeug != "FELD" && karte.geplanterBau != "FELD") return@map event
            event.copy(inhalt = karte.copy(
                werkzeug = if (karte.werkzeug == "FELD") "ACKERBAU" else karte.werkzeug,
                geplanterBau = if (karte.geplanterBau == "FELD") "ACKERBAU" else karte.geplanterBau,
            ))
        })
    }
}

object SpielEventReducer {
    fun umschalten(arbeitsbereich: SpielEventArbeitsbereich, id: String): SpielEventArbeitsbereich =
        if (arbeitsbereich.aktivesEventId == id) arbeitsbereich.copy(aktivesEventId = null)
        else if (arbeitsbereich.events.any { it.id == id }) arbeitsbereich.copy(aktivesEventId = id)
        else arbeitsbereich

    fun minimieren(arbeitsbereich: SpielEventArbeitsbereich): SpielEventArbeitsbereich =
        arbeitsbereich.copy(aktivesEventId = null)

    fun datenseiteUmschalten(
        arbeitsbereich: SpielEventArbeitsbereich,
        seite: EventDatenseite,
    ): SpielEventArbeitsbereich {
        val aktiv = arbeitsbereich.events.firstOrNull { it.id == arbeitsbereich.aktivesEventId }
        return if ((aktiv?.inhalt as? SpielEventInhalt.Datenseite)?.seite == seite) {
            schliessen(arbeitsbereich, requireNotNull(aktiv).id)
        } else datenseiteOeffnen(arbeitsbereich, seite)
    }

    fun kategorieOeffnen(arbeitsbereich: SpielEventArbeitsbereich, name: String): SpielEventArbeitsbereich {
        val event = arbeitsbereich.events.firstOrNull { it.istPhase } ?: return arbeitsbereich
        val inhalt = event.inhalt as SpielEventInhalt.Phase
        return aktualisieren(arbeitsbereich, event.copy(inhalt = inhalt.copy(ausgewaehlterBereich = name)))
            .copy(aktivesEventId = event.id)
    }

    /** Die Bretttaste setzt den minimierten Dialog fort. Direkte Verweise wählen immer ihren Zielreiter. */
    fun dialogOeffnen(arbeitsbereich: SpielEventArbeitsbereich, start: EventDatenseite): SpielEventArbeitsbereich {
        val offen = arbeitsbereich.events.lastOrNull { it.gehoertZu(start) }
        return datenseiteOeffnen(arbeitsbereich, (offen?.inhalt as? SpielEventInhalt.Datenseite)?.seite ?: start)
    }

    private fun SpielEvent.gehoertZu(seite: EventDatenseite) =
        (inhalt as? SpielEventInhalt.Datenseite)?.seite?.handel == seite.handel

    fun anleiheOeffnen(
        arbeitsbereich: SpielEventArbeitsbereich,
        ziel: Map<String, String> = mapOf("aktion" to "emission"),
    ): SpielEventArbeitsbereich {
        val neu = datenseiteOeffnen(arbeitsbereich, EventDatenseite.SCHULDEN)
        val event = neu.events.find { it.id == neu.aktivesEventId } ?: return neu
        val seite = event.inhalt as? SpielEventInhalt.Datenseite ?: return neu
        return aktualisieren(neu, event.copy(inhalt = seite.copy(filter = ziel)))
    }

    fun datenseiteOeffnen(
        arbeitsbereich: SpielEventArbeitsbereich,
        seite: EventDatenseite,
    ): SpielEventArbeitsbereich {
        // Auch ältere Spielstände mit mehreren Einzelseiten belegen nur einen Platz je Dialog.
        val id = "datenseite:${seite.name.lowercase()}"
        val event = arbeitsbereich.events.firstOrNull { it.id == id } ?: SpielEvent(id, SpielEventInhalt.Datenseite(seite))
        val andere = arbeitsbereich.events.filterNot { it.gehoertZu(seite) }
        if (andere.size >= MAXIMALE_SPIEL_EVENTS) return arbeitsbereich
        return arbeitsbereich.copy(events = andere + event, aktivesEventId = id)
    }

    fun entwurfOeffnen(
        arbeitsbereich: SpielEventArbeitsbereich,
        inhalt: SpielEventInhalt,
        basisRevision: Long? = null,
        id: String = "event:${UUID.randomUUID()}",
    ): SpielEventArbeitsbereich {
        if (arbeitsbereich.events.size >= MAXIMALE_SPIEL_EVENTS) return arbeitsbereich
        return arbeitsbereich.copy(
            events = arbeitsbereich.events + SpielEvent(id, inhalt, basisRevision),
            aktivesEventId = id,
        )
    }

    fun aktualisieren(
        arbeitsbereich: SpielEventArbeitsbereich,
        event: SpielEvent,
    ): SpielEventArbeitsbereich = arbeitsbereich.copy(
        events = arbeitsbereich.events.map { if (it.id == event.id) event else it },
    )

    fun schliessen(arbeitsbereich: SpielEventArbeitsbereich, id: String): SpielEventArbeitsbereich {
        val event = arbeitsbereich.events.firstOrNull { it.id == id } ?: return arbeitsbereich
        if (event.istPhase) return arbeitsbereich
        return arbeitsbereich.copy(
            events = arbeitsbereich.events.filterNot { it.id == id },
            aktivesEventId = arbeitsbereich.aktivesEventId.takeUnless { it == id },
        )
    }

    fun phaseAbgleichen(
        arbeitsbereich: SpielEventArbeitsbereich,
        zugId: Long?,
        phase: String?,
    ): SpielEventArbeitsbereich {
        val ohnePhase = arbeitsbereich.events.filterNot { it.istPhase }
        if (zugId == null || phase == null) {
            return arbeitsbereich.copy(
                events = ohnePhase,
                aktivesEventId = arbeitsbereich.aktivesEventId
                    ?.takeIf { id -> ohnePhase.any { it.id == id } },
            )
        }
        val id = "phase:$zugId:$phase"
        val vorhanden = arbeitsbereich.events.firstOrNull { it.id == id }
        if (vorhanden != null) {
            return arbeitsbereich.copy(events = listOf(vorhanden) + ohnePhase)
        }
        val neu = SpielEvent(id, SpielEventInhalt.Phase(zugId, phase))
        return arbeitsbereich.copy(events = listOf(neu) + ohnePhase, aktivesEventId = id)
    }

    fun neuValidieren(
        arbeitsbereich: SpielEventArbeitsbereich,
        aktuelleRevision: Long,
        istGueltig: (SpielEvent) -> Boolean,
    ): SpielEventArbeitsbereich = arbeitsbereich.copy(
        events = arbeitsbereich.events.map { event ->
            if (event.istPhase || event.inhalt is SpielEventInhalt.Datenseite) event
            else {
                val gueltig = istGueltig(event)
                event.copy(
                    ungueltig = !gueltig,
                    meldung = if (gueltig) null else "Der Entwurf passt nicht mehr zum aktuellen Spielstand.",
                    basisRevision = event.basisRevision ?: aktuelleRevision,
                )
            }
        },
    )
}

// Datenseiten und die laufende Phase bleiben über ihre normalen Menüpunkte erreichbar.
internal val LocalEntwuerfe = compositionLocalOf<(@Composable (schliessen: () -> Unit) -> Unit)?> { null }

@Composable
fun SpielEventHost(
    arbeitsbereich: SpielEventArbeitsbereich,
    beiAenderung: (SpielEventArbeitsbereich) -> Unit,
    modifier: Modifier = Modifier,
    belege: List<Handelsbeleg> = emptyList(),
    anleihenArchiv: AnleihenArchiv = AnleihenArchiv(),
    belagerungsinfos: Map<KartenEcke, String> = emptyMap(),
    zeichner: SpielerId? = null,
    lokaleSpieler: Set<SpielerId> = emptySet(),
    beitrittshinweise: List<String> = emptyList(),
    beiUrkunde: (SpielAktion.KriegsurkundeBeantworten) -> Unit = {},
    abschlussArchiv: (@Composable () -> Unit)? = null,
    spielbrett: @Composable BoxScope.(fenster: @Composable BoxScope.(PaddingValues) -> Unit) -> Unit,
    eventInhalt: @Composable (SpielEvent, (SpielEvent) -> Unit) -> Unit,
) {
    val holder = rememberSaveableStateHolder()
    var verwerfen by remember { mutableStateOf<SpielEvent?>(null) }
    val aktiv = arbeitsbereich.events.firstOrNull { it.id == arbeitsbereich.aktivesEventId }
    val datenseite = aktiv?.takeIf { it.inhalt is SpielEventInhalt.Datenseite }
    val randEvent = aktiv?.takeUnless { it.inhalt is SpielEventInhalt.Datenseite }
    val minimieren = { beiAenderung(SpielEventReducer.minimieren(arbeitsbereich)) }
    BackHandler(enabled = randEvent != null, onBack = minimieren)

    val entwuerfe = arbeitsbereich.events.filter {
        it.id != aktiv?.id && !it.istPhase && it.inhalt !is SpielEventInhalt.Datenseite
    }
    val liste: (@Composable (() -> Unit) -> Unit)? = if (entwuerfe.isEmpty()) null else ({ schliessen ->
        BlattBereich {
            Leseblatt(Modifier.widthIn(max = 780.dp).fillMaxWidth()) {
                LazyColumn(Modifier.fillMaxWidth().testTag("spiel_entwuerfe")) {
                    items(entwuerfe, key = { it.id }) { event ->
                        TextButton(onClick = {
                            schliessen()
                            beiAenderung(SpielEventReducer.umschalten(arbeitsbereich, event.id))
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(eventTitel(event, arbeitsbereich), Modifier.weight(1f))
                            if (event.ungueltig) Text("Ungültig", color = MaterialTheme.colorScheme.error)
                            else if (event.veraendert) Text("Geändert")
                        }
                    }
                }
            }
        }
    })
    val datenseitenInhalt: @Composable () -> Unit = {
        if (datenseite != null) {
            val seite = (datenseite.inhalt as SpielEventInhalt.Datenseite).seite
            val gruppe = if (seite.handel) "dialog:handel" else "dialog:finanzen"
            holder.SaveableStateProvider(gruppe) {
                var archiv by rememberSaveable { mutableStateOf(false) }
                val reiter = if (seite.handel) listOf(DialogReiter.MARKTPLATZ, DialogReiter.AUSSENHANDEL, DialogReiter.PREISE, DialogReiter.URKUNDEN)
                    else listOf(DialogReiter.SALDO, DialogReiter.SCHULDEN, DialogReiter.WAEHRUNGSPOLITIK)
                val aktuell = if (archiv) DialogReiter.URKUNDEN else DialogReiter.valueOf(seite.name)
                val inhalte = rememberSaveableStateHolder()
                SpielVollbildDialog(
                    titel = aktuell.titel, hauptseite = true,
                    beiSchliessen = {
                        holder.removeState(gruppe)
                        beiAenderung(SpielEventReducer.schliessen(arbeitsbereich, datenseite.id))
                    },
                    modifier = Modifier.testTag("spiel_datenseite_vollbild"),
                    beiMinimieren = minimieren,
                    darstellung = Darstellung.TABELLE,
                    reiter = {
                        DialogReiterLeiste(reiter, aktuell) { neu ->
                            archiv = neu == DialogReiter.URKUNDEN
                            if (!archiv && neu.name != seite.name) {
                                beiAenderung(SpielEventReducer.datenseiteOeffnen(arbeitsbereich, EventDatenseite.valueOf(neu.name)))
                            }
                        }
                    },
                ) {
                    inhalte.SaveableStateProvider(aktuell.name) {
                        when {
                            !archiv -> eventInhalt(datenseite) { beiAenderung(SpielEventReducer.aktualisieren(arbeitsbereich, it)) }
                            abschlussArchiv != null -> abschlussArchiv()
                            else -> UrkundenInhalt(belege, anleihenArchiv)
                        }
                    }
                }
            }
        }
    }
    var dokument by rememberSaveable(zeichner?.wert) { mutableStateOf<String?>(null) }
    val urkunde = anleihenArchiv.frieden.find { it.vertrag.id.wert == dokument }
        ?: anleihenArchiv.frieden.firstOrNull {
            zeichner != null && it.meldungFuer(zeichner) !in arbeitsbereich.geleseneUrkunden
        }
    CompositionLocalProvider(LocalEntwuerfe provides liste, LocalBelagerungen provides belagerungsinfos,
        LocalFriedensurkunde provides { dokument = it }) {
        BoxWithConstraints(modifier.fillMaxSize()) {
            val panelBreite = minOf(640.dp, maxWidth)
            val panelHoehe = maxHeight * .55f
            spielbrett { freiraum ->
                datenseitenInhalt()
                val links = freiraum.calculateStartPadding(LocalLayoutDirection.current)
                randEvent?.let { event ->
                    val schliessen: () -> Unit = {
                        when {
                            event.istPhase -> minimieren()
                            event.veraendert -> verwerfen = event
                            else -> {
                                holder.removeState(event.id)
                                beiAenderung(SpielEventReducer.schliessen(arbeitsbereich, event.id))
                            }
                        }
                    }
                    val inhalt: @Composable () -> Unit = {
                        holder.SaveableStateProvider(event.id) {
                            CompositionLocalProvider(LocalVonUnten provides true) {
                                eventInhalt(event) { beiAenderung(SpielEventReducer.aktualisieren(arbeitsbereich, it)) }
                            }
                        }
                    }
                    if ((event.inhalt as? SpielEventInhalt.Kartenentwurf)?.ortsauswahlAktiv == true) {
                        Surface(
                            modifier = Modifier.align(Alignment.BottomCenter).padding(start = links, end = 8.dp, bottom = freiraum.calculateBottomPadding() + 8.dp),
                            shape = MaterialTheme.shapes.large,
                            tonalElevation = 8.dp,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(event.meldung ?: "Ort auf dem Spielbrett auswählen")
                                TextButton(onClick = { beiAenderung(SpielEventReducer.umschalten(arbeitsbereich, event.id)) }) {
                                    Text("Öffnen")
                                }
                            }
                        }
                    } else if (event.inhalt is SpielEventInhalt.Handelsentwurf ||
                        event.inhalt is SpielEventInhalt.Anleiheentwurf ||
                        event.inhalt is SpielEventInhalt.Phase && (event.inhalt.ausgewaehlterBereich != null ||
                            event.inhalt.phase != "Zug")) {
                        SpielVollbildDialog(eventTitel(event, arbeitsbereich), schliessen,
                            modifier = Modifier.testTag("spiel_aktion_vollbild"), hauptseite = true,
                            beiMinimieren = if (event.istPhase) null else minimieren) {
                            Column(Modifier.fillMaxSize().padding(12.dp)) {
                                if ((event.inhalt as? SpielEventInhalt.Phase)?.ausgewaehlterBereich == "DIPLOMATIE")
                                    beitrittshinweise.forEach { Text(it) }
                                event.meldung?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                                inhalt()
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter).testTag("spiel_aktion_kompakt")
                                .padding(
                                    start = links,
                                    end = 8.dp,
                                    top = freiraum.calculateTopPadding(),
                                    bottom = freiraum.calculateBottomPadding() + 8.dp,
                                )
                                .widthIn(max = panelBreite)
                                .fillMaxWidth()
                                .heightIn(max = panelHoehe),
                            shape = MaterialTheme.shapes.large,
                            color = blattFarben.papier,
                            contentColor = blattFarben.text,
                            shadowElevation = 12.dp,
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(eventTitel(event, arbeitsbereich), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Row {
                                        TextButton(onClick = minimieren) {
                                            Text("Minimieren")
                                        }
                                        if (!event.istPhase) {
                                            TextButton(onClick = schliessen) { Text("Schließen") }
                                        }
                                    }
                                }
                                event.meldung?.let {
                                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 18.dp))
                                }
                                Box(Modifier.fillMaxWidth().weight(1f, fill = false).padding(12.dp)) {
                                    inhalt()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (urkunde != null) {
        Friedensdialog(urkunde, anleihenArchiv, zeichner, lokaleSpieler, beiUrkunde) {
            dokument = null
            if (zeichner != null) beiAenderung(arbeitsbereich.copy(
                geleseneUrkunden = arbeitsbereich.geleseneUrkunden + urkunde.meldungFuer(zeichner)))
        }
    }
    verwerfen?.let { event ->
        SpielHinweis(
            onDismissRequest = { verwerfen = null },
            title = { Text("Entwurf verwerfen?") },
            text = { Text("Die nicht ausgeführten Änderungen dieses Events gehen verloren.") },
            confirmButton = {
                Button(onClick = {
                    holder.removeState(event.id)
                    beiAenderung(SpielEventReducer.schliessen(arbeitsbereich, event.id))
                    verwerfen = null
                }) { Text("Verwerfen") }
            },
            dismissButton = { TextButton(onClick = { verwerfen = null }) { Text("Behalten") } },
        )
    }
}

private fun eventTitel(event: SpielEvent, arbeitsbereich: SpielEventArbeitsbereich): String {
    val basis = when (val inhalt = event.inhalt) {
        is SpielEventInhalt.Phase -> when { inhalt.phase.contains("PRO", true) -> "Prozug"; inhalt.phase.contains("EPI", true) -> "Epizug"; else -> "Zug" }
        is SpielEventInhalt.Datenseite -> inhalt.seite.titel
        is SpielEventInhalt.Handelsentwurf -> "Handel"
        is SpielEventInhalt.Anleiheentwurf -> "Anleihe"
        is SpielEventInhalt.Aktionsentwurf -> "Aktion"
        is SpielEventInhalt.Kartenentwurf -> "Kartenaktion"
    }
    val gleichartige = arbeitsbereich.events.filter { it.inhalt::class == event.inhalt::class }
    return if (gleichartige.size <= 1 || event.istPhase || event.inhalt is SpielEventInhalt.Datenseite) basis
    else "$basis ${gleichartige.indexOfFirst { it.id == event.id } + 1}"
}
