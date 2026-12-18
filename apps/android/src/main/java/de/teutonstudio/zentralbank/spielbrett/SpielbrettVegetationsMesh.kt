package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private val rinde = Color(0xFF70452A)
private val tiefgruen = Color(0xFF103D35)
private val nadeln = Color(0xFF155341)
private val triebe = Color(0xFF277953)
private val moos = Color(0xFF387035)
private val laub = Color(0xFF659A39)
private val linde = Color(0xFF81AF43)
private val maigruen = Color(0xFFA3C854)
private val tannenfarben = listOf(tiefgruen to nadeln, nadeln to triebe, tiefgruen to moos, moos to laub)
private val laubfarben = listOf(moos, laub, linde, maigruen)
private val stroh = Color(0xFFD8B34D)
private val teich = Color(0xFF3B8387)
private val sand = Color(0xFFF2CF89)
private val schatten = Color(0x420E2D25)
private const val boden = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE

/** Gemeinsame Geometrie je Farbe. Weder Stämme noch einzelne Kronen brauchen SceneView-Knoten. */
internal fun List<Landschaftsdetail>.vegetationsMeshes(): Map<Color, GelaendeMeshDaten> {
    val meshes = mutableMapOf<Color, PflanzenMesh>()
    fun farbe(farbe: Color) = meshes.getOrPut(farbe) { PflanzenMesh() }
    for ((_, motiv, p, r, h, winkel, farbton, absenkung) in this) {
        val hell = farbton >= 2
        when (motiv) {
            Motiv.TANNE, Motiv.LAUBBAUM -> {
                val jung = h < .4f
                // Auf der Schräge sitzt der Stamm tiefer. Ein flacher Schatten würde dort schweben.
                val wurzel = boden - absenkung
                if (absenkung == 0f) {
                    farbe(schatten).kegel(p, boden + .003f, r * .84f, .002f, winkel, if (jung) 5 else 7, breite = .82f)
                }
                farbe(rinde).kegel(p, wurzel, r * .24f, h * .65f, winkel, 4)
                if (motiv == Motiv.TANNE) {
                    val (unten, oben) = tannenfarben[farbton]
                    if (jung) {
                        farbe(oben).kegel(p, wurzel + h * .16f, r, h * .84f, winkel, 5)
                    } else {
                        farbe(unten).kegel(p, wurzel + h * .16f, r, h * .55f, winkel, 6)
                        farbe(oben).kegel(p, wurzel + h * .42f, r * .78f, h * .58f, winkel + .5f, 6)
                    }
                } else {
                    farbe(laubfarben[farbton]).krone(p, wurzel + h * .32f, r, h * .68f, winkel)
                }
            }
            Motiv.BUSCH -> farbe(if (hell) laub else triebe).krone(p, boden - .02f, r, h + .02f, winkel)
            Motiv.TUEMPEL -> farbe(teich).kegel(p, boden + .005f, r, h, winkel, 9, breite = .74f)
            Motiv.DUENE -> farbe(sand).kegel(p, boden, r, h, winkel, 6, breite = .64f, neigung = r * .55f)
            Motiv.GRAS, Motiv.SCHILF, Motiv.TROCKENGRAS -> {
                val halme = farbe(when (motiv) {
                    Motiv.TROCKENGRAS -> if (hell) stroh else rinde
                    Motiv.SCHILF -> if (hell) maigruen else stroh
                    else -> if (hell) maigruen else laub
                })
                repeat(3) { i ->
                    val w = winkel + i * (2 * PI / 3).toFloat()
                    val fuss = p + BrettPunkt(cos(w), sin(w)) * (r * .34f)
                    halme.kegel(fuss, boden, r * .34f, h * (1f - .15f * i), w, 3, neigung = r * .58f)
                }
            }
        }
    }
    return meshes.mapValues { it.value.baue() }
}

private class PflanzenMesh {
    private val ecken = mutableListOf<GelaendeMeshEcke>()
    private val indizes = mutableListOf<Int>()

    fun baue() = GelaendeMeshDaten(ecken, indizes)

    private fun ecke(p: BrettPunkt, y: Float, nx: Float, ny: Float, nz: Float): Int {
        val laenge = sqrt(nx * nx + ny * ny + nz * nz)
        ecken.add(GelaendeMeshEcke(GelaendeMeshVektor(p.x, y, p.z), GelaendeMeshVektor(nx / laenge, ny / laenge, nz / laenge)))
        return ecken.lastIndex
    }

    private fun dreieck(a: Int, b: Int, c: Int) {
        indizes.add(a)
        indizes.add(b)
        indizes.add(c)
    }

    /** Ein gemeinsamer Ring pro Kegel. Die lokale X-Achse bestimmt die Neigung eines Halms. */
    fun kegel(
        p: BrettPunkt, y: Float, r: Float, h: Float, winkel: Float, seiten: Int,
        breite: Float = 1f, neigung: Float = 0f,
    ) {
        val achse = BrettPunkt(cos(winkel), sin(winkel))
        val spitze = ecke(p + achse * neigung, y + h, 0f, 1f, 0f)
        val start = ecken.size
        repeat(seiten) { i ->
            val w = (2 * PI * i / seiten).toFloat()
            val ort = p + achse * (r * cos(w)) + achse.quer() * (r * breite * sin(w))
            val n = achse * cos(w) + achse.quer() * (sin(w) / breite)
            ecke(ort, y, n.x, (r - neigung * cos(w)) / h, n.z)
            dreieck(start + i, spitze, start + (i + 1) % seiten)
        }
    }

    fun krone(p: BrettPunkt, y: Float, r: Float, h: Float, winkel: Float) {
        val unten = ecke(p, y, 0f, -1f, 0f)
        val oben = ecke(p, y + h, 0f, 1f, 0f)
        val start = ecken.size
        repeat(5) { i ->
            val w = winkel + (2 * PI * i / 5).toFloat()
            val richtung = BrettPunkt(cos(w), sin(w))
            ecke(p + richtung * r, y + h * .33f, richtung.x, -.38f, richtung.z)
            ecke(p + richtung * (r * .81f), y + h * .76f, richtung.x, .58f, richtung.z)
            val a = start + i * 2
            val b = start + (i + 1) % 5 * 2
            dreieck(a, b, unten)
            dreieck(a, a + 1, b)
            dreieck(a + 1, b + 1, b)
            dreieck(a + 1, oben, b + 1)
        }
    }
}
