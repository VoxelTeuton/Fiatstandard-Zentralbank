package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import org.junit.Assert.assertEquals
import org.junit.Test

class MarktAuswertungTest {
    private val anna = SpielerId("Anna")
    private val zustand = SpielZustand(
        spieler = listOf(
            Spieler(
                id = anna,
                name = "Anna",
                bauteile = mapOf(BauteilTyp.BAHNHOF to 2),
            ),
        ),
        marktpreise = mapOf(
            Rohstoff.BRETTER to Geld.mark(1),
            Rohstoff.ZIEGEL to Geld.mark(2),
            Rohstoff.STAHL to Geld.mark(3),
        ),
    )

    @Test
    fun ermitteltAktuellenPreisUndVerwendetNullFuerFehlendenPreis() {
        assertEquals(Geld.mark(1), MarktAuswertung.aktuellerPreis(zustand, Rohstoff.BRETTER))
        assertEquals(null, MarktAuswertung.aktuellerPreis(zustand, Rohstoff.KOHLE))
    }

    @Test
    fun lagerwertSummiertDieMengenZumJeweiligenMarktpreisInCent() {
        val preise = mapOf(Rohstoff.BRETTER to Geld.cent(125), Rohstoff.STAHL to Geld.cent(302))
        val waren = mapOf(Rohstoff.BRETTER to 3, Rohstoff.STAHL to 2, Rohstoff.KOHLE to 0)
        assertEquals(SachwertBewertung(Geld.cent(979), emptySet()), MarktAuswertung.lagerBewertung(waren, preise))
        assertEquals(SachwertBewertung(Geld.NULL, emptySet()), MarktAuswertung.lagerBewertung(emptyMap(), preise))
    }

    @Test
    fun lagerwertKennzeichnetFehlendeUndNochNichtFestgestelltePreise() {
        val waren = mapOf(Rohstoff.BRETTER to 4, Rohstoff.STAHL to 1, Rohstoff.KOHLE to 2)
        val preise = mapOf(Rohstoff.BRETTER to Geld.cent(251), Rohstoff.KOHLE to Geld.NULL)
        assertEquals(SachwertBewertung(Geld.cent(1004), setOf(Rohstoff.STAHL, Rohstoff.KOHLE)),
            MarktAuswertung.lagerBewertung(waren, preise))
        assertEquals(SachwertBewertung(Geld.NULL, waren.keys), MarktAuswertung.lagerBewertung(waren, emptyMap()))
    }

    @Test
    fun bewertetBauteileUndSpielerAusRohstoffpreisen() {
        assertEquals(
            Geld.mark(9),
            MarktAuswertung.bauteilMarktwert(zustand, BauteilTyp.BAHNHOF),
        )
        assertEquals(Geld.NULL, MarktAuswertung.spielerMarktwert(zustand, anna))
    }
}
