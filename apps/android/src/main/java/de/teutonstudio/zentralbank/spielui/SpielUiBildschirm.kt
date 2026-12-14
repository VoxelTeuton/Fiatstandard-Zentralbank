package de.teutonstudio.zentralbank.spielui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.spielbrett.KartenZielModus
import de.teutonstudio.zentralbank.spielbrett.mitOffshore
import de.teutonstudio.zentralbank.spielbrett.Spielbrett3D
import de.teutonstudio.zentralbank.spielbrett.bankBestaendeNachStandort
import de.teutonstudio.zentralbank.spielbrett.berechneSpielbrettGeometrie
import de.teutonstudio.zentralbank.spielbrett.rememberBetrachtungsTransformationsStatus
import de.teutonstudio.zentralbank.spielbrett.zuKartenOrt
import de.teutonstudio.zentralbank.spielbrett.Spielbrett3DModell
import kotlinx.coroutines.CancellationException

private data class VorbereitetesSpielbrett(val schluessel: Any, val modell: Spielbrett3DModell?, val fehler: String? = null)
private data class VorbereiteteKartenAktionen(val schluessel: Any, val index: SpielKartenAktionsIndex?, val fehler: String? = null)

/** Gemeinsame 3D-Partie: kennt ausschließlich [SpielUiSitzung], nie Transport oder Engine. */
@Composable
fun SpielUiBildschirm(
    ui: SpielUiZustand,
    beiAktion: (SpielInteraktion) -> Unit,
    modifier: Modifier = Modifier,
    interaktionSichtbar: (SpielInteraktion) -> Boolean = { true },
    globaleAktionenSichtbar: Boolean = false,
    wirtschaftsFreiraum: PaddingValues = PaddingValues(bottom = 56.dp),
    beiAnleihenregisterOeffnen: (() -> Unit)? = null,
    pflichtFokus: Pair<Int, KartenEcke>? = null,
) {
    val beobachtung = ui.beobachtung
    val karte = beobachtung?.karte
    if (beobachtung == null || karte == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(ui.meldung ?: "Spielstand wird geladen …")
            if (beobachtung?.ergebnis != null) WlanSpielabschluss(beobachtung)
        }
        return
    }
    // Nur die wenigen IDs auslesen, ohne große öffentliche Spielerhistorien
    // als remember-Schlüssel zu vergleichen.
    val spielerReihenfolge = beobachtung.spieler.map { it.id }
    // Gleiche DTO-Inhalte behalten ihre Quellenreferenz durch die Hintergrund-
    // Projektion. Neue Quellen werden hier ohne großen Inhaltsvergleich erkannt.
    val bankBestaende = remember(SpielUiReferenz(beobachtung.spieler), beobachtung.runde) {
        beobachtung.bankBestaendeNachStandort()
    }
    val modellSchluessel = remember(SpielUiReferenz(karte), spielerReihenfolge, bankBestaende) { Any() }
    val aktionsSchluessel = remember(SpielUiReferenz(ui.erlaubteAktionen), SpielUiReferenz(interaktionSichtbar)) { Any() }
    var vorbereitetesBrett by remember { mutableStateOf<VorbereitetesSpielbrett?>(null) }
    var vorbereiteteAktionen by remember { mutableStateOf<VorbereiteteKartenAktionen?>(null) }
    LaunchedEffect(modellSchluessel) {
        vorbereitetesBrett = try {
            VorbereitetesSpielbrett(modellSchluessel, bereiteSpielbrettModellVor(karte, spielerReihenfolge,
                vorbereitetesBrett?.modell, bankBestaende))
        } catch (abbruch: CancellationException) { throw abbruch }
        catch (fehler: Exception) { VorbereitetesSpielbrett(modellSchluessel, vorbereitetesBrett?.modell,
            fehler.message ?: "Das Spielbrett konnte nicht vorbereitet werden.") }
    }
    LaunchedEffect(aktionsSchluessel) {
        vorbereiteteAktionen = try {
            VorbereiteteKartenAktionen(aktionsSchluessel, bereiteKartenAktionenVor(ui.erlaubteAktionen, interaktionSichtbar))
        } catch (abbruch: CancellationException) { throw abbruch }
        catch (fehler: Exception) { VorbereiteteKartenAktionen(aktionsSchluessel, null,
            fehler.message ?: "Die Kartenaktionen konnten nicht vorbereitet werden.") }
    }
    val modellAktuell = vorbereitetesBrett?.let { it.schluessel === modellSchluessel && it.fehler == null } == true
    val aktionenAktuell = vorbereiteteAktionen?.let { it.schluessel === aktionsSchluessel && it.fehler == null } == true
    val bereit = modellAktuell && aktionenAktuell
    val aktionsIndex = vorbereiteteAktionen?.index?.takeIf { bereit }
    var auswahl by remember(karte.hexagon) { mutableStateOf<KartenOrt?>(null) }
    val kamera = rememberBetrachtungsTransformationsStatus()
    LaunchedEffect(pflichtFokus, karte.hexagon) {
        val ecke = pflichtFokus?.second ?: return@LaunchedEffect
        berechneSpielbrettGeometrie(karte.hexagon).punkt(ecke)?.let { punkt ->
            kamera.setzeFokus(punkt.x, punkt.z)
        }
    }
    LaunchedEffect(bereit, aktionsIndex) {
        // Eine entfernte Belegung darf nicht als lokale Geisterauswahl stehen bleiben.
        if (bereit && auswahl != null && aktionsIndex?.amOrt(auswahl).isNullOrEmpty()) {
            auswahl = null
        }
    }
    var wirtschaftOffen by remember { mutableStateOf(false) }
    val kontextAktionen = if (wirtschaftOffen) emptyList() else aktionsIndex?.amOrt(auswahl).orEmpty()
    val grundmodell = vorbereitetesBrett?.modell
    val sichtbareAuswahl = auswahl.takeIf { bereit }
    val baukostenVorschau = remember(sichtbareAuswahl, kontextAktionen, beobachtung.runde) {
        if (sichtbareAuswahl == null || beobachtung.runde == 0) emptyMap() else {
            val kosten = kontextAktionen.asSequence()
                .mapNotNull { it.aktion.zuBauteilTypOderNull()?.kosten }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(2)
                .singleOrNull()
            if (kosten == null) emptyMap() else mapOf(sichtbareAuswahl to kosten)
        }
    }
    val modell = rememberKartenAuswahlModell(KartenAuswahlQuelle(grundmodell, sichtbareAuswahl))
    val wirtschaft = beobachtung.wirtschaft
    val offshoreBrett = remember(modell, wirtschaft?.bohrinseln, wirtschaft?.handelswege) {
        modell?.mitOffshore(wirtschaft)
    }
    val wirtschaftsAktionen = remember(ui.erlaubteAktionen, bereit) {
        if (!bereit) emptyList() else ui.erlaubteAktionen.filter {
            it is SpielAktion.Offshore || it is SpielAktion.VerwaltungsstandortVersorgen ||
                it is SpielAktion.VerarbeitungAusfuehren
        }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val aktionsHoehe = maxHeight * 0.5f
        if (offshoreBrett != null) Spielbrett3D(
            modell = offshoreBrett,
            zeigeZentralbank = true,
            spielDarstellung = true,
            zeigeAnsichtsmodi = true,
            vorgemerkteBaukosten = baukostenVorschau,
            beiAnleihenregisterOeffnen = beiAnleihenregisterOeffnen,
            wirtschaft = wirtschaft,
            wirtschaftsSpieler = beobachtung.betrachtenderSpieler,
            wirtschaftsAktionen = wirtschaftsAktionen,
            beiWirtschaftsAktion = { beiAktion(SpielInteraktionsKatalog.zuordnen(it)) },
            beiWirtschaftAktiv = { wirtschaftOffen = it },
            bauwerkInfoFreiraum = wirtschaftsFreiraum,
            modifier = Modifier.fillMaxSize(),
            betrachtungsStatus = kamera,
            // Kamera/Info/Pinning bleiben immer aktiv; Spielaktionen folgen allein dem Katalog.
            eingabeAktiv = true,
            onDreieckBeruehrt = { treffer ->
                if (!bereit) return@Spielbrett3D
                val moeglicheOrte = listOfNotNull(
                    treffer.zuKartenOrt(KartenZielModus.FELD),
                    treffer.zuKartenOrt(KartenZielModus.ECKE),
                    treffer.zuKartenOrt(KartenZielModus.KANTE),
                )
                auswahl = aktionsIndex?.trefferauswahl(moeglicheOrte)
            },
        )
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val globaleAktionen = if (globaleAktionenSichtbar) aktionsIndex?.globaleAktionen.orEmpty() else emptyList()
            if (kontextAktionen.isNotEmpty() || globaleAktionen.isNotEmpty()) {
                KartenAktionsListe(kontextAktionen, globaleAktionen, beiAktion,
                    Modifier.heightIn(max = aktionsHoehe))
            }
            if (!bereit) Card(Modifier.fillMaxWidth()) {
                val fehler = vorbereitetesBrett?.takeIf { it.schluessel === modellSchluessel }?.fehler
                    ?: vorbereiteteAktionen?.takeIf { it.schluessel === aktionsSchluessel }?.fehler
                Text(fehler ?: "Spielbrett wird vorbereitet …", Modifier.padding(10.dp))
            }
            ui.meldung?.let { meldung -> Card(Modifier.fillMaxWidth()) { Text(meldung, Modifier.padding(10.dp)) } }
        }
        if (beobachtung.ergebnis != null) WlanSpielabschluss(beobachtung)
    }
}

@Composable
internal fun KartenAktionsListe(
    kontextAktionen: List<SpielInteraktion>,
    globaleAktionen: List<SpielInteraktion>,
    beiAktion: (SpielInteraktion) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier.fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxWidth().padding(8.dp)) {
            if (kontextAktionen.isNotEmpty()) {
                item(key = "kontext-titel") { Text("Aktionen am ausgewählten Kartenort") }
                itemsIndexed(kontextAktionen, key = { index, _ -> "kontext:$index" }) { _, interaktion ->
                    TextButton(onClick = { beiAktion(interaktion) }) { Text(interaktion.beschriftung) }
                }
            }
            if (globaleAktionen.isNotEmpty()) {
                item(key = "global-titel") { Text("Globale Aktionen") }
                itemsIndexed(globaleAktionen, key = { index, _ -> "global:$index" }) { _, interaktion ->
                    TextButton(onClick = { beiAktion(interaktion) }) { Text(interaktion.beschriftung) }
                }
            }
        }
    }
}
