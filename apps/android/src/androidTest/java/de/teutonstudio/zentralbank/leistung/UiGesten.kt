package de.teutonstudio.zentralbank.leistung

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry

/** In Echtzeit, damit die Bildmessung keine gebündelten Compose-Testeingaben bewertet. */
internal fun realeScrollGesten(wiederholungen: Int = 4) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val display = instrumentation.targetContext.resources.displayMetrics
    val x = display.widthPixels / 2
    val oben = display.heightPixels * 35 / 100
    val unten = display.heightPixels * 70 / 100
    repeat(wiederholungen) {
        for ((von, nach) in listOf(unten to oben, oben to unten)) {
            ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.uiAutomation.executeShellCommand("input swipe $x $von $x $nach 300"),
            ).use { it.readBytes() }
        }
    }
}
