package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.daten.zuordnung.alsSchnellstartSpiel
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler as FachSpieler

internal const val TESTSPIEL_RUNDE = 7

internal fun erstelleTestSpielstand(): Pair<Spiel, GespeichertesSpiel> {
    val start = SpielZustand(
        dualzugRegelnAktiv = true,
        spieler = testSpielerNamen.mapIndexed { index, name ->
            FachSpieler(
                SpielerId(name), name,
                farbe = SpielerFarbe.entries[index],
                geldkonto = Geld.mark(180L + index * 30),
                rohstoffe = Rohstoff.entries.associateWith { 16 + (index + it.ordinal) % 4 * 3 } +
                    mapOf(Rohstoff.NAHRUNG to 36, Rohstoff.KOHLE to 50) +
                    (if (testreiche[index].endbahnhof == EckGebaeudeTyp.HAFEN)
                        mapOf(Rohstoff.SCHWEROEL to 36) else emptyMap()),
                bauteile = mapOf(BauteilTyp.HAUPTBAHNHOF to 1,
                    BauteilTyp.EISENBAHNLINIE to testreiche[index].schienenweg.lastIndex,
                    BauteilTyp.valueOf(testreiche[index].endbahnhof.name) to 1,
                    BauteilTyp.VIEHHOF to 1, BauteilTyp.GESCHAEFTSBANK to 1,
                ) + testreiche[index].wirtschaft.associateWith { 1 },
            )
        },
        karte = testSpielKarte,
        rundenzähler = 1,
        leitzins = Basispunkte.prozent(2),
        warenkorb = Rohstoff.entries.associateWith { 1 },
        marktpreise = Rohstoff.entries.associateWith { Geld.mark(5L + it.ordinal) },
        zonenwirtschaftAktiv = true,
        bankUndOffshoreRegelnAktiv = true,
    ).neuesRegelprofil()
    val spiel = start.alsSchnellstartSpiel()
    spiel.beginneNaechsteRunde(2f)
    val tabelleSpieler = spiel.spielerListe.associateBy { SpielerId(it.name) }
    val sitzung = SpielSitzung(start)
    val ereignisse = mutableListOf<SpielEreignis>()
    var stand = sitzung.vorschauZustand

    fun buche(aktion: SpielAktion) {
        val schritt = sitzung.planungsAktionAnwenden(aktion).getOrElse { fehler ->
            error("Testspiel, Runde ${stand.rundenzähler}, ${stand.aktiverSpieler?.wert}, $aktion: ${fehler.message}")
        }
        schritt.ereignisse.flatMap { e ->
            if (e is SpielEreignis.ZugplanGebucht) e.posten.map { it.ereignis } else listOf(e)
        }.forEach { ereignis ->
            ereignis.alsTestspielHandel(tabelleSpieler)?.let(spiel::fuegeHandelZurAktuellenRundeHinzu)
        }
        ereignisse += schritt.ereignisse
        stand = schritt.zustand
        if (spiel.aktuelleRunde - 1 < stand.rundenzähler) {
            spiel.beginneNaechsteRunde(stand.leitzins.wert / 100f)
        }
    }

    for (runde in 1 until TESTSPIEL_RUNDE) {
        for ((index, spieler) in start.spieler.withIndex()) {
            val reich = testreiche[index]
            check(stand.rundenzähler == runde && stand.aktiverSpieler == spieler.id)
            AktionsAuswertung.erlaubteAktionenVomTyp(stand, spieler.id, SpielAktion.VerarbeitungAusfuehren::class)
                .aktionen.firstOrNull()?.let(::buche)

            val rohstoff = Rohstoff.entries[(runde + index * 2) % Rohstoff.entries.size]
            val partner = start.spieler[(index + 1) % start.spieler.size]
            val menge = 1 + (runde + index) % 3
            val preis = Geld.mark((6L + rohstoff.ordinal + (runde * (index + 1)) % 5) * menge)
            buche(SpielAktion.RohstoffHandeln(partner.id, spieler.id, rohstoff, menge, preis))
            if (reich.endbahnhof == EckGebaeudeTyp.HAFEN) {
                val art = if ((runde + index) % 2 == 0) AussenhandelsArt.IMPORT else AussenhandelsArt.EXPORT
                val ware = if (art == AussenhandelsArt.IMPORT) Rohstoff.KOHLE else Rohstoff.BRETTER
                val gesamtpreis = AussenhandelsAuswertung.gesamtpreis(stand, spieler.id, ware, menge, art)
                buche(SpielAktion.MitAuslandHandeln(spieler.id, ware, menge, gesamtpreis, art))
            }
            if ((runde == 1 && index < 3) || (runde == 4 && index >= 3)) {
                val grenzeInMark = MarktAuswertung.spielerMarktwert(stand, spieler.id).cent / 1_000
                val nennwert = Geld.mark(minOf(25L + index * 5, grenzeInMark))
                val zeichen = "Testspiel · ${spieler.name}".take(24)
                buche(SpielAktion.AnleiheEmittieren(spieler.id, nennwert, maxOf(800, stand.leitzins.wert), 2 + index,
                    zeichnung = AnleiheZeichnung(zeichen, AnleiheUnterschriften(zeichen, AnleiheUnterschriften.BANK))))
            }
            if (runde == 2) {
                val upgrade = if (reich.endbahnhof == EckGebaeudeTyp.HAFEN) EckGebaeudeTyp.GROSSHAFEN else EckGebaeudeTyp.GROSSBAHNHOF
                buche(SpielAktion.EckGebaeudeAufwerten(spieler.id, reich.schienenweg.last(), upgrade))
            }
            if (runde == 3 && index < 3) {
                val kante = KartenKante.zwischen(reich.schienenweg[0], reich.schienenweg[1])
                buche(SpielAktion.KriegsEinheitBauen(spieler.id, KriegsEinheitTyp.PANZER, kante))
            }
            if (runde == 5 && index == 0) {
                buche(SpielAktion.KriegErklaeren(spieler.id, start.spieler[2].id))
            }
            buche(SpielAktion.ZugBeenden)
        }
    }
    return spiel to GespeichertesSpiel(id = -1L, startzustand = start, ereignisse = ereignisse.toList())
}

private fun SpielEreignis.alsTestspielHandel(spieler: Map<SpielerId, Spieler>): Handel? = when (this) {
    is SpielEreignis.RohstoffHandel -> RohstoffHandel(
        spieler.getValue(verkaeufer), spieler.getValue(kaeufer), preis.alsTestspielGeld(), menge, rohstoff.zuRohstoffe(),
    )
    is SpielEreignis.AuslandsHandel -> {
        val partner = spieler.getValue(this.spieler)
        val (von, an) = if (art == AussenhandelsArt.IMPORT) Ausland to partner else partner to Ausland
        RohstoffHandel(von, an, preis.alsTestspielGeld(), menge, rohstoff.zuRohstoffe())
    }
    is SpielEreignis.AnleiheEmittiert -> {
        val emittent = spieler.getValue(anleihe.emittent)
        val zinssumme = AnleihenAuswertung.zinszahlung(anleihe)
        Anleihenhandel(emittent, Geschäftsbank, Anleihe(emittent,
            anleihe.nennwert.alsTestspielGeld(), zinssumme.alsTestspielGeld(), anleihe.laufzeitRunden), erloes.alsTestspielGeld(),
            unterschriften, anleihe.emittentenZeichen)
    }
    else -> null
}

private fun Geld.alsTestspielGeld(): Zahlungsmittel = ((cent + 50) / 100).toInt().toZahlungsmittel()
