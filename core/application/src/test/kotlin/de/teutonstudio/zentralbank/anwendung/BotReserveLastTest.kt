package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class BotReserveLastTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")
    private class ZaehlFelder(private val daten: List<FeldBelegung>) : AbstractList<FeldBelegung>() {
        var gelesen = 0L
        override val size get() = daten.size
        override fun get(index: Int): FeldBelegung { gelesen++; return daten[index] }
    }
    private fun fixture(): Pair<SpielZustand, ZaehlFelder> {
        val hexagon = KartenHexagon(radius = 32)
        val land = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val anlagen = ZaehlFelder(land.take(600).map { FeldBelegung(it.position, FeldAnlage.Abbaueinheit(Rohstoff.NAHRUNG)) })
        val karte = Spielkarte(id = "reserve-last", name = "Reserve", hexagon = hexagon, gelaendefelder = land,
            // Ein echter erreichbarer Ausbauplatz begruendet die Baureserve;
            // die 600 entfernten Anlagen messen weiterhin wiederholte Lesungen.
            belegung = KartenBelegung(felder = anlagen, ecken = listOf(EckBelegung(KartenEcke(0,0), EckGebaeudeTyp.HAUPTBAHNHOF, anna))))
        return SpielZustand(spieler = listOf(Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.BRETTER to 1000)), Spieler(bert, "Bert")),
            karte = karte, rundenzähler = 1, zugStatus = ZugStatus(1, anna, ZugPhase.Epizug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true))) to anlagen
    }

    @Test fun tausendAblehnungenBehaltenEntscheidungOhneUnnoetigeAnlagenauswertung() {
        val (basis, felder) = fixture()
        val angebote = List(1000) { i -> HandelsAngebot(HandelsAngebotId(i.toLong()), bert, anna,
            angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to 1), erstelltInZug = 1, erstelltInRunde = 1) }
        val s = basis.copy(handelsAngebote = angebote)
        val aktionen = angebote.map { SpielAktion.HandelsangebotAblehnen(anna, it.id) }.reversed()
        val erwartet = aktionen.minBy(AktionsAuswertung::aktionsSchluessel)
        felder.gelesen = 0
        lateinit var entscheidung: BotEntscheidung
        val dauer = measureNanoTime { entscheidung = requireNotNull(BotStrategie().entscheiden(s, anna, aktionen)) }
        assertEquals(erwartet, entscheidung.aktion)
        assertEquals("Das Angebot erfüllt meine Bedarfs- und Preisbedingungen nicht.", entscheidung.begruendung)
        assertEquals(600, s.karte!!.belegung.felder.size)
        println("BOT_RESERVE_UNBENOETIGT land=6144 anlagen=600 kandidaten=1000 anlagenlesungen=${felder.gelesen} dauer_ms=${dauer / 1e6}")
        assertEquals("Ablehnungen brauchen weder Bauplanung noch Rohstoffreserve", 0L, felder.gelesen)
    }

    @Test fun benoetigteReserveBleibtBeiAusschluessenUndNeuenSnapshotsKorrekt() {
        val (basis, felder) = fixture()
        val strategie = BotStrategie()
        assertTrue(strategie.reserve(basis, anna).getOrDefault(Rohstoff.BRETTER, 0) > 0)
        val ohneBedarf = basis.copy(karte = basis.karte!!.copy(belegung = basis.karte!!.belegung.copy(ecken = emptyList())))
        val knapper = basis.copy(spieler = basis.spieler.map { if (it.id == anna) it.copy(rohstoffe = mapOf(Rohstoff.BRETTER to 10)) else it })
        var mitBedarf: SpielAktion? = null
        var ohneBedarfEntscheidung: SpielAktion? = null
        for ((index, s) in listOf(basis, ohneBedarf, knapper).withIndex()) {
            val bestand = s.spieler.first().rohstoffe.getValue(Rohstoff.BRETTER)
            val aktionen = (1..bestand).map { menge -> SpielAktion.HandelsangebotErstellen(anna, bert,
                angeboteneRohstoffe = mapOf(Rohstoff.BRETTER to menge), geforderterGeldbetrag = Geld.mark(1)) }
            felder.gelesen = 0
            val reserve = strategie.reserve(s, anna).getOrDefault(Rohstoff.BRETTER, 0)
            val einmal = felder.gelesen
            val sicher = aktionen.filter { bestand - it.angeboteneRohstoffe.getValue(Rohstoff.BRETTER) >= reserve }
                .sortedBy(AktionsAuswertung::aktionsSchluessel)
            for (ausgeschlossen in listOf(emptySet(), setOf(AktionsAuswertung.aktionsSchluessel(sicher.first())))) {
                val erwartet = sicher.first { AktionsAuswertung.aktionsSchluessel(it) !in ausgeschlossen }
                felder.gelesen = 0
                lateinit var erhalten: BotEntscheidung
                val dauer = measureNanoTime { erhalten = requireNotNull(strategie.entscheiden(s, anna, aktionen, ausgeschlossen)) }
                assertEquals(erwartet, erhalten.aktion)
                assertEquals("Überschuss zum berechneten Preis anbieten.", erhalten.begruendung)
                println("BOT_RESERVE_BENOETIGT snapshot=$index kandidaten=${aktionen.size} ausgeschlossen=${ausgeschlossen.size} einmal_lesungen=$einmal anlagenlesungen=${felder.gelesen} dauer_ms=${dauer / 1e6}")
                assertTrue(einmal > 0)
                assertEquals("Die Reserve nur einmal pro Entscheidung ermitteln", einmal, felder.gelesen)
                if (ausgeschlossen.isEmpty()) {
                    if (index == 0) mitBedarf = erhalten.aktion
                    if (index == 1) ohneBedarfEntscheidung = erhalten.aktion
                }
            }
        }
        assertNotEquals(mitBedarf, ohneBedarfEntscheidung)
        assertEquals(1000, basis.spieler.first().rohstoffe[Rohstoff.BRETTER])
    }
}
