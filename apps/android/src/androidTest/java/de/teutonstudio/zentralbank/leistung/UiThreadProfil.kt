package de.teutonstudio.zentralbank.leistung

import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.LockSupport

/** Optionale Diagnose. Profilwerte werden nicht als unverfälschte Bildzeiten gewertet. */
internal fun <T> mitUiThreadProfil(name: String, aktion: () -> T): T {
    if (InstrumentationRegistry.getArguments().getString("uiThreadProfil") != "true") return aktion()
    val main = Looper.getMainLooper().thread
    val aktiv = AtomicBoolean(true)
    val proben = mutableListOf<String>()
    val start = SystemClock.elapsedRealtimeNanos()
    val sampler = Thread({
        while (aktiv.get()) {
            val zeit = (SystemClock.elapsedRealtimeNanos() - start) / 1e6
            val stack = main.stackTrace.joinToString(" <- ") { "${it.className}.${it.methodName}:${it.lineNumber}" }
            proben += "$zeit\t$stack"
            LockSupport.parkNanos(4_000_000)
        }
    }, "UI-Lasttest-Profil")
    sampler.start()
    try {
        return aktion()
    } finally {
        aktiv.set(false)
        sampler.join()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val datei = File(context.getExternalFilesDir("ui-lasttest") ?: context.filesDir, "ui-profil-$name.txt")
        datei.writeText(proben.joinToString("\n"))
        Log.i("UI_LASTTEST", "profil=$name proben=${proben.size} datei=${datei.name}")
    }
}
