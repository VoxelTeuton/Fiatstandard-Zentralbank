package de.teutonstudio.zentralbank.daten.karten

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.teutonstudio.zentralbank.datenbank.TestSpiel
import de.teutonstudio.zentralbank.fachlogik.modell.KartenAusrichtung
import de.teutonstudio.zentralbank.fachlogik.modell.KartenHimmelsmodus
import de.teutonstudio.zentralbank.fachlogik.modell.KartenVorlage
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KartenAblageTest {
    @Test
    fun alleVorlagenStammenAusDemGemeinsamenKatalog() = runBlocking {
        val kontext = ApplicationProvider.getApplicationContext<android.content.Context>()
        val geladen = KartenAblage(kontext).alleKartenLaden()
            .filter { it.quelle == KartenQuelle.VORLAGE }.associateBy { it.vorlage.id }
        val katalog = de.teutonstudio.zentralbank.fachlogik.generierung.KartenRessourcen
        assertEquals(katalog.vorlagenDateien.size, geladen.size)
        katalog.vorlagenDateien.forEach { datei ->
            val erwartet = katalog.vorlage(datei)
            assertEquals(erwartet, geladen.getValue(erwartet.id).vorlage)
        }
        val vorlage = katalog.vorlage("eurasien-afrika-5-kontinental.json")
        assertEquals(vorlage.gelaendefelder, TestSpiel.karte?.gelaendefelder)
        assertEquals(KartenHimmelsmodus.FEST, vorlage.ausrichtung.modus)
    }

    @Test
    fun VorlageWirdGeladenUndEigeneKarteBleibtErhalten() = runBlocking {
        val kontext = ApplicationProvider.getApplicationContext<android.content.Context>()
        val ablage = KartenAblage(kontext)
        val vorlagen = ablage.alleKartenLaden()

        val globus = vorlagen.first()
        assertEquals(KartenQuelle.VORLAGE, globus.quelle)
        assertEquals("vorlage-globus-1-kompakt", globus.vorlage.id)
        assertEquals(KartenHimmelsmodus.NORDPOL, globus.vorlage.ausrichtung.modus)

        val suedpol = KartenAusrichtung(KartenHimmelsmodus.SUEDPOL, globus.vorlage.gelaendefelder.first().position)
        val gespeichert = ablage.eigeneKarteSpeichern(
            globus.vorlage.copy(name = "Instrumentierte Globus-Kopie", ausrichtung = suedpol),
            referenz = null,
        )
        try {
            val neuGeladen = ablage.alleKartenLaden()
                .single { eintrag -> eintrag.vorlage.id == gespeichert.id }

            assertEquals(KartenQuelle.EIGENE_KARTE, neuGeladen.quelle)
            assertEquals(gespeichert, neuGeladen.vorlage)
            assertEquals(globus.vorlage.vorkommen, neuGeladen.vorlage.vorkommen)
            assertEquals(suedpol, neuGeladen.vorlage.ausrichtung)
        } finally {
            File(kontext.filesDir, "karten/eigene/${gespeichert.id}.json").delete()
        }
    }

    @Test
    fun VeralteteEigeneRasterkarteWirdIgnoriert() = runBlocking {
        val kontext = ApplicationProvider.getApplicationContext<android.content.Context>()
        val verzeichnis = File(kontext.filesDir, "karten/eigene").apply { mkdirs() }
        val alteKarte = File(verzeichnis, "veraltetes-format-test.json")
        alteKarte.writeText(
            """{
                "formatVersion": 2,
                "id": "eigene-veraltetes-format-test",
                "name": "Alte Rasterkarte",
                "zeilen": 2,
                "spalten": 3,
                "landfelder": [
                    {
                        "position": {"zeile": 1, "spalte": 2, "haelfte": "UNTEN"},
                        "gelaende": "EBENE"
                    }
                ]
            }""".trimIndent(),
        )

        try {
            val geladen = KartenAblage(kontext).alleKartenLaden()

            assertTrue(geladen.none { eintrag ->
                eintrag.vorlage.id == "eigene-veraltetes-format-test"
            })
        } finally {
            alteKarte.delete()
        }
    }

    @Test
    fun ReferenzbildWirdMitEigenerKarteGespeichertGeladenUndGeloescht() = runBlocking {
        val kontext = ApplicationProvider.getApplicationContext<android.content.Context>()
        val ablage = KartenAblage(kontext)
        val quellbild = File(kontext.cacheDir, "karten-referenz-ablage-test.bild").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        }
        val referenz = KartenReferenz(
            bildDatei = quellbild,
            metadaten = KartenReferenzMetadaten(
                zentrumX = 3.5f,
                zentrumZ = -7f,
                breiteInBrettEinheiten = 42f,
                deckkraft = 0.55f,
            ),
        )
        val gespeichert = ablage.eigeneKarteSpeichern(
            vorlage = KartenVorlage(id = "referenz-test", name = "Referenztest"),
            referenz = referenz,
        )

        try {
            val geladen = requireNotNull(ablage.referenzLaden(gespeichert.id))
            val eintrag = ablage.alleKartenLaden()
                .single { es -> es.vorlage.id == gespeichert.id }

            assertEquals(referenz.metadaten, geladen.metadaten)
            assertTrue(geladen.bildDatei.readBytes().contentEquals(quellbild.readBytes()))
            assertTrue(eintrag.hatReferenzbild)
            assertTrue(ablage.eigeneKarteLoeschen(gespeichert.id))
            assertEquals(null, ablage.referenzLaden(gespeichert.id))
        } finally {
            ablage.eigeneKarteLoeschen(gespeichert.id)
            quellbild.delete()
        }
    }

}
