package de.teutonstudio.zentralbank.spielbrett

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import com.google.android.filament.LightManager
import com.google.android.filament.MaterialInstance
import de.teutonstudio.zentralbank.BuildConfig
import io.github.sceneview.SceneScope
import io.github.sceneview.geometries.Geometry
import io.github.sceneview.geometries.UvCoordinate
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.math.Direction
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.node.GeometryNode
import kotlin.math.PI
import kotlin.math.sqrt

/** Meer, Binnengewässer und Brandung teilen dieselbe, von der Spieluhr unabhängige Phase. */
internal class WasserAnimation(loader: MaterialLoader) {
    private val material = loader.createMaterial("licht/wasser.filamat")
    val meer = loader.createInstance(material).apply { setParameter("binnen", 0f) }
    val binnen = loader.createInstance(material).apply { setParameter("binnen", 1f) }
    val brandung = loader.createInstance(loader.createMaterial("licht/brandung.filamat"))

    fun aktualisieren(nanos: Long) {
        val phase = (nanos % 48_000_000_000L * (2 * PI / 48_000_000_000L)).toFloat()
        meer.setParameter("phase", phase)
        binnen.setParameter("phase", phase)
        brandung.setParameter("phase", phase)
    }

    fun beleuchten(nacht: Float) {
        meer.setParameter("nacht", nacht)
        binnen.setParameter("nacht", nacht)
        brandung.setParameter("nacht", nacht)
    }
}

@SuppressLint("RestrictedApi")
@Composable
internal fun SceneScope.Brandung(kueste: Kueste, material: MaterialInstance,
    position: Position = Position(0f, 0f, 0f), kurs: Float = 0f) {
    val node = remember(engine, kueste, material) {
        val ecken = buildList {
            for ((ufer, see, fels) in kueste.brandung) {
                add(Geometry.Vertex(position = Position(ufer.x, BRANDUNG_HOEHE, ufer.z),
                    uvCoordinate = UvCoordinate(0f, fels)))
                add(Geometry.Vertex(position = Position(see.x, BRANDUNG_HOEHE, see.z),
                    uvCoordinate = UvCoordinate(1f, fels)))
            }
        }
        val geometrie = Geometry.Builder().vertices(ecken).indices(kueste.indizes).build(engine)
        GeometryNode(engine, geometrie, material).apply {
            isShadowCaster = false
            isShadowReceiver = false
            isTouchable = false
            collisionShape = null
        }
    }
    SideEffect {
        node.position = position
        node.rotation = Rotation(y = kurs)
    }
    NodeLifecycle(node, content = null)
}

internal fun HimmelsDarstellung.fensterlicht(): Float {
    val daemmerung = (1f - lichtHoeheGrad / 16f).coerceIn(0f, 1f)
    return nachtAnteil + (1f - nachtAnteil) * .46f * daemmerung * daemmerung
}

/** Eine gemeinsame Palette für alle Gebäude, unabhängig von der Spielerfarbe. */
internal class Gebaeudelicht(private val loader: MaterialLoader) {
    private val glas by lazy { loader.createMaterial("licht/fenster.filamat") }
    private val fenster = mutableMapOf<String, MaterialInstance>()
    private var dunkelheit = 0f
    private var strahl: MaterialInstance? = null

    fun material(original: MaterialInstance): MaterialInstance {
        val name = original.name
        if (name !in glasnamen) return original
        return fenster.getOrPut(name) {
            loader.createInstance(glas).apply {
                when (name) {
                    "Licht" -> setParameter("glasfarbe", 1f, .77f, .23f)
                    "Bank_Glas" -> setParameter("glasfarbe", .025f, .24f, .24f)
                    "Glas" -> setParameter("glasfarbe", .065f, .25f, .32f)
                    else -> setParameter("glasfarbe", .055f, .075f, .08f)
                }
                setParameter("leuchtfeuer", if (name == "Licht") 1f else 0f)
                setParameter("dunkelheit", dunkelheit)
            }
        }
    }

    fun kegel() = strahl ?: loader.createInstance(loader.createMaterial("licht/lichtkegel.filamat")).also {
        strahl = it
        it.setParameter("helligkeit", .12f + .82f * dunkelheit)
    }

    fun aktualisieren(himmel: HimmelsDarstellung) {
        val neu = himmel.fensterlicht()
        if (dunkelheit == neu) return
        dunkelheit = neu
        fenster.values.forEach { it.setParameter("dunkelheit", neu) }
        strahl?.setParameter("helligkeit", .12f + .82f * neu)
    }

    private companion object {
        val glasnamen = setOf("Glas", "Bank_Glas", "Fenster", "Licht")
    }
}

// Vorderfläche und optische Achse der Laterne in dampflok.glb.
internal const val LOKLICHT_FRONT = .227f
internal const val LOKLICHT_HOEHE = .128f
private const val STRAHL_KANAL = 1
internal const val HAFENLICHT_GLASHOEHE = .5945f
internal const val HAFENLICHT_GEFAELLE = .25f
internal const val HAFENLICHT_AUSSENWINKEL = .19f
internal const val HAFENLICHT_VORSPRUNG = .10f

/** Drehpunkt in der Mitte des achteckigen Glases von hafen_feuer.glb. */
@SuppressLint("RestrictedApi")
@Composable
internal fun SceneScope.Hafenfeuer(basis: Position, faktor: Float, licht: Gebaeudelicht, nacht: Float) {
    val ort = Position(basis.x, basis.y + HAFENLICHT_GLASHOEHE * faktor, basis.z)
    Lichtkegel(ort, licht, HAFENLICHT_VORSPRUNG * faktor, 1200f + 20_000f * nacht)
}

@Composable
internal fun SceneScope.Lokscheinwerfer(punkt: Gleispunkt, kurs: Rotation, licht: Gebaeudelicht, dunkelheit: Float) {
    val front = punkt.versetzt(LOKLICHT_FRONT, 0f)
    val ort = Position(front.x, GLEIS_OBERKANTE + LOKLICHT_HOEHE, front.z)
    Lichtkegel(ort, licht, .008f, 950f * dunkelheit, kurs)
}

/** Gemeinsame lokale +X-Achse für den sichtbaren Strahl und seine Schattenkarte. */
@SuppressLint("RestrictedApi")
@Composable
private fun SceneScope.Lichtkegel(
    ort: Position, licht: Gebaeudelicht, vorsprung: Float, staerke: Float, kurs: Rotation? = null,
) {
    val lok = kurs != null
    val dx = 1f / sqrt(1f + HAFENLICHT_GEFAELLE * HAFENLICHT_GEFAELLE)
    val richtung = Direction(dx, -HAFENLICHT_GEFAELLE * dx, 0f)
    val kegel = remember(engine, licht, lok) {
        // Der Shader berechnet den weichen Rand aus dem Radius .034 + .46 * u.
        // Für die kurze Loklaterne nur den vorderen Teil des Kegels verwenden.
        val ecken = buildList {
            for (ende in listOf(0f, 1f)) for (seite in listOf(-1f, 1f)) {
                val x = if (lok) vorsprung + ende * 1.24f else .075f + ende * 3.9f
                val u = if (lok) (.015f + .20f * ende - .034f) / .46f else ende
                val radius = (.034f + .46f * u) * seite
                add(Geometry.Vertex(position = Position(x, -HAFENLICHT_GEFAELLE * x, radius),
                    // Die beleuchtete Seite zeigt unabhängig vom Blickwinkel zur Lampe.
                    normal = -richtung,
                    uvCoordinate = UvCoordinate(u, .5f + radius)))
            }
        }
        val geometrie = Geometry.Builder().vertices(ecken)
            .indices(listOf(0, 1, 2, 1, 3, 2)).build(engine)
        GeometryNode(engine, geometrie, licht.kegel()).apply {
            isShadowCaster = false
            isShadowReceiver = true
            // Sonne, Mond und Fenster dürfen den Strahl im Schatten nicht aufhellen.
            setLightChannel(0, false)
            setLightChannel(STRAHL_KANAL, true)
            isTouchable = false
            collisionShape = null
            if (!lok) {
                val versatz = (ort.x * 47f + ort.z * 83f) % 360f
                onFrame = { nanos ->
                    val fest = if (BuildConfig.DEBUG) Spielbrett3DInstrumentierung.festerHafenwinkelGrad else null
                    rotation = Rotation(y = fest ?: (versatz + (nanos % 5_000_000_000L) * 7.2e-8f))
                }
            }
        }
    }
    SideEffect {
        kegel.position = ort
        if (kurs != null) kegel.rotation = kurs
    }
    NodeLifecycle(kegel) {
        LightNode(
            type = LightManager.Type.SPOT,
            // Die Laterne darf den eigenen Strahl nicht abschatten.
            position = Position(vorsprung, -HAFENLICHT_GEFAELLE * vorsprung, 0f),
            direction = richtung,
            intensity = staerke,
            apply = {
                // Kanal 0 beleuchtet weiterhin das Brett, der zweite Kanal den Lichtkegel.
                lightChannel(STRAHL_KANAL, true)
                color(1f, .75f, .38f)
                spotLightCone(.075f, HAFENLICHT_AUSSENWINKEL)
                falloff(if (lok) 1.45f else 4.8f)
                castShadows(true)
                shadowOptions(LightManager.ShadowOptions().apply { mapSize = if (lok) 128 else 256 })
            },
        )
    }
}

/** Gemeinsame Rumpfkontur in lokalen Koordinaten, mit dem Brandungsmaterial der Küste. */
internal val schiffssaum by lazy {
    val ring = List(32) { i ->
        val winkel = i * PI / 16
        val x = kotlin.math.cos(winkel).toFloat()
        val z = kotlin.math.sin(winkel).toFloat()
        Brandungspunkt(BrettPunkt(.313f * x, .084f * z), BrettPunkt(.395f * x, .16f * z), -1f)
    }
    Kueste(null, null, ring, ring.indices.flatMap { i ->
        val a = i * 2
        val b = (i + 1) % ring.size * 2
        listOf(a, a + 1, b, b, a + 1, b + 1)
    })
}
