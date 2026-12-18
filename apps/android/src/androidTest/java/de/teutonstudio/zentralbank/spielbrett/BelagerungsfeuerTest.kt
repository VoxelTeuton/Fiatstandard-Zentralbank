package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BelagerungsfeuerTest {
    @Test fun anDerHalleIstEinZeitlichBegrenzterEinschlagSichtbar() {
        val spiel = militaerProbe()
        val (a, b) = spiel.spieler.map { it.id }
        val zentrum = KartenEcke(0, 0)
        val hexagon = KartenHexagon(radius = 2)
        val felder = hexagon.felder().filter { it.zeile >= -1 }
        val karte = Spielkarte(id = "ziel", name = "Ziel", hexagon = hexagon,
            gelaendefelder = felder.map { GelaendeFeld(it, if (it.zeile == 1) GelaendeTyp.GEBIRGE else GelaendeTyp.EBENE) })
        val zufahrten = listOf(KartenEcke(-2, 0), KartenEcke(2, 0), KartenEcke(1, -2))
            .map { KartenKante.zwischen(it, zentrum) }
        val lage = MilitaerLage.lokal(spiel.copy(karte = karte,
            belagerungen = listOf(Belagerung(zentrum, b, mapOf(a to 3), 1, fuehrenderBelagerer = a))), karte)
        val modell = karte.zu3DModell().copy(
            eckObjekte = listOf(EckObjektAuflage(zentrum, SpielObjektTyp("Bahnhof", Color.Red,
                SpielObjektForm.BAHNHOF, ObjektDarstellungsZustand.BELAGERT, spieler = setOf(b.wert)))),
            kantenObjekte = zufahrten.flatMap { kante -> listOf(
                KantenObjektAuflage(kante, SpielObjektTyp("Gleis", Color.Gray, SpielObjektForm.SCHIENE)),
                KantenObjektAuflage(kante, SpielObjektTyp("Panzer", Color.Blue, SpielObjektForm.PANZER,
                    spieler = setOf(a.wert)))) },
            feldObjekte = felder.filter { it.zeile == 0 }.map { feld ->
                FeldObjektAuflage(feld.zu3DPosition(), SpielObjektTyp("Bäcker", Color(0xff9a4632),
                    SpielObjektForm.ABBAUEINHEIT, spieler = setOf(b.wert), modellAsset = SpielbrettModellAsset.BAECKER))
            },
        )
        val kamera = BetrachtungsTransformationsStatus(BetrachtungsTransformation(zoom = 1.65f, neigungGrad = 72f))
        val test = InstrumentationRegistry.getInstrumentation()
        val fotos = InstrumentationRegistry.getArguments().getString("fotos") == "1"
        ActivityScenario.launch(MainActivity::class.java).use { szene ->
            szene.onActivity { activity -> activity.setContent {
                Spielbrett3D(modell, betrachtungsStatus = kamera, spielDarstellung = true, militaer = lage)
            } }
            SystemClock.sleep(3000)
            var minimum = Int.MAX_VALUE
            var maximum = 0
            val start = SystemClock.uptimeMillis()
            do {
                val bild = requireNotNull(test.uiAutomation.takeScreenshot())
                var feuer = 0
                for (y in bild.height * 2 / 5 until bild.height * 3 / 5) {
                    for (x in bild.width * 2 / 5 until bild.width * 3 / 5) {
                        val pixel = bild.getPixel(x, y)
                        if (android.graphics.Color.red(pixel) > 225 && android.graphics.Color.green(pixel) in 85..205 &&
                            android.graphics.Color.blue(pixel) < 70) feuer++
                    }
                }
                if (fotos && feuer > maximum) {
                    File(test.targetContext.filesDir, "Einschlag.png").outputStream().use {
                        bild.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                minimum = minOf(minimum, feuer)
                maximum = maxOf(maximum, feuer)
                bild.recycle()
                SystemClock.sleep(45)
            } while (SystemClock.uptimeMillis() - start < 5500)
            if (fotos) {
                szene.onActivity { kamera.setze(BetrachtungsTransformation(zoom = 1.45f, neigungGrad = 78f, fokusZ = 3.4f)) }
                SystemClock.sleep(1300)
                val bild = requireNotNull(test.uiAutomation.takeScreenshot())
                File(test.targetContext.filesDir, "Felskueste.png").outputStream().use {
                    bild.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                bild.recycle()
            }
            assertTrue("Feuerpixel im Torbereich: $minimum bis $maximum", maximum - minimum > 15)
        }
    }
}
