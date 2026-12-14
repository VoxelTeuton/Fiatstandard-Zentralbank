package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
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
import kotlin.math.abs

class WirtschaftsKameraUiTest {
    @Test
    fun feldAuswaehlenOeffnetBauDialogUndFuegtVorhabenZumPlanHinzu() {
        val hexagon = KartenHexagon(radius = 3)
        val spieler = SpielerId("Anna")
        val feld = KartenFeld(0, -1, DreieckHaelfte.UNTEN)
        val zustand = SpielZustand(
            spieler = listOf(Spieler(spieler, "Anna")),
            zugStatus = ZugStatus(
                zugId = 1, spieler = spieler, phase = ZugPhase.Epizug,
                prozug = ProzugStatus(begonnen = true, erfolgreichAbgeschlossen = true),
            ),
            karte = Spielkarte(
                id = "bauplanung-ui", name = "Bauplanung", hexagon = hexagon,
                gelaendefelder = hexagon.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            ),
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                CZBOracleRechnerTheme(darkTheme = true) {
                    KartenSpielBildschirm(zustand, {}, {}, {}, kompakteZentrale = true,
                        beiKartenWerkzeugAusgewaehlt = { _, _ -> error("Bauplanung hat einen Einzelentwurf geöffnet.") })
                }
            } }
            tippe(warteAuf("Bau planen"))
            warteAuf("Eine Kante, Ecke oder Fläche auf der Karte wählen.")
            val spielfeld = IntArray(2)
            scenario.onActivity { it.findViewById<View>(android.R.id.content).getLocationOnScreen(spielfeld) }
            val punkt = requireNotNull(projiziereFeld(scenario, feld))
            tippe(spielfeld[0] + punkt.x, spielfeld[1] + punkt.y)
            warteAuf("Feld (0, -1, unten)")
            tippe(warteAuf("Bauen", { it.text?.takeIf { text -> text.toString() == "Bauen" && it.isEnabled } }))
            warteAuf("Bauobjekt auswählen")
            assertTrue(suche(automation.rootInActiveWindow, "Bahnhof") { it.text } == null)
            tippe(warteAuf("Viehhof"))
            warteAuf("1 Vorhaben geplant")
            tippe(warteAuf("Unten"))
            warteAuf("Rechts")
            warteAuf("1 Vorhaben geplant")
            tippe(warteAuf("Rechts"))
            warteAuf("Unten")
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
                infos = listOf(SpielObjektInfoEintrag("Kosten", "3 × Holz", mapOf(Rohstoff.HOLZ to 3)))),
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
                SpielObjektInfoEintrag("Kosten", "3 × Holz", mapOf(Rohstoff.HOLZ to 3)),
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
            val kosten = "Rohstoffkosten: 3 × Holz"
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
        throw AssertionError("Banktafel liegt nach dem Kameraschwenk weiterhin im Sichtfeld.")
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

    private fun pinchMitDrift(ansicht: Rect, auseinanderziehen: Boolean) {
        val mitteX = ansicht.exactCenterX()
        val mitteY = ansicht.top + ansicht.height() * 0.72f
        val abstand = minOf(ansicht.width(), ansicht.height()) * 0.06f
        val start = SystemClock.uptimeMillis()
        val zeiger = Array(2) { index -> MotionEvent.PointerProperties().apply {
            id = index
            toolType = MotionEvent.TOOL_TYPE_FINGER
        } }
        fun sende(aktion: Int, anzahl: Int, anteil: Float) {
            val spreizung = if (auseinanderziehen) anteil else 1f - anteil
            val punkte = Array(anzahl) { index -> MotionEvent.PointerCoords().apply {
                x = mitteX + abstand * (if (index == 0) -1f else 1f + 1.2f * spreizung)
                y = mitteY + abstand * 0.25f * spreizung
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
        sende(MotionEvent.ACTION_POINTER_UP or zweiterZeiger, 2, 1f)
        sende(MotionEvent.ACTION_UP, 1, 1f)
    }
}
