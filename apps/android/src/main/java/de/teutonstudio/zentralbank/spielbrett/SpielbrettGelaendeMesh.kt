package de.teutonstudio.zentralbank.spielbrett

import kotlin.math.abs
import kotlin.math.sqrt

internal const val GELAENDE_BEVEL_BREITE = 0.24f
internal const val GELAENDE_BEVEL_HOEHE = 0.10f
internal const val WASSER_DREIECK_HOEHE = 0.045f
internal const val WASSER_BEVEL_BREITE = 0.42f
internal const val WASSER_BEVEL_HOEHE = 0.18f
internal const val WASSER_AUSSEN_HOEHE = WASSER_DREIECK_HOEHE - WASSER_BEVEL_HOEHE

internal data class GelaendeMeshVektor(
    val x: Float,
    val y: Float,
    val z: Float,
)

internal data class GelaendeMeshEcke(
    val position: GelaendeMeshVektor,
    val normale: GelaendeMeshVektor,
)

internal data class GelaendeMeshDaten(
    val ecken: List<GelaendeMeshEcke>,
    val indizes: List<Int>,
) {
    init {
        require(ecken.isNotEmpty())
        require(indizes.isNotEmpty() && indizes.size % 3 == 0)
        require(indizes.all { it in ecken.indices })
    }
}

internal data class WasserRandMeshDaten(
    val aussenKontur: List<BrettPunkt>,
    val mesh: GelaendeMeshDaten,
)

/** Zwei gemeinsame Rasterflächen statt eines Scene-Nodes je Dreieck. */
internal fun erstelleBearbeitungsRasterMeshes(
    geometrie: SpielbrettGeometrie,
): List<GelaendeMeshDaten> = (0..1).mapNotNull { farbIndex ->
    erstelleFlachesDreiecksMesh(
        geometrie.dreiecke.asSequence().filterIndexed { index, _ -> index % 2 == farbIndex },
        OBERFLAECHEN_ABSTAND,
    )
}

/**
 * Erzeugt je Gelaendetyp ein gemeinsames Mesh. Nur Landauflagen werden aufgenommen;
 * Spezialauflagen behalten ihre bisherige, nicht abgeschraegte Darstellung.
 */
internal fun erstelleAbgeschraegteGelaendeMeshes(
    geometrie: SpielbrettGeometrie,
    auflagen: List<DreieckAuflage>,
    oberkante: Float = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE,
    bevelHoehe: Float = GELAENDE_BEVEL_HOEHE,
    bevelBreite: Float = GELAENDE_BEVEL_BREITE,
): Map<DreieckTyp, GelaendeMeshDaten> = auflagen
    .asSequence()
    .filter { it.ebene == AuflagenEbene.LAND }
    .groupBy(DreieckAuflage::typ)
    .mapValues { (_, landauflagen) ->
        GelaendeMeshErsteller(
            basisY = OBERFLAECHEN_ABSTAND,
            obenY = oberkante,
            bevelBreite = bevelBreite,
            bevelHoehe = bevelHoehe,
        ).apply {
            landauflagen.forEach { auflage ->
                fuegeDreieckHinzu(geometrie.dreieck(auflage.position))
            }
        }.baue()
    }

/** Fasst alle Wasserfelder zu einer ebenen Oberfläche zusammen. */
internal fun erstelleWasserMesh(
    geometrie: SpielbrettGeometrie,
    auflagen: List<DreieckAuflage>,
): GelaendeMeshDaten? = erstelleFlachesDreiecksMesh(wasserdreiecke(geometrie, auflagen), WASSER_DREIECK_HOEHE)

private fun erstelleFlachesDreiecksMesh(
    dreiecke: Sequence<GrundDreieck>,
    hoehe: Float,
): GelaendeMeshDaten? {
    val ecken = mutableListOf<GelaendeMeshEcke>()
    val indizes = mutableListOf<Int>()
    val normale = GelaendeMeshVektor(0f, 1f, 0f)
    dreiecke.forEach { dreieck ->
        val basis = ecken.size
        dreieck.ecken.forEach { punkt ->
            ecken.add(GelaendeMeshEcke(GelaendeMeshVektor(punkt.x, hoehe, punkt.z), normale))
        }
        val (a, b, c) = dreieck.ecken
        val nachOben = (b.z - a.z) * (c.x - a.x) - (b.x - a.x) * (c.z - a.z) > 0f
        indizes += if (nachOben) listOf(basis, basis + 1, basis + 2)
            else listOf(basis, basis + 2, basis + 1)
    }
    return if (indizes.isEmpty()) null else GelaendeMeshDaten(ecken, indizes)
}

private fun wasserdreiecke(
    geometrie: SpielbrettGeometrie,
    auflagen: List<DreieckAuflage>,
): Sequence<GrundDreieck> {
    val landPositionen = auflagen.asSequence().filter { it.ebene == AuflagenEbene.LAND }
        .map(DreieckAuflage::position).toHashSet()
    return geometrie.dreiecke.asSequence().filterNot { it.position in landPositionen }
}

/**
 * Verbindet die tiefer liegende, große Wasserfläche lückenlos mit der Außenkontur des Bretts.
 * Die innere Kante endet auf derselben Höhe wie die Wasserfelder.
 */
internal fun erstelleAbgeschraegtenWasserRand(
    geometrie: SpielbrettGeometrie,
): WasserRandMeshDaten {
    val innenKontur = geometrie.aussenKontur()
    require(innenKontur.size >= 3)
    val mitte = BrettPunkt(
        x = innenKontur.sumOf { punkt -> punkt.x.toDouble() }.toFloat() / innenKontur.size,
        z = innenKontur.sumOf { punkt -> punkt.z.toDouble() }.toFloat() / innenKontur.size,
    )
    val innenRadius = innenKontur.indices.minOf { index ->
        abstandZuGerade(
            punkt = mitte,
            a = innenKontur[index],
            b = innenKontur[(index + 1) % innenKontur.size],
        )
    }
    require(innenRadius > 0f)
    val aussenFaktor = 1f + WASSER_BEVEL_BREITE / innenRadius
    val aussenKontur = innenKontur.map { punkt ->
        BrettPunkt(
            x = mitte.x + (punkt.x - mitte.x) * aussenFaktor,
            z = mitte.z + (punkt.z - mitte.z) * aussenFaktor,
        )
    }
    val innenY = WASSER_DREIECK_HOEHE
    val ecken = mutableListOf<GelaendeMeshEcke>()
    val indizes = mutableListOf<Int>()

    innenKontur.indices.forEach { index ->
        val naechsterIndex = (index + 1) % innenKontur.size
        val innenA = innenKontur[index]
        val innenB = innenKontur[naechsterIndex]
        val aussenA = aussenKontur[index]
        val aussenB = aussenKontur[naechsterIndex]
        val tangenteX = aussenB.x - aussenA.x
        val tangenteZ = aussenB.z - aussenA.z
        val nachInnenX = innenA.x - aussenA.x
        val nachInnenY = WASSER_BEVEL_HOEHE
        val nachInnenZ = innenA.z - aussenA.z
        val normale = normalisiere(
            x = nachInnenY * tangenteZ,
            y = nachInnenZ * tangenteX - nachInnenX * tangenteZ,
            z = -nachInnenY * tangenteX,
        )
        val ersterIndex = ecken.size
        listOf(
            GelaendeMeshVektor(aussenA.x, WASSER_AUSSEN_HOEHE, aussenA.z),
            GelaendeMeshVektor(aussenB.x, WASSER_AUSSEN_HOEHE, aussenB.z),
            GelaendeMeshVektor(innenB.x, innenY, innenB.z),
            GelaendeMeshVektor(innenA.x, innenY, innenA.z),
        ).forEach { position -> ecken += GelaendeMeshEcke(position, normale) }
        indizes += listOf(
            ersterIndex,
            ersterIndex + 2,
            ersterIndex + 1,
            ersterIndex,
            ersterIndex + 3,
            ersterIndex + 2,
        )
    }

    return WasserRandMeshDaten(
        aussenKontur = aussenKontur,
        mesh = GelaendeMeshDaten(ecken = ecken, indizes = indizes),
    )
}

internal fun GrundDreieck.eingerueckteEcken(breite: Float): List<BrettPunkt> {
    val innenRadius = abstandZuGerade(mittelpunkt, ecken[0], ecken[1])
    val faktor = (1f - breite / innenRadius).coerceIn(0.5f, 0.95f)
    return ecken.map { ecke ->
        BrettPunkt(
            x = mittelpunkt.x + (ecke.x - mittelpunkt.x) * faktor,
            z = mittelpunkt.z + (ecke.z - mittelpunkt.z) * faktor,
        )
    }
}

internal class GelaendeMeshErsteller(
    private val basisY: Float,
    private val obenY: Float,
    private val bevelBreite: Float,
    private val bevelHoehe: Float,
) {
    private val ecken = mutableListOf<GelaendeMeshEcke>()
    private val indizes = mutableListOf<Int>()

    fun fuegeDreieckHinzu(dreieck: GrundDreieck) {
        val aussen = dreieck.ecken
        val innen = dreieck.eingerueckteEcken(bevelBreite)
        val bevelBeginnY = obenY - bevelHoehe

        fuegeDreiecksflaecheHinzu(
            punkte = innen.map { punkt -> GelaendeMeshVektor(punkt.x, obenY, punkt.z) },
            normale = GelaendeMeshVektor(0f, 1f, 0f),
        )

        aussen.indices.forEach { index ->
            val naechsterIndex = (index + 1) % aussen.size
            val a = aussen[index]
            val b = aussen[naechsterIndex]
            val innenA = innen[index]
            val innenB = innen[naechsterIndex]
            val deltaX = b.x - a.x
            val deltaZ = b.z - a.z
            val aussenNormale = normalisiere(deltaZ, 0f, -deltaX)

            fuegeViereckHinzu(
                punkte = listOf(
                    GelaendeMeshVektor(a.x, basisY, a.z),
                    GelaendeMeshVektor(b.x, basisY, b.z),
                    GelaendeMeshVektor(b.x, bevelBeginnY, b.z),
                    GelaendeMeshVektor(a.x, bevelBeginnY, a.z),
                ),
                normale = aussenNormale,
            )

            fuegeViereckHinzu(
                punkte = listOf(
                    GelaendeMeshVektor(a.x, bevelBeginnY, a.z),
                    GelaendeMeshVektor(b.x, bevelBeginnY, b.z),
                    GelaendeMeshVektor(innenB.x, obenY, innenB.z),
                    GelaendeMeshVektor(innenA.x, obenY, innenA.z),
                ),
                normale = normalisiere(
                    x = aussenNormale.x * bevelHoehe,
                    y = bevelBreite,
                    z = aussenNormale.z * bevelHoehe,
                ),
            )
        }
    }

    fun baue(): GelaendeMeshDaten = GelaendeMeshDaten(
        ecken = ecken.toList(),
        indizes = indizes.toList(),
    )

    private fun fuegeDreiecksflaecheHinzu(
        punkte: List<GelaendeMeshVektor>,
        normale: GelaendeMeshVektor,
    ) {
        require(punkte.size == 3)
        val ersterIndex = fuegeEckenHinzu(punkte, normale)
        // Die Grunddreiecke laufen in der XZ-Ebene im Uhrzeigersinn; umgekehrt zeigt die
        // Deckflaeche nach oben.
        indizes += listOf(ersterIndex, ersterIndex + 2, ersterIndex + 1)
    }

    private fun fuegeViereckHinzu(
        punkte: List<GelaendeMeshVektor>,
        normale: GelaendeMeshVektor,
    ) {
        require(punkte.size == 4)
        val ersterIndex = fuegeEckenHinzu(punkte, normale)
        indizes += listOf(
            ersterIndex,
            ersterIndex + 2,
            ersterIndex + 1,
            ersterIndex,
            ersterIndex + 3,
            ersterIndex + 2,
        )
    }

    private fun fuegeEckenHinzu(
        punkte: List<GelaendeMeshVektor>,
        normale: GelaendeMeshVektor,
    ): Int = ecken.size.also {
        punkte.forEach { punkt -> ecken += GelaendeMeshEcke(punkt, normale) }
    }
}

private fun abstandZuGerade(
    punkt: BrettPunkt,
    a: BrettPunkt,
    b: BrettPunkt,
): Float {
    val deltaX = b.x - a.x
    val deltaZ = b.z - a.z
    val laenge = sqrt(deltaX * deltaX + deltaZ * deltaZ)
    return abs(deltaZ * punkt.x - deltaX * punkt.z + b.x * a.z - b.z * a.x) / laenge
}

private fun normalisiere(
    x: Float,
    y: Float,
    z: Float,
): GelaendeMeshVektor {
    val laenge = sqrt(x * x + y * y + z * z)
    require(laenge > 0f)
    return GelaendeMeshVektor(x / laenge, y / laenge, z / laenge)
}
