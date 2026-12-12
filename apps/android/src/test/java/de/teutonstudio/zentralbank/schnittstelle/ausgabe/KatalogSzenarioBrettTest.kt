package de.teutonstudio.zentralbank.schnittstelle.ausgabe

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

    private fun pruefeTopologie(modell: Spielbrett3DModell) {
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
    }
}
