package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigInteger

class AnleihenAktionsBedarfTest {
    private val anna = SpielerId("Anna")
    private val bernd = SpielerId("Bernd")
    private val engine = StandardSpielEngine()

    private fun istAnleihe(aktion: SpielAktion) = aktion is SpielAktion.AnleiheEmittieren ||
        aktion is SpielAktion.AnleiheAufstocken || aktion is SpielAktion.AnleiheFreiwilligZurueckkaufen

    // Bisherige eager Kandidatenbildung, danach unveränderte Einzel-Engineprüfung.
    private fun referenz(zustand: SpielZustand): List<SpielAktion> {
        val fehlbetrag = ProzugAuswertung.plan(zustand)?.fehlendesGeld?.centWert ?: BigInteger.ZERO
        val kandidaten = buildSet {
            add(Geld.mark(10).centWert)
            val grenze = MarktAuswertung.spielerMarktwert(zustand, anna).geteiltDurch(10)
            if (grenze > Geld.NULL) add(grenze.centWert)
            if (fehlbetrag > BigInteger.ZERO) add(((fehlbetrag + 99L.toBigInteger()) / 100L.toBigInteger()) * 100L.toBigInteger())
            zustand.anleihen.values.filter { it.emittent == anna }.forEach { add(it.nennwert.centWert + Geld.mark(10).centWert) }
        }.filter { it > BigInteger.ZERO }.sorted()
        val zahlungsplan = if (zustand.zugStatus?.phase == ZugPhase.Prozug) ZahlungsfaehigkeitsAuswertung.plan(zustand, anna) else null
        return buildList<SpielAktion> {
            if ((zahlungsplan?.anleiheMoeglich ?: true) && AnleihenAuswertung.freieGeschaeftsbankPlaetze(zustand, anna) > 0) {
                kandidaten.forEach { add(SpielAktion.AnleiheEmittieren(anna, Geld.cent(it), zustand.leitzins.wert, 3)) }
            }
            zustand.anleihen.values.filter { it.emittent == anna }.sortedBy { it.id.wert }.forEach { alt ->
                add(SpielAktion.AnleiheFreiwilligZurueckkaufen(anna, alt.id, alt.nennwert))
                if (zahlungsplan?.aufstockungMoeglich ?: true) add(SpielAktion.AnleiheAufstocken(anna, alt.id,
                    MarktAuswertung.spielerMarktwert(zustand, anna).geteiltDurch(10),
                    maxOf(zustand.leitzins.wert, alt.zinsBasispunkte), maxOf(1, alt.laufzeitRunden)))
            }
        }.distinct().sortedBy(AktionsAuswertung::aktionsSchluessel).filter { engine.pruefe(zustand, it).isSuccess }
    }

    private fun start(bank: Boolean, anleihen: List<Anleihe>, bankBesitz: Boolean, preise: Boolean): SpielZustand {
        val feld = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
        val karte = Spielkarte(id = "bedarf", name = "Bedarf", hexagon = KartenHexagon(radius = 3),
            gelaendefelder = listOf(GelaendeFeld(feld, GelaendeTyp.EBENE)), belegung = KartenBelegung(
                ecken = listOf(EckBelegung(feld.ecken().first(), EckGebaeudeTyp.HAUPTBAHNHOF, anna)),
                felder = if (bank) listOf(FeldBelegung(feld, FeldAnlage.Geschaeftsbank)) else emptyList()))
        return SpielZustand(spieler = listOf(Spieler(anna, "Anna", geldkonto = Geld.mark(100)),
            Spieler(bernd, "Bernd", geldkonto = Geld.mark(100), anleihen = if (bankBesitz) emptyList() else anleihen.map { it.id })),
            karte = karte, anleihen = anleihen.associateBy { it.id }, bankAnleihen = if (bankBesitz) anleihen.map { it.id } else emptyList(),
            marktpreise = if (preise) Rohstoff.entries.associateWith { Geld.mark(100) } else emptyMap(),
            rundenzähler = 1, zugStatus = ZugStatus(1, anna, ZugPhase.Epizug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
    }

    @Test fun bankplaetzePreiseUndBestehendeAnleihenBehaltenAlleAktionen() {
        var mitEmission = false
        var mitAufstockung = false
        var mitRueckkauf = false
        for (bank in listOf(false, true)) for (anzahl in listOf(0, 1, 5))
            for (bankBesitz in listOf(false, true)) for (preise in listOf(false, true)) {
                val anleihen = List(anzahl) { Anleihe(AnleiheId("a$it"), anna, Geld.mark(it + 1L), 100, 3) }
                val zustand = start(bank, anleihen, bankBesitz, preise)
                val erwartet = referenz(zustand)
                val bekommen = AktionsAuswertung.erlaubteAktionen(zustand, anna).aktionen.filter(::istAnleihe)
                assertEquals("Bank=$bank Anzahl=$anzahl Bankbesitz=$bankBesitz Preise=$preise", erwartet, bekommen)
                mitEmission = mitEmission || bekommen.any { it is SpielAktion.AnleiheEmittieren }
                mitAufstockung = mitAufstockung || bekommen.any { it is SpielAktion.AnleiheAufstocken }
                mitRueckkauf = mitRueckkauf || bekommen.any { it is SpielAktion.AnleiheFreiwilligZurueckkaufen }
            }
        assertTrue(mitEmission)
        assertTrue(mitAufstockung)
        assertTrue(mitRueckkauf)
    }

    @Test fun prozugRettungBehaeltAufgerundetenFehlbetragUndFolgendeSnapshots() {
        val schuld = Anleihe(AnleiheId("schuld"), anna, Geld.mark(20), 100, 3, zinsbetrag = Geld.cent(1234))
        val basis = start(true, listOf(schuld), false, true)
        val zug = ZugStatus(1, anna, ZugPhase.Prozug, ProzugStatus(begonnen = true,
            verbindlichkeiten = listOf(FaelligeVerbindlichkeit(VerbindlichkeitId(schuld.id, 1, VerbindlichkeitArt.UNVERMOEGEN),
                anna, KontoId.Spieler(bernd), Geld.cent(1234)))))
        val knapp = basis.copy(spieler = basis.spieler.map { if (it.id == anna) it.copy(geldkonto = Geld.NULL) else it }, zugStatus = zug)
        val vorher = AktionsAuswertung.erlaubteAktionen(knapp, anna).aktionen.filter(::istAnleihe)
        assertEquals(referenz(knapp), vorher)
        assertTrue(vorher.any { it is SpielAktion.AnleiheEmittieren && it.nennwert == Geld.mark(13) })
        val gedeckt = knapp.copy(spieler = basis.spieler)
        assertEquals(referenz(gedeckt), AktionsAuswertung.erlaubteAktionen(gedeckt, anna).aktionen.filter(::istAnleihe))
        assertEquals(vorher, AktionsAuswertung.erlaubteAktionen(knapp, anna).aktionen.filter(::istAnleihe))
    }
}
