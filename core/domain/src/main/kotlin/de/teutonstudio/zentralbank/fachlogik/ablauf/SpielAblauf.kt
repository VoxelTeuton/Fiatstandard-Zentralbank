package de.teutonstudio.zentralbank.fachlogik.ablauf

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk

class SpielAblauf(
    val startzustand: SpielZustand,
    ereignisse: List<SpielEreignis> = emptyList(),
) {
    private val angewandteEreignisse = ereignisse.toMutableList()
    private data class Ruecknahme(val index: Int, val ereignis: SpielEreignis)
    private val wiederholbareEreignisse = mutableListOf<Ruecknahme>()
    private val gezahlteBankzinsen = mutableMapOf<Int, Map<SpielerId, Geld>>()
    fun bankzinsen(): Map<Int, Map<SpielerId, Geld>> = gezahlteBankzinsen.toMap()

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

    private fun merkeZugverlauf(vorher: SpielZustand, folge: SpielZustand, ereignis: SpielEreignis) {
        val zug = folge.zugStatus
        // Einzelzug und ältere Einzelbuchungen enden beide mit den tatsächlich
        // beglichenen Forderungen. Weder Planreservierungen noch Tilgungen zählen.
        val vorherigerZug = vorher.zugStatus
        if (zug != null && zug.zugId == vorherigerZug?.zugId &&
            zug.prozug.beglicheneVerbindlichkeiten !== vorherigerZug.prozug.beglicheneVerbindlichkeiten
        ) {
            for (posten in zug.prozug.verbindlichkeiten) {
                if (posten.empfaenger != KontoId.Bank || posten.id.art != VerbindlichkeitArt.UNVERMOEGEN ||
                    posten.id !in zug.prozug.beglicheneVerbindlichkeiten ||
                    posten.id in vorherigerZug.prozug.beglicheneVerbindlichkeiten) continue
                val runde = folge.rundenzähler
                val summen = gezahlteBankzinsen[runde].orEmpty()
                gezahlteBankzinsen[runde] = summen + (posten.schuldner to
                    ((summen[posten.schuldner] ?: Geld.NULL) + posten.betrag))
            }
        }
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
            wiederholbareEreignisse = wiederholbareEreignisse.map { it.ereignis },
        )

    fun ereignisAnwenden(ereignis: SpielEreignis): Result<SpielZustand> =
        SpielRegelwerk.wendeAn(aktuellerZustand, ereignis).onSuccess { folgezustand ->
            merkeZugverlauf(aktuellerZustand, folgezustand, ereignis)
            aktuellerZustand = folgezustand
            merkeRundenstand(folgezustand)
            angewandteEreignisse += ereignis
            wiederholbareEreignisse.clear()
        }

    fun rueckgaengig(): SpielZustand {
        // Die Umstellung gehört zum Archiv. Sie bleibt auch nach dem Zurücknehmen eines
        // älteren Spielzuges hinter diesem Teil der Historie erhalten.
        val index = angewandteEreignisse.indexOfLast { it != SpielEreignis.SeewegeAktualisiert }
        require(index >= 0) { "Es gibt kein Ereignis zum Zuruecknehmen." }
        wiederholbareEreignisse += Ruecknahme(index, angewandteEreignisse.removeAt(index))
        return verlaufNeuAufbauen()
    }

    private fun verlaufNeuAufbauen(): SpielZustand {
        gezahlteBankzinsen.clear()
        staendeJeRunde.clear()
        staendeJeRunde[startzustand.rundenzähler] = startzustand
        phasenStartZustand = startzustand
        aktuellerZustand = rekonstruiere(angewandteEreignisse, merkeVerlauf = true)
        rundenSnapshot = null
        return aktuellerZustand
    }

    fun wiederholen(): Result<SpielZustand> {
        val schritt = wiederholbareEreignisse.lastOrNull()
            ?: return Result.failure(
                IllegalStateException("Es gibt kein Ereignis zum Wiederholen."),
            )
        val ereignis = schritt.ereignis
        if (schritt.index < angewandteEreignisse.size) {
            // Der Zug lag noch vor der Umstellung. Sein damaliger Kontext ist hier erforderlich.
            angewandteEreignisse.add(schritt.index, ereignis)
            return runCatching { verlaufNeuAufbauen() }
                .onSuccess { wiederholbareEreignisse.removeLast() }
                .onFailure {
                    angewandteEreignisse.removeAt(schritt.index)
                    verlaufNeuAufbauen()
                }
        }
        return SpielRegelwerk.wendeAn(aktuellerZustand, ereignis)
            .onSuccess { folgezustand ->
                wiederholbareEreignisse.removeLast()
                merkeZugverlauf(aktuellerZustand, folgezustand, ereignis)
                aktuellerZustand = folgezustand
                merkeRundenstand(folgezustand)
                angewandteEreignisse += ereignis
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
                merkeZugverlauf(zustand, folge, ereignis)
                staendeJeRunde[folge.rundenzähler] = folge
            }
        }
    }
}
