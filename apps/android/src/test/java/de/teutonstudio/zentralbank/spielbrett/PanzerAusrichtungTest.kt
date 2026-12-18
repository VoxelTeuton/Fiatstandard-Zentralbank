package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.*
import org.junit.Test

class PanzerAusrichtungTest {
    private val brett = berechneSpielbrettGeometrie(KartenHexagon(radius = 4))
    private val a = SpielerId("A")
    private val b = SpielerId("B")
    private val c = SpielerId("C")
    private val krieg = Konflikt(a, b, aggressoren = setOf(a, c))
    private fun panzer(id: SpielerId, x: Int, y: Int) = KantenObjektAuflage(
        KartenKante.zwischen(KartenEcke(x, y), KartenEcke(x + 2, y)),
        SpielObjektTyp("Panzer", Color.Red, SpielObjektForm.PANZER, spieler = setOf(id.wert)),
    )
    private val eigener = panzer(a, 0, 0)
    private val feind = panzer(b, 0, -4)
    private val truppen = listOf(eigener, panzer(c, -2, 0), panzer(SpielerId("Neutral"), 2, 0), feind, panzer(b, 4, 0))
    private val ecke = KartenEcke(0, 0)
    private val bahnhof = EckObjektAuflage(ecke, SpielObjektTyp("Bahnhof", Color.Blue,
        SpielObjektForm.BAHNHOF, ObjektDarstellungsZustand.BELAGERT, spieler = setOf(b.wert)))
    private val lage = Belagerung(ecke, b, mapOf(a to 1), 1, fuehrenderBelagerer = a)
    private val objekte = SpielbrettObjektDarstellung(listOf(bahnhof), truppen, emptyList())

    @Test fun naechsterFeindBestimmtDieRichtungUnabhaengigVonDerReihenfolge() {
        val ziele = brett.panzerZiele(objekte, listOf(krieg), emptyList())
        assertTrue(ziele.getValue(eigener).turmdrehung in 89f..90f)
        assertTrue(ziele.getValue(feind).turmdrehung in -90f..-89f)
        assertEquals(ziele, brett.panzerZiele(objekte.copy(kanten = truppen.reversed()), listOf(krieg), emptyList()))
        assertNull(ziele.getValue(eigener).belagerung)
    }

    @Test fun nurAngrenzendeBelagererFeuernUndWaffenstillstandBeendetDasFeuer() {
        val ziele = brett.panzerZiele(objekte, listOf(krieg), listOf(lage))
        assertEquals(ecke, ziele.getValue(eigener).belagerung)
        assertEquals(180f, abs(ziele.getValue(eigener).turmdrehung), .001f)
        assertEquals(1, ziele.values.count { it.belagerung != null })
        val pause = krieg.copy(waffenstillstaende = setOf(SpielerPaar.aus(a, b)))
        assertNull(brett.panzerZiele(objekte, listOf(pause), listOf(lage))[eigener])
        assertTrue(brett.panzerZiele(objekte, listOf(krieg.copy(status = KriegsStatus.BEENDET)), listOf(lage)).isEmpty())
        val gerettet = objekte.copy(ecken = listOf(bahnhof.copy(typ = bahnhof.typ.copy(zustand = ObjektDarstellungsZustand.INTAKT))))
        assertNull(brett.panzerZiele(gerettet, listOf(krieg), listOf(lage)).getValue(eigener).belagerung)
    }

    @Test fun schuesseAufAllenSechsZufahrtenStartenAmRohrUndEndenAmTor() {
        val faktor = SpielbrettModellAsset.PANZER.massstabFuerGrundflaeche(FAHRZEUG_LAENGE)
        val kanten = angrenzendeFelder(ecke).flatMap { it.kanten() }.distinct().filter { it.anfang == ecke || it.ende == ecke }
        val zeitpunkte = kanten.map { kante ->
            val start = requireNotNull(brett.punkt(kante.anfang))
            val ende = requireNotNull(brett.punkt(kante.ende))
            val bahn = schussbahn(start, ende, kante.anfang == ecke, faktor, .60f)
            val turm = (start + ende) * .5f + (ende - start).einheit() * (TURM_X * faktor)
            val rohr = bahn.muendung - turm
            val tor = bahn.einschlag - requireNotNull(brett.punkt(ecke))
            assertEquals(ROHR_LAENGE * faktor, hypot(rohr.x, rohr.z), .0001f)
            assertEquals(.60f, hypot(tor.x, tor.z), .0001f)
            assertTrue(hypot(bahn.muendung.x, bahn.muendung.z) > .60f)
            bahn.versatz
        }
        assertEquals(6, zeitpunkte.distinct().size)
    }
}
