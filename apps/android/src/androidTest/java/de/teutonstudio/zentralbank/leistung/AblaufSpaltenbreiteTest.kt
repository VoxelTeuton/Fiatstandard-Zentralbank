package de.teutonstudio.zentralbank.leistung

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.teutonstudio.zentralbank.schnittstelle.rememberAblaufSpaltenbreite
import de.teutonstudio.zentralbank.schnittstelle.theme.CZBOracleRechnerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class AblaufSpaltenbreiteTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun gebuendelteMessungDecktAlleEinzeltexteBeiVerschiedenenSchriftenAb() {
        val textlisten = listOf((0..2001).map(Int::toString), listOf(
            "Emittent an Halter", "Spieler 0 an Geschäftsbank", "5000 ℳ", "-99999999 ℳ",
            "العربية", "玩家", "WMWMWMWM", "iiiiiiii", "1 Zahlungen", "eingeklappt",
        ))
        val breiten = mutableMapOf<Int, Pair<Float, Float>>()
        compose.setContent {
            CZBOracleRechnerTheme(darkTheme = false) {
                listOf(null, FontFamily.Monospace, FontFamily.Serif).forEachIndexed { index, familie ->
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
                        ProvideTextStyle(LocalTextStyle.current.copy(fontFamily = familie, letterSpacing = 0.7.sp)) {
                            textlisten.forEachIndexed { listenIndex, texte ->
                                val stil = LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                val density = LocalDensity.current
                                val measurer = rememberTextMeasurer()
                                val einzeln = remember(texte, stil, density) {
                                    texte.maxOf { measurer.measure(AnnotatedString(it), style = stil, maxLines = 1).size.width }
                                }
                                val breite = rememberAblaufSpaltenbreite(texte, 12.sp, 8.dp, FontWeight.SemiBold)
                                val leer = rememberAblaufSpaltenbreite(emptyList(), 12.sp, 8.dp)
                                SideEffect {
                                    breiten[index * 2 + listenIndex] = with(density) { breite.toPx() } to (einzeln + with(density) { 8.dp.toPx() })
                                    assertEquals(8.dp, leer)
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.runOnIdle {
            assertEquals(6, breiten.size)
            breiten.forEach { (schrift, werte) ->
                assertTrue("Schrift $schrift: gebündelt ${werte.first}, einzeln ${werte.second}", abs(werte.first - werte.second) <= 1f)
            }
        }
    }
}
