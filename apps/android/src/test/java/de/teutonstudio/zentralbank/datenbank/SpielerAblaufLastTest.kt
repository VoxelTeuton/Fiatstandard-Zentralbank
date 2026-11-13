package de.teutonstudio.zentralbank.datenbank

import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class SpielerAblaufLastTest {
    @Test fun zweitausendLanglaufendeAnleihenErzeugenNurBereitsGezahlteSpielerzahlungen() {
        val spieler = List(7) { Spieler("Spieler $it", emptyMap()) }
        val anna = spieler.first()
        val anleihen = List(2000) { Anleihe(anna, (1000 + it).toZahlungsmittel(), 10.toZahlungsmittel(), 10000) }
        val emissionen = anleihen.map { Anleihenhandel(anna, Geschäftsbank, it, it.sondervermögen) }.toSet()
        val spiel = Spiel(MutableList(3) { Runde(it, 2f) }, spieler,
            inflationsziel = Triple(2f, 1f, 3f),
            handel = Handelsregister(mutableListOf(emissionen, emptySet(), emptySet())),
            konflikt = Kriegsregister())
        val erwartet = anleihen.map { anleihe -> SpielerAblaufEintrag(
            0, SpielerAblaufArt.ANLEIHE_EMITTIERT, anna.name, Geschäftsbank.name, 1,
            "Anleihe emittiert", anleihe.sondervermögen, 0,
            "10000 Runden je ${anleihe.unvermögen.zuMark()}",
        ) } + List(2000) { SpielerAblaufEintrag(
            1, SpielerAblaufArt.ZINSZAHLUNG, anna.name, Geschäftsbank.name, null,
            "Zinszahlung (1 von 10000)", -10.toZahlungsmittel(), 0,
        ) }
        var erhalten = emptyList<SpielerAblaufEintrag>()
        val dauer = measureNanoTime { erhalten = spiel.erhalteSpielerAblauf(anna) }
        assertEquals(erwartet, erhalten)
        // Die laufende Runde wird erst nach dem Zug des Schuldners bezahlt.
        spiel.aktualisiereAktivenSpieler(spieler[1].name)
        val nachZug = erwartet + List(2000) { SpielerAblaufEintrag(
            2, SpielerAblaufArt.ZINSZAHLUNG, anna.name, Geschäftsbank.name, null,
            "Zinszahlung (2 von 10000)", -10.toZahlungsmittel(), 0,
        ) }
        assertEquals(nachZug, spiel.erhalteSpielerAblauf(anna))
        assertEquals(erwartet, erhalten)
        spieler.drop(1).forEach { assertTrue(spiel.erhalteSpielerAblauf(it).isEmpty()) }
        spiel.aktualisiereAktivenSpieler(anna.name)
        assertEquals(erwartet, spiel.erhalteSpielerAblauf(anna))
        println("SPIELER_ABLAUF_LASTTEST anleihen=2000 laufzeit=10000 vergangene_runden=2 zeilen=${erhalten.size} dauer_ms=${dauer / 1e6}")
    }
}
