package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class GleisplanTest {
    private val mitte = KartenEcke(0, 0)
    private val hexagon = KartenHexagon(radius = 2)
    private val brett = berechneSpielbrettGeometrie(hexagon)
    private val aeste = listOf(
        KartenEcke(2, 0), KartenEcke(1, 2), KartenEcke(-1, 2),
        KartenEcke(-2, 0), KartenEcke(-1, -2), KartenEcke(1, -2),
    ).mapIndexed { i, ziel ->
        KantenObjektAuflage(KartenKante.zwischen(mitte, ziel),
            SpielObjektTyp("Gleis", if (i % 2 == 0) Color.Red else Color.Blue, SpielObjektForm.SCHIENE))
    }
    private fun ecke(form: SpielObjektForm) = EckObjektAuflage(mitte, SpielObjektTyp("Bauwerk", Color.Yellow, form))

    private fun Gleisstrecke.vonMitte(kante: KartenKante) =
        if (kante.anfang == mitte) punkte.first() else punkte.last().umgekehrt()

    private fun halle(ort: KartenEcke, form: SpielObjektForm = SpielObjektForm.BAHNHOF) =
        ecke(form).copy(position = ort)

    @Test fun auchSiebenWagenFahrenVorwaertsEinUndVerschwindenErstUnterDemDach() {
        val ziel = KartenEcke(2, 0)
        val stationen = listOf(halle(mitte), halle(ziel, SpielObjektForm.HAFEN))
        val plan = brett.gleisplan(aeste.take(1), stationen, emptyList())
        val linie = plan.zuglinien(Random(5)).single()
        assertEquals((3..7).toSet(), linie.fahrten.map { it.fahrzeuge.lastIndex }.toSet())
        for (zug in linie.fahrten) {
            assertEquals(SpielbrettModellAsset.DAMPFLOK, zug.fahrzeuge.first())
            val start = zug.spur.punkte.first().ort
            val ende = zug.spur.punkte.last().ort
            assertEquals(setOf(brett.punkt(mitte), brett.punkt(ziel)), setOf(start, ende))
            var versatz = 0f
            for ((i, modell) in zug.fahrzeuge.withIndex()) {
                if (i > 0) versatz += (zug.fahrzeuge[i-1].breite + modell.breite) / 2
                val abfahrt = versatz / zug.tempo
                val ankunft = (versatz + zug.spur.laenge) / zug.tempo
                assertNull(zug.position(i, abfahrt - .01f))
                assertNull(zug.position(i, ankunft + .01f))
                // Am letzten sichtbaren Punkt liegen selbst die äußersten Ecken hinter der Blende.
                val radius = hypot(modell.breite, modell.tiefe) / 2
                assertTrue(radius + .01f < HALLENKERN * cos(Math.PI / 16))
                assertTrue(modell.hoehe < .223f)
                var vorher = 0f
                for (j in 0..100) {
                    val zeit = abfahrt + .001f + (ankunft - abfahrt - .002f) * j / 100
                    val (ort, v) = requireNotNull(zug.position(i, zeit))
                    val weg = hypot(ort.x - start.x, ort.z - start.z)
                    assertTrue(weg > vorher)
                    assertTrue(v.x * (ende.x - start.x) > 0f)
                    vorher = weg
                }
                assertEquals(zug.spur.laenge, vorher, .002f)
            }
        }
    }

    @Test fun loklichtFolgtDerLaterneBeimVerlassenUndErreichenDerHalle() {
        val plan = brett.gleisplan(aeste.take(1), listOf(halle(mitte), halle(KartenEcke(2, 0))), emptyList())
        for (zug in plan.zuglinien(Random(5)).single().fahrten) {
            val ausfahrt = (HALLENKERN - LOKLICHT_FRONT) / zug.tempo
            val einfahrt = (zug.spur.laenge - HALLENKERN - LOKLICHT_FRONT) / zug.tempo
            assertFalse(zug.frontlichtImFreien(ausfahrt - .01f))
            assertTrue(zug.frontlichtImFreien(ausfahrt + .01f))
            assertTrue(zug.frontlichtImFreien(einfahrt - .01f))
            assertFalse(zug.frontlichtImFreien(einfahrt + .01f))
        }
    }

    @Test fun alleZuegeFahrenUnabhaengigVonStreckeUndWagenzahlGleichSchnell() {
        val west = KartenEcke(-2, 0)
        val ost = KartenEcke(4, 0)
        val gleise = listOf(aeste[3], aeste[0],
            aeste[0].copy(position = KartenKante.zwischen(KartenEcke(2, 0), ost)))
        val plan = brett.gleisplan(gleise, listOf(halle(west), halle(mitte), halle(ost)), emptyList())
        val linien = plan.zuglinien(Random(9))
        assertEquals(setOf(2, 3), linien.map { it.route.size }.toSet())
        for (zug in linien.flatMap { it.fahrten }) {
            val delta = requireNotNull(zug.position(0, 2f)).ort - requireNotNull(zug.position(0, 1f)).ort
            assertEquals(.735f, hypot(delta.x, delta.z), .0001f)
        }
    }

    @Test fun zuglinienTeilenNurHallenUndMeidenOffeneOderZerstoerteGleise() {
        val bahnhoefe = listOf(halle(mitte), halle(KartenEcke(2, 0)), halle(KartenEcke(-2, 0)))
        val plan = brett.gleisplan(aeste, bahnhoefe, emptyList())
        val linien = plan.zuglinien(Random(13))
        assertEquals(2, linien.size)
        assertNotEquals(linien.first().fahrten.first().fahrzeuge.size, linien.last().fahrten.first().fahrzeuge.size)
        assertTrue(linien.all { it.route.size == 2 && mitte in it.route })
        val kaputt = aeste.map { it.copy(typ = it.typ.copy(zustand = ObjektDarstellungsZustand.ZERSTOERT)) }
        assertTrue(brett.gleisplan(kaputt, bahnhoefe, emptyList()).zuglinien().isEmpty())
        assertTrue(brett.gleisplan(aeste, listOf(halle(mitte)), emptyList()).zuglinien().isEmpty())
        val weiche = brett.gleisplan(aeste, bahnhoefe.drop(1) + halle(KartenEcke(1, 2)), emptyList())
        assertTrue((0..30).map { weiche.zuglinien(Random(it)).single().route.toSet() }.distinct().size > 1)
    }

    @Test fun rundkursVerlaesstDieHalleUndErreichtSieAmAnderenTor() {
        val quer = aeste.first().copy(position = KartenKante.zwischen(KartenEcke(2, 0), KartenEcke(1, 2)))
        val plan = brett.gleisplan(aeste.take(2) + quer, listOf(halle(mitte)), emptyList())
        val linie = plan.zuglinien().single()
        assertEquals(listOf(mitte, mitte), listOf(linie.route.first(), linie.route.last()))
        assertEquals(4, linie.route.size)
        val spur = linie.fahrten.first().spur
        assertEquals(brett.punkt(mitte), spur.punkte.first().ort)
        assertEquals(brett.punkt(mitte), spur.punkte.last().ort)
        assertTrue(spur.punkte.zipWithNext().all { (a, b) -> a.ort != b.ort })
    }

    @Test fun alleZulaessigenAnschlusskombinationenFuehrenDurchDiePassendenTore() {
        for (typ in EckGebaeudeTyp.entries) {
            val station = ecke(SpielObjektForm.valueOf(typ.name))
            for (maske in 0 until 64) {
                val schienen = aeste.filterIndexed { i, _ -> maske and (1 shl i) != 0 }
                if (schienen.size > typ.maximaleSchienenrichtungen) continue
                val plan = brett.gleisplan(schienen, listOf(station), emptyList())
                val bauwerk = plan.stationen.getValue(mitte)
                assertEquals(schienen.map { it.position }.toSet(), bauwerk.anschluesse.keys)
                assertEquals(plan.strecken.keys, bauwerk.anschluesse.keys)
                assertEquals(plan, brett.gleisplan(schienen.reversed(), listOf(station), emptyList()))
                val halle = bauwerk.halle
                assertEquals(bauwerk.hafen || schienen.isNotEmpty(), halle != null)
                if (halle != null) {
                    val reihe = if (bauwerk.hafen) "SPEICHER_" else "HALLE_"
                    val modellMaske = halle.modell.name.removePrefix(reihe).toInt()
                    val drehung = (halle.drehung / 60f).toInt()
                    // Die Testkanten laufen im Uhrzeigersinn, die GLBs gegen den Uhrzeigersinn.
                    for (i in aeste.indices) {
                        val bit = (-i - drehung).mod(6)
                        assertEquals(aeste[i] in schienen, modellMaske and (1 shl bit) != 0)
                    }
                }
                for ((kante, anschluss) in bauwerk.anschluesse) {
                    val strecke = plan.strecken.getValue(kante)
                    requireNotNull(halle)
                    val ende = strecke.vonMitte(kante).ort - bauwerk.mitte
                    assertTrue(hypot(ende.x, ende.z) < 0.30f)
                    // Die Mittellinie muss das Tor wirklich zwischen zwei Punkten durchqueren.
                    fun laengs(p: Gleispunkt): Float {
                        val d = p.ort - anschluss.ort
                        return d.x * anschluss.tangente.x + d.z * anschluss.tangente.z
                    }
                    fun quer(p: Gleispunkt): Float {
                        val d = p.ort - anschluss.ort
                        return d.x * anschluss.tangente.z - d.z * anschluss.tangente.x
                    }
                    assertTrue(strecke.punkte.zipWithNext().any { (a, b) ->
                        laengs(a) * laengs(b) < 0f && kotlin.math.abs(quer(a)) < 0.00001f &&
                            kotlin.math.abs(quer(b)) < 0.00001f
                    })
                    val abstand = anschluss.ort - bauwerk.mitte
                    assertEquals(halle.torAbstand, hypot(abstand.x, abstand.z), 0.00001f)
                    val ziel = if (kante.anfang == mitte) kante.ende else kante.anfang
                    assertEquals((brett.punkt(ziel)!! - bauwerk.mitte).einheit(), anschluss.tangente)
                }
                assertEquals(schienen.isEmpty(), plan.meshes().isEmpty())
            }
        }
    }

    @Test fun zweiFreieGleiseTeilenPositionUndTangenteUnabhaengigVonFarbeUndLaufrichtung() {
        for (i in aeste.indices) for (j in i + 1..aeste.lastIndex) {
            val a = aeste[i].position
            val b = aeste[j].position
            val plan = brett.gleisplan(listOf(aeste[i], aeste[j]), emptyList(), emptyList())
            val erster = plan.strecken.getValue(a)
            val zweiter = plan.strecken.getValue(b)
            val naht = erster.vonMitte(a)
            assertEquals(naht.ort, zweiter.vonMitte(b).ort)
            assertEquals(-naht.tangente.x, zweiter.vonMitte(b).tangente.x, 0.00001f)
            assertEquals(-naht.tangente.z, zweiter.vonMitte(b).tangente.z, 0.00001f)
            if (j - i == 3) {
                assertEquals(2, erster.punkte.size)
                assertEquals(brett.punkt(mitte), naht.ort)
            } else {
                assertTrue(erster.punkte.size > 2)
                assertNotEquals(brett.punkt(mitte), naht.ort)
            }
            for (strecke in plan.strecken.values) {
                val schwellen = strecke.schwellen()
                schwellen.zipWithNext { x, y ->
                    val d = x.ort - y.ort
                    assertTrue(hypot(d.x, d.z) in 0.17f..0.21f)
                }
            }
            pruefeFlaechen(plan)
        }
    }

    @Test fun brueckenFolgenAllenGleisachsenUndHaltenDieDurchfahrtFrei() {
        for ((i, gleis) in aeste.withIndex()) {
            val wasser = angrenzendeFelder(gleis.position)
            val land = hexagon.felder().filterNot { it in wasser }.map {
                DreieckAuflage(it.zu3DPosition(), DreieckTyp("Land", Color.Green))
            }
            val plan = brett.gleisplan(listOf(gleis, aeste[(i + 2) % 6]), emptyList(), land)
            val mitte = requireNotNull(plan.strecken.getValue(gleis.position).brueckenmitte)
            val a = requireNotNull(brett.punkt(gleis.position.anfang))
            val b = requireNotNull(brett.punkt(gleis.position.ende))
            assertEquals((a + b) * .5f, mitte.ort)
            assertEquals((b - a).einheit(), mitte.tangente)
            assertEquals(1, plan.strecken.values.count { it.brueckenmitte != null })
            val meshes = plan.meshes()
            assertTrue(meshes.getValue(brueckenStahl).ecken.any { it.position.y > GLEIS_OBERKANTE + .25f })
            val schiff = SpielbrettModellAsset.FRACHTSCHIFF
            val freiraum = schiff.tiefe * FRACHTER_LAENGE / schiff.breite / 2f
            for (p in meshes.getValue(bahnsteigBeton).ecken.map { it.position }) {
                val d = BrettPunkt(p.x, p.z) - mitte.ort
                assertTrue(kotlin.math.abs(d.x * mitte.tangente.z - d.z * mitte.tangente.x) > freiraum)
            }
            pruefeFlaechen(plan)
            val hafen = brett.gleisplan(listOf(gleis), listOf(ecke(SpielObjektForm.HAFEN)), land)
            val station = hafen.stationen.getValue(this.mitte)
            assertEquals(2, station.kais.size)
            assertTrue(station.kais.all { it.anBruecke && !it.kran })
            assertTrue(gleis.position in station.anschluesse)
            pruefeFlaechen(hafen)
        }
    }

    @Test fun hafenStegeZeigenZumWasserUndNurSchienenErzeugenTore() {
        val station = ecke(SpielObjektForm.GROSSHAFEN)
        val marker = ecke(SpielObjektForm.MARKIERUNG)
        for ((i, achse) in aeste.withIndex()) {
            val schiff = achse.copy(typ = SpielObjektTyp("Fähre", Color.Cyan, SpielObjektForm.FRACHTSCHIFF))
            val gleis = aeste[(i + 3) % 6]
            val wasser = angrenzendeFelder(achse.position)
            val land = (angrenzendeFelder(mitte) - wasser.toSet()).map {
                DreieckAuflage(it.zu3DPosition(), DreieckTyp("Land", Color.Green))
            }
            val plan = brett.gleisplan(listOf(gleis, schiff, aeste[(i + 2) % 6].copy(typ = marker.typ)),
                listOf(station, marker), land)
            val hafen = plan.stationen.getValue(mitte)
            assertEquals(setOf(gleis.position), hafen.anschluesse.keys)
            assertEquals(2, hafen.kais.size)
            assertEquals(setOf(false, true), hafen.kais.map { it.rechts }.toSet())
            val richtung = requireNotNull(brett.punkt(
                if (achse.position.anfang == mitte) achse.position.ende else achse.position.anfang
            )).einheit()
            for (kai in hafen.kais) {
                assertEquals(achse.position, kai.kante)
                assertTrue(kai.kran)
                val winkel = Math.toRadians(kai.drehung.toDouble())
                assertEquals(richtung.x, cos(winkel).toFloat(), 0.00001f)
                assertEquals(richtung.z, -sin(winkel).toFloat(), 0.00001f)
            }
            pruefeFlaechen(plan)
        }
    }

    @Test fun kranFolgtDerBenutztenWasserkanteUndHaeltLandzufahrtenFrei() {
        val land = brett.dreiecke.filter { it.mittelpunkt.z < 0f }.map {
            DreieckAuflage(it.position, DreieckTyp("Land", Color.Green))
        }
        for (kante in aeste.slice(1..2)) {
            val schiff = kante.copy(typ = SpielObjektTyp("Schiff", Color.Blue, SpielObjektForm.FRACHTSCHIFF))
            val plan = brett.gleisplan(aeste.takeLast(2) + schiff, listOf(ecke(SpielObjektForm.HAFEN)), land)
            val hafen = plan.stationen.getValue(mitte)
            assertEquals(3, hafen.kais.size)
            assertEquals(kante.position, hafen.kais.single { it.kran }.kante)
            assertTrue(hafen.anschluesse.values.all { it.ort.z < hafen.mitte.z })
        }
    }

    @Test fun jedeKuestenformErhaeltGenauDiePassendenKaisUndTore() {
        // Je zwei aufeinanderfolgende Kanten begrenzen ein Dreieck.
        val umgebung = aeste.indices.map { i ->
            angrenzendeFelder(aeste[i].position).single {
                it in angrenzendeFelder(aeste[(i + 1) % 6].position)
            }.zu3DPosition()
        }
        val typ = DreieckTyp("Land", Color.Green)
        for (art in listOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN)) {
            val station = ecke(SpielObjektForm.valueOf(art.name))
            for (w in 0..63) {
                val wasser = umgebung.filterIndexed { i, _ -> w and (1 shl i) != 0 }
                val land = (umgebung - wasser).map { DreieckAuflage(it, typ) }
                val auflagen = land + wasser.map { DreieckAuflage(it, typ, AuflagenEbene.SPEZIAL) }
                val gueltig = wasser.size in 2..4 && umgebung.indices.all { i ->
                    fun istWasser(j: Int) = umgebung[j.mod(6)] in wasser
                    istWasser(i) == istWasser(i - 1) || istWasser(i) == istWasser(i + 1)
                }
                if (!gueltig) {
                    val plan = brett.gleisplan(emptyList(), listOf(station), auflagen)
                    assertTrue("Kais an ungültiger Küste $w", plan.stationen.getValue(mitte).kais.isEmpty())
                    continue
                }
                for (g in 0..63) {
                    if (g.countOneBits() > art.maximaleSchienenrichtungen) continue
                    val gleise = aeste.filterIndexed { i, _ -> g and (1 shl i) != 0 }
                    if (gleise.any { gleis -> angrenzendeFelder(gleis.position).any { it.zu3DPosition() in wasser } }) continue
                    val plan = brett.gleisplan(gleise, listOf(station), auflagen)
                    val hafen = plan.stationen.getValue(mitte)
                    val halle = requireNotNull(hafen.halle)
                    assertEquals(art == EckGebaeudeTyp.GROSSHAFEN, halle.aufsatz == SpielbrettModellAsset.HAFEN_FEUER)
                    assertEquals(wasser.size, hafen.kais.size)
                    val fahrspuren = aeste.map { it.position }.filter { k ->
                        angrenzendeFelder(k).all { it.zu3DPosition() in wasser }
                    }.toSet()
                    assertEquals(fahrspuren, hafen.kais.map { it.kante }.toSet())
                    val belegt = hafen.kais.map {
                        val punkt = hafen.mitte + it.richtung * it.kranPosition + it.versatz
                        requireNotNull(brett.treffer(punkt)).position
                    }
                    assertEquals(wasser.toSet(), belegt.toSet())
                    val kraene = hafen.kais.filter { it.kran }
                    assertEquals(art.frachterLiegeplaetze, kraene.size)
                    assertEquals(minOf(kraene.size, fahrspuren.size), kraene.distinctBy { it.kante }.size)
                    assertEquals(gleise.size, hafen.anschluesse.size)
                    assertEquals(plan, brett.gleisplan(gleise.reversed(), listOf(station), auflagen.reversed()))
                    if (gleise.size == 2) {
                        val (a, b) = gleise.map { plan.strecken.getValue(it.position).vonMitte(it.position) }
                        assertEquals(a.ort, b.ort)
                        assertEquals(-a.tangente.x, b.tangente.x, .00001f)
                        assertEquals(-a.tangente.z, b.tangente.z, .00001f)
                    }
                }
            }
        }
    }

    @Test fun benachbarteKaisSindAntippbarUndLassenDieGleiswahlFrei() {
        val station = ecke(SpielObjektForm.GROSSHAFEN)
        val wasser = angrenzendeFelder(aeste[2].position).map { it.zu3DPosition() }
        val land = brett.dreiecke.filter { it.position !in wasser }
            .map { DreieckAuflage(it.position, DreieckTyp("Land", Color.Green)) }
        val schiff = aeste[2].copy(typ = SpielObjektTyp("Frachter", Color.Blue, SpielObjektForm.FRACHTSCHIFF),
            routenStart = mitte)
        val modell = Spielbrett3DModell(hexagon, kantenObjekte = aeste.take(1) + schiff,
            eckObjekte = listOf(station), auflagen = land)
        val plan = brett.gleisplan(modell.kantenObjekte, modell.eckObjekte, land)
        val ziele = erstelleBauwerkHoverZiele(modell, brett, plan)
        fun treffer(x: Float, z: Float) = ziele.findeTreffer(x, 2f, z, 0f, -1f, 0f)
        for (kai in plan.stationen.getValue(mitte).kais) {
            val schiffsmitte = kai.richtung * kai.liegeabstand
            val steg = kai.richtung * kai.kranPosition + kai.versatz
            assertEquals(mitte, treffer(steg.x, steg.z)?.ecke)
            assertEquals(schiff.position, treffer(schiffsmitte.x, schiffsmitte.z)?.kante)
        }
        assertEquals(aeste[0].position, treffer(.72f, 0f)?.kante)
        assertNull(treffer(-.8f, 0f))
    }

    @Test fun nachDemBauUndAbbauFolgtDieTrefferpruefungDemSichtbarenGleis() {
        val modell = Spielbrett3DModell(hexagon, kantenObjekte = aeste.take(2))
        val frei = brett.gleisplan(modell.kantenObjekte, emptyList(), emptyList())
        val mitBahnhof = brett.gleisplan(modell.kantenObjekte, listOf(ecke(SpielObjektForm.BAHNHOF)), emptyList())
        val kante = aeste.first().position
        assertEquals(SpielbrettModellAsset.HALLE_03, mitBahnhof.stationen.getValue(mitte).halle?.modell)
        val innen = mitBahnhof.strecken.getValue(kante).vonMitte(kante).ort
        val aussen = frei.strecken.getValue(kante).vonMitte(kante).ort
        assertTrue(hypot(innen.x, innen.z) < hypot(aussen.x, aussen.z))
        val p = frei.strecken.getValue(kante).punkte[1].ort
        val ziele = erstelleBauwerkHoverZiele(modell, brett, frei)
        assertEquals(kante, ziele.findeTreffer(p.x, 2f, p.z, 0f, -1f, 0f)?.kante)
        assertNull(ziele.findeTreffer(0f, 2f, 0f, 0f, -1f, 0f))
        val einzeln = brett.gleisplan(aeste.take(1), emptyList(), emptyList())
        assertEquals(brett.punkt(mitte), einzeln.strecken.getValue(kante).punkte.first().ort)
        pruefeFlaechen(mitBahnhof)
    }

    @Test fun kopfgleisDurchfahrtUndGebogeneHalleHabenUnterschiedlicheGrundrisse() {
        val station = ecke(SpielObjektForm.BAHNHOF)
        for (zweite in 0..3) {
            val auswahl = listOf(aeste[0], aeste[zweite]).distinct()
            val plan = brett.gleisplan(auswahl, listOf(station), emptyList())
            val halle = requireNotNull(plan.stationen.getValue(mitte).halle)
            val erwartet = listOf(SpielbrettModellAsset.HALLE_01, SpielbrettModellAsset.HALLE_03,
                SpielbrettModellAsset.HALLE_05, SpielbrettModellAsset.HALLE_09)
            assertEquals(erwartet[zweite], halle.modell)
            val a = plan.strecken.getValue(aeste[0].position).punkte.first()
            if (zweite == 0) {
                assertTrue(a.ort.x < 0f)
            } else {
                val kante = aeste[zweite].position
                val b = plan.strecken.getValue(kante).vonMitte(kante)
                assertEquals(a.ort, b.ort)
                assertEquals(-a.tangente.x, b.tangente.x, 0.00001f)
                assertEquals(-a.tangente.z, b.tangente.z, 0.00001f)
            }
            pruefeFlaechen(plan)
        }
    }

    @Test fun ringUndSechsfacherKnotenBuendelnFlaechenJeMaterial() {
        val dreieck = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
        val ring = brett.gleisplan(dreieck.kanten().map { aeste[0].copy(position = it) }, emptyList(), emptyList())
        assertTrue(ring.strecken.values.all { it.punkte.size > 10 })
        assertEquals(3, ring.meshes().size)
        pruefeFlaechen(ring)
        val knoten = brett.gleisplan(aeste, listOf(ecke(SpielObjektForm.HAUPTBAHNHOF)), emptyList())
        assertEquals(6, knoten.stationen.getValue(mitte).anschluesse.size)
        assertEquals(6, knoten.meshes().size)
        pruefeFlaechen(knoten)
    }

    private fun pruefeFlaechen(plan: Gleisplan) {
        for (mesh in plan.meshes().values) {
            for (i in mesh.indizes.indices step 3) {
                val ecke = mesh.ecken[mesh.indizes[i]]
                val a = ecke.position
                val b = mesh.ecken[mesh.indizes[i + 1]].position
                val c = mesh.ecken[mesh.indizes[i + 2]].position
                val nx = (b.y-a.y)*(c.z-a.z) - (b.z-a.z)*(c.y-a.y)
                val ny = (b.z-a.z)*(c.x-a.x) - (b.x-a.x)*(c.z-a.z)
                val nz = (b.x-a.x)*(c.y-a.y) - (b.y-a.y)*(c.x-a.x)
                val n = ecke.normale
                assertTrue("Entartete oder verkehrte Fläche bei $a", nx*n.x + ny*n.y + nz*n.z > 0.000001f)
            }
        }
    }
}
