package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.ecken

/** Ölflächen schließen innere Gitterecken. An den äußeren Ecken bleibt das Ufer eingerückt. */
internal fun erstelleOelflaechenMesh(
    geometrie: SpielbrettGeometrie,
    feldhoehen: Map<DreieckPosition, Float>,
): GelaendeMeshDaten? {
    if (feldhoehen.isEmpty()) return null
    val felder = feldhoehen.mapKeys { it.key.zuKartenFeld() }
    val innereEcken = felder.keys.asSequence()
        .flatMap { it.ecken().asSequence() }
        .distinct()
        .mapNotNull { ecke ->
            val nachbarn = angrenzendeFelder(ecke)
            val hoehen = nachbarn.mapNotNull(felder::get)
            hoehen.takeIf { it.size == nachbarn.size }?.maxOrNull()?.let { ecke to it }
        }.toMap()
    val ecken = mutableListOf<GelaendeMeshEcke>()
    val indizes = mutableListOf<Int>()
    val normale = GelaendeMeshVektor(0f, 1f, 0f)
    fun BrettPunkt.meshEcke(hoehe: Float) = GelaendeMeshEcke(GelaendeMeshVektor(x, hoehe, z), normale)
    for ((feld, hoehe) in felder) {
        val knoten = feld.ecken()
        val mitte = geometrie.dreieck(feld.zu3DPosition()).mittelpunkt
        val umrandung = buildList {
            for (index in knoten.indices) {
                val a = knoten[index]
                val b = knoten[(index + 1) % knoten.size]
                innereEcken[a]?.let { eckHoehe ->
                    add(requireNotNull(geometrie.punkt(a)).meshEcke(eckHoehe))
                }
                val kante = KartenKante.zwischen(a, b)
                val nachbarHoehe = angrenzendeFelder(kante).firstOrNull { it != feld }?.let(felder::get)
                val verbunden = nachbarHoehe != null
                val kantenHoehe = maxOf(hoehe, nachbarHoehe ?: hoehe)
                // Beide Seiten verwenden dieselben Endpunkte, auch an der Küste.
                val anfang = requireNotNull(geometrie.punkt(kante.anfang))
                val ende = requireNotNull(geometrie.punkt(kante.ende))
                val ufer = if (verbunden) 0f else 0.32f
                val punkte = listOf(0.25f, 0.5f, 0.75f).map { anteil ->
                    val punkt = mische(anfang, ende, anteil)
                    mische(punkt, mitte, if (!verbunden && anteil != 0.5f) ufer + 0.12f else ufer)
                        .meshEcke(kantenHoehe)
                }
                addAll(if (a == kante.anfang) punkte else punkte.asReversed())
            }
        }
        val basis = ecken.size
        ecken += mitte.meshEcke(hoehe)
        ecken += umrandung
        for (index in umrandung.indices) {
            val naechster = (index + 1) % umrandung.size
            val a = umrandung[index].position
            val b = umrandung[naechster].position
            val nachOben = (a.z - mitte.z) * (b.x - mitte.x) - (a.x - mitte.x) * (b.z - mitte.z) > 0f
            val i = basis + index + 1
            val j = basis + naechster + 1
            indizes += if (nachOben) listOf(basis, i, j) else listOf(basis, j, i)
        }
    }
    return GelaendeMeshDaten(ecken, indizes)
}

private fun mische(a: BrettPunkt, b: BrettPunkt, anteil: Float) =
    BrettPunkt(a.x + (b.x - a.x) * anteil, a.z + (b.z - a.z) * anteil)
