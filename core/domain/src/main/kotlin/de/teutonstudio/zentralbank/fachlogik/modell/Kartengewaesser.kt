package de.teutonstudio.zentralbank.fachlogik.modell

/** Die drei Dreiecke mit gemeinsamer Kante. Eine gemeinsame Spitze ist keine Durchfahrt. */
private fun KartenFeld.kantennachbarn(): List<KartenFeld> {
    val gegenueber = if (haelfte == DreieckHaelfte.UNTEN) copy(haelfte = DreieckHaelfte.OBEN)
        else copy(haelfte = DreieckHaelfte.UNTEN)
    val schritt = if (haelfte == DreieckHaelfte.UNTEN) -1 else 1
    return listOf(gegenueber, gegenueber.copy(zeile = zeile + schritt), gegenueber.copy(spalte = spalte + schritt))
}

/**
 * Vom Außenmeer durch alle offenen Randkanten fluten. Übrig bleiben die Binnenmeere.
 * Teiche auf Land sind weiterhin Spezialfelder und öffnen keinen schiffbaren Kanal.
 */
fun binnenmeerFelder(wasser: Sequence<KartenFeld>, aufKarte: (KartenFeld) -> Boolean): Set<KartenFeld> {
    val innen = hashSetOf<KartenFeld>()
    val offen = ArrayDeque<KartenFeld>()
    for (feld in wasser) {
        if (feld.kantennachbarn().all(aufKarte)) innen.add(feld) else offen.add(feld)
    }
    while (offen.isNotEmpty()) {
        for (nachbar in offen.removeFirst().kantennachbarn()) {
            if (innen.remove(nachbar)) offen.add(nachbar)
        }
    }
    return innen
}

/** Bei einer gültigen Hafenecke bilden die anliegenden Wasserfelder einen einzigen Abschnitt. */
class Kartengewaesser(hexagon: KartenHexagon, private val land: Set<KartenFeld>) {
    private val binnen = binnenmeerFelder(hexagon.felder().asSequence().filterNot(land::contains), hexagon::enthaelt)

    fun istBinnenmeer(feld: KartenFeld) = feld in binnen

    // Ein Hafen unmittelbar am Brettrand kann direkt ins Außenmeer auslaufen.
    fun hatMeereszugang(ecke: KartenEcke) = angrenzendeFelder(ecke).any { it !in land && it !in binnen }
}

/** Beim Lesen eines Archivs darf nur dieser Fehler eine erneute Routenprüfung auslösen. */
class FehlenderWasserweg : IllegalArgumentException("Zwischen den Häfen existiert keine Route aus Wasser-Wasser-Kanten.")
