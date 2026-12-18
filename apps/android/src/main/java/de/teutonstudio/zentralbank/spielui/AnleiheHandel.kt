package de.teutonstudio.zentralbank.spielui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import de.teutonstudio.zentralbank.anwendung.botRueckkaufZeichen
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.beobachtung.*
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.schnittstelle.theme.blattFarben

internal val AnleiheBeobachtung.rundenzins get() = zinsbetrag ?: AnleihenAuswertung.zinszahlung(nennwert, zinsBasispunkte)

@Composable
internal fun AnleiheHandel(
    sicht: SpielBeobachtung, stand: SpielZustand?, rahmen: Bankrahmen, papier: AnleiheBeobachtung,
    aktionen: List<SpielAktion>, angebot: AngebotBeobachtung.AnleihenHandel? = null,
    ziel: String? = null, buchen: (AnleiheAuftrag) -> Unit,
) {
    val ich = rahmen.spieler
    val verkaeufer = (papier.glaeubiger as? KontoId.Spieler)?.let { v -> sicht.spieler.single { it.id == v.id } }
    val verkauf = verkaeufer?.id == ich.id
    val wlan = stand == null
    val bot = stand?.spieler?.find { it.id == verkaeufer?.id && it.steuerung == SpielerSteuerung.BOT }
    val emittent = sicht.spieler.single { it.id == papier.emittent }
    val kandidaten = remember(SpielUiReferenz(sicht), papier.id, aktionen) {
        sicht.gegner.filter { p -> !p.ausgeschieden && if (stand != null)
            stand.spieler.any { it.id == p.id && it.steuerung == SpielerSteuerung.MENSCH }
        else aktionen.any { it is SpielAktion.AnleihenangebotErstellen &&
            it.anleihe == papier.id && it.empfaenger == p.id } }
    }
    var partner by rememberSaveable { mutableStateOf(ziel ?: if (wlan) kandidaten.firstOrNull()?.id?.wert else null) }
    val kaeufer = if (!verkauf) ich else kandidaten.find { it.id.wert == partner }
    val bank = kaeufer == null
    val fest = angebot != null || verkaeufer == null
    var eingabe by rememberSaveable { mutableStateOf(papier.nennwert.alsEingabe()) }
    val preis = angebot?.preis ?: if (fest) papier.nennwert else eingabe.alsMark()?.takeIf { it > Geld.NULL }
    val deckung = when {
        !verkauf -> rahmen.verfuegbar(papier)
        wlan -> null
        kaeufer == null -> sicht.markt.bankkonto
        else -> stand?.frei(kaeufer.id)?.geld
    }
    val verkaufsziel = kaeufer?.let { KontoId.Spieler(it.id) } ?: KontoId.Bank
    val blatt = AnleiheBlatt(emittent.name, papier.nennwert, papier.rundenzins, papier.laufzeitRunden,
        papier.id.wert, papier.faelligkeitsRunde, zinssatz = papier.zinsBasispunkte)
    val dauer = AnleihenAuswertung.laufzeitBeiAbloesung(sicht.bankangebote.orEmpty().filter {
        it.spieler == papier.emittent
    }, null)
    val sperre = when {
        sicht.runde >= papier.faelligkeitsRunde -> "Die Tilgung ist bereits fällig."
        preis == null -> "Bitte einen positiven Preis in Mark eingeben."
        angebot != null && !angebot.annahmeMoeglich(papier, ich.id, aktionen) ->
            "Dieses Angebot kann nicht mehr angenommen werden."
        bank && (wlan || partner != null) -> "Kein verfügbarer Käufer."
        bank && stand?.mk3 == true && (papier.zinsBasispunkte <= rahmen.leitzins ||
            papier.nennwert * 10 >= emittent.marktwert) ->
            "Die Bank verlangt einen Zins über dem Leitzins und einen Nennwert unter 10 % des Marktwerts des Emittenten."
        bank && sicht.bankangebote != null && papier.laufzeitRunden > dauer ->
            "Kein freier Bankplatz für ${papier.laufzeitRunden} Runden Laufzeit."
        deckung != null && preis > deckung -> "Für den Kauf fehlen ${(preis - deckung).zuMarkString()}."
        else -> null
    }
    fun auftrag(betrag: Geld, von: String, an: String): AnleiheAuftrag = when {
        angebot != null -> AnleiheAuftrag.Aktion(SpielAktion.AnleihenangebotAnnehmen(ich.id, angebot.id, an))
        verkauf && wlan -> AnleiheAuftrag.Aktion(SpielAktion.AnleihenangebotErstellen(ich.id,
            requireNotNull(kaeufer).id, papier.id, betrag, von))
        verkauf -> AnleiheAuftrag.Verkauf(SpielEreignis.AnleiheVerkauft(papier.id, ich.id, verkaufsziel,
            betrag, bank, AnleiheUnterschriften(von, an)))
        else -> AnleiheAuftrag.Aktion(SpielAktion.AnleiheFreiwilligZurueckkaufen(ich.id, papier.id,
            betrag, AnleiheUnterschriften(von, an)))
    }
    var signieren by rememberSaveable(preis, partner, angebot?.id, papier.glaeubiger) { mutableStateOf(false) }
    var zusage by rememberSaveable(preis) { mutableStateOf<String?>(null) }
    if (signieren && preis != null && sperre == null) {
        AnleiheUnterzeichnen(blatt, verkaeufer?.name, kaeufer?.name, preis, false, { signieren = false },
            nurAngebot = verkauf && wlan, angebotenMit = angebot?.verkaeuferZeichen ?: zusage.orEmpty(),
            eingebettet = true) { _, v, k -> buchen(auftrag(preis, v, k)) }
        return
    }
    if (verkauf) {
        Text("Käufer", style = MaterialTheme.typography.titleMedium)
        KaeuferWahl(kandidaten, !wlan, kaeufer?.id) { partner = it?.wert }
        if (bank && !wlan) {
            Kennzahl("Zins über", Basispunkte(rahmen.leitzins).zuProzentString())
            Kennzahl("Nennwert unter 10 % von", emittent.marktwert.zuMarkString())
            if (sicht.bankangebote != null) Kennzahl("Verfügbare Laufzeit", "$dauer Runden")
        }
    }
    if (fest) Kennzahl("Kaufpreis", requireNotNull(preis).zuMarkString())
    else AnleiheFeld(if (verkauf) "Verkaufspreis (ℳ)" else "Rückkaufpreis (ℳ)", eingabe, "handelspreis") { eingabe = it }
    if (deckung != null) Kennzahl("Frei beim Käufer", deckung.zuMarkString())
    if (preis != null) Kennzahl("Danach frei verfügbar",
        (if (verkauf) rahmen.frei + preis else rahmen.verfuegbar(papier) - preis).zuMarkString())
    if (kaeufer == emittent) {
        Kennzahl("Entfallende Zinsen", papier.offeneZinsen.zuMarkString())
        Text("Beim Rückkauf entfallen alle offenen Zinsen, auch der noch unbezahlte Rundenzins.")
    }
    if (zusage == "") Text("Der Bot lehnt diesen Preis ab.", color = blattFarben.warnung)
    key(preis, partner, SpielUiReferenz(stand ?: sicht)) {
        Prueftaste(if (bot == null) "Zum Handelsvertrag" else "Bot anfragen", sperre, {
            if (stand == null || preis == null) null else {
                val probe = auftrag(preis, if (verkaeufer == null) AnleiheUnterschriften.BANK else "Vorschau",
                    if (bank) AnleiheUnterschriften.BANK else "Vorschau")
                when (probe) {
                    is AnleiheAuftrag.Verkauf -> SpielRegelwerk.wendeAn(stand, probe.wert).exceptionOrNull()?.message
                    is AnleiheAuftrag.Aktion -> AnleihenAuswertung.pruefeEntwurf(stand, probe.wert).exceptionOrNull()?.message
                }
            }
        }) {
            if (bot != null) zusage = stand.botRueckkaufZeichen(papier.id, requireNotNull(preis)).orEmpty()
            signieren = zusage != ""
        }
    }
}
