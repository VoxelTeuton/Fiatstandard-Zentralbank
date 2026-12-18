package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.BeobachtungsAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.kategorien.Spielmenü
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielui.SpielUiZustand
import de.teutonstudio.zentralbank.spielui.WlanPartieHud
import de.teutonstudio.zentralbank.testdaten.Kuestenprobe
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class WirtschaftsKameraUiTest {
    @Test
    fun frachterUndBohrinselUeberDieOrtslisteVerbinden() {
        val stand = Kuestenprobe.mitWasseroel(schiff = false)
        val bau = Bauzustand()
        val uebernommen = mutableListOf<SpielEreignis>()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = false) {
                    Spielmenü(stand, "", null, {}, {}, {}, modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                        baut = bau.offen, beiBauen = { bau.oeffnen() }) { frei ->
                        KartenSpielBildschirm(stand, {}, {}, {}, kompakteZentrale = true, bau = bau,
                            spielrandFreiraum = frei, beiBauplanAusLager = { uebernommen.addAll(it.flatten()); true })
                    }
                }
            } }
            fun druecke(text: String) {
                tippe(warteAuf(text, { k -> k.text?.takeIf { k.isEnabled && it.toString().startsWith(text) } }))
                automation.waitForIdle(250, 3000)
            }
            druecke("Bauen")
            druecke("Frachter & Öl")
            druecke("Hafen (0, 0)")
            druecke("Frachter bauen")
            warteAuf("Bauplan (1)")
            druecke("Frachter & Öl")
            druecke("Bohrinseln")
            druecke("Wasseröl")
            druecke("Bohrinsel")
            warteAuf("Bauplan (2)")
            druecke("Frachter & Öl")
            druecke("Hafen (0, 0)")
            druecke("Frachter einsetzen")
            druecke("Ziele")
            druecke("Bohrinseln")
            druecke("Bohrinsel · 0 Rohöl")
            druecke("Bauplan (3)")
            druecke("Aus Lager in den Zugplan")
            scenario.onActivity {
                assertEquals(3, uebernommen.size)
                val aktion = (uebernommen.last() as SpielEreignis.OffshoreAusgefuehrt).aktion
                assertEquals(SpielAktion.Offshore.OelauftragSetzen(Kuestenprobe.bruno,
                    Kuestenprobe.wasserOel, Kuestenprobe.ost, "frachter-1"), aktion)
            }
        }
    }

    @Test
    fun hafenZeigtFrachtroutenUndPanzerFaehrtMitDemFrachter() {
        val probe = Kuestenprobe.mitWasseroel()
        val karte = requireNotNull(probe.karte)
        val ost = Kuestenprobe.ost
        val west = Kuestenprobe.west
        val spieler = Kuestenprobe.bruno
        val start = karte.belegung.kanten.first().position
        val ziel = KartenKante.zwischen(west, KartenEcke(-9, -2))
        val wasserweg = requireNotNull(karte.kuerzesterWasserweg(ost, west))
        val haefen = karte.belegung.ecken.map { if (it.position == ost) it.copy(typ = EckGebaeudeTyp.GROSSHAFEN) else it } +
            EckBelegung(west, EckGebaeudeTyp.HAFEN, spieler)
        val oel = Frachter("frachter-2", spieler, ost)
        val spiel = probe.copy(
            karte = karte.copy(belegung = karte.belegung.copy(ecken = haefen,
                seewege = listOf(SeewegBelegung(probe.flotte.single().id, ost, west, spieler, FrachtRichtung.BEIDE)),
                kriegseinheiten = listOf(KriegsEinheitBelegung("p", KriegsEinheitTyp.PANZER, spieler, ort = KartenOrt.Kante(start))))),
            bohrinseln = listOf(Bohrinsel(Kuestenprobe.wasserOel, spieler)),
            flotte = probe.flotte + oel,
            naechsteSeewegNummer = 3,
            oelauftraege = listOf(Oelauftrag(oel.id, spieler, Kuestenprobe.wasserOel, ost, true)),
            spieler = probe.spieler.map { it.copy(rohstoffe = mapOf(Rohstoff.DIESEL to 2, Rohstoff.SCHWEROEL to wasserweg.size)) },
        )
        val empfangen = java.util.concurrent.LinkedBlockingQueue<SpielEreignis>()
        var kamera: BetrachtungsTransformationsStatus? = null
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = false) {
                    Spielmenü(spiel, "", null, {}, {}, {}, modifier = Modifier.fillMaxSize().safeDrawingPadding()) { frei ->
                        kamera = LocalPartieKamera.current
                        KartenSpielBildschirm(spiel, { empfangen.add(it) }, {}, {},
                            kompakteZentrale = true, spielrandFreiraum = frei)
                    }
                }
            } }
            warteAuf("Wirtschaftlich")
            val ursprung = IntArray(2)
            scenario.onActivity {
                it.findViewById<View>(android.R.id.content).getLocationOnScreen(ursprung)
                requireNotNull(kamera).setze(BetrachtungsTransformation(zoom = 1.65f, neigungGrad = 90f, fokusX = -3f))
            }
            fun tippeHafen() {
                automation.waitForIdle(300, 5000)
                var ort = Offset.Zero
                scenario.onActivity {
                    ort = requireNotNull(Spielbrett3DInstrumentierung.bauwerkProjektion?.invoke(KartenOrt.Ecke(ost)))
                }
                tippe(ursprung[0] + ort.x, ursprung[1] + ort.y)
            }
            fun tippeKante(kante: KartenKante) {
                val (a, b) = angrenzendeFelder(kante).map { requireNotNull(projiziereFeld(scenario, it)) }
                val mitte = (a + b) / 2f
                tippe(ursprung[0] + mitte.x, ursprung[1] + mitte.y)
            }
            fun pruefeFarben(vararg farben: Int) {
                val ende = SystemClock.uptimeMillis() + 8000
                do {
                    SystemClock.sleep(300)
                    val bild = requireNotNull(automation.takeScreenshot())
                    val pixel = IntArray(bild.width * bild.height)
                    bild.getPixels(pixel, 0, bild.width, 0, 0, bild.width, bild.height)
                    bild.recycle()
                    if (farben.all { farbe -> pixel.count { it == farbe } > 100 }) return
                } while (SystemClock.uptimeMillis() < ende)
                error("Fahrspuren fehlen auf der Karte.")
            }
            val gold = 0xFFFFC45B.toInt()
            val tuerkis = 0xFF63DDE1.toInt()
            pruefeFarben(gold)
            tippeHafen()
            pruefeFarben(gold, tuerkis)
            tippe(warteAuf("Wirtschaftlich"))
            tippe(warteAuf("Handelsweginfo"))
            warteAuf("Handelsweg wählen")
            tippeHafen()
            warteAuf("2 Frachtrouten am Hafen")
            tippe(warteAuf("Handelsweginfo"))
            tippe(warteAuf("Militärisch"))
            warteAuf("Militärisch")
            automation.waitForIdle(300, 5000)
            tippeKante(start)
            tippe(warteAuf("1 Truppe bewegen"))
            warteAuf("Zielkante wählen")
            tippeKante(ziel)
            warteAuf("1 Panzer · ${wasserweg.size + 1} Kanten")
            warteAufKarteninhalt("${wasserweg.size} × Schweröl")
            warteAufKarteninhalt("2 × Diesel")
            tippe(warteAuf("Bestätigen"))
            val zug = empfangen.poll(5, java.util.concurrent.TimeUnit.SECONDS) as SpielEreignis.KriegsEinheitenBewegt
            assertEquals(wasserweg + ziel, zug.weg)
        }
    }

    @Test
    fun militaeransichtZeigtSpielerfarbenAufKarteUndBrett() = pruefeMilitaeransicht(wlan = false)

    @Test
    fun wlanMilitaeransichtZeigtSpielerfarbenAufKarteUndBrett() = pruefeMilitaeransicht(wlan = true)

    @Test
    fun truppeBewegtSichNachEinemTippenAufDasFernziel() {
        val probe = militaerProbe()
        val route = probeBewegung()
        val karte = requireNotNull(probe.karte)
        val belegung = karte.belegung
        val truppe = belegung.kriegseinheiten.single { it.position == route.weg.last() }
        val spiel = probe.copy(
            spieler = probe.spieler.map { it.copy(rohstoffe = mapOf(Rohstoff.DIESEL to 13)) },
            karte = karte.copy(
                gelaendefelder = karte.gelaendefelder.map {
                    if (it.position in angrenzendeFelder(route.start)) GelaendeFeld(it.position, GelaendeTyp.GEBIRGE) else it
                },
                belegung = belegung.copy(
                    kanten = belegung.kanten + KantenBelegung(route.weg[1], erbautVon = truppe.besitzer),
                    kriegseinheiten = belegung.kriegseinheiten + truppe.copy(id = "zweite"),
                ),
            ),
        )
        val empfangen = java.util.concurrent.LinkedBlockingQueue<SpielEreignis>()
        var kamera: BetrachtungsTransformationsStatus? = null
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = false) {
                    Spielmenü(spiel, "", null, {}, {}, {}, modifier = Modifier.fillMaxSize().safeDrawingPadding()) { freiraum ->
                        kamera = LocalPartieKamera.current
                        KartenSpielBildschirm(spiel, { empfangen.add(it) }, {}, {},
                            kompakteZentrale = true, spielrandFreiraum = freiraum)
                    }
                }
            } }
            tippe(warteAuf("Wirtschaftlich"))
            tippe(warteAuf("Militärisch"))
            warteAuf("Militärisch")
            tippe(warteAuf("Karte", { it.text?.takeIf { text -> text.toString() == "Karte" } }))
            automation.waitForIdle(300, 5000)
            val ursprung = IntArray(2)
            scenario.onActivity {
                it.findViewById<View>(android.R.id.content).getLocationOnScreen(ursprung)
                requireNotNull(kamera).setze(BetrachtungsTransformation(zoom = 2.13f, neigungGrad = 90f, fokusZ = -2f))
            }
            automation.waitForIdle(500, 5000)
            fun tippeKante(kante: KartenKante) {
                val (a, b) = angrenzendeFelder(kante).map { requireNotNull(projiziereFeld(scenario, it)) }
                val mitte = (a + b) / 2f
                tippe(ursprung[0] + mitte.x, ursprung[1] + mitte.y)
            }
            tippeKante(route.weg.last())
            tippe(warteAuf("2 Truppen bewegen"))
            warteAuf("Zielkante wählen")
            tippeKante(route.start)
            warteAuf("2 Panzer · 3 Kanten")
            val schiene = warteAuf("Schiene")
            val gelaende = warteAuf("Gelände")
            val gebirge = warteAuf("Gebirge")
            assertTrue(schiene.top < gelaende.top && gelaende.top < gebirge.top)
            for ((zeile, menge) in listOf(schiene to 1, gelaende to 3, gebirge to 9, warteAuf("Gesamt") to 13)) {
                val verbrauch = warteAufKarteninhalt("$menge × Diesel")
                assertTrue(verbrauch.bottom >= zeile.top && verbrauch.top <= zeile.bottom)
            }
            assertEquals(null, suche(automation.rootInActiveWindow, "Diesel") { it.text })
            if (InstrumentationRegistry.getArguments().getString("fotos") == "1") {
                automation.waitForIdle(300, 5000)
                val bild = requireNotNull(automation.takeScreenshot())
                InstrumentationRegistry.getInstrumentation().targetContext.openFileOutput("Kosten.png", 0).use {
                    bild.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                }
                bild.recycle()
            }
            tippe(warteAuf("Bestätigen"))
            val zug = empfangen.poll(5, java.util.concurrent.TimeUnit.SECONDS) as SpielEreignis.KriegsEinheitenBewegt
            assertEquals(route.weg.dropLast(1).reversed() + route.start, zug.weg)
        }
    }

    private fun pruefeMilitaeransicht(wlan: Boolean) {
        val spiel = militaerProbe()
        val bewegungen = listOf(probeBewegung())
        val ui = if (wlan) SpielUiZustand(beobachtung = BeobachtungsAuswertung.fuerSpieler(
            spiel, Kuestenprobe.bruno, mitMilitaer = true), geplanteBewegungen = bewegungen) else null
        val instrumentierung = InstrumentationRegistry.getInstrumentation()
        var kamera: BetrachtungsTransformationsStatus? = null
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = false) {
                    val rahmen = Modifier.fillMaxSize().safeDrawingPadding()
                    if (ui != null) WlanPartieHud(ui, {}, {}, modifier = rahmen)
                    else Spielmenü(spiel, "", null, {}, {}, {}, modifier = rahmen) { freiraum ->
                        kamera = LocalPartieKamera.current
                        KartenSpielBildschirm(spiel, {}, {}, {}, kompakteZentrale = true, spielrandFreiraum = freiraum,
                            geplanteBewegungen = bewegungen)
                    }
                }
            } }
            fun foto(name: String, blick: BetrachtungsTransformation) {
                if (!wlan) scenario.onActivity { requireNotNull(kamera).setze(blick) }
                automation.waitForIdle(300, 5000)
                val ende = SystemClock.uptimeMillis() + 15000
                val ursprung = IntArray(2)
                scenario.onActivity { it.findViewById<View>(android.R.id.content).getLocationOnScreen(ursprung) }
                do {
                    SystemClock.sleep(400)
                    val bild = automation.takeScreenshot() ?: continue
                    val pixel = IntArray(bild.width * bild.height)
                    bild.getPixels(pixel, 0, bild.width, 0, 0, bild.width, bild.height)
                    // Die 3D-Oberfläche und Compose werden getrennt veröffentlicht. Beide
                    // äußeren Landfelder müssen bereits an der aktuellen Kameraposition liegen.
                    val land = listOf(-6, 5).all { spalte ->
                        val ort = projiziereFeld(scenario, KartenFeld(0, spalte, DreieckHaelfte.UNTEN)) ?: return@all false
                        val x = ursprung[0] + ort.x.toInt()
                        val y = ursprung[1] + ort.y.toInt()
                        if (x !in 0 until bild.width || y !in 0 until bild.height) return@all false
                        val farbe = pixel[y * bild.width + x]
                        android.graphics.Color.green(farbe) > android.graphics.Color.blue(farbe)
                    }
                    val sichtbar = land && pixel.count { it == 0xFF3F6FAF.toInt() } > 150 &&
                        pixel.count { it == 0xFFA85D00.toInt() } > 150
                    if (sichtbar && !wlan && InstrumentationRegistry.getArguments().getString("fotos") == "1") {
                        instrumentierung.targetContext.openFileOutput(name, 0).use {
                            bild.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                    bild.recycle()
                    if (sichtbar) return
                } while (SystemClock.uptimeMillis() < ende)
                error("Die beiden Spielerfarben und der erwartete Kartenausschnitt sind nicht gemeinsam sichtbar.")
            }
            tippe(warteAuf("Wirtschaftlich"))
            tippe(warteAuf("Militärisch"))
            warteAuf("Militärisch")
            foto("Brett.png", BetrachtungsTransformation(zoom = 1.78f, neigungGrad = 48f, azimutGrad = 7f, fokusZ = -2f))
            if (!wlan) {
                pruefePfadfahrt(scenario, requireNotNull(kamera))
                val vorher = requireNotNull(kamera).transformation
                tippe(warteAufKarteninhalt("Brett um 15° nach rechts drehen"))
                warteAuf("22°")
                automation.waitForIdle(250, 5000)
                scenario.onActivity { assertEquals(vorher.copy(azimutGrad = 22f), requireNotNull(kamera).transformation) }
            }
            tippe(warteAuf("Karte", { it.text?.takeIf { text -> text.toString() == "Karte" } }))
            automation.waitForIdle(250, 5000)
            foto("Karte.png", BetrachtungsTransformation(zoom = 2.13f, neigungGrad = 90f, fokusZ = -2f))
            tippe(warteAuf("Militärisch"))
            tippe(warteAuf("Strategisch"))
            tippe(warteAuf("Strategisch"))
            tippe(warteAuf("Wirtschaftlich"))
            tippe(warteAuf("Wirtschaftlich"))
            tippe(warteAuf("Handelsweginfo"))
            warteAuf("Handelsweg wählen")
            foto("Handelsnetz.png", BetrachtungsTransformation(zoom = 1.8f, neigungGrad = 90f, fokusZ = -2f))
            if (!wlan) {
                tippe(warteAuf("Hafen (-4, 4) → Hafen (-12, 4)"))
                warteAuf("Offen", { it.text?.takeIf { text -> text.toString() == "Offen" } })
                automation.waitForIdle(200, 3000)
                pruefePfadfahrt(scenario, requireNotNull(kamera), mitAuswahl = true)
            }
        }
    }

    /** Während der Bewegung prüfen, ohne wie bei den Standbildern auf ein passendes Bild zu warten. */
    private fun pruefePfadfahrt(
        scenario: ActivityScenario<MainActivity>,
        kamera: BetrachtungsTransformationsStatus,
        mitAuswahl: Boolean = false,
    ) {
        val start = kamera.transformation
        var schritt = 0
        lateinit var brett: View
        val fahrt = object : Runnable {
            override fun run() {
                kamera.setze(start.copy(fokusX = start.fokusX + .65f * sin(++schritt * .13f)))
                brett.postOnAnimation(this)
            }
        }
        scenario.onActivity {
            brett = it.findViewById(android.R.id.content)
            brett.postOnAnimation(fahrt)
        }
        try {
            repeat(6) { index ->
                SystemClock.sleep(60)
                val bild = requireNotNull(automation.takeScreenshot())
                val pixel = IntArray(bild.width * bild.height)
                bild.getPixels(pixel, 0, bild.width, 0, 0, bild.width, bild.height)
                bild.recycle()
                assertTrue("Pfade bei Kamerafahrt in Bild $index ausgeblendet",
                    pixel.count { it == 0xFF3F6FAF.toInt() } > 150 && pixel.count { it == 0xFFA85D00.toInt() } > 150)
                if (mitAuswahl) assertTrue("Ausgewählte Route in Bild $index ausgeblendet",
                    pixel.count { it == 0xFF63DDE1.toInt() } > 80)
            }
        } finally {
            scenario.onActivity {
                brett.removeCallbacks(fahrt)
                kamera.setze(start)
            }
        }
        assertTrue("Kamera hat sich nicht bewegt", schritt > 1)
    }

    @Test
    fun karteWechseltLokalInDieDraufsichtUndZurueck() = pruefeDraufsicht(wlan = false)

    @Test
    fun bauUndAktionsleisteBehaltenZoomUndKartenausschnitt() {
        val spiel = Kuestenprobe.mitWasseroel()
        val bau = Bauzustand()
        var kamera: BetrachtungsTransformationsStatus? = null
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = false) {
                    Spielmenü(spiel, "", null, {}, {}, {}, modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                        baut = bau.offen, beiBauen = { if (bau.offen) bau.minimieren() else bau.oeffnen() },
                        beiKategorie = {}) { frei ->
                        kamera = LocalPartieKamera.current
                        KartenSpielBildschirm(spiel, {}, {}, {}, kompakteZentrale = true, bau = bau,
                            spielrandFreiraum = frei)
                    }
                }
            } }
            fun druecke(text: String) = tippe(warteAuf(text, { k -> k.text?.takeIf { it.toString() == text } }))
            druecke("Karte")
            warteAufKarteninhalt("Karte um 15° nach links drehen")
            scenario.onActivity {
                val blick = requireNotNull(kamera)
                blick.zoome(1.7f)
                blick.dreheUmFokus(23f, 0f)
                blick.verschiebeInEbene(.5f, .25f)
            }
            // Zwei projizierte Feldmitten prüfen auch den tatsächlichen Maßstab der 3D-Szene.
            fun punkte(): List<Offset> {
                automation.waitForIdle(300, 5000)
                return listOf(-2, 2).map { zeile ->
                    requireNotNull(projiziereFeld(scenario, KartenFeld(zeile, 1 - zeile / 2, DreieckHaelfte.UNTEN)))
                }
            }
            val vorher = punkte()
            fun pruefe(schritt: String) {
                val jetzt = punkte()
                for (i in vorher.indices) assertTrue("$schritt verschiebt Feld $i von ${vorher[i]} nach ${jetzt[i]}",
                    (jetzt[i] - vorher[i]).getDistance() < 1f)
            }
            druecke("Aktionen")
            warteAuf("Verarbeitung")
            pruefe("Aktionen öffnen")
            druecke("Aktionen")
            pruefe("Aktionen schließen")
            druecke("Bauen")
            warteAuf("Bauplan (0)")
            pruefe("Bauen öffnen")
            tippe(warteAufKarteninhalt("Baumodus minimieren"))
            pruefe("Bauen minimieren")
        }
    }

    @Test
    fun karteWechseltImWlanInDieDraufsichtUndZurueck() = pruefeDraufsicht(wlan = true)

    private fun pruefeDraufsicht(wlan: Boolean) {
        val spiel = Kuestenprobe.start()
        val ui = SpielUiZustand(beobachtung = BeobachtungsAuswertung.fuerSpieler(spiel, Kuestenprobe.bruno))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = false) {
                    val rahmen = Modifier.fillMaxSize().safeDrawingPadding()
                    if (wlan) WlanPartieHud(ui, {}, {}, modifier = rahmen) else {
                        Spielmenü(spiel, "", null, {}, {}, {}, modifier = rahmen) { freiraum ->
                            KartenSpielBildschirm(spiel, {}, {}, {}, kompakteZentrale = true, spielrandFreiraum = freiraum)
                        }
                    }
                }
            } }
            fun taste(text: String) = warteAuf(text, { knoten -> knoten.text?.takeIf { it.toString() == text } })
            // Gleich weit rechts von der Mittelachse, aber in unterschiedlichen Zeilen.
            fun feld(zeile: Int) = requireNotNull(projiziereFeld(scenario,
                KartenFeld(zeile, 1 - zeile / 2, DreieckHaelfte.UNTEN)))
            val brett = taste("Brett")
            val karte = taste("Karte")
            assertTrue(brett.right <= karte.left && karte.right <= taste("Handel").left)
            fun pruefeLeiste(ziel: String) {
                val aktionen = taste("Aktionen")
                val ansicht = taste("Wirtschaftlich")
                val links = warteAufKarteninhalt("$ziel um 15° nach links drehen")
                val rechts = warteAufKarteninhalt("$ziel um 15° nach rechts drehen")
                assertTrue(aktionen.right <= ansicht.left && ansicht.right <= links.left && links.right <= rechts.left)
                for (taste in listOf(ansicht, links, rechts)) {
                    assertTrue("$ziel liegt außerhalb der unteren Leiste", aktionen.centerY() in taste.top..taste.bottom)
                }
            }
            val szene = Rect()
            scenario.onActivity { it.findViewById<View>(android.R.id.content).getGlobalVisibleRect(szene) }
            tippe(brett)
            pruefeLeiste("Brett")
            val ansichtsTaste = taste("Wirtschaftlich")
            tippe(ansichtsTaste)
            val strategisch = taste("Strategisch")
            val militaerisch = taste("Militärisch")
            assertTrue(strategisch.right <= militaerisch.left)
            assertTrue(strategisch.centerY() in militaerisch.top..militaerisch.bottom)
            assertTrue(strategisch.bottom <= ansichtsTaste.top)
            // Ein Klick außerhalb schließt nur die zweite Leiste und wechselt nicht die Kamera.
            tippe(karte)
            pruefeLeiste("Brett")
            tippe(ansichtsTaste)
            taste("Strategisch")
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            pruefeLeiste("Brett")
            tippe(ansichtsTaste)
            tippe(taste("Strategisch"))
            taste("Aktionen")
            val neueTaste = taste("Strategisch")
            assertEquals(ansichtsTaste.centerY(), neueTaste.centerY())
            tippe(neueTaste)
            tippe(taste("Wirtschaftlich"))
            pruefeLeiste("Brett")
            automation.waitForIdle(150, 5000)
            val vorher = feld(-2)
            assertTrue(abs(vorher.x - feld(2).x) > 1f)
            tippe(warteAufKarteninhalt("Brett um 15° nach links drehen"))
            taste("345°")
            automation.waitForIdle(250, 5000)
            val gedreht = feld(-2)
            assertTrue((gedreht - vorher).getDistance() > 1f)
            tippe(karte)
            pruefeLeiste("Karte")
            taste("0°")
            automation.waitForIdle(150, 5000)
            val oben = feld(-2)
            val unten = feld(2)
            assertEquals(oben.x, unten.x, .5f)
            assertTrue(oben.y < unten.y)
            if (wlan) {
                tippe(taste("Handel"))
                warteAuf("Handelsgüter")
                tippe(taste("Schließen"))
                automation.waitForIdle(150, 5000)
                assertTrue((feld(-2) - oben).getDistance() < 1f)
            }
            pinchMitDrift(szene, auseinanderziehen = true)
            automation.waitForIdle(150, 5000)
            assertEquals(feld(-2).x, feld(2).x, .5f)
            assertTrue(feld(2).y - feld(-2).y > unten.y - oben.y)
            fun pruefeWinkel(erwartet: Float) {
                val ende = SystemClock.uptimeMillis() + 3000
                var grad: Float
                do {
                    SystemClock.sleep(40)
                    val achse = feld(2) - feld(-2)
                    grad = Math.toDegrees(atan2(-achse.x, achse.y).toDouble()).toFloat()
                } while (abs(grad - erwartet) > .2f && SystemClock.uptimeMillis() < ende)
                assertEquals(erwartet, grad, .2f)
            }
            val links = warteAufKarteninhalt("Karte um 15° nach links drehen")
            val rechts = warteAufKarteninhalt("Karte um 15° nach rechts drehen")
            tippe(links)
            pruefeWinkel(-15f)
            repeat(2) { tippe(rechts) }
            pruefeWinkel(15f)
            val anfang = feld(-2)
            zieheMitMaus(szene, 120f, -60f)
            automation.waitForIdle(150, 5000)
            val verschiebung = feld(-2) - anfang
            assertEquals(120f, verschiebung.x, 2f)
            assertEquals(-60f, verschiebung.y, 2f)
            zweiFinger(szene, drehung = 21f) { pruefeWinkel(36f) }
            pruefeWinkel(30f)
            tippe(brett)
            taste("345°")
            automation.waitForIdle(250, 5000)
            assertTrue((feld(-2) - gedreht).getDistance() < 1f)
            tippe(warteAufKarteninhalt("Brett um 15° nach rechts drehen"))
            taste("0°")
            automation.waitForIdle(250, 5000)
            assertTrue((feld(-2) - vorher).getDistance() < 1f)
        }
    }

    @Test
    fun bauplanungMitRingUndDirekterSchienenfolge() {
        val probe = Kuestenprobe.start(stahl = 10)
        val karte = requireNotNull(probe.karte)
        val feld = KartenFeld(-2, 0, DreieckHaelfte.UNTEN)
        val zustand = probe.copy(
            spieler = probe.spieler.map { it.copy(rohstoffe = Rohstoff.entries.associateWith { art -> art.ordinal + 10 }) },
            karte = karte.copy(vorkommen = listOf(
                RohstoffVorkommen(KartenFeld(-3, 4, DreieckHaelfte.UNTEN), VorkommensArt.EISENERZ),
                RohstoffVorkommen(KartenFeld(-2, 4, DreieckHaelfte.UNTEN), VorkommensArt.LEHM),
            ), gelaendefelder = karte.gelaendefelder.map {
                val x = it.position.zeile + it.position.spalte * 2
                when {
                    it.position == feld -> it
                    x < -3 -> it.copy(gelaende = GelaendeTyp.WALD)
                    x >= 5 || it.position.zeile <= -5 -> it.copy(gelaende = GelaendeTyp.GEBIRGE)
                    else -> it
                }
            }),
        )
        val bau = Bauzustand()
        var ursprung = Offset.Zero
        val uebernommen = AtomicInteger()
        var kamera: BetrachtungsTransformationsStatus? = null
        fun foto(name: String) {
            if (InstrumentationRegistry.getArguments().getString("fotos") != "1") return
            automation.waitForIdle(400, 4000)
            var bild = requireNotNull(automation.takeScreenshot())
            if (name == "Wirtschaft" || name == "Strategisch") {
                // Die Leiste kann schon reagieren, bevor Filament nach dem Kamerawechsel
                // das Meer und die Küste der Testkarte vollständig gezeichnet hat.
                val frist = SystemClock.uptimeMillis() + 10_000
                while (true) {
                    var wasser = 0
                    var land = 0
                    for (y in bild.height / 4 until bild.height * 3 / 4 step 8) {
                        for (x in 0 until bild.width step 8) {
                            val pixel = bild.getPixel(x, y)
                            val blau = android.graphics.Color.blue(pixel)
                            val gruen = android.graphics.Color.green(pixel)
                            if (blau - gruen > 25) wasser++
                            if (gruen - blau > 30) land++
                        }
                    }
                    // Beim Zielzoom belegt die Insel den größten Teil der Bildmitte.
                    // Zuvor liegt noch ein herausgezoomtes Bild im Surface-Puffer.
                    val proben = (bild.width / 8) * (bild.height / 16)
                    if (wasser > proben / 20 && land > proben / 4) break
                    bild.recycle()
                    check(SystemClock.uptimeMillis() < frist) { "Gelände oder Wasser fehlt in $name" }
                    SystemClock.sleep(150)
                    bild = requireNotNull(automation.takeScreenshot())
                }
            }
            InstrumentationRegistry.getInstrumentation().targetContext.openFileOutput("$name.png", 0).use {
                bild.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            bild.recycle()
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = false) {
                    Spielmenü(zustand, "", null, {}, {}, {}, modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                        baut = bau.offen, beiBauen = { if (bau.offen) bau.minimieren() else bau.oeffnen() }) { frei ->
                        kamera = LocalPartieKamera.current
                        KartenSpielBildschirm(zustand, {}, {}, {}, kompakteZentrale = true, bau = bau,
                            modifier = Modifier.onGloballyPositioned { ursprung = it.positionOnScreen() },
                            spielrandFreiraum = frei, beiBauplanAusLager = { uebernommen.addAndGet(it.flatten().size); true },
                            beiKartenWerkzeugAusgewaehlt = { _, _ -> error("Einzelentwurf geöffnet") })
                    }
                }
            } }
            fun taste(text: String) = warteAuf(text, { k -> k.text?.takeIf { it.toString() == text } })
            fun zentrieren(neigung: Float) {
                val vorher = requireNotNull(projiziereFeld(scenario, feld))
                scenario.onActivity {
                    requireNotNull(kamera).setze(BetrachtungsTransformation(
                        zoom = if (neigung == 90f) 2.45f else 2.8f, neigungGrad = neigung, fokusZ = -3f))
                }
                // Filament veröffentlicht die neue Projektion erst im nächsten gerenderten Frame.
                val frist = SystemClock.uptimeMillis() + 10_000
                while ((requireNotNull(projiziereFeld(scenario, feld)) - vorher).getDistance() < 5f) {
                    check(SystemClock.uptimeMillis() < frist) { "Die Kamera hat sich nicht bewegt" }
                    SystemClock.sleep(50)
                }
                automation.waitForIdle(400, 5000)
            }
            fun waehle(p: Offset) = tippe(ursprung.x + p.x, ursprung.y + p.y)
            fun kante(a: KartenEcke, b: KartenEcke) {
                val (p, q) = angrenzendeFelder(KartenKante.zwischen(a, b)).map {
                    requireNotNull(projiziereFeld(scenario, it))
                }
                val punkt = (p + q) / 2f
                waehle(punkt)
                automation.waitForIdle(400, 5000)
                scenario.onActivity {
                    if (!bau.strecke) assertEquals("Ziel bei $punkt", KartenOrt.Kante(KartenKante.zwischen(a, b)), bau.ort)
                }
            }
            tippe(taste("Bauen"))
            warteAuf("Feld, Kante oder Ecke antippen")
            zentrieren(48f)
            waehle(requireNotNull(projiziereFeld(scenario, feld)))
            warteAuf("Bauwerk auswählen")
            foto("Ringmenue")
            tippe(warteAufKarteninhalt("Geschäftsbank"))
            warteAuf("Bauplan (1)")
            scenario.onActivity { assertEquals(SpielKartenWerkzeug.GESCHAEFTSBANK, bau.auftraege.single().werkzeug) }
            tippe(warteAufKarteninhalt("Rückgängig"))
            warteAuf("Feld, Kante oder Ecke antippen")
            waehle(requireNotNull(projiziereFeld(scenario, feld)))
            tippe(warteAufKarteninhalt("Landwirtschaft"))
            foto("Landwirtschaft")
            tippe(warteAufKarteninhalt("Viehhof"))
            assertEquals(0, uebernommen.get())
            warteAuf("Bauplan (1)")
            tippe(warteAufKarteninhalt("Baumodus minimieren"))
            tippe(taste("Karte"))
            tippe(taste("Bauen"))
            warteAuf("Bauplan (1)")
            zentrieren(90f)
            foto("Wirtschaft")
            kante(KartenEcke(0, 0), KartenEcke(-2, 0))
            warteAuf("Anschlusskante antippen")
            foto("Kuestenkante")
            scenario.onActivity { assertFalse(bau.auftraege.last().bruecke) }
            assertEquals(null, suche(automation.rootInActiveWindow, "Vormerken") { it.text })
            tippe(warteAufKarteninhalt("Rückgängig"))
            warteAuf("Feld, Kante oder Ecke antippen")
            kante(KartenEcke(0, 0), KartenEcke(-1, -2))
            warteAuf("Anschlusskante antippen")
            automation.waitForIdle(400, 5000)
            foto("Schienen")
            kante(KartenEcke(-1, -2), KartenEcke(-3, -2))
            tippe(taste("Bauplan (2)"))
            warteAuf("2. Strecke · 2 Schienen")
            warteAuf("(0, 0) – (-3, -2)")
            warteAuf("Baukosten · 2 × Bretter, 2 × Stahl")
            foto("Strecke")
            tippe(taste("Kanten anzeigen"))
            warteAuf("Kante (-3, -2) – (-1, -2)")
            tippe(warteAufKarteninhalt("Vorhaben 2 entfernen"))
            warteAuf("Bauplan · 1 Vorhaben")
            scenario.onActivity { assertEquals(SpielKartenWerkzeug.VIEHHOF, bau.auftraege.single().werkzeug) }
            tippe(taste("Zur Karte"))
            warteAuf("Feld, Kante oder Ecke antippen")
            kante(KartenEcke(0, 0), KartenEcke(-1, -2))
            tippe(taste("Strecke beenden"))
            kante(KartenEcke(-1, -2), KartenEcke(-3, -2))
            tippe(taste("Bauplan (3)"))
            tippe(warteAufKarteninhalt("Vorhaben 2 entfernen"))
            warteAuf("Ein späteres Vorhaben benötigt diesen Schritt")
            scenario.onActivity { assertEquals(3, bau.auftraege.size) }
            tippe(taste("Zur Karte"))
            tippe(warteAufKarteninhalt("Rückgängig"))
            warteAuf("Bauplan (2)")
            warteAuf("Feld, Kante oder Ecke antippen")
            tippe(taste("Bauplan (2)"))
            warteAuf("Aus Lager in den Zugplan")
            foto("Bauplan")
            assertEquals(0, uebernommen.get())
            tippe(taste("Aus Lager in den Zugplan"))
            automation.waitForIdle(400, 5000)
            assertEquals(2, uebernommen.get())
            scenario.onActivity { assertTrue(bau.auftraege.isEmpty() && !bau.offen) }
            tippe(taste("Wirtschaftlich"))
            tippe(taste("Strategisch"))
            warteAuf("Strategisch")
            foto("Strategisch")
        }
    }

    @Test
    fun festeRichtungenUndBeidePoleSindAmBrettSichtbar() {
        val hexagon = KartenHexagon(radius = 3)
        val pol = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
        val ausrichtung = androidx.compose.runtime.mutableStateOf(KartenAusrichtung())
        val kamera = BetrachtungsTransformationsStatus()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = true) {
                    Spielbrett3D(Spielbrett3DModell(hexagon, himmelsausrichtung = ausrichtung.value),
                        Modifier.fillMaxSize(), betrachtungsStatus = kamera, spielDarstellung = true)
                }
            } }
            warteAuf("N", { it.text?.takeIf { text -> text.toString() == "N" } })
            scenario.onActivity { ausrichtung.value = KartenAusrichtung(KartenHimmelsmodus.NORDPOL, pol) }
            val nord = warteAuf("Nordpol")
            scenario.onActivity {
                kamera.setze(kamera.transformation.copy(azimutGrad = 100f))
            }
            warteAuf("Nordpol", { it.text }) { it != nord }
            scenario.onActivity { ausrichtung.value = KartenAusrichtung(KartenHimmelsmodus.SUEDPOL, pol) }
            warteAuf("Südpol")
        }
    }

    @Test
    fun startbauErscheintBeimTippenUndVerschwindetBeimZweitenTippen() {
        val hexagon = KartenHexagon(radius = 3)
        val spieler = SpielerId("Anna")
        val bank = BauteilTyp.GESCHAEFTSBANK
        val stand = SpielZustand(
            spieler = listOf(Spieler(spieler, "Anna")),
            karte = Spielkarte(id = "startbau-ui", name = "Startbau", hexagon = hexagon,
                gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) }),
            spielabschnitt = Spielabschnitt.RUNDE_NULL,
            rundeNullRestbestand = mapOf(spieler to mapOf(bank to 1)),
        )
        val bestaetigt = AtomicInteger()
        val feld = KartenFeld(0, -1, DreieckHaelfte.UNTEN)
        val gelaendeVorher = Spielbrett3DInstrumentierung.anzahlGelaendeAufbauten()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = true) {
                    KartenSpielBildschirm(stand, {}, {}, {}, kompakteZentrale = true,
                        beiBauplanAusLager = { bestaetigt.addAndGet(it.size); true })
                }
            } }
            warteAuf("0 platziert · 1 offen")
            val frist = SystemClock.uptimeMillis() + 10_000
            while (Spielbrett3DInstrumentierung.anzahlGelaendeAufbauten() <= gelaendeVorher && SystemClock.uptimeMillis() < frist) {
                SystemClock.sleep(50)
            }
            val spielfeld = IntArray(2)
            scenario.onActivity { it.findViewById<View>(android.R.id.content).getLocationOnScreen(spielfeld) }
            val ziel = requireNotNull(projiziereFeld(scenario, feld))
            fun tippeFeld() = tippe(spielfeld[0] + ziel.x, spielfeld[1] + ziel.y)
            tippeFeld()
            warteAuf("1 platziert · 0 offen")
            assertEquals(0, bestaetigt.get())
            tippeFeld()
            warteAuf("0 platziert · 1 offen")
            tippeFeld()
            warteAuf("1 platziert · 0 offen")
            tippe(warteAuf("Aufstellung bestätigen"))
            warteAuf("0 platziert · 1 offen")
            assertEquals(1, bestaetigt.get())
        }
    }

    @Test
    fun banktafelOeffnetFilialdetailsMitAnschlussUndAnleihen() = pruefeBankdetails(false)

    @Test
    fun wlanBanktafelOeffnetFilialdetailsMitAnschlussUndAnleihen() = pruefeBankdetails(true)

    private fun pruefeBankdetails(wlan: Boolean) {
        val hexagon = KartenHexagon(radius = 3)
        val feld = KartenFeld(0, 0, DreieckHaelfte.UNTEN)
        val anna = SpielerId("anna")
        val anleihe = Anleihe(AnleiheId("anleihe-7"), anna, Geld.mark(100), 500, 8, emissionsRunde = 1)
        val stand = SpielZustand(spieler = listOf(Spieler(anna, "Anna"), Spieler(SpielerId("bert"), "Bert")),
            bankUndOffshoreRegelnAktiv = true, rundenzähler = 4,
            anleihen = mapOf(anleihe.id to anleihe), bankAnleihen = listOf(anleihe.id),
            anleiheBankstandorte = mapOf(anleihe.id to feld),
            karte = Spielkarte(id = "bank", name = "Bank", hexagon = hexagon, gitterringe = true,
                gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
                belegung = KartenBelegung(
                    ecken = listOf(EckBelegung(KartenEcke(0, 0), EckGebaeudeTyp.HAUPTBAHNHOF, anna)),
                    felder = listOf(FeldBelegung(feld, FeldAnlage.Geschaeftsbank)))))
        val ui = SpielUiZustand(beobachtung = BeobachtungsAuswertung.fuerSpieler(stand, anna, mitBankdetails = true))
        val register = AtomicInteger()
        val draufsicht = BetrachtungsTransformationsStatus(BetrachtungsTransformation(
            neigungGrad = BetrachtungsTransformation.DRAUFSICHT_GRAD, azimutGrad = 60f,
        ))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = true) {
                    if (wlan) {
                        CompositionLocalProvider(LocalPartieKamera provides draufsicht) {
                            de.teutonstudio.zentralbank.spielui.SpielUiBildschirm(ui, {}, Modifier.fillMaxSize(),
                                beiAnleihenregisterOeffnen = { register.incrementAndGet() })
                        }
                    } else {
                        KartenSpielBildschirm(stand, {}, {}, {}, kompakteZentrale = true,
                            beiAnleihenregisterOeffnen = { register.incrementAndGet() })
                    }
                }
            } }
            warteAufKarteninhalt("1 Anleihe")
            val ort = KartenOrt.Feld(feld)
            val spielfeld = IntArray(2)
            val ansicht = Rect()
            var bankPixel: Offset? = null
            scenario.onActivity {
                val inhalt = it.findViewById<View>(android.R.id.content)
                inhalt.getLocationOnScreen(spielfeld)
                ansicht.set(spielfeld[0], spielfeld[1], spielfeld[0] + inhalt.width, spielfeld[1] + inhalt.height)
                bankPixel = Spielbrett3DInstrumentierung.bauwerkProjektion?.invoke(ort)
            }
            val mitte = requireNotNull(bankPixel)
            fun tippeBank() = tippe(spielfeld[0] + mitte.x, spielfeld[1] + mitte.y)
            de.teutonstudio.zentralbank.bankTestbild(if (wlan) "bank-draufsicht" else "bank-mit-tafel")
            tippeBank()
            warteBisKarteAusAnsicht(scenario, ort, ansicht, spielfeld)
            if (!wlan) de.teutonstudio.zentralbank.bankTestbild("bank-ohne-tafel")
            tippeBank()
            tippe(warteAufKarteninhalt("1 Anleihe"))
            warteAuf("Hauptbahnhof (0, 0) · Anna")
            warteAuf("Halteslots · 1 belegt · 2 frei")
            warteAuf("Maximale Laufzeit · 15 Runden")
            warteAuf("Anna · anleihe-7")
            warteAuf("100,00 ℳ · 5,00 % Zins · fällig in Runde 10")
            de.teutonstudio.zentralbank.bankTestbild(if (wlan) "bankdetails-wlan" else "bankdetails")
            tippe(warteAuf("Anleihenregister"))
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            assertEquals(1, register.get())
            if (!wlan) {
                tippe(warteAufKarteninhalt("Katalog: Geschäftsbank"))
                warteAuf("Regelbuch")
                warteAuf("Sondervermögen in Mark")
                warteAuf("Unvermögen")
                warteAuf("Tilgung")
                warteAuf("Neuverschuldung")
                de.teutonstudio.zentralbank.bankTestbild("bankregeln")
            }
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun geschaeftsbankZeigtNurDenBestandUndOeffnetDasRegister() {
        val hexagon = KartenHexagon(radius = 3)
        val geometrie = berechneSpielbrettGeometrie(hexagon)
        val dreieck = geometrie.dreiecke.minBy { it.mittelpunkt.let { p -> p.x * p.x + p.z * p.z } }
        val feld = dreieck.position.zuKartenFeld()
        val ort = KartenOrt.Feld(feld)
        val kamera = BetrachtungsTransformationsStatus()
        var modell by mutableStateOf(Spielbrett3DModell(hexagon, feldObjekte = listOf(FeldObjektAuflage(
            dreieck.position, SpielObjektTyp("Geschäftsbank", Color.Green, SpielObjektForm.GESCHAEFTSBANK,
                bankBestand = GeschaeftsbankBestand(8, Geld.cent(1_234)),
                infos = listOf(SpielObjektInfoEintrag("Kosten", "3 × Bretter", mapOf(Rohstoff.BRETTER to 3)))),
        ))))
        val registerAufrufe = AtomicInteger()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = true) {
                    Spielbrett3D(modell, Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
                        betrachtungsStatus = kamera, spielDarstellung = true, zeigeAnsichtsmodi = true,
                        beiAnleihenregisterOeffnen = { registerAufrufe.incrementAndGet() })
                }
            } }
            val bestand = warteAufKarteninhalt("8 Anleihen")
            val rundenzinsen = warteAufKarteninhalt("Rundenzinsen: 12,34 ℳ")
            assertEquals(bestand, rundenzinsen)
            tippe(rundenzinsen)

            val spielfeld = IntArray(2)
            val ansicht = Rect()
            scenario.onActivity {
                val inhalt = it.findViewById<View>(android.R.id.content)
                inhalt.getLocationOnScreen(spielfeld)
                ansicht.set(spielfeld[0], spielfeld[1], spielfeld[0] + inhalt.width, spielfeld[1] + inhalt.height)
            }
            fun bankKarte(passt: (Rect) -> Boolean = { true }) =
                warteAuf("bank-anleihen", { it.viewIdResourceName }, passt)
            fun pruefeAnker(karte: Rect, anker: Offset) {
                assertEquals(spielfeld[0] + anker.x, karte.exactCenterX(), 2f)
                assertEquals(spielfeld[1] + anker.y, karte.bottom.toFloat(), 2f)
            }
            fun bankKarteAmAnker(anker: Offset) = bankKarte { karte ->
                abs(spielfeld[0] + anker.x - karte.exactCenterX()) <= 2f &&
                    abs(spielfeld[1] + anker.y - karte.bottom) <= 2f
            }

            val anker = warteAufProjektion(scenario, ort)
            pruefeAnker(bankKarte(), anker)
            val vorZug = warteAufWeltkarte(scenario, ort)

            scenario.onActivity {
                val bank = modell.feldObjekte.single()
                modell = modell.copy(feldObjekte = listOf(bank.copy(typ = bank.typ.copy(
                    bankBestand = GeschaeftsbankBestand(80, Geld.cent(123_456), modellstufe = 3),
                    modellAsset = SpielbrettModellAsset.GESCHAEFTSBANK_VIELE_ANLEIHEN,
                ))))
            }
            warteAufKarteninhalt("80 Anleihen")
            val weltkarte = warteAufWeltkarte(scenario, ort)
            assertEquals(vorZug.breite, weltkarte.breite, 0.0001f)
            assertEquals(vorZug.hoehe, weltkarte.hoehe, 0.0001f)
            val ankerNachZug = warteAufProjektion(scenario, ort)
            val karteNachZug = bankKarteAmAnker(ankerNachZug)

            val blickVorZoom = kamera.transformation
            pinchMitDrift(ansicht, auseinanderziehen = true)
            scenario.onActivity {
                assertTrue("Die Spreizgeste vergrößert die Brettansicht", kamera.zoom > blickVorZoom.zoom * 1.15f)
                assertTrue("Die versetzte Spreizgeste dreht auch die Kamera",
                    abs(kamera.azimutGrad - blickVorZoom.azimutGrad) > 1f ||
                        abs(kamera.neigungGrad - blickVorZoom.neigungGrad) > 1f)
            }
            val ankerNachZoom = warteAufProjektion(scenario, ort) { (it - ankerNachZug).getDistance() > 5f }
            val karteNachZoom = bankKarteAmAnker(ankerNachZoom)
            assertTrue("Die nähere Tafel erscheint breiter", karteNachZoom.width() > karteNachZug.width())
            assertTrue("Die nähere Tafel erscheint höher", karteNachZoom.height() > karteNachZug.height())
            pruefeWeltgeometrie(weltkarte, warteAufWeltkarte(scenario, ort))

            val zoomVorVerkleinern = kamera.zoom
            pinchMitDrift(ansicht, auseinanderziehen = false)
            scenario.onActivity { assertTrue(kamera.zoom < zoomVorVerkleinern * 0.9f) }
            val ankerNachVerkleinern = warteAufProjektion(scenario, ort) { (it - ankerNachZoom).getDistance() > 5f }
            val karteNachVerkleinern = bankKarteAmAnker(ankerNachVerkleinern)
            assertTrue("Die entferntere Tafel erscheint schmaler", karteNachVerkleinern.width() < karteNachZoom.width())
            assertTrue("Die entferntere Tafel erscheint niedriger", karteNachVerkleinern.height() < karteNachZoom.height())
            pruefeWeltgeometrie(weltkarte, warteAufWeltkarte(scenario, ort))

            scenario.onActivity { kamera.verschiebeInEbene(0.65f, 0.3f) }
            val ankerNachVerschieben = warteAufProjektion(scenario, ort) { (it - ankerNachVerkleinern).getDistance() > 5f }
            pruefeAnker(bankKarteAmAnker(ankerNachVerschieben), ankerNachVerschieben)
            pruefeWeltgeometrie(weltkarte, warteAufWeltkarte(scenario, ort))

            scenario.onActivity { kamera.dreheUmFokus(36f, 0f) }
            val ankerNachDrehung = warteAufProjektion(scenario, ort) { (it - ankerNachVerschieben).getDistance() > 2f }
            pruefeAnker(bankKarteAmAnker(ankerNachDrehung), ankerNachDrehung)
            pruefeWeltgeometrie(weltkarte, warteAufWeltkarte(scenario, ort))

            val blick = kamera.transformation
            scenario.onActivity { kamera.verschiebeInEbene(30f, 0f) }
            warteBisKarteAusAnsicht(scenario, ort, ansicht, spielfeld)
            pruefeWeltgeometrie(weltkarte, warteAufWeltkarte(scenario, ort))
            scenario.onActivity { kamera.setze(blick) }
            bankKarteAmAnker(ankerNachDrehung)

            var letzterAnker = ankerNachDrehung
            repeat(10) { index ->
                scenario.onActivity {
                    kamera.setze(blick.copy(
                        zoom = if (index % 2 == 0) 4.5f else 0.6f,
                        fokusX = if (index % 2 == 0) dreieck.mittelpunkt.x else dreieck.mittelpunkt.x + 1.6f,
                    ))
                }
                letzterAnker = warteAufProjektion(scenario, ort) { (it - letzterAnker).getDistance() > 5f }
                pruefeWeltgeometrie(weltkarte, warteAufWeltkarte(scenario, ort))
            }
            scenario.onActivity { kamera.setze(blick) }

            tippe(warteAuf("Wirtschaftlich"))
            tippe(warteAuf("Militärisch"))
            warteAufKarteninhalt("80 Anleihen")
            val punkt = requireNotNull(projiziereFeld(scenario, feld))
            tippe(spielfeld[0] + punkt.x, spielfeld[1] + punkt.y)
            warteBisKarteAusAnsicht(scenario, ort, ansicht, spielfeld)
            tippe(spielfeld[0] + punkt.x, spielfeld[1] + punkt.y)
            warteAufKarteninhalt("80 Anleihen")
            assertEquals(1, registerAufrufe.get())
            assertTrue(suche(automation.rootInActiveWindow, "Rohstoffkosten") { it.contentDescription } == null)
            assertTrue(suche(automation.rootInActiveWindow, "Objektdetails") { it.text } == null)
            tippe(warteAufKarteninhalt("Katalog: Geschäftsbank"))
            warteAuf("Regelbuch")
            warteAuf("Ausgabe")
            warteAuf("Tilgung")
        }
    }

    @Test
    fun fuenfzigKartenansichtswechselBindenUndLoesenDieVorkommen() {
        val hexagon = KartenHexagon(radius = 12)
        val felder = berechneSpielbrettGeometrie(hexagon).dreiecke
        val arten = listOf(VorkommensArt.KOHLE, VorkommensArt.EISENERZ, VorkommensArt.LEHM, VorkommensArt.ROHOEL)
        val vorkommen = List(48) { index ->
            val art = arten[index % arten.size]
            FeldObjektAuflage(felder[index * 17].position, SpielObjektTyp(art.anzeigeName, Color.Gray,
                SpielObjektForm.MARKIERUNG, modellAsset = SpielbrettModellAsset.fuerVorkommen(art)))
        }
        val ebene = DreieckTyp("Ebene", Color.Green, modellAsset = SpielbrettModellAsset.SPIEL_GELAENDE_EBENE)
        val modell = Spielbrett3DModell(hexagon, auflagen = felder.map { DreieckAuflage(it.position, ebene) },
            feldObjekte = vorkommen, zeigeWasserFlaeche = true)
        val bild = AtomicReference<Pair<KartenAnsicht, Int>>()
        fun warteAufBild(ansicht: KartenAnsicht, schritt: Int) {
            // Öl wird als gemeinsame Fläche gezeichnet. Die übrigen 36 Vorkommen sind GLBs.
            val erwartet = ansicht to (if (ansicht == KartenAnsicht.STRATEGISCH) 36 else 0)
            val ende = SystemClock.uptimeMillis() + 20_000
            while (bild.get() != erwartet && SystemClock.uptimeMillis() < ende) SystemClock.sleep(30)
            assertEquals("Kartenbild nach Wechsel $schritt", erwartet, bild.get())
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                scenario.onActivity { activity ->
                    Spielbrett3DInstrumentierung.beiKartenbild = { ansicht, anzahl -> bild.set(ansicht to anzahl) }
                    activity.setContent {
                        CZBOracleRechnerTheme(darkTheme = true) {
                            Spielbrett3D(modell, Modifier.fillMaxSize().safeDrawingPadding(),
                                spielDarstellung = true, zeigeAnsichtsmodi = true)
                        }
                    }
                }
                val folge = listOf(KartenAnsicht.STRATEGISCH, KartenAnsicht.MILITAERISCH, KartenAnsicht.WIRTSCHAFTLICH)
                var aktuell = KartenAnsicht.WIRTSCHAFTLICH
                warteAufBild(aktuell, 0)
                repeat(50) { index ->
                    val ziel = folge[index % folge.size]
                    tippe(warteAuf(aktuell.titel))
                    tippe(warteAuf(ziel.titel))
                    warteAufBild(ziel, index + 1)
                    aktuell = ziel
                }
                scenario.onActivity { assertFalse(it.isFinishing) }
            } finally {
                scenario.onActivity { Spielbrett3DInstrumentierung.beiKartenbild = null }
            }
        }
    }

    @Test
    fun baukostenFolgenDemBauwerkUndDieAnsichtWechselt() {
        val hexagon = KartenHexagon(radius = 3)
        val geometrie = berechneSpielbrettGeometrie(hexagon)
        val dreieck = geometrie.dreiecke.minBy { it.mittelpunkt.let { p -> p.x * p.x + p.z * p.z } }
        val feld = dreieck.position.zuKartenFeld()
        val ort = KartenOrt.Feld(feld)
        val station = KartenEcke(2, 0)
        val spieler = setOf("Anna")
        val modell = Spielbrett3DModell(hexagon, eckObjekte = listOf(EckObjektAuflage(
            station, SpielObjektTyp("Hauptbahnhof", Color.Green, SpielObjektForm.HAUPTBAHNHOF, spieler = spieler),
        )), feldObjekte = listOf(FeldObjektAuflage(
            dreieck.position,
            SpielObjektTyp("Stahlfabrik", Color.Green, SpielObjektForm.ABBAUEINHEIT, infos = listOf(
                SpielObjektInfoEintrag("Gebäude", "Stahlfabrik"),
                SpielObjektInfoEintrag("Kosten", "3 × Bretter", mapOf(Rohstoff.BRETTER to 3)),
            ), spieler = spieler),
        )))
        val zone = ZonenBeobachtung(
            feld.ecken().first(), EckGebaeudeTyp.BAHNHOF, ZonenVerbindung.ANGESCHLOSSEN,
            ZonenVersorgung.VERSORGT, null, emptyMap(), emptyMap(), emptyMap(), listOf(
                GebaeudeWirtschaft(ort, "STAHLFABRIK", mapOf(Rohstoff.STAHL to 2),
                    mapOf(Rohstoff.KOHLE to 1), WirtschaftsBuchung.MOEGLICH),
            ),
        )
        var wirtschaft by mutableStateOf(WirtschaftsBeobachtung(WirtschaftsStand(listOf(zone), emptyMap())))
        val kamera = BetrachtungsTransformationsStatus(BetrachtungsTransformation(
            zoom = 1.65f, fokusX = dreieck.mittelpunkt.x, fokusZ = dreieck.mittelpunkt.z,
        ))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = true) {
                    Spielbrett3D(modell, Modifier.fillMaxSize(), betrachtungsStatus = kamera,
                        spielDarstellung = true, zeigeAnsichtsmodi = true, wirtschaft = wirtschaft)
                }
            } }
            warteAuf("Wirtschaftlich")
            val spielfeld = IntArray(2)
            var stationPixel: Offset? = null
            scenario.onActivity {
                it.findViewById<View>(android.R.id.content).getLocationOnScreen(spielfeld)
                stationPixel = Spielbrett3DInstrumentierung.bauwerkProjektion?.invoke(KartenOrt.Ecke(station))
            }
            val stationsmitte = requireNotNull(stationPixel)
            tippe(spielfeld[0] + stationsmitte.x, spielfeld[1] + stationsmitte.y)
            warteAufKarteninhalt("Hauptbahnhof")
            scenario.onActivity { assertEquals(null, Spielbrett3DInstrumentierung.weltkartenGeometrie?.invoke(ort)) }
            val ziel = requireNotNull(projiziereFeld(scenario, feld))
            tippe(spielfeld[0] + ziel.x, spielfeld[1] + ziel.y)
            val kosten = "Rohstoffkosten: 3 × Bretter"
            val vorher = warteAufKarteninhalt(kosten)
            assertEquals(vorher, warteAufKarteninhalt("Ertrag · 2 Stahl"))
            assertEquals(vorher, warteAufKarteninhalt("Verbrauch · 1 Kohle"))
            warteAufKarteninhalt("Hauptbahnhof")
            tippe(warteAufKarteninhalt("Katalog: Hauptbahnhof"))
            warteAuf("Regelbuch")
            warteAuf("Ausgangspunkt des Aufbaus")
            tippe(warteAuf("Schließen"))
            val anker = warteAufProjektion(scenario, ort)
            assertEquals(spielfeld[1] + anker.y, vorher.bottom.toFloat(), 2f)
            val weltkarte = warteAufWeltkarte(scenario, ort)
            scenario.onActivity {
                kamera.setze(kamera.transformation.copy(zoom = 2.15f, fokusX = dreieck.mittelpunkt.x + 1.2f, azimutGrad = 39f))
            }
            val danach = warteAufProjektion(scenario, ort) { (it - anker).getDistance() > 5f }
            val versetzt = warteAufKarteninhalt(kosten) { it != vorher }
            assertEquals(spielfeld[1] + danach.y, versetzt.bottom.toFloat(), 2f)
            pruefeWeltgeometrie(weltkarte, warteAufWeltkarte(scenario, ort))
            scenario.onActivity {
                val mehrErtrag = Rohstoff.entries.associateWith { 9876 }
                wirtschaft = WirtschaftsBeobachtung(WirtschaftsStand(listOf(zone.copy(
                    gebaeude = zone.gebaeude.map { it.copy(plus = mehrErtrag) },
                )), emptyMap()))
            }
            warteAufKarteninhalt("Ertrag · 9876")
            val mehrZeilen = warteAufWeltkarte(scenario, ort)
            assertEquals(weltkarte.breite, mehrZeilen.breite, 0.0001f)
            assertTrue(mehrZeilen.hoehe > weltkarte.hoehe)
            tippe(warteAuf("Wirtschaftlich"))
            tippe(warteAuf("Strategisch"))
            warteAuf("Stahlfabrik")
            assertTrue(suche(automation.rootInActiveWindow, kosten) { it.contentDescription } == null)
            tippe(warteAuf("Strategisch"))
            tippe(warteAuf("Militärisch"))
            warteAuf("Militärisch")
        }
    }

    @Test
    fun karteBleibtBeimKameraOrbitAuswaehlbar() {
        val hexagon = KartenHexagon(radius = 3)
        val ecke = KartenEcke(2, 0)
        val spieler = SpielerId("Anna")
        val karte = Spielkarte(
            id = "wirtschafts-ui", name = "Wirtschaftsprüfung", hexagon = hexagon,
            gelaendefelder = angrenzendeFelder(ecke).map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(ecken = listOf(EckBelegung(ecke, EckGebaeudeTyp.HAUPTBAHNHOF, spieler))),
        )
        val zone = ZonenBeobachtung(
            ecke, EckGebaeudeTyp.HAUPTBAHNHOF, ZonenVerbindung.ANGESCHLOSSEN,
            ZonenVersorgung.SELBSTVERSORGER, null, mapOf(Rohstoff.KOHLE to 6), emptyMap(), emptyMap(),
            listOf(GebaeudeWirtschaft(KartenOrt.Ecke(ecke), "Hauptbahnhof", emptyMap(),
                mapOf(Rohstoff.KOHLE to 3), WirtschaftsBuchung.GEBUCHT)),
        )
        val wirtschaft = WirtschaftsBeobachtung(WirtschaftsStand(listOf(zone), zone.saldo))
        val kamera = BetrachtungsTransformationsStatus()
        val modell = karte.zu3DModell()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    CZBOracleRechnerTheme(darkTheme = true) {
                        Spielbrett3D(modell, Modifier.fillMaxSize(), betrachtungsStatus = kamera,
                            spielDarstellung = true, wirtschaft = wirtschaft)
                    }
                }
            }
            tippe(warteAuf("Wirtschaft"))
            tippe(warteAuf("Reichskreise"))
            val ort = KartenOrt.Ecke(ecke)
            val vorher = warteAufProjektion(scenario, ort)
            scenario.onActivity {
                kamera.setze(kamera.transformation.copy(zoom = 1.65f, azimutGrad = 100f, neigungGrad = 48f))
            }
            warteAufProjektion(scenario, ort) { (it - vorher).getDistance() > 2f }
            tippe(warteAufKarteninhalt("Hauptbahnhof"))
            warteAuf("Hauptbahnhof · Abrechnung")
            warteAuf("Zonensaldo")
            warteAufKarteninhalt("Zonensaldo · Ertrag · 6 Kohle")
            tippe(warteAuf("Schließen"))
            warteAufKarteninhalt("Hauptbahnhof")
        }
    }

    // SceneView continues drawing even when Compose itself has no pending work.
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation

    private fun projiziereFeld(scenario: ActivityScenario<MainActivity>, feld: KartenFeld): Offset? {
        val frist = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < frist) {
            var punkt: Offset? = null
            scenario.onActivity { punkt = Spielbrett3DInstrumentierung.feldProjektion?.invoke(feld) }
            punkt?.let { return it }
            SystemClock.sleep(100)
        }
        return null
    }

    private fun warteAufProjektion(
        scenario: ActivityScenario<MainActivity>,
        ort: KartenOrt,
        passt: (Offset) -> Boolean = { true },
    ): Offset {
        val ende = SystemClock.uptimeMillis() + 10_000
        var position: Offset? = null
        while (SystemClock.uptimeMillis() < ende) {
            scenario.onActivity { position = Spielbrett3DInstrumentierung.wirtschaftsProjektion?.invoke(ort) }
            position?.takeIf(passt)?.let { return it }
            SystemClock.sleep(100)
        }
        throw AssertionError("Die Kamera liefert keine passende Kartenprojektion. Letzte Position $position")
    }

    private fun warteAufWeltkarte(scenario: ActivityScenario<MainActivity>, ort: KartenOrt): WeltkartenGeometrie {
        val ende = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < ende) {
            var geometrie: WeltkartenGeometrie? = null
            scenario.onActivity { geometrie = Spielbrett3DInstrumentierung.weltkartenGeometrie?.invoke(ort) }
            geometrie?.let { return it }
            SystemClock.sleep(100)
        }
        throw AssertionError("Für $ort fehlt eine Tafel in der 3D-Szene.")
    }

    private fun pruefeWeltgeometrie(erwartet: WeltkartenGeometrie, aktuell: WeltkartenGeometrie) {
        assertEquals(erwartet.position.x, aktuell.position.x, 0.0001f)
        assertEquals(erwartet.position.y, aktuell.position.y, 0.0001f)
        assertEquals(erwartet.position.z, aktuell.position.z, 0.0001f)
        assertEquals(erwartet.breite, aktuell.breite, 0.0001f)
        assertEquals(erwartet.hoehe, aktuell.hoehe, 0.0001f)
    }

    private fun warteBisKarteAusAnsicht(
        scenario: ActivityScenario<MainActivity>,
        ort: KartenOrt,
        ansicht: Rect,
        spielfeld: IntArray,
    ) {
        val ende = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < ende) {
            var anker: Offset? = null
            scenario.onActivity { anker = Spielbrett3DInstrumentierung.wirtschaftsProjektion?.invoke(ort) }
            val liegtImBild = anker?.let {
                ansicht.contains((spielfeld[0] + it.x).toInt(), (spielfeld[1] + it.y).toInt())
            } == true
            val karteSichtbar = suche(automation.rootInActiveWindow, "bank-anleihen") { it.viewIdResourceName } != null
            if (!liegtImBild && !karteSichtbar) return
            SystemClock.sleep(100)
        }
        throw AssertionError("Die Banktafel ist weiterhin sichtbar.")
    }

    private fun warteAuf(text: String): Rect = warteAuf(text, { it.text })

    private fun warteAufKarteninhalt(text: String, passt: (Rect) -> Boolean = { true }): Rect =
        warteAuf(text, { it.contentDescription }, passt)

    private fun warteAuf(text: String, inhalt: (AccessibilityNodeInfo) -> CharSequence?,
                        passt: (Rect) -> Boolean = { true }): Rect {
        val ende = SystemClock.uptimeMillis() + 15_000
        var letztePosition: Rect? = null
        while (SystemClock.uptimeMillis() < ende) {
            suche(automation.rootInActiveWindow, text, inhalt)?.let { knoten ->
                knoten.refresh()
                val position = Rect().also(knoten::getBoundsInScreen)
                letztePosition = position
                if (!position.isEmpty && passt(position)) return position
            }
            SystemClock.sleep(100)
        }
        throw AssertionError("Im 3D-Spielbrett fehlt die erwartete Anzeige: $text, letzte Position $letztePosition")
    }

    private fun suche(knoten: AccessibilityNodeInfo?, text: String,
                      inhalt: (AccessibilityNodeInfo) -> CharSequence?): AccessibilityNodeInfo? {
        if (knoten == null || !knoten.refresh()) return null
        if (knoten.isVisibleToUser && inhalt(knoten)?.contains(text) == true) return knoten
        for (index in 0 until knoten.childCount) {
            suche(knoten.getChild(index), text, inhalt)?.let { return it }
        }
        return null
    }

    private fun tippe(position: Rect) {
        tippe(position.exactCenterX(), position.exactCenterY())
    }

    private fun tippe(x: Float, y: Float) {
        val zeit = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { aktion ->
            val ereignis = MotionEvent.obtain(zeit, SystemClock.uptimeMillis(), aktion, x, y, 0)
                .apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            try {
                assertTrue(automation.injectInputEvent(ereignis, true))
            } finally {
                ereignis.recycle()
            }
        }
    }

    private fun zieheMitMaus(ansicht: Rect, dx: Float, dy: Float) {
        val start = SystemClock.uptimeMillis()
        val maus = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_MOUSE }
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP).forEach { aktion ->
            val gedrueckt = aktion != MotionEvent.ACTION_UP
            val punkt = MotionEvent.PointerCoords().apply {
                x = ansicht.exactCenterX() + if (aktion == MotionEvent.ACTION_DOWN) 0f else dx
                y = ansicht.exactCenterY() + if (aktion == MotionEvent.ACTION_DOWN) 0f else dy
                pressure = if (gedrueckt) 1f else 0f
            }
            val ereignis = MotionEvent.obtain(start, SystemClock.uptimeMillis(), aktion, 1,
                arrayOf(maus), arrayOf(punkt), 0, if (gedrueckt) MotionEvent.BUTTON_PRIMARY else 0,
                1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0)
            try {
                assertTrue(automation.injectInputEvent(ereignis, true))
            } finally {
                ereignis.recycle()
            }
        }
    }

    private fun pinchMitDrift(ansicht: Rect, auseinanderziehen: Boolean) =
        zweiFinger(ansicht, auseinanderziehen)

    private fun zweiFinger(ansicht: Rect, auseinanderziehen: Boolean? = null, drehung: Float = 0f,
                           vorLoslassen: () -> Unit = {}) {
        val mitteX = ansicht.exactCenterX()
        val mitteY = ansicht.top + ansicht.height() * 0.72f
        val abstand = minOf(ansicht.width(), ansicht.height()) * 0.06f
        val start = SystemClock.uptimeMillis()
        val zeiger = Array(2) { index -> MotionEvent.PointerProperties().apply {
            id = index
            toolType = MotionEvent.TOOL_TYPE_FINGER
        } }
        fun sende(aktion: Int, anzahl: Int, anteil: Float) {
            val spreizung = when (auseinanderziehen) {
                true -> anteil
                false -> 1f - anteil
                null -> 0f
            }
            val winkel = Math.toRadians((anteil * drehung).toDouble())
            val punkte = Array(anzahl) { index -> MotionEvent.PointerCoords().apply {
                val radius = abstand * (if (index == 0) -1f else 1f + 1.2f * spreizung)
                x = mitteX + radius * cos(winkel).toFloat()
                y = mitteY + radius * sin(winkel).toFloat() + abstand * 0.25f * spreizung
                pressure = 1f
                size = 1f
            } }
            val ereignis = MotionEvent.obtain(start, SystemClock.uptimeMillis(), aktion, anzahl,
                zeiger, punkte, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
            try {
                assertTrue(automation.injectInputEvent(ereignis, true))
            } finally {
                ereignis.recycle()
            }
        }
        val zweiterZeiger = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        sende(MotionEvent.ACTION_DOWN, 1, 0f)
        sende(MotionEvent.ACTION_POINTER_DOWN or zweiterZeiger, 2, 0f)
        repeat(8) { schritt ->
            SystemClock.sleep(16)
            sende(MotionEvent.ACTION_MOVE, 2, (schritt + 1) / 8f)
        }
        vorLoslassen()
        sende(MotionEvent.ACTION_POINTER_UP or zweiterZeiger, 2, 1f)
        sende(MotionEvent.ACTION_UP, 1, 1f)
    }
}
