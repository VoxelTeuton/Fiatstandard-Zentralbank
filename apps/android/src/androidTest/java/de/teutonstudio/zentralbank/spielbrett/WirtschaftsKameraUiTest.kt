package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class WirtschaftsKameraUiTest {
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
    fun geschaeftsbankZeigtNurDenBestandUndOeffnetDasRegister() {
        val hexagon = KartenHexagon(radius = 3)
        val geometrie = berechneSpielbrettGeometrie(hexagon)
        val dreieck = geometrie.dreiecke.minBy { it.mittelpunkt.let { p -> p.x * p.x + p.z * p.z } }
        val modell = Spielbrett3DModell(hexagon, feldObjekte = listOf(FeldObjektAuflage(
            dreieck.position, SpielObjektTyp("Geschäftsbank", Color.Green, SpielObjektForm.GESCHAEFTSBANK,
                bankBestand = GeschaeftsbankBestand(8, Geld.cent(1_234)),
                infos = listOf(SpielObjektInfoEintrag("Kosten", "3 × Holz", mapOf(Rohstoff.HOLZ to 3)))),
        )))
        val registerAufrufe = AtomicInteger()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = true) {
                    Spielbrett3D(modell, Modifier.fillMaxSize(), spielDarstellung = true, zeigeAnsichtsmodi = true,
                        beiAnleihenregisterOeffnen = { registerAufrufe.incrementAndGet() })
                }
            } }
            val bestand = warteAuf("8 Anleihen")
            val rundenzinsen = warteAuf("Rundenzinsen: 12,34 ℳ")
            assertTrue(bestand.bottom <= rundenzinsen.top)
            tippe(rundenzinsen)
            tippe(warteAuf("Wirtschaftlich"))
            tippe(warteAuf("Militärisch"))
            warteAuf("8 Anleihen")
            val spielfeld = IntArray(2)
            scenario.onActivity { it.findViewById<View>(android.R.id.content).getLocationOnScreen(spielfeld) }
            val punkt = requireNotNull(projiziereFeld(scenario, dreieck.position.zuKartenFeld()))
            tippe(spielfeld[0] + punkt.x, spielfeld[1] + punkt.y)
            val frist = SystemClock.uptimeMillis() + 5_000
            while (registerAufrufe.get() < 2 && SystemClock.uptimeMillis() < frist) SystemClock.sleep(60)
            assertTrue(registerAufrufe.get() == 2)
            assertTrue(suche(automation.rootInActiveWindow, "Rohstoffkosten") { it.contentDescription } == null)
            assertTrue(suche(automation.rootInActiveWindow, "Objektdetails") { it.text } == null)
        }
    }

    @Test
    fun baukostenFolgenDemBauwerkUndDieAnsichtWechselt() {
        val hexagon = KartenHexagon(radius = 3)
        val geometrie = berechneSpielbrettGeometrie(hexagon)
        val dreieck = geometrie.dreiecke.minBy { it.mittelpunkt.let { p -> p.x * p.x + p.z * p.z } }
        val feld = dreieck.position.zuKartenFeld()
        val ort = KartenOrt.Feld(feld)
        val modell = Spielbrett3DModell(hexagon, feldObjekte = listOf(FeldObjektAuflage(
            dreieck.position,
            SpielObjektTyp("Stahlfabrik", Color.Green, SpielObjektForm.ABBAUEINHEIT, infos = listOf(
                SpielObjektInfoEintrag("Gebäude", "Stahlfabrik"),
                SpielObjektInfoEintrag("Kosten", "3 × Holz", mapOf(Rohstoff.HOLZ to 3)),
            )),
        )))
        val zone = ZonenBeobachtung(
            feld.ecken().first(), EckGebaeudeTyp.BAHNHOF, ZonenVerbindung.ANGESCHLOSSEN,
            ZonenVersorgung.VERSORGT, null, emptyMap(), emptyMap(), emptyMap(), listOf(
                GebaeudeWirtschaft(ort, "STAHLFABRIK", mapOf(Rohstoff.STAHL to 2),
                    mapOf(Rohstoff.KOHLE to 1), WirtschaftsBuchung.MOEGLICH),
            ),
        )
        val wirtschaft = WirtschaftsBeobachtung(WirtschaftsStand(listOf(zone), emptyMap()))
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
            scenario.onActivity { it.findViewById<View>(android.R.id.content).getLocationOnScreen(spielfeld) }
            val ziel = requireNotNull(projiziereFeld(scenario, feld))
            tippe(spielfeld[0] + ziel.x, spielfeld[1] + ziel.y)
            val kosten = "Rohstoffkosten: 3 × Holz"
            val vorher = warteAuf(kosten, inhalt = { it.contentDescription })
            val ertrag = warteAuf("Ertrag · 2 Stahl", inhalt = { it.contentDescription })
            val verbrauch = warteAuf("Verbrauch · 1 Kohle", inhalt = { it.contentDescription })
            assertTrue(ertrag.bottom <= verbrauch.top)
            val anker = warteAufProjektion(scenario, ort)
            assertTrue(vorher.bottom <= spielfeld[1] + anker.y)
            scenario.onActivity {
                kamera.setze(kamera.transformation.copy(zoom = 2.15f, fokusX = dreieck.mittelpunkt.x + 1.2f, azimutGrad = 39f))
            }
            val danach = warteAufProjektion(scenario, ort) { (it - anker).getDistance() > 5f }
            val versetzt = warteAuf(kosten, { it.contentDescription }) { it != vorher }
            assertTrue(versetzt.bottom <= spielfeld[1] + danach.y)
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
            tippe(warteAuf("Hauptbahnhof"))
            warteAuf("Alle Zonen")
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

    private fun warteAuf(text: String): Rect = warteAuf(text, { it.text })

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
}
