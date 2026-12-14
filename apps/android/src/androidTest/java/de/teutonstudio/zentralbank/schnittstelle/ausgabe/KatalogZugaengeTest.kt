package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.inspector.WindowInspector
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.daten.RoomSpielPersistenz
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spieler
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.netzwerk.SpielNetzwerkDienst
import de.teutonstudio.zentralbank.netzwerk.WlanEndpunkt
import de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerActivity
import de.teutonstudio.zentralbank.netzwerk.WlanMehrspielerLaufzeit
import de.teutonstudio.zentralbank.netzwerk.WlanSpielHost
import de.teutonstudio.zentralbank.spielbrett.Spielbrett3DInstrumentierung
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class KatalogZugaengeTest {
    @Test
    fun modellvorschauWechseltZwischenGebaeudenUndBleibtNachDemSchliessenVerfuegbar() {
        ActivityScenario.launch(MainActivity::class.java).use {
            regelbuchOeffnen()
            warteAufModell("Geschäftsbank")
            pruefeVollbild("Katalog")
            bild("regelbuch")
            scrolleBisSichtbar("Bohrinsel")
            tippe("Bohrinsel")
            warteAufModell("Bohrinsel")
            bild("bohrinsel")
            tippe("Infrastruktur")
            warteAufModell("Bahnhof")
            tippe("Großbahnhof")
            warteAufModell("Großbahnhof")
            bild("gruppen")
            tippe("Wirtschaft")
            tippe("Militär")
            warteAufModell("Panzer")
            tippe("Belagerung")
            warteAufSichtbarenText("Beispiel · Belagerung eines Bahnhofs")
            tippe("Schließen")
            katalogOeffnenUndSchliessen()
        }
    }

    @Test
    fun katalogeSindImHauptmenueUndInLokalenPartienErreichbar() {
        ActivityScenario.launch(MainActivity::class.java).use {
            warteAufSichtbarenText("Schnellspiel")
            pruefeVollbild("Hauptmenü")
            katalogOeffnenUndSchliessen()
            tippe("Schnellspiel")
            warteAufSichtbarenText("Brett")
            pruefeVollbild("Brett")
            bild("ressourcen")
            tippe("Mehr")
            katalogOeffnenUndSchliessen()
        }
    }

    @Test
    fun testspielLaesstSichLadenUndMilitaerkatalogOeffnen() {
        ActivityScenario.launch(MainActivity::class.java).use {
            warteAufSichtbarenText("Schnellspiel")
            scrolleBisSichtbar("Spielstände")
            tippe("Spielstände")
            warteAufSichtbarenText("Testspiel")
            SystemClock.sleep(750)
            tippe("Testspiel")
            val gelaendeVorher = Spielbrett3DInstrumentierung.anzahlGelaendeAufbauten()
            tippe("Weiter")
            val frist = SystemClock.uptimeMillis() + 20_000
            while (Spielbrett3DInstrumentierung.anzahlGelaendeAufbauten() <= gelaendeVorher &&
                SystemClock.uptimeMillis() < frist
            ) {
                SystemClock.sleep(100)
            }
            assertTrue("Das 3D-Spielbrett des Testspiels wurde nicht aufgebaut.",
                Spielbrett3DInstrumentierung.anzahlGelaendeAufbauten() > gelaendeVorher)
            tippe("Mehr")
            regelbuchOeffnen()
            tippe("Militär")
            tippe("Belagerung")
            warteAufSichtbarenText("Beispiel · Belagerung eines Bahnhofs")
            tippe("Zonentrennung")
            val beispiele = listOf(
                "Schienenblockade" to "Die Zone ist angeschlossen",
                "Hafenblockade" to "Der Frachter hält die Zone angeschlossen",
                "Hafen–Hafen" to "Zwei Häfen mit freien Liegeplätzen",
                "Hafen–Bohrinselgruppe" to "Benachbarte Bohrinseln bilden eine Gruppe",
            )
            beispiele.forEach { (beispiel, schritttitel) ->
                scrolleBisSichtbar(beispiel, rechts = true, vorwaerts = false)
                tippe(beispiel)
                scrolleBisSichtbar(schritttitel, rechts = true)
                warteAufSichtbarenText(schritttitel)
            }
        }
    }

    @Test
    fun katalogeSindInEinerWlanPartieErreichbar() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ablage = RoomSpielPersistenz.oeffnen(context).spielAblage
        val spielId = System.currentTimeMillis()
        val spieler = Spieler(SpielerId("WLAN-Test"), "WLAN-Test")
        runBlocking {
            ablage.spielSpeichern(GespeichertesSpiel(spielId, SpielZustand(spieler = listOf(spieler))))
        }
        try {
            WlanSpielHost(SpielNetzwerkDienst(ablage), spielId).use { host ->
                host.starten()
                val verbunden = runBlocking {
                    WlanMehrspielerLaufzeit.beitreten(WlanEndpunkt("127.0.0.1", host.port, spielId), spieler.name)
                }
                assertTrue(WlanMehrspielerLaufzeit.zustand.value.fehler.orEmpty(), verbunden)
                ActivityScenario.launch(WlanMehrspielerActivity::class.java).use {
                    warteAufSichtbarenText("Ansicht: WLAN-Test")
                    pruefeVollbild("WLAN")
                    katalogOeffnenUndSchliessen(wlan = true)
                }
            }
        } finally {
            WlanMehrspielerLaufzeit.verbindungVerlassen()
            runBlocking { ablage.spielLoeschen(spielId) }
        }
    }

    @Test
    fun regelbuchUndPdfBehaltenBeimFensterwechselDasVollbild() {
        ActivityScenario.launch(MainActivity::class.java).use {
            tippe("Regelbuch")
            warteAufSichtbarenText("Regelwerk als PDF")
            bild("regelbuch-auswahl")
            pruefeVollbild("Regelbuch-Auswahl")
            tippe("Regelwerk als PDF")
            warteAufSichtbarenText("Inhalt")
            pruefeVollbild("Regelwerk")
            bild("regelwerk-pdf")
            tippe("Schließen")
            warteAufSichtbarenText("Schnellspiel")
            pruefeVollbild("Zurück im Hauptmenü")
        }
    }

    private fun pruefeVollbild(ort: String) {
        val test = InstrumentationRegistry.getInstrumentation()
        val frist = SystemClock.uptimeMillis() + 4000
        do {
            var vollbild = false
            test.runOnMainSync {
                val fenster = WindowInspector.getGlobalWindowViews().firstOrNull { it.hasWindowFocus() }
                val abstand = fenster?.rootWindowInsets ?: return@runOnMainSync
                vollbild = !abstand.isVisible(WindowInsets.Type.statusBars()) &&
                    !abstand.isVisible(WindowInsets.Type.navigationBars())
            }
            if (vollbild) return
            SystemClock.sleep(100)
        } while (SystemClock.uptimeMillis() < frist)
        error("Kein fokussiertes Vollbild ohne Status- und Navigationsleiste bei $ort")
    }

    private fun bild(name: String) {
        if (InstrumentationRegistry.getArguments().getString("bilder") != "true") return
        val test = InstrumentationRegistry.getInstrumentation()
        SystemClock.sleep(1600) // Auf den ersten gerenderten Filament-Frame warten.
        test.uiAutomation.waitForIdle(400, 4000)
        val bild = test.uiAutomation.takeScreenshot()
        java.io.File(test.targetContext.getExternalFilesDir(null), "$name.png").outputStream().use {
            bild.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        bild.recycle()
    }

    private fun regelbuchOeffnen() {
        tippe("Regelbuch")
        tippe("Interaktiver Katalog")
    }

    private fun katalogOeffnenUndSchliessen(wlan: Boolean = false) {
        if (wlan) tippe("Kataloge") else regelbuchOeffnen()
        warteAufModell("Geschäftsbank")
        tippe("Schließen")
    }

    private fun scrolleBisSichtbar(text: String, rechts: Boolean = false, vorwaerts: Boolean = true) {
        val scrollAktion = if (vorwaerts) AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD
            else AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        repeat(4) {
            val wurzel = automation.rootInActiveWindow ?: return@repeat
            if (wurzel.findeSichtbarenKnoten { it.text?.toString() == text } != null) return
            val fenster = Rect().also(wurzel::getBoundsInScreen)
            wurzel.findeSichtbarenKnoten { knoten ->
                knoten.isScrollable && (!rechts || Rect().also(knoten::getBoundsInScreen).centerX() > fenster.centerX())
            }?.performAction(scrollAktion.id)
            SystemClock.sleep(450)
        }
    }

    private fun warteAufSichtbarenText(text: String) = warteAufKnoten(text) { it.text?.toString() == text }

    private fun warteAufModell(titel: String) {
        val beschreibung = "3D-Modell von $titel"
        warteAufKnoten(beschreibung) { it.contentDescription?.toString() == beschreibung }
    }

    private fun warteAufKnoten(beschriftung: String, passt: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val ende = SystemClock.uptimeMillis() + 20_000
        while (SystemClock.uptimeMillis() < ende) {
            val knoten = automation.rootInActiveWindow?.findeSichtbarenKnoten(passt)
            if (knoten != null) return knoten
            SystemClock.sleep(100)
        }
        error("Der sichtbare Knoten fehlt: $beschriftung")
    }

    private fun AccessibilityNodeInfo.findeSichtbarenKnoten(passt: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (isVisibleToUser && passt(this)) return this
        repeat(childCount) { index ->
            getChild(index)?.findeSichtbarenKnoten(passt)?.let { return it }
        }
        return null
    }

    private fun tippe(text: String) {
        val knoten = warteAufKnoten(text) { it.text?.toString() == text && it.schaltflaeche() != null }
        val schaltflaeche = requireNotNull(knoten.schaltflaeche())
        val grenzen = Rect().also(schaltflaeche::getBoundsInScreen)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val start = SystemClock.uptimeMillis()
        for (aktion in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val ereignis = MotionEvent.obtain(
                start, SystemClock.uptimeMillis(), aktion, grenzen.exactCenterX(), grenzen.exactCenterY(), 0,
            ).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            try {
                assertTrue(automation.injectInputEvent(ereignis, true))
            } finally {
                ereignis.recycle()
            }
        }
    }

    private fun AccessibilityNodeInfo.schaltflaeche(): AccessibilityNodeInfo? =
        generateSequence(this) { it.parent }.firstOrNull { it.isClickable }
}
