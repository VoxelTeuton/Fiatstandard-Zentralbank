package de.teutonstudio.zentralbank.spielbrett

import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class StartaufstellungTest {
    @Test
    fun abrissGibtBauteileFreiUndNurVollstaendigeAufstellungWirdGebucht() {
        val anna = SpielerId("Anna")
        val bert = SpielerId("Bert")
        val platz = KartenOrt.Ecke(KartenEcke(0, 0))
        val schiene = KartenOrt.Kante(KartenKante.zwischen(platz.position, KartenEcke(2, 0)))
        val vorrat = mapOf(BauteilTyp.HAUPTBAHNHOF to 1, BauteilTyp.EISENBAHNLINIE to 1)
        val hexagon = KartenHexagon(radius = 3)
        val basis = SpielZustand(
            spieler = listOf(Spieler(anna, anna.wert), Spieler(bert, bert.wert)),
            karte = Spielkarte(id = "starttest", name = "Starttest", hexagon = hexagon,
                gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }),
            spielabschnitt = Spielabschnitt.RUNDE_NULL,
            rundeNullRestbestand = mapOf(anna to vorrat, bert to vorrat),
        )
        val mitBahnhof = Startaufstellung(basis).platziere(SpielKartenWerkzeug.HAUPTBAHNHOF, platz).getOrThrow()
        val mitSchiene = mitBahnhof.platziere(SpielKartenWerkzeug.SCHIENE, schiene).getOrThrow()
        assertEquals(bert, mitSchiene.zustand.aktiverSpieler)
        assertEquals(mitBahnhof, mitSchiene.ohne(basis, schiene))
        assertEquals(Startaufstellung(basis), mitSchiene.ohne(basis, platz))

        val sitzung = SpielSitzung(basis)
        fun bestaetige(entwurf: Startaufstellung) = sitzung.planungsAktionAnwenden(
            SpielAktion.StartaufstellungBestaetigen(anna, entwurf.platzierungen.map { it.ereignis.alsStartbauAktion() }),
        )
        assertTrue(bestaetige(mitBahnhof).isFailure)
        assertEquals(basis, sitzung.zustand)
        assertTrue(bestaetige(mitSchiene).isSuccess)
        assertEquals(mitSchiene.zustand, sitzung.zustand)
    }
}
