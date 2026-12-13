package de.teutonstudio.zentralbank.schnittstelle.kategorien

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.datenbank.Ausland
import de.teutonstudio.zentralbank.datenbank.Bauteil
import de.teutonstudio.zentralbank.datenbank.Geschäftsbank
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.Spieler
import de.teutonstudio.zentralbank.datenbank.Verwaltungsstandort
import de.teutonstudio.zentralbank.datenbank.entries
import de.teutonstudio.zentralbank.datenbank.toZahlungsmittel
import de.teutonstudio.zentralbank.fachlogik.modell.BotProfil
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import de.teutonstudio.zentralbank.fachlogik.start.SpielVorlagen
import java.util.UUID

internal val SPIELERANZAHL = 3..7

internal class SpielanlageViewModel : ViewModel() {
    val entwurf = SpielanlageEntwurf()
}

internal enum class SpielanlageSeite {
    SPIELER, WIRTSCHAFT, KARTE, BAUTEILE, WIRD_ANGELEGT, FERTIG,
}

private val standardRohstoffe = SpielVorlagen.FREIER_AUFBAU.startRohstoffe.mapKeys { it.key.zuRohstoffe() }

private fun rohstoffEingaben() = mutableStateMapOf<Rohstoffe, String>().apply {
    Rohstoffe.entries.forEach { rohstoff -> put(rohstoff, (standardRohstoffe[rohstoff] ?: 0).toString()) }
}

private fun startBauteile() = mutableStateMapOf<Bauteil, Int>().apply {
    Bauteil.entries.forEach { bauteil -> put(bauteil, if (bauteil == Verwaltungsstandort.HAUPTBAHNHOF) 1 else 0) }
}

internal class Spielerplatz(index: Int) {
    var name by mutableStateOf("Spieler ${index + 1}")
    var startguthaben by mutableStateOf(if (index < SPIELERANZAHL.first) "100" else "0")
    var botProfil by mutableStateOf<BotProfil?>(null)
    val rohstoffe = rohstoffEingaben()
    val bauteile = startBauteile()
}

internal class SpielanlageEntwurf(
    startseite: SpielanlageSeite = SpielanlageSeite.SPIELER,
    vorbelegteKarte: KartenVorlage? = null,
) {
    var seite by mutableStateOf(startseite)
        private set
    val plaetze = List(SPIELERANZAHL.last, ::Spielerplatz)
    var spieleranzahl by mutableIntStateOf(SPIELERANZAHL.first)
    val aktivePlaetze get() = plaetze.take(spieleranzahl)
    var gleicheRohstoffe by mutableStateOf(false)
    var gleicheBauteile by mutableStateOf(false)
    val gemeinsameRohstoffe = rohstoffEingaben()
    val gemeinsameBauteile = startBauteile()
    val warenkorb = mutableStateMapOf<Rohstoffe, Int>().apply {
        Rohstoffe.entries.forEach { put(it, 1) }
    }
    val zentralbankZiele = listOf(15f, 2f, .5f, 2f).map(::mutableFloatStateOf)
    var karte by mutableStateOf(vorbelegteKarte)

    val spielernamenGueltig: Boolean
        get() {
            val namen = aktivePlaetze.map { it.name.trim() }
            return namen.all { it.isNotEmpty() && it != Geschäftsbank.name && it != Ausland.name } &&
                namen.toSet().size == namen.size
        }

    val nurBots get() = aktivePlaetze.all { it.botProfil != null }

    fun nurBotsSetzen(aktiv: Boolean) {
        if (aktiv) {
            plaetze.forEach { if (it.botProfil == null) it.botProfil = BotProfil.VORSICHTIG }
        } else {
            plaetze.first().botProfil = null
        }
    }

    fun zurueck() {
        seite = when (seite) {
            SpielanlageSeite.WIRTSCHAFT -> SpielanlageSeite.SPIELER
            SpielanlageSeite.KARTE -> SpielanlageSeite.WIRTSCHAFT
            SpielanlageSeite.BAUTEILE -> SpielanlageSeite.KARTE
            else -> seite
        }
    }

    fun weiter(anlegen: (Spiel, (Boolean) -> Unit) -> Unit) {
        when (seite) {
            SpielanlageSeite.SPIELER -> if (spielernamenGueltig) seite = SpielanlageSeite.WIRTSCHAFT
            SpielanlageSeite.WIRTSCHAFT -> if (warenkorb.values.any { it > 0 }) seite = SpielanlageSeite.KARTE
            SpielanlageSeite.KARTE -> {
                val auswahl = karte ?: return
                if (gleicheBauteile) legeAn(auswahl, anlegen) else seite = SpielanlageSeite.BAUTEILE
            }
            SpielanlageSeite.BAUTEILE -> karte?.let { legeAn(it, anlegen) }
            SpielanlageSeite.WIRD_ANGELEGT, SpielanlageSeite.FERTIG -> Unit
        }
    }

    private fun legeAn(karte: KartenVorlage, anlegen: (Spiel, (Boolean) -> Unit) -> Unit) {
        val vorherigeSeite = seite
        val spiel = spielDaten(karte)
        seite = SpielanlageSeite.WIRD_ANGELEGT
        anlegen(spiel) { erfolgreich ->
            seite = if (erfolgreich) SpielanlageSeite.FERTIG else vorherigeSeite
        }
    }

    private fun spielDaten(karte: KartenVorlage): Spiel {
        val plaetze = aktivePlaetze
        val namen = plaetze.map { it.name.trim() }
        val spieler = plaetze.mapIndexed { index, platz ->
            val bauteile = if (gleicheBauteile) gemeinsameBauteile else platz.bauteile
            Spieler(name = namen[index], runde0gebaut = bauteile.toMap(), botProfil = platz.botProfil) to
                (platz.startguthaben.toIntOrNull() ?: 0).toZahlungsmittel()
        }.toMap()
        return Spiel(
            leitzinssatz = zentralbankZiele[0].floatValue,
            spieler = spieler,
            warenkorb = warenkorb.toMap(),
            inflationsziel = zentralbankZiele[1].floatValue,
            normaleAbweichung = zentralbankZiele[2].floatValue,
            starkeAbweichung = zentralbankZiele[3].floatValue,
            karte = karte.alsSpielkarte(spielId = "spiel-${UUID.randomUUID()}"),
            startRohstoffe = startRohstoffeZuordnen(
                spielerNamen = namen,
                unterschiedlich = !gleicheRohstoffe,
                proSpieler = plaetze.map { it.rohstoffe.mengen() },
                gemeinsam = gemeinsameRohstoffe.mengen(),
            ),
        )
    }
}

private fun Map<Rohstoffe, String>.mengen() = mapValues { (_, eingabe) -> eingabe.toIntOrNull() ?: 0 }

internal fun startRohstoffeZuordnen(
    spielerNamen: List<String>,
    unterschiedlich: Boolean,
    proSpieler: List<Map<Rohstoffe, Int>>,
    gemeinsam: Map<Rohstoffe, Int>,
): Map<String, Map<Rohstoffe, Int>> {
    require(!unterschiedlich || proSpieler.size >= spielerNamen.size) {
        "Für jeden Spieler werden eigene Startrohstoffe benötigt."
    }
    return spielerNamen.mapIndexed { index, name ->
        val auswahl = if (unterschiedlich) proSpieler[index] else gemeinsam
        name to auswahl.filterValues { it > 0 }
    }.toMap()
}
