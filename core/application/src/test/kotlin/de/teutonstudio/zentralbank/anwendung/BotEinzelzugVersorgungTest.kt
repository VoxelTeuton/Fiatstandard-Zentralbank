package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.WirtschaftsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotEinzelzugVersorgungTest {
    private val bot = SpielerId("Bot")
    private val mensch = SpielerId("Mensch")
    private val hbf = KartenEcke(0, 0)
    private val innen = angrenzendeFelder(hbf)
    private val strategie = BotStrategie()

    // Feste Startwirtschaft wie in der Tabletpartie, auf einem kleinen Kartenausschnitt.
    private fun start(profil: BotProfil = BotProfil.VORSICHTIG): SpielZustand {
        val hex = KartenHexagon(radius = 9)
        val aussen = hex.felder().filter { it !in innen && it.ecken().any { e -> e.x == 2 && e.y == 0 } }
        val wald = listOf(innen[0], aussen[0])
        val lehm = listOf(innen[1], aussen[1])
        val bestand = rohstoffe(Rohstoff.NAHRUNG to 10, Rohstoff.KOHLE to 10, Rohstoff.BRETTER to 4,
            Rohstoff.ZIEGEL to 2, Rohstoff.LEHM to 3, Rohstoff.STAHL to 2, Rohstoff.EISEN to 3)
        val karte = Spielkarte(formatVersion = 5, id = "aufbau", name = "Aufbau", hexagon = hex,
            gelaendefelder = hex.felder().map { GelaendeFeld(it, when (it) {
                in wald -> GelaendeTyp.WALD
                in lehm, innen[2] -> GelaendeTyp.GEBIRGE
                else -> GelaendeTyp.EBENE
            }) },
            vorkommen = lehm.map { RohstoffVorkommen(it, VorkommensArt.LEHM) } +
                RohstoffVorkommen(innen[2], VorkommensArt.KOHLE),
            belegung = KartenBelegung(
                ecken = listOf(EckBelegung(hbf, EckGebaeudeTyp.HAUPTBAHNHOF, bot),
                    EckBelegung(KartenEcke(-16, 0), EckGebaeudeTyp.HAUPTBAHNHOF, mensch)),
                felder = wald.mapIndexed { i, feld -> FeldBelegung(feld, FeldAnlage.Wirtschaftsregion(if (i == 0) BauteilTyp.FOERSTER else BauteilTyp.SCHREINER)) } +
                    lehm.map { FeldBelegung(it, FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE)) }))
        return SpielZustand(spieler = listOf(
            Spieler(bot, bot.wert, steuerung = SpielerSteuerung.BOT, botProfil = profil,
                geldkonto = Geld.mark(100), rohstoffe = bestand),
            Spieler(mensch, mensch.wert, geldkonto = Geld.mark(100),
                rohstoffe = rohstoffe(Rohstoff.NAHRUNG to 15, Rohstoff.KOHLE to 15))),
            karte = karte, rundenzähler = 1, aktiverSpieler = bot,
            zonenwirtschaftAktiv = true, lagerwirtschaft = Lagerwirtschaft(),
            marktpreise = Rohstoff.entries.associateWith { Geld.mark(1) }).neuesRegelprofil()
    }

    @Test fun beiFestemStartHatEinStandortMitEinerBedarfsdeckendenMineVorrang() {
        val links = KartenEcke(-8, 0)
        val rechts = KartenEcke(8, 0)
        val hex = KartenHexagon(radius = 10)
        val ringe = listOf(links, rechts).map { angrenzendeFelder(it) }
        val wald = ringe.flatMap { it.take(2) }
        val lehm = ringe.flatMap { it.drop(2).take(2) }
        // Beide Gebiete liefern mindestens drei Kohle, links aber erst mit zwei Minen.
        val aussen = angrenzendeFelder(KartenEcke(-10, 0)).filter { it !in ringe.first() }
        val kohle = aussen.take(2) + ringe.last()[4]
        val karte = Spielkarte(formatVersion = 5, id = "kohle", name = "Kohle", hexagon = hex,
            gelaendefelder = hex.felder().map { GelaendeFeld(it, when (it) {
                in wald -> GelaendeTyp.WALD
                in lehm, in kohle -> GelaendeTyp.GEBIRGE
                else -> GelaendeTyp.EBENE
            }) },
            vorkommen = lehm.map { RohstoffVorkommen(it, VorkommensArt.LEHM) } +
                kohle.map { RohstoffVorkommen(it, VorkommensArt.KOHLE) })
        val rest = mapOf(BauteilTyp.HAUPTBAHNHOF to 1, BauteilTyp.FOERSTER to 2, BauteilTyp.LEHMINE to 2)
        val s = SpielZustand(spieler = start().spieler, karte = karte, spielabschnitt = Spielabschnitt.RUNDE_NULL,
            rundeNullRestbestand = mapOf(bot to rest, mensch to rest)).neuesRegelprofil()
        val optionen = listOf(links, rechts).map { SpielAktion.HauptbahnhofPlatzieren(bot, it) }
        assertEquals(optionen.last(), strategie.entscheiden(s, bot, optionen)?.aktion)
    }

    @Test fun vorratBisZurEigenversorgungWirdWederVerkauftNochZusaetzlichBestellt() {
        val s = SpielSitzung(start()).vorschauZustand
        val reserve = strategie.reserve(s, bot)
        for (r in listOf(Rohstoff.NAHRUNG, Rohstoff.KOHLE)) {
            assertEquals(7, s.frei(bot).rohstoffe[r])
            assertEquals(7, reserve[r])
            val verkauf = SpielAktion.HandelsangebotErstellen(bot, mensch, angeboteneRohstoffe = mapOf(r to 1),
                geforderterGeldbetrag = Geld.mark(1))
            val kauf = SpielAktion.HandelsangebotErstellen(bot, mensch, geforderteRohstoffe = mapOf(r to 1),
                angebotenerGeldbetrag = Geld.mark(1))
            assertEquals(SpielAktion.ZugBeenden, strategie.entscheiden(s, bot, listOf(verkauf, kauf, SpielAktion.ZugBeenden))?.aktion)
        }
    }

    @Test fun nachAblehnungKeineWeitereMengeDerselbenWareImSelbenZug() {
        val sitzung = SpielSitzung(start())
        val angebot = SpielAktion.HandelsangebotErstellen(bot, mensch, angeboteneRohstoffe = mapOf(Rohstoff.LEHM to 1),
            geforderterGeldbetrag = Geld.mark(1), kuerzel = "B")
        sitzung.planungsAktionAnwenden(angebot).getOrThrow()
        val id = sitzung.zustand.handelsAngebote.single().id
        sitzung.botHandel(SpielAktion.HandelsangebotAblehnen(mensch, id)).getOrThrow()
        val erneut = angebot.copy(angeboteneRohstoffe = mapOf(Rohstoff.LEHM to 2), geforderterGeldbetrag = Geld.mark(2))
        val aktion = strategie.entscheiden(sitzung.vorschauZustand, bot, listOf(erneut, SpielAktion.ZugBeenden))?.aktion
        assertEquals(angebot.copy(empfaenger = null, kuerzel = ""), aktion)
    }

    @Test fun einFreiwilligerVerkaufProMenschUndZugBevorzugtDenGroesstenUeberschuss() {
        val sitzung = SpielSitzung(start())
        val lehm = SpielAktion.HandelsangebotErstellen(bot, mensch, angeboteneRohstoffe = mapOf(Rohstoff.LEHM to 1),
            geforderterGeldbetrag = Geld.mark(1))
        val eisen = lehm.copy(angeboteneRohstoffe = mapOf(Rohstoff.EISEN to 1))
        val aktionen = listOf(eisen, lehm, SpielAktion.ZugBeenden)
        assertEquals(lehm, strategie.entscheiden(sitzung.vorschauZustand, bot, aktionen)?.aktion)
        sitzung.planungsAktionAnwenden(lehm.copy(kuerzel = "B")).getOrThrow()
        val id = sitzung.zustand.handelsAngebote.single().id
        sitzung.botHandel(SpielAktion.HandelsangebotAnnehmen(mensch, id, kuerzel = "M")).getOrThrow()
        assertEquals(SpielAktion.ZugBeenden, strategie.entscheiden(sitzung.vorschauZustand, bot, aktionen)?.aktion)
        repeat(2) { sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow() }
        assertEquals(lehm, strategie.entscheiden(sitzung.vorschauZustand, bot, aktionen)?.aktion)
    }

    @Test fun alleProfileVersorgenSichTrotzEinesKaeufersDerJedenVerkaufAnnimmt() {
        for (profil in BotProfil.entries) {
            val sitzung = SpielSitzung(start(profil))
            val bots = BotKoordinator(sitzung)
            repeat(4) {
                var schritte = 0
                while (sitzung.zustand.aktiverSpieler == bot && schritte++ < 64) {
                    val ok = bots.schritt(interaktiv = true)
                    assertTrue("$profil · ${sitzung.botFortschritt.meldung}", ok)
                    val id = sitzung.botFortschritt.handelsblatt ?: continue
                    val a = sitzung.vorschauZustand.handelsAngebote.single { it.id == id }
                    val antwort = if (a.angeboteneRohstoffe.isNotEmpty())
                        SpielAktion.HandelsangebotAnnehmen(mensch, id, kuerzel = "M")
                    else SpielAktion.HandelsangebotAblehnen(mensch, id)
                    sitzung.botHandel(antwort).getOrThrow()
                }
                assertEquals(mensch, sitzung.zustand.aktiverSpieler)
                assertTrue(sitzung.zustand.ausgeschiedeneSpieler.isEmpty())
                sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
            }
            val s = sitzung.zustand
            val ertrag = WirtschaftsAuswertung.versorgungsErtrag(s, bot)
            assertTrue(KartenAuswertung.verarbeitungsStandorte(s.karte!!, bot).any { it.typ == BauteilTyp.ZIEGELBRENNER })
            for (r in listOf(Rohstoff.KOHLE, Rohstoff.NAHRUNG)) {
                val bedarf = KartenAuswertung.verwaltungsStandorte(s.karte!!, bot).sumOf { it.bedarf.getOrDefault(r, 0) }
                assertTrue("$profil · $ertrag", ertrag.getOrDefault(r, 0) >= bedarf)
                assertEquals(0, strategie.grundReserve(s, bot).getOrDefault(r, 0))
            }
        }
    }
}
