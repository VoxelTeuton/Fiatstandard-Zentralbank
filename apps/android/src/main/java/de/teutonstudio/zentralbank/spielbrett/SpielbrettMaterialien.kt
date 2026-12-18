package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import com.google.android.filament.MaterialInstance
import io.github.sceneview.loaders.MaterialLoader

/** Ressourcen je Darstellungsparametern statt je Name, Infotext oder Modellrevision. */
internal class SpielbrettMaterialien(private val loader: MaterialLoader) {
    private data class Oberflaeche(val farbe: Color, val metallisch: Float, val rauheit: Float)
    private val farbige = mutableMapOf<Oberflaeche, MaterialInstance>()
    private val kerne = mutableMapOf<Color, MaterialInstance>()

    private fun farbig(farbe: Color, metallisch: Float, rauheit: Float) =
        farbige.getOrPut(Oberflaeche(farbe, metallisch, rauheit)) {
            loader.createColorInstance(farbe, metallic = metallisch, roughness = rauheit)
        }

    fun gleis(m: Gleismaterial) = farbig(m.farbe, m.metallisch, m.rauheit)

    fun landschaft(farbe: Color) = farbig(farbe, 0f, 0.92f)

    fun auflage(typ: DreieckTyp) = farbig(typ.farbe, typ.metallisch, typ.rauheit)

    fun objekt(typ: SpielObjektTyp) = farbig(typ.farbe,
        if (typ.zustand == ObjektDarstellungsZustand.ZERSTOERT) 0.05f else 0.3f,
        if (typ.zustand == ObjektDarstellungsZustand.AUSGEWAEHLT) 0.25f else 0.62f)

    fun kern(typ: SpielObjektTyp) = unbeleuchtet(typ.farbe)

    fun unbeleuchtet(farbe: Color) = kerne.getOrPut(farbe) {
        loader.createUnlitColorInstance(farbe)
    }
}
