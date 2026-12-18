package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.schnittstelle.erhalteSpielerFarbe
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class WirtschaftsRingeTest {
    private val mitte = KartenEcke(0, 0)
    private val hex = KartenHexagon(radius = 5)
    private val land = hex.felder().toSet()

    @Test fun ringeFolgenDerReichweiteUndFassenGleicheStaerkenZusammen() {
        for (typ in EckGebaeudeTyp.entries) {
            val faktoren = KartenAuswertung.einzugsFaktoren(land, true, mitte, typ)
            val ringe = wirtschaftsringe(mitte, SpielerId("A"), Color.Blue, faktoren)
            val erwartet = when (typ) {
                EckGebaeudeTyp.HAUPTBAHNHOF -> mapOf(3 to 6, 2 to 48, 1 to 42)
                EckGebaeudeTyp.GROSSBAHNHOF, EckGebaeudeTyp.GROSSHAFEN -> mapOf(3 to 6, 2 to 18, 1 to 30)
                else -> mapOf(2 to 6, 1 to 18)
            }
            assertEquals(typ.name, erwartet, ringe.associate { it.faktor to it.felder.size })
        }
    }

    @Test fun kuesteUndZerstoerterStandortBegrenzenDieRinge() {
        val wasser = angrenzendeFelder(mitte).take(3)
        val karte = Spielkarte(id = "hafen", name = "Hafen", hexagon = hex, gitterringe = true,
            gelaendefelder = (land - wasser.toSet()).map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(ecken = listOf(EckBelegung(mitte, EckGebaeudeTyp.HAFEN, SpielerId("A")),
                EckBelegung(KartenEcke(6, 0), EckGebaeudeTyp.BAHNHOF, null, BauwerkZustand.ZERSTOERT))))
        val ringe = karte.zu3DModell(spielerReihenfolge = listOf(SpielerId("A")),
            spielerFarben = mapOf(SpielerId("A") to SpielerFarbe.BLAU)).wirtschaftsringe
        assertTrue(ringe.all { it.farbe == erhalteSpielerFarbe(SpielerFarbe.BLAU.ordinal) })
        assertEquals(setOf(mitte), ringe.map { it.standort }.toSet())
        assertEquals(setOf(1, 2), ringe.map { it.faktor }.toSet())
        assertTrue(ringe.flatMap { it.felder }.all { it in karte.landNachPosition })
    }

    @Test fun jederFaktorHatFuerAlleUntergruendeDenselbenDeckendenSpielerton() {
        val faktoren = land.take(3).zip(1..3).toMap()
        for (spieler in SpielerFarbe.entries) {
            val farbe = erhalteSpielerFarbe(spieler.ordinal)
            val ringe = wirtschaftsringe(mitte, SpielerId("A"), farbe, faktoren).sortedBy { it.faktor }
            val (schwach, mittel, stark) = ringe.map { it.ton }
            assertEquals(farbe, stark)
            assertTrue(schwach.luminance() > mittel.luminance() && mittel.luminance() > stark.luminance())
            for (ring in ringe) {
                assertEquals(1f, ring.ton.alpha, 0f)
                assertEquals(ring.ton.compositeOver(Color.Black), ring.ton.compositeOver(Color.White))
            }
        }
    }

    @Test fun staerksterRingGiltEinmalUndVerschiedeneSpielerTeilenDasFeld() {
        val feld = land.first()
        val blau = Wirtschaftsring(mitte, SpielerId("A"), Color.Blue, 3, listOf(feld))
        val schwach = blau.copy(faktor = 1)
        val rot = blau.copy(besitzer = SpielerId("B"), farbe = Color.Red, faktor = 2)
        val geometrie = berechneSpielbrettGeometrie(hex)
        val solo = wirtschaftsflaechen(listOf(schwach, blau, schwach), geometrie)
        assertEquals(setOf(blau.ton), solo.meshes.keys)
        assertEquals(blau, solo.schilder.single().first)
        val geteilt = wirtschaftsflaechen(listOf(blau, rot), geometrie)
        assertEquals(setOf(blau.ton, rot.ton), geteilt.meshes.keys)
        fun flaeche(mesh: GelaendeMeshDaten): Float {
            return mesh.ecken.chunked(3).fold(0f) { summe, ecken ->
                val (a, b, c) = ecken.map { it.position }
                summe + kotlin.math.abs((b.x - a.x) * (c.z - a.z) - (b.z - a.z) * (c.x - a.x)) / 2
            }
        }
        val gruen = blau.copy(besitzer = SpielerId("C"), farbe = Color.Green)
        for (ringe in listOf(listOf(blau, rot), listOf(rot, gruen, blau))) {
            val gemeinsam = wirtschaftsflaechen(ringe, geometrie)
            assertEquals(ringe.map { it.ton }.toSet(), gemeinsam.meshes.keys)
            assertTrue(gemeinsam.schilder.all { it.second.size == 1 })
            gemeinsam.meshes.values.forEach {
                assertTrue(it.ecken.size > 6)
                assertEquals(flaeche(solo.meshes.values.single()) / ringe.size, flaeche(it), .00001f)
            }
        }
    }
}
