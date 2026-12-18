package de.teutonstudio.zentralbank.netzwerk

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import de.teutonstudio.zentralbank.schnittstelle.theme.*
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerFarbe
import de.teutonstudio.zentralbank.schnittstelle.kategorien.Gastgeber
import de.teutonstudio.zentralbank.schnittstelle.kategorien.PartieEinrichtung
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielanlageEntwurf
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielanlageSeite
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkAbschnitt
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkRahmen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class WlanSpielErstellenActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        spielVollbild()
        WlanLobbyLaufzeit.initialisieren(applicationContext)
        setContent {
            CZBOracleRechnerTheme {
                val zustand by WlanLobbyLaufzeit.zustand.collectAsState()
                RegelwerkRahmen(RegelwerkAbschnitt.AUFBAU) {
                    WlanSpielErstellenBildschirm(zustand = zustand, beiZurueck = ::finish)
                }
            }
        }
    }
}

class WlanSpielBeitretenActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        spielVollbild()
        WlanLobbyLaufzeit.initialisieren(applicationContext)
        setContent {
            CZBOracleRechnerTheme {
                val zustand by WlanLobbyLaufzeit.zustand.collectAsState()
                RegelwerkRahmen(RegelwerkAbschnitt.GERAETE_UND_FORTSETZUNG) {
                    WlanSpielBeitretenBildschirm(zustand = zustand, beiZurueck = ::finish)
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) WlanLobbyLaufzeit.sucheBeenden()
        super.onDestroy()
    }
}

internal class WlanGruendungViewModel : ViewModel() {
    val host = Gastgeber()
    val entwurf = SpielanlageEntwurf(gastgeber = host)
    var fehler by mutableStateOf<String?>(null)
        private set

    fun berechtigung(erlaubt: Boolean) {
        if (entwurf.seite != SpielanlageSeite.WIRD_ANGELEGT) return
        if (!erlaubt) {
            fehler = "Für die WLAN-Lobby bitte den Zugriff auf Geräte in der Nähe erlauben und erneut versuchen."
            entwurf.abgeschlossen(false)
            return
        }
        fehler = null
        viewModelScope.launch {
            try {
                WlanLobbyLaufzeit.neueLobbyHosten(
                    konfiguration = entwurf.lobbyDaten(requireNotNull(entwurf.karte)),
                    spielerName = host.name.trim(),
                    passwort = host.passwort,
                    farbe = host.farbe.name,
                )
                val ergebnis = WlanLobbyLaufzeit.zustand.value
                fehler = ergebnis.fehler
                entwurf.abgeschlossen(ergebnis.host != null && ergebnis.lobby != null)
            } catch (abbruch: kotlinx.coroutines.CancellationException) {
                throw abbruch
            } catch (problem: Exception) {
                fehler = problem.message ?: "Lobby konnte nicht geöffnet werden."
                entwurf.abgeschlossen(false)
            }
        }
    }
}

@Composable
private fun WlanSpielErstellenBildschirm(
    zustand: WlanLobbyZustand,
    beiZurueck: () -> Unit,
    gruendung: WlanGruendungViewModel = viewModel(),
) {
    LaunchedEffect(zustand.sitzung?.sessionToken) {
        if (zustand.sitzung == null) return@LaunchedEffect
        while (isActive) {
            delay(AKTUALISIERUNGSINTERVALL_MS)
            WlanLobbyLaufzeit.aktualisieren()
        }
    }

    if (zustand.host != null && zustand.lobby != null) {
        LobbyBildschirm(zustand = zustand, istHost = true, beiZurueck = beiZurueck)
        return
    }

    val context = LocalContext.current
    val anfrage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), gruendung::berechtigung)
    PartieEinrichtung(gruendung.entwurf, beiZurueck, gruendung.fehler) {
        if (ContextCompat.checkSelfPermission(context, WLAN_BERECHTIGUNG) == PackageManager.PERMISSION_GRANTED) {
            gruendung.berechtigung(true)
        } else {
            anfrage.launch(WLAN_BERECHTIGUNG)
        }
    }
}

@Composable
private fun WlanSpielBeitretenBildschirm(
    zustand: WlanLobbyZustand,
    beiZurueck: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val berechtigung = lokaleNetzwerkBerechtigung()
    var name by remember { mutableStateOf("") }
    var passwort by remember { mutableStateOf("") }
    var farbe by remember { mutableStateOf(SpielerFarbe.ORANGE) }
    var manuellerHost by remember { mutableStateOf("") }
    var manuellerPort by remember { mutableStateOf("") }

    LaunchedEffect(zustand.sitzung?.sessionToken) {
        if (zustand.sitzung == null) return@LaunchedEffect
        while (isActive) {
            delay(AKTUALISIERUNGSINTERVALL_MS)
            WlanLobbyLaufzeit.aktualisieren()
        }
    }

    if (zustand.sitzung != null && zustand.lobby != null) {
        LobbyBildschirm(zustand = zustand, istHost = false, beiZurueck = beiZurueck)
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Kopf("Spiel beitreten", beiZurueck)
        FehlerUndMeldung(zustand)
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { Text("Eigenes Spielerprofil", style = MaterialTheme.typography.titleLarge) }
            item { Eingabe("Spielername", name) { name = it } }
            item {
                OutlinedTextField(
                    value = passwort,
                    onValueChange = { passwort = it },
                    label = { Text("Passwort") },
                    supportingText = { Text("Identifiziert deinen Spieler bei Wiederverbindung und späterer Fortsetzung.") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item { FarbAuswahl(farbe) { farbe = it } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        berechtigung { WlanLobbyLaufzeit.sucheStarten() }
                    }) { Text(if (zustand.sucheAktiv) "Erneut suchen" else "WLAN-Spiele suchen") }
                    if (zustand.sucheAktiv) {
                        OutlinedButton(onClick = WlanLobbyLaufzeit::sucheBeenden) { Text("Suche stoppen") }
                    }
                }
            }

            item {
                BluetoothAuswahl { host ->
                    scope.launch { WlanLobbyLaufzeit.manuellBeitreten(host, 1, name, passwort, farbe.name) }
                }
            }
            item { Text("Manuell beitreten", style = MaterialTheme.typography.titleMedium) }
            item {
                OutlinedTextField(
                    value = manuellerHost,
                    onValueChange = { manuellerHost = it },
                    label = { Text("Host-IP, z. B. 192.168.1.43") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
            item {
                OutlinedTextField(
                    value = manuellerPort,
                    onValueChange = { manuellerPort = it.filter(Char::isDigit) },
                    label = { Text("Port") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
            val manuellerPortGueltig = manuellerPort.toIntOrNull()?.let { it in 1..65535 } == true
            item {
                Button(
                    onClick = {
                        berechtigung {
                            scope.launch {
                                WlanLobbyLaufzeit.manuellBeitreten(
                                    host = manuellerHost,
                                    port = requireNotNull(manuellerPort.toIntOrNull()),
                                    spielerName = name,
                                    passwort = passwort,
                                    farbe = farbe.name,
                                )
                            }
                        }
                    },
                    enabled = name.isNotBlank() && passwort.isNotBlank() &&
                        manuellerHost.isNotBlank() && manuellerPortGueltig,
                ) { Text("Mit IP und Port beitreten") }
            }

            if (zustand.gefundeneLobbys.isEmpty() && zustand.gefundeneSpiele.isEmpty()) {
                item { Text("Keine offene Lobby und kein fortgesetztes WLAN-Spiel gefunden.") }
            }

            if (zustand.gefundeneLobbys.isNotEmpty()) {
                item { Text("Neue Spiele", style = MaterialTheme.typography.titleLarge) }
            }
            items(zustand.gefundeneLobbys) { lobby ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(lobby.name, style = MaterialTheme.typography.titleMedium)
                            Text("Offene Lobby · ${lobby.host}:${lobby.port}")
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    WlanLobbyLaufzeit.beitreten(lobby, name, passwort, farbe.name)
                                }
                            },
                            enabled = name.isNotBlank() && passwort.isNotBlank(),
                        ) { Text("Beitreten") }
                    }
                }
            }

            if (zustand.gefundeneSpiele.isNotEmpty()) {
                item { Text("Fortgesetzte Spiele", style = MaterialTheme.typography.titleLarge) }
            }
            items(zustand.gefundeneSpiele) { spiel ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(spiel.name, style = MaterialTheme.typography.titleMedium)
                            Text("Spiel ${spiel.spielId} · ${spiel.host}:${spiel.port}")
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    WlanLobbyLaufzeit.laufendemSpielBeitreten(spiel, name, passwort)
                                    if (WlanMehrspielerLaufzeit.zustand.value.sitzung != null) {
                                        context.startActivity(Intent(context, WlanMehrspielerActivity::class.java))
                                    }
                                }
                            },
                            enabled = name.isNotBlank(),
                        ) { Text("Fortsetzen") }
                    }
                }
            }
        }
    }
}

@Composable
private fun LobbyBildschirm(
    zustand: WlanLobbyZustand,
    istHost: Boolean,
    beiZurueck: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lobby = requireNotNull(zustand.lobby)
    val eigenerSpieler = lobby.spieler.firstOrNull { it.id == zustand.sitzung?.spielerId }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Kopf(lobby.konfiguration.name, beiZurueck)
        FehlerUndMeldung(zustand)
        Text(
            "${lobby.spieler.size}/${lobby.konfiguration.maximaleSpieler} Spieler · ${lobby.konfiguration.karte.name}",
            style = MaterialTheme.typography.titleMedium,
        )
        val frei = (lobby.konfiguration.maximaleSpieler - lobby.spieler.size).coerceAtLeast(0)
        val ausstehend = lobby.spieler.filterNot { it.bereit }
        Text("$frei frei · ${lobby.spieler.size - ausstehend.size} bereit · Leitzins ${basispunkteText(lobby.konfiguration.leitzinsBasispunkte)}")
        if (lobby.spielId == null) {
            val fehlen = MehrspielerLobbyDienst.MINDEST_SPIELER - lobby.spieler.size
            Text(when {
                fehlen > 0 -> "Noch benötigte Spieler · $fehlen"
                ausstehend.isNotEmpty() -> "Wartet auf ${ausstehend.joinToString { it.name }}"
                istHost -> "Alle sind bereit. Du kannst starten."
                else -> "Alle sind bereit. Der Host startet die Partie."
            }, style = MaterialTheme.typography.labelLarge)
        }
        if (zustand.host != null) {
            BluetoothAuswahl()
            Text("Host: ${zustand.host.adresse}:${zustand.host.port}", style = MaterialTheme.typography.bodySmall)
        }

        LazyColumn(
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(lobby.spieler) { spieler ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(spieler.name)
                            Text(if (spieler.id == eigenerSpieler?.id) "${spieler.farbe} · Dein Platz" else spieler.farbe)
                        }
                        Text(if (spieler.bereit) "Bereit" else "Nicht bereit")
                    }
                }
            }
        }

        if (lobby.spielId == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { scope.launch { WlanLobbyLaufzeit.bereitSetzen(eigenerSpieler?.bereit != true) } },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (eigenerSpieler?.bereit == true) "Nicht bereit" else "Bereit")
                }
                if (istHost) {
                    Button(
                        onClick = { scope.launch { WlanLobbyLaufzeit.spielStarten() } },
                        enabled = lobby.spieler.size >= MehrspielerLobbyDienst.MINDEST_SPIELER &&
                            lobby.spieler.all { it.bereit },
                        modifier = Modifier.weight(1f),
                    ) { Text("Spiel starten") }
                }
            }
        } else {
            Text("Spiel ${lobby.spielId} wurde gestartet.", style = MaterialTheme.typography.titleLarge)
            Button(
                onClick = {
                    context.startActivity(Intent(context, WlanMehrspielerActivity::class.java))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Zur WLAN-Spielansicht") }
        }
    }
}

@Composable
private fun Kopf(titel: String, beiZurueck: () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(bottom = 12.dp), color = blattFarben.kopf,
        contentColor = Elfenbein, shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MarkSiegel(klein = true)
            Text(titel, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            SpielTaste("Zurück", Zeichen.Zurueck, beiKlick = beiZurueck)
        }
    }
}

@Composable
private fun FehlerUndMeldung(zustand: WlanLobbyZustand) {
    zustand.fehler?.let { fehler ->
        Card(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Column(Modifier.padding(10.dp)) {
                Text(fehler, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = WlanLobbyLaufzeit::fehlerVerwerfen) { Text("Schließen") }
            }
        }
    }
    zustand.meldung?.let { Text(it, modifier = Modifier.padding(bottom = 8.dp)) }
}

@Composable
private fun Eingabe(label: String, wert: String, beiAenderung: (String) -> Unit) {
    OutlinedTextField(
        value = wert,
        onValueChange = beiAenderung,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun FarbAuswahl(auswahl: SpielerFarbe, beiAuswahl: (SpielerFarbe) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Spielerfarbe")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(SpielerFarbe.entries) { farbe ->
                if (farbe == auswahl) {
                    Button(onClick = { beiAuswahl(farbe) }) { Text(farbe.name) }
                } else {
                    OutlinedButton(onClick = { beiAuswahl(farbe) }) { Text(farbe.name) }
                }
            }
        }
    }
}

@Composable
private fun lokaleNetzwerkBerechtigung(): ((() -> Unit) -> Unit) {
    val context = LocalContext.current
    var ausstehend by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { erlaubt ->
        val aktion = ausstehend
        ausstehend = null
        if (erlaubt) aktion?.invoke()
    }
    return { aktion ->
        val erlaubt = ContextCompat.checkSelfPermission(context, WLAN_BERECHTIGUNG) == PackageManager.PERMISSION_GRANTED
        if (erlaubt) aktion() else {
            ausstehend = aktion
            launcher.launch(WLAN_BERECHTIGUNG)
        }
    }
}

private fun basispunkteText(wert: Int): String =
    "${wert / 100},${kotlin.math.abs(wert % 100).toString().padStart(2, '0')} %"

private const val WLAN_BERECHTIGUNG = "android.permission.NEARBY_WIFI_DEVICES"
private const val AKTUALISIERUNGSINTERVALL_MS = 1_500L

@Composable
private fun BluetoothAuswahl(beitreten: ((String) -> Unit)? = null) {
    val context = LocalContext.current
    var geraete by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    var fehler by remember { mutableStateOf<String?>(null) }
    var aktiv by remember { mutableStateOf(false) }
    val erlaubnis = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { erlaubt ->
        fehler = runCatching {
            require(erlaubt) { "Für Bluetooth ist die Freigabe für Geräte in der Nähe erforderlich." }
            if (beitreten == null) {
                WlanLobbyLaufzeit.bluetoothFreigabe(true)
                aktiv = true
            } else {
                geraete = BluetoothSpiel.geraete(context)
                require(geraete.isNotEmpty()) { "Bitte die Tablets zuerst in Android koppeln." }
            }
        }.exceptionOrNull()?.message
    }
    Column {
        OutlinedButton(onClick = {
            if (aktiv) {
                WlanLobbyLaufzeit.bluetoothFreigabe(false)
                aktiv = false
            } else erlaubnis.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
        }) { Text(when {
            aktiv -> "Bluetooth-Freigabe beenden"
            beitreten == null -> "Lobby auch über Bluetooth öffnen"
            else -> "Über Bluetooth beitreten"
        }) }
        fehler?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        geraete.forEach { (name, host) ->
            OutlinedButton(onClick = { beitreten?.invoke(host) }) { Text(name) }
        }
    }
}
