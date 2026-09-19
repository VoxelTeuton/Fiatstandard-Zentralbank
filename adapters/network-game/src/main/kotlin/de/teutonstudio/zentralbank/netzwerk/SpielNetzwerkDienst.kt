package de.teutonstudio.zentralbank.netzwerk

import de.teutonstudio.zentralbank.anwendung.AKTUELLE_ENGINE_VERSION
import de.teutonstudio.zentralbank.anwendung.SpielAblage
import de.teutonstudio.zentralbank.anwendung.SpielDienst
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerStil
import de.teutonstudio.zentralbank.fachlogik.modell.pruefePasswort
import de.teutonstudio.zentralbank.protokoll.API_VERSION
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

/**
 * Transportneutrale, serverautoritative Mehrspieler-Fassade.
 *
 * Eine Sitzung bindet ein Gerät an einen oder mehrere Spieler. Netzwerkclients senden nur
 * [SpielAktion]-Absichten; die gemeinsame Engine auf dem Host validiert und verändert den Zustand.
 */
class SpielNetzwerkDienst(
    private val ablage: SpielAblage,
    engine: SpielEngine = StandardSpielEngine(),
    ersteSpielId: Long = 1,
) {
    private data class Sitzung(
        val spielId: Long,
        val spieler: Set<SpielerId>,
        val betrachteterSpieler: SpielerId,
    )

    private val spielDienst = SpielDienst(ablage, engine)
    private val naechsteId = AtomicLong(ersteSpielId)
    private val sitzungen = ConcurrentHashMap<String, Sitzung>()
    private val spielSperren = ConcurrentHashMap<Long, Mutex>()
    private val beantworteteKommandos = ConcurrentHashMap<String, AktionErgebnisDto>()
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
            spieler = namen.mapIndexed { index, name ->
                Spieler(id = SpielerId(name), name = name, spielstil = stile[index])
            },
        )
        val gespeichert = spielDienst.spielErstellen(id, startzustand, anfrage.seed)
        return SpielErstelltDto(
            spielId = gespeichert.id.toString(),
            zustand = gespeichert.aktuellerZustand().zuDto(),
            revision = gespeichert.ereignisse.size.toLong(),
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
        sitzungen.entries.toList().forEach { (altesToken, alt) ->
            if (alt.spielId != id || alt.spieler.intersect(ids).isEmpty()) return@forEach
            val verbleibend = alt.spieler - ids
            if (verbleibend.isEmpty()) sitzungen.remove(altesToken)
            else sitzungen[altesToken] = alt.copy(
                spieler = verbleibend,
                betrachteterSpieler = alt.betrachteterSpieler.takeIf { it in verbleibend }
                    ?: verbleibend.first(),
            )
        }
        val token = neuesToken()
        sitzungen[token] = Sitzung(id, ids, betrachtet)
        return SpielSitzungDto(
            spielId = id.toString(),
            spielerId = betrachtet.wert,
            spielerIds = ids.map { it.wert },
            sessionToken = token,
            revision = gespeichert.ereignisse.size.toLong(),
        )
    }

    suspend fun erlaubteAktionen(
        id: Long,
        sessionToken: String,
        betrachteterSpieler: String? = null,
    ): ErlaubteAktionenDto {
        val sitzung = pruefeSitzung(id, sessionToken)
        val spieler = sitzung.spielerAuswaehlen(betrachteterSpieler)
        val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
        return ErlaubteAktionenDto(
            spielId = id.toString(),
            spieler = spieler.wert,
            aktionen = spielDienst.erlaubteAktionen(id, spieler).map { it.zuDto() },
            revision = gespeichert.ereignisse.size.toLong(),
        )
    }

    suspend fun beobachten(
        id: Long,
        sessionToken: String,
        betrachteterSpieler: String? = null,
    ): SpielBeobachtungAntwortDto {
        val sitzung = pruefeSitzung(id, sessionToken)
        val spieler = sitzung.spielerAuswaehlen(betrachteterSpieler)
        val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
        val zustand = gespeichert.aktuellerZustand()
        require(zustand.spieler.any { it.id == spieler }) {
            "Der Spieler der Sitzung ist nicht mehr Teil des Spiels."
        }
        return SpielBeobachtungAntwortDto(
            spielId = id.toString(),
            spieler = spieler.wert,
            revision = gespeichert.ereignisse.size.toLong(),
            beobachtung = BeobachtungsAuswertung.fuerSpieler(zustand, spieler),
        )
    }

    suspend fun aktionAusfuehren(
        id: Long,
        sessionToken: String,
        anfrage: AktionAusfuehrenAnfrageDto,
    ): AktionErgebnisDto {
        pruefeVersion(anfrage.version)
        val sitzung = pruefeSitzung(id, sessionToken)
        val kommandoSchluessel = anfrage.commandId
            .trim()
            .takeIf(String::isNotEmpty)
            ?.let { "$sessionToken:$it" }
        kommandoSchluessel?.let { beantworteteKommandos[it] }?.let { return it }

        return spielSperren.computeIfAbsent(id) { Mutex() }.withLock {
            kommandoSchluessel?.let { beantworteteKommandos[it] }?.let { return@withLock it }
            val gespeichert = spielDienst.spielLaden(id) ?: throw NetzwerkSpielNichtGefunden(id)
            val revision = gespeichert.ereignisse.size.toLong()
            anfrage.expectedRevision?.let { erwartet ->
                if (erwartet != revision) throw RevisionKonflikt(erwartet, revision)
            }

            val zustand = gespeichert.aktuellerZustand()
            val aktion = anfrage.aktion.zuDomain()
            val akteur = pruefeAkteur(zustand, aktion, sitzung.spieler)
            if (sitzung.spieler.size > 1 && aktion.brauchtGeteiltesGeraetPasswort()) {
                val bestand = zustand.spieler.single { it.id == akteur }
                require(bestand.pruefePasswort(anfrage.spielerPasswort)) {
                    "Für diese verbindliche Aktion ist das Passwort von ${bestand.name} erforderlich."
                }
            }
            val schritt = spielDienst.aktionAusfuehren(id, aktion).getOrThrow()
            val neueRevision = spielDienst.spielLaden(id)
                ?.ereignisse
                ?.size
                ?.toLong()
                ?: throw NetzwerkSpielNichtGefunden(id)
            val antwort = AktionErgebnisDto(
                spielId = id.toString(),
                zustand = schritt.zustand.zuDto(),
                ereignisse = schritt.ereignisse.map { it.zuDto() },
                revision = neueRevision,
                commandId = anfrage.commandId.trim().takeIf(String::isNotEmpty),
            )
            kommandoSchluessel?.let { beantworteteKommandos[it] = antwort }
            antwort
        }
    }

    private fun pruefeAkteur(
        zustand: SpielZustand,
        aktion: SpielAktion,
        sitzungsSpieler: Set<SpielerId>,
    ): SpielerId {
        val akteur = when (aktion) {
            is SpielAktion.SpielerStilSetzen -> aktion.spieler
            is SpielAktion.HauptbahnhofPlatzieren -> aktion.spieler
            is SpielAktion.EckGebaeudeBauen -> aktion.spieler
            is SpielAktion.EckGebaeudeAufwerten -> aktion.spieler
            is SpielAktion.SchieneBauen -> aktion.spieler
            is SpielAktion.AnlageErrichten -> aktion.spieler
            is SpielAktion.BelegungAbreissen -> aktion.spieler
            is SpielAktion.SeewegEinrichten -> aktion.spieler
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
            is SpielAktion.KriegKapitulieren -> aktion.spieler
            is SpielAktion.FriedensvertragVorschlagen -> aktion.spieler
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
        SpielAktion.ZugBeenden,
        is SpielAktion.HandelsangebotAnnehmen,
        is SpielAktion.AnleihenangebotAnnehmen -> true
        else -> false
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

class NetzwerkSpielNichtGefunden(val spielId: Long) : NoSuchElementException(
    "Spielstand $spielId wurde nicht gefunden.",
)

class UngueltigeSpielSitzung : SecurityException("Ungültige oder abgelaufene Spielsitzung.")

class UngueltigeSpielerAnmeldung : SecurityException("Spielername oder Passwort ist ungültig.")

class RevisionKonflikt(
    val erwartet: Long,
    val aktuell: Long,
) : IllegalStateException("Veralteter Spielstand: Revision $erwartet erwartet, aktuell ist $aktuell.")
