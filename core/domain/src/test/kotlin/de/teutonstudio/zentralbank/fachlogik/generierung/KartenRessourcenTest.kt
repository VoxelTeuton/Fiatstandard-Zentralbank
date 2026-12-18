package de.teutonstudio.zentralbank.fachlogik.generierung

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.VorkommensArt
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.DreieckHaelfte
import de.teutonstudio.zentralbank.fachlogik.modell.GelaendeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.benachbarteEcken
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.enthaelt
import de.teutonstudio.zentralbank.fachlogik.modell.felder
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

class KartenRessourcenTest {
    @Test
    fun alleKartenSindSpielbarUndEnthaltenJedeProduktionsgrundlage() {
        KartenRessourcen.vorlagenDateien.forEach { datei ->
            val vorlage = KartenRessourcen.vorlage(datei)
            assertEquals(Json.decodeFromString<KartenVorlage>(KartenRessourcen.text(datei)), vorlage)
            val qualitaet = KartenQualitaetsPruefung.pruefe(vorlage)
            assertTrue("$datei: ${qualitaet.hinweise}", qualitaet.spielbar)
            assertTrue(
                "$datei besitzt nicht alle Vorkommen",
                VorkommensArt.entries.all { art -> vorlage.vorkommen.any { it.art == art } },
            )
            val wasser = vorlage.alsSpielkarte().gewaesser
            for (ort in vorlage.vorkommen.filter { it.art == VorkommensArt.WASSEROEL }.map { it.position }) {
                assertTrue("$datei: Bohrplatz $ort braucht eine Zufahrt im offenen Meer",
                    !wasser.istBinnenmeer(ort) && ort.kanten().any { kante ->
                        angrenzendeFelder(kante).all { vorlage.hexagon.enthaelt(it) && it !in vorlage.landNachPosition }
                    })
            }
            assertTrue("$datei: Lehm muss auch im Tiefland vorkommen", vorlage.vorkommen.any {
                it.art == VorkommensArt.LEHM && vorlage.landNachPosition[it.position] == GelaendeTyp.EBENE
            })
        }
    }

    @Test
    fun jedeLandflaecheTeiltZweiEckenMitEinemAnderenLanddreieck() {
        KartenRessourcen.vorlagenDateien.forEach { datei ->
            val land = KartenRessourcen.vorlage(datei).landNachPosition.keys
            val einzeldreiecke = landOhneKantennachbarn(land)
            assertTrue("$datei: Landdreiecke ohne gemeinsame Landkante: $einzeldreiecke", einzeldreiecke.isEmpty())
        }
    }

    @Test
    fun einzelnesFeldUndZweiGetrennteFelderHabenKeinenKantennachbarn() {
        val erstes = feld(0, 0)
        val zweites = feld(0, 3)
        assertEquals(setOf(erstes), landOhneKantennachbarn(setOf(erstes)))
        assertEquals(setOf(erstes, zweites), landOhneKantennachbarn(setOf(erstes, zweites)))
    }

    @Test
    fun eineGemeinsameEckeReichtFuerZweiLanddreieckeNichtAus() {
        val land = setOf(feld(0, 0), feld(0, 1))
        assertEquals(land, landOhneKantennachbarn(land))
    }

    @Test
    fun zweiGemeinsameEckenZaehlenAlsKanteAuchNebenEinemEinzeldreieck() {
        val erstes = feld(0, 0)
        val zweites = feld(0, 0, oben = true)
        val nurEckkontakt = feld(0, -1)
        assertTrue(landOhneKantennachbarn(setOf(erstes, zweites)).isEmpty())
        assertEquals(setOf(nurEckkontakt), landOhneKantennachbarn(setOf(erstes, zweites, nurEckkontakt)))
    }

    @Test
    fun jedeKuesteneckeDerStandardkartenHatEinenLandUndEinenWassersektor() {
        KartenRessourcen.vorlagenDateien.forEach { datei ->
            val karte = KartenRessourcen.vorlage(datei).alsSpielkarte()
            val land = karte.landNachPosition.keys
            val fehler = land.flatMap { it.ecken() }.toSet().filter { ecke ->
                val hatWasser = angrenzendeFelder(ecke).any { it !in land }
                hatWasser && (!istEindeutigeEcke(ecke, land) || !KartenAuswertung.istHafenstandort(karte, ecke))
            }
            assertTrue("$datei: mehrdeutige Küstenecken: $fehler", fehler.isEmpty())
        }
    }

    @Test
    fun eckenpruefungErkenntEinzelspitzenUndGetrennteLandsektoren() {
        val ecke = KartenEcke(0, 0)
        val ring = listOf(
            feld(0, 0), feld(0, -1, true), feld(0, -1),
            feld(-1, -1, true), feld(-1, 0), feld(-1, 0, true),
        )
        fun gueltig(vararg land: Int) = istEindeutigeEcke(ecke, land.map { ring[it] }.toSet())
        assertTrue(gueltig())
        assertTrue(gueltig(0, 1, 2, 3, 4, 5))
        assertTrue(gueltig(0, 5))
        assertTrue(gueltig(0, 1, 2))
        assertTrue(gueltig(0, 1, 2, 3))
        assertFalse(gueltig(0))
        assertFalse(gueltig(0, 1, 2, 3, 4))
        assertFalse(gueltig(0, 2))
        assertFalse(gueltig(0, 1, 2, 4))
    }

    @Test
    fun katalogEnthaeltVierFamilienMitJeFuenfGeordnetenAufloesungen() {
        assertEquals(listOf("globus", "amerika", "eurasien-afrika", "westeros"), KartenKatalog.familien.map { it.id })
        assertEquals(20, KartenRessourcen.vorlagenDateien.distinct().size)
        assertTrue(KartenKatalog.historischeDateien.none { it in KartenRessourcen.vorlagenDateien })
        KartenKatalog.familien.forEach { familie ->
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
    fun globusReichtVomNordpolBisZuDenSuedlichenKontinenten() {
        KartenKatalog.familien.first().aufloesungen.forEach { stufe ->
            val karte = KartenRessourcen.vorlage(stufe.dateiname)
            val radius = karte.hexagon.radius
            assertTrue(angrenzendeFelder(karte.hexagon.zentrum).none { it in karte.landNachPosition })
            assertTrue(karte.landfelder.all { feld ->
                val (x, y) = mittelpunkt(feld.position)
                hypot(x, y) <= radius * sqrt(3.0) / 2 * .98
            })
            // Kontrollpunkte im angepassten Gradnetz, in Einheiten des ursprünglichen Radius.
            val massstab = globusMassstab(karte)
            fun ort(x: Double, y: Double) = naechstesFeld(karte, x * massstab, y * massstab)
            val alaska = ort(-.087, -.178)
            val sibirien = ort(.047, -.176)
            val amerika = komponente(karte, alaska)
            val eurasien = komponente(karte, sibirien)
            assertFalse("${karte.name}: Beringstraße geschlossen", sibirien in amerika)
            assertTrue("${karte.name}: Landweg bis Patagonien fehlt",
                ort(-.590, .383) in amerika && ort(-.931, .397) in amerika)
            assertTrue("${karte.name}: Landweg bis Südafrika fehlt",
                ort(.124, .497) in eurasien && ort(.379, .814) in eurasien)
            val australien = komponente(karte, ort(.604, -.552))
            assertFalse("${karte.name}: Australien mit Asien verbunden", sibirien in australien)

            // Kleine Inseln können beim Freihalten der Meerenge um ein Dreieck ausweichen.
            fun inselBei(x: Double, y: Double, festland: Set<KartenFeld>) = karte.landfelder.any { feld ->
                val (fx, fy) = mittelpunkt(feld.position)
                feld.position !in festland && hypot(fx - x * massstab, fy - y * massstab) <= 1.0
            }
            assertTrue("${karte.name}: Feuerland fehlt oder ist mit dem Festland verbunden",
                inselBei(-.994, .413, amerika))
            assertTrue("${karte.name}: Neuseeland fehlt",
                inselBei(.162, -.910, australien) && inselBei(.208, -.950, australien))
            assertFalse(ort(0.0, -1.15) in karte.landNachPosition)
        }
    }

    @Test
    fun regionalkartenErhaltenLandengenUndBekannteRohstoffregionen() {
        for (familie in KartenKatalog.familien.filter { it.id == "amerika" || it.id == "eurasien-afrika" }) {
            val amerika = familie.id == "amerika"
            val mitteX = if (amerika) -90.7 else 83.1
            val mitteY = if (amerika) 33.0 else 34.9
            val faktor = if (amerika) .94 else .82
            val orte = if (amerika) listOf(-100.0 to 40.0, -52.0 to -8.0, -69.0 to -48.0)
                else listOf(-3.7 to 40.4, 2.4 to 48.9, 14.0 to 20.0, 24.0 to -30.0, 107.0 to 37.0)
            val regionen = if (amerika) listOf(
                Triple(-50.2, -6.1, VorkommensArt.EISENERZ), Triple(-105.8, 44.5, VorkommensArt.KOHLE),
                Triple(-102.8, 31.7, VorkommensArt.ROHOEL), Triple(-90.7, 34.0, VorkommensArt.LEHM),
            ) else listOf(
                Triple(-8.9, 8.6, VorkommensArt.EISENERZ), Triple(111.2, 37.8, VorkommensArt.KOHLE),
                Triple(49.3, 25.2, VorkommensArt.ROHOEL), Triple(81.7, 26.3, VorkommensArt.LEHM),
            )
            for (stufe in familie.aufloesungen) {
                val karte = KartenRessourcen.vorlage(stufe.dateiname)
                val skalierung = karte.hexagon.radius / if (amerika) 114.0 else 118.0
                fun projekt(lon: Double, lat: Double) =
                    (lon - mitteX) * faktor * skalierung to (mitteY - lat) * skalierung
                val land = orte.map { (lon, lat) ->
                    val (x, y) = projekt(lon, lat)
                    naechstesFeld(karte, x, y)
                }
                assertTrue("${karte.name}: Festland unterbrochen", komponente(karte, land.first()).containsAll(land))
                for ((lon, lat, art) in regionen) {
                    val (x, y) = projekt(lon, lat)
                    assertTrue("${karte.name}: $art fehlt bei $lon/$lat", karte.vorkommen.any { vorkommen ->
                        val (fx, fy) = mittelpunkt(vorkommen.position)
                        vorkommen.art == art && hypot(fx - x, fy - y) <= 1.4
                    })
                }
            }
        }
    }

    @Test
    fun pyrenaeenVerbindenIberienUndGibraltarOeffnetDasGanzeMittelmeer() {
        val dateien = (KartenRessourcen.vorlagenDateien + KartenKatalog.historischeDateien)
            .filter { it.startsWith("globus-") || it.startsWith("eurasien-afrika-") || it.startsWith("europa-") }
        assertEquals(15, dateien.size)
        for (datei in dateien) {
            val karte = KartenRessourcen.vorlage(datei)
            val radius = karte.hexagon.radius
            fun ort(lon: Double, lat: Double): KartenFeld = when {
                datei.startsWith("europa-") -> eurasienFeld(karte, lon, lat)
                datei.startsWith("globus-") -> {
                    // Das Mittelmeer behält die nördliche Lambert-Projektion.
                    val r = globusMassstab(karte) * sqrt(3.0) / 2 * .98 *
                        sqrt((1 - sin(Math.toRadians(lat))) / (1 + sin(Math.toRadians(60.0))))
                    naechstesFeld(karte, r * sin(Math.toRadians(lon)), r * cos(Math.toRadians(lon)))
                }
                else -> naechstesFeld(karte, (lon - 83.1) * .82 * radius / 118, (34.9 - lat) * radius / 118)
            }
            val paris = ort(2.4, 48.9)
            val madrid = ort(-3.7, 40.4)
            // Nur lokale Wege zählen. Ein Umweg über Nordafrika würde die Prüfung verfälschen.
            val land = karte.landNachPosition.keys
            fun verbunden(start: KartenFeld, ziel: KartenFeld, ueberLand: Boolean): Boolean {
                val (x, y) = mittelpunkt(start)
                val (u, v) = mittelpunkt(ziel)
                val offen = ArrayDeque<KartenFeld>().apply { add(start) }
                val besucht = mutableSetOf<KartenFeld>()
                while (offen.isNotEmpty()) {
                    val feld = offen.removeFirst()
                    if (!besucht.add(feld) || !karte.hexagon.enthaelt(feld) || (feld in land) != ueberLand) continue
                    if (feld == ziel) return true
                    val (fx, fy) = mittelpunkt(feld)
                    if (fx !in minOf(x, u)-1..maxOf(x, u)+1 || fy !in minOf(y, v)-1..maxOf(y, v)+1) continue
                    feld.kanten().forEach { offen.addAll(angrenzendeFelder(it)) }
                }
                return false
            }
            assertTrue("$datei: Landweg über die Pyrenäen fehlt", verbunden(madrid, paris, true))
            val gibraltar = ort(-5.5, 35.9)
            assertTrue("$datei: Straße von Gibraltar gesperrt",
                verbunden(ort(-15.0, 36.0), gibraltar, false) && verbunden(gibraltar, ort(3.0, 38.0), false))
            val spielkarte = karte.alsSpielkarte()
            val wasser = spielkarte.gewaesser
            for ((lon, lat) in listOf(-5.5 to 35.9, 3.0 to 38.0, 11.5 to 36.6, 18.0 to 35.0, 31.0 to 33.0)) {
                val feld = ort(lon, lat)
                assertTrue("$datei: Mittelmeer bei $lon/$lat abgeschnitten",
                    feld !in karte.landNachPosition && !wasser.istBinnenmeer(feld))
            }
            // Im gröberen historischen Raster kann die Querung ein Dreieck versetzt liegen.
            val querungen = if (datei.startsWith("europa-")) {
                gibraltar.ecken().flatMap { ecke -> benachbarteEcken(ecke).map { KartenKante.zwischen(ecke, it) } }
            } else gibraltar.kanten()
            assertTrue("$datei: Keine mögliche Eisenbahnbrücke bei Gibraltar", querungen.any { kante ->
                spielkarte.istSchienenkante(kante) && angrenzendeFelder(kante).none { it in land }
            })
        }
    }

    @Test
    fun eurasienEnthaeltIberienBalkanByzanzKaukasusUndRussischenFernenOstenMitNordenOben() {
        KartenKatalog.historischeDateien.filter { it.startsWith("europa-") }.forEach { datei ->
            val karte = KartenRessourcen.vorlage(datei)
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
        KartenKatalog.historischeDateien.filter { it.startsWith("europa-") }.forEachIndexed { i, datei ->
            val karte = KartenRessourcen.vorlage(datei)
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
        val buchtVorDorne = listOf(feld(9, -3), feld(12, -4), feld(14, -5, true), feld(17, -6, true), feld(20, -6))
        val westeros = KartenKatalog.familien.single { it.id == "westeros" }
        westeros.aufloesungen.forEachIndexed { i, stufe ->
            val karte = KartenRessourcen.vorlage(stufe.dateiname)
            assertEquals(13 + i * 4, karte.hexagon.radius)
            assertEquals("Westeros – ${stufe.titel}", karte.name)
            val festland = komponente(karte, norden[i])
            assertTrue("${karte.name}: Dorne abgetrennt", dorne[i] in festland)
            assertTrue(baereninsel[i] in karte.landNachPosition)
            assertFalse("${karte.name}: Bäreninsel verbunden", baereninsel[i] in festland)
            assertTrue(norden[i].zeile < dorne[i].zeile)
            val wasser = karte.alsSpielkarte().gewaesser
            val bucht = buchtVorDorne[i]
            assertTrue("${karte.name}: Bucht vor Dorne abgeschnitten",
                bucht !in karte.landNachPosition && !wasser.istBinnenmeer(bucht))
            val bohrstellen = karte.vorkommen.filter { it.art == VorkommensArt.WASSEROEL }
            assertEquals(5, bohrstellen.size)
            assertTrue(bohrstellen.all { it.position !in karte.landNachPosition && !wasser.istBinnenmeer(it.position) })
        }
    }

    private fun feld(zeile: Int, spalte: Int, oben: Boolean = false) =
        KartenFeld(zeile, spalte, if (oben) DreieckHaelfte.OBEN else DreieckHaelfte.UNTEN)

    private fun landOhneKantennachbarn(land: Set<KartenFeld>): Set<KartenFeld> {
        val landNachEcke = land.flatMap { feld -> feld.ecken().map { it to feld } }
            .groupBy({ it.first }, { it.second })
        return land.filterTo(mutableSetOf()) { feld ->
            val ecken = feld.ecken()
            val nachbarn = ecken.asSequence().flatMap { landNachEcke.getValue(it).asSequence() }
            nachbarn.none { nachbar -> nachbar != feld && nachbar.ecken().count { it in ecken } == 2 }
        }
    }

    private fun istEindeutigeEcke(ecke: KartenEcke, land: Set<KartenFeld>): Boolean {
        val anzahlLand = angrenzendeFelder(ecke).count { it in land }
        return when (anzahlLand) {
            0, 6 -> true
            in 2..4 -> benachbarteEcken(ecke).count { ziel ->
                val kante = KartenKante.zwischen(ecke, ziel)
                angrenzendeFelder(kante).count { it in land } == 1
            } == 2
            else -> false
        }
    }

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

    // Nur der Globus erhält einen um 35 % vergrößerten, aufgerundeten Brettradius.
    private fun globusMassstab(karte: KartenVorlage) = (karte.hexagon.radius / 1.35).toInt()

    private fun eurasienFeld(karte: KartenVorlage, laenge: Double, breite: Double): KartenFeld {
        val skalierung = (217.0 / 2 * .7660444431 + 95.0 / 2 / sqrt(3.0)) / .9
        val x = (laenge - 82.5) * .7660444431 / skalierung * karte.hexagon.radius
        val y = (36.5 - breite) / skalierung * karte.hexagon.radius
        return naechstesFeld(karte, x, y)
    }

    private fun naechstesFeld(karte: KartenVorlage, x: Double, y: Double): KartenFeld =
        karte.hexagon.felder().minBy { feld ->
            val (fx, fy) = mittelpunkt(feld)
            (fx-x)*(fx-x) + (fy-y)*(fy-y)
        }

    private fun mittelpunkt(feld: KartenFeld): Pair<Double, Double> {
        val oben = feld.haelfte == DreieckHaelfte.OBEN
        val x = feld.zeile / 2.0 + feld.spalte + if (oben) 1.0 else .5
        val y = (feld.zeile + if (oben) 2.0 / 3 else 1.0 / 3) * sqrt(3.0) / 2
        return x to y
    }
}
