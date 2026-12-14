package de.teutonstudio.zentralbank

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import de.teutonstudio.zentralbank.spielui.collectAsReferenzState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.teutonstudio.zentralbank.fachlogik.modell.belegeFuer
import de.teutonstudio.zentralbank.datenbank.GameViewModel
import de.teutonstudio.zentralbank.datenbank.RohstoffHandel
import de.teutonstudio.zentralbank.spielui.VertragsPruefung
import de.teutonstudio.zentralbank.datenbank.Ausland
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel
import de.teutonstudio.zentralbank.datenbank.toZahlungsmittel
import de.teutonstudio.zentralbank.daten.zuordnung.zuBauteilTyp
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeSpieler
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkAbschnitt
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkRahmen
import de.teutonstudio.zentralbank.schnittstelle.eingabe.ProzugDialog
import de.teutonstudio.zentralbank.schnittstelle.eingabe.ProzugInhalt
import de.teutonstudio.zentralbank.schnittstelle.eingabe.SpielerPasswortDialog
import de.teutonstudio.zentralbank.schnittstelle.domain.zuProzugAnzeigeZustand
import de.teutonstudio.zentralbank.schnittstelle.eingabe.Titel
import de.teutonstudio.zentralbank.schnittstelle.eingabe.AnleiheDialog
import de.teutonstudio.zentralbank.schnittstelle.eingabe.HandelDialog
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AnleihenRegister
import de.teutonstudio.zentralbank.schnittstelle.kategorien.bauSaldoZurRunde
import de.teutonstudio.zentralbank.schnittstelle.kategorien.Hauptmenü
import de.teutonstudio.zentralbank.schnittstelle.kategorien.LebensraeumeVerwalten
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielErstellen
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielanlageViewModel
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielLaden
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielstaendeVerwalten
import de.teutonstudio.zentralbank.schnittstelle.kategorien.Spielmenü
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielmenueBereich
import de.teutonstudio.zentralbank.schnittstelle.kategorien.SpielmenueDialog
import de.teutonstudio.zentralbank.schnittstelle.kategorien.KiDebugOberflaeche
import de.teutonstudio.zentralbank.schnittstelle.kategorien.zeigeAussenhandel
import de.teutonstudio.zentralbank.schnittstelle.kategorien.zeigeMarktplatz
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsMenueZustand
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsMenue
import de.teutonstudio.zentralbank.spielbrett.KartenSpielBildschirm
import de.teutonstudio.zentralbank.spielbrett.RundenwechselNachtAnzeige
import de.teutonstudio.zentralbank.spielbrett.rememberNachtFortschritt
import de.teutonstudio.zentralbank.spielbrett.spielzugZeitfenster
import de.teutonstudio.zentralbank.spielui.EventDatenseite
import de.teutonstudio.zentralbank.spielui.BotSpielLeiste
import de.teutonstudio.zentralbank.spielui.SpielEvent
import de.teutonstudio.zentralbank.spielui.SpielEventArbeitsbereich
import de.teutonstudio.zentralbank.spielui.SpielEventHost
import de.teutonstudio.zentralbank.spielui.SpielEventInhalt
import de.teutonstudio.zentralbank.spielui.SpielEventReducer

private fun Screen.navigiere(navController: NavHostController): () -> Unit = { navController.navigate(route = this.route) }

private data class HandelsVorauswahl(
    val rohstoff: Rohstoffe,
    val gesamtpreis: Zahlungsmittel,
    val menge: Int = 1,
)

private data class PasswortAnfrage(
    val spielerNamen: List<String>,
    val aktion: () -> Unit,
)

@Composable
private fun MitAktuellemSpiel(
    viewModel: GameViewModel,
    navController: NavHostController,
    inhalt: @Composable (Spiel) -> Unit,
) {
    val spiel = viewModel.aktuellesSpielOderNull
    if (spiel == null) {
        LaunchedEffect(navController) {
            navController.navigate(Screen.StartScreen.route) {
                popUpTo(Screen.StartScreen.route) { inclusive = false }
                launchSingleTop = true
            }
        }
    } else {
        inhalt(spiel)
    }
}

sealed class Screen(val route: String) {
    object StartScreen: Screen(route = "main_screen")
    object NewGame: Screen(route = "new_game")
    object LoadGame: Screen(route = "load_game")
    object Lebensraeume: Screen(route = "lebensraeume")
    object Vorlagen: Screen(route = "vorlagen")
    object Spielstaende: Screen(route = "spielstaende")
    object Game: Screen(route = "game")
    object GameMap: Screen(route = "game_map")
    object PlayerSaldo: Screen(route = "player_saldo")
    object DebtSaldo: Screen(route = "debt_saldo")
    object MarketSaldo: Screen(route = "market_saldo")
    object ForeignSaldo: Screen(route = "foreign_saldo")
    object PriceIndex: Screen(route = "price_index")
    object NewTrade: Screen(route = "new_trade")
    object NewCredit: Screen(route = "new_credit")
    object NewBuild: Screen(route = "new_build")
}

@Composable
fun Navigation(viewModel: GameViewModel) {
    val navController = rememberNavController()
    val aktuelleRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val regelwerkAbschnitt = when (aktuelleRoute) {
        Screen.NewGame.route, Screen.GameMap.route, Screen.NewBuild.route -> RegelwerkAbschnitt.AUFBAU
        Screen.NewTrade.route -> RegelwerkAbschnitt.HANDEL
        Screen.NewCredit.route, Screen.DebtSaldo.route -> RegelwerkAbschnitt.ANLEIHEN
        Screen.MarketSaldo.route, Screen.PriceIndex.route -> RegelwerkAbschnitt.PREISE_UND_LEITZINS
        Screen.ForeignSaldo.route -> RegelwerkAbschnitt.AUSSENHANDEL
        Screen.PlayerSaldo.route -> RegelwerkAbschnitt.GELDORDNUNG
        Screen.Game.route -> RegelwerkAbschnitt.SPIELZUG
        Screen.LoadGame.route, Screen.Spielstaende.route -> RegelwerkAbschnitt.GERAETE_UND_FORTSETZUNG
        else -> RegelwerkAbschnitt.INHALTSVERZEICHNIS
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val rundenwechselZustand by viewModel.rundenwechselAnzeige.collectAsReferenzState()
    val nachtFortschritt = rememberNachtFortschritt(rundenwechselZustand?.rundenzähler) {
        viewModel.rundenwechselAngezeigt()
    }
    val aktionsMenueZustand by viewModel.aktionsMenueZustand.collectAsReferenzState()
    val aktionsMenueNavigation by viewModel.aktionsMenueNavigation.collectAsReferenzState()

    LaunchedEffect(viewModel) {
        viewModel.spielFehler.collect { meldung ->
            snackbarHostState.showSnackbar(meldung)
        }
    }

    RegelwerkRahmen(
        abschnitt = regelwerkAbschnitt,
        leiste = aktuelleRoute != null && aktuelleRoute != Screen.StartScreen.route && aktuelleRoute != Screen.Game.route,
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innenabstand ->
            NavHost(
                navController = navController,
                startDestination = Screen.StartScreen.route,
                modifier = Modifier.padding(innenabstand),
            ) {
            composable(route = Screen.StartScreen.route) {
                val spielstaende = viewModel.spielstaende.collectAsReferenzState().value
                Hauptmenü(
                    Screen.NewGame.navigiere(navController),
                    Screen.LoadGame.navigiere(navController),
                    Screen.Lebensraeume.navigiere(navController),
                    beiVorlagen = Screen.Vorlagen.navigiere(navController),
                    letzte = remember(spielstaende) {
                        de.teutonstudio.zentralbank.schnittstelle.kategorien.letztePartie(spielstaende)
                    },
                    beiFortsetzen = { id ->
                        viewModel.ladeSpiel(id) {
                            navController.navigate(Screen.Game.route) {
                                popUpTo(Screen.StartScreen.route)
                                launchSingleTop = true
                            }
                        }
                    },
                    beiJetztSpielen = {
                        viewModel.erstelleSchnellspiel {
                            navController.navigate(Screen.Game.route) {
                                popUpTo(Screen.StartScreen.route)
                                launchSingleTop = true
                            }
                        }
                    },
                    spielstartLaeuft = viewModel.spielstartLaeuft.collectAsReferenzState().value,
                )
            }

            composable(route = Screen.Vorlagen.route) {
                Titel(beiZurück = { navController.popBackStack() }) {
                    LebensraeumeVerwalten(nurVorlagen = true)
                }
            }

            composable(route = Screen.Lebensraeume.route) {
                Titel(beiZurück = { navController.popBackStack() }) {
                    LebensraeumeVerwalten(modifier = Modifier.fillMaxSize())
                }
            }

            composable(route = Screen.NewGame.route) { eintrag ->
                val spielanlage: SpielanlageViewModel = viewModel(viewModelStoreOwner = eintrag)
                SpielErstellen(
                    entwurf = spielanlage.entwurf,
                    nachAbbruch = { navController.popBackStack() },
                    erstelleSpiel = viewModel::erstelleSpiel,
                    nachAbschluß = {
                        navController.navigate(Screen.Game.route) {
                            popUpTo(Screen.NewGame.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(route = Screen.Spielstaende.route) {
                SpielstaendeVerwalten(
                    beiAbbruch = { navController.popBackStack() },
                    beiLoeschen = viewModel.vernichteSpiel,
                    spielstaende = viewModel.spielstaende.collectAsReferenzState().value,
                )
            }

            composable(route = Screen.LoadGame.route) {
                SpielLaden(
                    { navController.popBackStack() },
                    viewModel.ladeSpiel,
                    Screen.Game.navigiere(navController),
                    viewModel.spielstaende.collectAsReferenzState().value,
                    beiVerwalten = Screen.Spielstaende.navigiere(navController),
                    laedt = viewModel.spielstartLaeuft.collectAsReferenzState().value,
                )
            }

        composable(route = Screen.Game.route) {
            MitAktuellemSpiel(viewModel, navController) { spiel ->
                val planScope = rememberCoroutineScope()
                val spielUebersicht = viewModel.spielUebersicht.collectAsReferenzState().value
                val spielZustand = viewModel.spielZustand.collectAsReferenzState().value
                val rundenZustaende = viewModel.rundenZustaende.collectAsReferenzState().value
                val arbeitsbereich = viewModel.eventArbeitsbereich.collectAsReferenzState().value
                val arbeitsbereichFehler = viewModel.eventArbeitsbereichFehler.collectAsReferenzState().value
                var kiDebugOffen by remember(spiel) { mutableStateOf(false) }
                var passwortAnfrage by remember(spiel) { mutableStateOf<PasswortAnfrage?>(null) }

                fun speichern(neu: SpielEventArbeitsbereich) = viewModel.eventArbeitsbereichSpeichern(neu)
                fun entwurfOeffnen(inhalt: SpielEventInhalt, veraendert: Boolean = true) {
                    val neu = SpielEventReducer.entwurfOeffnen(
                        arbeitsbereich,
                        inhalt,
                        basisRevision = null,
                    )
                    val id = neu.aktivesEventId
                    speichern(
                        if (veraendert && id != null) SpielEventReducer.aktualisieren(
                            neu,
                            requireNotNull(neu.events.firstOrNull { it.id == id }).copy(veraendert = true),
                        ) else neu,
                    )
                }
                fun handelOeffnen(vorauswahl: HandelsVorauswahl? = null, ausland: Boolean = true) {
                    entwurfOeffnen(
                        SpielEventInhalt.Handelsentwurf(
                            besitzer = vorauswahl?.takeIf { ausland }?.let { Ausland.name },
                            erwerber = vorauswahl?.let { spielZustand?.aktiverSpieler?.wert },
                            gegenstand = vorauswahl?.rohstoff?.name,
                            menge = vorauswahl?.menge ?: 1,
                            gesamtpreisCent = vorauswahl?.gesamtpreis?.toIntOderNull()?.toString().orEmpty(),
                        ),
                    )
                }
                fun nachPasswort(spielerNamen: Collection<String>, aktion: () -> Unit) {
                    val geschuetzteSpieler = viewModel.passwortGeschuetzteSpieler(spielerNamen)
                    if (geschuetzteSpieler.isEmpty()) aktion()
                    else passwortAnfrage = PasswortAnfrage(geschuetzteSpieler, aktion)
                }

                LaunchedEffect(aktionsMenueNavigation) {
                    when (aktionsMenueNavigation) {
                        de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsMenueNavigationZiel.HANDEL -> {
                            handelOeffnen()
                            viewModel.aktionsMenueNavigationVerbrauchen()
                        }
                        de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsMenueNavigationZiel.ANLEIHEN -> {
                            entwurfOeffnen(SpielEventInhalt.Anleiheentwurf(spielZustand?.aktiverSpieler?.wert))
                            viewModel.aktionsMenueNavigationVerbrauchen()
                        }
                        null -> Unit
                    }
                }

                val zustand = spielZustand
                if (zustand == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Der Spielzustand wird geladen.")
                    }
                } else {
                    val phasenPlan = viewModel.phasenPlan.collectAsReferenzState().value
                    val verlauf = viewModel.planVerlauf.collectAsReferenzState().value
                    val konflikte = viewModel.planKonflikte.collectAsReferenzState().value
                    val phasenwechselGeplant = phasenPlan != null &&
                        (zustand.zugStatus?.zugId != phasenPlan.zugId || zustand.zugStatus?.phase != phasenPlan.phase)
                    var brettWirdGeschlossen by remember { mutableStateOf(false) }
                    var vorraeteOffen by remember(zustand.aktiverSpieler) { mutableStateOf(false) }
                    var pflichtFokus by remember {
                        mutableStateOf<Pair<Int, de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke>?>(null)
                    }
                    if (vorraeteOffen) de.teutonstudio.zentralbank.spielui.LagerDialog(
                        zustand, viewModel::aktionAnwenden, beiSchliessen = { vorraeteOffen = false },
                    )
                    LaunchedEffect(brettWirdGeschlossen) {
                        if (brettWirdGeschlossen) {
                            // Let SceneView detach nodes and its surface while the loaders still exist.
                            repeat(2) { androidx.compose.runtime.withFrameNanos { } }
                            viewModel.spielstandBeenden(
                                nachBeenden = {
                                    navController.navigate(Screen.StartScreen.route) {
                                        popUpTo(Screen.StartScreen.route) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                                beiFehler = { brettWirdGeschlossen = false },
                            )
                        }
                    }
                    val rundeNull = zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL
                    var startleisteOffen by remember(zustand.aktiverSpieler, rundeNull) { mutableStateOf(true) }
                    val aktiverIndex = zustand.spieler.indexOfFirst { it.id == zustand.aktiverSpieler }
                    val zugZeitText = zustand.takeIf { aktiverIndex >= 0 && it.spieler.isNotEmpty() }
                        ?.let { spielzugZeitfenster(aktiverIndex, it.spieler.size).text }
                    val aktivesEvent = arbeitsbereich.events.firstOrNull { it.id == arbeitsbereich.aktivesEventId }
                    val bauauftrag = (aktivesEvent?.inhalt as? SpielEventInhalt.Kartenentwurf)
                        ?.geplanterBau?.let { runCatching { BauteilTyp.valueOf(it) }.getOrNull() }
                    val aktiverKartenentwurf = aktivesEvent?.takeIf {
                        it.inhalt is SpielEventInhalt.Kartenentwurf
                    }
                    val offeneAngebote = de.teutonstudio.zentralbank.fachlogik.auswertung.WaffenstillstandsAuswertung
                        .offeneAngebote(zustand)
                    val angebote: @Composable (Modifier) -> Unit = { platz ->
                        de.teutonstudio.zentralbank.spielui.WaffenstillstandsAnzeige(
                            offene = offeneAngebote,
                            namen = zustand.spieler.associate { it.id to it.name },
                            darfHandeln = { id, aktion ->
                                zustand.spieler.any { it.id == id && it.steuerung ==
                                    de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung.MENSCH } &&
                                    (zustand.zugStatus?.phase == ZugPhase.Epizug ||
                                        aktion !is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.WaffenstillstandAnnehmen)
                            },
                            beiEntscheidung = { id, aktion ->
                                nachPasswort(listOf(zustand.spieler.single { it.id == id }.name)) {
                                    viewModel.aktionAnwenden(aktion)
                                }
                            },
                            modifier = platz,
                        )
                    }
                    SpielEventHost(
                        arbeitsbereich = arbeitsbereich,
                        beiAenderung = ::speichern,
                        modifier = Modifier.fillMaxSize(),
                        spielbrett = { fenster ->
                            Spielmenü(
                                zustand = zustand,
                                rohstoffPlan = viewModel.phasenRohstoffBestand.collectAsReferenzState().value,
                                zugText = spielUebersicht?.zug?.text ?: "Kein Zug aktiv",
                                zugZeitText = zugZeitText,
                                beiVorraeten = if (zustand.lagerwirtschaft != null) { { vorraeteOffen = true } } else null,
                                aktiverBereich = when ((aktivesEvent?.inhalt as? SpielEventInhalt.Datenseite)?.seite) {
                                    EventDatenseite.MARKTPLATZ -> SpielmenueBereich.MARKTPLATZ
                                    EventDatenseite.AUSSENHANDEL -> SpielmenueBereich.AUSSENHANDEL
                                    EventDatenseite.SALDO -> SpielmenueBereich.SALDO
                                    EventDatenseite.SCHULDEN -> SpielmenueBereich.SCHULDEN
                                    else -> if (aktivesEvent?.istPhase == true) SpielmenueBereich.AKTIONEN else null
                                },
                                phasenAktion = when (phasenPlan?.phase ?: zustand.zugStatus?.phase) {
                                    ZugPhase.Prozug -> if (phasenwechselGeplant || de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung
                                        .kannProzugAbschliessen(zustand)) "Prozug abschließen" else "Pflichten ansehen"
                                    else -> "Zug beenden"
                                },
                                phasenAktionAktiv = phasenPlan != null && (phasenwechselGeplant ||
                                    phasenPlan.phase == ZugPhase.Prozug ||
                                    de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung.kannZugBeenden(zustand)),
                                beiBereich = { bereich ->
                                    if (bereich == SpielmenueBereich.AKTIONEN && rundeNull) {
                                        startleisteOffen = !startleisteOffen
                                    } else if (bereich == SpielmenueBereich.AKTIONEN) {
                                        arbeitsbereich.events.firstOrNull { it.istPhase }?.let {
                                            speichern(SpielEventReducer.umschalten(arbeitsbereich, it.id))
                                            if (arbeitsbereich.aktivesEventId != it.id) viewModel.aktionsMenueOeffnen()
                                        }
                                    } else {
                                        val seite = when (bereich) {
                                            SpielmenueBereich.SALDO -> EventDatenseite.SALDO
                                            SpielmenueBereich.SCHULDEN -> EventDatenseite.SCHULDEN
                                            SpielmenueBereich.MARKTPLATZ -> EventDatenseite.MARKTPLATZ
                                            SpielmenueBereich.AUSSENHANDEL -> EventDatenseite.AUSSENHANDEL
                                            SpielmenueBereich.AKTIONEN -> error("bereits behandelt")
                                        }
                                        speichern(SpielEventReducer.datenseiteUmschalten(arbeitsbereich, seite))
                                    }
                                },
                                beiZugBeenden = zugAktion@{
                                    if (phasenwechselGeplant) {
                                        val name = zustand.spieler.firstOrNull { it.id == phasenPlan.spieler }?.name
                                        if (phasenPlan.phase == ZugPhase.Prozug) {
                                            nachPasswort(listOfNotNull(name), viewModel::prozugAbschliessen)
                                        } else {
                                            val naechster = zustand.spieler.firstOrNull { it.id == zustand.aktiverSpieler }?.name
                                            nachPasswort(listOfNotNull(name, naechster).distinct(), viewModel::beendeZug)
                                        }
                                        return@zugAktion
                                    }
                                    val zug = zustand.zugStatus
                                    if (zug?.phase == ZugPhase.Prozug) {
                                        if (de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung.kannProzugAbschliessen(zustand)) {
                                            zustand.spieler.firstOrNull { it.id == zug.spieler }?.let { spieler ->
                                                nachPasswort(listOf(spieler.name), viewModel::prozugAbschliessen)
                                            }
                                        } else {
                                            val pflicht = zug.prozug.verwaltungsVerpflichtungen.firstOrNull {
                                                it.id !in zug.prozug.versorgteStandorte &&
                                                    it.id.ecke !in zug.prozug.abgetrennteStandorte
                                            }
                                            if (pflicht != null) {
                                                pflichtFokus = ((pflichtFokus?.first ?: 0) + 1) to pflicht.id.ecke
                                            }
                                            if (pflicht == null && zug.prozug.verbindlichkeiten.all {
                                                    it.id in zug.prozug.beglicheneVerbindlichkeiten
                                                } && de.teutonstudio.zentralbank.fachlogik.auswertung.LagerAuswertung
                                                    .ueberschuesse(zustand, zug.spieler).isNotEmpty()
                                            ) {
                                                vorraeteOffen = true
                                                return@zugAktion
                                            }
                                            arbeitsbereich.events.firstOrNull { it.istPhase }?.let {
                                                speichern(arbeitsbereich.copy(aktivesEventId = it.id))
                                            }
                                        }
                                        return@zugAktion
                                    }
                                    val aktuellerIndex = zustand.spieler.indexOfFirst {
                                        it.id == zustand.aktiverSpieler
                                    }
                                    val naechsterSpieler = de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung
                                        .naechsterSpieler(zustand)
                                    val uebergabeSpieler = listOfNotNull(
                                        zustand.spieler.getOrNull(aktuellerIndex)?.name,
                                        naechsterSpieler?.name,
                                    ).distinct()
                                    nachPasswort(uebergabeSpieler, viewModel::beendeZug)
                                },
                                beiBrett = {
                                    if (rundeNull) startleisteOffen = false
                                    speichern(SpielEventReducer.minimieren(arbeitsbereich))
                                },
                                beiHandel = if (phasenPlan == null) null else ({ handelOeffnen() }),
                                planTaste = if (verlauf == null || phasenPlan == null) null else ({
                                    phasenPlan.let { plan ->
                                        de.teutonstudio.zentralbank.spielui.PhasenPlanUebersicht(
                                            plan = plan,
                                            konflikte = konflikte,
                                            beiAendern = viewModel::planEintragAendern,
                                            beiLegacyPreisAendern = viewModel::planLegacyPreisAendern,
                                            beiZuruecksetzen = viewModel::planZuruecksetzen,
                                            beiAbschluss = {
                                                val index = zustand.spieler.indexOfFirst { spieler -> spieler.id == plan.spieler }
                                                val naechster = if (plan.phase == ZugPhase.Epizug) {
                                                    de.teutonstudio.zentralbank.fachlogik.auswertung.ZugAuswertung
                                                        .naechsterSpieler(zustand, plan.spieler)
                                                } else null
                                                nachPasswort(listOfNotNull(zustand.spieler.getOrNull(index)?.name, naechster?.name)) {
                                                    viewModel.aktionAnwenden(if (plan.phase == ZugPhase.Prozug)
                                                        de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.ProzugAbschliessen(plan.zugId)
                                                    else de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.ZugBeenden)
                                                }
                                            },
                                            beiAlternativen = { id, ergebnis -> planScope.launch { ergebnis(viewModel.planAlternativen(id)) } },
                                            verlauf = verlauf,
                                            belege = zustand.belegeFuer(plan.spieler),
                                            runde = zustand.rundenzähler,
                                            angebote = { angebote(Modifier) },
                                            abschlussSperre = de.teutonstudio.zentralbank.fachlogik.auswertung.WaffenstillstandsAuswertung
                                                .zugabschlussSperre(zustand).takeIf { _ -> plan.phase == ZugPhase.Epizug },
                                        )
                                    }
                                }),
                                beiSpielBeenden = { brettWirdGeschlossen = true },
                                modifier = Modifier.fillMaxSize(),
                                kopfRechts = if (zustand.spieler.any { it.steuerung == SpielerSteuerung.BOT }) {
                                    {
                                        BotSpielLeiste(
                                            stand = zustand,
                                            status = viewModel.botStatus.collectAsReferenzState().value,
                                            beiPause = viewModel::botPause,
                                            beiAntwort = { mensch, aktion ->
                                                nachPasswort(listOf(mensch.name)) { viewModel.aktionAnwenden(aktion) }
                                            },
                                        )
                                    }
                                } else null,
                            ) { freiraum ->
                                KartenSpielBildschirm(
                                    zustand = zustand,
                                    beiEreignis = viewModel::kartenEreignisAnwenden,
                                    beiWirtschaftsAktion = { viewModel.aktionAnwenden(it) },
                                    beiAnleihenregisterOeffnen = {
                                        speichern(SpielEventReducer.datenseiteOeffnen(arbeitsbereich, EventDatenseite.SCHULDEN))
                                    },
                                    bestaetigterProzug = viewModel.bestaetigterProzug(),
                                    beiRueckgaengig = viewModel::ereignisRueckgaengig,
                                    beiWiederholen = viewModel::ereignisWiederholen,
                                    modifier = Modifier.fillMaxSize(),
                                    kompakteZentrale = true,
                                    pflichtFokus = pflichtFokus,
                                    spielrandFreiraum = freiraum,
                                    startleisteOffen = startleisteOffen,
                                    nachtFortschritt = nachtFortschritt,
                                    szeneAktiv = !brettWirdGeschlossen,
                                    vorgewaehltesBauteil = bauauftrag,
                                    beiBauauftragBeendet = {
                                        aktivesEvent?.takeIf { it.inhalt is SpielEventInhalt.Kartenentwurf }?.let {
                                            speichern(SpielEventReducer.schliessen(arbeitsbereich, it.id))
                                        }
                                    },
                                    beiBeschaffung = { art, menge ->
                                        handelOeffnen(HandelsVorauswahl(art.zuRohstoffe(), Zahlungsmittel(), menge), ausland = false)
                                    },
                                    beiBauAusFinanzmitteln = viewModel::baueMitAuslandseinkauf,
                                    beiBauplanAusLager = viewModel::bauplanAnwenden,
                                    beiBauplanAusFinanzmitteln = viewModel::baueBauplanMitAuslandseinkauf,
                                    vorgewaehltesWerkzeug = (aktiverKartenentwurf?.inhalt as? SpielEventInhalt.Kartenentwurf)?.werkzeug,
                                    entwurfErsterOrt = (aktiverKartenentwurf?.inhalt as? SpielEventInhalt.Kartenentwurf)?.ersterOrt,
                                    entwurfZielOrt = (aktiverKartenentwurf?.inhalt as? SpielEventInhalt.Kartenentwurf)?.zielOrt,
                                    entwurfTruppen = (aktiverKartenentwurf?.inhalt as? SpielEventInhalt.Kartenentwurf)?.ausgewaehlteTruppen.orEmpty(),
                                    beiKartenWerkzeugAusgewaehlt = { werkzeug, bauteil ->
                                        val aktuell = aktiverKartenentwurf
                                        if (aktuell == null) {
                                            entwurfOeffnen(
                                                SpielEventInhalt.Kartenentwurf(
                                                    werkzeug = werkzeug,
                                                    geplanterBau = bauteil?.name,
                                                    ortsauswahlAktiv = true,
                                                ),
                                            )
                                        } else {
                                            val inhalt = aktuell.inhalt as SpielEventInhalt.Kartenentwurf
                                            speichern(SpielEventReducer.aktualisieren(
                                                arbeitsbereich,
                                                aktuell.copy(
                                                    inhalt = inhalt.copy(
                                                        werkzeug = werkzeug,
                                                        ersterOrt = null,
                                                        zielOrt = null,
                                                        ausgewaehlteTruppen = emptyList(),
                                                        geplanterBau = bauteil?.name,
                                                        ortsauswahlAktiv = true,
                                                    ),
                                                    veraendert = true,
                                                ),
                                            ))
                                        }
                                    },
                                    beiKartenTeilzustandAenderung = { ersterOrt, zielOrt, truppen ->
                                        val aktuell = aktiverKartenentwurf ?: return@KartenSpielBildschirm
                                        val inhalt = aktuell.inhalt as SpielEventInhalt.Kartenentwurf
                                        val neu = inhalt.copy(
                                            ersterOrt = ersterOrt,
                                            zielOrt = zielOrt,
                                            ausgewaehlteTruppen = truppen,
                                            ortsauswahlAktiv = zielOrt == null,
                                        )
                                        if (neu != inhalt) {
                                            speichern(SpielEventReducer.aktualisieren(
                                                arbeitsbereich,
                                                aktuell.copy(inhalt = neu, veraendert = true),
                                            ))
                                        }
                                    },
                                )
                                angebote(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp))
                                fenster(freiraum)
                            }
                        },
                    ) { event, eventAktualisieren ->
                        when (val inhalt = event.inhalt) {
                            is SpielEventInhalt.Phase -> {
                                androidx.compose.foundation.layout.Column {
                                    spielZustand?.let { stand ->
                                        val id = stand.aktiverSpieler
                                        if (id != null && !de.teutonstudio.zentralbank.fachlogik.auswertung.MarktAuswertung.spielerBewertung(stand, id).vollstaendig) {
                                            androidx.compose.material3.Text("Marktwert teilweise unbekannt: Für einzelne Baurohstoffe fehlen Marktpreise.")
                                        }
                                    }
                                    if (zustand.lagerwirtschaft != null) {
                                        androidx.compose.material3.TextButton(onClick = { vorraeteOffen = true }) { Text("Vorräte und Überschuss") }
                                    }
                                if (inhalt.phase.contains("Prozug", ignoreCase = true)) {
                                    val prozug = zustand.takeIf { rundenwechselZustand == null }
                                        ?.zuProzugAnzeigeZustand()
                                    if (prozug == null) Text("Der Prozug wird vorbereitet.")
                                    else {
                                        val vorauswahl = prozug.varianten.indexOfFirst {
                                            it.titel == inhalt.ausgewaehlteVariante
                                        }.takeIf { it >= 0 } ?: prozug.varianten.indexOfFirst {
                                            it.titel == "Alles versorgen"
                                        }.coerceAtLeast(0)
                                        ProzugInhalt(
                                            zustand = prozug,
                                            ausgewaehlt = vorauswahl,
                                            beiAuswahl = { index ->
                                                eventAktualisieren(
                                                    event.copy(
                                                        inhalt = inhalt.copy(
                                                            ausgewaehlteVariante = prozug.varianten.getOrNull(index)?.titel,
                                                        ),
                                                        veraendert = true,
                                                    ),
                                                )
                                            },
                                            onHandel = { handelOeffnen() },
                                            onAussenhandel = {
                                                speichern(SpielEventReducer.datenseiteOeffnen(arbeitsbereich, EventDatenseite.AUSSENHANDEL))
                                            },
                                            onAnleihe = {
                                                entwurfOeffnen(SpielEventInhalt.Anleiheentwurf(zustand.aktiverSpieler?.wert))
                                            },
                                            onVarianteAnwenden = viewModel::prozugVarianteAnwenden,
                                            onFehlendenRohstoffKaufen = { rohstoff, menge ->
                                                val preis = runCatching {
                                                    AussenhandelsAuswertung.gesamtpreis(
                                                        zustand,
                                                        requireNotNull(zustand.aktiverSpieler),
                                                        rohstoff,
                                                        menge,
                                                        AussenhandelsArt.IMPORT,
                                                    )
                                                }.getOrNull()
                                                handelOeffnen(
                                                    HandelsVorauswahl(
                                                        rohstoff.zuRohstoffe(),
                                                        preis?.centWert
                                                            ?.divide(de.teutonstudio.zentralbank.fachlogik.modell.Geld.CENT_PRO_MARK.toBigInteger())
                                                            ?.intValueExact()?.toZahlungsmittel() ?: Zahlungsmittel(),
                                                        menge,
                                                    ),
                                                )
                                            },
                                        )
                                    }
                                } else {
                                    LaunchedEffect(event.id) {
                                        viewModel.aktionsMenueOeffnen()
                                        inhalt.ausgewaehlterBereich
                                            ?.let { runCatching {
                                                de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsBereich.valueOf(it)
                                            }.getOrNull() }
                                            ?.let(viewModel::aktionsBereichAuswaehlen)
                                    }
                                    aktionsMenueZustand?.let { menue ->
                                        AktionsMenue(
                                            zustand = menue,
                                            beiBereichAuswaehlen = { bereich ->
                                                viewModel.aktionsBereichAuswaehlen(bereich)
                                                eventAktualisieren(event.copy(
                                                    inhalt = inhalt.copy(ausgewaehlterBereich = bereich.name),
                                                    veraendert = true,
                                                ))
                                            },
                                            beiEintragAuswaehlen = { id ->
                                                viewModel.aktionsEintragAuswaehlen(id)
                                                if (viewModel.aktionsMenueZustand.value?.bestaetigung != null) {
                                                    entwurfOeffnen(
                                                        SpielEventInhalt.Aktionsentwurf(
                                                            aktionsart = id,
                                                            felder = mapOf("bereich" to (inhalt.ausgewaehlterBereich ?: "")),
                                                        ),
                                                    )
                                                }
                                            },
                                            beiBestaetigen = { viewModel.aktionsMenueBestaetigen() },
                                            beiAbbrechen = viewModel::aktionsMenueAbbrechen,
                                            beiErneutVersuchen = viewModel::aktionsMenueErneutVersuchen,
                                            beiKiStil = viewModel::aktionsMenueKiStilSetzen,
                                            beiSchliessen = { speichern(SpielEventReducer.minimieren(arbeitsbereich)) },
                                            debugZugaenglich = BuildConfig.DEBUG,
                                            beiDebugOeffnen = { kiDebugOffen = true },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } ?: Text("Aktionen werden geladen.")
                                }
                            }
                            }
                            is SpielEventInhalt.Datenseite -> when (inhalt.seite) {
                                EventDatenseite.SALDO -> zeigeSpieler(
                                    spiel, zustand, rundenZustaende,
                                    konfliktAktionenAktiv = zustand.zugStatus?.phase == ZugPhase.Epizug,
                                    onDeclareWar = { (a, v) -> viewModel.kriegErklaeren(a, v) },
                                    onDeclarePeace = { (a, b) -> viewModel.friedenSchliessen(a, b) },
                                )
                                EventDatenseite.SCHULDEN -> AnleihenRegister(
                                    spiel = spiel,
                                    rundenZustaende = rundenZustaende,
                                    spielerBauSaldo = spiel.spielerListe.bauSaldoZurRunde((spiel.aktuelleRunde - 1).coerceAtLeast(0)),
                                    runden = spiel.rundenListe,
                                    beiEmission = { entwurfOeffnen(SpielEventInhalt.Anleiheentwurf(zustand.aktiverSpieler?.wert)) },
                                    neuverschuldung = {
                                        de.teutonstudio.zentralbank.spielui.LokaleNeuverschuldung(zustand) { aktion, fertig ->
                                            val name = zustand.spieler.first { it.id == aktion.spieler }.name
                                            nachPasswort(listOf(name)) { fertig(viewModel.aktionAnwenden(aktion)) }
                                        }
                                    },
                                )
                                EventDatenseite.MARKTPLATZ -> zeigeMarktplatz(
                                    spiel = spiel,
                                    onWarenkorbAendern = viewModel::aktualisiereWarenkorb,
                                    fachzustand = zustand,
                                    beiBauteilKlick = { bauteil ->
                                        when (val typ = bauteil.zuBauteilTyp()) {
                                            BauteilTyp.HAUPTBAHNHOF -> viewModel.meldeSpielFehler("Der Hauptbahnhof kann nur in Runde 0 platziert werden.")
                                            BauteilTyp.GROSSBAHNHOF, BauteilTyp.GROSSHAFEN -> viewModel.meldeSpielFehler("Großgebäude werden am bestehenden Gebäude aufgewertet.")
                                            else -> entwurfOeffnen(
                                                SpielEventInhalt.Kartenentwurf(
                                                    werkzeug = "BAUEN",
                                                    geplanterBau = typ.name,
                                                    ortsauswahlAktiv = true,
                                                ),
                                            )
                                        }
                                    },
                                )
                                EventDatenseite.AUSSENHANDEL -> zeigeAussenhandel(
                                    spiel = spiel,
                                    fachzustand = zustand,
                                    beiRohstoffKlick = { rohstoff, preis -> handelOeffnen(HandelsVorauswahl(rohstoff, preis)) },
                                )
                            }
                            is SpielEventInhalt.Handelsentwurf -> {
                                val aktiv = zustand.spieler.firstOrNull { it.id == zustand.aktiverSpieler }
                                val aktiverSpieler = spiel.spielerListe.firstOrNull { it.name == aktiv?.name }
                                val menschen = if (zustand.mk3 && phasenPlan != null) zustand.spieler
                                    .filter { it.steuerung == SpielerSteuerung.MENSCH }.map { it.name }.toSet() else emptySet()
                                var pruefung by remember(event.id) { mutableStateOf<RohstoffHandel?>(null) }
                                fun abschliessen(handel: RohstoffHandel, zeichnungen: Map<String, String> = emptyMap()) {
                                    pruefung = null
                                    nachPasswort(listOf(handel.besitzer.name, handel.erwerber.name)) {
                                        if (viewModel.erfasseRohstoffhandel(handel, zeichnungen)) {
                                            speichern(SpielEventReducer.schliessen(arbeitsbereich, event.id))
                                        }
                                    }
                                }
                                pruefung?.let { handel ->
                                    VertragsPruefung(handel, { pruefung = null }, aktiv?.name) { abschliessen(handel, it) }
                                }
                                HandelDialog(
                                    spiel = spiel,
                                    onDismiss = { speichern(SpielEventReducer.schliessen(arbeitsbereich, event.id)) },
                                    onCreateRohstoff = { handel ->
                                        if (handel.besitzer.name in menschen && handel.erwerber.name in menschen) {
                                            pruefung = handel
                                        } else abschliessen(handel)
                                    },
                                    vertragsParteien = menschen,
                                    handelnder = aktiv?.name?.takeIf { zustand.mk3 && phasenPlan != null },
                                    onCreateAnleihe = { handel ->
                                        nachPasswort(listOf(handel.besitzer.name, handel.erwerber.name)) {
                                            if (viewModel.erfasseAnleihenhandel(handel)) speichern(SpielEventReducer.schliessen(arbeitsbereich, event.id))
                                        }
                                    },
                                    initialerRohstoff = inhalt.gegenstand?.let { runCatching { Rohstoffe.valueOf(it) }.getOrNull() },
                                    initialerBesitzer = if (inhalt.besitzer == Ausland.name) Ausland
                                        else spiel.spielerListe.firstOrNull { it.name == inhalt.besitzer }
                                            ?: spiel.spielerListe.firstOrNull { it != aktiverSpieler },
                                    initialerErwerber = spiel.spielerListe.firstOrNull { it.name == inhalt.erwerber }
                                        ?: aktiverSpieler?.takeIf { inhalt.erwerber == null },
                                    initialerGesamtpreis = inhalt.gesamtpreisCent.toIntOrNull()?.toZahlungsmittel(),
                                    initialeMenge = inhalt.menge,
                                    alsDialog = false,
                                    beiZustandAenderung = { formular ->
                                        eventAktualisieren(
                                            event.copy(
                                                inhalt = inhalt.copy(
                                                    besitzer = formular.besitzer,
                                                    erwerber = formular.erwerber,
                                                    gegenstandArt = formular.gegenstandArt,
                                                    gegenstand = formular.gegenstand,
                                                    menge = formular.menge ?: inhalt.menge,
                                                    gesamtpreisCent = formular.gesamtpreis?.toString().orEmpty(),
                                                ),
                                                veraendert = true,
                                            ),
                                        )
                                    },
                                )
                            }
                            is SpielEventInhalt.Anleiheentwurf -> AnleiheDialog(
                                spiel = spiel,
                                aktuellerSpielerName = inhalt.emittent ?: zustand.aktiverSpieler?.wert.orEmpty(),
                                onDismiss = { speichern(SpielEventReducer.schliessen(arbeitsbereich, event.id)) },
                                onCreate = { handel ->
                                    nachPasswort(listOf(handel.besitzer.name, handel.erwerber.name)) {
                                        if (viewModel.erfasseAnleihenhandel(handel)) speichern(SpielEventReducer.schliessen(arbeitsbereich, event.id))
                                    }
                                },
                                alsDialog = false,
                                initialerNennwert = inhalt.nennwertCent.toIntOrNull(),
                                initialerZins = inhalt.zinsBasispunkte,
                                initialeLaufzeit = inhalt.laufzeitRunden,
                                beiZustandAenderung = { formular ->
                                    eventAktualisieren(
                                        event.copy(
                                            inhalt = inhalt.copy(
                                                emittent = formular.emittent,
                                                nennwertCent = formular.nennwert?.toString().orEmpty(),
                                                zinsBasispunkte = formular.zins ?: 0,
                                                laufzeitRunden = formular.laufzeit ?: 1,
                                            ),
                                            veraendert = true,
                                        ),
                                    )
                                },
                            )
                            is SpielEventInhalt.Aktionsentwurf -> {
                                val menue = aktionsMenueZustand
                                val bestaetigung = menue?.bestaetigung?.takeIf { it.aktionsId == inhalt.aktionsart && !event.ungueltig }
                                val eintrag = menue?.eintraege?.find { it.id == inhalt.aktionsart }
                                androidx.compose.foundation.layout.Column {
                                    Text(bestaetigung?.titel ?: "Aktionsentwurf", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                                    androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f, fill = false)) {
                                        item {
                                            Text(bestaetigung?.zusammenfassung ?: menue?.fehler ?: "Die Aktion ist nicht mehr verfügbar.")
                                            if (bestaetigung != null) eintrag?.beschreibung?.let { Text(it) }
                                        }
                                    }
                                    androidx.compose.foundation.layout.Row {
                                        androidx.compose.material3.TextButton(onClick = {
                                            if (bestaetigung != null) viewModel.aktionsMenueAbbrechen()
                                            val rest = SpielEventReducer.schliessen(arbeitsbereich, event.id)
                                            val phase = rest.events.firstOrNull { it.istPhase }
                                            speichern(if (phase == null) rest else SpielEventReducer.umschalten(rest, phase.id))
                                        }) { Text("Abbrechen") }
                                        androidx.compose.material3.Button(
                                            enabled = bestaetigung != null,
                                            onClick = {
                                                if (viewModel.aktionsMenueBestaetigen()) {
                                                    speichern(SpielEventReducer.schliessen(arbeitsbereich, event.id))
                                                } else {
                                                    eventAktualisieren(event.copy(
                                                        ungueltig = true,
                                                        meldung = "Die Aktion wurde vom aktuellen Spielzustand abgelehnt.",
                                                    ))
                                                }
                                            },
                                        ) { Text("Ausführen") }
                                    }
                                }
                            }
                            is SpielEventInhalt.Kartenentwurf -> Text("${inhalt.werkzeug}: Auswahl auf dem Spielbrett fortsetzen.")
                        }
                    }
                }

                if (BuildConfig.DEBUG && kiDebugOffen && zustand != null) {
                    SpielmenueDialog("KI-Debug", { kiDebugOffen = false }) {
                        KiDebugOberflaeche(zustand, viewModel::aktionAnwenden, Modifier.fillMaxSize())
                    }
                }
                if (arbeitsbereichFehler != null) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = {},
                        title = { Text("Arbeitsbereich beschädigt") },
                        text = { Text(arbeitsbereichFehler) },
                        confirmButton = {
                            androidx.compose.material3.Button(onClick = viewModel::eventArbeitsbereichZuruecksetzen) {
                                Text("Diesen Arbeitsbereich zurücksetzen")
                            }
                        },
                    )
                }
                if (zustand?.ergebnis != null) {
                    de.teutonstudio.zentralbank.spielui.LokalerSpielabschluss(zustand, rundenZustaende, ::nachPasswort)
                }
                passwortAnfrage?.let { anfrage ->
                    SpielerPasswortDialog(
                        spielerNamen = anfrage.spielerNamen,
                        beiAbbruch = { passwortAnfrage = null },
                        beiBestaetigen = { passwoerter ->
                            if (viewModel.pruefeSpielerPasswoerter(passwoerter)) {
                                passwortAnfrage = null
                                anfrage.aktion()
                                true
                            } else false
                        },
                    )
                }
            }
        }

        // Kompatibilität für bereits gespeicherte Navigationszustände: Seit mk2
        // gibt es nur noch einen Spielrahmen für Runde 0 und reguläre Runden.
        composable(route = Screen.GameMap.route) {
            LaunchedEffect(Unit) {
                navController.navigate(Screen.Game.route) {
                    popUpTo(Screen.GameMap.route) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }

        composable(route = Screen.PlayerSaldo.route) { // TODO
            MitAktuellemSpiel(viewModel, navController) { spiel ->
                val spielZustand = viewModel.spielZustand.collectAsReferenzState().value
                val rundenZustaende = viewModel.rundenZustaende.collectAsReferenzState().value
                Titel(Screen.Game.navigiere(navController)) {
                    zeigeSpieler(
                        spiel = spiel,
                        spielZustand = spielZustand,
                        rundenZustaende = rundenZustaende,
                        konfliktAktionenAktiv = spielZustand?.zugStatus?.phase == ZugPhase.Epizug,
                        onDeclareWar = { (aggressor, verteidiger) ->
                            viewModel.kriegErklaeren(aggressor, verteidiger)
                        },
                        onDeclarePeace = { (spielerA, spielerB) ->
                            viewModel.friedenSchliessen(spielerA, spielerB)
                        },
                    )
                }
            }
        }

        composable(route = Screen.DebtSaldo.route) { // TODO
            MitAktuellemSpiel(viewModel, navController) { spiel ->
                val rundenZustaende = viewModel.rundenZustaende.collectAsReferenzState().value
                Titel(Screen.Game.navigiere(navController)) {
                    AnleihenRegister(
                        spiel = spiel,
                        rundenZustaende = rundenZustaende,
                        spielerBauSaldo = emptyMap(),
                        runden = emptyList(),
                        onDelete = {},
                        onNew = {},
                        beiEmission = { navController.navigate(Screen.NewCredit.route) },
                    )
                }
            }
        }

        composable(route = Screen.MarketSaldo.route) {
            MitAktuellemSpiel(viewModel, navController) { spiel ->
                Titel(Screen.Game.navigiere(navController)) {
                    zeigeMarktplatz(
                        spiel = spiel,
                        onWarenkorbAendern = viewModel::aktualisiereWarenkorb,
                        fachzustand = viewModel.spielZustand.collectAsReferenzState().value,
                    )
                }
            }
        }

        composable(route = Screen.ForeignSaldo.route) {
            MitAktuellemSpiel(viewModel, navController) { spiel ->
                Titel(Screen.Game.navigiere(navController)) {
                    zeigeAussenhandel(spiel)
                }
            }
        }

        composable(route = Screen.NewTrade.route) {
            MitAktuellemSpiel(viewModel, navController) { spiel ->
                var passwortAnfrage by remember(spiel) { mutableStateOf<PasswortAnfrage?>(null) }
                fun nachPasswort(spielerNamen: Collection<String>, aktion: () -> Unit) {
                    val geschuetzteSpieler = viewModel.passwortGeschuetzteSpieler(spielerNamen)
                    if (geschuetzteSpieler.isEmpty()) aktion()
                    else passwortAnfrage = PasswortAnfrage(geschuetzteSpieler, aktion)
                }
                HandelDialog(
                    spiel = spiel,
                    onDismiss = { navController.popBackStack() },
                    onCreateRohstoff = { handel ->
                        nachPasswort(listOf(handel.besitzer.name, handel.erwerber.name)) {
                            if (viewModel.erfasseRohstoffhandel(handel)) {
                                navController.popBackStack()
                            }
                        }
                    },
                    onCreateAnleihe = { handel ->
                        nachPasswort(listOf(handel.besitzer.name, handel.erwerber.name)) {
                            if (viewModel.erfasseAnleihenhandel(handel)) {
                                navController.popBackStack()
                            }
                        }
                    },
                )
                passwortAnfrage?.let { anfrage ->
                    SpielerPasswortDialog(
                        spielerNamen = anfrage.spielerNamen,
                        beiAbbruch = { passwortAnfrage = null },
                        beiBestaetigen = { passwoerter ->
                            if (viewModel.pruefeSpielerPasswoerter(passwoerter)) {
                                passwortAnfrage = null
                                anfrage.aktion()
                                true
                            } else false
                        },
                    )
                }
            }
        }

        composable(route = Screen.NewCredit.route) {
            MitAktuellemSpiel(viewModel, navController) { spiel ->
                var passwortAnfrage by remember(spiel) { mutableStateOf<PasswortAnfrage?>(null) }
                AnleiheDialog(
                    spiel = spiel,
                    aktuellerSpielerName = viewModel.spielZustand.collectAsReferenzState().value
                        ?.zugStatus?.spieler?.wert
                        ?: spiel.spielerStringListe.firstOrNull().orEmpty(),
                    onDismiss = { navController.popBackStack() },
                    onCreate = { handel ->
                        val geschuetzteSpieler = viewModel.passwortGeschuetzteSpieler(
                            listOf(handel.besitzer.name, handel.erwerber.name),
                        )
                        val aktion = {
                            if (viewModel.erfasseAnleihenhandel(handel)) {
                                navController.popBackStack()
                            }
                        }
                        if (geschuetzteSpieler.isEmpty()) {
                            aktion()
                        } else {
                            passwortAnfrage = PasswortAnfrage(geschuetzteSpieler, aktion)
                        }
                    },
                )
                passwortAnfrage?.let { anfrage ->
                    SpielerPasswortDialog(
                        spielerNamen = anfrage.spielerNamen,
                        beiAbbruch = { passwortAnfrage = null },
                        beiBestaetigen = { passwoerter ->
                            if (viewModel.pruefeSpielerPasswoerter(passwoerter)) {
                                passwortAnfrage = null
                                anfrage.aktion()
                                true
                            } else false
                        },
                    )
                }
            }
        }

        composable(route = Screen.NewBuild.route) {
            Titel(Screen.Game.navigiere(navController)) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {}
            }
        }
            }
        }

        rundenwechselZustand?.let { zustand ->
            if (nachtFortschritt != null) RundenwechselNachtAnzeige(zustand.rundenzähler, nachtFortschritt)
        }
    }
    }
}
