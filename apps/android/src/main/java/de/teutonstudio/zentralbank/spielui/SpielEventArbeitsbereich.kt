package de.teutonstudio.zentralbank.spielui

import androidx.activity.compose.BackHandler
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.rememberSpielIcon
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
enum class EventDatenseite { SALDO, SCHULDEN, MARKTPLATZ, AUSSENHANDEL }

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
)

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
        if (inhalt is JsonObject && inhalt.isEmpty()) SpielEventArbeitsbereich()
        else json.decodeFromJsonElement(SpielEventArbeitsbereich.serializer(), inhalt)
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

    fun datenseiteOeffnen(
        arbeitsbereich: SpielEventArbeitsbereich,
        seite: EventDatenseite,
    ): SpielEventArbeitsbereich {
        val id = "datenseite:${seite.name.lowercase()}"
        val events = if (arbeitsbereich.events.any { it.id == id }) arbeitsbereich.events
        else arbeitsbereich.events + SpielEvent(id, SpielEventInhalt.Datenseite(seite))
        return arbeitsbereich.copy(events = events.take(MAXIMALE_SPIEL_EVENTS), aktivesEventId = id)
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

@Composable
fun SpielEventHost(
    arbeitsbereich: SpielEventArbeitsbereich,
    beiAenderung: (SpielEventArbeitsbereich) -> Unit,
    modifier: Modifier = Modifier,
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

    Column(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val breit = maxWidth >= 640.dp
            val panelBreite = if (breit) 375.dp else maxWidth
            val panelHoehe = if (breit) maxHeight else maxHeight * 0.55f
            spielbrett { freiraum ->
                val links = freiraum.calculateStartPadding(LocalLayoutDirection.current)
                randEvent?.let { event ->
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
                    } else {
                        Surface(
                            modifier = Modifier
                                .align(if (breit) Alignment.CenterEnd else Alignment.BottomCenter)
                                .padding(
                                    start = links,
                                    end = 8.dp,
                                    top = freiraum.calculateTopPadding(),
                                    bottom = freiraum.calculateBottomPadding() + 8.dp,
                                )
                                .widthIn(max = panelBreite)
                                .fillMaxWidth()
                                .heightIn(max = panelHoehe)
                                .fillMaxHeight(),
                            shape = MaterialTheme.shapes.extraLarge,
                            tonalElevation = 8.dp,
                            shadowElevation = 12.dp,
                        ) {
                            Column(Modifier.fillMaxSize()) {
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
                                            TextButton(onClick = {
                                                if (event.veraendert) verwerfen = event
                                                else {
                                                    holder.removeState(event.id)
                                                    beiAenderung(SpielEventReducer.schliessen(arbeitsbereich, event.id))
                                                }
                                            }) { Text("Schließen") }
                                        }
                                    }
                                }
                                event.meldung?.let {
                                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 18.dp))
                                }
                                Box(Modifier.fillMaxSize().padding(12.dp)) {
                                    holder.SaveableStateProvider(event.id) {
                                        eventInhalt(event) { beiAenderung(SpielEventReducer.aktualisieren(arbeitsbereich, it)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (arbeitsbereich.events.isNotEmpty()) Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = MaterialTheme.shapes.large,
            tonalElevation = 8.dp,
            shadowElevation = 8.dp,
        ) {
            LazyRow(
                modifier = Modifier.testTag("spiel_eventleiste").padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(arbeitsbereich.events, key = { it.id }) { event ->
                    val ausgewaehlt = event.id == arbeitsbereich.aktivesEventId
                    val schaltflaeche: @Composable () -> Unit = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = rememberSpielIcon(eventIcon(event), 24.dp),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                contentScale = ContentScale.Fit,
                            )
                            Text(
                                eventTitel(event, arbeitsbereich),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (event.veraendert) FontWeight.Bold else FontWeight.Normal,
                            )
                            if (event.veraendert || event.ungueltig) {
                                Badge(containerColor = if (event.ungueltig) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary) {
                                    Text(if (event.ungueltig) "!" else "•")
                                }
                            }
                        }
                    }
                    if (ausgewaehlt) Button(onClick = { beiAenderung(SpielEventReducer.umschalten(arbeitsbereich, event.id)) }) {
                        schaltflaeche()
                    } else OutlinedButton(onClick = { beiAenderung(SpielEventReducer.umschalten(arbeitsbereich, event.id)) }) {
                        schaltflaeche()
                    }
                }
            }
        }
    }

    if (datenseite != null) {
        SpielVollbildDialog(
            titel = eventTitel(datenseite, arbeitsbereich),
            beiSchliessen = {
                holder.removeState(datenseite.id)
                beiAenderung(SpielEventReducer.schliessen(arbeitsbereich, datenseite.id))
            },
            modifier = Modifier.testTag("spiel_datenseite_vollbild"),
            beiMinimieren = minimieren,
            darstellung = Darstellung.TABELLE,
        ) {
            BlattBereich {
                Leseblatt(Modifier.fillMaxSize()) {
                    datenseite.meldung?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Box(Modifier.weight(1f).fillMaxWidth().padding(8.dp)) {
                        holder.SaveableStateProvider(datenseite.id) {
                            eventInhalt(datenseite) { beiAenderung(SpielEventReducer.aktualisieren(arbeitsbereich, it)) }
                        }
                    }
                }
            }
        }
    }

    verwerfen?.let { event ->
        AlertDialog(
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

private fun eventIcon(event: SpielEvent): Int = when (val inhalt = event.inhalt) {
    is SpielEventInhalt.Phase, is SpielEventInhalt.Aktionsentwurf, is SpielEventInhalt.Kartenentwurf -> R.drawable.dice
    is SpielEventInhalt.Handelsentwurf -> R.drawable.handel
    is SpielEventInhalt.Anleiheentwurf -> R.drawable.anleihe
    is SpielEventInhalt.Datenseite -> when (inhalt.seite) {
        EventDatenseite.SALDO -> R.drawable.saldo
        EventDatenseite.SCHULDEN -> R.drawable.debt
        EventDatenseite.MARKTPLATZ -> R.drawable.market
        EventDatenseite.AUSSENHANDEL -> R.drawable.foreign
    }
}

private fun eventTitel(event: SpielEvent, arbeitsbereich: SpielEventArbeitsbereich): String {
    val basis = when (val inhalt = event.inhalt) {
        is SpielEventInhalt.Phase -> if (inhalt.phase.contains("PRO", true)) "Prozug" else "Epizug"
        is SpielEventInhalt.Datenseite -> when (inhalt.seite) {
            EventDatenseite.SALDO -> "Saldo"
            EventDatenseite.SCHULDEN -> "Schulden"
            EventDatenseite.MARKTPLATZ -> "Marktplatz"
            EventDatenseite.AUSSENHANDEL -> "Außenhandel"
        }
        is SpielEventInhalt.Handelsentwurf -> "Handel"
        is SpielEventInhalt.Anleiheentwurf -> "Anleihe"
        is SpielEventInhalt.Aktionsentwurf -> "Aktion"
        is SpielEventInhalt.Kartenentwurf -> "Kartenaktion"
    }
    val gleichartige = arbeitsbereich.events.filter { it.inhalt::class == event.inhalt::class }
    return if (gleichartige.size <= 1 || event.istPhase || event.inhalt is SpielEventInhalt.Datenseite) basis
    else "$basis ${gleichartige.indexOfFirst { it.id == event.id } + 1}"
}
