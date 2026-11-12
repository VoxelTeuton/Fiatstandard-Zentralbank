package de.teutonstudio.zentralbank.leistung

import android.os.Handler
import android.os.Looper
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

/** Bildzeiten der echten Activity; Testwartezeiten fließen nicht als Bilder ein. */
internal class UiBildzeiten(dialog: Boolean = false) : AutoCloseable {
    private val zeiten = mutableListOf<Long>()
    private var verworfeneBerichte = 0
    private lateinit var fenster: Window
    private var budgetNanos = 1e9 / 60
    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, verloren ->
        synchronized(zeiten) {
            zeiten += metrics.getMetric(FrameMetrics.TOTAL_DURATION)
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
            fenster.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper()))
        }
    }

    fun protokolliere(name: String) {
        synchronized(zeiten) {
            val sortiert = zeiten.sorted()
            check(sortiert.isNotEmpty()) { "Keine Bildzeiten für $name erfasst" }
            val p95 = sortiert[((sortiert.size - 1) * 0.95).toInt()] / 1e6
            Log.i("UI_LASTTEST", "$name bilder=${sortiert.size} p95_ms=$p95 " +
                "max_ms=${sortiert.last() / 1e6} " +
                "ueber_budget=${sortiert.count { it > budgetNanos }} " +
                "budget_ms=${budgetNanos / 1e6} verlorene_berichte=$verworfeneBerichte")
        }
    }

    override fun close() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            fenster.removeOnFrameMetricsAvailableListener(listener)
        }
    }
}
