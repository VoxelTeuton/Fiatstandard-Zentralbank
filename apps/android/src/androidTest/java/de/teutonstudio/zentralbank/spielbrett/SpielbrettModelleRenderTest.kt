package de.teutonstudio.zentralbank.spielbrett

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.MainActivity
import de.teutonstudio.zentralbank.fachlogik.modell.*
import io.github.sceneview.*
import io.github.sceneview.math.Position
import io.github.sceneview.math.Scale
import io.github.sceneview.utils.destroy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class SpielbrettModelleRenderTest {
    @Test
    fun turmDrehtUnabhaengigUndKehrtNachAusleiheZurueck() = runBlocking(Dispatchers.Main) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val egl = createEglContext()
        val engine = createEngine(egl)
        val materialien = engine.createMaterialLoader(context)
        val loader = engine.createModelLoader(context)
        val pool = SpielbrettModelle(loader, materialien)
        val asset = SpielbrettModellAsset.PANZER
        try {
            pool.laden(context, setOf(asset))
            val panzer = requireNotNull(pool.nehmen(asset))
            val turm = panzer.renderableNodes.single { it.name == "Panzerturm" }
            val rumpf = panzer.renderableNodes.single { it.name == "Fahrgestell" }
            val kurs = io.github.sceneview.math.Rotation(y = -60f)
            panzer.aktualisieren(Position(0f), kurs, Scale(.55f), Color.White, null, 45f)
            assertEquals(TURM_X, turm.position.x, .0001f)
            assertEquals(45f, turm.rotation.y, .001f)
            assertEquals(0f, rumpf.rotation.y, .001f)
            assertEquals(-60f, panzer.rotation.y, .001f)
            pool.zurueck(panzer)
            val erneut = requireNotNull(pool.nehmen(asset))
            assertSame(panzer, erneut)
            erneut.aktualisieren(Position(0f), kurs, Scale(.55f), Color.White, null)
            assertEquals(0f, turm.rotation.y, .001f)
            pool.zurueck(erneut)
        } finally {
            pool.vorAssetFreigabeAufraeumen()
            loader.destroy()
            materialien.destroy()
            engine.destroy()
            egl.destroy()
        }
    }

    @Test
    fun verschobeneRenderkomponenteErhaeltMaterialUndFehlendeWirdAusgesondert() = runBlocking(Dispatchers.Main) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val egl = createEglContext()
        val engine = createEngine(egl)
        val materialien = engine.createMaterialLoader(context)
        val loader = engine.createModelLoader(context)
        val pool = SpielbrettModelle(loader, materialien)
        val asset = SpielbrettModellAsset.GELAENDE_EBENE
        try {
            pool.laden(context, setOf(asset))
            val a = requireNotNull(pool.nehmen(asset))
            val b = requireNotNull(pool.nehmen(asset))
            val renderable = b.renderableNodes.single()
            val vorher = renderable.renderableInstance
            val manager = engine.renderableManager
            // Durch das Entfernen von A rückt das zuletzt erzeugte B an dessen Platz.
            engine.destroyRenderable(a.renderableNodes.single().entity)
            val aktuell = manager.getInstance(renderable.entity)
            assertNotEquals(0, aktuell)
            assertNotEquals(vorher, aktuell)
            assertEquals(aktuell, renderable.renderableInstance)
            val original = manager.getMaterialInstanceAt(aktuell, 0).nativeObject
            fun material() = manager.getMaterialInstanceAt(manager.getInstance(renderable.entity), 0).nativeObject
            fun faerbe(node: SpielbrettModelle.ModellNode, farbe: Color?) {
                node.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f), Scale(1f), Color.White, farbe)
            }
            faerbe(b, Color.Blue)
            val blau = material()
            assertNotEquals(original, blau)
            faerbe(a, Color.Red)
            assertFalse(a.verwendbar)
            assertEquals(blau, material())
            pool.zurueck(b)
            assertEquals(original, material())
            pool.zurueck(a)
            assertSame(b, pool.nehmen(asset))
            // Ein falscher Palettenumfang darf auch bei gültiger Entity nichts überschreiben.
            faerbe(b, Color.Blue)
            b.festeMaterialien = listOf(emptyList())
            faerbe(b, null)
            assertFalse(b.verwendbar)
            assertEquals(blau, material())
        } finally {
            pool.vorAssetFreigabeAufraeumen()
            loader.destroy()
            materialien.destroy()
            engine.destroy()
            egl.destroy()
        }
    }

    @Test
    fun alleGlbsRendernMitGetrenntenSpielerfarbenNachDreiSzenenwechseln() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertEquals(SpielbrettModellAsset.entries.size, context.assets.list("spielbrett")!!.size)
        val generation = mutableIntStateOf(0)
        val fertig = AtomicInteger(-1)
        val pool = AtomicReference<SpielbrettModelle>()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    key(generation.intValue) {
                        val nummer = generation.intValue
                        val engine = rememberSpielbrettEngine()
                        val materialien = rememberMaterialLoader(engine)
                        val loader = rememberModelLoader(engine)
                        val modelle = remember(loader) { SpielbrettModelle(loader, materialien) }
                        val kamera = rememberCameraNode(engine).apply {
                            position = Position(0f, 18f, 23f)
                            lookAt(Position(0f, 0f, 0f), smooth = false)
                        }
                        LaunchedEffect(modelle) { modelle.laden(context, SpielbrettModellAsset.entries.toSet()) }
                        val geladen = SpielbrettModellAsset.entries.all { modelle.verfuegbar(it) }
                        SceneView(engine = engine, materialLoader = materialien, modelLoader = loader,
                            cameraNode = kamera, cameraManipulator = null) {
                            SpielbrettModellAsset.entries.forEachIndexed { index, asset ->
                                key(asset) {
                                    SpielbrettModellNode(modelle, asset,
                                        position = Position((index % 7 - 3) * 2.7f, 0f, (index / 7 - 2) * 2.7f),
                                        scale = Scale(1.2f), farbe = Color.Red)
                                }
                            }
                            SpielbrettModellNode(modelle, SpielbrettModellAsset.HAUPTBAHNHOF,
                                position = Position(8.1f, 0f, 5.4f), scale = Scale(1.2f), farbe = Color.Blue)
                            SideEffect {
                                if (geladen) {
                                    assertTrue(engine.isAutomaticInstancingEnabled)
                                    pool.set(modelle)
                                    fertig.set(nummer)
                                }
                            }
                        }
                    }
                }
            }
            repeat(3) { nummer ->
                if (nummer > 0) scenario.onActivity { generation.intValue = nummer }
                val ende = SystemClock.uptimeMillis() + 20_000
                while (fertig.get() != nummer && SystemClock.uptimeMillis() < ende) SystemClock.sleep(100)
                assertEquals("Alle Modelle in Szene $nummer", nummer, fertig.get())
                scenario.onActivity { activity ->
                    android.util.Log.i("SpielbrettRenderTest", "Szene $nummer: Native-Heap ${android.os.Debug.getNativeHeapAllocatedSize()}")
                    assertFalse(activity.isFinishing)
                    val modelle = pool.get()
                    SpielbrettModellAsset.entries.forEach { asset ->
                        val node = requireNotNull(modelle.nehmen(asset)) { asset.name }
                        modelle.zurueck(node)
                    }
                    val a = requireNotNull(modelle.nehmen(SpielbrettModellAsset.HAUPTBAHNHOF))
                    val b = requireNotNull(modelle.nehmen(SpielbrettModellAsset.HAUPTBAHNHOF))
                    assertSame(a.model, b.model)
                    fun spielerIds(node: SpielbrettModelle.ModellNode): List<Long> {
                        val gebunden = node.materialInstances
                        return node.festeMaterialien.flatMapIndexed { gruppe, materialien ->
                            materialien.mapIndexedNotNull { index, original ->
                                if (original.name == "Spielerfarbe") gebunden[gruppe][index].nativeObject else null
                            }
                        }
                    }
                    a.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f), Scale(1f), Color.Red, null)
                    b.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f), Scale(1f), Color.Red, null)
                    val rot = spielerIds(a)
                    assertTrue(rot.isNotEmpty())
                    assertEquals("Gleiche Spielerfarben müssen natives Instancing erlauben", rot, spielerIds(b))
                    b.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f), Scale(1f), Color.Blue, null)
                    val blauSpieler = spielerIds(b)
                    assertNotEquals(rot, blauSpieler)
                    assertEquals(rot, spielerIds(a))
                    b.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f), Scale(1f), Color.Green, null)
                    assertNotEquals(blauSpieler, spielerIds(b))
                    assertEquals(rot, spielerIds(a))
                    b.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f), Scale(1f), Color.Red, null)
                    assertEquals(rot, spielerIds(b))
                    android.util.Log.i("SpielbrettRenderTest", "gltfio_originalmaterialien_geteilt=" +
                        a.modelInstance.materialInstances.zip(b.modelInstance.materialInstances)
                            .all { (links, rechts) -> links.nativeObject == rechts.nativeObject })
                    a.festeMaterialien.zip(b.festeMaterialien).forEach { (materialienA, materialienB) ->
                        materialienA.zip(materialienB).forEach { (materialA, materialB) ->
                            assertSame("Feste GLB-Materialien müssen für natives Instancing geteilt werden",
                                materialA, materialB)
                            assertEquals(materialA.nativeObject, materialB.nativeObject)
                        }
                    }
                    // Auch nach dem statischen Warm-up müssen native Transformationen
                    // ohne laufende Animations-/Bone-Berechnung weiter aktualisierbar sein.
                    repeat(10) { b.onFrame(SystemClock.elapsedRealtimeNanos()) }
                    b.aktualisieren(Position(4f, 2f, 3f), io.github.sceneview.math.Rotation(0f),
                        Scale(1.5f), Color.Blue, null)
                    assertEquals(Position(4f, 2f, 3f), b.worldPosition)
                    assertEquals(Scale(1.5f), b.worldScale)
                    modelle.zurueck(a)
                    modelle.zurueck(b)
                    val bodenA = requireNotNull(modelle.nehmen(SpielbrettModellAsset.GELAENDE_EBENE))
                    val bodenB = requireNotNull(modelle.nehmen(SpielbrettModellAsset.GELAENDE_EBENE))
                    assertSame(bodenA.festeMaterialien.first().first(), bodenB.festeMaterialien.first().first())
                    bodenA.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f),
                        Scale(1f), Color.White, Color.Green)
                    bodenB.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f),
                        Scale(1f), Color.White, Color.Blue)
                    assertNotEquals(bodenA.materialInstances.first().first().nativeObject,
                        bodenB.materialInstances.first().first().nativeObject)
                    val blau = bodenB.materialInstances.first().first().nativeObject
                    bodenA.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f),
                        Scale(1f), Color.White, Color.Blue)
                    assertEquals(blau, bodenA.materialInstances.first().first().nativeObject)
                    bodenA.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f),
                        Scale(1f), Color.White, Color.Green)
                    assertEquals(blau, bodenB.materialInstances.first().first().nativeObject)
                    bodenA.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f),
                        Scale(1f), Color.White, null)
                    assertEquals(bodenA.festeMaterialien.first().first().nativeObject,
                        bodenA.materialInstances.first().first().nativeObject)
                    assertNotEquals(bodenA.materialInstances.first().first().nativeObject,
                        bodenB.materialInstances.first().first().nativeObject)
                    modelle.zurueck(bodenA)
                    modelle.zurueck(bodenB)
                    val wiederverwendet = requireNotNull(modelle.nehmen(SpielbrettModellAsset.HAUPTBAHNHOF))
                    assertSame(b, wiederverwendet)
                    wiederverwendet.aktualisieren(Position(0f), io.github.sceneview.math.Rotation(0f),
                        Scale(1f), Color.Red, null)
                    assertEquals(rot, spielerIds(wiederverwendet))
                    modelle.zurueck(wiederverwendet)
                }
            }
            SystemClock.sleep(700)
            instrumentation.uiAutomation.takeScreenshot()?.let { bild ->
                File(requireNotNull(context.getExternalFilesDir("ui-lasttest")), "spielbrett-modelle.png").outputStream().use {
                    bild.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                bild.recycle()
            }
        }
    }

    @Test
    fun grosseKarteMitGelaendeVorkommenUndAnlagenBleibtBedienbar() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val hexagon = KartenHexagon(radius = 12)
        val geometrie = berechneSpielbrettGeometrie(hexagon)
        val typen = GelaendeTyp.entries
        val modell = Spielbrett3DModell(
            hexagon = hexagon,
            auflagen = geometrie.dreiecke.filterIndexed { index, _ -> index % 7 != 0 }.mapIndexed { index, dreieck ->
                DreieckAuflage(dreieck.position, DreieckTyp(typen[index % typen.size].name, Color.Green,
                    modellAsset = SpielbrettModellAsset.fuerGelaende(typen[index % typen.size])))
            },
            kantenObjekte = listOf(
                KantenObjektAuflage(geometrie.dreiecke[0].position.zuKartenFeld().kanten().first(),
                    SpielObjektTyp("Frachtschiff", Color.Red, SpielObjektForm.FRACHTSCHIFF),
                    objektId = "render-schiff",
                    bewegungsRoute = listOf(geometrie.dreiecke[0].position.zuKartenFeld().kanten().first())),
                KantenObjektAuflage(geometrie.dreiecke[4].position.zuKartenFeld().kanten().first(),
                    SpielObjektTyp("Schiene", Color.Red, SpielObjektForm.SCHIENE)),
            ),
            feldObjekte = BauteilTyp.entries.mapIndexed { index, bauteil ->
                FeldObjektAuflage(geometrie.dreiecke[index * 7 + 1].position,
                    SpielObjektTyp(bauteil.name, Color.Red, SpielObjektForm.ABBAUEINHEIT,
                        modellAsset = SpielbrettModellAsset.fuerBauteil(bauteil)))
            } + VorkommensArt.entries.mapIndexed { index, art ->
                FeldObjektAuflage(geometrie.dreiecke[index * 7 + 1].position,
                    SpielObjektTyp(art.name, Color.Gray, SpielObjektForm.MARKIERUNG,
                        modellAsset = SpielbrettModellAsset.fuerVorkommen(art)))
            },
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent { Spielbrett3D(modell) } }
            SystemClock.sleep(5_000)
            scenario.onActivity { assertFalse(it.isFinishing) }
            instrumentation.uiAutomation.takeScreenshot()?.let { bild ->
                File(instrumentation.targetContext.cacheDir, "spielbrett-grosse-karte.png").outputStream().use {
                    bild.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                bild.recycle()
            }
        }
    }
}
