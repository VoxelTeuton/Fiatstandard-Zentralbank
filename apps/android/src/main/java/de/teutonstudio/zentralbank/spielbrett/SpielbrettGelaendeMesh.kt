package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.binnenmeerFelder
import kotlin.math.abs
import kotlin.math.sqrt

internal const val GELAENDE_BEVEL_BREITE = 0.24f
internal const val GELAENDE_BEVEL_HOEHE = 0.10f
internal const val WASSER_DREIECK_HOEHE = 0.045f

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

internal data class WasserMeshes(
    val meer: GelaendeMeshDaten,
    val binnen: GelaendeMeshDaten?,
    val kueste: Kueste?,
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

internal fun erstelleFlachesDreiecksMesh(
    dreiecke: Sequence<GrundDreieck>,
    hoehe: Float,
    kueste: List<BrettPunkt> = emptyList(),
    aussenFaktor: Float = 1f,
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
    // Das Außenmeer setzt dasselbe Mesh mit unveränderter Höhe und Normale fort.
    for (i in kueste.indices) {
        val a = kueste[i]
        val b = kueste[(i + 1) % kueste.size]
        val basis = ecken.size
        for (punkt in listOf(a, b, b * aussenFaktor, a * aussenFaktor)) {
            ecken.add(GelaendeMeshEcke(GelaendeMeshVektor(punkt.x, hoehe, punkt.z), normale))
        }
        indizes += listOf(basis, basis + 1, basis + 2, basis, basis + 2, basis + 3)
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

internal fun binnenmeerDreiecke(geometrie: SpielbrettGeometrie, auflagen: List<DreieckAuflage>): Set<DreieckPosition> =
    binnenmeerFelder(wasserdreiecke(geometrie, auflagen).map { it.position.zuKartenFeld() }) {
        geometrie.enthaelt(it.zu3DPosition())
    }.mapTo(hashSetOf()) { it.zu3DPosition() }

internal fun erstelleWasserMeshes(geometrie: SpielbrettGeometrie, auflagen: List<DreieckAuflage>): WasserMeshes {
    val binnen = binnenmeerDreiecke(geometrie, auflagen)
    val meer = wasserdreiecke(geometrie, auflagen).filterNot { it.position in binnen }
    return WasserMeshes(
        meer = requireNotNull(erstelleFlachesDreiecksMesh(meer, WASSER_DREIECK_HOEHE,
            geometrie.aussenKontur(), maxOf(64f, 10_000f / geometrie.tiefe))),
        binnen = erstelleFlachesDreiecksMesh(binnen.asSequence().map(geometrie::dreieck), WASSER_DREIECK_HOEHE),
        kueste = erstelleKueste(geometrie, auflagen, binnen),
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
