package de.teutonstudio.zentralbank.spielbrett

import androidx.compose.ui.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import io.github.sceneview.createEglContext
import io.github.sceneview.createEngine
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.utils.destroy
import org.junit.Assert.*
import org.junit.Test

class SpielbrettMaterialienLastTest {
    @Test
    fun vieleMetadatenRevisionenTeilenNativeMaterialienBeiGleicherDarstellung() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val egl = createEglContext()
            val engine = createEngine(egl)
            val loader = MaterialLoader(engine, instrumentation.targetContext)
            try {
                val cache = SpielbrettMaterialien(loader)
                val basis = SpielObjektTyp("Verwaltung", Color.Red, SpielObjektForm.HAUPTBAHNHOF,
                    istVerwaltungsstandort = true)
                val normal = cache.objekt(basis).nativeObject
                val auswahl = cache.objekt(basis.copy(zustand = ObjektDarstellungsZustand.AUSGEWAEHLT)).nativeObject
                val zerstoert = cache.objekt(basis.copy(zustand = ObjektDarstellungsZustand.ZERSTOERT)).nativeObject
                val blau = cache.objekt(basis.copy(farbe = Color.Blue)).nativeObject
                assertEquals(4, setOf(normal, auswahl, zerstoert, blau).size)
                val kern = cache.kern(basis).nativeObject
                val halo = cache.halo(basis).nativeObject
                assertNotEquals(kern, halo)
                repeat(20) { revision ->
                    repeat(1000) { index ->
                        val typ = basis.copy(name = "Gebäude $index Revision $revision",
                            infos = listOf(SpielObjektInfoEintrag("Revision", revision.toString())),
                            spieler = setOf("Spieler ${index % 7}"))
                        assertEquals(normal, cache.objekt(typ).nativeObject)
                        assertEquals(kern, cache.kern(typ).nativeObject)
                        assertEquals(halo, cache.halo(typ).nativeObject)
                    }
                    cache.aktualisiereNacht((revision % 11) / 10f)
                }
                assertEquals(normal, cache.objekt(basis).nativeObject)
                assertEquals(kern, cache.kern(basis).nativeObject)
                assertEquals(halo, cache.halo(basis).nativeObject)
                cache.aktualisiereNacht(1f)
                val spaeterHalo = cache.halo(basis.copy(farbe = Color.Blue)).nativeObject
                assertNotEquals(halo, spaeterHalo)
                cache.aktualisiereNacht(1f)
                assertEquals(spaeterHalo, cache.halo(basis.copy(name = "Später", farbe = Color.Blue)).nativeObject)
                assertEquals(normal, cache.auflage(DreieckTyp("andere Metadaten", Color.Red,
                    metallisch = 0.3f, rauheit = 0.62f)).nativeObject)
                assertNotEquals(normal, cache.auflage(DreieckTyp("Rauer", Color.Red,
                    metallisch = 0.3f, rauheit = 0.9f)).nativeObject)
            } finally {
                loader.destroy()
                engine.destroy()
                egl.destroy()
            }
        }
    }
}
