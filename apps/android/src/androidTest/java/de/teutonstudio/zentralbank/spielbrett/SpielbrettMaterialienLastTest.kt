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
                val licht = Gebaeudelicht(loader)
                val kegel = licht.kegel().nativeObject
                assertNotEquals(kern, kegel)
                repeat(20) { revision ->
                    repeat(1000) { index ->
                        val typ = basis.copy(name = "Gebäude $index Revision $revision",
                            infos = listOf(SpielObjektInfoEintrag("Revision", revision.toString())),
                            spieler = setOf("Spieler ${index % 7}"))
                        assertEquals(normal, cache.objekt(typ).nativeObject)
                        assertEquals(kern, cache.kern(typ).nativeObject)
                        assertEquals(kegel, licht.kegel().nativeObject)
                    }
                    licht.aktualisieren(HimmelsDarstellung.fuerNachtFortschritt((revision % 11) / 10f))
                }
                assertEquals(normal, cache.objekt(basis).nativeObject)
                assertEquals(kern, cache.kern(basis).nativeObject)
                assertEquals(kegel, licht.kegel().nativeObject)
                val wasser = WasserAnimation(loader)
                val meer = wasser.meer.nativeObject
                val binnen = wasser.binnen.nativeObject
                val brandung = wasser.brandung.nativeObject
                assertNotEquals(meer, binnen)
                repeat(1000) {
                    wasser.aktualisieren(it * 16_666_667L)
                    wasser.beleuchten((it % 11) / 10f)
                    assertEquals(meer, wasser.meer.nativeObject)
                    assertEquals(binnen, wasser.binnen.nativeObject)
                    assertEquals(brandung, wasser.brandung.nativeObject)
                }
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
