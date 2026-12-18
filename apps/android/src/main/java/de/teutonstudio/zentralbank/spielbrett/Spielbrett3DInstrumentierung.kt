package de.teutonstudio.zentralbank.spielbrett

import android.util.Log
import androidx.compose.ui.geometry.Offset
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.BuildConfig
import java.util.concurrent.atomic.AtomicInteger

/** Debug-Nachweis für Modellaufbauten; Release-Builds protokollieren nichts. */
internal object Spielbrett3DInstrumentierung {
    private val modellAufbauten = AtomicInteger()
    private val gelaendeAufbauten = AtomicInteger()
    var wirtschaftsProjektion: ((KartenOrt) -> Offset?)? = null
    var weltkartenGeometrie: ((KartenOrt) -> WeltkartenGeometrie?)? = null
    var festeWasserzeitNanos: Long? = null
    var festerHafenwinkelGrad: Float? = null
    var feldProjektion: ((KartenFeld) -> Offset?)? = null
    var bauwerkProjektion: ((KartenOrt) -> Offset?)? = null
    var beiKartenbild: ((ansicht: KartenAnsicht, aktiveVorkommen: Int) -> Unit)? = null

    fun anzahlGelaendeAufbauten(): Int = gelaendeAufbauten.get()

    fun gelaendeErzeugt() {
        if (BuildConfig.DEBUG) {
            Log.d("Spielbrett3D", "Gelände aufgebaut #${gelaendeAufbauten.incrementAndGet()}")
        }
    }

    fun modellErzeugt() {
        if (BuildConfig.DEBUG) {
            Log.d("Spielbrett3D", "Spielbrett3DModell aufgebaut #${modellAufbauten.incrementAndGet()}")
        }
    }
}
