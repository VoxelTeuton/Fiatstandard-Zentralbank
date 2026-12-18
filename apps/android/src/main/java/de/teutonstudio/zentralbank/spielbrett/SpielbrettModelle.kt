package de.teutonstudio.zentralbank.spielbrett

import android.content.Context
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.google.android.filament.MaterialInstance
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
 * Feste Materialien werden je Asset geteilt. Boden- und Spielerfarben verwenden
 * unveränderliche Paletten; Farbwechsel binden eine andere Materialmatrix.
 */
internal class SpielbrettModelle(
    private val loader: ModelLoader,
    private val materialLoader: MaterialLoader,
) {
    val licht = Gebaeudelicht(materialLoader)
    private val modelle = mutableStateMapOf<SpielbrettModellAsset, FilamentAsset?>()
    private val instanzen = mutableListOf<ModellNode>()
    private val frei = mutableMapOf<SpielbrettModellAsset, MutableList<ModellNode>>()
    private var freigegeben = false
    private val gemeinsameMaterialien = mutableMapOf<SpielbrettModellAsset,
        List<List<MaterialInstance>>>()
    private val bodenPaletten = mutableMapOf<Pair<SpielbrettModellAsset, Color>, List<List<MaterialInstance>>>()
    private val spielerPaletten = mutableMapOf<Pair<SpielbrettModellAsset, Color>, List<List<MaterialInstance>>>()

    private fun spielerMaterialien(asset: SpielbrettModellAsset, farbe: Color): List<List<MaterialInstance>> =
        spielerPaletten.getOrPut(asset to farbe) {
            val basis = gemeinsameMaterialien.getValue(asset)
            if (basis.none { gruppe -> gruppe.any { it.name == "Spielerfarbe" } }) basis else {
                val material = materialLoader.createColorInstance(Color.White, metallic = 0.05f, roughness = 0.7f)
                    .apply { setColor(farbe) }
                basis.map { gruppe -> gruppe.map { if (it.name == "Spielerfarbe") material else it } }
            }
        }

    private fun bodenMaterialien(asset: SpielbrettModellAsset, farbe: Color): List<List<MaterialInstance>> = bodenPaletten.getOrPut(asset to farbe) {
        // Gleiche Shaderparameter wie bei den bisherigen einzelnen Bodenmaterialien.
        // Nach dem Erzeugen wird dieses Material nicht mehr umgefärbt.
        val material = materialLoader.createColorInstance(Color.White, metallic = 0.05f, roughness = 0.7f)
            .apply { setColor(farbe) }
        gemeinsameMaterialien.getValue(asset).map { gruppe ->
            gruppe.map { material }
        }
    }

    fun verfuegbar(asset: SpielbrettModellAsset?) = !freigegeben && asset != null && modelle[asset] != null

    fun verarbeitet(asset: SpielbrettModellAsset?) = asset == null || modelle.containsKey(asset)

    fun anzahlAktiverVorkommen() = instanzen.count {
        it.modellAsset.istVorkommen && it.verwendbar && it.materialienGesetzt
    }

    fun vorAssetFreigabeAufraeumen() {
        if (freigegeben) return
        freigegeben = true
        if (modelle.values.none { it != null }) return
        val renderables = loader.engine.renderableManager
        // Die Szene ist bereits ausgehängt. Geteilte Bindungen vor der ersten
        // Asset-Freigabe lösen, ohne den GLBs ein fremdes Material zuzuweisen.
        val entities = buildSet {
            instanzen.forEach { node -> node.renderableNodes.forEach { add(it.entity) } }
            modelle.values.filterNotNull().forEach { asset -> asset.renderableEntities.forEach { add(it) } }
        }
        entities.forEach { entity ->
            val instanz = renderables.getInstance(entity)
            if (instanz == 0) return@forEach
            repeat(renderables.getPrimitiveCount(instanz)) { primitive ->
                renderables.clearMaterialInstanceAt(instanz, primitive)
            }
        }
        instanzen.clear()
        frei.clear()
    }

    // Filament darf Modelle nur auf dem Thread seines Renderers anlegen.
    suspend fun laden(context: Context, assets: Set<SpielbrettModellAsset>) = withContext(Dispatchers.Main.immediate) {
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
            if (freigegeben) return@withContext
            modelle[asset] = try {
                loader.createModel(ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); flip() }, releaseSourceData = false)
            } catch (exception: Exception) {
                Log.e("SpielbrettModelle", "GLB konnte nicht geladen werden: ${asset.assetPfad}", exception)
                null
            }
        }
    }

    fun nehmen(asset: SpielbrettModellAsset): ModellNode? {
        if (freigegeben) return null
        frei[asset]?.removeLastOrNull()?.let { return it }
        val model = modelle[asset] ?: return null
        val instance = loader.createInstance(model) ?: return null
        val bodenPalette: ((Color) -> List<List<MaterialInstance>>)? =
            if (asset == SpielbrettModellAsset.GELAENDE_EBENE || asset == SpielbrettModellAsset.SPIEL_GELAENDE_EBENE) {
                { farbe -> bodenMaterialien(asset, farbe) }
            } else null
        return ModellNode(asset, instance, { freigegeben }, { loader.progress >= 1f }, bodenPalette,
            { farbe -> spielerMaterialien(asset, farbe) }).apply {
            // gltfio erzeugt je Instanz eigene Materialien, auch für unveränderte
            // Flächen. Geteilte feste Materialien ermöglichen natives Instancing.
            // Asset/Instanzen bleiben bis zum Abbau dieses Loaders am Leben.
            festeMaterialien = gemeinsameMaterialien.getOrPut(asset) {
                originalMaterialien.map { gruppe -> gruppe.map(licht::material) }
            }
            instanzen.add(this)
            // aktualisieren() bindet beim ersten Aufruf direkt die benötigte Matrix.
            // Keine zusätzliche Zwischenbindung der Originale je neuem Knoten.
        }
    }

    fun zurueck(node: ModellNode) {
        node.originalMaterialienWiederherstellen()
        if (node.verwendbar) frei.getOrPut(node.modellAsset) { mutableListOf() }.add(node)
    }

    internal class ModellNode(
        val modellAsset: SpielbrettModellAsset,
        instance: com.google.android.filament.gltfio.FilamentInstance,
        private val freigegeben: () -> Boolean,
        private val ressourcenBereit: () -> Boolean,
        private val bodenPalette: ((Color) -> List<List<MaterialInstance>>)?,
        private val spielerPalette: (Color) -> List<List<MaterialInstance>>,
    ) :
        ModelNode(instance, autoAnimate = false) {
        init {
            // Das Brett ermittelt Feld- und Bauwerktreffer selbst aus dem Kamerastrahl.
            // SceneView würde sonst vor jeder Bewegung zusätzlich alle GLB-Bounding-
            // Boxen transformieren und prüfen, obwohl der Treffer ungenutzt bleibt.
            collisionShape = null
            isShadowCaster = true
            isShadowReceiver = true
        }
        private val hatAnimationen = animator.animationCount > 0
        private var statischesModellAktualisiert = false
        val originalMaterialien = materialInstances
        var festeMaterialien: List<List<MaterialInstance>> = emptyList()
        private var letzteFarbe: Color? = null
        private var letzteBodenFarbe: Color? = null
        var materialienGesetzt = false
            private set
        private val turm = if (modellAsset == SpielbrettModellAsset.PANZER)
            renderableNodes.firstOrNull { it.name == "Panzerturm" } else null
        private var letzteTurmdrehung = 0f
        private var letzteDrehung: Rotation? = null
        private var ungueltig by mutableStateOf(false)
        val verwendbar get() = !freigegeben() && !ungueltig

        private fun binden(materialien: List<List<MaterialInstance>>): Boolean {
            fun verwerfen(grund: String): Boolean {
                Log.w("SpielbrettModelle", "${modellAsset.assetPfad}: $grund. Modell wird aus dem Pool genommen.")
                ungueltig = true
                return false
            }

            if (materialien.size != renderableNodes.size) return verwerfen("Unpassende Anzahl Materialgruppen")
            val manager = engine.renderableManager
            // Filament verdichtet seine Komponenten beim Löschen anderer Objekte.
            // Alle Nummern für genau diesen synchronen Schreibvorgang neu ermitteln
            // und die gesamte Zuordnung vor der ersten Änderung prüfen.
            val nummern = IntArray(renderableNodes.size)
            for (index in renderableNodes.indices) {
                val entity = renderableNodes[index].entity
                val nummer = manager.getInstance(entity)
                if (nummer == 0) return verwerfen("Fehlende Renderkomponente für Entity $entity")
                if (manager.getPrimitiveCount(nummer) != materialien[index].size) {
                    return verwerfen("Unpassende Anzahl Teilflächen für Entity $entity")
                }
                nummern[index] = nummer
            }
            for (index in nummern.indices) {
                materialien[index].forEachIndexed { primitive, material ->
                    manager.setMaterialInstanceAt(nummern[index], primitive, material)
                }
            }
            return true
        }

        override fun onFrame(frameTimeNanos: Long) {
            // Position und Materialien werden unmittelbar in aktualisieren() gesetzt.
            // Nach dem asynchronen Laden brauchen unbewegte GLBs keine Animation,
            // Bone-Matrizen oder PopRenderable-Abfragen für jeden Geländeplatz.
            if ((hatAnimationen || !statischesModellAktualisiert) && verwendbar) {
                super.onFrame(frameTimeNanos)
                if (!hatAnimationen && ressourcenBereit()) statischesModellAktualisiert = true
            }
        }

        fun aktualisieren(
            position: Position, rotation: Rotation, scale: Scale, farbe: Color, bodenFarbe: Color?,
            turmdrehung: Float = 0f,
        ) {
            if (!verwendbar) return
            // Kein Vergleich mit rückgerechneten Eulerwinkeln. Nach dem Ausleihen
            // die gesamte Transformation vor dem ersten Bild neu setzen.
            if (!materialienGesetzt || this.position != position || letzteDrehung != rotation || this.scale != scale) {
                transform(position, rotation, scale, smooth = false)
                letzteDrehung = rotation
            }
            if (turm != null && (!materialienGesetzt || letzteTurmdrehung != turmdrehung)) {
                // SceneView initialisiert den Positionscache des GLB-Kindknotens mit Null.
                // Eine isolierte Rotation würde den Turm in das Fahrgestell versetzen.
                turm.transform(Position(TURM_X, TURM_Y, 0f), Rotation(y = turmdrehung), Scale(1f), smooth = false)
                letzteTurmdrehung = turmdrehung
            }
            if (!materialienGesetzt || letzteFarbe != farbe || letzteBodenFarbe != bodenFarbe) {
                val materialien = if (bodenPalette == null) spielerPalette(farbe)
                    else if (bodenFarbe == null) festeMaterialien else bodenPalette(bodenFarbe)
                if (!binden(materialien)) return
                letzteFarbe = farbe
                letzteBodenFarbe = bodenFarbe
                materialienGesetzt = true
            }
        }

        fun originalMaterialienWiederherstellen() {
            if (!verwendbar || !materialienGesetzt) return
            if (!binden(originalMaterialien)) return
            materialienGesetzt = false
        }

        // NodeLifecycle hängt vor dem Aufruf aus. Die Entity bleibt bis zum Asset-Abbau erhalten.
        override fun destroy() = originalMaterialienWiederherstellen()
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
    turmdrehung: Float = 0f,
): Boolean {
    if (asset == null || !modelle.verfuegbar(asset)) return false
    val node = remember(modelle, asset) { modelle.nehmen(asset) } ?: return false
    if (!node.verwendbar) return false
    DisposableEffect(modelle, asset, node) {
        onDispose { modelle.zurueck(node) }
    }
    SideEffect {
        node.aktualisieren(position, rotation, scale, farbe, bodenFarbe, turmdrehung)
    }
    NodeLifecycle(node, content = null)
    return true
}
