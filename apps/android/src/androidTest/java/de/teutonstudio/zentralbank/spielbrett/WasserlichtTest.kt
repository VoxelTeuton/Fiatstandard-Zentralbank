package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

class WasserlichtTest {
    @Test fun meerBleibtBeiBeginnDerBelagerungUndAmNaechstenMorgenBlau() {
        val spiel = militaerProbe()
        val karte = requireNotNull(spiel.karte)
        val ziel = karte.belegung.ecken.first { it.typ == EckGebaeudeTyp.BAHNHOF }
        val gegner = spiel.spieler.first { it.id != ziel.besitzer }.id
        val sperren = karte.belegung.kanten.filter { ziel.position in listOf(it.position.anfang, it.position.ende) }
            .mapIndexed { i, k -> KriegsEinheitBelegung("sperre-$i", KriegsEinheitTyp.PANZER, gegner, ort = KartenOrt.Kante(k.position)) }
        val belagert = karte.copy(belegung = karte.belegung.copy(
            ecken = karte.belegung.ecken.map { if (it == ziel) it.copy(zustand = BauwerkZustand.BELAGERT) else it },
            kriegseinheiten = karte.belegung.kriegseinheiten + sperren))
        val reihenfolge = spiel.spieler.map { it.id }
        val vorher = karte.zu3DModell(spielerReihenfolge = reihenfolge, konflikte = spiel.konflikte)
        val nachher = belagert.zu3DModell(spielerReihenfolge = reihenfolge, konflikte = spiel.konflikte,
            vorherigesModell = vorher)
        val belagerung = Belagerung(ziel.position, requireNotNull(ziel.besitzer), mapOf(gegner to sperren.size), 1,
            fuehrenderBelagerer = gegner)
        val lage = MilitaerLage.lokal(spiel.copy(karte = belagert, belagerungen = listOf(belagerung)), belagert)
        val modell = mutableStateOf(vorher)
        val mittag = HimmelsDarstellung.fuerUhrzeit(11f)
        val licht = mutableStateOf(mittag)
        val kamera = BetrachtungsTransformationsStatus(BetrachtungsTransformation(zoom = 1.65f, neigungGrad = 48f))
        val test = InstrumentationRegistry.getInstrumentation()
        fun meer(name: String? = null): Int {
            val bild = requireNotNull(test.uiAutomation.takeScreenshot())
            var blau = 0
            for (y in bild.height / 2 until bild.height * 9 / 10 step 4) {
                for (x in bild.width / 8 until bild.width * 7 / 8 step 4) {
                    val pixel = bild.getPixel(x, y)
                    if (Color.blue(pixel) > Color.red(pixel) + 35 && Color.blue(pixel) > Color.green(pixel) + 10) blau++
                }
            }
            // Auch der leere Hintergrund ist blau. Erst die grüne Ebene in
            // der Bildmitte zeigt, dass die Küste tatsächlich geladen ist.
            var grueneFlaeche = 0
            var proben = 0
            for (y in bild.height * 37 / 100 until bild.height * 46 / 100 step 4) {
                for (x in bild.width * 44 / 100 until bild.width * 56 / 100 step 4) {
                    val pixel = bild.getPixel(x, y)
                    if (Color.green(pixel) > 48 && Color.green(pixel) > Color.blue(pixel) + 15) grueneFlaeche++
                    proben++
                }
            }
            val geladen = grueneFlaeche > proben * .65
            if (name == null) {
                bild.recycle()
                return if (geladen) blau else 0
            }
            assertTrue("Gelände zu dunkel ($name): $grueneFlaeche von $proben", geladen)
            if (InstrumentationRegistry.getArguments().getString("fotos") == "1") {
                File(test.targetContext.filesDir, "$name.png").outputStream().use {
                    bild.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            bild.recycle()
            return blau
        }
        ActivityScenario.launch(MainActivity::class.java).use { szene ->
            szene.onActivity { activity -> activity.setContent {
                Spielbrett3D(modell.value, betrachtungsStatus = kamera, himmel = licht.value, militaer = lage,
                    spielDarstellung = true, zeigeAnsichtsmodi = true)
            } }
            val frist = SystemClock.uptimeMillis() + 15_000
            while (meer() < 1500) {
                assertTrue("Küste nicht sichtbar", SystemClock.uptimeMillis() < frist)
                SystemClock.sleep(350)
            }
            SystemClock.sleep(700)
            val anfang = meer("Kuestenbahn")
            szene.onActivity { modell.value = nachher }
            SystemClock.sleep(1000)
            val beimWechsel = meer("Belagerung")
            szene.onActivity { licht.value = HimmelsDarstellung.fuerNachtFortschritt(.5f) }
            SystemClock.sleep(1200)
            val nachts = meer("BelagerungNacht")
            szene.onActivity { licht.value = HimmelsDarstellung.fuerUhrzeit(6f) }
            SystemClock.sleep(1200)
            val morgens = meer("BelagerungTag")
            assertTrue("Blaue Meerespixel vor und nach dem Wechsel: $anfang, $beimWechsel, $nachts, $morgens",
                beimWechsel > anfang * .8 && nachts > anfang * .5 && morgens > anfang * .8)
        }
    }

    @Test fun binnenmeerUndHafenfeuerBeiTagUndNacht() {
        val hexagon = KartenHexagon(radius = 4)
        val insel = KartenHexagon(radius = 2)
        val see = angrenzendeFelder(hexagon.zentrum)
        val id = SpielerId("Anna")
        val karte = Spielkarte(id = "see", name = "Hafeninsel", hexagon = hexagon,
            gelaendefelder = insel.felder().filterNot(see::contains).map { GelaendeFeld(it, GelaendeTyp.EBENE) },
            belegung = KartenBelegung(
                ecken = listOf(EckBelegung(KartenEcke(-2, 0), EckGebaeudeTyp.GROSSHAFEN, id),
                    EckBelegung(KartenEcke(4, 0), EckGebaeudeTyp.HAFEN, id),
                    EckBelegung(KartenEcke(-1, -2), EckGebaeudeTyp.BAHNHOF, id)),
                kanten = listOf(KantenBelegung(KartenKante.zwischen(KartenEcke(-2, 0), KartenEcke(-3, -2)))),
            ))
        val modell = karte.zu3DModell(spielerReihenfolge = listOf(id))
        val kamera = BetrachtungsTransformationsStatus(BetrachtungsTransformation(zoom = 2.4f, neigungGrad = 43f))
        val tag = mutableStateOf(HimmelsDarstellung.fuerUhrzeit(11f))
        val test = InstrumentationRegistry.getInstrumentation()
        fun bild(name: String): Bitmap {
            val bild = requireNotNull(test.uiAutomation.takeScreenshot())
            if (InstrumentationRegistry.getArguments().getString("bilder") == "ja") {
                File(test.targetContext.filesDir, "$name.png").outputStream().use {
                    bild.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            return bild
        }
        ActivityScenario.launch(MainActivity::class.java).use { szene ->
            szene.onActivity { activity -> activity.setContent {
                Spielbrett3D(modell, betrachtungsStatus = kamera, himmel = tag.value, spielDarstellung = true)
            } }
            val frist = SystemClock.uptimeMillis() + 15_000
            // Erst aufnehmen, wenn der türkisfarbene See in der Bildmitte sichtbar ist.
            // So funktioniert der Test auch ohne die Zähler des Debug-Builds.
            while (true) {
                SystemClock.sleep(350)
                val vorschau = requireNotNull(test.uiAutomation.takeScreenshot())
                val pixel = vorschau.getPixel(vorschau.width / 2, vorschau.height / 2)
                vorschau.recycle()
                if (Color.green(pixel) > 100 && Color.green(pixel) - Color.red(pixel) > 55 &&
                    abs(Color.green(pixel) - Color.blue(pixel)) < 25) break
                assertTrue("Binnenmeer nicht sichtbar", SystemClock.uptimeMillis() < frist)
            }
            SystemClock.sleep(1000)
            if (de.teutonstudio.zentralbank.BuildConfig.DEBUG) {
                val ursprung = kamera.transformation
                try {
                    // In der Draufsicht müssen die Wellen denselben Pixelversatz wie das Ufer haben.
                    szene.onActivity {
                        Spielbrett3DInstrumentierung.festeWasserzeitNanos = 9_000_000_000L
                        kamera.setze(BetrachtungsTransformation(zoom = 1.65f, neigungGrad = 90f))
                    }
                    SystemClock.sleep(1000)
                    val links = bild("links")
                    var vorher = 0f
                    var nachher = 0f
                    szene.onActivity {
                        vorher = Spielbrett3DInstrumentierung.feldProjektion!!.invoke(see.first())!!.x
                        kamera.setzeFokus(.8f, 0f)
                    }
                    SystemClock.sleep(1000)
                    szene.onActivity { nachher = Spielbrett3DInstrumentierung.feldProjektion!!.invoke(see.first())!!.x }
                    val rechts = bild("rechts")
                    pruefeWellenversatz(links, rechts, (nachher - vorher).roundToInt())
                } finally {
                    szene.onActivity {
                        Spielbrett3DInstrumentierung.festeWasserzeitNanos = null
                        kamera.setze(ursprung)
                    }
                }
                SystemClock.sleep(500)
            }
            val mittag = bild("tag")
            szene.onActivity { tag.value = HimmelsDarstellung.fuerNachtFortschritt(.5f) }
            SystemClock.sleep(1700)
            val nacht = bild("nacht")
            SystemClock.sleep(1100)
            val spaeter = bild("nacht2")
            // Ohne Systemleisten oder Kompass. Die Nacht muss hellerleuchtete Fenster
            // enthalten, nach einer Sekunde müssen sich Wasser und Licht noch bewegen.
            var taghell = 0
            var leuchten = 0
            var bewegt = 0
            var proben = 0
            for (y in nacht.height / 5 until nacht.height * 4 / 5 step 3) {
                for (x in 0 until nacht.width step 3) {
                    val pixel = nacht.getPixel(x, y)
                    if (Color.green(mittag.getPixel(x, y)) > Color.green(pixel) + 35) taghell++
                    if (Color.red(pixel) > 180 && Color.green(pixel) > 110 &&
                        Color.blue(pixel) < Color.red(pixel) - 25) leuchten++
                    if (abs(Color.blue(pixel) - Color.blue(spaeter.getPixel(x, y))) > 5) bewegt++
                    proben++
                }
            }
            assertTrue("Tag und Nacht zu ähnlich", taghell > proben / 3)
            assertTrue("Kein warmes Gebäudelicht", leuchten > 5)
            assertTrue("Wasser und Licht stehen still", bewegt > proben / 100)
        }
    }

    private fun pruefeWellenversatz(a: Bitmap, b: Bitmap, dx: Int) {
        assertTrue("Kamera hat sich nicht bewegt", abs(dx) > 10)
        fun wasser(pixel: Int) = Color.blue(pixel) - Color.red(pixel) > 65 &&
            Color.blue(pixel) > Color.green(pixel) + 22
        var mitKarte = 0L
        var ohneKarte = 0L
        var proben = 0
        for (y in a.height / 8 until a.height * 7 / 8 step 4) {
            for (x in abs(dx) until a.width - abs(dx) step 4) {
                val start = a.getPixel(x, y)
                val ort = b.getPixel(x + dx, y)
                val schirm = b.getPixel(x, y)
                if (!wasser(start) || !wasser(ort) || !wasser(schirm)) continue
                mitKarte += abs(Color.green(start) - Color.green(ort))
                ohneKarte += abs(Color.green(start) - Color.green(schirm))
                proben++
            }
        }
        assertTrue("Zu wenige Wasserpixel", proben > 100)
        assertTrue("Wellenversatz $dx px, Abweichung auf Karte $mitKarte, am Bildschirm $ohneKarte",
            mitKarte * 2 < ohneKarte)
    }
}
