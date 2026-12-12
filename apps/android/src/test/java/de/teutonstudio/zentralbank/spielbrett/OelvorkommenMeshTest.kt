package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHexagon
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import org.junit.Assert.*
import org.junit.Test

class OelvorkommenMeshTest {
    @Test
    fun oelflaechenTeilenNurMitKantennachbarnEineNaht() {
        val geometrie = berechneSpielbrettGeometrie(KartenHexagon(radius = 4))
        val feld = DreieckPosition(0, 0, DreieckAusrichtung.UNTEN)
        val nachbar = DreieckPosition(0, 0, DreieckAusrichtung.OBEN)
        val entfernt = DreieckPosition(1, 0, DreieckAusrichtung.OBEN)
        fun gemeinsamePunkte(zweitesFeld: DreieckPosition): Int {
            val mesh = requireNotNull(erstelleOelflaechenMesh(geometrie, mapOf(feld to 1f, zweitesFeld to 0.1f)))
            return mesh.ecken.size - mesh.ecken.distinct().size
        }
        assertEquals(3, gemeinsamePunkte(nachbar))
        assertEquals(0, gemeinsamePunkte(entfernt))
        assertEquals(listOf(KartenAnsicht.STRATEGISCH), KartenAnsicht.entries.filter { it.zeigtVorkommen })
    }

    @Test
    fun sechsOelfelderSchliessenDieLueckeAnDerGemeinsamenEcke() {
        val geometrie = berechneSpielbrettGeometrie(KartenHexagon(radius = 4))
        val ecke = KartenEcke(0, 0)
        val punkt = requireNotNull(geometrie.punkt(ecke))
        val feldhoehen = angrenzendeFelder(ecke).mapIndexed { index, feld ->
            feld.zu3DPosition() to if (index == 0) 1f else 0.1f
        }.toMap()
        val mesh = requireNotNull(erstelleOelflaechenMesh(geometrie, feldhoehen))
        val eckenAmMittelpunkt = mesh.indizes.distinct().map { mesh.ecken[it].position }
            .filter { it.x == punkt.x && it.z == punkt.z }

        assertEquals(List(6) { GelaendeMeshVektor(punkt.x, 1f, punkt.z) }, eckenAmMittelpunkt)
    }

    @Test
    fun fuenfOelfelderLassenDieOffeneUferkanteFrei() {
        val geometrie = berechneSpielbrettGeometrie(KartenHexagon(radius = 4))
        val ecke = KartenEcke(0, 0)
        val punkt = requireNotNull(geometrie.punkt(ecke))
        val feldhoehen = angrenzendeFelder(ecke).take(5).associate { it.zu3DPosition() to 1f }
        val mesh = requireNotNull(erstelleOelflaechenMesh(geometrie, feldhoehen))

        assertTrue(mesh.ecken.none { it.position.x == punkt.x && it.position.z == punkt.z })
    }

    @Test
    fun maximaleZoomtiefeHatAufGrossenUndKleinenKartenDenselbenWeltabstand() {
        fun minimaleDistanz(radius: Int): Float {
            val geometrie = berechneSpielbrettGeometrie(KartenHexagon(radius = radius))
            val basisAbstand = maxOf(geometrie.breite, geometrie.tiefe) * 1.15f
            return basisAbstand / maximalerSpielbrettZoom(basisAbstand)
        }
        assertEquals(minimaleDistanz(3), minimaleDistanz(52), 0.0001f)
    }
}
