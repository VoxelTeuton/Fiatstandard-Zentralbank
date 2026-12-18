package de.teutonstudio.zentralbank.spielui

import de.teutonstudio.zentralbank.fachlogik.planung.GeplanteBewegung
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.SpielBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerLaufzeit
import de.teutonstudio.zentralbank.protokoll.zuDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class VerbindungsZustand { LOKAL, VERBINDEN, VERBUNDEN, AKTUALISIERT, FEHLER }
data class TruppenStapelAuswahl(val titel: String, val einheitenIds: List<String>, val position: de.teutonstudio.zentralbank.fachlogik.modell.KartenKante? = null)

/** Die einzige Eingabe-/Darstellungsverbindung der Spieloberfläche. */
data class SpielUiZustand(
    val beobachtung: SpielBeobachtung? = null,
    val revision: Long = 0L,
    val erlaubteAktionen: List<SpielAktion> = emptyList(),
    val verbindung: VerbindungsZustand = VerbindungsZustand.VERBINDEN,
    val ausstehendeAktionen: Set<String> = emptySet(),
    val meldung: String? = null,
    val bewegungsStapel: List<TruppenStapelAuswahl>? = null,
    val geplanteBewegungen: List<GeplanteBewegung> = emptyList(),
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
    private val beiAktion: ((SpielAktion) -> Boolean)? = null,
) : SpielUiSitzung {
    private val _zustand = MutableStateFlow(SpielUiZustand(verbindung = VerbindungsZustand.LOKAL))
    override val zustand: StateFlow<SpielUiZustand> = _zustand.asStateFlow()

    init {
        scope.launch(Dispatchers.Default) {
            val quellen = SpielUiQuellen()
            sitzung.zustandsFluss.collectLatest { domain ->
                val betrachtenderSpieler = domain.aktiverSpieler ?: spieler
                val beobachtung = quellen.beobachtung(BeobachtungsAuswertung.fuerSpieler(domain, betrachtenderSpieler, mitMilitaer = true))
                val aktionen = quellen.aktionen(sitzung.erlaubteAktionen(domain, betrachtenderSpieler))
                _zustand.update { vorher -> vorher.copy(
                    beobachtung = beobachtung,
                    geplanteBewegungen = sitzung.planAuswertung(betrachtenderSpieler)?.verlauf?.bewegungen.orEmpty(),
                    revision = vorher.revision + 1L,
                    erlaubteAktionen = aktionen,
                    verbindung = VerbindungsZustand.LOKAL,
                    ausstehendeAktionen = emptySet(),
                    meldung = null,
                ) }
            }
        }
    }

    override suspend fun aktualisieren() = Unit

    override suspend fun aktionAusfuehren(aktion: SpielAktion) {
        val id = UUID.randomUUID().toString()
        _zustand.update { it.copy(ausstehendeAktionen = it.ausstehendeAktionen + id, meldung = null) }
        val ergebnis = withContext(Dispatchers.Default) {
            beiAktion?.let { ausfuehren -> runCatching {
                check(ausfuehren(aktion)) { "Aktion wurde abgelehnt." }
            } } ?: sitzung.planungsAktionAnwenden(aktion).map { }
        }
        _zustand.update { vorher ->
            vorher.copy(
                ausstehendeAktionen = vorher.ausstehendeAktionen - id,
                meldung = ergebnis.exceptionOrNull()?.message,
            )
        }
    }
}

/** WLAN-Adapter: Polling und DTOs bleiben hinter demselben Sitzungsvertrag verborgen. */
class WlanSpielUiSitzung(
    scope: CoroutineScope,
    wlanZustand: StateFlow<de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerZustand> = WlanMehrspielerLaufzeit.zustand,
) : SpielUiSitzung {
    private val _zustand = MutableStateFlow(SpielUiZustand())
    override val zustand: StateFlow<SpielUiZustand> = _zustand.asStateFlow()
    // Die Projektion darf sich nicht mit Plandaten einer neueren Revision vermischen.
    private val _ansicht = MutableStateFlow(SpielUiZustand() to de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerZustand())
    internal val ansicht = _ansicht.asStateFlow()

    init {
        scope.launch(Dispatchers.Default) {
            val projektion = WlanSpielUiProjektion()
            wlanZustand.collect { wlan ->
                val dargestellt = projektion.darstellen(wlan)
                _ansicht.value = dargestellt to wlan
                _zustand.update { vorher -> dargestellt.copy(
                    ausstehendeAktionen = vorher.ausstehendeAktionen.takeIf { dargestellt.beobachtung == null }.orEmpty(),
                ) }
            }
        }
    }

    override suspend fun aktualisieren() = WlanMehrspielerLaufzeit.aktualisieren()

    override suspend fun aktionAusfuehren(aktion: SpielAktion) {
        val id = UUID.randomUUID().toString()
        _zustand.value = _zustand.value.copy(ausstehendeAktionen = setOf(id))
        WlanMehrspielerLaufzeit.aktionAusfuehren(aktion.zuDto())
    }
}
