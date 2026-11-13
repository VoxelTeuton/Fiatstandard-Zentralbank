package de.teutonstudio.zentralbank.schnittstelle

import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.compose.common.data.MutableExtraStore
import de.teutonstudio.zentralbank.datenbank.SpielZeitpunkt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import com.patrykandpatrick.vico.compose.cartesian.CartesianMeasuringContext

class DiagrammAktuelleRundeTest {
    @Test
    fun vollrundenAchseBeschriftetTausendRundenOhneTeilungDurchSpielerzahl() {
        val context = Proxy.newProxyInstance(
            CartesianMeasuringContext::class.java.classLoader,
            arrayOf(CartesianMeasuringContext::class.java),
        ) { _, methode, _ -> error("Unerwarteter Kontextzugriff: ${methode.name}") } as CartesianMeasuringContext
        for (runde in listOf(0, 7, 999, 2001)) {
            assertEquals(runde.toString(), vollrundenAchsenFormatter.format(context, runde.toDouble(), null).toString())
        }
    }

    @Test
    fun leereBilanzVerwendetEinenSymmetrischenYBereich() {
        val bereich = bilanzDiagrammYBereich(istLeer = true)
        val extraStore = MutableExtraStore()

        assertEquals(-1.0, bereich.getMinY(0.0, 0.0, extraStore), 0.0)
        assertEquals(1.0, bereich.getMaxY(0.0, 0.0, extraStore), 0.0)
    }

    @Test
    fun leereDiagrammeBehaltenEinenUnsichtbarenWertebereich() {
        val linienModell = leeresLinienDiagrammModell(maxX = 8)
        val saeulenModell = leeresSaeulenDiagrammModell(maxX = 5)

        val linie = linienModell.models.single() as LineCartesianLayerModel
        val saeule = saeulenModell.models.single() as ColumnCartesianLayerModel

        assertEquals(listOf(0.0, 8.0), linie.series.single().map { eintrag -> eintrag.x })
        assertEquals(listOf(0.0, 0.0), linie.series.single().map { eintrag -> eintrag.y })
        assertEquals(listOf(0.0, 5.0), saeule.series.single().map { eintrag -> eintrag.x })
        assertEquals(listOf(0.0, 0.0), saeule.series.single().map { eintrag -> eintrag.y })
        assertEquals(0f, leererDiagrammEintrag.farbe.alpha)
    }

    @Test
    fun leererRundenGraphSkaliertBisZurVorhandenenLetztenRunde() {
        val zeitpunkt = SpielZeitpunkt(
            runde = 3,
            aktiverSpielerIndex = 2,
            spielerAnzahl = 7,
        )

        assertEquals(4.0, rundenDiagrammMaxX(zeitpunkt, rundenAnzahl = 5), 0.0)
        assertEquals(1.0, rundenDiagrammMaxX(zeitpunkt, rundenAnzahl = 0), 0.0)
    }

    @Test
    fun rundenwerteOhneSubrundenEnthaltenNurVolleRunden() {
        assertEquals(
            listOf(0, 1, 2, 3, 4),
            rundenXWerteOhneSubrunden(anzahl = 5),
        )
    }

    @Test
    fun vollrundendatenWerdenNichtZuErfundenenSubrundenDupliziert() {
        val zeitpunkt = SpielZeitpunkt(
            runde = 3,
            aktiverSpielerIndex = 2,
            spielerAnzahl = 7,
        )

        val daten = erweitereDiagrammUmSubrunden(
            x = listOf(0, 1, 2, 3, 4),
            y = listOf(10, 20, 30, 40, 50),
            zeitpunkt = zeitpunkt,
        )

        assertEquals(listOf(0.0, 1.0, 2.0, 3.0, 4.0), daten.x)
        assertEquals(listOf<Number>(10, 20, 30, 40, 50), daten.y)
        assertEquals(3.0, daten.prognoseAbX, 0.0)
    }

    @Test
    fun vollrundenPrognoseBeginntOhneKuenstlicheSpielerpunkteAnDerAktuellenRunde() {
        val zeitpunkt = SpielZeitpunkt(
            runde = 3,
            aktiverSpielerIndex = 2,
            spielerAnzahl = 7,
        )
        val model = LineCartesianLayerModel.build {
            seriesMitGepunkteterAktuellerRunde(
                x = listOf(0, 1, 2, 3, 4),
                y = listOf(10, 20, 30, 40, 50),
                zeitpunkt = zeitpunkt,
            )
        }

        assertEquals(
            listOf(0.0, 1.0, 2.0),
            model.series[0].map { eintrag -> eintrag.x },
        )
        assertEquals(
            listOf(2.0, 3.0, 4.0),
            model.series[1].map { eintrag -> eintrag.x },
        )
    }

    @Test
    fun vollrundenFallbackBleibtUnabhaengigVonDerSpielerzahl() {
        listOf(3, 6, 7).forEach { spielerAnzahl ->
            val zeitpunkt = SpielZeitpunkt(
                runde = 3,
                aktiverSpielerIndex = 1,
                spielerAnzahl = spielerAnzahl,
            )

            val daten = erweitereDiagrammUmSubrunden(
                x = listOf(0, 1, 2, 3),
                y = listOf(10, 20, 30, 40),
                zeitpunkt = zeitpunkt,
            )

            assertTrue(
                "Alle X-Werte müssen für $spielerAnzahl Spieler ganzzahlig sein.",
                daten.x.all { wert -> wert % 1.0 == 0.0 },
            )
            assertEquals(
                3.0,
                daten.prognoseAbX,
                0.0,
            )

            val model = LineCartesianLayerModel.build {
                series(x = daten.x, y = daten.y)
            }
            assertEquals(1.0, model.getXDeltaGcd(), 0.0)
        }
    }

    @Test
    fun aktuelleRundeWirdAlsEigenesLetztesLiniensegmentAufgeteilt() {
        val model = LineCartesianLayerModel.build {
            seriesMitGepunkteterAktuellerRunde(
                x = listOf(0, 1, 2, 3),
                y = listOf(10, 20, 30, 40),
            )
        }

        assertEquals(
            listOf(0.0, 1.0, 2.0),
            model.series[0].map { eintrag -> eintrag.x },
        )
        assertEquals(
            listOf(2.0, 3.0),
            model.series[1].map { eintrag -> eintrag.x },
        )
        assertEquals(
            listOf(30.0, 40.0),
            model.series[1].map { eintrag -> eintrag.y },
        )
    }

    @Test
    fun projektionBleibtAbDerAktuellenRundeGepunktet() {
        val model = LineCartesianLayerModel.build {
            seriesMitGepunkteterAktuellerRunde(
                x = listOf(0, 1, 2, 3, 4, 5, 6),
                y = listOf(10, 20, 30, 40, 30, 20, 0),
                aktuelleRundeX = 3,
            )
        }

        assertEquals(listOf(0.0, 1.0, 2.0), model.series[0].map { it.x })
        assertEquals(listOf(2.0, 3.0, 4.0, 5.0, 6.0), model.series[1].map { it.x })
        assertEquals(listOf(30.0, 40.0, 30.0, 20.0, 0.0), model.series[1].map { it.y })
    }
}
