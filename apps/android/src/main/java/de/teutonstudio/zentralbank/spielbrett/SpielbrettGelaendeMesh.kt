package de.teutonstudio.zentralbank.spielbrett

import kotlin.math.abs
import kotlin.math.sqrt

internal const val GELAENDE_BEVEL_BREITE = 0.12f
internal const val GELAENDE_BEVEL_HOEHE = 0.08f
internal const val WASSER_DREIECK_HOEHE = 0.045f
internal const val WASSER_BEVEL_BREITE = 0.12f
internal const val WASSER_BEVEL_HOEHE = 0.032f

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
    val ecken = mutableListOf<GelaendeMeshEcke>()
    val indizes = mutableListOf<Int>()
    geometrie.dreiecke.forEachIndexed { index, dreieck ->
        if (index % 2 == farbIndex) {
            val basis = ecken.size
            dreieck.ecken.forEach { punkt ->
                ecken += GelaendeMeshEcke(
                    GelaendeMeshVektor(punkt.x, OBERFLAECHEN_ABSTAND, punkt.z),
                    GelaendeMeshVektor(0f, 1f, 0f),
                )
            }
            // Beide Dreieckausrichtungen erhalten dieselbe nach oben gerichtete Wicklung.
            val a = dreieck.ecken[0]
            val b = dreieck.ecken[1]
            val c = dreieck.ecken[2]
            val nachOben = (b.z - a.z) * (c.x - a.x) - (b.x - a.x) * (c.z - a.z) > 0f
            indizes += if (nachOben) listOf(basis, basis + 1, basis + 2)
                else listOf(basis, basis + 2, basis + 1)
        }
    }
    if (indizes.isEmpty()) null else GelaendeMeshDaten(ecken, indizes)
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
): Map<DreieckTyp, GelaendeMeshDaten> = auflagen
    .asSequence()
    .filter { it.ebene == AuflagenEbene.LAND }
    .groupBy(DreieckAuflage::typ)
    .mapValues { (_, landauflagen) ->
        GelaendeMeshErsteller(
            basisY = OBERFLAECHEN_ABSTAND,
            obenY = oberkante,
            bevelBreite = GELAENDE_BEVEL_BREITE,
            bevelHoehe = bevelHoehe,
        ).apply {
            landauflagen.forEach { auflage ->
                fuegeDreieckHinzu(geometrie.dreieck(auflage.position))
            }
        }.baue()
    }

/** Bündelt alle nicht mit Land belegten Kartendreiecke zu einer abgeschrägten Wasseroberfläche. */
internal fun erstelleAbgeschraegtesWasserMesh(
    geometrie: SpielbrettGeometrie,
    auflagen: List<DreieckAuflage>,
): GelaendeMeshDaten? {
    val landPositionen = auflagen
        .asSequence()
        .filter { auflage -> auflage.ebene == AuflagenEbene.LAND }
        .map(DreieckAuflage::position)
        .toSet()
    val wasserDreiecke = geometrie.dreiecke.filter { dreieck ->
        dreieck.position !in landPositionen
    }
    if (wasserDreiecke.isEmpty()) return null

    return GelaendeMeshErsteller(
        basisY = 0f,
        obenY = WASSER_DREIECK_HOEHE,
        bevelBreite = WASSER_BEVEL_BREITE,
        bevelHoehe = WASSER_BEVEL_HOEHE,
    ).apply {
        wasserDreiecke.forEach(::fuegeDreieckHinzu)
    }.baue()
}

/**
 * Verbindet die tiefer liegende, große Wasserfläche lückenlos mit der Außenkontur des Bretts.
 * Die innere Kante endet auf der Höhe, auf der auch das Bevel der Wasserdreiecke beginnt.
 */
internal fun erstelleAbgeschraegtenWasserRand(
    geometrie: SpielbrettGeometrie,
    aussenY: Float,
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
    val innenY = WASSER_DREIECK_HOEHE - WASSER_BEVEL_HOEHE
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
        val nachInnenY = innenY - aussenY
        val nachInnenZ = innenA.z - aussenA.z
        val normale = normalisiere(
            x = nachInnenY * tangenteZ,
            y = nachInnenZ * tangenteX - nachInnenX * tangenteZ,
            z = -nachInnenY * tangenteX,
        )
        val ersterIndex = ecken.size
        listOf(
            GelaendeMeshVektor(aussenA.x, aussenY, aussenA.z),
            GelaendeMeshVektor(aussenB.x, aussenY, aussenB.z),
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

private class GelaendeMeshErsteller(
    private val basisY: Float,
    private val obenY: Float,
    private val bevelBreite: Float,
    private val bevelHoehe: Float,
) {
    private val ecken = mutableListOf<GelaendeMeshEcke>()
    private val indizes = mutableListOf<Int>()

    fun fuegeDreieckHinzu(dreieck: GrundDreieck) {
        val aussen = dreieck.ecken
        val mittelpunkt = dreieck.mittelpunkt
        val innenRadius = abstandZuGerade(mittelpunkt, aussen[0], aussen[1])
        val innenFaktor = (1f - bevelBreite / innenRadius).coerceIn(0.5f, 0.95f)
        val innen = aussen.map { ecke ->
            BrettPunkt(
                x = mittelpunkt.x + (ecke.x - mittelpunkt.x) * innenFaktor,
                z = mittelpunkt.z + (ecke.z - mittelpunkt.z) * innenFaktor,
            )
        }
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
