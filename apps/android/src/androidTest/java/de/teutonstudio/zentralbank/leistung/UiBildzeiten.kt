package de.teutonstudio.zentralbank.leistung

import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.FrameMetrics
import android.view.Window
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.compose.ui.window.DialogWindowProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Bildberichte des tatsächlichen Activity-/Dialogfensters auf einem eigenen Thread. */
internal class UiBildzeiten(dialog: Boolean = false) : AutoCloseable {
    private val zeiten = mutableMapOf<Long, Long>()
    private var berichtAnzahl = 0
    private lateinit var berichtThread: HandlerThread
    private lateinit var berichtHandler: Handler
    private var verworfeneBerichte = 0
    private lateinit var fenster: Window
    private var budgetNanos = 1e9 / 60
    private var maxZeit = -1L
    private var maxDetails = ""
    private var messbeginnNanos = 0L
    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, verloren ->
        synchronized(zeiten) {
            val gesamt = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            val vsync = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
            // Android kann für denselben Vsync mehrere Berichte liefern. Der
            // längste bleibt erhalten, ohne einzelne Zeitpunkte doppelt zu gewichten.
            zeiten[vsync] = maxOf(zeiten[vsync] ?: 0L, gesamt)
            berichtAnzahl++
            if (gesamt > maxZeit) {
                maxZeit = gesamt
                maxDetails = listOf(
                    "wartend" to FrameMetrics.UNKNOWN_DELAY_DURATION,
                    "eingabe" to FrameMetrics.INPUT_HANDLING_DURATION,
                    "animation" to FrameMetrics.ANIMATION_DURATION,
                    "layout" to FrameMetrics.LAYOUT_MEASURE_DURATION,
                    "zeichnen" to FrameMetrics.DRAW_DURATION,
                    "sync" to FrameMetrics.SYNC_DURATION,
                    "befehle" to FrameMetrics.COMMAND_ISSUE_DURATION,
                    "swap" to FrameMetrics.SWAP_BUFFERS_DURATION,
                ).joinToString(" ") { (name, metrik) -> "max_${name}_ms=${metrics.getMetric(metrik) / 1e6}" } +
                    " max_erstes_bild=${metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME)}" +
                    " max_start_relativ_ms=${(metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP) - messbeginnNanos) / 1e6}" +
                    " max_vsync_verspaetung_ms=${(metrics.getMetric(FrameMetrics.VSYNC_TIMESTAMP) - metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)) / 1e6}"
            }
            verworfeneBerichte += verloren
        }
    }

    init {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val activity = ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED).single()
            fun dialogFenster(view: View): Window? {
                if (view is DialogWindowProvider) return view.window
                if (view is ViewGroup) {
                    for (index in 0 until view.childCount) {
                        dialogFenster(view.getChildAt(index))?.let { return it }
                    }
                }
                return null
            }
            fenster = if (dialog) requireNotNull(
                WindowInspector.getGlobalWindowViews().asReversed().firstNotNullOfOrNull(::dialogFenster),
            ) { "Kein aktives Compose-Dialogfenster für die Bildmessung" } else activity.window
            budgetNanos = 1e9 / (activity.display?.refreshRate ?: 60f)
            berichtThread = HandlerThread("UI-Lasttest-Bildberichte").apply { start() }
            berichtHandler = Handler(berichtThread.looper)
            messbeginnNanos = System.nanoTime()
            fenster.addOnFrameMetricsAvailableListener(listener, berichtHandler)
        }
    }

    fun protokolliere(name: String) {
        val fertig = CountDownLatch(1)
        berichtHandler.post { fertig.countDown() }
        check(fertig.await(5, TimeUnit.SECONDS)) { "Bildberichte für $name wurden nicht abgearbeitet" }
        synchronized(zeiten) {
            val sortiert = zeiten.values.sorted()
            check(sortiert.isNotEmpty()) { "Keine Bildzeiten für $name erfasst" }
            val p95 = sortiert[((sortiert.size - 1) * 0.95).toInt()] / 1e6
            Log.i("UI_LASTTEST", "$name bilder=${sortiert.size} berichte=$berichtAnzahl p95_ms=$p95 " +
                "max_ms=${sortiert.last() / 1e6} " +
                "ueber_budget=${sortiert.count { it > budgetNanos }} " +
                "budget_ms=${budgetNanos / 1e6} verlorene_berichte=$verworfeneBerichte $maxDetails")
        }
    }

    override fun close() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            fenster.removeOnFrameMetricsAvailableListener(listener)
        }
        berichtThread.quitSafely()
        berichtThread.join()
    }
}
