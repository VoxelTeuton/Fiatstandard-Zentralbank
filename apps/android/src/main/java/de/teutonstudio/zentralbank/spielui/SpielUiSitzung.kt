package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerLaufzeit
import de.teutonstudio.zentralbank.protokoll.zuDomain
import de.teutonstudio.zentralbank.protokoll.zuDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

enum class VerbindungsZustand { LOKAL, VERBINDEN, VERBUNDEN, AKTUALISIERT, FEHLER }

/** Die einzige Eingabe-/Darstellungsverbindung der Spieloberfläche. */
data class SpielUiZustand(
    val beobachtung: SpielBeobachtung? = null,
    val revision: Long = 0L,
    val erlaubteAktionen: List<SpielAktion> = emptyList(),
    val verbindung: VerbindungsZustand = VerbindungsZustand.VERBINDEN,
    val ausstehendeAktionen: Set<String> = emptySet(),
    val meldung: String? = null,
)

interface SpielUiSitzung {
    val zustand: StateFlow<SpielUiZustand>
    suspend fun aktualisieren()
    suspend fun aktionAusfuehren(aktion: SpielAktion)
}

/** Lokaler Adapter: auch Einspieler sieht ausschließlich eine SpielBeobachtung. */
class LokaleSpielUiSitzung(
    private val sitzung: SpielSitzung,
    private val spieler: SpielerId,
    scope: CoroutineScope,
) : SpielUiSitzung {
    private val _zustand = MutableStateFlow(SpielUiZustand(verbindung = VerbindungsZustand.LOKAL))
    override val zustand: StateFlow<SpielUiZustand> = _zustand.asStateFlow()

    init {
        scope.launch {
            sitzung.zustandsFluss.collect { domain ->
                val betrachtenderSpieler = domain.aktiverSpieler ?: spieler
                _zustand.value = _zustand.value.copy(
                    beobachtung = BeobachtungsAuswertung.fuerSpieler(domain, betrachtenderSpieler),
                    revision = sitzung.fachEreignisse.size.toLong(),
                    erlaubteAktionen = sitzung.erlaubteAktionen(betrachtenderSpieler),
                    verbindung = VerbindungsZustand.LOKAL,
                    ausstehendeAktionen = emptySet(),
                )
            }
        }
    }

    override suspend fun aktualisieren() = Unit

    override suspend fun aktionAusfuehren(aktion: SpielAktion) {
        val id = aktion.hashCode().toString()
        _zustand.value = _zustand.value.copy(ausstehendeAktionen = setOf(id))
        sitzung.aktionAnwenden(aktion).onFailure { fehler ->
            _zustand.value = _zustand.value.copy(
                ausstehendeAktionen = emptySet(),
                meldung = fehler.message ?: "Aktion wurde abgelehnt.",
            )
        }
    }
}

/** WLAN-Adapter: Polling und DTOs bleiben hinter demselben Sitzungsvertrag verborgen. */
class WlanSpielUiSitzung(scope: CoroutineScope) : SpielUiSitzung {
    private val _zustand = MutableStateFlow(SpielUiZustand())
    override val zustand: StateFlow<SpielUiZustand> = _zustand.asStateFlow()

    init {
        scope.launch {
            WlanMehrspielerLaufzeit.zustand.collect { wlan ->
                val antwort = wlan.beobachtung
                _zustand.value = SpielUiZustand(
                    beobachtung = antwort?.beobachtung,
                    revision = wlan.erlaubteAktionen?.revision ?: antwort?.revision ?: wlan.sitzung?.revision ?: 0L,
                    erlaubteAktionen = wlan.erlaubteAktionen?.aktionen.orEmpty().map { it.zuDomain() },
                    verbindung = when {
                        wlan.fehler != null -> VerbindungsZustand.FEHLER
                        antwort != null -> VerbindungsZustand.AKTUALISIERT
                        wlan.sitzung != null -> VerbindungsZustand.VERBUNDEN
                        else -> VerbindungsZustand.VERBINDEN
                    },
                    ausstehendeAktionen = _zustand.value.ausstehendeAktionen.takeIf { antwort == null }.orEmpty(),
                    meldung = wlan.fehler ?: wlan.meldung,
                )
            }
        }
    }

    override suspend fun aktualisieren() = WlanMehrspielerLaufzeit.aktualisieren()

    override suspend fun aktionAusfuehren(aktion: SpielAktion) {
        val id = aktion.hashCode().toString()
        _zustand.value = _zustand.value.copy(ausstehendeAktionen = setOf(id))
        WlanMehrspielerLaufzeit.aktionAusfuehren(aktion.zuDto())
    }
}
