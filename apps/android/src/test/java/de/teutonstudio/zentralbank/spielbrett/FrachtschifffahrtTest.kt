package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.beobachtung.HandelswegZustand
import de.teutonstudio.zentralbank.fachlogik.beobachtung.WirtschaftsHandelsweg
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.katalogHandelsschiffe
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class FrachtschifffahrtTest {
    private val brett = berechneSpielbrettGeometrie(KartenHexagon(radius = 4))
    private val hafen = SpielObjektTyp("Hafen", Color.Blue, SpielObjektForm.HAFEN)
    private val frachter = SpielObjektTyp("Frachtschiff", Color.Blue, SpielObjektForm.FRACHTSCHIFF)
    private val a = KartenEcke(0, 0)
    private val b = KartenEcke(2, 0)
    private val c = KartenEcke(3, 2)

    private fun fahrt(vararg ecken: KartenEcke, blockiert: Boolean = false): Frachtschifffahrt {
        val route = ecken.toList().zipWithNext(KartenKante::zwischen)
        val start = ecken.first()
        val ziel = ecken.last()
        val wasser = route.flatMap { angrenzendeFelder(it) }.toSet()
        val land = ((angrenzendeFelder(start) + angrenzendeFelder(ziel)).distinct() - wasser).map {
            DreieckAuflage(it.zu3DPosition(), DreieckTyp("Land", Color.Green))
        }
        val typ = if (blockiert) frachter.copy(zustand = ObjektDarstellungsZustand.VERLASSEN) else frachter
        val objekt = KantenObjektAuflage(route.first(), typ, bewegungsRoute = route, routenStart = start)
        val haefen = listOf(EckObjektAuflage(start, hafen), EckObjektAuflage(ziel, hafen))
        val plan = brett.gleisplan(listOf(objekt), haefen, land)
        assertTrue(plan.stationen.values.all { it.kais.isNotEmpty() })
        return requireNotNull(objekt.frachtschifffahrt(brett, plan))
    }

    private fun pruefeHalt(fahrt: Frachtschifffahrt, ecke: KartenEcke, nachbar: KartenEcke, ankunftMillis: Float) {
        val mitte = requireNotNull(brett.punkt(ecke))
        val richtung = (requireNotNull(brett.punkt(nachbar)) - mitte).einheit()
        val kai = Hafenkai(KartenKante.zwischen(ecke, nachbar), richtung, rechts = true, kran = false,
            kurz = fahrt.abschnitte.size == 1)
        val ort = mitte + richtung * kai.liegeabstand
        val halt = fahrt.position(ankunftMillis)
        assertEquals(ort.x, halt.ort.x, .00001f)
        assertEquals(ort.z, halt.ort.z, .00001f)
        assertEquals(halt, fahrt.position(ankunftMillis + 1_100f))
        val winkel = Math.toRadians(halt.drehung.toDouble())
        assertEquals(0.0, richtung.x * cos(winkel) - richtung.z * sin(winkel), .00001)
    }

    private fun pruefeVorwaertsfahrt(fahrt: Frachtschifffahrt) {
        assertTrue(fahrt.pendelt)
        var vorher = fahrt.position(0f)
        for (i in 1..2000) {
            val jetzt = fahrt.position(fahrt.dauerMillis * (i / 2000f))
            val delta = jetzt.ort - vorher.ort
            val weg = hypot(delta.x, delta.z)
            val winkel = Math.toRadians(jetzt.drehung.toDouble())
            val kurswechsel = Math.toRadians((jetzt.drehung - vorher.drehung).toDouble())
            assertTrue("Kurssprung bei $i", cos(kurswechsel) > .99)
            if (weg > .00002f) {
                val vorwaerts = (cos(winkel) * delta.x - sin(winkel) * delta.z) / weg
                assertTrue("Bug zeigt bei $i gegen die Fahrt ($vorwaerts)", vorwaerts > .98)
            } else {
                assertTrue("Drehung im Stand bei $i", cos(kurswechsel) > .99999)
            }
            vorher = jetzt
        }
        assertEquals(fahrt.position(0f), fahrt.position(fahrt.dauerMillis.toFloat()))
        assertEquals(fahrt.hin.punkte.last().ort, fahrt.zurueck.punkte.first().ort)
        assertEquals(fahrt.zurueck.punkte.last().ort, fahrt.hin.punkte.first().ort)
        for ((an, ab) in listOf(fahrt.hin to fahrt.zurueck, fahrt.zurueck to fahrt.hin)) {
            val halt = ab.punkte.first()
            val davor = an.punkte[an.punkte.lastIndex - 1].ort
            val danach = ab.punkte[1].ort
            val gerade = (danach - davor).einheit()
            assertEquals(gerade.x, halt.tangente.x, .00001f)
            assertEquals(gerade.z, halt.tangente.z, .00001f)
            assertEquals(halt.ort.x, (davor.x + danach.x) / 2f, .00001f)
            assertEquals(halt.ort.z, (davor.z + danach.z) / 2f, .00001f)
        }
    }

    @Test fun gleicheMarschfahrtAufKurzenLangenUndUnterschiedlichGebogenenSpuren() {
        val geo = berechneSpielbrettGeometrie(KartenHexagon(radius = 6))
        val ecken = (-5..5).map { KartenEcke(it * 2, 0) }
        val lang = requireNotNull(seeweg(geo, geo.gleisplan(emptyList(), emptyList(), emptyList()),
            ecken.zipWithNext(KartenKante::zwischen), ecken.first()))
        assertTrue(lang.hinMillis > 12_000)
        val kurve = fahrt(a, b, c)
        assertNotEquals(kurve.hin.laenge, kurve.zurueck.laenge, .01f)
        for (fahrt in listOf(kurve, lang)) {
            for (versetzt in listOf(false, true)) {
                val start = if (versetzt) fahrt.hinMillis.toFloat() else 0f
                assertEquals(fahrt.position(start), fahrt.position(0f, versetzt))
                // 1,2 s Halt und 0,8 s Anfahrt. Auch in Kurven die gefahrene Strecke messen.
                var vorher = fahrt.position(2_000f, versetzt).ort
                var weg = 0f
                for (ms in 2_001..2_180) {
                    val ort = fahrt.position(ms.toFloat(), versetzt).ort
                    val delta = ort - vorher
                    weg += hypot(delta.x, delta.z)
                    vorher = ort
                }
                assertEquals(.25f, weg, .0005f)
            }
        }
    }

    @Test fun auchAufNurEinerKanteBleibtPlatzZwischenBeidenHaefen() {
        for (ziel in listOf(b, KartenEcke(1, 2), KartenEcke(-1, 2), KartenEcke(-2, 0),
            KartenEcke(-1, -2), KartenEcke(1, -2))) {
            val fahrt = fahrt(a, ziel)
            pruefeHalt(fahrt, a, ziel, 0f)
            pruefeHalt(fahrt, ziel, a, fahrt.hinMillis.toFloat())
            pruefeVorwaertsfahrt(fahrt)
            val quer = fahrt.hin.position(.5f).ort - fahrt.zurueck.position(.5f).ort
            assertTrue(hypot(quer.x, quer.z) > .3f)
        }
    }

    @Test fun beideSpurenSchliessenAmGleisbogenOhneKnickAn() {
        for ((start, ziel) in listOf(a to c, c to a)) {
            val fahrt = fahrt(start, b, ziel)
            pruefeHalt(fahrt, start, b, 0f)
            pruefeHalt(fahrt, ziel, b, fahrt.hinMillis.toFloat())
            pruefeVorwaertsfahrt(fahrt)
            val (eins, zwei) = fahrt.abschnitte
            assertEquals(eins.hin.last(), zwei.hin.first())
            assertEquals(zwei.zurueck.last(), eins.zurueck.first())
            val ecke = requireNotNull(brett.punkt(b))
            val mitte = (eins.hin.last().ort + eins.zurueck.first().ort) * .5f
            assertTrue(hypot(mitte.x - ecke.x, mitte.z - ecke.z) > .1f)
            for (spur in listOf(fahrt.hin, fahrt.zurueck)) {
                for ((p, q) in spur.punkte.zipWithNext()) {
                    val delta = q.ort - p.ort
                    assertTrue(hypot(delta.x, delta.z) > .001f)
                    assertTrue(p.tangente.x * q.tangente.x + p.tangente.z * q.tangente.z > .97f)
                }
            }
        }
    }

    @Test fun seewegBenutztDenselbenBogenWieEineSchieneInBeidenRichtungen() {
        val route = listOf(a, b, c).zipWithNext(KartenKante::zwischen)
        val schiff = KantenObjektAuflage(route.first(), frachter, bewegungsRoute = route, routenStart = a)
        val gleise = route.map { KantenObjektAuflage(it, SpielObjektTyp("Gleis", Color.Gray, SpielObjektForm.SCHIENE)) }
        val plan = brett.gleisplan(gleise + schiff, emptyList(), emptyList())
        for (kante in route) assertEquals(plan.strecken.getValue(kante).punkte, plan.seewege.getValue(kante))
        val hin = plan.seewegPunkte(route, a).map { it.ort }
        assertTrue(hin.size > 3)
        assertEquals(hin.reversed(), plan.seewegPunkte(route.reversed(), c).map { it.ort })
    }

    @Test fun katalogUndHandelsnetzZeigenEineLinieZwischenDenAnlegern() {
        val modell = katalogHandelsschiffe()
        val geo = berechneSpielbrettGeometrie(modell.hexagon)
        val plan = geo.gleisplan(modell)
        val netz = militaerkarte(modell, geo, plan, null, modus = PfadModus.HANDELSNETZ)
        for (schiff in modell.kantenObjekte.filter { it.typ.form == SpielObjektForm.FRACHTSCHIFF }) {
            val fahrt = requireNotNull(schiff.frachtschifffahrt(geo, plan))
            pruefeVorwaertsfahrt(fahrt)
            val start = requireNotNull(schiff.routenStart)
            val linie = plan.seewegPunkte(schiff.bewegungsRoute, start)
            assertEquals(geo.punkt(start), linie.first().ort)
            assertEquals(geo.punkt(schiff.bewegungsRoute.routenEnde(start)), linie.last().ort)
            assertTrue(linie.seewegMarkierung().indizes.isNotEmpty())
            for (teil in fahrt.abschnitte) {
                val punkte = plan.seewege.getValue(teil.kante).map { it.ort }
                assertEquals(1, netz.linien.count { it.art == LinienArt.SEEWEG && it.punkte == punkte })
            }
        }
    }

    @Test fun unterDerBrueckeBleibenBugUndHeckZwischenDenPfeilern() {
        // Erst die Biegung lässt an der mittleren Ecke zwei benachbarte Landfelder für das Widerlager.
        val route = listOf(a, b, c).zipWithNext(KartenKante::zwischen)
        val schiff = KantenObjektAuflage(route.first(), frachter, bewegungsRoute = route, routenStart = a)
        val gleise = route.map { KantenObjektAuflage(it, SpielObjektTyp("Gleis", Color.Gray, SpielObjektForm.SCHIENE)) }
        val wasser = route.flatMap { angrenzendeFelder(it) }.toSet()
        val land = (KartenHexagon(radius = 4).felder() - wasser).map {
            DreieckAuflage(it.zu3DPosition(), DreieckTyp("Land", Color.Green))
        }
        val plan = brett.gleisplan(gleise + schiff, listOf(EckObjektAuflage(a, hafen), EckObjektAuflage(c, hafen)), land)
        val fahrt = requireNotNull(schiff.frachtschifffahrt(brett, plan))
        pruefeVorwaertsfahrt(fahrt)
        val mitte = requireNotNull(plan.strecken.getValue(route.first()).brueckenmitte).ort
        val pfeiler = mitte.x + .58f
        for (i in 0..2000) {
            val (ort, kurs) = fahrt.position(fahrt.dauerMillis * (i / 2000f))
            val winkel = Math.toRadians(kurs.toDouble())
            for (ende in listOf(-FRACHTER_LAENGE / 2, FRACHTER_LAENGE / 2)) {
                val x = ort.x + cos(winkel) * ende
                val z = ort.z - sin(winkel) * ende
                if (kotlin.math.abs(x - pfeiler) < .065) assertTrue(kotlin.math.abs(z - mitte.z) < .12)
            }
        }
    }

    @Test fun kurzeOelabholungBeginntImmerAufDerInselseite() {
        val insel = KartenOrt.Feld(angrenzendeFelder(KartenKante.zwischen(a, b)).first())
        for ((start, ziel) in listOf(a to b, b to a)) {
            val weg = WirtschaftsHandelsweg("Öl", insel, KartenOrt.Ecke(ziel),
                listOf(KartenKante.zwischen(start, ziel)), HandelswegZustand.OELABHOLUNG)
            assertEquals(start, weg.seewegStart())
        }
    }

    @Test fun blockierteSchiffeBleibenAmStartsteg() {
        val fahrt = fahrt(c, b, a, blockiert = true)
        assertFalse(fahrt.pendelt)
        pruefeHalt(fahrt, c, b, 0f)
        assertEquals(fahrt.position(0f), fahrt.position(fahrt.dauerMillis * .875f))
    }

    @Test fun gemeinsameZufahrtVersetztNurDenZweitenFrachterUnabhaengigVonDerReihenfolge() {
        val d = KartenEcke(4, 0)
        fun schiff(id: String, vararg ecken: KartenEcke): KantenObjektAuflage {
            val route = ecken.toList().zipWithNext(KartenKante::zwischen)
            return KantenObjektAuflage(route.first(), frachter, objektId = id,
                bewegungsRoute = route, routenStart = ecken.first())
        }
        val hin = schiff("1", a, b, c)
        val rueck = schiff("2", c, b, a)
        assertTrue(zeitversetzteFrachter(listOf(hin, rueck)).isEmpty())
        assertEquals(setOf("3"), zeitversetzteFrachter(listOf(schiff("3", a, b, d), hin)))
        assertEquals(setOf("3"), zeitversetzteFrachter(listOf(rueck, schiff("3", d, b, a))))
        assertTrue(zeitversetzteFrachter(listOf(hin, schiff("3", a, KartenEcke(1, 2)))).isEmpty())
    }

    @Test fun amKartenrandIstDieAussenflaecheKeineFahrspur() {
        val karte = Spielkarte(id = "test", name = "Rand", hexagon = KartenHexagon(radius = 2))
        val rand = berechneSpielbrettGeometrie(karte.hexagon)
        val ecke = KartenEcke(4, 0)
        val land = angrenzendeFelder(ecke).filter(karte::enthaeltFeld)
        assertEquals(2, land.size)
        val plan = rand.gleisplan(emptyList(), listOf(EckObjektAuflage(ecke, hafen)),
            land.map { DreieckAuflage(it.zu3DPosition(), DreieckTyp("Land", Color.Green)) })
        assertTrue(plan.stationen.getValue(ecke).kais.isEmpty())
    }

    @Test fun eineBohrinselErhaeltKeinenHafenabstand() {
        val route = listOf(KartenKante.zwischen(a, b), KartenKante.zwischen(b, c))
        val land = (angrenzendeFelder(c) - angrenzendeFelder(route.last()).toSet()).map {
            DreieckAuflage(it.zu3DPosition(), DreieckTyp("Land", Color.Green))
        }
        val schiff = KantenObjektAuflage(route.first(), frachter, bewegungsRoute = route, routenStart = a)
        val plan = brett.gleisplan(listOf(schiff), listOf(EckObjektAuflage(c, hafen)), land)
        val fahrt = requireNotNull(schiff.frachtschifffahrt(brett, plan))
        assertEquals(brett.punkt(a), fahrt.position(0f).ort)
        pruefeVorwaertsfahrt(fahrt)
        pruefeHalt(fahrt, c, b, fahrt.hinMillis.toFloat())
        assertNull(schiff.copy(routenStart = c).frachtschifffahrt(brett, plan))
    }
}
