package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.daten.zuordnung.zuGeld
import de.teutonstudio.zentralbank.schnittstelle.domain.zuSpielerFinanzverlaufMitLegacyFallback
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class SchuldenProjektionLastTest {
    @Test fun zweitausendAnleihenUndProjektionsrundenEntsprechenAllenEinzelschulden() {
        val personen = List(7) { Spieler("Spieler $it", MutableList(2) { emptyMap<Bauteil, Int>() },
            MutableList(2) { emptyMap<Wirtschaftsregionen, Int>() }) }
        val anleihen = List(2000) { index ->
            val kredit = Anleihe(personen[index % 7], (1000 + index).toZahlungsmittel(),
                (index % 11).toZahlungsmittel(), 1 + index)
            Anleihenhandel(kredit.schuldiger, if (index % 2 == 0) Geschäftsbank else personen[(index + 1) % 7], kredit, kredit.sondervermögen)
        }
        val spiel = Spiel(MutableList(2) { Runde(it, 2f) }, personen,
            inflationsziel = Triple(2f, 1f, 3f),
            handel = Handelsregister(mutableListOf(anleihen.toSet(), emptySet())), konflikt = Kriegsregister())
        fun referenz(nurBank: Boolean): Pair<List<Map<Spieler, Zahlungsmittel>>, List<Map<Spieler, Zahlungsmittel>>> {
            val kapital = mutableListOf<Map<Spieler, Zahlungsmittel>>()
            val zinsen = mutableListOf<Map<Spieler, Zahlungsmittel>>()
            for (runde in 2..2001) {
                val k = personen.associateWith { Zahlungsmittel() }.toMutableMap()
                val z = personen.associateWith { Zahlungsmittel() }.toMutableMap()
                for (handel in anleihen) {
                    val kredit = handel.anleihe
                    if ((!nurBank || handel.erwerber == Geschäftsbank) && runde < kredit.faelligkeitsrunde(0)) {
                        val schuldner = kredit.schuldiger as Spieler
                        k[schuldner] = k.getValue(schuldner) + kredit.sondervermögen
                        z[schuldner] = z.getValue(schuldner) + kredit.unvermögen *
                            (kredit.faelligkeitsrunde(0) - runde - 1).coerceAtLeast(0)
                    }
                }
                kapital += k
                zinsen += z
            }
            return kapital to zinsen
        }
        fun kombiniert(werte: Pair<List<Map<Spieler, Zahlungsmittel>>, List<Map<Spieler, Zahlungsmittel>>>) =
            werte.first.zip(werte.second) { k, z -> personen.associateWith { k.getValue(it) + z.getValue(it) } }
        val referenz = referenz(false)
        val erwartet = kombiniert(referenz)
        val bankErwartet = kombiniert(referenz(true))
        var erhalten = emptyList<Map<Spieler, Zahlungsmittel>>()
        val dauer = measureNanoTime { erhalten = spiel.spielerKombinierteSchuldenMitProjektion }
        assertEquals(erwartet, erhalten.drop(2))
        assertEquals(referenz.first, spiel.spielerSchuldenMitProjektion.drop(2))
        assertEquals(referenz.second, spiel.spielerZinsschuldenMitProjektion.drop(2))
        assertEquals(spiel.spielerKombinierteSchulden, erhalten.take(2))
        assertEquals(bankErwartet, spiel.spielerKombinierteBankschuldenMitProjektion.drop(2))
        assertEquals(erhalten.map { runde -> runde.values.fold(Zahlungsmittel()) { summe, wert -> summe + wert } },
            spiel.globaleKombinierteSchuldenMitProjektion)
        var bankKonto = Zahlungsmittel()
        val bankReferenz = (0..2001).map { runde ->
            if (runde > 0) bankKonto += anleihen.asSequence().filter {
                it.erwerber == Geschäftsbank && runde < it.anleihe.faelligkeitsrunde(0)
            }.fold(Zahlungsmittel()) { summe, handel -> summe + handel.anleihe.unvermögen }
            bankKonto
        }
        assertEquals(bankReferenz, spiel.bankZinsgewinneMitProjektion)
        val diagrammStart = System.nanoTime()
        val diagramm = emptyList<SpielZustand>().zuSpielerFinanzverlaufMitLegacyFallback(spiel)
        val diagrammDauer = (System.nanoTime() - diagrammStart) / 1e6
        assertEquals(2002, diagramm.size)
        assertEquals((0..2001).toList(), diagramm.map { it.runde })
        fun fachwerte(werte: List<Map<Spieler, Zahlungsmittel>>) = werte.map { stand ->
            stand.mapKeys { SpielerId(it.key.name) }.mapValues { it.value.zuGeld() }
        }
        assertEquals(fachwerte(erwartet), diagramm.drop(2).map { it.schulden })
        assertEquals(fachwerte(bankErwartet), diagramm.drop(2).map { it.bankschulden })
        assertEquals(bankReferenz.map { it.zuGeld() }, diagramm.map { it.bankkonto })
        println("SCHULDEN_DIAGRAMM_DATEN runden=${diagramm.size} spieler=7 dauer_ms=$diagrammDauer")
        println("SCHULDEN_PROJEKTION anleihen=2000 projektionsrunden=2000 spieler=7 kombiniert_ms=${dauer / 1e6}")
    }

    @Test fun spaetereEmissionenFaelligkeitenUndGlaeubigerwechselBleibenExakt() {
        val anna = Spieler("Anna", emptyMap())
        val bernd = Spieler("Bernd", emptyMap())
        val vergangen = Anleihe(anna, 50.toZahlungsmittel(), 2.toZahlungsmittel(), 2)
        val lang = Anleihe(anna, 100.toZahlungsmittel(), 7.toZahlungsmittel(), 6)
        val bank = Anleihe(anna, 200.toZahlungsmittel(), 5.toZahlungsmittel(), 3)
        val register = Handelsregister(mutableListOf(
            setOf(Anleihenhandel(anna, Geschäftsbank, vergangen, vergangen.sondervermögen)),
            setOf(Anleihenhandel(anna, Geschäftsbank, lang, lang.sondervermögen)),
            setOf(Anleihenhandel(Geschäftsbank, bernd, lang, 99.toZahlungsmittel())),
            setOf(Anleihenhandel(anna, Geschäftsbank, bank, bank.sondervermögen)),
        ))
        val spiel = Spiel(MutableList(4) { Runde(it, 2f) }, listOf(anna, bernd),
            inflationsziel = Triple(2f, 1f, 3f), handel = register, konflikt = Kriegsregister())
        fun annaWerte(daten: List<Map<Spieler, Zahlungsmittel>>) = daten.drop(4).map { it.getValue(anna).toIntOderNull() }
        assertEquals(listOf(300, 300, 300, 100, 0), annaWerte(spiel.spielerSchuldenMitProjektion))
        assertEquals(listOf(31, 19, 7, 0, 0), annaWerte(spiel.spielerZinsschuldenMitProjektion))
        val alterBankverlauf = spiel.spielerKombinierteBankschuldenMitProjektion
        assertEquals(listOf(210, 205, 200, 0, 0), annaWerte(alterBankverlauf))
        assertEquals(listOf(0, 2, 4, 4, 9, 14, 19, 19, 19),
            spiel.bankZinsgewinneMitProjektion.map { it.toIntOderNull() })
        val gesamt = spiel.spielerKombinierteSchuldenMitProjektion
        spiel.aktualisiereAktivenSpieler(bernd.name)
        assertEquals(gesamt, spiel.spielerKombinierteSchuldenMitProjektion)
        spiel.fuegeHandelZurAktuellenRundeHinzu(Anleihenhandel(bernd, Geschäftsbank, lang, 97.toZahlungsmittel()))
        assertEquals(listOf(0, 2, 4, 11, 23, 35, 47, 54, 54),
            spiel.bankZinsgewinneMitProjektion.map { it.toIntOderNull() })
        assertEquals(listOf(331, 319, 307, 100, 0), annaWerte(spiel.spielerKombinierteBankschuldenMitProjektion))
        assertEquals(listOf(210, 205, 200, 0, 0), annaWerte(alterBankverlauf))
        assertEquals(gesamt, spiel.spielerKombinierteSchuldenMitProjektion)
    }

    @Test fun grosseBetrageNegativeKuponsUndLeereProjektionVerlierenKeineGenauigkeit() {
        val anna = Spieler("Anna", emptyMap())
        val kapital = Zahlungsmittel(rohBetrag = listOf(123, 456, 789, 321, 654, 987))
        val kupon = -Zahlungsmittel(rohBetrag = listOf(456, 789, 123, 654))
        val kredit = Anleihe(anna, kapital, kupon, 8)
        val spiel = Spiel(mutableListOf(Runde(0, 2f)), listOf(anna),
            inflationsziel = Triple(2f, 1f, 3f),
            handel = Handelsregister(setOf(Anleihenhandel(anna, Geschäftsbank, kredit, kapital))), konflikt = Kriegsregister())
        for (runde in 1..9) {
            val k = if (runde < 9) kapital else Zahlungsmittel()
            val z = if (runde < 9) kupon * (8 - runde) else Zahlungsmittel()
            assertEquals(k, spiel.spielerSchuldenMitProjektion[runde].getValue(anna))
            assertEquals(z, spiel.spielerZinsschuldenMitProjektion[runde].getValue(anna))
            assertEquals(k + z, spiel.spielerKombinierteSchuldenMitProjektion[runde].getValue(anna))
            assertEquals(kupon * minOf(runde, 8), spiel.bankZinsgewinneMitProjektion[runde])
        }
        val leer = Spiel(mutableListOf(Runde(0, 2f)), listOf(anna),
            inflationsziel = Triple(2f, 1f, 3f), handel = Handelsregister(setOf(RohstoffHandel(anna, Ausland, 1.toZahlungsmittel(), 1, Rohstoffe.BRETTER))), konflikt = Kriegsregister())
        assertEquals(leer.spielerSchulden, leer.spielerSchuldenMitProjektion)
        assertEquals(leer.spielerZinsschulden, leer.spielerZinsschuldenMitProjektion)
        assertEquals(leer.spielerKombinierteSchulden, leer.spielerKombinierteSchuldenMitProjektion)
    }

}
