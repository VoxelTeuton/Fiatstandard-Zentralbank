package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.BuildConfig
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.atan2
import kotlin.math.roundToInt

class HafenlichtTest {
    @Test fun grosshafenLeuchtetBisZumBergUndUeberFreiesWasser() {
        assumeTrue(BuildConfig.DEBUG)
        val karte = KartenHexagon(radius = 2)
        val geometrie = berechneSpielbrettGeometrie(karte)
        val id = SpielerId("Anna")
        val modell = Spielkarte(id = "feuer", name = "Molenfeuer", hexagon = karte,
            gelaendefelder = angrenzendeFelder(karte.zentrum).map { GelaendeFeld(it, GelaendeTyp.GEBIRGE) },
            belegung = KartenBelegung(ecken = listOf(EckBelegung(karte.zentrum, EckGebaeudeTyp.GROSSHAFEN, id)))
        ).zu3DModell(spielerReihenfolge = listOf(id))
        // Den höchsten Nachbargipfel rechts ins Bild drehen. Links bleibt offene See.
        val mesh = requireNotNull(erstelleGebirgsMesh(geometrie, modell.auflagen, belegteEcken = setOf(karte.zentrum)))
        val spitze = (mesh.schnee ?: mesh.fels).ecken.maxBy { it.position.y }.position
        val winkel = Math.toDegrees(atan2(-spitze.z, spitze.x).toDouble()).toFloat()
        val blick = BetrachtungsTransformation(zoom = 1.3f, neigungGrad = 90f, azimutGrad = winkel)
        // Zwei Wasserfelder gegenüber dem Berg bilden eine Einfahrt mit zwei versetzten Kränen.
        val wasserfelder = modell.auflagen.sortedBy {
            val ort = geometrie.dreieck(it.position).mittelpunkt
            ort.x * spitze.x + ort.z * spitze.z
        }.take(2)
        val szene = modell.copy(auflagen = modell.auflagen - wasserfelder.toSet())
        val station = geometrie.gleisplan(szene.kantenObjekte, szene.eckObjekte, szene.auflagen)
            .stationen.getValue(karte.zentrum)
        val kran = station.kais.single { it.kran && it.rechts }
        val ort = kran.richtung * kran.kranPosition + kran.versatz
        val kranwinkel = Math.toDegrees(atan2(-ort.z, ort.x).toDouble()).toFloat()
        val kamera = BetrachtungsTransformationsStatus(blick.copy(azimutGrad = kranwinkel + 180f))
        val test = InstrumentationRegistry.getInstrumentation()
        val instrumentierung = Spielbrett3DInstrumentierung
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            fun bild(grad: Float, wartezeit: Long = 500): Bitmap {
                activity.onActivity { instrumentierung.festerHafenwinkelGrad = grad }
                SystemClock.sleep(wartezeit)
                return requireNotNull(test.uiAutomation.takeScreenshot())
            }
            try {
                activity.onActivity {
                    instrumentierung.festeWasserzeitNanos = 0L
                    it.setContent {
                        Spielbrett3D(szene, betrachtungsStatus = kamera, spielDarstellung = true,
                            himmel = HimmelsDarstellung.fuerNachtFortschritt(.5f))
                    }
                }
                val frist = SystemClock.uptimeMillis() + 15_000
                var frei = bild(kranwinkel)
                while (frei.rot(-.32f) - frei.rot(.32f) < 35) {
                    frei.recycle()
                    assertTrue("Kein Licht auf der See hinter dem Kran", SystemClock.uptimeMillis() < frist)
                    frei = bild(kranwinkel)
                }
                val nebenKran = bild(kranwinkel + 90f)
                activity.onActivity { kamera.setze(blick) }
                val quer = bild(winkel + 90f)
                val hang = bild(winkel)
                if (InstrumentationRegistry.getArguments().getString("bilder") == "ja") {
                    activity.onActivity {
                        kamera.setze(blick.copy(zoom = 2f, neigungGrad = 24f, azimutGrad = kranwinkel))
                    }
                    val seite = bild(kranwinkel, wartezeit = 1500)
                    for ((name, bild) in listOf("See" to frei, "Berg" to hang, "Quer" to quer, "Kran" to seite)) {
                        File(test.targetContext.filesDir, "Hafen$name.png").outputStream().use {
                            bild.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                    }
                    seite.recycle()
                }
                val wasser = frei.rot(-.32f) - nebenKran.rot(-.32f)
                val davor = hang.rot(.08f) - quer.rot(.08f)
                val dahinter = hang.rot(.32f) - quer.rot(.32f)
                assertTrue("Freie See +$wasser, vor Berg +$davor, hinter Berg +$dahinter",
                    wasser > 35 && davor > 35 && dahinter < wasser / 4)
                listOf(frei, nebenKran, quer, hang).forEach(Bitmap::recycle)
            } finally {
                activity.onActivity {
                    instrumentierung.festerHafenwinkelGrad = null
                    instrumentierung.festeWasserzeitNanos = null
                }
            }
        }
    }

    // Bei diesem Zoom liegen die Messstellen etwa 0,6 bzw. 2,45 Einheiten vom Turm entfernt.
    private fun Bitmap.rot(versatz: Float): Int {
        val seite = minOf(width, height)
        val x = width / 2 + (versatz * seite).roundToInt()
        val y = height / 2
        val r = seite / 100
        var summe = 0
        for (i in x - r..x + r) for (j in y - r..y + r) summe += Color.red(getPixel(i, j))
        return summe / ((2 * r + 1) * (2 * r + 1))
    }
}
