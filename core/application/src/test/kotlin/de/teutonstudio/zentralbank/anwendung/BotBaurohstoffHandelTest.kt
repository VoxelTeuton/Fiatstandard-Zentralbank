package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotBaurohstoffHandelTest {
    private val bot = SpielerId("bot")
    private val mensch = SpielerId("mensch")
    private fun start(): SpielZustand {
        val hex = KartenHexagon(radius=3)
        return SpielZustand(spieler = listOf(
            Spieler(bot,"Bot",steuerung=SpielerSteuerung.BOT, geldkonto=Geld.mark(100),
                rohstoffe=mapOf(Rohstoff.NAHRUNG to 30,Rohstoff.KOHLE to 30,Rohstoff.BRETTER to 3,Rohstoff.LEHM to 3)),
            Spieler(mensch,"Lieferant",geldkonto=Geld.mark(100),rohstoffe=mapOf(Rohstoff.ZIEGEL to 5))),
            rundenzähler=1, aktiverSpieler=bot,
            zugStatus=ZugStatus(1,bot,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(formatVersion=3,id="bauhandel",name="Bauhandel",hexagon=hex,
                gelaendefelder=hex.felder().mapIndexed { i,f -> GelaendeFeld(f,if(i==0) GelaendeTyp.WALD else GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(KartenEcke(0,0),EckGebaeudeTyp.HAUPTBAHNHOF,bot)))))
    }

    @Test fun einzelmengenKaufangeboteSindBezahlbarUndFuerAlleRohstoffeLegal() {
        val s = start().neuesRegelprofil()
        val engine = StandardSpielEngine(false)
        val angebote = AktionsAuswertung.erlaubteAktionen(s,bot).aktionen.filterIsInstance<SpielAktion.HandelsangebotErstellen>()
            .filter { it.geforderteRohstoffe.size == 1 && it.geforderteRohstoffe.values.single() == 1 }
        assertEquals(Rohstoff.entries.toSet(), angebote.flatMap { it.geforderteRohstoffe.keys }.toSet())
        for (a in angebote) {
            assertTrue(a.angebotenerGeldbetrag <= s.spieler.first().geldkonto)
            engine.anwenden(s,a).getOrThrow()
        }
        val arm = s.copy(spieler=s.spieler.map { if(it.id==bot) it.copy(geldkonto=Geld.cent(1)) else it })
        assertTrue(AktionsAuswertung.erlaubteAktionen(arm,bot).aktionen.filterIsInstance<SpielAktion.HandelsangebotErstellen>()
            .none { it.geforderteRohstoffe.isNotEmpty() && it.angebotenerGeldbetrag > Geld.cent(1) })
        val offen = engine.anwenden(s,angebote.first()).getOrThrow().zustand
        val anzahl = AktionsAuswertung.erlaubteAktionen(offen,bot).aktionen.count { it == angebote.first() }
        assertEquals("Ein identisches offenes Angebot nicht erneut erzeugen",0,anzahl)
    }

    @Test fun koordinatorBeschafftZiegelBautUndProduziertStattNurAngeboteZuBewerten() {
        for (profil in BotProfil.entries) pruefeLieferung(profil,false)
    }

    @Test fun koordinatorBeschafftLehmUndVerbrauchtDieEinsatzreserveProduktiv() {
        for (profil in BotProfil.entries) pruefeLieferung(profil,true)
    }

    private fun pruefeLieferung(profil: BotProfil, einsatz: Boolean) {
            val ware=if(einsatz) Rohstoff.LEHM else Rohstoff.ZIEGEL
            val start = start().let { s -> s.copy(spieler=s.spieler.map {
                if(it.id==bot) it.copy(botProfil=profil,rohstoffe=if(einsatz) it.rohstoffe+(Rohstoff.LEHM to 0) else it.rohstoffe)
                else it.copy(rohstoffe=mapOf(ware to 5))
            },karte=if(einsatz) s.karte!!.copy(belegung=s.karte!!.belegung.copy(felder=listOf(
                FeldBelegung(angrenzendeFelder(KartenEcke(0,0)).first(),FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER))))) else s.karte) }
            val sitzung=SpielSitzung(start)
            val bots=BotKoordinator(sitzung)
            var gekauft=0
            var schritte=0
            fun fertig() = sitzung.zustand.karte!!.belegung.felder.any { it.anlage==FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER) } &&
                sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.ZIEGEL,0)>=2
            while (!fertig() && schritte++ < 120) {
                val angebot = sitzung.zustand.handelsAngebote.firstOrNull { it.status == HandelsAngebotStatus.OFFEN &&
                    it.anbieter == bot && it.empfaenger == mensch && it.geforderteRohstoffe.keys == setOf(ware) }
                if (angebot != null) {
                    // Der Lieferant antwortet, solange das direkte Angebot noch gilt.
                    assertEquals(bot, sitzung.zustand.aktiverSpieler)
                    sitzung.aktionAnwenden(SpielAktion.HandelsangebotAnnehmen(mensch, angebot.id)).getOrThrow()
                    gekauft += angebot.geforderteRohstoffe.getValue(ware)
                } else if (sitzung.zustand.aktiverSpieler == bot) {
                    assertTrue("$profil: ${sitzung.botFortschritt.meldung}", bots.schritt())
                } else {
                    val zug = requireNotNull(sitzung.zustand.zugStatus)
                    sitzung.aktionAnwenden(when {
                        !zug.prozug.begonnen -> SpielAktion.ProzugBeginnen(zug.zugId)
                        zug.phase == ZugPhase.Prozug -> SpielAktion.ProzugAbschliessen(zug.zugId)
                        else -> SpielAktion.ZugBeenden
                    }).getOrThrow()
                }
            }
            assertTrue("$profil nach $schritte Schritten: ${sitzung.botFortschritt.meldung}",fertig())
            assertTrue(gekauft>=2)
            assertTrue(sitzung.zustand.spieler.first().rohstoffe.getOrDefault(Rohstoff.LEHM,0)<3)
            assertTrue(sitzung.fachEreignisse.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis.VerarbeitungAusgefuehrt>()
                .sumOf { it.laeufe }>=2)
            assertEquals(sitzung.zustand,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
            assertFalse(sitzung.botFortschritt.pausiert)
            println("BOT_BAUHANDEL ware=$ware profil=$profil schritte=$schritte runde=${sitzung.zustand.rundenzähler} gekauft=$gekauft produktiv=true")
    }
}
