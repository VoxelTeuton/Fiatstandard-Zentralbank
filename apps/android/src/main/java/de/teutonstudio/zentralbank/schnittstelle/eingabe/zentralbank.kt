package de.teutonstudio.zentralbank.schnittstelle.eingabe

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import de.teutonstudio.zentralbank.schnittstelle.ModiPad10
import de.teutonstudio.zentralbank.schnittstelle.ModiPad5
import de.teutonstudio.zentralbank.schnittstelle.TextCard

private val zentralbankFelder = listOf(
    "Leitzinssatz",
    "Inflationsziel",
    "normale Abweichung",
    "gravierende Abweichung",
)

@Composable
internal fun definiereLeitzinsatzZiele(inhalt: List<MutableFloatState>) {
    Column(ModiPad5, horizontalAlignment = Alignment.CenterHorizontally) {
        TextCard(text = "Zentralbank", fontSize = 40.sp) {}
        Card(modifier = ModiPad5) {
            LazyColumn(horizontalAlignment = Alignment.Start, modifier = ModiPad10) {
                itemsIndexed(zentralbankFelder) { index, bezeichnung ->
                    ZinsEingabe(bezeichnung, inhalt[index])
                }
            }
        }
    }
}

@Preview
@Composable
private fun ZentralbankZielePreview() {
    val inhalt = remember { listOf(15f, 2f, .5f, 2f).map(::mutableFloatStateOf) }
    definiereLeitzinsatzZiele(inhalt)
}
