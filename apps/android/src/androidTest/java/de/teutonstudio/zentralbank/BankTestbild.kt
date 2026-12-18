package de.teutonstudio.zentralbank

import androidx.test.platform.app.InstrumentationRegistry

internal fun bankTestbild(name: String) {
    if (InstrumentationRegistry.getArguments().getString("bilder") != "true") return
    val test = InstrumentationRegistry.getInstrumentation()
    test.uiAutomation.waitForIdle(400, 4000)
    val bild = test.uiAutomation.takeScreenshot()
    java.io.File(test.targetContext.getExternalFilesDir(null), "$name.png").outputStream().use {
        bild.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
    }
    bild.recycle()
}
