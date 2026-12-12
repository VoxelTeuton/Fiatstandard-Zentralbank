package de.teutonstudio.zentralbank.leistung

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.geometry.Rect
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.atomic.AtomicReference

/** In Echtzeit, damit die Bildmessung keine gebündelten Compose-Testeingaben bewertet. */
internal fun realeScrollGesten(
    compose: ComposeContentTestRule,
    wiederholungen: Int = 4,
    zielBereich: Rect? = null,
    horizontal: Boolean = false,
    beiBild: () -> Unit = {},
) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val display = instrumentation.targetContext.resources.displayMetrics
    val x = display.widthPixels / 2
    val oben = display.heightPixels * 35 / 100
    val unten = display.heightPixels * 70 / 100
    val bereich = zielBereich ?: Rect(0f, 0f, display.widthPixels.toFloat(), display.heightPixels.toFloat())
    val startX = if (horizontal) (bereich.left + bereich.width * .7f).toInt() else x
    val endeX = if (horizontal) (bereich.left + bereich.width * .35f).toInt() else x
    val startY = if (horizontal) bereich.center.y.toInt() else unten
    val endeY = if (horizontal) bereich.center.y.toInt() else oben
    val von = "$startX $startY"
    val nach = "$endeX $endeY"
    val fehler = AtomicReference<Throwable?>()
    val eingaben = Thread({
        try {
            repeat(wiederholungen) {
                for ((anfang, ende) in listOf(von to nach, nach to von)) {
                    ParcelFileDescriptor.AutoCloseInputStream(
                        instrumentation.uiAutomation.executeShellCommand("input swipe $anfang $ende 300"),
                    ).use { it.readBytes() }
                }
            }
        } catch (exception: Throwable) {
            fehler.set(exception)
        }
    }, "UI-Lasttest-Gesten")
    val autoAdvance = compose.mainClock.autoAdvance
    compose.mainClock.autoAdvance = false
    try {
        eingaben.start()
        // Shell-Eingaben allein treiben die kontrollierte Compose-Testuhr nicht an.
        // Pro echtem 16-ms-Intervall ein Testbild, damit Änderungen während der
        // Gesten verarbeitet werden und sich nicht bis waitForIdle aufstauen.
        while (eingaben.isAlive) {
            val start = SystemClock.uptimeMillis()
            compose.mainClock.advanceTimeByFrame()
            if (eingaben.isAlive) beiBild()
            val rest = 16 - (SystemClock.uptimeMillis() - start)
            if (rest > 0) Thread.sleep(rest)
        }
        eingaben.join()
        fehler.get()?.let { throw it }
    } finally {
        eingaben.join()
        compose.mainClock.autoAdvance = autoAdvance
    }
}
