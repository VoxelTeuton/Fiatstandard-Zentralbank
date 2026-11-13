package de.teutonstudio.zentralbank.spielbrett

import android.content.Context
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.google.android.filament.gltfio.FilamentAsset
import io.github.sceneview.SceneScope
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.loaders.ModelLoader
import io.github.sceneview.material.setColor
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.node.ModelNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

/**
 * Ein Asset je GLB und ein Pool bis zur größten gleichzeitig sichtbaren Instanzzahl.
 * Filament besitzt die Modell-Entities bis zum Ende der Szene. NodeLifecycle darf sie beim
 * Zurückgeben an den Pool nicht zerstören: ModelLoader zerstört sie zusammen mit dem Asset.
 * Nur Spielerfarbe erhält je Instanz ein eigenes, vom MaterialLoader verwaltetes Material.
 */
internal class SpielbrettModelle(
    private val loader: ModelLoader,
    private val materialLoader: MaterialLoader,
) {
    private val modelle = mutableStateMapOf<SpielbrettModellAsset, FilamentAsset?>()
    private val frei = mutableMapOf<SpielbrettModellAsset, MutableList<ModellNode>>()

    fun verfuegbar(asset: SpielbrettModellAsset?) = asset != null && modelle[asset] != null

    suspend fun laden(context: Context, assets: Set<SpielbrettModellAsset>) {
        for (asset in assets) {
            if (modelle.containsKey(asset)) continue
            val bytes = try {
                withContext(Dispatchers.IO) { context.assets.open(asset.assetPfad).use { it.readBytes() } }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e("SpielbrettModelle", "Asset fehlt: ${asset.assetPfad}", exception)
                modelle[asset] = null
                continue
            }
            modelle[asset] = try {
                loader.createModel(ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); flip() }, releaseSourceData = false)
            } catch (exception: Exception) {
                Log.e("SpielbrettModelle", "GLB konnte nicht geladen werden: ${asset.assetPfad}", exception)
                null
            }
        }
    }

    fun nehmen(asset: SpielbrettModellAsset): ModellNode? {
        frei[asset]?.removeLastOrNull()?.let { return it }
        val model = modelle[asset] ?: return null
        val instance = loader.createInstance(model) ?: return null
        return ModellNode(instance) { loader.progress >= 1f }.apply {
            festeMaterialien = materialInstances
            materialInstances = materialInstances.map { materialien ->
                materialien.map { original ->
                    if (original.name == "Spielerfarbe" || asset == SpielbrettModellAsset.GELAENDE_EBENE) {
                        materialLoader.createColorInstance(Color.White, metallic = 0.05f, roughness = 0.7f)
                            .also {
                                if (original.name == "Spielerfarbe") spielerMaterialien.add(it)
                                else bodenMaterialien.add(it)
                            }
                    } else original
                }
            }
            farbMaterialien = materialInstances
        }
    }

    fun zurueck(asset: SpielbrettModellAsset, node: ModellNode) {
        frei.getOrPut(asset) { mutableListOf() }.add(node)
    }

    internal class ModellNode(
        instance: com.google.android.filament.gltfio.FilamentInstance,
        private val ressourcenBereit: () -> Boolean,
    ) :
        ModelNode(instance, autoAnimate = false) {
        private val hatAnimationen = animator.animationCount > 0
        private var statischesModellAktualisiert = false
        val spielerMaterialien = mutableListOf<com.google.android.filament.MaterialInstance>()
        val bodenMaterialien = mutableListOf<com.google.android.filament.MaterialInstance>()
        var festeMaterialien: List<List<com.google.android.filament.MaterialInstance>> = emptyList()
        var farbMaterialien: List<List<com.google.android.filament.MaterialInstance>> = emptyList()
        private var letzteFarbe: Color? = null
        private var letzteBodenFarbe: Color? = null
        private var materialienGesetzt = false

        override fun onFrame(frameTimeNanos: Long) {
            // Position und Materialien werden unmittelbar in aktualisieren() gesetzt.
            // Nach dem asynchronen Laden brauchen unbewegte GLBs keine Animation,
            // Bone-Matrizen oder PopRenderable-Abfragen für jeden Geländeplatz.
            if (hatAnimationen || !statischesModellAktualisiert) {
                super.onFrame(frameTimeNanos)
                if (!hatAnimationen && ressourcenBereit()) statischesModellAktualisiert = true
            }
        }

        fun aktualisieren(position: Position, rotation: Rotation, scale: Scale, farbe: Color, bodenFarbe: Color?) {
            // Die SceneView-Setter schreiben auch bei identischen Werten in Filament und
            // invalidieren die Welttransformationen aller Kindknoten.
            if (this.position != position) this.position = position
            if (this.rotation != rotation) this.rotation = rotation
            if (this.scale != scale) this.scale = scale
            if (letzteFarbe != farbe) {
                spielerMaterialien.forEach { it.setColor(farbe) }
                letzteFarbe = farbe
            }
            if (!materialienGesetzt || letzteBodenFarbe != bodenFarbe) {
                if (bodenMaterialien.isNotEmpty()) {
                    if (!materialienGesetzt || (letzteBodenFarbe == null) != (bodenFarbe == null)) {
                        materialInstances = if (bodenFarbe == null) festeMaterialien else farbMaterialien
                    }
                    if (bodenFarbe != null) bodenMaterialien.forEach { it.setColor(bodenFarbe) }
                }
                letzteBodenFarbe = bodenFarbe
                materialienGesetzt = true
            }
        }

        override fun destroy() = Unit // Asset und Materialien gehören den SceneView-Loadern.
    }
}

/** true, wenn das GLB dargestellt wird; andernfalls zeichnet der Aufrufer seine Ersatzgeometrie. */
@Composable
internal fun SceneScope.SpielbrettModellNode(
    modelle: SpielbrettModelle,
    asset: SpielbrettModellAsset?,
    position: Position,
    rotation: Rotation = Rotation(0f),
    scale: Scale = Scale(1f),
    farbe: Color = Color.White,
    bodenFarbe: Color? = null,
): Boolean {
    if (asset == null || !modelle.verfuegbar(asset)) return false
    val node = remember(modelle, asset) { modelle.nehmen(asset) } ?: return false
    DisposableEffect(modelle, asset, node) {
        onDispose { modelle.zurueck(asset, node) }
    }
    SideEffect {
        node.aktualisieren(position, rotation, scale, farbe, bodenFarbe)
    }
    NodeLifecycle(node, content = null)
    return true
}
