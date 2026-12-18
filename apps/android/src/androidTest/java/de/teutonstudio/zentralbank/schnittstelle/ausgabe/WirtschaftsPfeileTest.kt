package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBTheme
import de.teutonstudio.zentralbank.schnittstelle.theme.Leseblatt
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WirtschaftsPfeileTest {
    @get:Rule val compose = createComposeRule()

    @Test fun schaefteRagenNichtAusDenDreiecken() {
        lateinit var messer: TextMeasurer
        lateinit var farben: WirtschaftsFarben
        compose.setContent {
            messer = rememberTextMeasurer()
            farben = WirtschaftsFarben(blattFarben)
        }
        compose.runOnIdle {
            fun pruefe(ziel: String, y: Float = 0f, vonRechts: Boolean = false) {
                val rahmen = WirtschaftsGraph.knoten.getValue(ziel).rahmen
                val spitze = if (vonRechts) rahmen.centerRight + Offset(2f, y) else rahmen.centerLeft + Offset(-2f, y)
                // Ausschnitt achtfach vergrößern. Die Spitze liegt bei (48, 24) und zeigt immer nach rechts.
                val bild = ImageBitmap(64, 48)
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bild), Size(64f, 48f)) {
                    drawRect(farben.blatt.papier)
                    withTransform({
                        translate(48f, 24f)
                        scale(if (vonRechts) -8f else 8f, 8f, Offset.Zero)
                        translate(-spitze.x, -spitze.y)
                    }) { zeichneWirtschaftsPlan(farben, messer) }
                }
                val pixel = bild.toPixelMap()
                val papier = farben.blatt.papier
                check(pixel[16, 24] != papier) { "Pfeilspitze fehlt bei $ziel" }
                assertEquals(ziel, papier, pixel[52, 24]) // vor der Spitze
                assertEquals(ziel, papier, pixel[44, 32]) // neben der schmalen Spitze
            }
            pruefe("ANGLER")
            pruefe("STAHLFABRIK", 15f)
            pruefe("METZGER")
            pruefe("DIESEL")
            pruefe("HAFEN")
            pruefe("HAUPTBAHNHOF")
        }
    }

    @Test fun pfeileImDunklenWirtschaftsplanVergroessern() {
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                CZBTheme(darkTheme = true) { Leseblatt { KatalogWirtschaftsuebersicht {} } }
            }
        }
        val graph = compose.onNodeWithTag("wirtschaft-graph")
        val fabrik = compose.onNodeWithTag("wirtschaft-knoten-STAHLFABRIK")
        val breite = fabrik.fetchSemanticsNode().boundsInRoot.width
        graph.performTouchInput {
            val anker = Offset(width * .26f, center.y)
            val abstand = Offset(width * .07f, 0f)
            pinch(start0 = anker - abstand, start1 = anker + abstand,
                end0 = anker - abstand * 3f, end1 = anker + abstand * 3f)
        }
        check(fabrik.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.width > breite * 2)
        katalogBild("wirtschaft-pfeile")
    }
}
