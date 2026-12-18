package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.planung.GeplanteBewegung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import kotlin.math.abs

/** Zwei Bahnnetze mit gemeinsamer Strecke, zwei Küstenrouten und einem umkämpften Landabschnitt. */
internal fun militaerProbe(): SpielZustand {
    val a = Kuestenprobe.bruno
    val b = Kuestenprobe.clara
    val hexagon = KartenHexagon(radius = 10)
    val land = hexagon.felder().filter { feld ->
        feld.zeile in -6..1 && feld.ecken().all { abs(it.x) <= 15 } &&
            (feld.zeile > -6 || feld.ecken().all { abs(it.x) < 11 })
    }.map { feld ->
        val x = feld.ecken().sumOf { it.x } / 3
        val y = feld.zeile
        val typ = when {
            y <= -5 && x in -9..-3 || x in 9..11 && y in -4..-3 -> GelaendeTyp.GEBIRGE
            x in -13..-10 && y < -1 || x in 4..8 && y <= -4 ||
                x in -6..-4 && y in -3..-2 || x in 9..12 && y == 0 -> GelaendeTyp.WALD
            x in 6..10 && y == 1 || x < -10 && y == 1 -> GelaendeTyp.WUESTE
            else -> GelaendeTyp.EBENE
        }
        GelaendeFeld(feld, typ)
    }
    val ecken = mutableListOf<EckBelegung>()
    val schienen = mutableListOf<KantenBelegung>()
    val seewege = mutableListOf<SeewegBelegung>()
    val truppen = mutableListOf<KriegsEinheitBelegung>()
    for ((id, s) in listOf(a to -1, b to 1)) {
        fun ort(x: Int, y: Int) = KartenEcke(x * s, y)
        fun gleis(vararg punkte: KartenEcke) {
            punkte.asList().zipWithNext { von, bis -> schienen += KantenBelegung(KartenKante.zwischen(von, bis), erbautVon = id) }
        }
        ecken += EckBelegung(ort(8, -4), EckGebaeudeTyp.HAUPTBAHNHOF, id)
        ecken += EckBelegung(ort(6, 0), EckGebaeudeTyp.BAHNHOF, id)
        ecken += EckBelegung(ort(12, 4), EckGebaeudeTyp.HAFEN, id)
        ecken += EckBelegung(ort(4, 4), EckGebaeudeTyp.HAFEN, id)
        gleis(ort(12, 4), ort(11, 2), ort(10, 0), ort(9, -2), ort(8, -4))
        gleis(ort(8, -4), ort(7, -2), ort(6, 0), ort(5, 2), ort(4, 4))
        gleis(ort(8, -4), ort(7, -6), ort(5, -6), ort(3, -6))
        gleis(ort(6, 0), ort(4, 0), ort(2, 0), ort(0, 0))
        seewege += SeewegBelegung("see-$s", ort(4, 4), ort(12, 4), id, FrachtRichtung.A_NACH_B)
        fun gruppe(x: Int, y: Int, n: Int) {
            val kante = KartenOrt.Kante(KartenKante.zwischen(ort(x, y), ort(x + 2, y)))
            repeat(n) { truppen += KriegsEinheitBelegung("$s-$y-$it", KriegsEinheitTyp.PANZER, id, ort = kante) }
        }
        gruppe(3, -6, if (s < 0) 3 else 1)
        gruppe(2, 0, if (s < 0) 1 else 2)
        if (s < 0) gruppe(5, -2, 1)
    }
    val karte = Spielkarte(id = "front", name = "Küstenbahn", hexagon = hexagon, gelaendefelder = land,
        belegung = KartenBelegung(ecken, schienen, seewege = seewege, kriegseinheiten = truppen))
    val krieg = Konflikt(a, b)
    return Kuestenprobe.start().copy(karte = karte, konflikte = setOf(krieg),
        spieler = listOf(Spieler(a, a.wert, farbe = SpielerFarbe.BLAU), Spieler(b, b.wert, farbe = SpielerFarbe.ORANGE)),
        letzteLandschlachten = listOf(Landschlacht(krieg.id, SpielerPaar.aus(a, b),
            KartenKante.zwischen(KartenEcke(-1, -2), KartenEcke(1, -2)), 12, null)))
}

internal fun probeBewegung(): GeplanteBewegung {
    fun k(x: Int) = KartenKante.zwischen(KartenEcke(x, -2), KartenEcke(x + 2, -2))
    return GeplanteBewegung(Kuestenprobe.bruno, KriegsEinheitTyp.PANZER, k(-13),
        listOf(k(-11), k(-9), k(-7)))
}
