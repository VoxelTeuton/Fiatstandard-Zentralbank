package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class HolzketteTest {
    private val engine = StandardSpielEngine(automatischenProzugBeginnen = false)
    private val anna = SpielerId("Anna")
    private val hbf = KartenEcke(0, 0)
    private val innen = angrenzendeFelder(hbf)
    private val wald = innen[0]
    private val werkstatt = innen[1]
    private val bau = SpielAktion.AnlageErrichten(anna, innen[2], FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF))

    private fun start() = SpielZustand(
        spieler = listOf(Spieler(anna, "Anna", rohstoffe = rohstoffe(NAHRUNG to 3, KOHLE to 3, ZIEGEL to 2)),
            Spieler(SpielerId("Bert"), "Bert")),
        karte = Spielkarte(
            id = "holzkette", name = "Holzkette", hexagon = KartenHexagon(radius = 4),
            gitterringe = true, gelaendefelder = innen.map {
                GelaendeFeld(it, if (it == wald) GelaendeTyp.WALD else GelaendeTyp.EBENE)
            },
            belegung = KartenBelegung(
                ecken = listOf(EckBelegung(hbf, EckGebaeudeTyp.HAUPTBAHNHOF, anna)),
                felder = listOf(FeldBelegung(wald, FeldAnlage.Wirtschaftsregion(BauteilTyp.FOERSTER)),
                    FeldBelegung(werkstatt, FeldAnlage.Wirtschaftsregion(BauteilTyp.SCHREINER))),
            ),
        ),
        zonenwirtschaftAktiv = true, lagerwirtschaft = Lagerwirtschaft(), dualzugRegelnAktiv = true,
    ).neuesRegelprofil().copy(einzelzug = false, zugStatus = ZugStatus(1, anna, ZugPhase.Prozug))

    private fun SpielZustand.schritt(a: SpielAktion) = engine.anwenden(this, a).getOrThrow().zustand
    private fun SpielZustand.versorgen() = schritt(SpielAktion.VerwaltungsstandortVersorgen(1, hbf))
    private fun SpielZustand.bestand() = spieler.first().rohstoffe

    @Test fun nurVerarbeiteteStaemmeBezahlenDenBau() {
        val ernte = start().schritt(SpielAktion.ProzugBeginnen(1)).versorgen()
        assertEquals(rohstoffe(STAMM to 3, ZIEGEL to 2), ernte.bestand())
        val abschluss = SpielAktion.ProzugAbschliessen(1)
        assertTrue(engine.anwenden(ernte.schritt(abschluss), bau).isFailure)
        val lauf = SpielAktion.VerarbeitungAusfuehren(1, werkstatt, 1)
        val erster = ernte.schritt(lauf)
        assertEquals(rohstoffe(STAMM to 2, BRETTER to 2, ZIEGEL to 2), erster.bestand())
        assertTrue(engine.anwenden(erster.schritt(abschluss), bau).isFailure)
        val fertig = erster.schritt(lauf.copy(laeufe = 2))
        assertEquals(rohstoffe(BRETTER to 6, ZIEGEL to 2), fertig.bestand())
        assertTrue(engine.anwenden(fertig, lauf).isFailure)
        assertEquals(rohstoffe(BRETTER to 3), fertig.schritt(abschluss).schritt(bau).bestand())
        assertTrue(BauteilTyp.entries.none { STAMM in it.kosten })
    }

    @Test fun alteBestaendeUndErntenBleibenBeimNachspielenBaustoff() {
        assertEquals(rohstoffe(BRETTER to 8), Json.decodeFromString<Map<Rohstoff, Int>>("""{"HOLZ":8}"""))
        val alt = Json.decodeFromString<SpielEreignis.ProzugBegonnen>("""{"zugId":1}""")
        val neu = Json.decodeFromString<SpielEreignis.ProzugBegonnen>(Json.encodeToString(SpielEreignis.ProzugBegonnen(1)))
        fun ernte(beginn: SpielEreignis) = SpielAblauf(start(), listOf(beginn)).zustand.versorgen().bestand()
        assertEquals(rohstoffe(BRETTER to 3, ZIEGEL to 2), ernte(alt))
        assertEquals(rohstoffe(STAMM to 3, ZIEGEL to 2), ernte(neu))
    }
}
