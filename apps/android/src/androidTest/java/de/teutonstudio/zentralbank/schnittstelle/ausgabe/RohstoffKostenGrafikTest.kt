package de.teutonstudio.zentralbank.schnittstelle.ausgabe

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import java.io.File
import org.junit.Rule
import org.junit.Test

class RohstoffKostenGrafikTest {
    @get:Rule val compose = createComposeRule()
    private val kosten = mapOf(Rohstoff.BRETTER to 3, Rohstoff.ZIEGEL to 2)

    @Test
    fun fuenfModelleBrechenBeiSchmalerBreiteInZweiReihenUm() {
        compose.setContent {
            RohstoffKostenGrafik(kosten, Modifier.width(90.dp).testTag("kosten"))
        }
        compose.onNodeWithTag("kosten").assertHeightIsEqualTo(58.dp)
        compose.onNodeWithContentDescription("Rohstoffkosten: 2 × Ziegel, 3 × Bretter").assertExists()
    }

    @Test
    fun leereKostenZeigenKeineGrafik() {
        compose.setContent { RohstoffKostenGrafik(emptyMap(), Modifier.testTag("kosten")) }
        compose.onNodeWithTag("kosten").assertDoesNotExist()
    }

    @Test
    fun kostenCardsBeiGrosserSchriftAufHellemUndDunklemGrund() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
                Row(Modifier.testTag("vorschau")) {
                    listOf(false, true).forEach { dunkel ->
                        MaterialTheme(colorScheme = if (dunkel) darkColorScheme() else lightColorScheme()) {
                            Surface(modifier = Modifier.width(160.dp)) {
                                Column(
                                    Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text("Baukosten")
                                    Text("3 Bretter, 2 Ziegel")
                                    RohstoffKostenGrafik(kosten)
                                    Text("Alle Rohstoffe")
                                    RohstoffKostenGrafik(Rohstoff.entries.associateWith { 1 })
                                    Text("Große Menge")
                                    RohstoffKostenGrafik(mapOf(Rohstoff.BRETTER to 19))
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("vorschau").captureToImage().asAndroidBitmap().let { bitmap ->
            val directory = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)!!
            File(directory, "rohstoff-kosten-qa.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
}
