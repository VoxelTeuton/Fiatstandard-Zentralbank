package de.teutonstudio.zentralbank.schnittstelle.kategorien

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.R
import de.teutonstudio.zentralbank.netzwerk.WlanSpielBeitretenActivity
import de.teutonstudio.zentralbank.netzwerk.WlanSpielErstellenActivity
import de.teutonstudio.zentralbank.schnittstelle.eingabe.ImageCard
import de.teutonstudio.zentralbank.schnittstelle.eingabe.Titel

@Composable
fun Hauptmenü(
    beiNeu: () -> Unit,
    beiLade: () -> Unit,
    beiLebensraeume: () -> Unit,
    beiSpielstaende: () -> Unit,
    beiJetztSpielen: () -> Unit,
    schnellstartLaeuft: Boolean = false,
) {
    val context = LocalContext.current
    Titel {
        Column(
            modifier = Modifier.fillMaxWidth(0.78f).widthIn(max = 760.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = beiJetztSpielen,
                enabled = !schnellstartLaeuft,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (schnellstartLaeuft) "Spiel wird vorbereitet …" else "Jetzt spielen")
            }
            Text("Direkt loslegen: Karte, Mitspieler und Startausstattung werden automatisch gewählt.")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ImageCard(
                    bild_index = R.drawable.newgameicon,
                    modifier = Modifier.weight(1f),
                    bild_label = "Neues Spiel (Lokal)",
                    enabled = !schnellstartLaeuft,
                    beiKlick = beiNeu,
                )
                ImageCard(
                    bild_index = R.drawable.newgameicon,
                    modifier = Modifier.weight(1f),
                    bild_label = "Neues Spiel (WLAN)",
                    enabled = !schnellstartLaeuft,
                    beiKlick = {
                        context.startActivity(Intent(context, WlanSpielErstellenActivity::class.java))
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ImageCard(
                    bild_index = R.drawable.newgameicon,
                    modifier = Modifier.weight(1f),
                    bild_label = "Neues Spiel (Online)",
                    enabled = false,
                    beiKlick = {},
                )
                ImageCard(
                    bild_index = R.drawable.loadgameicon,
                    modifier = Modifier.weight(1f),
                    bild_label = "Spiel beitreten",
                    enabled = !schnellstartLaeuft,
                    beiKlick = {
                        context.startActivity(Intent(context, WlanSpielBeitretenActivity::class.java))
                    },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ImageCard(
                    bild_index = R.drawable.loadgameicon,
                    modifier = Modifier.weight(1f),
                    bild_label = "Spiel laden",
                    enabled = !schnellstartLaeuft,
                    beiKlick = beiLade,
                )
                ImageCard(
                    bild_index = R.drawable.lebensraeume,
                    modifier = Modifier.weight(1f),
                    bild_label = "Lebensräume verwalten",
                    enabled = !schnellstartLaeuft,
                    beiKlick = beiLebensraeume,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ImageCard(
                    bild_index = R.drawable.loadgameicon,
                    modifier = Modifier.weight(1f),
                    bild_label = "Spielstände verwalten",
                    enabled = !schnellstartLaeuft,
                    beiKlick = beiSpielstaende,
                )
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Preview
@Composable
private fun HauptmenüPreview() {
    Column {
        Hauptmenü({}, {}, {}, {}, {})
    }
}
