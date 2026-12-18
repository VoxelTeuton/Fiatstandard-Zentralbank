package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import de.teutonstudio.zentralbank.fachlogik.auswertung.ring
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielbrett.*
import org.junit.Assert.*
import org.junit.Test

class KatalogLernseitenTest {
    @Test fun fuenfAbgeschlosseneRundenGewichtenAlleVorhandenenPreisvergleiche() {
        assertEquals(listOf(1, 2, 3, 4, 5), Bankbeispiel(5, false).fenster.map { it + 1 })
        assertEquals(listOf(2, 3, 4, 5, 6), Bankbeispiel(6, false).fenster.map { it + 1 })
        for ((beispiel, erwartet) in listOf(
            Bankbeispiel(3, false) to listOf(9, 9, 100, 100),
            Bankbeispiel(3, true) to listOf(6, 8, 75, 100),
            Bankbeispiel(5, false) to listOf(30, 15, 200, 200),
            Bankbeispiel(6, true) to listOf(42, 15, 280, 300),
            Bankbeispiel(6, false) to listOf(42, 15, 280, 300),
        )) {
            val summe = beispiel.korb.entries.sumOf { (art, m) -> m * beispiel.vergleiche.getValue(art).sum() }
            val gewicht = beispiel.korb.entries.sumOf { (art, m) -> m * beispiel.vergleiche.getValue(art).size }
            assertEquals(erwartet, listOf(summe, gewicht, beispiel.inflation.wert, beispiel.leitzins.wert))
        }
    }

    @Test fun nennerFasstNurGemeinsameRundenzahlenZusammen() {
        assertEquals("5 × (2 + 1)", Bankbeispiel(5, false).nenner)
        assertEquals("5 × (2 + 1)", Bankbeispiel(6, true).nenner)
        assertEquals("3 × (2 + 1)", Bankbeispiel(3, false).nenner)
        assertEquals("2 × 3 + 1 × 2", Bankbeispiel(3, true).nenner)
        assertEquals("2 × 5 + 1 × 4", Bankbeispiel(5, true).nenner)
    }

    @Test fun eigenversorgungSenktDenLagerbedarfUndAussetzenStopptAuchDenSchreiner() {
        val aktiv = BahnhofBeispiel(true, false)
        val mine = BahnhofBeispiel(true, true)
        assertEquals(BauteilTyp.BAHNHOF.verbrauch, aktiv.lagerbedarf)
        assertEquals(mapOf(Rohstoff.NAHRUNG to 1), mine.lagerbedarf)
        assertEquals(2, mine.staemme)
        assertEquals(4, mine.bretter)
        val aus = BahnhofBeispiel(false, true)
        assertTrue(aus.lagerbedarf.isEmpty() && aus.eigenversorgung.isEmpty())
        assertEquals(0, aus.staemme)
        assertEquals(0, aus.bretter)
    }

    @Test fun alleSchienenanschluesseImModellUndInDenErtragsringen() {
        for (typ in EckGebaeudeTyp.entries) {
            val modell = KatalogEinzug(typ).modell(null)
            val standort = modell.eckObjekte.single().position
            val land = modell.auflagen.map { it.position.zuKartenFeld() }.toSet()
            val gleise = KatalogGleise(typ)
            val kanten = modell.kantenObjekte.map { it.position }.toSet()
            assertEquals(typ.maximaleSchienenrichtungen, kanten.size)
            assertEquals(kanten, gleise.station.anschluesse.keys)
            assertEquals(kanten, gleise.gleise.strecken.keys)
            assertTrue(kanten.all { it.anfang == standort || it.ende == standort })
            assertTrue(kanten.all { angrenzendeFelder(it).all(land::contains) })
            assertTrue(gleise.station.kais.none { it.kante in kanten })
            assertEquals(typ.frachterLiegeplaetze, gleise.station.kais.count { it.kran })
            assertTrue(gleise.meshes.values.all { it.indizes.isNotEmpty() })
            assertEquals(kanten, KatalogEinzug(typ).modell(0).kantenObjekte.map { it.position }.toSet())
        }
    }

    @Test fun ertragsringeZeigenJedeEntfernungEinzelnUndSparenWasserAus() {
        for (typ in EckGebaeudeTyp.entries) {
            val einzug = KatalogEinzug(typ)
            val alle = einzug.modell(null)
            val faktor = when (typ) {
                EckGebaeudeTyp.HAUPTBAHNHOF -> listOf(3, 2, 2, 1)
                EckGebaeudeTyp.GROSSBAHNHOF, EckGebaeudeTyp.GROSSHAFEN -> listOf(3, 2, 1)
                else -> listOf(2, 1)
            }
            assertEquals(typ.name, alle.eckObjekte.single().typ.form.name)
            assertEquals(faktor, alle.wirtschaftsringe.map { it.faktor })
            assertEquals(faktor.distinct().size, alle.wirtschaftsringe.map { it.farbe }.distinct().size)
            if (typ == EckGebaeudeTyp.HAUPTBAHNHOF) assertEquals(einzug.ringe[1].farbe, einzug.ringe[2].farbe)
            val flaechen = wirtschaftsflaechen(alle.wirtschaftsringe, berechneSpielbrettGeometrie(alle.hexagon))
            assertEquals(einzug.ringe.map { it.farbe }.toSet(), flaechen.meshes.keys)
            assertEquals(einzug.ringe.map { it.felder.size }, flaechen.schilder.map { it.second.size })
            val land = alle.auflagen.map { it.position.zuKartenFeld() }.toSet()
            val ertrag = alle.wirtschaftsringe.flatMap { it.felder }.toSet()
            assertTrue(land.size > ertrag.size)
            assertEquals(land.filter { KartenEcke(0, 0).ring(it) <= faktor.size }.toSet(), ertrag)
            assertTrue(alle.auflagen.all { it.typ.modellAsset != null })
            assertTrue(alle.auflagen.any { it.typ.relief == DreieckRelief.GEBIRGE })
            val teiler = if (typ.frachterLiegeplaetze > 0) 2 else 1
            val landzunge = if (typ == EckGebaeudeTyp.GROSSHAFEN) 1 else 0
            assertEquals(6 * faktor.size * faktor.size / teiler + landzunge, ertrag.size)
            for ((i, ring) in einzug.ringe.withIndex()) {
                assertTrue(ring.felder.all { ring.standort.ring(it) == i + 1 })
                assertEquals(listOf(ring), einzug.modell(i).wirtschaftsringe)
                assertSame(alle.auflagen, einzug.modell(i).auflagen)
            }
        }
    }
}
