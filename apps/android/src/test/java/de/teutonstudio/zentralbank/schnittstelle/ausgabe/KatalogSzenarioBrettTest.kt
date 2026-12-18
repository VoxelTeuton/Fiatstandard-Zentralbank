package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.spielbrett.*
import org.junit.Assert.*
import org.junit.Test

class KatalogSzenarioBrettTest {
    @Test
    fun alleSchritteLiegenAufDemBrettUndFrachterFahrenAufWasserkanten() {
        val trennung = KatalogSzenario.WIRTSCHAFTSTRENNUNG
        KatalogTrennungsbeispiel.entries.forEach { beispiel ->
            trennung.schritte(beispiel = beispiel).forEachIndexed { index, schritt ->
                pruefeTopologie(katalogBrettModell(trennung, beispiel, schritt, index))
            }
        }
        listOf(false, true).forEach { beenden ->
            KatalogSzenario.BELAGERUNG.schritte(beenden).forEachIndexed { index, schritt ->
                pruefeTopologie(katalogBrettModell(
                    KatalogSzenario.BELAGERUNG, KatalogTrennungsbeispiel.SCHIENENBLOCKADE, schritt, index,
                ))
            }
        }
    }

    @Test
    fun bohrinselSzeneZeigtEinenFrachterJeGruppeUndEineZweiteAbseits() {
        val beispiel = KatalogTrennungsbeispiel.BOHRINSELGRUPPE
        val szenario = KatalogSzenario.WIRTSCHAFTSTRENNUNG
        val modelle = szenario.schritte(beispiel = beispiel).mapIndexed { index, schritt ->
            katalogBrettModell(szenario, beispiel, schritt, index)
        }
        assertEquals(listOf(0, 1, 2), modelle.map { modell ->
            modell.kantenObjekte.count { it.typ.form == SpielObjektForm.FRACHTSCHIFF }
        })
        val inseln = modelle.last().feldObjekte.map { Bohrinsel(it.position.zuKartenFeld(), SpielerId("Reich")) }
        assertEquals(listOf(1, 2), inseln.bohrinselgruppen().values.distinct().map { it.size }.sorted())
    }

    @Test fun schienenZeigenLandBrueckeKuestenfolgeUndVollstaendigRoteFehlversuche() {
        val modell = katalogSchienen()
        val karte = pruefeTopologie(modell)
        val pfad = modell.kantenObjekte
        assertTrue(pfad.zipWithNext().all { (a, b) -> sindBenachbarteKanten(a.position, b.position) })
        assertEquals(2, pfad.count { it.einfarbigesGleis })
        val gueltig = pfad.dropLast(2).map { it.position }
        gueltig.forEachIndexed { index, k ->
            assertTrue(k.toString(), karte.istSchienenkante(k) && karte.kuestenfolgeErlaubt(k, gueltig.take(index)))
        }
        assertTrue(gueltig.takeLast(2).all(karte::istKuestenkante))
        assertFalse(karte.kuestenfolgeErlaubt(pfad[pfad.lastIndex - 1].position, gueltig))
        assertFalse(karte.istSchienenkante(pfad.last().position))
        val gleise = berechneSpielbrettGeometrie(modell.hexagon).gleisplan(pfad, modell.eckObjekte, modell.auflagen)
        assertEquals(1, gleise.strecken.values.count { it.brueckenmitte != null })
        val rot = gleise.strecken.filterValues { it.einfarbig }
        assertEquals(pfad.takeLast(2).map { it.position }.toSet(), rot.keys)
        assertEquals(unzulaessig, Gleisplan(rot, emptyMap()).meshes().keys.single().farbe)
    }

    @Test fun zweiSchiffeFahrenVomSelbenGrossHafenUeberWasserZuVerschiedenenZielen() {
        val modell = katalogHandelsschiffe()
        val karte = pruefeTopologie(modell)
        val gross = modell.eckObjekte.single { it.typ.form == SpielObjektForm.GROSSHAFEN }.position
        val klein = modell.eckObjekte.single { it.typ.form == SpielObjektForm.HAFEN }.position
        assertTrue(KartenAuswertung.istHafenstandort(karte, gross))
        assertTrue(KartenAuswertung.istHafenstandort(karte, klein))
        val insel = modell.feldObjekte.single { it.typ.modellAsset == SpielbrettModellAsset.BOHRINSEL }.position.zuKartenFeld()
        assertFalse(insel in karte.landNachPosition)
        val frachter = modell.kantenObjekte.filter { it.typ.form == SpielObjektForm.FRACHTSCHIFF }
        assertEquals(2, frachter.size)
        assertEquals(2, frachter.map { requireNotNull(it.seewegMarkierung).farbe }.distinct().size)
        assertEquals(insel.zu3DPosition(), frachter.last().seewegMarkierung?.insel)
        assertTrue(frachter.all { it.routenStart == gross })
        assertEquals(2, frachter.map { it.bewegungsRoute.first() }.distinct().size)
        assertEquals(karte.kuerzesterWasserweg(gross, klein), frachter.first().bewegungsRoute)
        val ziel = frachter.last().bewegungsRoute.last()
        assertTrue(ziel.anfang in insel.ecken() || ziel.ende in insel.ecken())
    }

    private fun pruefeTopologie(modell: Spielbrett3DModell): Spielkarte {
        val felder = modell.hexagon.felder()
        val ecken = felder.flatMap { it.ecken() }.toSet()
        val kanten = felder.flatMap { it.kanten() }.toSet()
        assertTrue(modell.eckObjekte.all { it.position in ecken })
        assertTrue(modell.kantenObjekte.all { it.position in kanten })
        assertTrue(modell.feldObjekte.all { it.position.zuKartenFeld() in felder })
        val karte = Spielkarte(id = "katalog", name = "Katalog", hexagon = modell.hexagon,
            gelaendefelder = modell.auflagen.map { GelaendeFeld(it.position.zuKartenFeld(), GelaendeTyp.EBENE) })
        val wasser = karte.wasserKanten()
        modell.kantenObjekte.filter { it.typ.form in setOf(SpielObjektForm.FRACHTSCHIFF, SpielObjektForm.KRIEGSSCHIFF) }
            .forEach { assertTrue(it.toString(), it.position in wasser && it.bewegungsRoute.all(wasser::contains)) }
        return karte
    }
}
