package de.teutonstudio.zentralbank.adapter.json

import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielDienst
import de.teutonstudio.zentralbank.anwendung.SpielerArbeitsbereichDatensatz
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonDateiSpielAblageTest {
    @Test fun unbekannterEreignistypSperrtNurDasFortsetzen() = runBlocking {
        val ordner = Files.createTempDirectory("spiel-neustart")
        val basis = SpielZustand(spieler = listOf(Spieler(SpielerId("anna"), "Anna"))).neuesRegelprofil()
        val daten = GespeichertesSpiel(7L, basis, listOf(SpielEreignis.ZugBeendet), seed = 42L)
        val inhalt = spielstandJson.encodeToString(daten.zuJsonFormat()).replace("ZugBeendet", "Unbekannt")
        Files.writeString(ordner.resolve("spiel-7.json"), inhalt)
        val ablage = JsonDateiSpielAblage(ordner)
        val info = ablage.spielstaendeBeobachten().first().single()
        assertTrue(!info.istLadbar && info.hatRundeNull)
        val neu = requireNotNull(ablage.neustartLaden(7))
        assertEquals(42L, neu.seed)
        assertEquals(basis, neu.sitzung().zustand)
        assertEquals(inhalt, Files.readString(ordner.resolve("spiel-7.json")))
    }

    @Test
    fun dateiErhaeltPrivatenEntwurfUndEinigungenNachNeustart() = runBlocking {
        val anna = SpielerId("Anna")
        val bert = SpielerId("Bert")
        val sitzung = de.teutonstudio.zentralbank.anwendung.SpielSitzung(SpielZustand(
            spieler = listOf(Spieler(anna, "Anna", geldkonto = de.teutonstudio.zentralbank.fachlogik.modell.Geld.mark(10)),
                Spieler(bert, "Bert", rohstoffe = mapOf(de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff.BRETTER to 1))),
        ))
        sitzung.planungsAktionAnwenden(de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.HandelsangebotErstellen(
            bert, anna, angeboteneRohstoffe = mapOf(de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff.BRETTER to 1),
            geforderterGeldbetrag = de.teutonstudio.zentralbank.fachlogik.modell.Geld.mark(1),
        )).getOrThrow()
        sitzung.planungsAktionAnwenden(de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.HandelsangebotAnnehmen(
            anna, sitzung.zustand.handelsAngebote.single().id,
        )).getOrThrow()
        val original = sitzung.alsGespeichertesSpiel(7)
        val ordner = Files.createTempDirectory("phasenplan-roundtrip")
        JsonDateiSpielAblage(ordner).spielSpeichern(original)
        val geladen = JsonDateiSpielAblage(ordner).spielLaden(7)!!
        assertEquals(original, geladen)
        assertEquals(sitzung.vorschauZustand, geladen.sitzung().vorschauZustand)
        assertEquals(sitzung.zustand, geladen.aktuellerZustand())
    }

    @Test
    fun erfuelltDenApplicationAblagevertrag() {
        pruefeAblageVertrag(JsonDateiSpielAblage(Files.createTempDirectory("spielablage-test")))
    }

    @Test
    fun roundtripErhaeltStartzustandEreignisverlaufUndVersionen() = runBlocking {
        val verzeichnis = Files.createTempDirectory("spiel-json-roundtrip")
        val ablage = JsonDateiSpielAblage(verzeichnis)
        val anna = SpielerId("Anna")
        val original = GespeichertesSpiel(
            id = 19,
            startzustand = SpielZustand(spieler = listOf(Spieler(anna, "Anna"))),
            ereignisse = listOf(
                SpielEreignis.ProzugBegonnen(1L),
                SpielEreignis.ProzugErfolgreichAbgeschlossen(1L),
                SpielEreignis.ZugBeendet,
            ),
            arbeitsbereiche = mapOf(
                "Anna" to SpielerArbeitsbereichDatensatz(
                    revision = 3,
                    eventSchemaVersion = 1,
                    inhalt = buildJsonObject { put("aktivesEventId", "handel-1") },
                ),
            ),
            seed = 1234,
        )

        ablage.spielSpeichern(original)
        val neuGeoeffnet = JsonDateiSpielAblage(verzeichnis)

        assertEquals(original, neuGeoeffnet.spielLaden(19))
        assertEquals(
            original.aktuellerZustand(),
            neuGeoeffnet.spielLaden(19)?.aktuellerZustand(),
        )
    }

    @Test
    fun festerInflationskorbUndRundenbasisBleibenBeiLeeremVergleichskorbErhalten() = runBlocking {
        val verzeichnis = Files.createTempDirectory("warenkorb-roundtrip")
        val ablage = JsonDateiSpielAblage(verzeichnis)
        val start = SpielZustand(
            spieler = listOf(Spieler(SpielerId("Anna"), "Anna")),
            warenkorb = mapOf(Rohstoff.DIESEL to 2),
        ).copy(marktpreise = mapOf(Rohstoff.DIESEL to Geld.mark(8)))
        val aktuell = GespeichertesSpiel(20, start, listOf(SpielEreignis.WarenkorbGeaendert(emptyMap())))
        ablage.spielSpeichern(aktuell)
        val geladen = requireNotNull(SpielDienst(JsonDateiSpielAblage(verzeichnis)).zustandLaden(20))
        assertTrue(geladen.warenkorb.isEmpty())
        assertEquals(start.inflationsWarenkorb, geladen.inflationsWarenkorb)
        assertTrue(geladen.rundenStartMarktpreise.isEmpty())
        assertEquals(Geld.mark(8), geladen.marktpreise[Rohstoff.DIESEL])

        val alt = aktuell.copy(
            id = 21,
            engineVersion = "4.0.0-mk2",
            ereignisse = listOf(SpielEreignis.NeutraleAnlageErrichtet(
                SpielerId("Anna"),
                de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld(
                    0, 0, de.teutonstudio.zentralbank.fachlogik.modell.DreieckHaelfte.UNTEN,
                ),
                de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage.Abbaueinheit(Rohstoff.DIESEL),
            )),
        )
        ablage.spielSpeichern(alt)
        val fehler = runCatching { SpielDienst(ablage).spielLaden(21) }.exceptionOrNull()
        assertTrue(fehler?.message.orEmpty().contains("mk2 benötigt ${de.teutonstudio.zentralbank.anwendung.AKTUELLE_ENGINE_VERSION}"))
        assertEquals(alt, ablage.spielLaden(21))
        val eintrag = ablage.spielstaendeBeobachten().first().single { it.id == 21L }
        assertEquals(listOf("Anna"), eintrag.spielerNamen)
        assertEquals(fehler?.message, eintrag.ladeFehler)
    }

    @Test
    fun schemaDreiWirdMitLeerenArbeitsbereichenAufSchemaVierUebernommen() = runBlocking {
        val verzeichnis = Files.createTempDirectory("spiel-json-schema-drei")
        val alt = GespeichertesSpielFormat(
            schemaVersion = 3,
            engineVersion = "1.1.0",
            spielId = "8",
            startzustand = SpielZustand(spieler = listOf(Spieler(SpielerId("Anna"), "Anna"))),
            ereignisse = emptyList(),
        )
        Files.writeString(verzeichnis.resolve("spiel-8.json"), spielstandJson.encodeToString(alt))

        val geladen = requireNotNull(JsonDateiSpielAblage(verzeichnis).spielLaden(8))

        assertEquals(4, geladen.schemaVersion)
        assertEquals(emptyMap<String, SpielerArbeitsbereichDatensatz>(), geladen.arbeitsbereiche)
    }

    @Test
    fun schemaEinsWirdGelesenUndBeimSpeichernAufSchemaZweiAngehoben() = runBlocking {
        val verzeichnis = Files.createTempDirectory("spiel-json-migration")
        val start = SpielZustand(
            spieler = listOf(Spieler(SpielerId("Anna"), "Anna")),
        )
        val alt = GespeichertesSpielFormat(
            schemaVersion = 1,
            engineVersion = "1.1.0",
            spielId = "7",
            startzustand = start,
            ereignisse = emptyList(),
        )
        Files.writeString(
            verzeichnis.resolve("spiel-7.json"),
            spielstandJson.encodeToString(alt),
        )
        val ablage = JsonDateiSpielAblage(verzeichnis)
        val geladen = requireNotNull(ablage.spielLaden(7))

        assertEquals(1, geladen.schemaVersion)
        assertEquals(start, geladen.startzustand)
        ablage.spielSpeichern(geladen)

        val neu = spielstandJson.decodeFromString<GespeichertesSpielFormat>(
            Files.readString(verzeichnis.resolve("spiel-7.json")),
        )
        assertEquals(AKTUELLE_JSON_SCHEMA_VERSION, neu.schemaVersion)
    }
}
