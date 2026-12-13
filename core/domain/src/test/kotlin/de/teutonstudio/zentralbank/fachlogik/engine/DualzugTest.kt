package de.teutonstudio.zentralbank.fachlogik.engine

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class DualzugTest {
    private val anna = SpielerId("Anna")
    private val bert = SpielerId("Bert")
    private val clara = SpielerId("Clara")
    private val start = SpielZustand(
        spieler = listOf(Spieler(anna, "Anna", rohstoffe = Rohstoff.entries.associateWith { 20 }),
            Spieler(bert, "Bert"), Spieler(clara, "Clara")),
        rundenzähler = 1,
        dualzugRegelnAktiv = true,
    )
    private val engine = StandardSpielEngine()

    @Test
    fun ersterPhasenstartStammtAusDemAbgeschlossenenStartaufbau() {
        val hexagon = KartenHexagon(radius = 5)
        val basis = start.copy(
            spieler = listOf(start.spieler.first()),
            spielabschnitt = Spielabschnitt.RUNDE_NULL,
            rundenzähler = 0,
            rundeNullRestbestand = mapOf(anna to mapOf(BauteilTyp.HAUPTBAHNHOF to 1)),
            karte = Spielkarte(id = "aufbau", name = "Aufbau", hexagon = hexagon,
                gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }),
        )
        val ereignis = SpielEreignis.HauptbahnhofPlatziert(anna, KartenEcke(0, 0))
        val ablauf = SpielAblauf(basis)
        val stand = ablauf.ereignisAnwenden(ereignis).getOrThrow()
        assertEquals(Spielabschnitt.REGULAER, stand.spielabschnitt)
        assertEquals(basis.zugStatus?.zugId, stand.zugStatus?.zugId)
        assertEquals(stand, ablauf.phasenStartZustand)
        assertEquals(stand, SpielAblauf(basis, listOf(ereignis)).phasenStartZustand)
    }

    @Test
    fun jederSpielerHatBeidePhasenVorDemEinmaligenRundenwechsel() {
        val ablauf = SpielAblauf(start)
        fun schritt(aktion: SpielAktion): List<SpielEreignis> {
            val ergebnis = engine.anwenden(ablauf.zustand, aktion).getOrThrow()
            ergebnis.ereignisse.forEach { ablauf.ereignisAnwenden(it).getOrThrow() }
            assertEquals(ergebnis.zustand, ablauf.zustand)
            return ergebnis.ereignisse
        }

        schritt(SpielAktion.ProzugBeginnen(1))
        listOf(anna, bert, clara).forEachIndexed { index, spieler ->
            val zugId = index.toLong() + 1
            assertEquals(spieler, ablauf.zustand.aktiverSpieler)
            assertEquals(ZugPhase.Prozug, ablauf.zustand.zugStatus?.phase)
            assertEquals(1, ablauf.zustand.rundenzähler)
            assertTrue(engine.anwenden(ablauf.zustand, SpielAktion.ZugBeenden).isFailure)
            schritt(SpielAktion.ProzugAbschliessen(zugId))
            assertEquals(ZugPhase.Epizug, ablauf.zustand.zugStatus?.phase)
            assertEquals(zugId, ablauf.zustand.zugStatus?.zugId)
            assertEquals(spieler, ablauf.zustand.aktiverSpieler)
            val ende = schritt(SpielAktion.ZugBeenden)
            assertEquals(if (index == 2) 1 else 0, ende.count { it is SpielEreignis.RundeBegonnen })
            assertEquals(1, ende.count { it is SpielEreignis.PreisstandNachZugGespeichert })
        }
        assertEquals(2, ablauf.zustand.rundenzähler)
        assertEquals(anna, ablauf.zustand.aktiverSpieler)
        ablauf.ereignisAnwenden(SpielEreignis.SpielerAusgeschieden(bert, AusscheidensGrund.INSOLVENZ)).getOrThrow()
        schritt(SpielAktion.ProzugAbschliessen(4))
        schritt(SpielAktion.ZugBeenden)
        assertEquals(clara, ablauf.zustand.aktiverSpieler)
        assertEquals(2, ablauf.zustand.rundenzähler)
        schritt(SpielAktion.ProzugAbschliessen(5))
        schritt(SpielAktion.ZugBeenden)
        assertEquals(3, ablauf.zustand.rundenzähler)
        assertEquals(listOf(2, 3), ablauf.zustand.rundenwerte.map { it.runde })
        ablauf.integritaetPruefen().getOrThrow()
    }

    @Test
    fun bautNebenOffenenPflichtenUndVerarbeitetImEpizugEinmalJeUngenutztemFeld() {
        val hexagon = KartenHexagon(radius = 3)
        val haupt = KartenEcke(0, 0)
        val (alterBau, prozugBau, epizugBau) = angrenzendeFelder(haupt).filter { it in hexagon.felder() }.take(3)
        val brennerei = FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER)
        var stand = start.copy(karte = Spielkarte(
            id = "dualzug", name = "Dualzug", hexagon = hexagon,
            gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(
                ecken = listOf(EckBelegung(haupt, EckGebaeudeTyp.HAUPTBAHNHOF, anna)),
                felder = listOf(FeldBelegung(alterBau, brennerei)),
            ),
        ))
        fun schritt(aktion: SpielAktion) { stand = engine.anwenden(stand, aktion).getOrThrow().zustand }
        val bauen = SpielAktion.AnlageErrichten(anna, prozugBau, brennerei)
        val krieg = SpielAktion.KriegErklaeren(anna, bert)
        assertTrue(engine.anwenden(stand, bauen).isFailure)
        schritt(SpielAktion.ProzugBeginnen(1))
        assertTrue(engine.anwenden(stand.copy(dualzugRegelnAktiv = false), bauen).isFailure)
        assertTrue(engine.anwenden(stand, krieg).isFailure)
        assertTrue(bauen in engine.erlaubteAktionenVomTyp(stand, anna, SpielAktion.AnlageErrichten::class))
        schritt(bauen)
        assertTrue(engine.anwenden(stand, SpielAktion.ProzugAbschliessen(1)).isFailure)
        schritt(SpielAktion.VerwaltungsstandortVersorgen(1, haupt))
        val alterLauf = SpielAktion.VerarbeitungAusfuehren(1, alterBau)
        schritt(alterLauf)
        schritt(SpielAktion.ProzugAbschliessen(1))
        assertTrue(engine.pruefe(stand, krieg).isSuccess)
        assertTrue(engine.anwenden(stand, alterLauf).isFailure)
        schritt(SpielAktion.AnlageErrichten(anna, epizugBau, brennerei))
        val moeglich = AktionsAuswertung.wirtschaftsAktionen(stand, anna)
        for (bau in listOf(prozugBau, epizugBau)) {
            val lauf = SpielAktion.VerarbeitungAusfuehren(1, bau)
            assertTrue(lauf in moeglich)
            assertTrue(engine.anwenden(stand, lauf.copy(laeufe = 2)).isFailure)
            assertTrue(engine.anwenden(stand, lauf.copy(zugId = 2)).isFailure)
            schritt(lauf)
            assertTrue(engine.anwenden(stand, lauf).isFailure)
        }
        assertEquals(17, stand.spieler.first().rohstoffe[Rohstoff.LEHM])
        assertEquals(3, stand.zugStatus!!.prozug.produktionsBuchungen.sumOf { it.laeufe })
    }

    @Test
    fun neuGebauterBahnhofErhaeltSeinenErstenVersorgungspostenImFolgezug() {
        val hexagon = KartenHexagon(radius = 5)
        val haupt = KartenEcke(0, 0)
        val bahnhof = KartenEcke(8, 0)
        val schienen = (0..6 step 2).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it, 0), KartenEcke(it + 2, 0))) }
        val feld = angrenzendeFelder(bahnhof).maxBy { flaeche -> flaeche.ecken().sumOf { it.x } }
        var stand = start.copy(karte = Spielkarte(
            id = "neuer-bahnhof", name = "Neuer Bahnhof", hexagon = hexagon,
            gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(
                ecken = listOf(EckBelegung(haupt, EckGebaeudeTyp.HAUPTBAHNHOF, anna)),
                kanten = schienen,
            ),
        ))
        fun schritt(aktion: SpielAktion) { stand = engine.anwenden(stand, aktion).getOrThrow().zustand }
        schritt(SpielAktion.ProzugBeginnen(1))
        schritt(SpielAktion.EckGebaeudeBauen(anna, bahnhof, EckGebaeudeTyp.BAHNHOF))
        assertTrue(stand.zugStatus!!.prozug.verwaltungsVerpflichtungen.none { it.id.ecke == bahnhof })
        schritt(SpielAktion.VerwaltungsstandortVersorgen(1, haupt))
        schritt(SpielAktion.ProzugAbschliessen(1))
        schritt(SpielAktion.AnlageErrichten(anna, feld, FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER)))
        assertTrue(engine.anwenden(stand, SpielAktion.VerarbeitungAusfuehren(1, feld)).isFailure)
        schritt(SpielAktion.ZugBeenden)
        schritt(SpielAktion.ProzugAbschliessen(2))
        schritt(SpielAktion.ZugBeenden)
        schritt(SpielAktion.ProzugAbschliessen(3))
        schritt(SpielAktion.ZugBeenden)
        assertTrue(stand.zugStatus!!.prozug.verwaltungsVerpflichtungen.any { it.id.ecke == bahnhof })
        schritt(SpielAktion.VerwaltungsstandortVersorgen(4, bahnhof))
        schritt(SpielAktion.VerarbeitungAusfuehren(4, feld))
    }
}
