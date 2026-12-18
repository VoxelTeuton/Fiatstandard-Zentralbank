package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlin.math.sqrt

internal data class GebirgsMesh(
    val fels: GelaendeMeshDaten,
    val schiefer: GelaendeMeshDaten?,
    val schnee: GelaendeMeshDaten?,
)

private const val BERGFUSS = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE - GELAENDE_BEVEL_HOEHE

/** Liefert die Rasterkanten, an die auf beiden Seiten ein Gebirgsdreieck grenzt. */
internal fun ermittleGebirgsBinnenkanten(
    gebirgsPositionen: Iterable<DreieckPosition>,
): Set<KartenKante> = gebirgsPositionen
    .flatMap { position -> position.zuKartenFeld().kanten() }
    .groupingBy { kante -> kante }
    .eachCount()
    .filterValues { anzahl -> anzahl == 2 }
    .keys

/**
 * Jedes Feld hat einen eigenen Gipfel. Benachbarte Hänge teilen ihre Sättel
 * an Kanten und Ecken. Gleise und bebaute Ecken unterbrechen den Grat.
 */
internal fun erstelleGebirgsMesh(
    geometrie: SpielbrettGeometrie,
    auflagen: List<DreieckAuflage>,
    schienen: Set<KartenKante> = emptySet(),
    belegteEcken: Set<KartenEcke> = emptySet(),
): GebirgsMesh? {
    val gipfel = mutableMapOf<DreieckPosition, GelaendeMeshVektor>()
    val nachbarn = mutableMapOf<KartenKante, MutableList<DreieckPosition>>()
    val anEcke = mutableMapOf<KartenEcke, MutableList<DreieckPosition>>()
    val gesperrt = belegteEcken.toMutableSet()
    for (gleis in schienen) {
        gesperrt.add(gleis.anfang)
        gesperrt.add(gleis.ende)
    }
    for ((position, typ, ebene) in auflagen) {
        if (ebene != AuflagenEbene.LAND || typ.relief != DreieckRelief.GEBIRGE) continue
        val mitte = geometrie.dreieck(position).mittelpunkt
        val zufall = position.feldZufall()
        gipfel[position] = GelaendeMeshVektor(
            mitte.x + (zufall.nextFloat() - .5f) * .23f,
            OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE + .33f + zufall.nextFloat() * .76f,
            mitte.z + (zufall.nextFloat() - .5f) * .23f,
        )
        val feld = position.zuKartenFeld()
        for (ecke in feld.ecken()) {
            if (ecke !in gesperrt) anEcke.getOrPut(ecke) { mutableListOf() }.add(position)
        }
        for (kante in feld.kanten()) {
            if (kante !in schienen) nachbarn.getOrPut(kante) { mutableListOf() }.add(position)
        }
    }
    if (gipfel.isEmpty()) return null

    val ecksaettel = mutableMapOf<KartenEcke, GelaendeMeshVektor>()
    for ((ecke, berge) in anEcke) {
        if (berge.size < 2) continue
        // Zwei direkte Nachbarn sind schon über die Kantenmitte verbunden.
        if (berge.size == 2 && berge.first().zuKartenFeld().kanten().any {
                nachbarn[it]?.contains(berge.last()) == true
            }) continue
        val ort = requireNotNull(geometrie.punkt(ecke))
        val tiefsteSpitze = berge.minOf { gipfel.getValue(it).y }
        ecksaettel[ecke] = GelaendeMeshVektor(ort.x, BERGFUSS + (tiefsteSpitze - BERGFUSS) * .5f, ort.z)
    }

    val fels = Bergflaechen()
    val schiefer = Bergflaechen()
    val schnee = Bergflaechen()
    for ((position, spitze) in gipfel) {
        val dreieck = geometrie.dreieck(position)
        val feld = position.zuKartenFeld()
        val ecken = feld.ecken()
        val fuss = buildList {
            feld.kanten().forEachIndexed { index, kante ->
                val a = dreieck.ecken[index]
                val b = dreieck.ecken[(index + 1) % 3]
                val start = ecksaettel[ecken[index]]
                val ende = ecksaettel[ecken[(index + 1) % 3]]
                val nachbar = nachbarn[kante]?.firstOrNull { it != position }
                // Ein freier Hang endet auf dem eigenen Feld vor der Gleisbettkante.
                fun rand(t: Float): GelaendeMeshVektor {
                    val punkt = a + (b - a) * t
                    val p = if (nachbar != null) punkt else punkt + (dreieck.mittelpunkt - punkt) * .32f
                    return GelaendeMeshVektor(p.x, BERGFUSS, p.z)
                }
                // Der Endpunkt folgt als Startpunkt der nächsten Seite. Auf einer
                // Binnenkante verläuft der Grat direkt vom Eck- zum Kantensattel.
                if (start != null) add(start)
                if (nachbar != null) {
                    if (start == null) add(rand(.28f))
                    val tiefereSpitze = minOf(spitze.y, gipfel.getValue(nachbar).y)
                    add(rand(.5f).copy(y = BERGFUSS + (tiefereSpitze - BERGFUSS) * .58f))
                    if (ende == null) add(rand(.72f))
                } else {
                    val links = rand(.28f)
                    val rechts = rand(.72f)
                    add(links)
                    add(rechts)
                    // Freiliegende Felswände schließen den Grat innerhalb des Bergfeldes.
                    if (start != null) fels.dreieck(start, links, start.copy(y = BERGFUSS))
                    if (ende != null) fels.dreieck(rechts, ende, ende.copy(y = BERGFUSS))
                }
            }
        }
        // Die Schneelinie folgt den einzelnen Graten. Geteilte Schnittpunkte
        // verhindern Spalten und übereinanderliegende Flächen.
        val kappe = if (spitze.y > BERGFUSS + .85f) fuss.mapIndexed { i, punkt ->
            val t = (spitze.y - BERGFUSS - .70f) / (spitze.y - punkt.y) * (if (i % 2 == 0) 1f else .72f)
            GelaendeMeshVektor(spitze.x + (punkt.x - spitze.x) * t, spitze.y + (punkt.y - spitze.y) * t,
                spitze.z + (punkt.z - spitze.z) * t)
        } else null
        for (i in fuss.indices) {
            val j = (i + 1) % fuss.size
            // Ein dunkleres Gesteinsband betont die steilen Flanken hoher Gipfel.
            val wand = if (kappe != null && i % 3 == 1) schiefer else fels
            if (kappe == null) {
                wand.dreieck(fuss[i], fuss[j], spitze)
            } else {
                wand.dreieck(fuss[i], fuss[j], kappe[i])
                wand.dreieck(kappe[i], fuss[j], kappe[j])
                schnee.dreieck(kappe[i], kappe[j], spitze)
            }
        }
    }
    return GebirgsMesh(requireNotNull(fels.baueOderNull()), schiefer.baueOderNull(), schnee.baueOderNull())
}

internal class Bergflaechen {
    private val ecken = mutableListOf<GelaendeMeshEcke>()
    private val indizes = mutableListOf<Int>()

    fun dreieck(
        a: GelaendeMeshVektor,
        b: GelaendeMeshVektor,
        c: GelaendeMeshVektor,
    ) {
        var punkte = listOf(a, b, c)
        var normale = punkte.flaechenNormale()
        if (normale.y < 0f) {
            punkte = listOf(a, c, b)
            normale = punkte.flaechenNormale()
        }
        val ersterIndex = ecken.size
        punkte.forEach { punkt -> ecken += GelaendeMeshEcke(punkt, normale) }
        indizes += listOf(ersterIndex, ersterIndex + 1, ersterIndex + 2)
    }

    fun baueOderNull(): GelaendeMeshDaten? = if (ecken.isEmpty()) {
        null
    } else {
        GelaendeMeshDaten(ecken.toList(), indizes.toList())
    }
}

private fun List<GelaendeMeshVektor>.flaechenNormale(): GelaendeMeshVektor {
    val kreuzprodukt = (this[1] - this[0]).kreuz(this[2] - this[0])
    val laenge = sqrt(
        kreuzprodukt.x * kreuzprodukt.x +
            kreuzprodukt.y * kreuzprodukt.y +
            kreuzprodukt.z * kreuzprodukt.z,
    )
    require(laenge > 0.0001f) { "Eine Gebirgsfläche darf nicht entartet sein." }
    return GelaendeMeshVektor(
        kreuzprodukt.x / laenge,
        kreuzprodukt.y / laenge,
        kreuzprodukt.z / laenge,
    )
}

private operator fun GelaendeMeshVektor.minus(anderer: GelaendeMeshVektor) =
    GelaendeMeshVektor(x - anderer.x, y - anderer.y, z - anderer.z)

private fun GelaendeMeshVektor.kreuz(anderer: GelaendeMeshVektor) = GelaendeMeshVektor(
    x = y * anderer.z - z * anderer.y,
    y = z * anderer.x - x * anderer.z,
    z = x * anderer.y - y * anderer.x,
)
