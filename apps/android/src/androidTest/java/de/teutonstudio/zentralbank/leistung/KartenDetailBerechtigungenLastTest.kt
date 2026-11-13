package de.teutonstudio.zentralbank.leistung

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import de.teutonstudio.zentralbank.spielbrett.*
import io.github.sceneview.math.Position
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class KartenDetailBerechtigungenLastTest {
    @get:Rule val compose = createComposeRule()
    @Test fun grosseBestandsmengenAktualisierenDieTatsaechlichenDetailaktionenBeiPhasenUndBesitzerwechsel() {
        val anna = SpielerId("Anna")
        val bernd = SpielerId("Bernd")
        val ecken = List(10000) { EckBelegung(KartenEcke(it, 0), EckGebaeudeTyp.BAHNHOF, if (it % 2 == 0) anna else bernd) }
        val route = KartenKante.zwischen(KartenEcke(0, 0), KartenEcke(1, 1))
        val seewege = List(10000) { SeewegBelegung("s$it", route.anfang, route.ende,
            if (it % 2 == 0) anna else bernd, FrachtRichtung.A_NACH_B) }
        val truppen = List(20000) { KriegsEinheitBelegung("t$it", KriegsEinheitTyp.PANZER,
            if (it % 2 == 0) anna else bernd, ort = KartenOrt.Kante(route)) }
        var belegung by mutableStateOf(KartenBelegung(ecken = ecken, seewege = seewege, kriegseinheiten = truppen))
        var spieler by mutableStateOf(anna)
        var plan by mutableStateOf(false)
        var epi by mutableStateOf(true)
        var auswahl by mutableStateOf(false)
        val ziele = List(7) { index -> BauwerkHoverZiel("z$index",
            SpielObjektTyp("Objekt $index", Color.Blue, SpielObjektForm.BAHNHOF), Position(), Position(), .1f, 0, Position(),
            ecke = if (index == 0) ecken.first().position else null,
            objektId = if (index == 1) "s0" else null,
            objektIds = if (index == 2) truppen.map { it.id } else emptyList()) }
        var aufgewertet: KartenEcke? = null
        var seeweg: String? = null
        var bewegt: List<String>? = null
        compose.setContent { CZBOracleRechnerTheme(darkTheme = false) {
            val berechtigt = rememberKartenDetailBerechtigungen(belegung, spieler, plan, epi, auswahl)
            BoxWithConstraints(Modifier.fillMaxSize()) {
                BauwerkInfoEbene(ziele, remember { mutableStateOf(emptyMap<String, Offset>()) },
                    IntSize(constraints.maxWidth, constraints.maxHeight), PaddingValues(0.dp),
                    berechtigt.aufwertbareEcken, berechtigt.aenderbareSeewege, berechtigt.beweglicheTruppen,
                    { aufgewertet = it }, { seeweg = it }, { bewegt = it; auswahl = true }, {}, Modifier.fillMaxSize())
            }
        } }
        val liste = compose.onNodeWithContentDescription("Angeheftete Objektdetails")
        liste.performScrollToNode(hasText("Objekt 0"))
        compose.onNodeWithText("Aufwerten").performClick()
        liste.performScrollToNode(hasText("Objekt 1"))
        compose.onNodeWithText("Route ändern").performClick()
        liste.performScrollToNode(hasText("Objekt 2"))
        compose.onNodeWithText("10000 Truppen bewegen").performClick()
        compose.runOnIdle {
            assertEquals(ecken.first().position, aufgewertet)
            assertEquals("s0", seeweg)
            assertEquals(truppen.filter { it.besitzer == anna }.map { it.id }, bewegt)
        }
        compose.onAllNodesWithText("Truppen bewegen", substring = true).assertCountEquals(0)
        UiBildzeiten().use { messung ->
            compose.runOnIdle { auswahl = false; plan = true }
            liste.performScrollToNode(hasText("Objekt 0"))
            compose.onNodeWithText("Aufwerten").assertExists()
            liste.performScrollToNode(hasText("Objekt 1"))
            compose.onAllNodesWithText("Route ändern").assertCountEquals(0)
            liste.performScrollToNode(hasText("Objekt 2"))
            compose.onAllNodesWithText("Truppen bewegen", substring = true).assertCountEquals(0)
            compose.runOnIdle { plan = false; epi = false }
            liste.performScrollToNode(hasText("Objekt 0"))
            compose.onAllNodesWithText("Aufwerten").assertCountEquals(0)
            compose.runOnIdle { epi = true; spieler = bernd }
            compose.onAllNodesWithText("Aufwerten").assertCountEquals(0)
            liste.performScrollToNode(hasText("Objekt 2"))
            compose.onNodeWithText("10000 Truppen bewegen").performClick()
            compose.runOnIdle {
                assertEquals(truppen.filter { it.besitzer == bernd }.map { it.id }, bewegt)
                auswahl = false
                belegung = belegung.copy(ecken = ecken.mapIndexed { i, e -> if (i == 0) e.copy(besitzer = bernd) else e })
            }
            liste.performScrollToNode(hasText("Objekt 0"))
            compose.onNodeWithText("Aufwerten").assertExists()
            compose.runOnIdle { belegung = KartenBelegung() }
            compose.onAllNodesWithText("Aufwerten").assertCountEquals(0)
            liste.performScrollToNode(hasText("Objekt 2"))
            compose.onAllNodesWithText("Truppen bewegen", substring = true).assertCountEquals(0)
            messung.protokolliere("karten_berechtigungen_40000_bestand_phase_spieler_wechsel")
        }
    }
}
