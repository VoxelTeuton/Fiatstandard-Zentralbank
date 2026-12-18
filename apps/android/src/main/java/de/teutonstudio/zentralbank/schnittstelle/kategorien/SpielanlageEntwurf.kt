package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import de.teutonstudio.zentralbank.daten.zuordnung.zuBauteilTyp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.datenbank.Ausland
import de.teutonstudio.zentralbank.datenbank.Bauteil
import de.teutonstudio.zentralbank.datenbank.Geschäftsbank
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.Spieler
import de.teutonstudio.zentralbank.datenbank.entries
import de.teutonstudio.zentralbank.datenbank.toZahlungsmittel
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenKatalog
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.start.SpielVorlagen
import de.teutonstudio.zentralbank.protokoll.LobbyKonfigurationDto
import java.util.UUID

internal val SPIELERANZAHL = 3..7

internal class SpielanlageViewModel : ViewModel() {
    val entwurf = SpielanlageEntwurf()
}

internal enum class SpielanlageSeite {
    SPIELER, START, KARTENWAHL, AUSSTATTUNG, WIRTSCHAFT, WIRD_ANGELEGT, FERTIG
}

internal class Spielerplatz(index: Int) {
    var name by mutableStateOf("Spieler ${index + 1}")
    var botProfil by mutableStateOf<BotProfil?>(null)
}

internal class Gastgeber {
    var lobbyName by mutableStateOf("Fiatstandard WLAN-Spiel")
    var name by mutableStateOf("")
    var passwort by mutableStateOf("")
    var farbe by mutableStateOf(SpielerFarbe.ORANGE)
    var vorlage by mutableStateOf(SpielVorlagen.FREIER_AUFBAU)
    val gueltig get() = lobbyName.isNotBlank() && name.isNotBlank() && passwort.isNotBlank()
}

internal enum class Besetzung(val titel: String) {
    MENSCHEN("Nur Menschen"), GEGEN_BOTS("Gegen Bots"), ZUSCHAUEN("Nur Bots")
}

/** Gemeinsam und individuell bleiben unabhängig. Die Platznummer überlebt Umbenennungen. */
internal data class Verteilung<T>(
    val gemeinsam: T,
    val einzeln: List<T> = emptyList(),
    val jeSpieler: Boolean = false,
) {
    fun umschalten(individuell: Boolean) = copy(
        jeSpieler = individuell,
        einzeln = if (individuell && einzeln.isEmpty()) List(SPIELERANZAHL.last) { gemeinsam } else einzeln,
    )

    operator fun get(index: Int) = if (jeSpieler) einzeln[index] else gemeinsam

    fun ersetzen(index: Int, wert: T) = if (jeSpieler) {
        copy(einzeln = einzeln.toMutableList().apply { set(index, wert) })
    } else copy(gemeinsam = wert)
}

private val standard = SpielVorlagen.FREIER_AUFBAU

internal data class Startausstattung(
    val geld: Verteilung<Long> = Verteilung(standard.startGuthaben.cent),
    val rohstoffe: Verteilung<Map<Rohstoff, Int>> = Verteilung(standard.startRohstoffe),
    val gebaeude: Verteilung<Map<BauteilTyp, Int>> = Verteilung(standard.startBauteile),
)

internal fun Long.alsDezimaltext() = toBigDecimal().movePointLeft(2).stripTrailingZeros()
    .toPlainString().replace('.', ',')

private val dezimaleingabe = Regex("""-?\d{1,19}([.,]\d{0,2})?""")

internal fun String.hundertstel(): Long? {
    val eingabe = trim()
    if (!dezimaleingabe.matches(eingabe)) return null
    return runCatching { eingabe.replace(',', '.').toBigDecimal().movePointRight(2).longValueExact() }.getOrNull()
}

private fun String.basispunkte() = hundertstel()?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

internal data class Gruendungswirtschaft(
    val warenkorb: Map<Rohstoff, Int> = standard.warenkorb,
    val leitzins: String = standard.leitzins.wert.toLong().alsDezimaltext(),
    val ziel: String = "2",
    val normal: String = "0,5",
    val stark: String = "2",
    val schritt: String = "1",
    val stufen: String = "",
    val inflationsRunden: String = "5",
) {
    private fun eigeneStufen() = stufen.trim().split(Regex("\\s+")).filter(String::isNotBlank).map { paar ->
        val teile = paar.split('/')
        require(teile.size == 2)
        Zinsstufe(requireNotNull(teile[0].basispunkte()), requireNotNull(teile[1].basispunkte()))
    }

    val fehler: String? get() {
        val normalBp = normal.basispunkte()
        val starkBp = stark.basispunkte()
        return when {
            warenkorb.values.none { it > 0 } -> "Mindestens einen Rohstoff im Warenkorb auswählen."
            leitzins.basispunkte()?.let { it >= 0 } != true -> "Gültigen Leitzins ab 0 % eingeben."
            ziel.basispunkte() == null -> "Gültiges Inflationsziel eingeben."
            (inflationsRunden.toIntOrNull() ?: 0) < 1 -> "Für den Inflationsdurchschnitt mindestens eine ganze Runde eingeben."
            normalBp == null || normalBp < 0 -> "Normale Abweichung ab 0 eingeben."
            starkBp == null || starkBp < normalBp -> "Die starke Abweichung muss mindestens der normalen entsprechen."
            schritt.basispunkte()?.let { it in 0..Int.MAX_VALUE / 2 } != true -> "Gültigen Zinsschritt ab 0 eingeben."
            runCatching { Geldpolitik(stufen = eigeneStufen()) }.isFailure ->
                "Zinsstufen prüfen. Schwellen müssen steigen, Zinsschritte dürfen nicht sinken. Beispiel 0,5/1 2/2"
            else -> null
        }
    }

    fun politik() = Geldpolitik(
        Basispunkte(requireNotNull(ziel.basispunkte())),
        Basispunkte(requireNotNull(normal.basispunkte())),
        Basispunkte(requireNotNull(stark.basispunkte())),
        Basispunkte(requireNotNull(schritt.basispunkte())),
        eigeneStufen(),
        inflationsRunden = inflationsRunden.toInt(),
    )

    val leitzinsBp get() = requireNotNull(leitzins.basispunkte())

    fun weichtVomStandardAb() = leitzinsBp != standard.leitzins.wert ||
        warenkorb != standard.warenkorb || politik() != Gruendungswirtschaft().politik()
}

internal fun globusVorschlag(anzahl: Int) = KartenKatalog.familien.single { it.id == "globus" }
    .aufloesungen.first { anzahl in it.empfohleneSpieler }

internal class SpielanlageEntwurf(
    val gastgeber: Gastgeber? = null,
    vorbelegteKarte: KartenVorlage? = null,
) {
    var seite by mutableStateOf(SpielanlageSeite.SPIELER)
        private set
    val plaetze = List(SPIELERANZAHL.last, ::Spielerplatz)
    var spieleranzahl by mutableIntStateOf(if (gastgeber == null) SPIELERANZAHL.first else SPIELERANZAHL.last)
        private set
    val aktivePlaetze get() = plaetze.take(spieleranzahl)
    val besetzung get() = when {
        aktivePlaetze.all { it.botProfil == null } -> Besetzung.MENSCHEN
        aktivePlaetze.all { it.botProfil != null } -> Besetzung.ZUSCHAUEN
        plaetze.first().botProfil == null && aktivePlaetze.drop(1).all { it.botProfil != null } -> Besetzung.GEGEN_BOTS
        else -> null
    }

    fun besetzen(modus: Besetzung) {
        // Die Schnellauswahl bestimmt auch die Besetzung später wieder eingeblendeter Plätze.
        plaetze.forEachIndexed { index, platz ->
            platz.botProfil = when {
                modus == Besetzung.MENSCHEN || modus == Besetzung.GEGEN_BOTS && index == 0 -> null
                else -> platz.botProfil ?: BotProfil.VORSICHTIG
            }
        }
    }

    fun anzahlAendern(anzahl: Int) {
        require(anzahl in SPIELERANZAHL)
        spieleranzahl = anzahl
    }

    fun namensfehler(platz: Spielerplatz): String? {
        val name = platz.name.trim()
        return when {
            name.isEmpty() -> "Name fehlt"
            name == Geschäftsbank.name || name == Ausland.name -> "Name ist reserviert"
            aktivePlaetze.any { it !== platz && it.name.trim() == name } -> "Name bereits vergeben"
            else -> null
        }
    }

    val spielerGueltig get() = gastgeber?.gueltig ?: aktivePlaetze.all { namensfehler(it) == null }

    var ausstattung by mutableStateOf(Startausstattung())
        private set
    var wirtschaft by mutableStateOf(Gruendungswirtschaft())
        private set
    var ausstattungEntwurf by mutableStateOf(ausstattung)
    var wirtschaftEntwurf by mutableStateOf(wirtschaft)
    var kartenEntwurf by mutableStateOf<KartenVorlage?>(null)
    private var manuelleKarte by mutableStateOf(vorbelegteKarte)
    private var vorschlag by mutableStateOf<KartenVorlage?>(null)
    val vorschlagDatei get() = if (manuelleKarte == null) globusVorschlag(spieleranzahl).dateiname else null
    val karte get() = manuelleKarte ?: vorschlag?.takeIf { it.id == globusVorschlag(spieleranzahl).vorlagenId }

    fun vorgeschlagen(karte: KartenVorlage) {
        if (karte.id == globusVorschlag(spieleranzahl).vorlagenId) vorschlag = karte
    }

    fun weiter() {
        if (seite == SpielanlageSeite.SPIELER && spielerGueltig) seite = SpielanlageSeite.START
    }

    fun bearbeiten(detail: SpielanlageSeite) {
        if (seite != SpielanlageSeite.START) return
        when (detail) {
            SpielanlageSeite.KARTENWAHL -> kartenEntwurf = karte
            SpielanlageSeite.AUSSTATTUNG -> ausstattungEntwurf = ausstattung
            SpielanlageSeite.WIRTSCHAFT -> wirtschaftEntwurf = wirtschaft
            else -> error("Keine Detailansicht")
        }
        seite = detail
    }

    fun uebernehmen() {
        when (seite) {
            SpielanlageSeite.AUSSTATTUNG -> ausstattung = ausstattungEntwurf
            SpielanlageSeite.WIRTSCHAFT -> {
                if (wirtschaftEntwurf.fehler != null) return
                wirtschaft = wirtschaftEntwurf
            }
            SpielanlageSeite.KARTENWAHL -> manuelleKarte = kartenEntwurf ?: return
            else -> return
        }
        seite = SpielanlageSeite.START
    }

    fun zurueck() {
        seite = when (seite) {
            SpielanlageSeite.START -> SpielanlageSeite.SPIELER
            SpielanlageSeite.KARTENWAHL, SpielanlageSeite.AUSSTATTUNG, SpielanlageSeite.WIRTSCHAFT ->
                SpielanlageSeite.START
            else -> seite
        }
    }

    fun starten(aktion: (KartenVorlage) -> Unit) {
        if (seite != SpielanlageSeite.START || !spielerGueltig || wirtschaft.fehler != null) return
        val auswahl = karte ?: return
        seite = SpielanlageSeite.WIRD_ANGELEGT
        aktion(auswahl)
    }

    fun abgeschlossen(erfolg: Boolean) {
        if (seite == SpielanlageSeite.WIRD_ANGELEGT) {
            seite = if (erfolg) SpielanlageSeite.FERTIG else SpielanlageSeite.START
        }
    }

    fun spielDaten(karte: KartenVorlage): Spiel {
        val politik = wirtschaft.politik()
        val spieler = aktivePlaetze.mapIndexed { index, platz ->
            val teile = ausstattung.gebaeude[index]
            val bauteile = Bauteil.entries.associateWith { teile[it.zuBauteilTyp()] ?: 0 }
            Spieler(platz.name.trim(), bauteile, botProfil = platz.botProfil) to
                Math.toIntExact(ausstattung.geld[index] / Geld.CENT_PRO_MARK).toZahlungsmittel()
        }.toMap()
        return Spiel(
            leitzinssatz = wirtschaft.leitzinsBp / 100f,
            spieler = spieler,
            warenkorb = wirtschaft.warenkorb.mapKeys { it.key.zuRohstoffe() },
            inflationsziel = politik.inflationsziel.wert / 100f,
            normaleAbweichung = politik.normaleAbweichung.wert / 100f,
            starkeAbweichung = politik.starkeAbweichung.wert / 100f,
            inflationsRunden = politik.inflationsRunden,
            karte = karte.alsSpielkarte(spielId = "spiel-${UUID.randomUUID()}"),
            startRohstoffe = aktivePlaetze.mapIndexed { index, platz ->
                platz.name.trim() to ausstattung.rohstoffe[index].filterValues { it > 0 }.mapKeys { it.key.zuRohstoffe() }
            }.toMap(),
        )
    }

    fun lobbyDaten(karte: KartenVorlage): LobbyKonfigurationDto {
        val host = requireNotNull(gastgeber)
        val politik = wirtschaft.politik()
        return LobbyKonfigurationDto(
            name = host.lobbyName.trim(),
            maximaleSpieler = spieleranzahl,
            spielVorlageId = host.vorlage.id,
            karte = karte,
            leitzinsBasispunkte = wirtschaft.leitzinsBp,
            inflationszielBasispunkte = politik.inflationsziel.wert,
            normaleAbweichungBasispunkte = politik.normaleAbweichung.wert,
            starkeAbweichungBasispunkte = politik.starkeAbweichung.wert,
            leitzinsSchrittBasispunkte = politik.leitzinsSchritt.wert,
            zinsstufen = politik.stufen,
            inflationsRunden = politik.inflationsRunden,
            warenkorb = wirtschaft.warenkorb.filterValues { it > 0 }.mapKeys { it.key.name },
            startGuthabenCent = ausstattung.geld.gemeinsam.toString(),
            startRohstoffe = ausstattung.rohstoffe.gemeinsam.filterValues { it > 0 }.mapKeys { it.key.name },
            startBauteile = ausstattung.gebaeude.gemeinsam.filterValues { it > 0 }.mapKeys { it.key.name },
        )
    }
}
