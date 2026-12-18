package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class TypisierteAktionsAuswahlTest {
    @Test
    fun anlagenauswahlEntsprichtDemBauAufFreienUndBelegtenFeldern() {
        val anna = SpielerId("anna")
        val karte = de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
            .vorlage("europa-1-kompakt.json").alsSpielkarte()
        val feld = karte.gelaendefelder.first { !karte.istTeichfeld(it.position) }.position
        val belegt = karte.copy(belegung = KartenBelegung(
            felder = listOf(FeldBelegung(feld, FeldAnlage.Geschaeftsbank)),
        ))
        val spieler = Spieler(anna, "Anna", rohstoffe = mapOf(Rohstoff.BRETTER to 3, Rohstoff.ZIEGEL to 2))
        val s = SpielZustand(
            spieler = listOf(spieler),
            karte = belegt,
            zugStatus = ZugStatus(1L, anna, ZugPhase.Epizug, ProzugStatus(
                begonnen = true, erfolgreichAbgeschlossen = true,
            )),
        )
        val engine = StandardSpielEngine()
        val moeglich = karte.gelaendefelder.flatMap { gelaende ->
            BauteilTyp.entries.filter { it.art == BauteilArt.WIRTSCHAFTSREGION }
                .map { SpielAktion.AnlageErrichten(anna, gelaende.position, FeldAnlage.Wirtschaftsregion(it)) }
        }
        val zugelassen = moeglich.filter { engine.anwenden(s, it).isSuccess }
        assertTrue(zugelassen.isNotEmpty())
        assertEquals(
            zugelassen.sortedBy(AktionsAuswertung::aktionsSchluessel),
            engine.erlaubteAktionenVomTyp(s, anna, SpielAktion.AnlageErrichten::class),
        )
        assertTrue(engine.erlaubteAktionenVomTyp(
            s.copy(spieler = listOf(spieler.copy(rohstoffe = mapOf(Rohstoff.BRETTER to 3)))),
            anna, SpielAktion.AnlageErrichten::class,
        ).isEmpty())
    }

    @Test fun typbezogeneAuswahlEntsprichtVollstaendigGefiltertemAktionsraum() {
        val anna = SpielerId("anna")
        val bert = SpielerId("bert")
        val hexagon = KartenHexagon(radius = 2)
        val land = hexagon.felder().take(5).map { GelaendeFeld(it, GelaendeTyp.EBENE) }
        val grund = Spielkarte(id = "typen", name = "Typen", hexagon = hexagon, gelaendefelder = land)
        val start = land.first().position.kanten().first()
        val schiff = hexagon.felder().flatMap { it.kanten() }.first { grund.istBefahrbar(KriegsEinheitTyp.KRIEGSSCHIFF, it) }
        val einheiten = List(3) { KriegsEinheitBelegung("a-$it", KriegsEinheitTyp.PANZER, anna, ort = KartenOrt.Kante(start)) } +
            KriegsEinheitBelegung("s", KriegsEinheitTyp.KRIEGSSCHIFF, anna, ort = KartenOrt.Kante(schiff))
        val karte = grund.copy(belegung = KartenBelegung(kriegseinheiten = einheiten))
        val basis = SpielZustand(spieler = listOf(Spieler(anna, "Anna", geldkonto = Geld.mark(1000),
            rohstoffe = Rohstoff.entries.associateWith { 20 }), Spieler(bert, "Bert")), karte = karte,
            rundenzähler = 1, zugStatus = ZugStatus(1, anna, ZugPhase.Epizug,
                ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true)))
        val engine = StandardSpielEngine()
        val zusaetzlicheTypen = setOf(SpielAktion.EckGebaeudeBauen::class, SpielAktion.EckGebaeudeAufwerten::class,
            SpielAktion.SchieneBauen::class, SpielAktion.BelegungAbreissen::class, SpielAktion.AnlageErrichten::class,
            SpielAktion.SeewegEinrichten::class, SpielAktion.SeewegEntfernen::class, SpielAktion.KriegsEinheitBauen::class,
            SpielAktion.KriegsEinheitEinsetzen::class, SpielAktion.KriegsEinheitBewegen::class, SpielAktion.KriegsEinheitenBewegen::class,
            SpielAktion.VerwaltungsruineReparieren::class, SpielAktion.VerwaltungsruineAbreissen::class,
            SpielAktion.AnleiheFreiwilligZurueckkaufen::class)
        var gruppen = false
        for (zustand in listOf(basis, basis.copy(zugStatus = ZugStatus(1, anna, ZugPhase.Prozug)),
            basis.copy(spielabschnitt = Spielabschnitt.RUNDE_NULL))) for (spieler in listOf(anna, bert)) {
            val alle = engine.erlaubteAktionen(zustand, spieler)
            gruppen = gruppen || alle.any { it is SpielAktion.KriegsEinheitenBewegen }
            for (typ in alle.map { it::class }.toSet() + zusaetzlicheTypen) {
                val erwartet = alle.filter { it::class == typ }
                assertEquals("${zustand.spielabschnitt} ${zustand.zugStatus?.phase} $spieler $typ", erwartet,
                    engine.erlaubteAktionenVomTyp(zustand, spieler, typ))
            }
        }
        assertTrue("Die Referenz muss echte Gruppenbewegungen enthalten", gruppen)
        assertTrue(engine.erlaubteAktionenVomTyp(basis.copy(ausgeschiedeneSpieler = setOf(anna)), anna,
            SpielAktion.KriegsEinheitenBewegen::class).isEmpty())
    }
}
