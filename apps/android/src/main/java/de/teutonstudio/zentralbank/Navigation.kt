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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.teutonstudio.zentralbank.datenbank.GameViewModel
import de.teutonstudio.zentralbank.datenbank.Ausland
import de.teutonstudio.zentralbank.datenbank.Rohstoffe
import de.teutonstudio.zentralbank.datenbank.Spiel
import de.teutonstudio.zentralbank.datenbank.Zahlungsmittel
import de.teutonstudio.zentralbank.daten.zuordnung.zuBauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.zeigeSpieler
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkAbschnitt
import de.teutonstudio.zentralbank.schnittstelle.ausgabe.RegelwerkRahmen
import de.teutonstudio.zentralbank.schnittstelle.eingabe.ProzugDialog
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
import de.teutonstudio.zentralbank.spielbrett.RundenwechselNacht
import de.teutonstudio.zentralbank.spielbrett.spielzugZeitfenster

private fun Screen.navigiere(navController: NavHostController): () -> Unit = { navController.navigate(route = this.route) }

private data class HandelsVorauswahl(
    val rohstoff: Rohstoffe,
    val gesamtpreis: Zahlungsmittel,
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
    val rundenwechselZustand by viewModel.rundenwechselAnzeige.collectAsState()
    val aktionsMenueZustand by viewModel.aktionsMenueZustand.collectAsState()
    val aktionsMenueNavigation by viewModel.aktionsMenueNavigation.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.spielFehler.collect { meldung ->
            snackbarHostState.showSnackbar(meldung)
        }
    }

    RegelwerkRahmen(abschnitt = regelwerkAbschnitt) {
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
                Hauptmenü(
                    Screen.NewGame.navigiere(navController),
                    Screen.LoadGame.navigiere(navController),
                    Screen.Lebensraeume.navigiere(navController),
                    Screen.Spielstaende.navigiere(navController),
                )
            }

            composable(route = Screen.Lebensraeume.route) {
                Titel(beiZurück = { navController.popBackStack() }) {
                    LebensraeumeVerwalten(modifier = Modifier.fillMaxSize())
                }
            }

            composable(route = Screen.NewGame.route) {
                SpielErstellen(
                    { navController.popBackStack() },
                    viewModel::erstelleSpiel,
                    Screen.Game.navigiere(navController),
                )
            }

            composable(route = Screen.Spielstaende.route) {
                SpielstaendeVerwalten(
                    beiAbbruch = { navController.popBackStack() },
                    beiLoeschen = viewModel.vernichteSpiel,
                    spielstaende = viewModel.spielstaende.collectAsState().value,
                )
            }

            composable(route = Screen.LoadGame.route) {
                SpielLaden(
                    Screen.StartScreen.navigiere(navController),
                    viewModel.ladeSpiel,
                    Screen.Game.navigiere(navController),
                    viewModel.spielstaende.collectAsState().value
                )
            }

        composable(route = Screen.Game.route) {
            MitAktuellemSpiel(viewModel, navController) { spiel ->
                val spielUebersicht = viewModel.spielUebersicht.collectAsState().value
                val spielZustand = viewModel.spielZustand.collectAsState().value
                val rundenZustaende = viewModel.rundenZustaende.collectAsState().value
                var geoeffneterBereich by remember(spiel) {
                    mutableStateOf<SpielmenueBereich?>(null)
                }
                var bauauftrag by remember(spiel) { mutableStateOf<BauteilTyp?>(null) }
                var handelDialogOffen by remember(spiel) { mutableStateOf(false) }
                var handelsVorauswahl by remember(spiel) {
                    mutableStateOf<HandelsVorauswahl?>(null)
                }
                var anleiheDialogOffen by remember(spiel) { mutableStateOf(false) }
                var kiDebugOffen by remember(spiel) { mutableStateOf(false) }
                var passwortAnfrage by remember(spiel) { mutableStateOf<PasswortAnfrage?>(null) }
                LaunchedEffect(aktionsMenueNavigation) {
                    when (aktionsMenueNavigation) {
                        de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsMenueNavigationZiel.HANDEL -> {
                            handelsVorauswahl = null
                            handelDialogOffen = true
                            viewModel.aktionsMenueNavigationVerbrauchen()
                        }
                        de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsMenueNavigationZiel.ANLEIHEN -> {
                            anleiheDialogOffen = true
                            viewModel.aktionsMenueNavigationVerbrauchen()
                        }
                        null -> Unit
                    }
                }
                fun nachPasswort(spielerNamen: Collection<String>, aktion: () -> Unit) {
                    val geschuetzteSpieler = viewModel.passwortGeschuetzteSpieler(spielerNamen)
                    if (geschuetzteSpieler.isEmpty()) {
                        aktion()
                    } else {
                        passwortAnfrage = PasswortAnfrage(geschuetzteSpieler, aktion)
                    }
                }
                val aktiverIndex = spielZustand?.let { zustand ->
                    zustand.spieler.indexOfFirst { it.id == zustand.aktiverSpieler }
                } ?: -1
                val zugZeitText = spielZustand
                    ?.takeIf { aktiverIndex >= 0 && it.spieler.isNotEmpty() }
                    ?.let { zustand ->
                        spielzugZeitfenster(aktiverIndex, zustand.spieler.size).text
                    }
                if (spielZustand == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Der Spielzustand wird geladen.")
                    }
                } else {
                    Spielmenü(
                        zustand = spielZustand,
                        zugText = spielUebersicht?.zug?.text ?: "Kein Zug aktiv",
                        zugZeitText = zugZeitText,
                        beiBereich = { bereich ->
                            if (bereich == SpielmenueBereich.AKTIONEN) {
                                viewModel.aktionsMenueOeffnen()
                                geoeffneterBereich = null
                            } else {
                                geoeffneterBereich = bereich
                            }
                        },
                        beiZugBeenden = {
                            spielZustand.aktiverSpieler?.wert?.let { name ->
                                nachPasswort(listOf(name), viewModel::beendeZug)
                            }
                        },
                        beiSpielBeenden = {
                            viewModel.spielstandBeenden {
                                navController.navigate(Screen.StartScreen.route) {
                                    popUpTo(Screen.StartScreen.route) { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        KartenSpielBildschirm(
                            zustand = spielZustand,
                            beiEreignis = viewModel::kartenEreignisAnwenden,
                            beiRueckgaengig = viewModel::ereignisRueckgaengig,
                            beiWiederholen = viewModel::ereignisWiederholen,
                            modifier = Modifier.fillMaxSize(),
                            kompakteZentrale = true,
                            vorgewaehltesBauteil = bauauftrag,
                            beiBauauftragBeendet = { bauauftrag = null },
                            beiBauAusFinanzmitteln = viewModel::baueMitAuslandseinkauf,
                            beiBauplanAusLager = viewModel::bauplanAnwenden,
                            beiBauplanAusFinanzmitteln = viewModel::baueBauplanMitAuslandseinkauf,
                        )
                    }
                }

                geoeffneterBereich?.let { bereich ->
                    SpielmenueDialog(
                        titel = bereich.beschriftung,
                        regelwerkAbschnitt = when (bereich) {
                            SpielmenueBereich.SALDO -> RegelwerkAbschnitt.GELDORDNUNG
                            SpielmenueBereich.SCHULDEN -> RegelwerkAbschnitt.ANLEIHEN
                            SpielmenueBereich.MARKTPLATZ -> RegelwerkAbschnitt.HANDEL
                            SpielmenueBereich.AUSSENHANDEL -> RegelwerkAbschnitt.AUSSENHANDEL
                            SpielmenueBereich.AKTIONEN -> RegelwerkAbschnitt.SPIELZUG
                        },
                        beiSchliessen = { geoeffneterBereich = null },
                    ) {
                        when (bereich) {
                            SpielmenueBereich.SALDO -> zeigeSpieler(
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
                            SpielmenueBereich.SCHULDEN -> AnleihenRegister(
                                spiel = spiel,
                                rundenZustaende = rundenZustaende,
                                spielerBauSaldo = spiel.spielerListe.bauSaldoZurRunde(
                                    (spiel.aktuelleRunde - 1).coerceAtLeast(0),
                                ),
                                runden = spiel.rundenListe,
                                beiEmission = {
                                    geoeffneterBereich = null
                                    anleiheDialogOffen = true
                                },
                            )
                            SpielmenueBereich.MARKTPLATZ -> zeigeMarktplatz(
                                spiel = spiel,
                                onWarenkorbAendern = viewModel::aktualisiereWarenkorb,
                                beiBauteilKlick = { bauteil ->
                                    when (val typ = bauteil.zuBauteilTyp()) {
                                        BauteilTyp.HAUPTBAHNHOF -> viewModel.meldeSpielFehler(
                                            "Der Hauptbahnhof kann nur in Runde 0 platziert werden."
                                        )
                                        BauteilTyp.GROSSBAHNHOF,
                                        BauteilTyp.GROSSHAFEN -> viewModel.meldeSpielFehler(
                                            "Großbahnhof und Großhafen werden über Aufwerten " +
                                                "im Hoverfenster des bestehenden Gebäudes gebaut."
                                        )
                                        else -> {
                                            bauauftrag = typ
                                            geoeffneterBereich = null
                                        }
                                    }
                                },
                            )
                            SpielmenueBereich.AUSSENHANDEL -> zeigeAussenhandel(
                                spiel = spiel,
                                beiRohstoffKlick = { rohstoff, importpreis ->
                                    handelsVorauswahl = HandelsVorauswahl(rohstoff, importpreis)
                                    geoeffneterBereich = null
                                    handelDialogOffen = true
                                },
                            )
                            SpielmenueBereich.AKTIONEN -> {
                                // Wird über den StateFlow für das Aktionsmenü verwaltet
                            }
                        }
                    }
                }
                                // Aktionsmenü-Dialog anzeigen, wenn der Zustand nicht null ist
                                aktionsMenueZustand?.let { zustand ->
                                    SpielmenueDialog(
                                        titel = "Aktionen",
                                        beiSchliessen = { viewModel.aktionsMenueSchliessen() },
                                    ) {
                                        AktionsMenue(
                                            zustand = zustand,
                                            beiBereichAuswaehlen = viewModel::aktionsBereichAuswaehlen,
                                            beiEintragAuswaehlen = viewModel::aktionsEintragAuswaehlen,
                                            beiBestaetigen = viewModel::aktionsMenueBestaetigen,
                                            beiAbbrechen = viewModel::aktionsMenueAbbrechen,
                                            beiErneutVersuchen = viewModel::aktionsMenueErneutVersuchen,
                                            beiKiStil = viewModel::aktionsMenueKiStilSetzen,
                                            beiSchliessen = viewModel::aktionsMenueSchliessen,
                                            debugZugaenglich = BuildConfig.DEBUG,
                                            beiDebugOeffnen = { kiDebugOffen = true },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                if (BuildConfig.DEBUG && kiDebugOffen && spielZustand != null) {
                                    SpielmenueDialog(
                                        titel = "KI-Debug",
                                        beiSchliessen = { kiDebugOffen = false },
                                    ) {
                                        KiDebugOberflaeche(
                                            zustand = spielZustand,
                                            beiAktion = viewModel::aktionAnwenden,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                val prozugAnzeige = spielZustand
                    ?.takeIf { rundenwechselZustand == null }
                    ?.zuProzugAnzeigeZustand()
                if (prozugAnzeige != null) {
                    ProzugDialog(
                        zustand = prozugAnzeige,
                        onVerarbeiten = viewModel::verarbeitungAusfuehren,
                        onVersorgen = viewModel::verwaltungsstandortVersorgen,
                        onBezahlen = viewModel::verbindlichkeitBegleichen,
                        onHandel = {
                            handelsVorauswahl = null
                            handelDialogOffen = true
                        },
                        onAussenhandel = {
                            handelsVorauswahl = null
                            handelDialogOffen = true
                        },
                        onAnleihe = { anleiheDialogOffen = true },
                        onAbschliessen = viewModel::prozugAbschliessen,
                    )
                }
                if (handelDialogOffen) {
                    val aktiverSpieler = spiel.spielerListe.firstOrNull { spieler ->
                        spieler.name == spielZustand?.aktiverSpieler?.wert
                    }
                    HandelDialog(
                        spiel = spiel,
                        onDismiss = {
                            handelDialogOffen = false
                            handelsVorauswahl = null
                        },
                        onCreateRohstoff = { handel ->
                            nachPasswort(listOf(handel.besitzer.name, handel.erwerber.name)) {
                                if (viewModel.erfasseRohstoffhandel(handel)) {
                                    handelDialogOffen = false
                                    handelsVorauswahl = null
                                }
                            }
                        },
                        onCreateAnleihe = { handel ->
                            nachPasswort(listOf(handel.besitzer.name, handel.erwerber.name)) {
                                if (viewModel.erfasseAnleihenhandel(handel)) {
                                    handelDialogOffen = false
                                    handelsVorauswahl = null
                                }
                            }
                        },
                        initialerRohstoff = handelsVorauswahl?.rohstoff,
                        initialerBesitzer = handelsVorauswahl?.let { Ausland },
                        initialerErwerber = handelsVorauswahl?.let { aktiverSpieler },
                        initialerGesamtpreis = handelsVorauswahl?.gesamtpreis,
                    )
                }
                if (anleiheDialogOffen) {
                    AnleiheDialog(
                        spiel = spiel,
                        aktuellerSpielerName = spielZustand?.zugStatus?.spieler?.wert
                            ?: spiel.spielerStringListe.firstOrNull().orEmpty(),
                        onDismiss = { anleiheDialogOffen = false },
                        onCreate = { handel ->
                            nachPasswort(listOf(handel.besitzer.name, handel.erwerber.name)) {
                                if (viewModel.erfasseAnleihenhandel(handel)) {
                                    anleiheDialogOffen = false
                                }
                            }
                        },
                    )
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
                            } else {
                                false
                            }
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
                val spielZustand = viewModel.spielZustand.collectAsState().value
                val rundenZustaende = viewModel.rundenZustaende.collectAsState().value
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
                val rundenZustaende = viewModel.rundenZustaende.collectAsState().value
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
                    aktuellerSpielerName = viewModel.spielZustand.collectAsState().value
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
            RundenwechselNacht(
                zustand = zustand,
                modifier = Modifier.fillMaxSize(),
                beiAbgeschlossen = {
                    viewModel.rundenwechselAngezeigt()
                    navController.navigate(Screen.Game.route) {
                        popUpTo(Screen.StartScreen.route) { inclusive = false }
                        launchSingleTop = true
                    }
                },
            )
        }
    }
    }
}
