package de.teutonstudio.zentralbank.schnittstelle.kategorien

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.test.core.app.ActivityScenario
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.protokoll.ArbeitsbereichAntwortDto
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.protokoll.SpielBeobachtungAntwortDto
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.KatalogDialog
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import de.teutonstudio.zentralbank.spielui.*
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesignVergleichTest {
    private val test get() = InstrumentationRegistry.getInstrumentation()

    // Filament benötigt die Android-Bilduhr. Eine laufende Szene wird für Espresso nie inaktiv.
    private fun ansicht(inhalt: @Composable () -> Unit, pruefen: () -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { szene ->
            szene.onActivity { it.setContent { CZBTheme(darkTheme = false) { inhalt() } } }
            pruefen()
        }
    }

    private fun bild(name: String, text: String) {
        val ende = SystemClock.uptimeMillis() + 15000
        fun vorhanden(knoten: android.view.accessibility.AccessibilityNodeInfo): Boolean =
            (knoten.isVisibleToUser && knoten.text?.contains(text) == true) ||
                (0 until knoten.childCount).any { knoten.getChild(it)?.let(::vorhanden) == true }
        fun sichtbar() = test.uiAutomation.rootInActiveWindow?.let(::vorhanden) == true
        while (!sichtbar() && SystemClock.uptimeMillis() < ende) SystemClock.sleep(120)
        assertTrue("Fehlender Text bei $name – $text", sichtbar())
        if (InstrumentationRegistry.getArguments().getString("bilder") != "true") return
        SystemClock.sleep(1300)
        val ordner = File(requireNotNull(test.targetContext.getExternalFilesDir(null)), "designvergleich")
        check(ordner.isDirectory || ordner.mkdirs())
        val bitmap = test.uiAutomation.takeScreenshot()
        try {
            File(ordner, "$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun hauptmenue() = ansicht({
        Hauptmenü({}, {}, {}, {}, letzte = SpielstandUebersicht(12, listOf("Bruno", "Clara", "Anna"), 12))
    }) { bild("start", "Fortsetzen") }

    @Test fun gruendung() {
        val entwurf = SpielanlageEntwurf()
        ansicht({ SpielErstellen(entwurf, {}, { _, _ -> }, {}) }) { bild("gruendung", "Spieler") }
    }

    @Test fun regelbuch() = ansicht({ KatalogDialog {} }) { bild("regelbuch", "Geschäftsbank") }

    @Test fun brettUndDaten() = brettBilder(false)

    @Test fun brettImHochformat() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("hochformat") == "true")
        val automation = test.uiAutomation
        try {
            check(automation.setRotation(android.app.UiAutomation.ROTATION_FREEZE_90))
            SystemClock.sleep(1200)
            brettBilder(true)
        } finally {
            automation.setRotation(android.app.UiAutomation.ROTATION_UNFREEZE)
        }
    }

    private fun brettBilder(hochformat: Boolean) = with(Kuestenprobe) {
        val sitzung = SpielSitzung(start())
        sitzung.lokalerVertrag(angebot, "C").getOrThrow()
        sitzung.planungsAktionAnwenden(bau).getOrThrow()
        val sicht = BeobachtungsAuswertung.fuerSpieler(sitzung.vorschauZustand, bruno)
        val antwort = SpielBeobachtungAntwortDto(spielId = "12", spieler = bruno.wert, revision = 2,
            beobachtung = sicht, plan = sitzung.planFuer(bruno), planVerlauf = sitzung.planAuswertung(bruno)?.verlauf, rohstoffPlan = sitzung.phasenRohstoffBestand(bruno))
        val ui = SpielUiZustand(sicht, 2, sitzung.erlaubteAktionen(bruno))
        val basis = SpielEventReducer.minimieren(SpielEventReducer.phaseAbgleichen(
            SpielEventArbeitsbereich(), antwort.plan!!.zugId, antwort.plan!!.phase.toString()))
        fun bereich(stand: SpielEventArbeitsbereich, nr: Long) = ArbeitsbereichAntwortDto(
            spielId = "12", spieler = bruno.wert, revision = nr, inhalt = SpielEventArbeitsbereichCodec.kodieren(stand))
        val aktuell = mutableStateOf(bereich(basis, 1))
        ansicht({ WlanPartieHud(ui, {}, {}, planAntwort = antwort, arbeitsbereichAntwort = aktuell.value) }) {
            val zusatz = if (hochformat) "-hoch" else ""
            bild("brett$zusatz", "Finanzen")
            aktuell.value = bereich(basis.copy(aktivesEventId = basis.events.single { it.istPhase }.id), 2)
            bild("aktionen$zusatz", "Allgemeine Aktionen")
            EventDatenseite.entries.forEachIndexed { index, seite ->
                aktuell.value = bereich(SpielEventReducer.datenseiteOeffnen(basis, seite), index + 3L)
                bild(seite.name.lowercase() + zusatz, SpielmenueBereich.valueOf(seite.name).beschriftung)
            }
        }
    }
}
