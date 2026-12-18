package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import kotlin.math.hypot
import kotlin.math.roundToInt

internal const val GLEIS_OBERKANTE = OBJEKT_BASIS_HOEHE + 0.06f
internal const val GLEIS_HALBBREITE = 0.14f
internal const val BAHNSTEIG_HOEHE = GLEIS_OBERKANTE + 0.012f
private const val BETT = OBJEKT_BASIS_HOEHE - 0.007f
private const val SCHWELLE = OBJEKT_BASIS_HOEHE + 0.021f
private const val HALBE_SPURWEITE = 0.067f
private const val SCHWELLENABSTAND = 0.19f

internal data class Gleismaterial(val farbe: Color, val metallisch: Float = 0.05f, val rauheit: Float = 0.76f)

private val stahl = Gleismaterial(Color(0xFFA9BEC8), 0.64f, 0.33f)
internal val brueckenStahl = Gleismaterial(Color(0xFF365966), 0.52f, 0.42f)
private val holz = Gleismaterial(Color(0xFF774931))
internal val bahnsteigBeton = Gleismaterial(Color(0xFFDBD7C6))
private val oben = GelaendeMeshVektor(0f, 1f, 0f)

/** Gleiche Bogenlängen statt gleicher Bézier-Parameter. Der halbe Abstand am
 * Anfang und Ende hält auch über den Farbwechsel an einer Naht den Takt. */
internal fun Gleisstrecke.schwellen(): List<Gleispunkt> {
    val laengen = punkte.zipWithNext { a, b -> hypot(b.ort.x - a.ort.x, b.ort.z - a.ort.z) }
    val laenge = laengen.sum()
    val anzahl = (laenge / SCHWELLENABSTAND).roundToInt().coerceAtLeast(1)
    var segment = 0
    var anfang = 0f
    return List(anzahl) { index ->
        val s = (index + 0.5f) * laenge / anzahl
        while (segment < laengen.lastIndex && s > anfang + laengen[segment]) {
            anfang += laengen[segment++]
        }
        val t = (s - anfang) / laengen[segment]
        val a = punkte[segment]
        val b = punkte[segment + 1]
        Gleispunkt(a.ort + (b.ort - a.ort) * t, (a.tangente * (1f - t) + b.tangente * t).einheit())
    }
}

/** Ein gemeinsames Mesh je Oberfläche für das ganze Netz, auch bei vielen Schwellen. */
internal fun Gleisplan.meshes(abbruchPruefen: () -> Unit = {}): Map<Gleismaterial, GelaendeMeshDaten> {
    val bauer = mutableMapOf<Gleismaterial, GleisMeshBauer>()
    fun material(m: Gleismaterial) = bauer.getOrPut(m) { GleisMeshBauer() }
    for (strecke in strecken.values) {
        abbruchPruefen()
        val weg = strecke.punkte
        val fahrbahn = material(Gleismaterial(strecke.farbe))
        fun oberflaeche(m: Gleismaterial) = if (strecke.einfarbig) fahrbahn else material(m)
        val mitte = strecke.brueckenmitte
        if (mitte == null) {
            fahrbahn.band(weg, 0f, GLEIS_HALBBREITE, BETT - 0.13f, BETT)
        } else {
            fahrbahn.band(weg, 0f, GLEIS_HALBBREITE, BETT - .03f, BETT)
            val traeger = oberflaeche(brueckenStahl)
            for (seite in listOf(-1f, 1f)) {
                traeger.band(weg, seite * .132f, .011f, BETT - .065f, BETT - .03f)
            }
            bruecke(mitte, traeger, oberflaeche(stahl), oberflaeche(bahnsteigBeton), fahrbahn)
        }
        for (schwelle in strecke.schwellen()) {
            oberflaeche(holz).block(schwelle, 0f, 0f, 0.067f, 0.23f, BETT, SCHWELLE)
        }
        for (seite in listOf(-1f, 1f)) {
            oberflaeche(stahl).band(weg, seite * HALBE_SPURWEITE, 0.013f, SCHWELLE, GLEIS_OBERKANTE)
        }
    }
    for (station in stationen.values) {
        abbruchPruefen()
        // Die Kaianlagen sind eigene Modelle. Ihre schmalen Zugänge zwischen
        // den Gleisen bleiben ohne vorgelagerte Bahnsteige und Prellböcke frei.
        if (station.hafen) continue
        for (anschluss in station.anschluesse.values) {
            val hoehe = BAHNSTEIG_HOEHE
            // Die Giebelpfeiler stehen über der abgeschrägten Geländekante.
            val faktor = requireNotNull(station.halle).massstab
            for (seite in listOf(-1f, 1f)) {
                material(bahnsteigBeton).block(anschluss, -0.085f * faktor, seite * 0.196f * faktor,
                    0.21f * faktor, 0.075f * faktor, BETT - 0.13f, station.halle.boden)
            }
            // Schmale Bahnsteige rechts neben der Einfahrt lassen das Tor frei.
            material(bahnsteigBeton).block(anschluss, 0.135f, 0.177f, 0.25f, 0.105f, BETT - 0.13f, hoehe)
            material(Gleismaterial(station.farbe))
                .block(anschluss, 0.135f, 0.145f, 0.25f, 0.024f, hoehe, hoehe + 0.008f)
        }
    }
    return bauer.mapValues { it.value.baue() }
}

internal fun Gleisstrecke.markierung() = GleisMeshBauer().apply {
    band(punkte, 0f, 0.047f, SCHWELLE, GLEIS_OBERKANTE + 0.008f)
}.baue()

internal fun List<Gleispunkt>.seewegMarkierung() = GleisMeshBauer().apply {
    band(this@seewegMarkierung, 0f, .045f, WASSER_DREIECK_HOEHE + .011f, WASSER_DREIECK_HOEHE + .025f)
}.baue()

/** Zwei Fachwerkbögen über der Fahrbahn. Die seitlichen Pfeiler lassen die
 * Wasserroute unter der Brücke frei, auch bei einer Zufahrt zum Hafen. */
private fun bruecke(
    mitte: Gleispunkt,
    traeger: GleisMeshBauer,
    stahl: GleisMeshBauer,
    beton: GleisMeshBauer,
    lack: GleisMeshBauer,
) {
    val fuss = BETT + .04f
    val halb = .58f
    fun bogen(t: Float) = fuss + .31f * (1f - t * t)
    for (seite in listOf(-1f, 1f)) {
        val z = seite * .156f
        traeger.block(mitte, 0f, z, 1.32f, .046f, BETT - .055f, fuss - .017f)
        lack.block(mitte, 0f, z, 1.34f, .052f, fuss - .017f, fuss)
        for (x in listOf(-halb, halb)) {
            beton.block(mitte, x, z, .13f, .065f, WASSER_DREIECK_HOEHE - .015f, BETT - .09f)
            beton.block(mitte, x, z, .17f, .078f, BETT - .09f, BETT - .055f)
        }
        for (i in -4 until 4) {
            val t = i / 4f
            val x = halb * t
            val ziel = halb * (t + .25f)
            traeger.strebe(mitte, z, x, bogen(t), ziel, bogen(t + .25f), .04f)
            if (i != -4) {
                stahl.block(mitte, x, z, .022f, .024f, fuss, bogen(t))
                lack.block(mitte, x, z, .044f, .048f, bogen(t) - .023f, bogen(t) + .023f)
            }
            if (i in -3..2) {
                val a = if (i < 0) bogen(t) else fuss
                val b = if (i < 0) fuss else bogen(t + .25f)
                traeger.strebe(mitte, z, x, a, ziel, b, .018f)
            }
        }
    }
}

private class GleisMeshBauer {
    private val ecken = mutableListOf<GelaendeMeshEcke>()
    private val indizes = mutableListOf<Int>()

    fun baue() = GelaendeMeshDaten(ecken, indizes)

    private fun ecke(p: BrettPunkt, y: Float, normale: GelaendeMeshVektor) {
        ecken.add(GelaendeMeshEcke(GelaendeMeshVektor(p.x, y, p.z), normale))
    }

    private fun flaeche(a: Int, b: Int, c: Int, d: Int) {
        indizes.add(a)
        indizes.add(b)
        indizes.add(c)
        indizes.add(a)
        indizes.add(c)
        indizes.add(d)
    }

    fun block(basis: Gleispunkt, x: Float, z: Float, laenge: Float, breite: Float, unten: Float, dach: Float) {
        val start = basis.copy(ort = basis.versetzt(x - laenge / 2, z))
        val ende = basis.copy(ort = basis.versetzt(x + laenge / 2, z))
        band(listOf(start, ende), 0f, breite / 2, unten, dach)
    }

    /** Vierkantprofil in der senkrechten Ebene der Gleisachse, mit ebenen Stirnflächen. */
    fun strebe(basis: Gleispunkt, z: Float, x0: Float, y0: Float, x1: Float, y1: Float, dicke: Float) {
        val laenge = hypot(x1 - x0, y1 - y0)
        val cos = (x1 - x0) / laenge
        val sin = (y1 - y0) / laenge
        val r = dicke * .5f
        fun seite(nx: Float, ny: Float, nz: Float, vararg punkte: Int) {
            val n = basis.tangente * nx + basis.tangente.quer() * nz
            val normale = GelaendeMeshVektor(n.x, ny, n.z)
            val j = ecken.size
            for (p in punkte) {
                val x = if (p < 4) x0 else x1
                val y = if (p < 4) y0 else y1
                val hoch = if (p and 2 == 0) -r else r
                val quer = if (p and 1 == 0) -r else r
                ecke(basis.versetzt(x - sin * hoch, z + quer), y + cos * hoch, normale)
            }
            flaeche(j, j + 1, j + 2, j + 3)
        }
        seite(-cos, -sin, 0f, 0, 1, 3, 2)
        seite(cos, sin, 0f, 4, 6, 7, 5)
        seite(-sin, cos, 0f, 2, 3, 7, 6)
        seite(sin, -cos, 0f, 0, 4, 5, 1)
        seite(0f, 0f, -1f, 0, 2, 6, 4)
        seite(0f, 0f, 1f, 1, 5, 7, 3)
    }

    /** Die Außenkanten folgen dem Normalenversatz der Mittellinie, auch im engen Bogen.
     * Je Querschnitt teilen aufeinanderfolgende Segmente ihre Eckpunkte. */
    fun band(weg: List<Gleispunkt>, versatz: Float, halb: Float, unten: Float, dach: Float) {
        var vor = -1
        for ((i, punkt) in weg.withIndex()) {
            val n = punkt.tangente.quer()
            val links = punkt.ort + n * (versatz - halb)
            val rechts = punkt.ort + n * (versatz + halb)
            if (i == 0 || i == weg.lastIndex) {
                val richtung = punkt.tangente * if (i == 0) -1f else 1f
                val normale = GelaendeMeshVektor(richtung.x, 0f, richtung.z)
                val j = ecken.size
                ecke(links, unten, normale)
                ecke(rechts, unten, normale)
                ecke(rechts, dach, normale)
                ecke(links, dach, normale)
                if (i == 0) flaeche(j, j + 1, j + 2, j + 3) else flaeche(j + 3, j + 2, j + 1, j)
            }
            val j = ecken.size
            val l = GelaendeMeshVektor(-n.x, 0f, -n.z)
            val r = GelaendeMeshVektor(n.x, 0f, n.z)
            ecke(links, unten, l)
            ecke(links, dach, l)
            ecke(links, dach, oben)
            ecke(rechts, dach, oben)
            ecke(rechts, dach, r)
            ecke(rechts, unten, r)
            if (i > 0) {
                for (seite in 0..4 step 2) {
                    flaeche(vor + seite, vor + seite + 1, j + seite + 1, j + seite)
                }
            }
            vor = j
        }
    }
}
