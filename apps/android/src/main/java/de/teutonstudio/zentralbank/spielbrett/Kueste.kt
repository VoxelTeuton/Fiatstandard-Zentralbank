package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlin.random.Random

internal data class Brandungspunkt(val ufer: BrettPunkt, val see: BrettPunkt, val fels: Float)

internal class Kueste(
    val sand: GelaendeMeshDaten?,
    val felsen: GelaendeMeshDaten?,
    val brandung: List<Brandungspunkt>,
    val indizes: List<Int>,
)

private data class Uferkante(val a: KartenEcke, val b: KartenEcke, val fels: Boolean, val samen: Int)
private const val UFER_OBEN = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE - GELAENDE_BEVEL_HOEHE
internal const val BRANDUNG_HOEHE = WASSER_DREIECK_HOEHE + .009f

/** Nur die offene See bekommt Brandung, auch direkt an der äußeren Brettkante.
 * Gemeinsame Landkanten fallen beim zweiten Auftreten heraus. */
internal fun erstelleKueste(
    geometrie: SpielbrettGeometrie,
    auflagen: List<DreieckAuflage>,
    binnen: Set<DreieckPosition>,
): Kueste? {
    val rand = mutableMapOf<KartenKante, Uferkante>()
    for ((position, typ, ebene) in auflagen) {
        if (ebene != AuflagenEbene.LAND) continue
        val feld = position.zuKartenFeld()
        val ecken = feld.ecken()
        val zufall = position.feldZufall()
        feld.kanten().forEachIndexed { i, kante ->
            // Jede Seite behält ihr Profil, auch wenn am Nachbarfeld Land hinzukommt.
            val samen = zufall.nextInt()
            if (rand.remove(kante) == null) {
                rand[kante] = Uferkante(ecken[i], ecken[(i + 1) % 3], typ.relief == DreieckRelief.GEBIRGE, samen)
            }
        }
    }
    for (feld in binnen) for (kante in feld.zuKartenFeld().kanten()) rand.remove(kante)
    if (rand.isEmpty()) return null

    // Benachbarte Streifen teilen die Winkelhalbierende. An Berührpunkten
    // mehrerer Inseln laufen die Streifen bis auf den gemeinsamen Punkt aus.
    val anschluesse = mutableMapOf<KartenEcke, MutableList<Uferkante>>()
    for (kante in rand.values) {
        anschluesse.getOrPut(kante.a) { mutableListOf() }.add(kante)
        anschluesse.getOrPut(kante.b) { mutableListOf() }.add(kante)
    }
    fun punkt(e: KartenEcke) = requireNotNull(geometrie.punkt(e))
    fun Uferkante.seewaerts() = (punkt(a) - punkt(b)).einheit().quer()
    fun profil(p: BrettPunkt, richtung: BrettPunkt, fels: Float, breite: Float) =
        Brandungspunkt(p + richtung * breite, p + richtung * .92f, fels)
    val anschluss = anschluesse.mapValues { (ecke, kanten) ->
        val richtung = if (kanten.size == 2) (kanten[0].seewaerts() + kanten[1].seewaerts()).einheit()
            else BrettPunkt(0f, 0f)
        val fels = kanten.count { it.fels }.toFloat() / kanten.size
        profil(punkt(ecke), richtung, fels, .24f - .11f * fels)
    }

    val sand = Bergflaechen()
    val felsen = Bergflaechen()
    val streifen = mutableListOf<Brandungspunkt>()
    val indizes = mutableListOf<Int>()
    for (kante in rand.values) {
        val a = punkt(kante.a)
        val entlang = punkt(kante.b) - a
        val raus = kante.seewaerts()
        val zufall = Random(kante.samen)
        val hang = if (kante.fels) felsen else sand
        val fels = if (kante.fels) 1f else 0f
        val start = anschluss.getValue(kante.a)
        val ende = anschluss.getValue(kante.b)
        var vorher = start
        var oben = a.inHoehe(UFER_OBEN)
        streifen.add(vorher)
        for (i in 1..6) {
            val t = i / 6f
            val p = a + entlang * t
            val breite = (if (kante.fels) .09f else .21f) + .11f * zufall.nextFloat()
            // Die Außenkante über die ganze Länge interpolieren, damit die
            // Dreiecke in spitzen Buchten nicht übereinanderklappen.
            val see = start.see + (ende.see - start.see) * t
            val abstand = (see.x - p.x) * raus.x + (see.z - p.z) * raus.z
            val aktuell = if (i == 6) ende else Brandungspunkt(p + raus * breite,
                see + raus * ((.92f - abstand) * 4f * t * (1f - t)), fels)
            val naechster = p.inHoehe(UFER_OBEN)
            val links = vorher.ufer.inHoehe(WASSER_DREIECK_HOEHE)
            val rechts = aktuell.ufer.inHoehe(WASSER_DREIECK_HOEHE)
            hang.dreieck(oben, links, naechster)
            hang.dreieck(naechster, links, rechts)
            if (kante.fels && i < 6) {
                val r = .11f + zufall.nextFloat() * .11f
                val mitte = p + raus * (.10f + zufall.nextFloat() * .13f) +
                    raus.quer() * ((zufall.nextFloat() - .5f) * .19f)
                felsen.klippe(mitte, raus, r, .09f + zufall.nextFloat() * .23f)
            }
            val j = (streifen.size - 1) * 2
            streifen.add(aktuell)
            indizes.addAll(listOf(j, j + 2, j + 1, j + 1, j + 2, j + 3))
            oben = naechster
            vorher = aktuell
        }
    }
    return Kueste(sand.baueOderNull(), felsen.baueOderNull(), streifen, indizes)
}

private fun BrettPunkt.inHoehe(y: Float) = GelaendeMeshVektor(x, y, z)

private fun Bergflaechen.klippe(p: BrettPunkt, raus: BrettPunkt, r: Float, hoehe: Float) {
    val quer = raus.quer() * r
    val fuss = listOf(p + quer, p + raus * r, p - quer, p - raus * r)
    val spitze = (p - raus * (.3f * r) + quer * .25f).inHoehe(WASSER_DREIECK_HOEHE + hoehe)
    for (i in fuss.indices) dreieck(fuss[i].inHoehe(0f), fuss[(i + 1) % 4].inHoehe(0f), spitze)
}
