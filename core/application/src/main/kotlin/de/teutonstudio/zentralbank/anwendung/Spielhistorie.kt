package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk

data class Buchung(
    val ereignis: Int,
    val runde: Int,
    val spieler: SpielerId,
    val betrag: Geld,
    val rohstoffe: Map<Rohstoff, Int>,
    val urkunde: String?,
)

data class Spielhistorie(
    val rundenbeginn: Map<Int, Int>,
    val journal: List<Buchung>,
    val schluss: SpielZustand,
) {
    /** Abweichungen nach Ereignis und Sitz, einschließlich verlorener oder doppelter Gegenbuchungen. */
    fun abgleichen(ist: List<Buchung>): List<Buchung> {
        val bleibt = (ist + journal.map { soll ->
            soll.copy(betrag = Geld.NULL - soll.betrag, rohstoffe = soll.rohstoffe.mapValues { -it.value })
        }).groupBy { it.ereignis to it.spieler }
        return bleibt.values.mapNotNull { zeilen ->
            val geld = zeilen.fold(Geld.NULL) { summe, zeile -> summe + zeile.betrag }
            val waren = Rohstoff.entries.associateWith { art ->
                zeilen.fold(0) { summe, zeile -> Math.addExact(summe, zeile.rohstoffe[art] ?: 0) }
            }.filterValues { it != 0 }
            if (geld.istNull() && waren.isEmpty()) null else zeilen.first().copy(betrag = geld, rohstoffe = waren)
        }
    }
}

/** Ausschließlich bestätigte Ereignisse, ohne Entwürfe. Der Index zählt angewandte Ereignisse. */
fun GespeichertesSpiel.historie(): Spielhistorie {
    var vorher = startzustand
    val index = linkedMapOf(vorher.rundenzähler to 0)
    val journal = mutableListOf<Buchung>()
    ereignisse.forEachIndexed { i, ereignis ->
        val nachher = SpielRegelwerk.wendeAn(vorher, ereignis).getOrThrow()
        if (nachher.rundenzähler != vorher.rundenzähler || ereignis is SpielEreignis.RundeBegonnen) {
            index[nachher.rundenzähler] = i + 1
        }
        val urkunde = nachher.handelsbelege.getOrNull(vorher.handelsbelege.size)?.nummer
        nachher.spieler.forEach { konto ->
            val alt = vorher.spieler.singleOrNull { it.id == konto.id }
            val geld = konto.geldkonto - (alt?.geldkonto ?: Geld.NULL)
            val bestand = alt?.rohstoffe.orEmpty()
            if (!geld.istNull() || konto.rohstoffe != bestand) {
                val waren = Rohstoff.entries.associateWith { art ->
                    (konto.rohstoffe[art] ?: 0) - (bestand[art] ?: 0)
                }.filterValues { it != 0 }
                if (!geld.istNull() || waren.isNotEmpty())
                    journal += Buchung(i + 1, nachher.rundenzähler, konto.id, geld, waren, urkunde)
            }
        }
        vorher = nachher
    }
    return Spielhistorie(index, journal, vorher)
}

fun GespeichertesSpiel.rundenkopie(
    neueId: Long,
    runde: Int,
    zugaenge: Map<SpielerId, String>,
    bots: Set<SpielerId> = emptySet(),
): GespeichertesSpiel {
    require(neueId >= 0 && id != neueId) { "Die Kopie braucht eine eigene Spiel-ID." }
    val grenze = requireNotNull(historie().rundenbeginn[runde]) { "Diese Runde fehlt im Verlauf." }
    val stand = de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf(startzustand, ereignisse.take(grenze)).zustand
    val sitze = stand.spieler.map { it.id }.toSet()
    require(sitze.containsAll(bots) && zugaenge.keys == sitze - bots) { "Jeder menschliche Sitz braucht einen neuen Zugang." }
    val besetzung = stand.spieler.map { spieler ->
        if (spieler.id in bots) spieler.copy(passwortHash = "", steuerung = SpielerSteuerung.BOT)
        else {
            val zugang = zugaenge.getValue(spieler.id)
            require(spieler.passwortHash.isEmpty() || !spieler.pruefePasswort(zugang)) { "Bisherigen Zugang bitte ersetzen." }
            spieler.copy(passwortHash = hasheSpielerPasswort(zugang), steuerung = SpielerSteuerung.MENSCH)
        }
    }
    return GespeichertesSpiel(neueId, stand.copy(spieler = besetzung), seed = seed,
        herkunft = Herkunft(id, runde, grenze))
}
