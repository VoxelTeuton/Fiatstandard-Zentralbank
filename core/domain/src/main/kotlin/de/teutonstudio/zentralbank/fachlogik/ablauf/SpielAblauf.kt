package de.teutonstudio.zentralbank.fachlogik.ablauf

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk

class SpielAblauf(
    val startzustand: SpielZustand,
    ereignisse: List<SpielEreignis> = emptyList(),
) {
    private val angewandteEreignisse = ereignisse.toMutableList()
    private val wiederholbareEreignisse = mutableListOf<SpielEreignis>()
    private val staendeJeRunde = sortedMapOf(startzustand.rundenzähler to startzustand)
    private var rundenSnapshot: List<SpielZustand>? = null
    var phasenStartZustand: SpielZustand = startzustand
        private set
    private var aktuellerZustand = rekonstruiere(angewandteEreignisse, merkeVerlauf = true)

    /** Letzter autoritativer Stand jeder Runde, ohne erneutes Abspielen der Historie. */
    fun rundenZustaende(): List<SpielZustand> = rundenSnapshot
        ?: staendeJeRunde.values.toList().also { rundenSnapshot = it }

    private fun merkeRundenstand(zustand: SpielZustand) {
        staendeJeRunde[zustand.rundenzähler] = zustand
        rundenSnapshot = null
    }

    private fun merkePhasenStart(vorher: SpielZustand, folge: SpielZustand, ereignis: SpielEreignis) {
        val zug = folge.zugStatus
        if (folge.spielabschnitt != vorher.spielabschnitt || zug?.spieler != vorher.zugStatus?.spieler ||
            zug?.zugId != vorher.zugStatus?.zugId || zug?.phase != vorher.zugStatus?.phase ||
            ereignis is SpielEreignis.ProzugBegonnen || ereignis is SpielEreignis.RundeBegonnen
        ) phasenStartZustand = folge
    }

    val zustand: SpielZustand
        get() = aktuellerZustand

    val ereignisVerlauf: EreignisVerlauf
        get() = EreignisVerlauf(
            angewandteEreignisse = angewandteEreignisse.toList(),
            wiederholbareEreignisse = wiederholbareEreignisse.toList(),
        )

    fun ereignisAnwenden(ereignis: SpielEreignis): Result<SpielZustand> =
        SpielRegelwerk.wendeAn(aktuellerZustand, ereignis).onSuccess { folgezustand ->
            merkePhasenStart(aktuellerZustand, folgezustand, ereignis)
            aktuellerZustand = folgezustand
            merkeRundenstand(folgezustand)
            angewandteEreignisse += ereignis
            wiederholbareEreignisse.clear()
        }

    fun rueckgaengig(): SpielZustand {
        require(angewandteEreignisse.isNotEmpty()) {
            "Es gibt kein Ereignis zum Zuruecknehmen."
        }
        wiederholbareEreignisse += angewandteEreignisse.removeLast()
        staendeJeRunde.clear()
        staendeJeRunde[startzustand.rundenzähler] = startzustand
        phasenStartZustand = startzustand
        aktuellerZustand = rekonstruiere(angewandteEreignisse, merkeVerlauf = true)
        rundenSnapshot = null
        return aktuellerZustand
    }

    fun wiederholen(): Result<SpielZustand> {
        val ereignis = wiederholbareEreignisse.removeLastOrNull()
            ?: return Result.failure(
                IllegalStateException("Es gibt kein Ereignis zum Wiederholen."),
            )
        return SpielRegelwerk.wendeAn(aktuellerZustand, ereignis)
            .onSuccess { folgezustand ->
                merkePhasenStart(aktuellerZustand, folgezustand, ereignis)
                aktuellerZustand = folgezustand
                merkeRundenstand(folgezustand)
                angewandteEreignisse += ereignis
            }
            .onFailure {
                wiederholbareEreignisse += ereignis
            }
    }

    fun integritaetPruefen(): Result<Unit> = runCatching {
        val rekonstruierterZustand = rekonstruiere(angewandteEreignisse)
        check(rekonstruierterZustand == aktuellerZustand) {
            "Der gecachte Spielzustand weicht vom Ereignisverlauf ab."
        }
    }

    private fun rekonstruiere(
        ereignisse: List<SpielEreignis>,
        merkeVerlauf: Boolean = false,
    ): SpielZustand = ereignisse.fold(startzustand) { zustand, ereignis ->
        SpielRegelwerk.wendeAn(zustand, ereignis).getOrThrow().also { folge ->
            if (merkeVerlauf) {
                merkePhasenStart(zustand, folge, ereignis)
                staendeJeRunde[folge.rundenzähler] = folge
            }
        }
    }
}
