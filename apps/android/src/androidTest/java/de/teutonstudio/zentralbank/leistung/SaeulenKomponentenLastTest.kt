package de.teutonstudio.zentralbank.leistung

import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.data.MutableExtraStore
import de.teutonstudio.zentralbank.schnittstelle.DiagrammLegendenEintrag
import de.teutonstudio.zentralbank.schnittstelle.rememberSaeulenMitGepunkteterAktuellerRunde
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.Collections
import java.util.IdentityHashMap

class SaeulenKomponentenLastTest {
    @get:Rule val compose = createComposeRule()
    private fun identitaeten(werte: List<LineComponent>) = Collections.newSetFromMap(IdentityHashMap<LineComponent, Boolean>()).apply { addAll(werte) }.size
    @Test fun zwanzigtausendBalkenTeilenVierzehnEchteAndroidKomponenten() {
        val eintraege = List(20000) { index -> DiagrammLegendenEintrag("A$index", "Spieler ${index % 7}", Color(0xFF000000 + (index % 7) * 0x00112233)) }
        var provider: ColumnCartesianLayer.ColumnProvider? = null
        compose.setContent {
            val daten = rememberSaeulenMitGepunkteterAktuellerRunde(eintraege, 50)
            SideEffect { provider = daten }
            Text("Säulenstile bereit")
        }
        compose.runOnIdle {
            val daten = requireNotNull(provider)
            val punkte = ColumnCartesianLayerModel.build { series(x = listOf(0, 100), y = listOf(1, 2)) }.series.single()
            val extra = MutableExtraStore()
            val normal = eintraege.indices.map { daten.getWidestSeriesColumn(it, extra) }
            val gepunktet = eintraege.indices.map { daten.getColumn(punkte.last(), it, extra) }
            assertEquals(7, identitaeten(normal))
            assertEquals(7, identitaeten(gepunktet))
            normal.forEachIndexed { index, stil ->
                assertSame(normal[index % 7], stil)
                assertSame(gepunktet[index % 7], gepunktet[index])
                assertSame(stil, daten.getColumn(punkte.first(), index, extra))
                assertNotSame(stil, gepunktet[index])
                assertEquals(eintraege[index].farbe, stil.fill.color)
                assertEquals(eintraege[index].farbe, gepunktet[index].fill.color)
            }
        }
    }
}
