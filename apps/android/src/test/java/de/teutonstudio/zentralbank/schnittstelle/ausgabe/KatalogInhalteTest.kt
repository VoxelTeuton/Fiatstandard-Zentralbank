package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.spielbrett.SpielbrettModellAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KatalogInhalteTest {
    @Test
    fun katalogeDeckenAlleGebaeudeUndEinheitenAb() {
        val wirtschaft = KatalogBereich.WIRTSCHAFT.eintraege()
        assertEquals(
            BauteilTyp.entries.filter { it.art == BauteilArt.WIRTSCHAFTSREGION }.map { it.name }.toSet() + "BOHRINSEL",
            wirtschaft.map { it.id }.toSet(),
        )
        assertEquals(
            BauteilTyp.entries.filter { it.art != BauteilArt.WIRTSCHAFTSREGION }.map { it.name }.toSet(),
            KatalogBereich.INFRASTRUKTUR.eintraege().map { it.id }.toSet(),
        )
        assertEquals(
            KriegsEinheitTyp.entries.map { it.name }.toSet() + setOf("BELAGERUNG", "WIRTSCHAFTSTRENNUNG"),
            KatalogBereich.MILITAER.eintraege().map { it.id }.toSet(),
        )
        assertEquals(de.teutonstudio.zentralbank.R.drawable.wirtschaftseinheit_bohrinsel,
            wirtschaft.single { it.id == "BOHRINSEL" }.symbol)
        for (bereich in KatalogBereich.entries) {
            val eintraege = bereich.eintraege()
            assertEquals(eintraege.size, eintraege.distinctBy { it.id }.size)
            assertTrue(eintraege.all { (it.symbol != null) xor (it.piktogramm != null) })
        }
    }

    @Test
    fun katalogVerwendetDiePassendenSpielbrettModelle() {
        val erwartet = BauteilTyp.entries.associate { it.name to SpielbrettModellAsset.fuerBauteil(it) } +
            mapOf(
                "BOHRINSEL" to SpielbrettModellAsset.BOHRINSEL,
                "PANZER" to SpielbrettModellAsset.PANZER,
                "KRIEGSSCHIFF" to SpielbrettModellAsset.KRIEGSSCHIFF,
                "BELAGERUNG" to null,
                "WIRTSCHAFTSTRENNUNG" to null,
            ) + Rohstoff.entries.associate { it.name to SpielbrettModellAsset.fuerRohstoff(it) }
        val vorhanden = KatalogBereich.entries.flatMap { it.eintraege() }.associate { it.id to it.modell }
        assertEquals(erwartet, vorhanden)
    }

    @Test
    fun alleRohstoffeHabenEinenAnklickbarenKatalogeintrag() {
        val eintraege = KatalogBereich.ROHSTOFFE.eintraege()
        assertEquals(Rohstoff.entries.map { it.name }, eintraege.map { it.id })
        assertTrue(eintraege.all { it.symbol != null && it.beschreibung.isNotBlank() })
    }

    @Test
    fun graphWiederholtEinheitenUndZeigtNurVorhandeneBetriebsseiten() {
        fun graph(id: String) = KatalogZiel(KatalogBereich.WIRTSCHAFT,
            KatalogBereich.WIRTSCHAFT.eintraege().single { it.id == id }).graph(KatalogGraphArt.WIRTSCHAFTSABLAUF)
        val raffinerie = graph("RAFFINERIE")
        assertEquals(listOf("ROHOEL", "ROHOEL"), raffinerie.verbrauch.map { it.eintrag.id })
        assertEquals(listOf("DIESEL", "DIESEL", "SCHWEROEL"), raffinerie.ertrag.map { it.eintrag.id })
        assertTrue(graph("FOERSTER").verbrauch.isEmpty())
        assertEquals(listOf("HOLZ"), graph("FOERSTER").ertrag.map { it.eintrag.id })
        assertEquals(listOf("ROHOEL"), graph("BOHRINSEL").ertrag.map { it.eintrag.id })
    }

    @Test
    fun rohstoffZeigtProduzentenUndNutzerJeweilsEinmal() {
        fun graph(rohstoff: Rohstoff, art: KatalogGraphArt = KatalogGraphArt.VARIABLE_KOSTEN) = KatalogZiel(KatalogBereich.ROHSTOFFE,
            KatalogBereich.ROHSTOFFE.eintraege().single { it.id == rohstoff.name }).graph(art)
        val rohoel = graph(Rohstoff.ROHOEL)
        assertEquals(listOf("BOHRTURM", "BOHRINSEL"),
            graph(Rohstoff.ROHOEL, KatalogGraphArt.FIXKOSTEN).produzenten.map { it.eintrag.id })
        assertTrue(rohoel.produzenten.isEmpty())
        assertEquals(listOf("RAFFINERIE"), rohoel.nutzer.map { it.eintrag.id })
        val diesel = graph(Rohstoff.DIESEL)
        assertEquals(listOf("RAFFINERIE", "SYNTHETIK_RAFFINERIE"), diesel.produzenten.map { it.eintrag.id })
        assertEquals(listOf("PANZER"), diesel.nutzer.map { it.eintrag.id })
        val holz = graph(Rohstoff.HOLZ, KatalogGraphArt.BAUKOSTEN).nutzer.map { it.eintrag.id }
        assertTrue("BAHNHOF" in holz)
        assertEquals(holz, holz.distinct())
    }

    @Test
    fun rohstoffKostenZeigenNurZugehoerigeProduzentenUndVerbraucher() {
        val kohle = KatalogZiel(KatalogBereich.ROHSTOFFE,
            KatalogBereich.ROHSTOFFE.eintraege().single { it.id == Rohstoff.KOHLE.name })
        val fix = kohle.graph(KatalogGraphArt.FIXKOSTEN)
        val variabel = kohle.graph(KatalogGraphArt.VARIABLE_KOSTEN)
        val bau = kohle.graph(KatalogGraphArt.BAUKOSTEN)
        assertEquals(listOf("BAHNHOF", "GROSSBAHNHOF", "HAUPTBAHNHOF"), fix.nutzer.map { it.eintrag.id })
        assertEquals(listOf("STAHLFABRIK", "SYNTHETIK_RAFFINERIE"), variabel.nutzer.map { it.eintrag.id })
        assertTrue(bau.nutzer.isEmpty())
        assertEquals(listOf("KOHLEMINE"), fix.produzenten.map { it.eintrag.id })
        assertTrue(variabel.produzenten.isEmpty())
        assertTrue(bau.produzenten.isEmpty())
        fun abschnitte(rohstoff: Rohstoff) = KatalogZiel(KatalogBereich.ROHSTOFFE,
            KatalogBereich.ROHSTOFFE.eintraege().single { it.id == rohstoff.name }).graphAbschnitte()
        assertEquals(listOf("FIXKOSTEN"), abschnitte(Rohstoff.NAHRUNG).map { it.id })
        val lehm = abschnitte(Rohstoff.LEHM).associate { it.id to it.graph }
        assertEquals(setOf("FIXKOSTEN", "VARIABLE_KOSTEN"), lehm.keys)
        assertEquals("LEHMINE", lehm.getValue("FIXKOSTEN").produzenten.single().eintrag.id)
        assertEquals("ZIEGELBRENNER", lehm.getValue("VARIABLE_KOSTEN").nutzer.single().eintrag.id)
        val ziegel = abschnitte(Rohstoff.ZIEGEL).associate { it.id to it.graph }
        assertEquals("ZIEGELBRENNER", ziegel.getValue("VARIABLE_KOSTEN").produzenten.single().eintrag.id)
        assertTrue(ziegel.getValue("BAUKOSTEN").produzenten.isEmpty())
        val erwartet = KatalogBereich.entries.filter { it != KatalogBereich.ROHSTOFFE }.flatMap { it.eintraege() }
            .filter { eintrag -> eintrag.rohstoffe.any { it.art == KatalogRohstoffArt.BAU && Rohstoff.ZIEGEL in it.mengen } }
            .map { it.id }
        assertEquals(erwartet, ziegel.getValue("BAUKOSTEN").nutzer.map { it.eintrag.id })
    }

    @Test
    fun verwandteBauwerkeUndGleicheRohstoffeTeilenJeEinenKnoten() {
        val nahrung = KatalogZiel(KatalogBereich.ROHSTOFFE,
            KatalogBereich.ROHSTOFFE.eintraege().single { it.id == Rohstoff.NAHRUNG.name })
        val nutzer = nahrung.graphAbschnitte().single().graph.nutzer
        assertEquals(
            listOf(listOf("BAHNHOF", "GROSSBAHNHOF"), listOf("HAUPTBAHNHOF"), listOf("HAFEN", "GROSSHAFEN")),
            nutzer.alsKnotengruppen(nahrung).map { gruppe -> gruppe.ziele.map { it.eintrag.id } },
        )
        val bahnhof = nutzer.first { it.eintrag.id == "BAHNHOF" }
        assertTrue(nutzer.alsKnotengruppen(bahnhof).any { it.ziele == listOf(bahnhof) })
        val bau = bahnhof.graph(KatalogGraphArt.BAUKOSTEN)
        val gruppen = bau.verbrauch.alsKnotengruppen(bahnhof)
        assertEquals(bau.verbrauch.groupingBy { it.eintrag.id }.eachCount(),
            gruppen.associate { it.gemeinsam.single().eintrag.id to it.ziele.size })
    }

    @Test
    fun bankZeigtAnleiheUndMarkGenauEinmalProPhase() {
        val bank = KatalogZiel(KatalogBereich.WIRTSCHAFT,
            KatalogBereich.WIRTSCHAFT.eintraege().single { it.id == BauteilTyp.GESCHAEFTSBANK.name })
        val abschnitte = bank.graphAbschnitte()
        assertEquals(listOf("BAUKOSTEN", "AUSGABE", "TILGUNG", "NEUVERSCHULDUNG"), abschnitte.map { it.id })
        val ausgabe = abschnitte[1].graph
        val tilgung = abschnitte[2].graph
        assertEquals(SpielbrettModellAsset.KATALOG_ANLEIHE, ausgabe.verbrauch.single().eintrag.modell)
        assertEquals(SpielbrettModellAsset.KATALOG_MARK, ausgabe.ertrag.single().eintrag.modell)
        assertEquals(ausgabe.ertrag, tilgung.verbrauch)
        assertEquals("Anleihe erlischt", tilgung.ertrag.single().eintrag.titel)
        assertEquals(ausgabe.verbrauch.single().eintrag.modell, tilgung.ertrag.single().eintrag.modell)
        val bau = abschnitte.first().graph
        assertEquals(listOf("HOLZ", "HOLZ", "HOLZ", "ZIEGEL", "ZIEGEL"), bau.verbrauch.map { it.eintrag.id })
        assertTrue(bau.ertrag.isEmpty())
    }

    @Test
    fun panzerNutzungZeigtDenTreibstoffJeGelaende() {
        val panzer = KatalogZiel(KatalogBereich.MILITAER,
            KatalogBereich.MILITAER.eintraege().single { it.id == KriegsEinheitTyp.PANZER.name })
        val abschnitte = panzer.graphAbschnitte()
        assertEquals(listOf("BAUKOSTEN", "SCHIENE", "GELAENDE", "GEBIRGE"), abschnitte.map { it.id })
        val mengen = abschnitte.drop(1).map { (_, _, graph) ->
            assertTrue(graph.verbrauch.all { it.eintrag.id == Rohstoff.DIESEL.name })
            graph.verbrauch.size
        }
        assertEquals(listOf(1, 2, 5), mengen)
    }

    @Test
    fun drehungLaeuftRundUndBegrenztDieNeigungProKnoten() {
        val drehungen = KatalogDrehungen()
        val mitte = drehungen.winkel("mitte")
        val links = drehungen.winkel("links")
        mitte.value = mitte.value.verschoben(horizontal = 20f, vertikal = 100f)
        assertEquals(KatalogBlickwinkel(neigung = 15f, drehung = 8f), mitte.value)
        assertEquals(KatalogBlickwinkel(), links.value)
        mitte.value = mitte.value.verschoben(horizontal = -5f, vertikal = -100f)
        assertEquals(KatalogBlickwinkel(neigung = 65f, drehung = 358f), mitte.value)
    }

    @Test
    fun belagerungZaehltVolleRundenUndZeigtBeideAusgaenge() {
        val gehalten = KatalogSzenario.BELAGERUNG.schritte()
        val aufgehoben = KatalogSzenario.BELAGERUNG.schritte(sperreAufheben = true)
        val dauer = EckGebaeudeTyp.BAHNHOF.belagerungsRunden

        assertEquals(listOf(0, 0) + (1..dauer), gehalten.mapNotNull { it.volleRunden })
        assertEquals(gehalten.take(4), aufgehoben.dropLast(1))
        assertEquals(KatalogStandortStatus.RUINE, gehalten.last().status)
        assertEquals(KatalogStandortStatus.ANGESCHLOSSEN, aufgehoben.last().status)
        assertNull(aufgehoben.last().volleRunden)
        assertEquals(1, aufgehoben.last().blockiert.size)
    }

    @Test
    fun wirtschaftstrennungZeigtUmwegUndZeitpunktDesUebertrags() {
        val schritte = KatalogSzenario.WIRTSCHAFTSTRENNUNG.schritte()
        assertEquals(
            listOf(
                KatalogStandortStatus.ANGESCHLOSSEN,
                KatalogStandortStatus.ANGESCHLOSSEN,
                KatalogStandortStatus.ABGETRENNT,
                KatalogStandortStatus.ABGETRENNT,
                KatalogStandortStatus.ANGESCHLOSSEN,
                KatalogStandortStatus.ANGESCHLOSSEN,
            ),
            schritte.map { it.status },
        )
        assertEquals(setOf(KatalogStrecke.DIREKT), schritte[1].blockiert)
        assertEquals(schritte[3].bestand, schritte[4].bestand)
        assertTrue(schritte.last().bestand.startsWith("Ins Reichslager übertragen"))
    }
}
