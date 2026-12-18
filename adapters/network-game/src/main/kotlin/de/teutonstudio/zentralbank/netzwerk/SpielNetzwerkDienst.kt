package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.auswertung.TruppenWege
import de.teutonstudio.zentralbank.anwendung.AKTUELLE_ENGINE_VERSION
import de.teutonstudio.zentralbank.anwendung.SpielAblage
import de.teutonstudio.zentralbank.anwendung.SpielDienst
import de.teutonstudio.zentralbank.anwendung.Vertragszeichen
import de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.protokoll.PlanAendernAnfrageDto
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.belegeFuer
import de.teutonstudio.zentralbank.fachlogik.modell.fremdeVertraegeFuer
import de.teutonstudio.zentralbank.fachlogik.modell.anleiheVertraegeFuer
import de.teutonstudio.zentralbank.fachlogik.modell.aussenhandelsbelegeFuer
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerStil
import de.teutonstudio.zentralbank.fachlogik.modell.pruefePasswort
import de.teutonstudio.zentralbank.protokoll.API_VERSION
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichAntwortDto
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichSpeichernAnfrageDto
import de.teutonstudio.zentralbank.protokoll.AktionAusfuehrenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.AktionErgebnisDto
import de.teutonstudio.zentralbank.protokoll.ErlaubteAktionenDto
import de.teutonstudio.zentralbank.protokoll.SpielBeitretenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.SpielBeobachtungAntwortDto
import de.teutonstudio.zentralbank.protokoll.SpielErstellenAnfrageDto
import de.teutonstudio.zentralbank.protokoll.SpielErstelltDto
import de.teutonstudio.zentralbank.protokoll.SpielLadenAntwortDto
import de.teutonstudio.zentralbank.protokoll.SpielSitzungDto
import de.teutonstudio.zentralbank.protokoll.zuDomain
import de.teutonstudio.zentralbank.protokoll.zuDto
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * Transportneutrale, serverautoritative Mehrspieler-Fassade.
 *
 * Eine Sitzung bindet ein Gerät an einen oder mehrere Spieler. Netzwerkclients senden nur
 * [SpielAktion]-Absichten; die gemeinsame Engine auf dem Host validiert und verändert den Zustand.
 */
class SpielNetzwerkDienst(
    private val ablage: SpielAblage,
    private val engine: SpielEngine = StandardSpielEngine(automatischenProzugBeginnen = false),
    ersteSpielId: Long = 1,
) {
    private val json = Json { encodeDefaults = true }
    private data class Sitzung(
        val spielId: Long,
        val spieler: Set<SpielerId>,
        val betrachteterSpieler: SpielerId,
    )

    private val spielDienst = SpielDienst(ablage, engine)
    private val naechsteId = AtomicLong(ersteSpielId)
    private val sitzungen = ConcurrentHashMap<String, Sitzung>()
    private val schreibrechte = ConcurrentHashMap<Pair<Long, SpielerId>, String>()
    private val spielSperren = ConcurrentHashMap<Long, Mutex>()
    private val zufall = SecureRandom()

    suspend fun erstellen(anfrage: SpielErstellenAnfrageDto): SpielErstelltDto {
        pruefeVersion(anfrage.version)
        val namen = anfrage.spielerNamen.map(String::trim)
        require(namen.size in 3..7) { "Ein mk2-Spiel benötigt drei bis sieben Spieler." }
        require(namen.all(String::isNotBlank)) { "Spielernamen dürfen nicht leer sein." }
        require(namen.distinct().size == namen.size) { "Spielernamen müssen eindeutig sein." }
        require(anfrage.spielstile.isEmpty() || anfrage.spielstile.size == namen.size) {
            "Spielstile müssen entweder leer sein oder für jeden Spieler angegeben werden."
        }
        val stile = if (anfrage.spielstile.isEmpty()) {
            List(namen.size) { SpielerStil.VORSICHTIG }
        } else {
            anfrage.spielstile.map { SpielerStil.valueOf(it) }
        }
        val id = freieId()
        val startzustand = SpielZustand(
            zonenwirtschaftAktiv = true,
            bankUndOffshoreRegelnAktiv = true,
            lagerwirtschaft = de.teutonstudio.zentralbank.fachlogik.modell.Lagerwirtschaft(),
            spieler = namen.mapIndexed { index, name ->
                Spieler(id = SpielerId(name), name = name, spielstil = stile[index])
            },
        )
        val gespeichert = spielDienst.spielErstellen(id, startzustand.neuesRegelprofil(), anfrage.seed)
        return SpielErstelltDto(
            spielId = gespeichert.id.toString(),
            zustand = gespeichert.aktuellerZustand().zuDto(),
            revision = gespeichert.revision,
        )
    }

    suspend fun laden(id: Long): SpielLadenAntwortDto {
        val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
        return SpielLadenAntwortDto(
            spielId = id.toString(),
            engineVersion = gespeichert.engineVersion.ifBlank { AKTUELLE_ENGINE_VERSION },
            zustand = gespeichert.aktuellerZustand().zuDto(),
        )
    }

    suspend fun beitreten(id: Long, anfrage: SpielBeitretenAnfrageDto): SpielSitzungDto {
        pruefeVersion(anfrage.version)
        val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
        val anmeldungen = anfrage.anmeldungen.ifEmpty {
            listOf(de.teutonstudio.zentralbank.protokoll.SpielerAnmeldungDto(
                anfrage.spielerName,
                anfrage.passwort,
            ))
        }
        val zustand = gespeichert.aktuellerZustand()
        val spieler = anmeldungen.map { anmeldung ->
            val name = anmeldung.spielerName.trim()
            require(name.isNotBlank()) { "Spielername darf nicht leer sein." }
            val gefunden = zustand.spieler.singleOrNull { it.name == name || it.id.wert == name }
                ?: throw IllegalArgumentException("Spieler '$name' gehört nicht zu Spiel $id.")
            if (gefunden.passwortHash.isNotBlank() && !gefunden.pruefePasswort(anmeldung.passwort)) {
                throw UngueltigeSpielerAnmeldung()
            }
            gefunden
        }
        require(spieler.isNotEmpty() && spieler.map { it.id }.distinct().size == spieler.size) {
            "Jeder Spieler darf einem Gerät höchstens einmal zugeordnet werden."
        }
        val ids = spieler.mapTo(linkedSetOf()) { it.id }
        val betrachtet = anfrage.betrachteterSpieler?.let { auswahl ->
            spieler.singleOrNull { it.id.wert == auswahl || it.name == auswahl }?.id
                ?: throw IllegalArgumentException("Der betrachtete Spieler gehört nicht zur Gerätesitzung.")
        } ?: spieler.first().id
        val token = neuesToken()
        spielSperren.computeIfAbsent(id) { Mutex() }.withLock {
            if (zustand.mk3) ids.forEach { schreibrechte[id to it] = token }
            sitzungen[token] = Sitzung(id, ids, betrachtet)
        }
        return SpielSitzungDto(
            spielId = id.toString(),
            spielerId = betrachtet.wert,
            spielerIds = ids.map { it.wert },
            sessionToken = token,
            revision = gespeichert.revision,
        )
    }

    suspend fun erlaubteAktionen(
        id: Long,
        sessionToken: String,
        betrachteterSpieler: String? = null,
        bewegungenAlsAuswahl: Boolean = false,
    ): ErlaubteAktionenDto {
        val sitzung = pruefeSitzung(id, sessionToken)
        val spieler = sitzung.spielerAuswaehlen(betrachteterSpieler)
        val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
        val spiel = gespeichert.sitzung(engine)
        val stand = if (spiel.zustand.aktiverSpieler == spieler) spiel.vorschauZustand else spiel.zustand
        return ErlaubteAktionenDto(
            spielId = id.toString(),
            spieler = spieler.wert,
            aktionen = (if (bewegungenAlsAuswahl) spiel.erlaubteAktionenOhneTruppenbewegungen(stand, spieler)
                else spiel.erlaubteAktionen(spieler)).map { it.zuDto() },
            revision = gespeichert.revision,
            bewegungsStapel = if (bewegungenAlsAuswahl && stand.ergebnis == null) {
                de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueAuswertung.eintraege(
                    stand, de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueBereich.TRUPPEN)
                    .takeIf { stand.aktiverSpieler == spieler }.orEmpty()
                    .map { de.teutonstudio.zentralbank.protokoll.BewegungsStapelDto(it.titel, it.einheitenIds,
                        stand.karte?.belegung?.kriegseinheitenNachId?.get(it.einheitenIds.first())?.position) }
            } else if (bewegungenAlsAuswahl) emptyList() else null,
        )
    }

    suspend fun bewegungsZiele(id: Long, token: String, auswahl: String?, anfrage: de.teutonstudio.zentralbank.protokoll.BewegungsZieleAnfrageDto,
        mitReichweite: Boolean = false,
        kostenziel: KartenKante? = null,
    ): ErlaubteAktionenDto {
        pruefeVersion(anfrage.version)
        val spieler = pruefeSitzung(id, token).spielerAuswaehlen(auswahl)
        val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
        if (gespeichert.revision != anfrage.expectedRevision) throw RevisionKonflikt(anfrage.expectedRevision, gespeichert.revision)
        require(anfrage.einheitenIds.size == anfrage.einheitenIds.toSet().size) { "Jede Kriegseinheit darf nur einmal gewählt werden." }
        val spiel = gespeichert.sitzung(engine)
        val stand = if (spiel.zustand.aktiverSpieler == spieler) spiel.vorschauZustand else spiel.zustand
        if (kostenziel != null) {
            require(stand.aktiverSpieler == spieler) { "Nur der aktive Spieler kann Bewegungen prüfen." }
            val ids = anfrage.einheitenIds
            val aktion = if (ids.size == 1) SpielAktion.KriegsEinheitBewegen(spieler, ids.single(), kostenziel)
                else SpielAktion.KriegsEinheitenBewegen(spieler, ids, kostenziel)
            // Auf dem Vorschauzustand prüfen, ohne einen Planschritt zu speichern.
            val schritt = engine.anwenden(stand, aktion).getOrThrow()
            val kosten = schritt.ereignisse.firstNotNullOf { TruppenWege.kostenaufstellung(stand, it) }
            return ErlaubteAktionenDto(spielId = id.toString(), spieler = spieler.wert,
                aktionen = emptyList(), revision = gespeichert.revision, bewegungskosten = kosten)
        }
        if (mitReichweite) return ErlaubteAktionenDto(
            spielId = id.toString(), spieler = spieler.wert, aktionen = emptyList(), revision = gespeichert.revision,
            erreichbareKanten = TruppenWege.erreichbareZiele(stand, spieler, anfrage.einheitenIds),
        )
        val aktionen = de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueAuswertung.legaleEinzelschritte(
            stand, spieler, anfrage.einheitenIds.toSet(), engine)
        return ErlaubteAktionenDto(spielId = id.toString(), spieler = spieler.wert,
            aktionen = aktionen.map { it.zuDto() }, revision = gespeichert.revision)
    }

    suspend fun lagerbericht(
        id: Long, token: String, auswahl: String?,
        anfrage: de.teutonstudio.zentralbank.protokoll.LagerberichtAnfrageDto,
    ): de.teutonstudio.zentralbank.fachlogik.auswertung.LagerVerlagerungsbericht {
        pruefeVersion(anfrage.version)
        val spieler = pruefeSitzung(id, token).spielerAuswaehlen(auswahl)
        require(anfrage.aktion.spieler == spieler) { "Die Anfrage gehört einem anderen Spieler." }
        val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
        if (gespeichert.revision != anfrage.expectedRevision) {
            throw RevisionKonflikt(anfrage.expectedRevision, gespeichert.revision)
        }
        val stand = gespeichert.sitzung(engine).vorschauZustand
        require(stand.aktiverSpieler == spieler &&
            stand.zugStatus?.phase != de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase.Prozug) {
            "Verlagerung ist im eigenen Zug möglich."
        }
        val aktion = anfrage.aktion
        return de.teutonstudio.zentralbank.fachlogik.auswertung.LagerAuswertung.verlagerung(
            stand, spieler, aktion.von, aktion.nach, aktion.mengen,
        ).getOrThrow()
    }

    suspend fun beobachten(
        id: Long,
        sessionToken: String,
        betrachteterSpieler: String? = null,
        mitRohstoffPlan: Boolean = false,
        mitPlanVerlauf: Boolean = false,
        mitRundenwerten: Boolean = false,
        mitZwischenpreisen: Boolean = false,
        mitBankdetails: Boolean = false,
        mitMilitaer: Boolean = false,
        mitKapitalverlauf: Boolean = false,
        mitLagerplan: Boolean = false,
    ): SpielBeobachtungAntwortDto {
        val sitzung = pruefeSitzung(id, sessionToken)
        val spieler = sitzung.spielerAuswaehlen(betrachteterSpieler)
        val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
        val planSitzung = gespeichert.sitzung(engine)
        val zustand = if (planSitzung.zustand.aktiverSpieler == spieler) planSitzung.vorschauZustand else planSitzung.zustand
        require(zustand.spieler.any { it.id == spieler }) {
            "Der Spieler der Sitzung ist nicht mehr Teil des Spiels."
        }
        val auswertung = planSitzung.planAuswertung(spieler)
        return SpielBeobachtungAntwortDto(
            spielId = id.toString(),
            spieler = spieler.wert,
            revision = gespeichert.revision,
            beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, spieler,
                planSitzung.zustand.zugStatus?.takeIf { it.spieler == spieler }?.prozug,
                mitZwischenpreisen = mitZwischenpreisen, mitBankdetails = mitBankdetails, mitMilitaer = mitMilitaer,
                mitGeldfluessen = mitKapitalverlauf, mitLagerplan = mitLagerplan).copy(
                    fremdeVertraege = planSitzung.vorschauZustand.fremdeVertraegeFuer(spieler),
                    handelsbelege = planSitzung.vorschauZustand.belegeFuer(spieler),
                    aussenhandelsbelege = planSitzung.vorschauZustand.aussenhandelsbelegeFuer(spieler),
                    anleiheVertraege = planSitzung.vorschauZustand.anleiheVertraegeFuer(spieler)),
            plan = planSitzung.planFuer(spieler),
            gegenzeichnungen = planSitzung.zustand.aktiverSpieler?.let { planSitzung.planFuer(it) }
                ?.rueckabwicklungen.orEmpty().filter { it.gegenpartei == spieler && !it.fertig },
            planKonflikte = auswertung?.konflikte.orEmpty(),
            planVerlauf = if (mitPlanVerlauf) auswertung?.verlauf?.let {
                if (mitMilitaer) it else it.copy(bewegungen = emptyList())
            } else null,
            rundenwerte = if (mitRundenwerten) zustand.rundenwerte else null,
            kapitalverlauf = if (mitKapitalverlauf) de.teutonstudio.zentralbank.fachlogik.auswertung.KapitalAuswertung
                .verlauf(planSitzung.rundenZustaende(), zustand, planSitzung.bankzinsen()) else null,
            einigungen = planSitzung.einigungen.filter { spieler in it.beteiligte || it.spieler == spieler },
            rohstoffPlan = if (mitRohstoffPlan) planSitzung.phasenRohstoffBestand(spieler) else null,
        )
    }

    suspend fun arbeitsbereichLaden(
        id: Long,
        sessionToken: String,
        betrachteterSpieler: String? = null,
    ): ArbeitsbereichAntwortDto {
        val spieler = pruefeSitzung(id, sessionToken).spielerAuswaehlen(betrachteterSpieler)
        val datensatz = spielDienst.arbeitsbereichLaden(id, spieler)
        return ArbeitsbereichAntwortDto(
            spielId = id.toString(),
            spieler = spieler.wert,
            revision = datensatz?.revision ?: 0L,
            eventSchemaVersion = datensatz?.eventSchemaVersion ?: 1,
            inhalt = datensatz?.inhalt ?: JsonObject(emptyMap()),
        )
    }

    suspend fun arbeitsbereichSpeichern(
        id: Long,
        sessionToken: String,
        betrachteterSpieler: String? = null,
        anfrage: ArbeitsbereichSpeichernAnfrageDto,
    ): ArbeitsbereichAntwortDto {
        pruefeVersion(anfrage.version)
        val spieler = pruefeSitzung(id, sessionToken).spielerAuswaehlen(betrachteterSpieler)
        val groesse = json.encodeToString(anfrage.inhalt).toByteArray(Charsets.UTF_8).size
        require(groesse <= MAX_ARBEITSBEREICH_BYTES) {
            "Der Arbeitsbereich darf höchstens $MAX_ARBEITSBEREICH_BYTES Byte groß sein."
        }
        val events = (anfrage.inhalt as? JsonObject)?.get("events") as? JsonArray
        require(events == null || events.size <= MAX_EVENTS_PRO_ARBEITSBEREICH) {
            "Ein Arbeitsbereich darf höchstens $MAX_EVENTS_PRO_ARBEITSBEREICH Events enthalten."
        }
        val datensatz = spielSperren.computeIfAbsent(id) { Mutex() }.withLock {
            pruefeSchreibrecht(id, spieler, sessionToken)
            spielDienst.arbeitsbereichSpeichern(id, spieler, anfrage.eventSchemaVersion, anfrage.inhalt)
        }
        return ArbeitsbereichAntwortDto(
            spielId = id.toString(),
            spieler = spieler.wert,
            revision = datensatz.revision,
            eventSchemaVersion = datensatz.eventSchemaVersion,
            inhalt = datensatz.inhalt,
        )
    }

    suspend fun aktionAusfuehren(
        id: Long,
        sessionToken: String,
        anfrage: AktionAusfuehrenAnfrageDto,
    ): AktionErgebnisDto {
        pruefeVersion(anfrage.version)
        val kommandoSchluessel = anfrage.commandId.trim().takeIf(String::isNotEmpty)
        require(kommandoSchluessel == null || kommandoSchluessel.length <= 128)
        return spielSperren.computeIfAbsent(id) { Mutex() }.withLock {
            val sitzung = pruefeSitzung(id, sessionToken)
            val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
            val aktion = anfrage.aktion.zuDomain()
            kommandoSchluessel?.let { gespeichert.auftraege[it] }?.let { beleg ->
                require(beleg.spieler in sitzung.spieler && beleg.aktion == aktion && beleg.basis == anfrage.expectedRevision) {
                    "Diese Auftragskennung ist bereits für einen anderen Befehl vergeben."
                }
                val stand = gespeichert.copy(ereignisse = gespeichert.ereignisse.take(beleg.bis)).aktuellerZustand()
                return@withLock AktionErgebnisDto(
                    spielId = id.toString(), zustand = stand.bestaetigung(beleg.spieler), revision = beleg.revision,
                    ereignisse = if (stand.mk3) emptyList() else gespeichert.ereignisse.subList(beleg.von, beleg.bis).map { it.zuDto() },
                    commandId = kommandoSchluessel,
                )
            }
            val revision = gespeichert.revision
            anfrage.expectedRevision?.let { erwartet ->
                if (erwartet != revision) throw RevisionKonflikt(erwartet, revision)
            }

            val zustand = gespeichert.aktuellerZustand()
            if (zustand.mk3 && (aktion is SpielAktion.FrachtschiffBauen || aktion is SpielAktion.EckGebaeudeBauen || aktion.istAnnahme())) {
                require(anfrage.expectedRevision != null) { "Diese Bindung erfordert die aktuelle Spielrevision." }
            }
            val akteur = pruefeAkteur(zustand, aktion, sitzung.spieler)
            pruefeSchreibrecht(id, akteur, sessionToken)
            if (zustand.mk3 && zustand.spieler.any { it.id == akteur && it.steuerung == SpielerSteuerung.MENSCH }) {
                val zeichen = when (aktion) {
                    is SpielAktion.HandelsangebotErstellen -> aktion.kuerzel
                    is SpielAktion.HandelsangebotAnnehmen -> aktion.kuerzel
                    is SpielAktion.AnleihenangebotErstellen -> aktion.verkaeuferZeichen
                    is SpielAktion.AnleihenangebotAnnehmen -> aktion.kaeuferZeichen
                    is SpielAktion.AnleiheEmittieren -> aktion.zeichnung?.emittent.orEmpty()
                    is SpielAktion.AnleiheAufstocken -> aktion.zeichnung?.emittent.orEmpty()
                    is SpielAktion.AnleiheFreiwilligZurueckkaufen -> aktion.unterschriften?.kaeufer.orEmpty()
                    else -> null
                }
                require(zeichen == null || Vertragszeichen.gueltig(zeichen)) {
                    "Für den Vertrag ist ein gültiges Kürzel oder eine Zeichnung erforderlich."
                }
            }
            // Direkte Zweiparteienverträge sind nur am gemeinsam autorisierten Gerät möglich.
            // Getrennte Geräte verwenden ein Angebot und eine eigene Gegenzeichnung.
            val gegenkonto = when (aktion) {
                is SpielAktion.AnleiheEmittieren -> aktion.erwerber
                is SpielAktion.AnleiheAufstocken -> AnleihenAuswertung.besitzer(zustand, aktion.alteAnleihe)
                is SpielAktion.AnleiheFreiwilligZurueckkaufen -> AnleihenAuswertung.besitzer(zustand, aktion.anleihe)
                else -> null
            }
            if (zustand.mk3 && gegenkonto is KontoId.Spieler) {
                require(gegenkonto.id in sitzung.spieler) { "Die Gegenpartei muss auf ihrem eigenen Gerät unterschreiben." }
                pruefeSchreibrecht(id, gegenkonto.id, sessionToken)
                val partner = zustand.spieler.single { it.id == gegenkonto.id }
                require(partner.passwortHash.isBlank() || partner.pruefePasswort(anfrage.spielerPasswoerter[partner.id.wert].orEmpty())) {
                    "Für den Vertrag ist das Passwort von ${partner.name} erforderlich."
                }
            }
            if (aktion.istWaffenstillstandsAntwort() || aktion is SpielAktion.KriegsurkundeBeantworten) {
                require(anfrage.expectedRevision != null) { "Die Antwort benötigt die aktuelle Spielrevision." }
            }
            if (sitzung.spieler.size > 1 && aktion.brauchtGeteiltesGeraetPasswort()) {
                val passwoerter = anfrage.spielerPasswoerter.toMutableMap().apply {
                    if (akteur.wert !in this && anfrage.spielerPasswort.isNotBlank()) {
                        put(akteur.wert, anfrage.spielerPasswort)
                    }
                }
                val freizugebendeSpieler = if (aktion == SpielAktion.ZugBeenden) {
                    zugwechselSpieler(zustand)
                } else {
                    listOf(zustand.spieler.single { it.id == akteur })
                }
                freizugebendeSpieler
                    .filter { it.passwortHash.isNotBlank() }
                    .forEach { bestand ->
                        require(bestand.pruefePasswort(passwoerter[bestand.id.wert].orEmpty())) {
                            "Für diese verbindliche Aktion ist das Passwort von ${bestand.name} erforderlich."
                        }
                }
            }
            require(aktion.istSofortigeVerhandlung() || aktion.istAnnahme() || akteur == zustand.aktiverSpieler) {
                "Nur der aktive Spieler darf seine Phase planen oder abschließen."
            }
            if (aktion is SpielAktion.ProzugAbschliessen || aktion == SpielAktion.ZugBeenden ||
                aktion is SpielAktion.StartaufstellungBestaetigen
            ) {
                require(anfrage.expectedRevision != null) { "Ein Phasenabschluss benötigt die aktuelle Spielrevision." }
            }
            val schritt = spielDienst.aktionAusfuehren(id, aktion, kommandoSchluessel, akteur, anfrage.expectedRevision).getOrThrow()
            val neuerStand = spielDienst.spielLaden(id)
                ?: throw NetzwerkSpielNichtGefunden(id)
            val antwort = AktionErgebnisDto(
                spielId = id.toString(),
                zustand = neuerStand.aktuellerZustand().bestaetigung(akteur),
                ereignisse = if (zustand.mk3) emptyList() else schritt.ereignisse.map { it.zuDto() },
                revision = neuerStand.revision,
                commandId = anfrage.commandId.trim().takeIf(String::isNotEmpty),
            )
            antwort
        }
    }

    // Autorisierte Vorschauen und Belege kommen über die Beobachtung, auch bei Wiederholungen.
    private fun SpielZustand.bestaetigung(akteur: SpielerId) = zuDto().let { dto ->
        if (mk3) dto.copy(spieler = dto.spieler.filter { it.id == akteur.wert }) else dto
    }

    suspend fun planAlternativen(id: Long, token: String, auswahl: String?, eintragId: String): de.teutonstudio.zentralbank.protokoll.PlanAlternativenDto {
        val spieler = pruefeSitzung(id, token).spielerAuswaehlen(auswahl)
        val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
        return de.teutonstudio.zentralbank.protokoll.PlanAlternativenDto(
            gespeichert.sitzung(engine).planAlternativen(spieler, eintragId).map { it.zuDto() },
        )
    }

    suspend fun planAendern(
        id: Long,
        sessionToken: String,
        betrachteterSpieler: String?,
        anfrage: PlanAendernAnfrageDto,
        mitRohstoffPlan: Boolean = false,
        mitPlanVerlauf: Boolean = false,
        mitRundenwerten: Boolean = false,
        mitZwischenpreisen: Boolean = false,
        mitBankdetails: Boolean = false,
        mitMilitaer: Boolean = false,
        mitKapitalverlauf: Boolean = false,
        mitLagerplan: Boolean = false,
    ): SpielBeobachtungAntwortDto {
        pruefeVersion(anfrage.version)
        return spielSperren.computeIfAbsent(id) { Mutex() }.withLock {
            val spieler = pruefeSitzung(id, sessionToken).spielerAuswaehlen(betrachteterSpieler)
            val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
            if (gespeichert.revision != anfrage.expectedRevision) throw RevisionKonflikt(anfrage.expectedRevision, gespeichert.revision)
            pruefeSchreibrecht(id, spieler, sessionToken)
            require(gespeichert.aktuellerZustand().aktiverSpieler == spieler ||
                anfrage.bereich?.art in setOf(Bereichsauftrag.Art.GEGENZEICHNEN, Bereichsauftrag.Art.ABBRECHEN)) {
                "Die Planung gehört einem anderen Spieler."
            }
            val ersatz = anfrage.ersatz?.zuDomain()
            if (ersatz != null) require(pruefeAkteur(gespeichert.aktuellerZustand(), ersatz, setOf(spieler)) == spieler)
            spielDienst.planAendern(id, spieler, anfrage.eintragId, ersatz, anfrage.legacyPreis, anfrage.bereich).getOrThrow()
            beobachten(id, sessionToken, spieler.wert, mitRohstoffPlan, mitPlanVerlauf, mitRundenwerten, mitZwischenpreisen, mitBankdetails, mitMilitaer, mitKapitalverlauf, mitLagerplan)
        }
    }

    private fun pruefeAkteur(
        zustand: SpielZustand,
        aktion: SpielAktion,
        sitzungsSpieler: Set<SpielerId>,
    ): SpielerId {
        val akteur = when (aktion) {
            is SpielAktion.LagerAktion -> aktion.spieler
            is SpielAktion.SpielerStilSetzen -> aktion.spieler
            is SpielAktion.HauptbahnhofPlatzieren -> aktion.spieler
            is SpielAktion.StartaufstellungBestaetigen -> aktion.spieler
            is SpielAktion.EckGebaeudeBauen -> aktion.spieler
            is SpielAktion.EckGebaeudeAufwerten -> aktion.spieler
            is SpielAktion.SchieneBauen -> aktion.spieler
            is SpielAktion.AnlageErrichten -> aktion.spieler
            is SpielAktion.BelegungAbreissen -> aktion.spieler
            is SpielAktion.FrachtschiffBauen -> aktion.spieler
            is SpielAktion.SeewegEinrichten -> aktion.spieler
            is SpielAktion.Offshore -> aktion.spieler
            is SpielAktion.SeewegEntfernen -> aktion.spieler
            is SpielAktion.KriegsEinheitBauen -> aktion.spieler
            is SpielAktion.KriegsEinheitEinsetzen -> aktion.spieler
            is SpielAktion.KriegsEinheitBewegen -> aktion.spieler
            is SpielAktion.KriegsEinheitenBewegen -> aktion.spieler
            is SpielAktion.VerwaltungsruineReparieren -> aktion.spieler
            is SpielAktion.VerwaltungsruineAbreissen -> aktion.spieler
            is SpielAktion.AnleiheEmittieren -> aktion.spieler
            is SpielAktion.AnleiheFreiwilligZurueckkaufen -> aktion.spieler
            is SpielAktion.AnleiheAufstocken -> aktion.spieler
            is SpielAktion.SchuldenstrichDurchfuehren -> aktion.spieler
            is SpielAktion.HandelsangebotErstellen -> aktion.spieler
            is SpielAktion.HandelsangebotAnnehmen -> aktion.spieler
            is SpielAktion.HandelsangebotAblehnen -> aktion.spieler
            is SpielAktion.HandelsangebotZurueckziehen -> aktion.spieler
            is SpielAktion.AnleihenangebotErstellen -> aktion.spieler
            is SpielAktion.AnleihenangebotAnnehmen -> aktion.spieler
            is SpielAktion.AnleihenangebotAblehnen -> aktion.spieler
            is SpielAktion.AnleihenangebotZurueckziehen -> aktion.spieler
            is SpielAktion.ZahlungsunfaehigkeitFeststellen -> aktion.spieler
            is SpielAktion.MitAuslandHandeln -> aktion.spieler
            is SpielAktion.KriegErklaeren -> aktion.aggressor
            is SpielAktion.KriegsAllianzBeitreten -> aktion.spieler
            is SpielAktion.WaffenstillstandAnbieten -> aktion.spieler
            is SpielAktion.WaffenstillstandAnnehmen -> aktion.spieler
            is SpielAktion.WaffenstillstandAblehnen -> aktion.spieler
            is SpielAktion.WaffenstillstandZurueckziehen -> aktion.spieler
            is SpielAktion.KriegKapitulieren -> aktion.spieler
            is SpielAktion.FriedensvertragVorschlagen -> aktion.spieler
            is SpielAktion.KriegsurkundeBeantworten -> aktion.spieler
            is SpielAktion.FriedensvertragAnnehmen -> aktion.spieler
            is SpielAktion.UnabhaengigenFriedenSchliessen -> aktion.spieler
            is SpielAktion.RessourcenUebertragen -> aktion.spieler
            is SpielAktion.RohstoffHandeln -> throw IllegalArgumentException(
                "Direkter bilateraler Rohstoffhandel ist über WLAN nicht zulässig; " +
                    "Handelsangebot erstellen und von der Gegenpartei annehmen lassen.",
            )
            is SpielAktion.ProzugBeginnen,
            is SpielAktion.VerarbeitungAusfuehren,
            is SpielAktion.VerwaltungsstandortVersorgen,
            is SpielAktion.VerbindlichkeitBegleichen,
            is SpielAktion.ProzugVarianteAnwenden,
            is SpielAktion.ProzugAbschliessen,
            SpielAktion.ZugBeenden,
            is SpielAktion.WarenkorbAendern -> zustand.aktiverSpieler
                ?: throw IllegalStateException("Es ist kein Spieler aktiv.")
        }
        require(akteur in sitzungsSpieler) {
            "Die Gerätesitzung darf keine Aktion für Spieler ${akteur.wert} ausführen."
        }
        return akteur
    }

    private fun Sitzung.spielerAuswaehlen(auswahl: String?): SpielerId {
        if (auswahl == null) return betrachteterSpieler
        return spieler.singleOrNull { it.wert == auswahl } ?: throw UngueltigeSpielSitzung()
    }

    private fun SpielAktion.brauchtGeteiltesGeraetPasswort(): Boolean = when (this) {
        is SpielAktion.KriegsurkundeBeantworten,
        SpielAktion.ZugBeenden,
        is SpielAktion.ProzugAbschliessen,
        is SpielAktion.HandelsangebotAnnehmen,
        is SpielAktion.AnleihenangebotAnnehmen -> true
        else -> istWaffenstillstandsAntwort()
    }

    private fun zugwechselSpieler(zustand: SpielZustand): List<de.teutonstudio.zentralbank.fachlogik.modell.Spieler> {
        val aktuell = zustand.spieler.firstOrNull { it.id == zustand.aktiverSpieler } ?: return emptyList()
        val naechster = de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung.naechsterSpieler(zustand)
        return listOfNotNull(aktuell, naechster).distinctBy { it.id }
    }

    private fun pruefeSchreibrecht(id: Long, spieler: SpielerId, token: String) {
        schreibrechte[id to spieler]?.let { if (it != token) throw UngueltigeSpielSitzung() }
    }

    private fun pruefeSitzung(id: Long, token: String): Sitzung {
        val normalisiert = token.trim()
        if (normalisiert.isEmpty()) throw UngueltigeSpielSitzung()
        val sitzung = sitzungen[normalisiert] ?: throw UngueltigeSpielSitzung()
        if (sitzung.spielId != id) throw UngueltigeSpielSitzung()
        return sitzung
    }

    private suspend fun freieId(): Long {
        while (true) {
            val kandidat = naechsteId.getAndIncrement()
            if (ablage.spielLaden(kandidat) == null) return kandidat
        }
    }

    private fun neuesToken(): String {
        val bytes = ByteArray(32)
        zufall.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun pruefeVersion(version: Int) {
        require(version == API_VERSION) {
            "API-Version $version wird nicht unterstützt; erwartet wird $API_VERSION."
        }
    }
}

private const val MAX_EVENTS_PRO_ARBEITSBEREICH = 64
private const val MAX_ARBEITSBEREICH_BYTES = 256 * 1024

class NetzwerkSpielNichtGefunden(val spielId: Long) : NoSuchElementException(
    "Spielstand $spielId wurde nicht gefunden.",
)

class UngueltigeSpielSitzung : SecurityException("Ungültige oder abgelaufene Spielsitzung.")

class UngueltigeSpielerAnmeldung : SecurityException("Spielername oder Passwort ist ungültig.")

class RevisionKonflikt(
    val erwartet: Long,
    val aktuell: Long,
) : IllegalStateException("Veralteter Spielstand: Revision $erwartet erwartet, aktuell ist $aktuell.")
