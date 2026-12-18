package de.teutonstudio.zentralbank.fachlogik.regelwerk

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.LagerAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.TransportAbschnitt
import de.teutonstudio.zentralbank.fachlogik.auswertung.WirtschaftsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class LagerwirtschaftTest {
    private val spieler = SpielerId("anna")
    private val gegner = SpielerId("bert")
    private val haupt = KartenEcke(0, 0)
    private val neben = KartenEcke(4, 0)
    private val feld = angrenzendeFelder(neben).first()
    private val weg = listOf(KartenKante.zwischen(haupt, KartenEcke(2, 0)), KartenKante.zwischen(KartenEcke(2, 0), neben))
    private val engine = StandardSpielEngine(automatischenProzugBeginnen = false)
    private val lagerTyp = FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER)

    @Test
    fun gleichTeureSchienenwegeVerwendenDieKleinereKartenkoordinate() {
        val ziel = KartenEcke(3, 2)
        val bevorzugt = KartenEcke(2, 0)
        val zweiterWeg = KartenEcke(1, 2)
        val erwarteteKanten = listOf(KartenKante.zwischen(haupt, bevorzugt), KartenKante.zwischen(bevorzugt, ziel))
        val alternative = listOf(KartenKante.zwischen(haupt, zweiterWeg), KartenKante.zwischen(zweiterWeg, ziel))
        val hexagon = KartenHexagon(radius = 4)
        val karte = Spielkarte(id = "gleichstand", name = "Gleichstand", hexagon = hexagon,
            gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(
                ecken = listOf(EckBelegung(haupt, EckGebaeudeTyp.HAUPTBAHNHOF, spieler),
                    EckBelegung(ziel, EckGebaeudeTyp.BAHNHOF, spieler)),
                kanten = (alternative + erwarteteKanten).map { KantenBelegung(it) },
            ))
        assertEquals(erwarteteKanten.map { TransportAbschnitt.Handelslinie(it) },
            KartenAuswertung.lagerTransportweg(karte, spieler, emptySet(), haupt, ziel))
    }

    @Test
    fun gemischterUeberschussPasstNachLagerbauInDerselbenPhase() {
        val start = stand(rohstoffe(Rohstoff.KOHLE to 50, Rohstoff.BRETTER to 37, Rohstoff.ZIEGEL to 3))
        val abschluss = SpielAktion.ProzugAbschliessen(1)
        assertFalse(engine.anwenden(start, abschluss).isSuccess)

        val bau = engine.anwenden(start, SpielAktion.AnlageErrichten(spieler, feld, lagerTyp)).getOrThrow()
        val fertig = engine.anwenden(bau.zustand, abschluss).getOrThrow()
        assertEquals(ZugPhase.Epizug, fertig.zustand.zugStatus?.phase)
        val lager = LagerAuswertung.lager(fertig.zustand, spieler)
        assertEquals(listOf(80, 5), lager.map { it.bestand.values.sum() })
        assertEquals(85, fertig.zustand.spieler.first().rohstoffe.values.sum())
        assertEquals(fertig.zustand, SpielAblauf(start, bau.ereignisse + fertig.ereignisse).zustand)
        assertEquals(fertig.zustand, Json.decodeFromString<SpielZustand>(Json.encodeToString(fertig.zustand)))
    }

    @Test
    fun nurGezaehlterUeberschussKannOhneExportmoeglichkeitEntsorgtWerden() {
        val start = stand(rohstoffe(Rohstoff.KOHLE to 80, Rohstoff.LEHM to 3))
        fun entsorgen(menge: Int) = SpielAktion.LagerAktion.UeberschussBehandeln(
            spieler, null, emptyMap(), rohstoffe(Rohstoff.LEHM to menge),
        )
        assertFalse(engine.anwenden(start, entsorgen(4)).isSuccess)
        val abgegeben = schritt(start, entsorgen(3))
        assertTrue(engine.anwenden(abgegeben, SpielAktion.ProzugAbschliessen(1)).isSuccess)
        assertFalse(Rohstoff.LEHM in abgegeben.spieler.first().rohstoffe)
    }

    @Test
    fun verlagerungBuchtBestandUndGebuehrAtomarUndPrueftDenWegErneut() {
        val start = stand(rohstoffe(Rohstoff.KOHLE to 20), epizug = true, mitLager = true)
        val mengen = rohstoffe(Rohstoff.KOHLE to 10)
        val von = KartenOrt.Ecke(haupt)
        val nach = KartenOrt.Feld(feld)
        val bericht = LagerAuswertung.verlagerung(start, spieler, von, nach, mengen).getOrThrow()
        assertEquals(2, bericht.schienen)
        assertEquals(Geld.cent(20), bericht.gebuehr)
        val aktion = SpielAktion.LagerAktion.Verlagern(spieler, von, nach, mengen, bericht.gebuehr)
        val ergebnis = engine.anwenden(start, aktion).getOrThrow()
        assertEquals(Geld.cent(20), ergebnis.zustand.bankkonto)
        assertEquals(listOf(10, 10), LagerAuswertung.lager(ergebnis.zustand, spieler).map { it.bestand[Rohstoff.KOHLE] })
        assertEquals(start.spieler.first().rohstoffe, ergebnis.zustand.spieler.first().rohstoffe)
        assertEquals(ergebnis.zustand, SpielAblauf(start, ergebnis.ereignisse).zustand)

        val karte = requireNotNull(start.karte)
        val unterbrochen = karte.copy(belegung = karte.belegung.copy(kanten =
            listOf(KantenBelegung(weg[0], zustand = BauwerkZustand.ZERSTOERT), KantenBelegung(weg[1]))))
        assertFalse(engine.anwenden(start.copy(karte = unterbrochen), aktion).isSuccess)
        assertFalse(engine.anwenden(start.copy(marktpreise = emptyMap()), aktion).isSuccess)
        assertFalse(engine.anwenden(start.copy(marktpreise = mapOf(Rohstoff.KOHLE to Geld.mark(11))), aktion).isSuccess)
    }

    @Test
    fun direktPluendernLeertEinLagerUndVerlaengertBelagerungEinmal() {
        val basis = stand(rohstoffe(Rohstoff.KOHLE to 10), epizug = true, mitLager = true)
        val karte = requireNotNull(basis.karte)
        val fremd = KartenEcke(-4, 0)
        val ecken = karte.belegung.ecken.map {
            if (it.position == neben) it.copy(besitzer = gegner, zustand = BauwerkZustand.BELAGERT) else it
        } + EckBelegung(fremd, EckGebaeudeTyp.HAUPTBAHNHOF, gegner)
        val lager = requireNotNull(basis.lagerwirtschaft)
        val start = basis.copy(
            karte = karte.copy(belegung = karte.belegung.copy(ecken = ecken)),
            lagerwirtschaft = lager.copy(gebaeude = lager.gebaeude.map {
                it.copy(besitzer = gegner, bestand = rohstoffe(Rohstoff.STAHL to 3))
            }),
            belagerungen = listOf(Belagerung(neben, gegner, mapOf(spieler to 1), 1, 0, spieler, 1)),
        )
        val plundern = SpielAktion.LagerAktion.Pluendern(spieler, neben, KartenOrt.Feld(feld), rohstoffe(Rohstoff.STAHL to 3))
        val danach = schritt(start, plundern)
        assertEquals(1, danach.belagerungen.single().zusatzRunden)
        assertEquals(3, danach.spieler.first().rohstoffe[Rohstoff.STAHL])
        assertTrue(danach.lagerwirtschaft!!.gebaeude.single().bestand.isEmpty())
        assertFalse(engine.anwenden(danach, plundern).isSuccess)
    }

    @Test
    fun wiederaufbauAktiviertNeutralesLagerNochVorBeuteabrechnung() {
        val basis = stand(rohstoffe(Rohstoff.KOHLE to 77, Rohstoff.ZIEGEL to 3), mitLager = true)
        val karte = requireNotNull(basis.karte)
        val lager = requireNotNull(basis.lagerwirtschaft)
        val start = basis.copy(
            karte = karte.copy(belegung = karte.belegung.copy(ecken = karte.belegung.ecken.map {
                if (it.position == neben) it.copy(besitzer = null, zustand = BauwerkZustand.ZERSTOERT) else it
            })),
            lagerwirtschaft = lager.copy(
                gebaeude = lager.gebaeude.map { it.copy(besitzer = null) },
                offeneBeute = listOf(Belagerungsbeute(spieler, neben, 1, rohstoffe(Rohstoff.STAHL to 15))),
            ),
        )
        val wiederaufgebaut = schritt(start, SpielAktion.VerwaltungsruineReparieren(spieler, neben))
        val ende = schritt(wiederaufgebaut, SpielAktion.ProzugAbschliessen(1))
        assertEquals(spieler, ende.lagerwirtschaft!!.gebaeude.single().besitzer)
        assertTrue(ende.lagerwirtschaft.offeneBeute.isEmpty())
        assertTrue(ende.lagerwirtschaft.beuteVerluste.isEmpty())
        assertEquals(15, ende.spieler.first().rohstoffe[Rohstoff.STAHL])
    }

    private fun stand(rohstoffe: Map<Rohstoff, Int>, epizug: Boolean = false, mitLager: Boolean = false): SpielZustand {
        val hexagon = KartenHexagon(radius = 5)
        return SpielZustand(
            zonenwirtschaftAktiv = true,
            lagerwirtschaft = Lagerwirtschaft(
                hauptbestaende = mapOf(spieler to rohstoffe, gegner to emptyMap()),
                gebaeude = if (mitLager) listOf(LagerGebaeude(feld, neben, spieler)) else emptyList(),
            ),
            spieler = listOf(Spieler(spieler, "Anna", rohstoffe = rohstoffe, geldkonto = Geld.mark(100)), Spieler(gegner, "Bert")),
            karte = Spielkarte(id = "lager-test", name = "Lager-Test", hexagon = hexagon,
                gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
                belegung = KartenBelegung(
                    ecken = listOf(EckBelegung(haupt, EckGebaeudeTyp.HAUPTBAHNHOF, spieler),
                        EckBelegung(neben, EckGebaeudeTyp.BAHNHOF, spieler)),
                    kanten = weg.map { KantenBelegung(it, erbautVon = spieler) },
                    felder = if (mitLager) listOf(FeldBelegung(feld, lagerTyp)) else emptyList(),
                )),
            aktiverSpieler = spieler,
            zugStatus = ZugStatus(1, spieler, if (epizug) ZugPhase.Epizug else ZugPhase.Prozug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = epizug)),
            rundenzähler = 1,
            marktpreise = mapOf(Rohstoff.KOHLE to Geld.mark(10)),
        )
    }

    private fun schritt(zustand: SpielZustand, aktion: SpielAktion) = engine.anwenden(zustand, aktion).getOrThrow().zustand
}
