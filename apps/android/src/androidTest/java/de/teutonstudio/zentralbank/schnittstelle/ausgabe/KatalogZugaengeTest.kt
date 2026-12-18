package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import android.graphics.Rect
import android.view.Choreographer
import de.teutonstudio.zentralbank.schnittstelle.theme.LeistenPruefung
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.inspector.WindowInspector
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielLaden
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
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
    fun zonentrennungBlaettertMitGeladener3DSzeneDurchAlleBeispiele() {
        val szenario = KatalogSzenario.WIRTSCHAFTSTRENNUNG
        ActivityScenario.launch(MainActivity::class.java).use { szene ->
            szene.onActivity { activity ->
                activity.setContent {
                    CZBTheme {
                        // Die Szene und die Blättertasten bleiben gleichzeitig im Bild.
                        Column(Modifier.width(420.dp).verticalScroll(rememberScrollState())) {
                            KatalogSzenarioAnsicht(szenario)
                        }
                    }
                }
            }
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            fun blaettern(text: String) {
                scrolleBisSichtbar(text, vorwaerts = text == "Weiter" || text == "Zurück")
                tippe(text)
                automation.waitForIdle(400, 3000)
                if (android.os.Build.VERSION.SDK_INT >= 33) automation.clearCache()
            }
            for (beispiel in KatalogTrennungsbeispiel.entries) {
                blaettern(beispiel.titel)
                val schritte = szenario.schritte(false, beispiel)
                // Die erste Szene vollständig laden, damit Filament schon Texturen gebunden hat.
                SystemClock.sleep(1500)
                for ((index, schritt) in schritte.withIndex()) {
                    if (index > 0) blaettern("Weiter")
                    scrolleBisSichtbar(schritt.titel)
                    warteAufSichtbarenText(schritt.titel)
                }
                blaettern("Zurück")
                warteAufSichtbarenText(schritte[schritte.lastIndex - 1].titel)
            }
        }
    }

    @Test
    fun verbindungenImRegelbuch() {
        for ((eintrag, titel) in listOf("EISENBAHNLINIE" to "Schienenverlauf", "FRACHTSCHIFF" to "Zwei Routen ab Großhafen")) {
            val gruppe = KatalogBereich.INFRASTRUKTUR
            val ziel = KatalogZiel(gruppe, gruppe.eintraege().single { it.id == eintrag })
            ActivityScenario.launch(MainActivity::class.java).use { szene ->
                szene.onActivity { activity ->
                    activity.setContent { CZBTheme { KatalogInhalt(startZiel = ziel) } }
                }
                warteAufModell(ziel.eintrag.titel)
                scrolleBisSichtbar("Bau und Betrieb  +", rechts = true)
                warteAufSichtbarenText(titel)
                katalogBild(eintrag, 9500)
            }
        }
    }

    @Test
    fun ertragsringeImRegelbuch() {
        ActivityScenario.launch(MainActivity::class.java).use { szene ->
            szene.onActivity { activity ->
                activity.setContent { CZBTheme { KatalogInhalt() } }
            }
            warteAufWirtschaftsuebersicht()
            katalogBild("wirtschaft")
            tippe("Wirtschaft")
            tippe("Zentralbank")
            warteAufModell("Zentralbank")
            katalogBild("zentralbank-3d")
            tippe("Infrastruktur")
            for (titel in listOf("Hauptbahnhof", "Bahnhof", "Großbahnhof", "Hafen", "Großhafen")) {
                tippe(titel)
                warteAufModell(titel)
                scrolleBisSichtbar("Schienenrichtungen", rechts = true)
                warteAufRinge(titel)
                katalogBild("ringe-$titel", 8500)
            }
            tippe("Ring 2")
            katalogBild("ring-zwei")
            tippe("Draufsicht")
            InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(300, 4000)
            if (android.os.Build.VERSION.SDK_INT >= 33) InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
            warteAufSichtbarenText("Schrägansicht")
            katalogBild("ring-auswahl")
        }
    }

    @Test
    fun modellvorschauWechseltZwischenGebaeudenUndBleibtNachDemSchliessenVerfuegbar() {
        ActivityScenario.launch(MainActivity::class.java).use {
            regelbuchOeffnen()
            warteAufWirtschaftsuebersicht()
            pruefeVollbild("Katalog")
            katalogBild("regelbuch")
            scrolleBisSichtbar("Bohrinsel")
            tippe("Bohrinsel")
            warteAufModell("Bohrinsel")
            katalogBild("bohrinsel")
            tippe("Infrastruktur")
            tippe("Bahnhof")
            warteAufModell("Bahnhof")
            tippe("Großbahnhof")
            warteAufModell("Großbahnhof")
            katalogBild("gruppen")
            vonWirtschaftZuMilitaer()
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
            katalogBild("ressourcen")
            tippe("Mehr")
            katalogOeffnenUndSchliessen(amBrett = true)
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
            tippe("Regelbuch")
            warteAufWirtschaftsuebersicht()
            vonWirtschaftZuMilitaer()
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
    fun gewaehlterSpielstandErfordertBestaetigungVorDemHosten() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        org.junit.Assume.assumeTrue(context.packageName.endsWith(".mk3test"))
        val ablage = RoomSpielPersistenz.oeffnen(context).spielAblage
        val id = System.currentTimeMillis()
        val host = WlanMehrspielerLaufzeit.zustand.value.host
        val start = Kuestenprobe.start()
        val eintrag = SpielstandUebersicht(id, start.spieler.map { it.name }, start.rundenzähler)
        runBlocking { ablage.spielSpeichern(GespeichertesSpiel(id, start)) }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { szene ->
                szene.onActivity { activity ->
                    activity.setContent { CZBTheme { SpielLaden({}, { _, _ -> }, {}, listOf(eintrag)) } }
                }
                tippe("Spielnummer: $id")
                tippe("Im WLAN fortsetzen")
                warteAufSichtbarenText("✓ Ausgewählt")
                warteAufSichtbarenText("Spiel $id")
                tippe("Hosten")
                warteAufSichtbarenText("Spiel $id im WLAN bereitstellen?")
                warteAufSichtbarenText("Runde 12 · 3 Plätze\nBruno, Clara, Anna")
                tippe("Abbrechen")
                tippe("Zurück")
                warteAufSichtbarenText("Im WLAN fortsetzen")
                assertTrue(host == WlanMehrspielerLaufzeit.zustand.value.host)
            }
        } finally {
            runBlocking { ablage.spielLoeschen(id) }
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
                    tippe("Mehr")
                    katalogOeffnenUndSchliessen(amBrett = true)
                }
            }
        } finally {
            WlanMehrspielerLaufzeit.verbindungVerlassen()
            runBlocking { ablage.spielLoeschen(spielId) }
        }
    }

    @Test
    fun vollbildBeiKatalogUndWlanWechseln() {
        val test = InstrumentationRegistry.getInstrumentation()
        val pruefung = LeistenPruefung()
        fun wechseln(taste: String, ziel: String) {
            test.runOnMainSync { pruefung.schritt = taste }
            tippe(taste)
            warteAufSichtbarenText(ziel)
            test.uiAutomation.waitForIdle(250, 3000)
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            warteAufSichtbarenText("Schnellspiel")
            pruefeVollbild("Hauptmenü")
            test.runOnMainSync { Choreographer.getInstance().postFrameCallback(pruefung) }
            try {
                wechseln("Partie gründen", "Netzwerkpartie")
                wechseln("Netzwerkpartie", "Maximale Spieler")
                wechseln("Zurück", "Schnellspiel")
                wechseln("Spiel beitreten", "Eigenes Spielerprofil")
                wechseln("Zurück", "Schnellspiel")
                wechseln("Regelbuch", "Interaktiver Katalog")
                test.runOnMainSync { pruefung.schritt = "Interaktiver Katalog" }
                tippe("Interaktiver Katalog")
                warteAufWirtschaftsuebersicht()
                wechseln("Schließen", "Schnellspiel")
            } finally {
                test.runOnMainSync { Choreographer.getInstance().removeFrameCallback(pruefung) }
            }
            assertTrue(pruefung.bilder > 0)
            pruefung.auswerten()
        }
    }

    @Test
    fun regelbuchUndPdfBehaltenBeimFensterwechselDasVollbild() {
        ActivityScenario.launch(MainActivity::class.java).use {
            tippe("Regelbuch")
            warteAufSichtbarenText("Regelwerk als PDF")
            katalogBild("regelbuch-auswahl")
            pruefeVollbild("Regelbuch-Auswahl")
            tippe("Regelwerk als PDF")
            warteAufSichtbarenText("Inhalt")
            pruefeVollbild("Regelwerk")
            katalogBild("regelwerk-pdf")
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

    private fun regelbuchOeffnen() {
        tippe("Regelbuch")
        tippe("Interaktiver Katalog")
    }

    private fun katalogOeffnenUndSchliessen(amBrett: Boolean = false) {
        if (amBrett) tippe("Regelbuch") else regelbuchOeffnen()
        warteAufWirtschaftsuebersicht()
        if (amBrett) {
            katalogBild("reiter-regelbuch")
            tippe("Regelwerk als PDF")
            warteAufSichtbarenText("Inhalt")
            pruefeVollbild("PDF unter Mehr")
            katalogBild("reiter-pdf")
            tippe("Partie")
            warteAufSichtbarenText("Zurück zum Brett")
            tippe("Regelbuch")
            warteAufWirtschaftsuebersicht()
        }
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

    private fun vonWirtschaftZuMilitaer() {
        tippe("Wirtschaft")
        // Beim Einklappen wandert die nächste Kapitelüberschrift nach oben.
        InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(250, 4000)
        tippe("Militär")
    }

    private fun warteAufWirtschaftsuebersicht() {
        val titel = "3D-Modelle der Wirtschaftsübersicht"
        warteAufKnoten(titel) { it.contentDescription?.toString() == titel }
        // Die Position der Reiter steht erst nach der Vollbildumschaltung fest.
        InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(250, 4000)
    }

    private fun warteAufRinge(titel: String) {
        warteAufKnoten("Ertragsringe von $titel") { it.contentDescription?.startsWith("$titel in 3D. Ring 1 ") == true }
    }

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

internal fun katalogBild(name: String, wartezeit: Long = 1600) {
    if (InstrumentationRegistry.getArguments().getString("bilder") != "true") return
    val test = InstrumentationRegistry.getInstrumentation()
    SystemClock.sleep(wartezeit) // Auf den ersten gerenderten Filament-Frame warten.
    test.uiAutomation.waitForIdle(400, 4000)
    val bild = requireNotNull((0..3).firstNotNullOfOrNull { versuch ->
        if (versuch > 0) SystemClock.sleep(500)
        test.uiAutomation.takeScreenshot()
    }) { "Keine Bildschirmaufnahme für $name" }
    java.io.File(test.targetContext.getExternalFilesDir(null), "$name.png").outputStream().use {
        bild.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
    }
    bild.recycle()
}
