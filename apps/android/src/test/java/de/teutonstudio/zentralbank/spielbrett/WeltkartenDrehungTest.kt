package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import dev.romainguy.kotlin.math.Quaternion
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Transform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WeltkartenDrehungTest {
    @Test fun standorteBehaltenIhrePlaetzeBeiUmsortierungUndWiederverwendung() {
        val (a, b, c, d) = (0..3).map { KartenOrt.Ecke(KartenEcke(2 * it, 0)) }
        val voll = weltkartenPlaetze(emptyList(), setOf(a, b, c))
        assertEquals(voll, weltkartenPlaetze(voll, setOf(c, a, b)))
        val weniger = weltkartenPlaetze(voll, setOf(c, b))
        assertEquals(listOf(null, b, c), weniger)
        assertEquals(listOf(d, b, c), weltkartenPlaetze(weniger, setOf(b, c, d)))
        assertEquals(listOf(null, null, null), weltkartenPlaetze(voll, emptySet()))
        assertEquals(listOf(a, b, c, d), weltkartenPlaetze(voll, setOf(d, c, b, a)))
    }

    @Test
    fun kamerarollAendertDieBlickachseDerTafelNicht() {
        val kamerawinkel = listOf(
            Rotation(x = 32f, y = -48f, z = 57f),
            Rotation(x = -47f, y = 118f, z = -30f),
        )

        for (winkel in kamerawinkel) {
            val kameraDrehung = Quaternion.fromEuler(winkel)
            val kamera = Transform(quaternion = kameraDrehung)
            val tafel = Transform(quaternion = weltkartenDrehung(kameraDrehung))

            assertTrue("Die Kamera ist um ihre Blickachse geneigt", abs(kamera.x.y) > 0.1f)
            assertEquals(kamera.z.x, tafel.z.x, 0.0001f)
            assertEquals(kamera.z.y, tafel.z.y, 0.0001f)
            assertEquals(kamera.z.z, tafel.z.z, 0.0001f)
            assertEquals("Die rechte Kante bleibt horizontal", 0f, tafel.x.y, 0.0001f)
            assertTrue("Die Oberseite der Tafel zeigt nach oben", tafel.y.y > 0f)
        }
    }
}
