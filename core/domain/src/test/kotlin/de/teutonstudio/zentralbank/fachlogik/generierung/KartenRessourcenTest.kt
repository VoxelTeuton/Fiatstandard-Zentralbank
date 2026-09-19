package de.teutonstudio.zentralbank.fachlogik.generierung

import de.teutonstudio.zentralbank.fachlogik.modell.VorkommensArt
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.DreieckHaelfte
import de.teutonstudio.zentralbank.fachlogik.modell.felder
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class KartenRessourcenTest {
    @Test
    fun alleKartenSindSpielbarUndEnthaltenJedeProduktionsgrundlage() {
        KartenRessourcen.vorlagenDateien.forEach { datei ->
            val vorlage = KartenRessourcen.vorlage(datei)
            val qualitaet = KartenQualitaetsPruefung.pruefe(vorlage)
            assertTrue("$datei: ${qualitaet.hinweise}", qualitaet.spielbar)
            assertTrue(
                "$datei besitzt nicht alle Vorkommen",
                VorkommensArt.entries.all { art -> vorlage.vorkommen.any { it.art == art } },
            )
        }
    }

    @Test
    fun katalogEnthaeltZweiFamilienMitJeFuenfGeordnetenAufloesungen() {
        assertEquals(11, KartenRessourcen.vorlagenDateien.distinct().size)
        KartenKatalog.familien.take(2).forEach { familie ->
            assertEquals(5, familie.aufloesungen.size)
            val karten = familie.aufloesungen.map { stufe ->
                val karte = KartenRessourcen.vorlage(stufe.dateiname)
                assertEquals(stufe.vorlagenId, karte.id)
                assertTrue(stufe.empfohleneSpieler.all { it in 3..7 })
                karte
            }
            assertTrue(karten.zipWithNext().all { (a, b) ->
                a.hexagon.radius < b.hexagon.radius && a.landfelder.size < b.landfelder.size
            })
        }
    }

    @Test
    fun eurasienEnthaeltIberienBalkanByzanzKaukasusUndRussischenFernenOstenMitNordenOben() {
        KartenKatalog.familien.first().aufloesungen.forEach { stufe ->
            val karte = KartenRessourcen.vorlage(stufe.dateiname)
            val orte = listOf(-3.7 to 40.4, -8.0 to 39.5, 21.0 to 43.0, 22.5 to 37.5,
                34.0 to 39.0, 44.0 to 43.0, 37.6 to 55.8, 100.0 to 62.0,
                132.0 to 44.0, 159.0 to 55.0, 185.0 to 66.0, 36.0 to 33.0, 10.0 to 34.0)
            orte.forEach { (laenge, breite) ->
                assertTrue("${karte.name}: Land fehlt bei $laenge/$breite",
                    eurasienFeld(karte, laenge, breite) in karte.landNachPosition)
            }
            val festland = komponente(karte, eurasienFeld(karte, -3.7, 40.4))
            assertTrue("${karte.name}: Festlandverbindung unterbrochen", orte.all { (x, y) ->
                eurasienFeld(karte, x, y) in festland
            })
            assertTrue(eurasienFeld(karte, 37.6, 55.8).zeile < eurasienFeld(karte, -3.7, 40.4).zeile)
            assertTrue(eurasienFeld(karte, 185.0, 66.0).spalte > eurasienFeld(karte, -3.7, 40.4).spalte)
            // Der Ausschnitt lässt um sämtliche Landflächen Raum: kein Abschneiden am Hexagonrand.
            assertTrue(karte.landfelder.all { feld -> kotlin.math.abs(feld.position.zeile) < karte.hexagon.radius - 1 })
        }
    }

    @Test
    fun britischeInselnBleibenInJederAufloesungVomFestlandUndVoneinanderGetrennt() {
        val irland = listOf(feld(-4, -11), feld(-5, -14), feld(-6, -17, true),
            feld(-7, -20, true), feld(-8, -23, true))
        val britannien = listOf(feld(-4, -10), feld(-5, -13), feld(-6, -16, true),
            feld(-7, -18), feld(-8, -21))
        KartenKatalog.familien.first().aufloesungen.forEachIndexed { i, stufe ->
            val karte = KartenRessourcen.vorlage(stufe.dateiname)
            val insel = komponente(karte, britannien[i])
            assertFalse("${karte.name}: Irische See fehlt", irland[i] in insel)
            assertFalse("${karte.name}: Ärmelkanal fehlt", eurasienFeld(karte, -3.7, 40.4) in insel)
        }
    }

    @Test
    fun westerosHatDurchgehendesFestlandUndGetrennteBaereninsel() {
        val norden = listOf(feld(-8, 4, true), feld(-10, 5, true), feld(-12, 7), feld(-14, 8), feld(-16, 10))
        val dorne = listOf(feld(10, -4), feld(13, -5, true), feld(17, -6), feld(20, -8, true), feld(23, -9, true))
        val baereninsel = listOf(feld(-5, 1), feld(-7, 1, true), feld(-8, 2), feld(-10, 2, true), feld(-12, 2, true))
        KartenKatalog.familien[1].aufloesungen.forEachIndexed { i, stufe ->
            val karte = KartenRessourcen.vorlage(stufe.dateiname)
            val festland = komponente(karte, norden[i])
            assertTrue("${karte.name}: Dorne abgetrennt", dorne[i] in festland)
            assertTrue(baereninsel[i] in karte.landNachPosition)
            assertFalse("${karte.name}: Bäreninsel verbunden", baereninsel[i] in festland)
            assertTrue(norden[i].zeile < dorne[i].zeile)
        }
    }

    private fun feld(zeile: Int, spalte: Int, oben: Boolean = false) =
        KartenFeld(zeile, spalte, if (oben) DreieckHaelfte.OBEN else DreieckHaelfte.UNTEN)

    private fun komponente(karte: KartenVorlage, start: KartenFeld): Set<KartenFeld> {
        assertTrue("Start fehlt: $start", start in karte.landNachPosition)
        val nachKante = karte.landfelder.flatMap { feld -> feld.position.kanten().map { it to feld.position } }
            .groupBy({ it.first }, { it.second })
        val besucht = mutableSetOf<KartenFeld>()
        val offen = ArrayDeque<KartenFeld>().apply { add(start) }
        while (offen.isNotEmpty()) {
            val feld = offen.removeFirst()
            if (besucht.add(feld)) feld.kanten().forEach { kante ->
                nachKante[kante].orEmpty().filterNot { it in besucht }.forEach { offen.add(it) }
            }
        }
        return besucht
    }

    private fun eurasienFeld(karte: KartenVorlage, laenge: Double, breite: Double): KartenFeld {
        val skalierung = (217.0 / 2 * .7660444431 + 95.0 / 2 / sqrt(3.0)) / .9
        val x = (laenge - 82.5) * .7660444431 / skalierung * karte.hexagon.radius
        val y = (36.5 - breite) / skalierung * karte.hexagon.radius
        return karte.hexagon.felder().minBy { feld ->
            val oben = feld.haelfte == DreieckHaelfte.OBEN
            val fx = feld.zeile / 2.0 + feld.spalte + if (oben) 1.0 else .5
            val fy = (feld.zeile + if (oben) 2.0 / 3 else 1.0 / 3) * sqrt(3.0) / 2
            (fx-x)*(fx-x) + (fy-y)*(fy-y)
        }
    }
}
