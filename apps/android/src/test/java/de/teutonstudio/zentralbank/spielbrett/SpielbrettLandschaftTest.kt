package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.math.tan
import org.junit.Assert.*
import org.junit.Test

class SpielbrettLandschaftTest {
    private val hexagon = KartenHexagon(radius = 3)
    private val geometrie = berechneSpielbrettGeometrie(hexagon)
    private val feld = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
    private val wald = Spielkarte(
        id = "wald", name = "Wald", hexagon = hexagon,
        gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.WALD) },
    ).zu3DModell()
    private val details = geometrie.landschaftsdetails(wald.auflagen)
    private val baeume = setOf(Motiv.TANNE, Motiv.LAUBBAUM)

    @Test fun gebaeudeVariierenStabilImEigenenDreieckUndLassenVorkommenFrei() {
        val haus = SpielObjektTyp("Haus", Color.Red, SpielObjektForm.ABBAUEINHEIT)
        val kohle = SpielObjektTyp("Kohle", Color.Gray, SpielObjektForm.MARKIERUNG,
            modellAsset = SpielbrettModellAsset.VORKOMMEN_KOHLE)
        val insel = haus.copy(modellAsset = SpielbrettModellAsset.BOHRINSEL)
        val plaetze = geometrie.dreiecke.map { feld ->
            val platz = feld.platz(haus)
            assertEquals(platz, feld.platz(haus.copy(farbe = Color.Blue, zustand = ObjektDarstellungsZustand.VERLASSEN)))
            assertEquals(feld.position, geometrie.treffer(platz.ort)?.position)
            assertEquals(FeldPlatz(feld.mittelpunkt), feld.platz(insel))
            assertEquals(FeldPlatz(feld.mittelpunkt), feld.platz(kohle))
            val abstand = platz.ort - feld.platz(kohle, bebaut = true).ort
            assertTrue(hypot(abstand.x, abstand.z) > .55f)
            platz.copy(ort = platz.ort - feld.mittelpunkt)
        }
        assertTrue(plaetze.map { it.ort }.distinct().size > 40)
        assertTrue(plaetze.map { it.drehung }.distinct().size > 40)
    }

    private fun sichtbar(modell: Spielbrett3DModell, bank: GrundDreieck? = null): List<Landschaftsdetail> {
        val gleise = geometrie.gleisplan(modell.kantenObjekte, modell.eckObjekte, modell.auflagen)
        val bebaut = modell.feldObjekte.filter { it.typ.form != SpielObjektForm.MARKIERUNG }.map { it.position }.toSet()
        return details.ausserhalbVon(geometrie.bauflaechen(modell.objektDarstellung(), bebaut, bank, gleise))
    }

    @Test
    fun `Mischwald variiert und bleibt unabhaengig von Reihenfolge und Kartengroesse`() {
        val gruppen = details.groupBy { it.feld }
        assertEquals(wald.auflagen.size, gruppen.size)
        for (gruppe in gruppen.values) {
            val bestand = gruppe.filter { it.motiv in baeume && it.absenkung == 0f }
            assertTrue(bestand.size in 10..13)
            assertTrue(bestand.minOf { it.hoehe } < .34f)
            assertTrue(bestand.maxOf { it.hoehe } >= .64f)
        }
        assertTrue(details.map { it.motiv }.containsAll(baeume))
        assertTrue(wald.auflagen.map { it.mitBodenton().typ.farbe }.distinct().size > 1)
        val gross = berechneSpielbrettGeometrie(KartenHexagon(radius = 32))
        assertEquals(gruppen, gross.landschaftsdetails(wald.auflagen.reversed()).groupBy { it.feld })
        for (detail in details.filter { it.absenkung == 0f }) {
            val dreieck = geometrie.dreieck(detail.feld)
            for (i in 0..2) {
                assertTrue(quadratischerAbstandZuStrecke(detail.ort, dreieck.ecken[i], dreieck.ecken[(i + 1) % 3]) >=
                    GELAENDE_BEVEL_BREITE * GELAENDE_BEVEL_BREITE)
            }
        }
    }

    @Test
    fun `Nur gemeinsame Waldkanten bekommen versetzte Baeume auf beiden Schraegen`() {
        val einzelwald = wald.auflagen.single { it.position == feld.zu3DPosition() }
        val grundbewuchs = geometrie.landschaftsdetails(listOf(einzelwald))
        assertTrue(grundbewuchs.all { it.absenkung == 0f })
        for (kante in feld.kanten()) {
            val daneben = angrenzendeFelder(kante).first { it != feld }.zu3DPosition()
            val nachbar = wald.auflagen.single { it.position == daneben }
            val paar = geometrie.landschaftsdetails(listOf(einzelwald, nachbar))
            val rand = paar.filter { it.absenkung > 0f }
            assertEquals(5, rand.size)
            assertTrue(rand.all { it.motiv in baeume && it in details })
            assertEquals(setOf(einzelwald.position, daneben), rand.map { it.feld }.toSet())
            val a = requireNotNull(geometrie.punkt(kante.anfang))
            val b = requireNotNull(geometrie.punkt(kante.ende))
            for (baum in rand) {
                assertEquals(baum.feld, geometrie.treffer(baum.ort)?.position)
                val d = sqrt(quadratischerAbstandZuStrecke(baum.ort, a, b))
                assertTrue(d < baum.radius)
                assertEquals(GELAENDE_BEVEL_HOEHE * (1f - d / GELAENDE_BEVEL_BREITE), baum.absenkung, .0001f)
            }
            val ebene = nachbar.copy(typ = nachbar.typ.copy(modellAsset = SpielbrettModellAsset.GELAENDE_EBENE))
            val gemischt = geometrie.landschaftsdetails(listOf(einzelwald, ebene))
            assertEquals(grundbewuchs, gemischt.filter { it.feld == einzelwald.position })
        }
    }

    @Test
    fun `Nur vollstaendig bewaldete Ecken tragen genau einen gemeinsamen Baum`() {
        val ecke = KartenEcke(0, 0)
        val ort = requireNotNull(geometrie.punkt(ecke))
        val ring = angrenzendeFelder(ecke).map { feld -> wald.auflagen.single { it.position == feld.zu3DPosition() } }
        assertEquals(1, geometrie.landschaftsdetails(ring).count { it.ort == ort })
        for (luecke in ring) {
            assertTrue(geometrie.landschaftsdetails(ring - luecke).none { it.ort == ort })
        }
    }

    @Test
    fun `Die Baumkronen nutzen sieben Gruentoene`() {
        val farben = details.filter { it.motiv in baeume }.vegetationsMeshes().keys
        val gruen = farben.filter { it.alpha == 1f && it.green > it.red && it.green > it.blue }
        assertEquals(7, gruen.size)
    }

    @Test
    fun `Bau schafft eine lokale Lichtung und Abbau stellt den Wald exakt wieder her`() {
        val ort = feld.zu3DPosition()
        val foerster = FeldObjektAuflage(ort, SpielObjektTyp("Förster", Color.Red, SpielObjektForm.ABBAUEINHEIT,
            modellAsset = SpielbrettModellAsset.FOERSTER))
        val bebaut = wald.copy(feldObjekte = listOf(foerster))
        val frei = sichtbar(bebaut)
        val mitte = geometrie.dreieck(ort).platz(foerster.typ).ort
        val haus = SpielbrettModellAsset.FOERSTER
        val lichtung = Bauflaeche(mitte, .32f * hypot(haus.breite, haus.tiefe) / haus.breite)
        assertTrue(details.any { it.feld != ort && lichtung.belegt(it) })
        assertEquals(details.filterNot(lichtung::belegt), frei)
        val rand = frei.filter { it.feld == ort }
        assertTrue(rand.any { it.motiv in baeume })
        assertTrue(rand.size < details.count { it.feld == ort })
        assertTrue(rand.all { hypot(it.ort.x - mitte.x, it.ort.z - mitte.z) > .384f + it.radius })
        assertEquals(details, sichtbar(bebaut.copy(feldObjekte = emptyList())))
        assertEquals(details, sichtbar(wald.mitKartenAuswahl(KartenOrt.Feld(feld))))
    }

    @Test
    fun `Hallen und Gleisboegen schneiden den Wald auf allen angrenzenden Feldern aus`() {
        val ecke = KartenEcke(0, 0)
        val bahnhof = EckObjektAuflage(ecke, SpielObjektTyp("Hauptbahnhof", Color.Red, SpielObjektForm.HAUPTBAHNHOF))
        val schienen = listOf(KartenEcke(-2, 0), ecke, KartenEcke(2, 0), KartenEcke(1, 2)).zipWithNext { a, b ->
            KantenObjektAuflage(KartenKante.zwischen(a, b), SpielObjektTyp("Schiene", Color.Red, SpielObjektForm.SCHIENE))
        }
        val frei = sichtbar(wald.copy(eckObjekte = listOf(bahnhof), kantenObjekte = schienen))
        val plan = geometrie.gleisplan(schienen, listOf(bahnhof), wald.auflagen)
        val halle = requireNotNull(plan.stationen.getValue(ecke).halle)
        val radius = hypot(halle.modell.breite, halle.modell.tiefe) * halle.massstab / 2f
        assertTrue(frei.all { hypot(it.ort.x, it.ort.z) >= radius + it.radius })
        val sichtbareBaeume = frei.filter { it.motiv in baeume }
        val steigung = tan(Math.toRadians(34.0)).toFloat()
        for (strecke in plan.strecken.values) {
            strecke.punkte.zipWithNext { a, b ->
                assertTrue(frei.none { Bauflaeche(a.ort, GLEIS_HALBBREITE, b.ort).belegt(it) })
                for (baum in sichtbareBaeume) {
                    val zumGleis = sqrt(quadratischerAbstandZuStrecke(baum.ort, a.ort, b.ort)) - GLEIS_HALBBREITE
                    val spitze = OBERFLAECHEN_ABSTAND + AUFLAGEN_HOEHE + baum.hoehe
                    assertTrue(zumGleis >= baum.radius)
                    assertTrue(spitze <= GLEIS_OBERKANTE + zumGleis * steigung)
                }
            }
        }
        assertTrue(frei.size < details.size)
        assertTrue(angrenzendeFelder(ecke).all { nachbar -> frei.any { it.feld == nachbar.zu3DPosition() } })
    }

    @Test
    fun `Zentralbank und ein neben die Anlage versetztes Vorkommen bleiben frei`() {
        val platz = geometrie.dreieck(feld.zu3DPosition())
        val bank = sichtbar(wald, platz)
        assertTrue(bank.none { Bauflaeche(platz.mittelpunkt, ZENTRALBANK_RADIUS).belegt(it) })
        val mine = FeldObjektAuflage(platz.position, SpielObjektTyp("Mine", Color.Red, SpielObjektForm.ABBAUEINHEIT))
        val kohle = FeldObjektAuflage(platz.position, SpielObjektTyp("Kohle", Color.Gray, SpielObjektForm.MARKIERUNG,
            modellAsset = SpielbrettModellAsset.VORKOMMEN_KOHLE))
        val frei = sichtbar(wald.copy(feldObjekte = listOf(mine, kohle)))
        val lager = platz.platz(kohle.typ, bebaut = true).ort
        assertTrue(frei.none { Bauflaeche(lager, .29f).belegt(it) })
    }

    @Test
    fun `Landmotive teilen sich wenige Meshes mit normierten Normalen und sparen Wasser aus`() {
        val land = hexagon.felder().zip(GelaendeTyp.entries, ::GelaendeFeld)
        val modell = Spielkarte(id = "land", name = "Land", hexagon = hexagon, gelaendefelder = land).zu3DModell()
        val motive = geometrie.landschaftsdetails(modell.auflagen)
        assertTrue(motive.map { it.motiv }.containsAll(listOf(Motiv.GRAS, Motiv.SCHILF, Motiv.TUEMPEL, Motiv.DUENE)))
        val bewachseneFelder = land.filterNot { it.gelaende == GelaendeTyp.GEBIRGE }.map { it.position.zu3DPosition() }
        assertEquals(bewachseneFelder.toSet(), motive.map { it.feld }.toSet())
        val meshes = (motive + details).vegetationsMeshes()
        assertTrue(meshes.size in 1..12)
        for (mesh in meshes.values) {
            for ((_, n) in mesh.ecken) assertEquals(1f, n.x * n.x + n.y * n.y + n.z * n.z, .0001f)
            assertTrue(mesh.ecken.size < mesh.indizes.size)
        }
    }
}
