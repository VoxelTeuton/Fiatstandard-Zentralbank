package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.beobachtung.MilitaerBeobachtung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlin.math.abs

/** Die Seite des kontrollierten Dreiecks bestimmt bei direktem Kontakt den Versatz. */
internal data class FrontKante(val kante: KartenKante, val innen: KartenFeld, val spieler: SpielerId, val kontakt: Boolean)
internal data class Frontverlauf(val grenzen: List<FrontKante>, val niemandsland: Set<KartenFeld>)

private typealias Einfluss = MutableMap<KartenFeld, Int>

/** Der stärkste Weg einer Quelle zählt. Wasser und nur an Ecken berührende Inseln trennen die Suche. */
private class Landnetz(modell: Spielbrett3DModell) {
    val land = modell.auflagen.filter { it.ebene == AuflagenEbene.LAND }.mapTo(hashSetOf()) { it.position.zuKartenFeld() }
    private val nachbarn = mutableMapOf<KartenFeld, Map<KartenKante, KartenFeld>>()

    fun nachbarn(feld: KartenFeld) = nachbarn.getOrPut(feld) {
        buildMap {
            for (kante in feld.kanten()) {
                val anderes = angrenzendeFelder(kante).firstOrNull { it != feld && it in land }
                if (anderes != null) put(kante, anderes)
            }
        }
    }

    fun ausbreiten(werte: Einfluss, start: Iterable<KartenFeld>, staerke: Int, verlust: Int = 2) {
        fun besuche(feld: KartenFeld, wert: Int) {
            if (wert <= (werte[feld] ?: 0) || feld !in land) return
            werte[feld] = wert
            if (wert > verlust) nachbarn(feld).values.forEach { besuche(it, wert - verlust) }
        }
        start.forEach { besuche(it, staerke) }
    }
}

private fun SpielObjektTyp.standortStaerke(): Int {
    val wert = when (form) {
        SpielObjektForm.HAUPTBAHNHOF -> 6
        SpielObjektForm.GROSSBAHNHOF, SpielObjektForm.GROSSHAFEN -> 5
        SpielObjektForm.BAHNHOF, SpielObjektForm.HAFEN -> 4
        else -> 0
    }
    return when (zustand) {
        ObjektDarstellungsZustand.INTAKT -> wert
        ObjektDarstellungsZustand.BELAGERT -> wert / 2
        else -> 0
    }
}

internal fun frontverlaeufe(
    modell: Spielbrett3DModell,
    kriege: Collection<Konflikt>,
    runde: Int,
    daten: MilitaerBeobachtung?,
): List<Frontverlauf> {
    val aktiv = kriege.filter { it.status != KriegsStatus.BEENDET && !it.vollstaendigImWaffenstillstand() }
    if (aktiv.isEmpty()) return emptyList()
    val netz = Landnetz(modell)
    val werte = aktiv.flatMap { it.teilnehmer }.distinct().associateWith { mutableMapOf<KartenFeld, Int>() }
    for ((ecke, typ) in modell.eckObjekte) {
        val spieler = typ.spieler.singleOrNull()?.let(::SpielerId) ?: continue
        val wert = typ.standortStaerke()
        if (wert > 0) netz.ausbreiten(werte[spieler] ?: continue, angrenzendeFelder(ecke), wert)
    }
    for (gruppe in modell.kantenObjekte) {
        if (gruppe.typ.form != SpielObjektForm.PANZER) continue
        val spieler = gruppe.typ.spieler.singleOrNull()?.let(::SpielerId) ?: continue
        val wert = 8 + (gruppe.objektIds.size - 1).coerceIn(0, 2)
        netz.ausbreiten(werte[spieler] ?: continue, angrenzendeFelder(gruppe.position), wert)
    }
    if (daten != null) {
        for ((feld, spieler) in daten.anlagen) for (id in spieler) {
            netz.ausbreiten(werte[id] ?: continue, listOf(feld), 3)
        }
    } else {
        // Ältere Hosts liefern nur die bereits beobachteten Gebäudezuordnungen.
        for ((ort, typ) in modell.feldObjekte) {
            if (typ.zustand != ObjektDarstellungsZustand.INTAKT) continue
            for (id in typ.spieler) netz.ausbreiten(werte[SpielerId(id)] ?: continue, listOf(ort.zuKartenFeld()), 3)
        }
    }
    return aktiv.sortedBy { it.id.wert }.map { krieg ->
        val siege = mutableMapOf<SpielerId, Einfluss>()
        val remis = mutableMapOf<SpielerPaar, Einfluss>()
        for (schlacht in daten?.landschlachten.orEmpty()) {
            val (a, b) = schlacht.paar
            if (schlacht.krieg != krieg.id || !krieg.betrifft(a, b) || krieg.hatWaffenstillstand(a, b)) continue
            val bonus = schlacht.sieger?.let { siege.getOrPut(it) { mutableMapOf() } }
                ?: remis.getOrPut(schlacht.paar) { mutableMapOf() }
            netz.ausbreiten(bonus, angrenzendeFelder(schlacht.kante), schlacht.nachwirkung(runde), verlust = 1)
        }
        val kontrolle = mutableMapOf<KartenFeld, SpielerId>()
        val offen = mutableSetOf<KartenFeld>()
        val spieler = krieg.teilnehmer.sortedBy { it.wert }
        val felder = spieler.flatMapTo(linkedSetOf()) { werte.getValue(it).keys }
        for (feld in felder) {
            fun staerke(id: SpielerId) = (werte.getValue(id)[feld] ?: 0) + (siege[id]?.get(feld) ?: 0)
            val anwesend = spieler.filter { staerke(it) > 0 }
            fun feind(a: SpielerId, b: SpielerId) = krieg.aufVerschiedenenSeiten(a, b) && !krieg.hatWaffenstillstand(a, b)
            // Paare mit Waffenstillstand können an diesem Abschnitt keine Front bilden.
            val fuehrend = anwesend.filter { a -> anwesend.any { b -> feind(a, b) } }
                .maxByOrNull(::staerke) ?: anwesend.maxByOrNull(::staerke) ?: continue
            val gegner = anwesend.filter { feind(fuehrend, it) }.maxByOrNull(::staerke)
            val zugabe = gegner?.let { remis[SpielerPaar.aus(fuehrend, it)]?.get(feld) } ?: 0
            if (gegner != null && abs(staerke(fuehrend) - staerke(gegner)) <= 1 + zugabe) {
                offen += feld
            } else kontrolle[feld] = fuehrend
        }
        netz.grenzen(krieg, kontrolle, offen)
    }
}

/** Nur Lücken mit gegnerischen Ufern schraffieren. Freies Hinterland bleibt unverändert. */
private fun Landnetz.grenzen(
    krieg: Konflikt,
    kontrolle: Map<KartenFeld, SpielerId>,
    offen: MutableSet<KartenFeld>,
): Frontverlauf {
    fun gegner(a: SpielerId, b: SpielerId) = krieg.aufVerschiedenenSeiten(a, b) && !krieg.hatWaffenstillstand(a, b)
    val grenzen = mutableListOf<FrontKante>()
    val streifen = mutableSetOf<KartenFeld>()
    for ((innen, spieler) in kontrolle) for ((kante, aussen) in nachbarn(innen)) {
        if (gegner(spieler, kontrolle[aussen] ?: continue)) grenzen += FrontKante(kante, innen, spieler, true)
    }
    val startfelder = offen.toList()
    for (start in startfelder) {
        if (!offen.remove(start)) continue
        val luecke = mutableListOf(start)
        val rand = mutableListOf<FrontKante>()
        var i = 0
        while (i < luecke.size) {
            for ((kante, nachbar) in nachbarn(luecke[i++])) {
                if (offen.remove(nachbar)) luecke += nachbar
                val id = kontrolle[nachbar] ?: continue
                rand += FrontKante(kante, nachbar, id, false)
            }
        }
        val seiten = rand.mapTo(mutableSetOf()) { it.spieler }
        val beteiligt = rand.filter { k -> seiten.any { gegner(it, k.spieler) } }
        if (beteiligt.isNotEmpty()) {
            streifen += luecke
            grenzen += beteiligt
        }
    }
    return Frontverlauf(grenzen, streifen)
}
