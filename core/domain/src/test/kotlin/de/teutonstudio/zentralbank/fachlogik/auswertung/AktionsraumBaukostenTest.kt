package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class AktionsraumBaukostenTest {
    @Test fun bauaktionenEntsprechenUngefilterterEnginepruefungBeiAllenKostenstaenden() {
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val engine = StandardSpielEngine()
        for (mitWasser in listOf(false, true)) {
            val hexagon = KartenHexagon(radius = 3)
            val land = hexagon.felder().filterIndexed { i, _ -> !mitWasser || i % 4 != 0 }
                .map { GelaendeFeld(it, GelaendeTyp.EBENE) }
            val positionen = land.map { it.position }.toSet()
            val kanten = land.flatMap { it.position.kanten() }.distinct()
            val gleise = kanten.filter { angrenzendeFelder(it).all { f -> f in positionen } }.take(8)
            val ecken = land.flatMap { it.position.ecken() }.distinct()
            val hq = gleise.first().anfang
            val bahnhof = gleise.last().ende
            val hafen = ecken.first { it != hq && it != bahnhof }
            val karte = Spielkarte(id = "baukosten", name = "Baukosten", hexagon = hexagon, gelaendefelder = land,
                belegung = KartenBelegung(ecken = listOf(
                    EckBelegung(hq, EckGebaeudeTyp.HAUPTBAHNHOF, anna),
                    EckBelegung(bahnhof, EckGebaeudeTyp.BAHNHOF, anna),
                    EckBelegung(hafen, EckGebaeudeTyp.HAFEN, anna)), kanten = gleise.map(::KantenBelegung)))
            val kandidaten = buildList<SpielAktion> {
                ecken.forEach { e ->
                    add(SpielAktion.EckGebaeudeBauen(anna, e, EckGebaeudeTyp.BAHNHOF))
                    add(SpielAktion.EckGebaeudeBauen(anna, e, EckGebaeudeTyp.HAFEN))
                }
                add(SpielAktion.EckGebaeudeAufwerten(anna, bahnhof, EckGebaeudeTyp.GROSSBAHNHOF))
                add(SpielAktion.EckGebaeudeAufwerten(anna, hafen, EckGebaeudeTyp.GROSSHAFEN))
                kanten.forEach { k ->
                    add(SpielAktion.SchieneBauen(anna, k))
                    KriegsEinheitTyp.entries.forEach { add(SpielAktion.KriegsEinheitBauen(anna, it, k)) }
                }
                land.forEach { f -> BauteilTyp.entries.filter { it.art == BauteilArt.WIRTSCHAFTSREGION }.forEach {
                    add(SpielAktion.AnlageErrichten(anna, f.position, FeldAnlage.Wirtschaftsregion(it)))
                } }
            }
            val kostenStaende = listOf(emptyMap(), BauteilTyp.BAHNHOF.kosten, BauteilTyp.GROSSBAHNHOF.kosten,
                KriegsEinheitTyp.PANZER.bauKosten(), KriegsEinheitTyp.KRIEGSSCHIFF.bauKosten(),
                Rohstoff.entries.associateWith { 100 })
            for (rohstoffe in kostenStaende) {
                val zustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna", rohstoffe = rohstoffe,
                    bauteile = BauteilTyp.entries.associateWith { 5 }), Spieler(bernd, "Bernd")), karte = karte,
                    rundenzähler = 1, zugStatus = ZugStatus(1, anna, ZugPhase.Epizug,
                        ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
                val erwartet = kandidaten.distinct().filter { engine.pruefe(zustand, it).isSuccess }
                    .sortedBy(AktionsAuswertung::aktionsSchluessel)
                val gefunden = AktionsAuswertung.erlaubteAktionen(zustand, anna).aktionen.filter { it in kandidaten }
                assertEquals("Wasser=$mitWasser Rohstoffe=$rohstoffe", erwartet, gefunden)
            }
        }
    }

    @Test fun mindestabstandEntsprichtDerBisherigenBegrenztenBreitensuche() {
        val anna = SpielerId("Anna")
        val hexagon = KartenHexagon(radius = 4)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val positionen = land.map { it.position }.toSet()
        val gleise = land.flatMap { it.position.kanten() }.distinct()
            .filter { angrenzendeFelder(it).all { feld -> feld in positionen } }
        val bestehend = KartenEcke(0, 0)
        val ziele = gleise.flatMap { listOf(it.anfang, it.ende) }.distinct().filter { it != bestehend }
        for (zustand in BauwerkZustand.entries) {
            for (ziel in ziele) {
                val gleis = gleise.first { it.anfang == ziel || it.ende == ziel }
                val karte = Spielkarte(id = "abstand", name = "Abstand", hexagon = hexagon, gelaendefelder = land,
                    belegung = KartenBelegung(ecken = listOf(EckBelegung(bestehend, EckGebaeudeTyp.BAHNHOF,
                        if (zustand == BauwerkZustand.ZERSTOERT) null else anna, zustand)),
                        kanten = listOf(KantenBelegung(gleis))))
                val start = SpielZustand(spieler = listOf(Spieler(anna, "Anna",
                    rohstoffe = Rohstoff.entries.associateWith { 100 })), karte = karte, rundenzähler = 1,
                    zugStatus = ZugStatus(1, anna, ZugPhase.Epizug, ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
                val erwartet = kantenAbstand(ziel, bestehend, maximal = 2) == null
                val gebaut = runCatching { de.teutonstudio.zentralbank.fachlogik.regelwerk.KartenRegelwerk.eckGebaeudeBauen(start,
                    de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.EckGebaeudeGebaut(anna, ziel, EckGebaeudeTyp.BAHNHOF)) }
                assertEquals("$ziel neben $zustand: ${gebaut.exceptionOrNull()?.message}", erwartet, gebaut.isSuccess)
                if (!erwartet) assertTrue(gebaut.exceptionOrNull()?.message.orEmpty().contains("mindestens drei Kanten"))
            }
        }
    }

    @Test fun gebundenerPrueferBehaeltGueltigeUndUngueltigeAusgangszustaendeGetrennt() {
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val engine = StandardSpielEngine()
        val start = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(bernd, "Bernd")))
        val kaputt = start.copy(spieler = listOf(Spieler(anna, "Anna"), Spieler(anna, "Doppelte ID")))
        val aktionen = listOf(SpielAktion.ProzugBeginnen(1), SpielAktion.ZugBeenden,
            SpielAktion.SpielerStilSetzen(anna, SpielerStil.AGGRESSIV),
            SpielAktion.EckGebaeudeBauen(anna, KartenEcke(0, 0), EckGebaeudeTyp.BAHNHOF))
        val pruefeAlt = engine.aktionsPruefer(start)
        val pruefeKaputt = engine.aktionsPruefer(kaputt)
        val begonnen = engine.anwenden(start, SpielAktion.ProzugBeginnen(1)).getOrThrow().zustand
        val pruefeNeu = engine.aktionsPruefer(begonnen)
        for ((snapshot, pruefe) in listOf(start to pruefeAlt, kaputt to pruefeKaputt, begonnen to pruefeNeu, start to pruefeAlt)) {
            aktionen.forEach { aktion ->
                val erwartet = engine.pruefe(snapshot, aktion)
                val bekommen = pruefe(aktion)
                assertEquals(erwartet.isSuccess, bekommen.isSuccess)
                assertEquals(erwartet.exceptionOrNull()?.javaClass, bekommen.exceptionOrNull()?.javaClass)
                assertEquals(erwartet.exceptionOrNull()?.message, bekommen.exceptionOrNull()?.message)
            }
        }
    }
}
