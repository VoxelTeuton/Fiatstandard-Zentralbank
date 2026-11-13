package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import com.google.android.filament.MaterialInstance
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.material.setColor

/** Ressourcen je Darstellungsparametern statt je Name, Infotext oder Modellrevision. */
internal class SpielbrettMaterialien(private val loader: MaterialLoader) {
    private data class Oberflaeche(val farbe: Color, val metallisch: Float, val rauheit: Float)
    private val farbige = mutableMapOf<Oberflaeche, MaterialInstance>()
    private val kerne = mutableMapOf<Color, MaterialInstance>()
    private val halos = mutableMapOf<Color, MaterialInstance>()
    private var nachtAnteil: Float? = null

    private fun farbig(farbe: Color, metallisch: Float, rauheit: Float) =
        farbige.getOrPut(Oberflaeche(farbe, metallisch, rauheit)) {
            loader.createColorInstance(farbe, metallic = metallisch, roughness = rauheit)
        }

    fun auflage(typ: DreieckTyp) = farbig(typ.farbe, typ.metallisch, typ.rauheit)

    fun objekt(typ: SpielObjektTyp) = farbig(typ.farbe,
        if (typ.zustand == ObjektDarstellungsZustand.ZERSTOERT) 0.05f else 0.3f,
        if (typ.zustand == ObjektDarstellungsZustand.AUSGEWAEHLT) 0.25f else 0.62f)

    fun kern(typ: SpielObjektTyp) = kerne.getOrPut(typ.farbe) {
        loader.createUnlitColorInstance(typ.farbe)
    }

    fun halo(typ: SpielObjektTyp) = halos.getOrPut(typ.farbe) {
        // Den transparenten Shader wie bisher mit Alpha 0,001 erzeugen.
        loader.createUnlitColorInstance(typ.farbe.copy(alpha = 0.001f)).apply {
            nachtAnteil?.let { setColor(typ.farbe.copy(alpha = 0.34f * it)) }
        }
    }

    fun aktualisiereNacht(anteil: Float) {
        val begrenzt = anteil.coerceIn(0f, 1f)
        if (nachtAnteil == begrenzt) return
        nachtAnteil = begrenzt
        halos.forEach { (farbe, material) -> material.setColor(farbe.copy(alpha = 0.34f * begrenzt)) }
    }
}
