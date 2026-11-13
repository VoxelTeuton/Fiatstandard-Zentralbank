package de.teutonstudio.zentralbank.spielbrett

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.WindowManager
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.filament.android.DisplayHelper
import io.github.sceneview.createEglContext
import io.github.sceneview.createEngine
import io.github.sceneview.utils.destroy
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class DisplayLebenszyklusTest {
    @Test
    fun ausstehendeDisplayUpdatesNachSzenenabbauGreifenNichtAufRendererZu() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val fehler = AtomicReference<Throwable?>()
        val callbacks = AtomicInteger()
        // Der echte DisplayHelper stellt beim Attach ein Update in die Handler-Queue.
        // Attach und Detach im selben UI-Aufruf erzwingen den sonst sporadischen Ablauf:
        // der Callback kommt erst nach dem Abbau seines nativen Renderers an.
        val handler = object : Handler(Looper.getMainLooper()) {
            override fun dispatchMessage(msg: Message) {
                try {
                    super.dispatchMessage(msg)
                } catch (ursache: Throwable) {
                    fehler.compareAndSet(null, ursache)
                } finally {
                    callbacks.incrementAndGet()
                }
            }
        }
        instrumentation.runOnMainSync {
            val context = instrumentation.targetContext
            @Suppress("DEPRECATION")
            val display = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
            val egl = createEglContext()
            val engine = createEngine(egl)
            try {
                repeat(32) {
                    val renderer = engine.createRenderer()
                    val helper = DisplayHelper(context, handler)
                    try {
                        helper.attach(renderer, display)
                        assertSame(display, helper.display)
                    } finally {
                        helper.detach()
                        helper.detach() // Auch wiederholter Surface-Abbau muss sicher bleiben.
                        engine.destroyRenderer(renderer)
                    }
                    assertNull(helper.display)
                }
            } finally {
                engine.destroy()
                egl.destroy()
            }
        }
        instrumentation.waitForIdleSync()
        assertTrue("Alle verzögerten Attach-Callbacks wurden ausgeführt", callbacks.get() >= 32)
        fehler.get()?.let { throw AssertionError("Display-Update nach Renderer-Abbau", it) }
    }
}
