package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.fachlogik.auswertung.BewegungsKosten
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import android.content.Context
import de.teutonstudio.zentralbank.anwendung.SpielAblage
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.daten.RoomSpielPersistenz
import de.teutonstudio.zentralbank.protokoll.AktionAusfuehrenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichAntwortDto
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichSpeichernAnfrageDto
import de.teutonstudio.zentralbank.protokoll.ErlaubteAktionenDto
import de.teutonstudio.zentralbank.protokoll.SpielAktionDto
import de.teutonstudio.zentralbank.protokoll.zuDto
import de.teutonstudio.zentralbank.protokoll.zuDomain
import de.teutonstudio.zentralbank.protokoll.SpielBeobachtungAntwortDto
import de.teutonstudio.zentralbank.protokoll.SpielSitzungDto
import de.teutonstudio.zentralbank.protokoll.SpielerAnmeldungDto
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class WlanHostStatus(
    val spielId: Long,
    val adresse: String,
    val port: Int,
    val spieler: List<String>,
)

data class WlanMehrspielerZustand(
    val host: WlanHostStatus? = null,
    val gefundeneSpiele: List<WlanEndpunkt> = emptyList(),
    val sucheAktiv: Boolean = false,
    val verbundenMit: WlanEndpunkt? = null,
    val sitzung: SpielSitzungDto? = null,
    val beobachtung: SpielBeobachtungAntwortDto? = null,
    val erlaubteAktionen: ErlaubteAktionenDto? = null,
    val arbeitsbereich: ArbeitsbereichAntwortDto? = null,
    val meldung: String? = null,
    val fehler: String? = null,
)

/** Prozessweite Laufzeit, damit ein Android-Tablet weiter hosten kann, während es zur Spielansicht zurückkehrt. */
object WlanMehrspielerLaufzeit {
    private val _zustand = MutableStateFlow(WlanMehrspielerZustand())
    val zustand: StateFlow<WlanMehrspielerZustand> = _zustand.asStateFlow()

    private var appContext: Context? = null
    private var ablage: SpielAblage? = null
    private var host: WlanSpielHost? = null
    private var hostEntdeckung: WlanSpielEntdeckung? = null
    private var suchEntdeckung: WlanSpielEntdeckung? = null
    @Volatile private var client: WlanSpielClient? = null
    private val arbeitsbereichSperre = Mutex()

    @Synchronized
    fun initialisieren(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        ablage = RoomSpielPersistenz.oeffnen(app).spielAblage
    }

    fun spielstaende(context: Context): Flow<List<SpielstandUebersicht>> {
        initialisieren(context)
        return requireNotNull(ablage).spielstaendeBeobachten()
    }

    suspend fun hosten(spielId: Long) {
        val app = requireNotNull(appContext) { "WLAN-Laufzeit wurde nicht initialisiert." }
        val speicher = requireNotNull(ablage)
        runCatching {
            val gespeichert = withContext(Dispatchers.IO) {
                speicher.spielLaden(spielId) ?: error("Spielstand $spielId wurde nicht gefunden.")
            }
            val aktuellerZustand = withContext(Dispatchers.Default) {
                gespeichert.aktuellerZustand()
            }

            stoppeHost()
            val neuerHost = WlanSpielHost(SpielNetzwerkDienst(speicher), spielId)
            withContext(Dispatchers.IO) { neuerHost.starten() }
            host = neuerHost
            val adresse = WlanSpielHost.lokaleIpv4Adresse() ?: "lokale WLAN-Adresse"
            val status = WlanHostStatus(
                spielId = spielId,
                adresse = adresse,
                port = neuerHost.port,
                spieler = aktuellerZustand.spieler.map { it.name },
            )
            _zustand.value = _zustand.value.copy(
                host = status,
                meldung = "Spiel $spielId wird im lokalen WLAN angeboten.",
                fehler = null,
            )
            hostEntdeckung = WlanSpielEntdeckung(app).also { entdeckung ->
                entdeckung.hostVeroeffentlichen(
                    spielId = spielId,
                    port = neuerHost.port,
                    beiFehler = ::meldeFehler,
                )
            }
        }.onFailure { meldeFehler(it.message ?: "WLAN-Host konnte nicht gestartet werden.") }
    }

    fun stoppeHost() {
        hostEntdeckung?.close()
        hostEntdeckung = null
        host?.close()
        host = null
        _zustand.value = _zustand.value.copy(host = null, meldung = "WLAN-Host beendet.")
    }

    fun sucheStarten() {
        val app = requireNotNull(appContext) { "WLAN-Laufzeit wurde nicht initialisiert." }
        suchEntdeckung?.close()
        _zustand.value = _zustand.value.copy(
            gefundeneSpiele = emptyList(),
            sucheAktiv = true,
            fehler = null,
        )
        suchEntdeckung = WlanSpielEntdeckung(app).also { entdeckung ->
            entdeckung.spieleSuchen(
                beiFund = { fund ->
                    val bisher = _zustand.value.gefundeneSpiele
                        .filterNot { it.host == fund.host && it.port == fund.port && it.spielId == fund.spielId }
                    _zustand.value = _zustand.value.copy(
                        gefundeneSpiele = (bisher + fund).sortedBy { it.name },
                    )
                },
                beiEntfernt = { name ->
                    _zustand.value = _zustand.value.copy(
                        gefundeneSpiele = _zustand.value.gefundeneSpiele.filterNot { it.name == name },
                    )
                },
                beiFehler = ::meldeFehler,
            )
        }
    }

    fun sucheBeenden() {
        suchEntdeckung?.close()
        suchEntdeckung = null
        _zustand.value = _zustand.value.copy(sucheAktiv = false)
    }

    suspend fun beitreten(endpunkt: WlanEndpunkt, spielerName: String, passwort: String = ""): Boolean {
        return beitreten(endpunkt, listOf(SpielerAnmeldungDto(spielerName, passwort)), spielerName)
    }

    suspend fun beitreten(
        endpunkt: WlanEndpunkt,
        anmeldungen: List<SpielerAnmeldungDto>,
        betrachteterSpieler: String = anmeldungen.firstOrNull()?.spielerName.orEmpty(),
    ): Boolean {
        client = null
        _zustand.value = _zustand.value.copy(
            verbundenMit = null,
            sitzung = null,
            beobachtung = null,
            erlaubteAktionen = null,
            arbeitsbereich = null,
            meldung = null,
            fehler = null,
        )
        return runCatching {
            require(anmeldungen.isNotEmpty()) { "Bitte mindestens einen Spieler zuordnen." }
            val neuerClient = WlanSpielClient(endpunkt)
            val neueSitzung = neuerClient.beitreten(anmeldungen, betrachteterSpieler)
            client = neuerClient
            _zustand.value = _zustand.value.copy(
                verbundenMit = endpunkt,
                sitzung = neueSitzung,
                meldung = "Als ${neueSitzung.spielerId} beigetreten.",
                fehler = null,
            )
            aktualisieren()
            true
        }.getOrElse {
            meldeFehler(it.message ?: "Beitritt zum WLAN-Spiel fehlgeschlagen.")
            false
        }
    }

    suspend fun spielerWechseln(spielerId: String) {
        val sitzung = _zustand.value.sitzung ?: return
        require(spielerId in sitzung.spielerIds) { "Spieler gehört nicht zu diesem Gerät." }
        _zustand.value = _zustand.value.copy(
            sitzung = sitzung.copy(spielerId = spielerId),
            beobachtung = null,
            erlaubteAktionen = null,
            arbeitsbereich = null,
        )
        aktualisieren()
    }

    suspend fun manuellBeitreten(
        host: String,
        port: Int,
        spielId: Long,
        spielerName: String,
        passwort: String = "",
    ): Boolean = beitreten(
        WlanEndpunkt(host = host.trim(), port = port, spielId = spielId, name = "Manuell $host:$port"),
        spielerName,
        passwort,
    )

    suspend fun aktualisieren() {
        val aktuellerClient = client ?: return
        val sitzung = _zustand.value.sitzung ?: return
        runCatching {
            val (beobachtung, aktionen, arbeitsbereich) = coroutineScope {
                val beobachtung = async {
                    aktuellerClient.beobachten(sitzung.sessionToken, sitzung.spielerId)
                }
                val aktionen = async {
                    aktuellerClient.erlaubteAktionen(sitzung.sessionToken, sitzung.spielerId, bewegungenAlsAuswahl = true)
                }
                val arbeitsbereich = async {
                    arbeitsbereichSperre.withLock {
                        aktuellerClient.arbeitsbereichLaden(sitzung.sessionToken, sitzung.spielerId)
                    }
                }
                Triple(beobachtung.await(), aktionen.await(), arbeitsbereich.await())
            }
            _zustand.update { aktuell ->
                if (client !== aktuellerClient) aktuell
                else aktuell.antwortenUebernehmen(sitzung, beobachtung, aktionen, arbeitsbereich)
            }
        }.onFailure {
            if (it is CancellationException) throw it
            meldeClientFehler(aktuellerClient, sitzung, it.message ?: "WLAN-Spiel konnte nicht aktualisiert werden.")
        }
    }

    private suspend fun bewegungsAntwort(
        ids: Set<String>, revision: Long, mitReichweite: Boolean, kostenziel: KartenKante? = null,
    ): ErlaubteAktionenDto {
        val aktuellerClient = client ?: error("Keine WLAN-Verbindung.")
        val sitzung = _zustand.value.sitzung ?: error("Keine WLAN-Sitzung.")
        val antwort = aktuellerClient.bewegungsZiele(sitzung.sessionToken, sitzung.spielerId, ids, revision, mitReichweite, kostenziel)
        check(client === aktuellerClient && _zustand.value.sitzung?.spielerId == sitzung.spielerId &&
            _zustand.value.beobachtung?.revision == revision && antwort.revision == revision &&
            antwort.spielId == sitzung.spielId && antwort.spieler == sitzung.spielerId) { "Die Bewegungsprüfung gehört nicht mehr zum aktuellen Spielstand." }
        return antwort
    }

    suspend fun bewegungskosten(ids: Set<String>, revision: Long, ziel: KartenKante): BewegungsKosten? =
        bewegungsAntwort(ids, revision, mitReichweite = true, kostenziel = ziel).bewegungskosten

    suspend fun bewegungsZiele(ids: Set<String>, revision: Long, mitReichweite: Boolean = false): List<SpielAktion> {
        val antwort = bewegungsAntwort(ids, revision, mitReichweite)
        val ziele = antwort.erreichbareKanten ?: return antwort.aktionen.map { it.zuDomain() }
        val spieler = de.teutonstudio.zentralbank.fachlogik.modell.SpielerId(antwort.spieler)
        val auswahl = ids.sorted()
        return ziele.map { ziel ->
            if (auswahl.size == 1) SpielAktion.KriegsEinheitBewegen(spieler, auswahl.single(), ziel)
            else SpielAktion.KriegsEinheitenBewegen(spieler, auswahl, ziel)
        }
    }

    suspend fun lagerbericht(aktion: SpielAktion.LagerAktion.Verlagern, revision: Long):
        de.teutonstudio.zentralbank.fachlogik.auswertung.LagerVerlagerungsbericht {
        val aktuellerClient = client ?: error("Keine WLAN-Verbindung.")
        val sitzung = _zustand.value.sitzung ?: error("Keine WLAN-Sitzung.")
        val bericht = aktuellerClient.lagerbericht(sitzung.sessionToken, sitzung.spielerId,
            de.teutonstudio.zentralbank.protokoll.LagerberichtAnfrageDto(expectedRevision = revision, aktion = aktion))
        check(client === aktuellerClient && _zustand.value.sitzung?.spielerId == sitzung.spielerId &&
            _zustand.value.beobachtung?.revision == revision) { "Der Bericht gehört zu einem älteren Spielstand." }
        return bericht
    }

    /** Trennt nur den lokalen Client; ein eventuell auf diesem Gerät laufender Host bleibt aktiv. */
    fun verbindungVerlassen() {
        client = null
        _zustand.value = _zustand.value.copy(
            verbundenMit = null,
            sitzung = null,
            beobachtung = null,
            erlaubteAktionen = null,
            arbeitsbereich = null,
            meldung = "WLAN-Verbindung verlassen.",
            fehler = null,
        )
    }

    private val auftraege = WlanAuftraege()

    suspend fun aktionAusfuehren(
        aktion: SpielAktionDto,
        spielerPasswort: String = "",
        spielerPasswoerter: Map<String, String> = emptyMap(),
        erwarteteRevision: Long? = null,
    ): Boolean {
        val aktuellerClient = client ?: return false
        val stand = _zustand.value
        val sitzung = stand.sitzung ?: return false
        val revision = erwarteteRevision ?: stand.erlaubteAktionen?.revision
            ?: stand.beobachtung?.revision ?: sitzung.revision
        val ziel = stand.verbundenMit ?: return false
        val schluessel = WlanAuftrag(ziel.copy(name = ""), sitzung.spielerId, revision, aktion)
        return try {
            val gesendet = auftraege.senden(schluessel) { id ->
                aktuellerClient.aktionAusfuehren(
                    sitzung.sessionToken,
                    AktionAusfuehrenAnfrageDto(
                        aktion = aktion, commandId = id, expectedRevision = revision,
                        spielerPasswort = spielerPasswort, spielerPasswoerter = spielerPasswoerter,
                    ),
                )
            }
            if (gesendet) aktualisieren()
            gesendet
        } catch (abbruch: CancellationException) {
            throw abbruch
        } catch (ursache: Exception) {
            if (_zustand.value.sitzung == sitzung) {
                aktualisieren()
                meldeFehler(ursache.message ?: "WLAN-Aktion wurde abgelehnt.")
            }
            false
        }
    }

    suspend fun planAendern(id: String?, ersatz: de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion? = null,
        bereich: de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag? = null,
        legacyPreis: de.teutonstudio.zentralbank.fachlogik.modell.Geld? = null,
        erwarteteRevision: Long? = null,
    ) {
        val aktuellerClient = client ?: return
        val sitzung = _zustand.value.sitzung ?: return
        val revision = erwarteteRevision ?: _zustand.value.beobachtung?.revision ?: return
        runCatching {
            aktuellerClient.planAendern(sitzung.sessionToken, sitzung.spielerId,
                de.teutonstudio.zentralbank.protokoll.PlanAendernAnfrageDto(
                    expectedRevision = revision, eintragId = id,
                    ersatz = ersatz?.let { it.zuDto() }, legacyPreis = legacyPreis, bereich = bereich,
                ))
            aktualisieren()
        }.onFailure { meldeFehler(it.message ?: "Planung konnte nicht geändert werden."); aktualisieren() }
    }

    suspend fun planAlternativen(id: String): List<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion> {
        val aktuellerClient = client ?: return emptyList()
        val sitzung = _zustand.value.sitzung ?: return emptyList()
        return runCatching {
            aktuellerClient.planAlternativen(sitzung.sessionToken, sitzung.spielerId, id).aktionen.map { it.zuDomain() }
        }.getOrElse { meldeFehler(it.message ?: "Alternativen konnten nicht geladen werden."); emptyList() }
    }

    suspend fun arbeitsbereichSpeichern(eventSchemaVersion: Int, inhalt: JsonElement) {
        val aktuellerClient = client ?: return
        val sitzung = _zustand.value.sitzung ?: return
        runCatching {
            val gespeichert = arbeitsbereichSperre.withLock {
                aktuellerClient.arbeitsbereichSpeichern(
                    token = sitzung.sessionToken,
                    spieler = sitzung.spielerId,
                    anfrage = ArbeitsbereichSpeichernAnfrageDto(
                        eventSchemaVersion = eventSchemaVersion,
                        inhalt = inhalt,
                    ),
                )
            }
            _zustand.update { aktuell ->
                if (client !== aktuellerClient) aktuell else aktuell.arbeitsbereichUebernehmen(sitzung, gespeichert)
            }
        }.onFailure {
            if (it is CancellationException) throw it
            meldeClientFehler(aktuellerClient, sitzung, it.message ?: "Arbeitsbereich konnte nicht gespeichert werden.")
        }
    }

    fun fehlerVerwerfen() {
        _zustand.value = _zustand.value.copy(fehler = null)
    }

    private fun meldeFehler(meldung: String) {
        _zustand.value = _zustand.value.copy(fehler = meldung, meldung = null)
    }

    private fun meldeClientFehler(anfrageClient: WlanSpielClient, sitzung: SpielSitzungDto, meldung: String) {
        _zustand.update { aktuell ->
            if (client !== anfrageClient || !aktuell.passtZu(sitzung)) aktuell
            else aktuell.copy(fehler = meldung, meldung = null)
        }
    }
}

internal data class WlanAuftrag(
    val ziel: WlanEndpunkt, val spieler: String, val revision: Long, val aktion: SpielAktionDto,
)

/** Hält nur die Kennung, nie die Passwortfreigabe. Ein Abbruch lässt den Empfang offen. */
internal class WlanAuftraege {
    private val laufend = mutableSetOf<WlanAuftrag>()
    private val offen = linkedMapOf<WlanAuftrag, String>()

    suspend fun senden(auftrag: WlanAuftrag, senden: suspend (String) -> Unit): Boolean {
        val id = synchronized(this) {
            if (!laufend.add(auftrag)) return false
            offen.remove(auftrag) ?: UUID.randomUUID().toString()
        }
        var bestaetigt = false
        try {
            senden(id)
            bestaetigt = true
            return true
        } finally {
            synchronized(this) {
                laufend.remove(auftrag)
                if (!bestaetigt) {
                    offen[auftrag] = id
                    if (offen.size > 32) offen.remove(offen.keys.first())
                }
            }
        }
    }
}
