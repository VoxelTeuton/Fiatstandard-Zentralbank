package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.WirtschaftsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.gitterAbstand
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.start.erstelleStandardSpiel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BotStartVerteilungTest {
    @Test fun gleichwertigeRegionMitMehrPlatzSchlaegtDenNahenUndDenRohstoffarmenStandort() {
        val mensch = Spieler(SpielerId("m"), "Mensch")
        val bot = Spieler(SpielerId("b"), "Bot", steuerung = SpielerSteuerung.BOT)
        val nah = KartenEcke(8, 0)
        val mittel = KartenEcke(24, 0)
        val fern = KartenEcke(42, 0)
        val gebiete = listOf(nah, mittel).map { angrenzendeFelder(it).toList() }
        val kohle = gebiete.map { it[0] }
        val wald = gebiete.map { it[1] }
        val hexagon = KartenHexagon(radius = 23)
        val karte = Spielkarte(
            id = "startabstand", name = "Zwei gleichwertige Abbaugebiete", hexagon = hexagon,
            gelaendefelder = hexagon.felder().map { feld ->
                GelaendeFeld(feld, when (feld) {
                    in kohle -> GelaendeTyp.GEBIRGE
                    in wald -> GelaendeTyp.WALD
                    else -> GelaendeTyp.EBENE
                })
            },
            vorkommen = kohle.map { RohstoffVorkommen(it, VorkommensArt.KOHLE) },
        )
        val start = SpielZustand(
            spieler = listOf(mensch, bot), karte = karte, spielabschnitt = Spielabschnitt.RUNDE_NULL,
            rundeNullRestbestand = listOf(mensch, bot).associate { it.id to mapOf(BauteilTyp.HAUPTBAHNHOF to 1) },
            rundeNullFreieWirtschaftseinheiten = mapOf(bot.id to 3),
        ).neuesRegelprofil()
        val engine = StandardSpielEngine(false)
        val stand = engine.anwenden(start, SpielAktion.HauptbahnhofPlatzieren(mensch.id, KartenEcke(0, 0)))
            .getOrThrow().zustand
        fun waehle(vararg orte: KartenEcke): BotEntscheidung {
            val auswahl = orte.map { SpielAktion.HauptbahnhofPlatzieren(bot.id, it) }
            return requireNotNull(BotStrategie().entscheiden(stand, bot.id, auswahl))
        }
        val plan = waehle(nah, mittel, fern)
        assertEquals(SpielAktion.HauptbahnhofPlatzieren(bot.id, mittel), plan.aktion)
        assertEquals(plan, waehle(fern, mittel, nah))
        // Bei knapper Versorgung darf der Bot nah am Menschen gründen.
        assertEquals(SpielAktion.HauptbahnhofPlatzieren(bot.id, nah), waehle(nah, fern).aktion)
        val ende = (listOf(plan.aktion) + plan.folgePlan).fold(stand) { s, a -> engine.anwenden(s, a).getOrThrow().zustand }
        assertEquals(Spielabschnitt.REGULAER, ende.spielabschnitt)
        assertEquals(mapOf(Rohstoff.FLEISCH to 3, Rohstoff.WOLLE to 3, Rohstoff.KOHLE to 3),
            KartenAuswertung.abbauErtrag(requireNotNull(ende.karte), bot.id))
        assertEquals(BauteilTyp.METZGER, KartenAuswertung.verarbeitungsStandorte(ende.karte!!, bot.id).single().typ)
    }

    @Test fun botErgaenztFeldUndWindmuehleMitEinemBaecker() {
        val bot = Spieler(SpielerId("b"), "Bot", steuerung = SpielerSteuerung.BOT)
        val hbf = KartenEcke(0, 0)
        val innen = angrenzendeFelder(hbf)
        val karte = Spielkarte(id = "brot", name = "Brot", hexagon = KartenHexagon(radius = 2), nahrungskette = true,
            gelaendefelder = innen.map { GelaendeFeld(it, if (it == innen[0]) GelaendeTyp.GEBIRGE else GelaendeTyp.EBENE) },
            vorkommen = listOf(RohstoffVorkommen(innen[0], VorkommensArt.KOHLE)),
            belegung = KartenBelegung(
                ecken = listOf(EckBelegung(hbf, EckGebaeudeTyp.HAUPTBAHNHOF, bot.id)),
                felder = listOf(BauteilTyp.KOHLEMINE, BauteilTyp.ACKERBAU, BauteilTyp.WINDMUEHLE).mapIndexed { i, typ ->
                    FeldBelegung(innen[i], FeldAnlage.Wirtschaftsregion(typ))
                }))
        val s = SpielZustand(spieler = listOf(Spieler(SpielerId("a"), "Anna"), bot), aktiverSpieler = bot.id,
            karte = karte, zonenwirtschaftAktiv = true, lagerwirtschaft = Lagerwirtschaft(),
            spielabschnitt = Spielabschnitt.RUNDE_NULL, rundeNullRestbestand = mapOf(bot.id to emptyMap()),
            rundeNullFreieWirtschaftseinheiten = mapOf(bot.id to 1)).neuesRegelprofil()
        val bauten = innen.drop(3).flatMap { feld ->
            listOf(BauteilTyp.ACKERBAU, BauteilTyp.BAECKER, BauteilTyp.VIEHHOF).map { typ ->
                SpielAktion.AnlageErrichten(bot.id, feld, FeldAnlage.Wirtschaftsregion(typ))
            }
        }
        val bau = BotStartPlaner().planen(s, bot, bauten)!!.aktion as SpielAktion.AnlageErrichten
        assertEquals(FeldAnlage.Wirtschaftsregion(BauteilTyp.BAECKER), bau.anlage)
        val ende = StandardSpielEngine(false).anwenden(s, bau).getOrThrow().zustand
        assertEquals(3, WirtschaftsAuswertung.versorgungsErtrag(ende, bot.id)[Rohstoff.NAHRUNG])
    }

    @Test fun siebenBotsVerteilenSichAufDenKontinentenUndDeckenDenVerwaltungsbedarf() {
        val kompakt = startabstaende("amerika-1-kompakt")
        for (familie in listOf("amerika", "globus", "eurasien-afrika")) {
            val abstaende = startabstaende("$familie-5-kontinental")
            // Bei voller Besetzung soll auch das letzte Paar noch Platz haben.
            assertTrue("$familie, nächstes Paar $abstaende", abstaende.min() >= 6)
            assertTrue("$familie, alle Paare $abstaende", abstaende.average() >= 1.5 * kompakt.average())
        }
    }

    private fun startabstaende(datei: String): List<Long> {
        val basis = erstelleStandardSpiel(List(7) { "Bot $it" })
        val start = basis.copy(
            karte = KartenRessourcen.vorlage("$datei.json").alsSpielkarte(),
            spieler = basis.spieler.map { it.copy(steuerung = SpielerSteuerung.BOT) },
        ).neuesRegelprofil()
        val sitzung = SpielSitzung(start)
        val bots = BotKoordinator(sitzung)
        val ecken = start.spieler.map { spieler ->
            val bestand = start.rundeNullRestbestand?.get(spieler.id).orEmpty().values.sum()
            val freie = start.rundeNullFreieWirtschaftseinheiten.getValue(spieler.id)
            repeat(bestand + freie) {
                val ok = bots.schritt()
                assertTrue("$datei, ${spieler.name} · ${sitzung.botFortschritt.meldung}", ok)
            }
            // Direkt nach dem Aufbau prüfen, ohne spätere Anlagen anderer Spieler.
            val k = requireNotNull(sitzung.zustand.karte)
            val hbf = KartenAuswertung.verwaltungsStandorte(k, spieler.id).single()
            val ertrag = WirtschaftsAuswertung.versorgungsErtrag(sitzung.zustand, spieler.id)
            assertTrue("$datei, ${spieler.name} · Ertrag $ertrag, Bedarf ${hbf.bedarf}",
                hbf.bedarf.all { (art, menge) -> ertrag.getOrDefault(art, 0) >= menge })
            hbf.ecke
        }
        assertEquals(Spielabschnitt.REGULAER, sitzung.zustand.spielabschnitt)
        return ecken.flatMapIndexed { i, ecke -> ecken.drop(i + 1).map { ecke.gitterAbstand(it) } }
            .also { println("$datei · Minimum ${it.min()}, Mittel ${it.average()}, Maximum ${it.max()}") }
    }
}
