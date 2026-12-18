package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.anwendung.BotHandelsergebnis
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotId
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.spielbrett.Bauzustand
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitId
import de.teutonstudio.zentralbank.schnittstelle.domain.SpielUebersichtZustand
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsMenueZustand
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsBereich
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsMenueNavigationZiel
import de.teutonstudio.zentralbank.spielui.SpielUiSitzung
import de.teutonstudio.zentralbank.spielui.SpielEventArbeitsbereich
import kotlinx.coroutines.CoroutineScope
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerStil
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Android-Lifecycle-Fassade. Fachaktionen und Sitzungszustand liegen im Application-Layer;
 * verbleibende Tabellen-/Legacy-Synchronisierung ist in [LegacySpielKoordinator] isoliert.
 */
class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val koordinator = LegacySpielKoordinator(application, viewModelScope)

    private data class Bauphase(
        val partie: Spiel?, val spieler: SpielerId?, val zug: Long?, val phase: ZugPhase?, val abschnitt: Spielabschnitt,
    )

    private var bauphase: Bauphase? = null
    private var entwurf = Bauzustand()

    internal fun bauzustand(stand: SpielZustand): Bauzustand {
        val schluessel = Bauphase(aktuellesSpielOderNull, stand.aktiverSpieler, stand.zugStatus?.zugId,
            stand.zugStatus?.phase, stand.spielabschnitt)
        if (bauphase != schluessel) {
            bauphase = schluessel
            entwurf = Bauzustand()
        }
        return entwurf
    }

    val spielstaende: StateFlow<List<SpielstandUebersicht>> = koordinator.spielstaende
    val spielZustand: StateFlow<SpielZustand?> = koordinator.spielZustand
    val rundenZustaende: StateFlow<List<SpielZustand>> = koordinator.rundenZustaende
    val spielUebersicht: StateFlow<SpielUebersichtZustand?> = koordinator.spielUebersicht
    val rundenwechselAnzeige: StateFlow<SpielZustand?> = koordinator.rundenwechselAnzeige
    val spielFehler: SharedFlow<String> = koordinator.spielFehler

    val aktionsMenueZustand: StateFlow<AktionsMenueZustand?> = koordinator.aktionsMenueZustand
    val aktionsMenueNavigation: StateFlow<AktionsMenueNavigationZiel?> = koordinator.aktionsMenueNavigation
    val botStatus = koordinator.botStatus
    val spielstartLaeuft = koordinator.spielstartLaeuft
    fun alleinWeiterspielen() = koordinator.alleinWeiterspielen()
    fun spielNeuStarten(id: Long, nachErstellen: () -> Unit) = koordinator.spielNeuStarten(id, nachErstellen)
    fun erstelleSchnellspiel(nachErstellen: () -> Unit) = koordinator.erstelleSchnellspiel(nachErstellen)
    fun botVertragOeffnen(id: HandelsAngebotId) = koordinator.botVertragOeffnen(id)
    fun botSpaeter(id: HandelsAngebotId, verfallen: Boolean) = koordinator.botSpaeter(id, verfallen)
    fun bauangeboteEinholen(ich: SpielerId, fehlende: Map<Rohstoff, Int>) =
        koordinator.bauangeboteEinholen(ich, fehlende)

    fun botAngeboteEinholen(ich: SpielerId, ware: Rohstoff, menge: Int, kauf: Boolean) =
        koordinator.botAngeboteEinholen(ich, ware, menge, kauf)

    fun botVerhandeln(aktion: SpielAktion, fertig: (BotHandelsergebnis?) -> Unit) = koordinator.botVerhandeln(aktion, fertig)
    fun botPause(pausiert: Boolean) = koordinator.botPause(pausiert)
    fun pausiertenZugBeenden(spieler: SpielerId, zugId: Long) = koordinator.pausiertenZugBeenden(spieler, zugId)

    val phasenPlan = koordinator.phasenPlan
    val phasenRohstoffBestand = koordinator.phasenRohstoffBestand
    val planVerlauf = koordinator.planVerlauf
    val planKonflikte = koordinator.planKonflikte
    fun planEintragAendern(id: String, ersatz: de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion? = null) = koordinator.planEintragAendern(id, ersatz)
    fun planLegacyPreisAendern(id: String, preis: de.teutonstudio.zentralbank.fachlogik.modell.Geld) = koordinator.planLegacyPreisAendern(id, preis)
    fun bereichAendern(auftrag: de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag) = koordinator.bereichAendern(auftrag)
    fun planZuruecksetzen() = koordinator.planZuruecksetzen()
    suspend fun planAlternativen(id: String) = koordinator.planAlternativen(id)

    val eventArbeitsbereich: StateFlow<SpielEventArbeitsbereich> = koordinator.eventArbeitsbereich
    val eventArbeitsbereichFehler: StateFlow<String?> = koordinator.eventArbeitsbereichFehler

    val aktuellesSpielOderNull: Spiel?
        get() = koordinator.aktuellesSpielOderNull

    fun spielUiSitzung(uiScope: CoroutineScope): SpielUiSitzung = koordinator.spielUiSitzung(uiScope)

    fun bankzinsen() = koordinator.bankzinsen()
    fun bestaetigterProzug() = koordinator.bestaetigterProzug()

    fun aktionAnwenden(aktion: SpielAktion) = koordinator.aktionAnwenden(aktion)
    fun erfasseMarktangebot(angebot: SpielAktion.HandelsangebotErstellen, gegenzeichnung: String?) =
        koordinator.erfasseMarktangebot(angebot, gegenzeichnung)
    fun kartenEreignisAnwenden(ereignis: SpielEreignis) =
        koordinator.kartenEreignisAnwenden(ereignis)
    fun meldeSpielFehler(meldung: String) = koordinator.meldeSpielFehler(meldung)
    fun passwortGeschuetzteSpieler(namen: Collection<String>): List<String> =
        koordinator.passwortGeschuetzteSpieler(namen)
    fun pruefeSpielerPasswoerter(passwoerter: Map<String, String>): Boolean =
        koordinator.pruefeSpielerPasswoerter(passwoerter)
    fun spielstandBeenden(nachBeenden: () -> Unit, beiFehler: () -> Unit = {}) =
        koordinator.spielstandBeenden(nachBeenden, beiFehler)

    fun aktionsMenueOeffnen() = koordinator.aktionsMenueOeffnen()
    fun aktionsMenueSchliessen() = koordinator.aktionsMenueSchliessen()
    fun aktionsBereichAuswaehlen(bereich: AktionsBereich) = koordinator.aktionsBereichAuswaehlen(bereich)
    fun aktionsEintragAuswaehlen(id: String) = koordinator.aktionsEintragAuswaehlen(id)
    fun aktionsMenueBestaetigen(): Boolean = koordinator.aktionsMenueBestaetigen()
    fun aktionsMenueAbbrechen() = koordinator.aktionsMenueAbbrechen()
    fun aktionsMenueErneutVersuchen() = koordinator.aktionsMenueErneutVersuchen()
    fun aktionsMenueKiStilSetzen(stil: SpielerStil) = koordinator.aktionsMenueKiStilSetzen(stil)
    fun aktionsMenueNavigationVerbrauchen() = koordinator.aktionsMenueNavigationVerbrauchen()
    fun eventArbeitsbereichSpeichern(arbeitsbereich: SpielEventArbeitsbereich) =
        koordinator.eventArbeitsbereichSpeichern(arbeitsbereich)
    fun eventArbeitsbereichZuruecksetzen() = koordinator.eventArbeitsbereichZuruecksetzen()

    fun baueMitAuslandseinkauf(
        bauEreignis: SpielEreignis,
        fehlendeRohstoffe: Map<Rohstoff, Int>,
    ): Boolean = koordinator.baueMitAuslandseinkauf(bauEreignis, fehlendeRohstoffe)

    fun baueBauplanMitAuslandseinkauf(
        bauEreignisse: List<List<SpielEreignis>>,
        fehlendeRohstoffe: Map<Rohstoff, Int>,
    ): Boolean = koordinator.baueBauplanMitAuslandseinkauf(bauEreignisse, fehlendeRohstoffe)

    fun bauplanAnwenden(ereignisse: List<List<SpielEreignis>>): Boolean =
        koordinator.bauplanAnwenden(ereignisse)

    fun ereignisRueckgaengig() = koordinator.ereignisRueckgaengig()
    fun ereignisWiederholen() = koordinator.ereignisWiederholen()
    fun prozugAbschliessen() = koordinator.prozugAbschliessen()
    fun prozugVarianteAnwenden(
        schritte: List<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.ProzugVariantenSchritt>,
    ) = koordinator.prozugVarianteAnwenden(schritte)
    fun verarbeitungAusfuehren(feld: KartenFeld, laeufe: Int, zutat: Rohstoff? = null) =
        koordinator.verarbeitungAusfuehren(feld, laeufe, zutat)
    fun verwaltungsstandortVersorgen(ecke: KartenEcke) =
        koordinator.verwaltungsstandortVersorgen(ecke)
    fun verbindlichkeitBegleichen(verbindlichkeit: VerbindlichkeitId) =
        koordinator.verbindlichkeitBegleichen(verbindlichkeit)
    fun beendeZug() = koordinator.beendeZug()
    fun rundenwechselAngezeigt() = koordinator.rundenwechselAngezeigt()
    fun aktualisiereWarenkorb(warenkorb: Map<Rohstoffe, Int>) =
        koordinator.aktualisiereWarenkorb(warenkorb)
    fun erfasseRohstoffhandel(handel: RohstoffHandel, zeichnungen: Map<String, String> = emptyMap()): Boolean =
        koordinator.erfasseRohstoffhandel(handel, zeichnungen)
    fun emittiereAnleihe(handel: Anleihenhandel): Boolean = koordinator.emittiereAnleihe(handel)
    fun anleiheUebertragen(ereignis: SpielEreignis): Boolean = koordinator.anleiheUebertragen(ereignis)
    fun erfasseAnleihenhandel(handel: Anleihenhandel): Boolean =
        koordinator.erfasseAnleihenhandel(handel)
    fun erstelleSpiel(spiel: Spiel, beiErgebnis: (Boolean) -> Unit) =
        koordinator.erstelleSpiel(spiel, beiErgebnis)
    fun kriegErklaeren(aggressor: String, verteidiger: String) =
        koordinator.kriegErklaeren(aggressor, verteidiger)
    fun friedenSchliessen(spielerA: String, spielerB: String) =
        koordinator.friedenSchliessen(spielerA, spielerB)

    val vernichteSpiel: (Long) -> Unit = koordinator.vernichteSpiel
    val ladeSpiel: (Long, () -> Unit) -> Unit = koordinator.ladeSpiel

    class GameViewModelFactory(
        private val application: Application,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(GameViewModel::class.java)) {
                return GameViewModel(application) as T
            }
            throw IllegalArgumentException("Unbekannte ViewModel-Klasse: ${modelClass.name}")
        }
    }
}
