package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BetrachtungsTransformationsStatusTest {
    @Test
    fun `Draufsicht bleibt senkrecht und Ziehen folgt den gedrehten Bildschirmachsen`() {
        val status = BetrachtungsTransformationsStatus(BetrachtungsTransformation(neigungGrad = 90f))

        status.zoome(2f)
        status.dreheUmFokus(azimutDeltaGrad = 90f, neigungsDeltaGrad = -30f)
        status.verschiebeDurchBildschirmgeste(12f, -6f, .5f)

        assertEquals(2f, status.zoom, .0001f)
        assertEquals(90f, status.azimutGrad, .0001f)
        assertEquals(90f, status.neigungGrad, .0001f)
        assertEquals(3f, status.fokusX, .0001f)
        assertEquals(6f, status.fokusZ, .0001f)
        assertEquals(status.transformation, BetrachtungsTransformationsStatus(status.transformation).transformation)
    }

    @Test
    fun `Rastwinkel nimmt auch am Nulldurchgang den kuerzesten Weg`() {
        assertEquals(0f, rastwinkel(7.49f), .0001f)
        assertEquals(15f, rastwinkel(7.51f), .0001f)
        assertEquals(-15f, rastwinkel(-11f), .0001f)
        assertEquals(345f, rastwinkel(352.4f), .0001f)
        assertEquals(360f, rastwinkel(352.6f), .0001f)
    }

    @Test
    fun `Fingerachse erfasst Drehsinn unabhaengig vom Zoom und vom Winkelsprung bei 180 Grad`() {
        assertEquals(90f, drehwinkel(Offset(1f, 0f), Offset(0f, 2f)), .001f)
        assertEquals(0f, drehwinkel(Offset(-1f, 1f), Offset(-3f, 3f)), .001f)
        assertEquals(-11.421f, drehwinkel(Offset(-10f, -1f), Offset(-10f, 1f)), .001f)
    }

    @Test
    fun `Zoom wird multipliziert und auf gueltigen Bereich begrenzt`() {
        val status = BetrachtungsTransformationsStatus()

        status.zoome(2f)
        assertEquals(2f, status.zoom, 0.0001f)

        status.zoome(100f)
        assertEquals(BetrachtungsTransformation.MAX_ZOOM, status.zoom, 0.0001f)

        status.zoome(0.0001f)
        assertEquals(BetrachtungsTransformation.MIN_ZOOM, status.zoom, 0.0001f)
    }

    @Test
    fun `Orbit normalisiert Azimut und begrenzt Neigung`() {
        val status = BetrachtungsTransformationsStatus(
            BetrachtungsTransformation(azimutGrad = 350f, neigungGrad = 80f),
        )

        status.dreheUmFokus(azimutDeltaGrad = 20f, neigungsDeltaGrad = 20f)

        assertEquals(10f, status.azimutGrad, 0.0001f)
        assertEquals(BetrachtungsTransformation.MAX_NEIGUNG_GRAD, status.neigungGrad, 0.0001f)
    }

    @Test
    fun `Ebenenverschiebung folgt der aktuellen Blickrichtung`() {
        val status = BetrachtungsTransformationsStatus()

        status.verschiebeInEbene(rechts = 2f, vorwaerts = 3f)
        assertEquals(2f, status.fokusX, 0.0001f)
        assertEquals(-3f, status.fokusZ, 0.0001f)

        status.setzeFokus(0f, 0f)
        status.dreheUmFokus(azimutDeltaGrad = 90f, neigungsDeltaGrad = 0f)
        status.verschiebeInEbene(rechts = 2f, vorwaerts = 3f)
        assertEquals(-3f, status.fokusX, 0.0001f)
        assertEquals(-2f, status.fokusZ, 0.0001f)
    }

    @Test
    fun `Bildschirmgeste verschiebt den Kamerafokus in der Ebene`() {
        val status = BetrachtungsTransformationsStatus()

        status.verschiebeDurchBildschirmgeste(
            deltaX = 20f,
            deltaY = 10f,
            welteinheitenProPixel = 0.1f,
        )

        assertEquals(-2f, status.fokusX, 0.0001f)
        assertEquals(-1f, status.fokusZ, 0.0001f)
        assertEquals(0f, status.azimutGrad, 0.0001f)
        assertEquals(38f, status.neigungGrad, 0.0001f)
    }

    @Test
    fun `Status kann gesetzt und auf Startwert zurueckgesetzt werden`() {
        val start = BetrachtungsTransformation(
            zoom = 1.5f,
            azimutGrad = 725f,
            neigungGrad = 45f,
            fokusX = 2f,
            fokusZ = -1f,
        )
        val status = BetrachtungsTransformationsStatus(start)

        assertEquals(5f, status.azimutGrad, 0.0001f)
        status.zoome(2f)
        status.setzeFokus(8f, 9f)
        status.zuruecksetzen()

        assertEquals(start.copy(azimutGrad = 5f), status.transformation)
    }

    @Test
    fun `ungueltige Zoomfaktoren werden abgelehnt`() {
        val status = BetrachtungsTransformationsStatus()

        assertThrows(IllegalArgumentException::class.java) {
            status.zoome(0f)
        }
    }
}
