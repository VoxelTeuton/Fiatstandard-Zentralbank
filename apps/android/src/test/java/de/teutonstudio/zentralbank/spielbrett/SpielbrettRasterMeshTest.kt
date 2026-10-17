package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpielbrettRasterMeshTest {
    @Test
    fun `grosser Editor-Ausschnitt wird vollstaendig in zwei Meshes gebuendelt`() {
        val geometrie = berechneSpielbrettGeometrie(KartenHexagon(radius = 2))
            .rasterAusschnittUm(DreieckPosition(0, 0, DreieckAusrichtung.OBEN))
        val meshes = erstelleBearbeitungsRasterMeshes(geometrie)
        assertEquals(1250, geometrie.dreiecke.size)
        assertEquals(2, meshes.size)
        assertEquals(1250 * 3, meshes.sumOf { it.indizes.size })
        meshes.forEachIndexed { farbIndex, mesh ->
            val erwartet = geometrie.dreiecke.filterIndexed { index, _ -> index % 2 == farbIndex }
                .flatMap { it.ecken }.map { GelaendeMeshVektor(it.x, OBERFLAECHEN_ABSTAND, it.z) }
            assertEquals(erwartet, mesh.ecken.map { it.position })
        }
    }

    @Test
    fun `beide Ausrichtungen zeigen nach oben und bleiben auf Rasterhoehe`() {
        val geometrie = berechneSpielbrettGeometrie(KartenHexagon(radius = 2))
        val meshes = erstelleBearbeitungsRasterMeshes(geometrie)
        meshes.forEach { mesh ->
            mesh.ecken.forEach { ecke ->
                assertEquals(OBERFLAECHEN_ABSTAND, ecke.position.y, 0f)
                assertEquals(GelaendeMeshVektor(0f, 1f, 0f), ecke.normale)
            }
            mesh.indizes.chunked(3).forEach { indizes ->
                val a = mesh.ecken[indizes[0]].position
                val b = mesh.ecken[indizes[1]].position
                val c = mesh.ecken[indizes[2]].position
                assertTrue((b.z - a.z) * (c.x - a.x) - (b.x - a.x) * (c.z - a.z) > 0f)
            }
        }
    }
}
