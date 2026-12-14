package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.Serializable

@Serializable
data class BotFortschritt(
    val pausiert: Boolean = false,
    val wartetAufMenschen: Boolean = false,
    val meldung: String = "",
    val phase: String = "",
    val schritte: Int = 0,
    val ausgefuehrt: Set<String> = emptySet(),
    val reaktionen: Set<String> = emptySet(),
    val bauPlan: List<SpielAktion> = emptyList(),
)

data class BotStatus(val aktiv: Boolean = false, val pausiert: Boolean = false, val meldung: String = "")

/** Ein Schritt ist einschließlich Revisionsprüfung und Fortschritt atomar zur Spielsitzung.
 * Der Aufrufer führt Schritte seriell im Hintergrund aus und speichert danach. */
class BotKoordinator(
    private val sitzung: SpielSitzung,
    strategie: BotStrategie = BotStrategie(),
    private val entscheide: (SpielZustand, SpielerId, List<SpielAktion>, Set<String>) -> BotEntscheidung? = strategie::entscheiden,
) {
    fun pause(pausiert: Boolean) = synchronized(sitzung) {
        sitzung.botFortschritt = sitzung.botFortschritt.copy(pausiert = pausiert, wartetAufMenschen = false,
            meldung = if (pausiert) "Bot-Steuerung pausiert." else "Bot-Steuerung fortgesetzt.")
    }

    fun schritt(): Boolean = try {
        schrittIntern()
    } catch (fehler: java.util.concurrent.CancellationException) {
        throw fehler
    } catch (fehler: Exception) {
        synchronized(sitzung) {
            sitzung.botFortschritt = sitzung.botFortschritt.copy(pausiert = true,
                meldung = "Bot-Steuerung angehalten: ${fehler.message ?: fehler.javaClass.simpleName}")
        }
        false
    }

    private fun schrittIntern(): Boolean {
        val snapshot = synchronized(sitzung) { Triple(sitzung.zustand, sitzung.revision, sitzung.botFortschritt) }
        val (basis, revision, fort) = snapshot
        if (fort.pausiert || basis.ergebnis != null) return false
        val offene = de.teutonstudio.zentralbank.fachlogik.auswertung.WaffenstillstandsAuswertung.offeneAngebote(basis)
        val antwort = offene.firstOrNull { angebot ->
            basis.spieler.any { it.id == angebot.an && it.steuerung == SpielerSteuerung.BOT }
        }
        if (antwort != null) {
            val auswahl = if (basis.zugStatus?.phase == ZugPhase.Epizug) {
                listOf(antwort.annehmen(), antwort.ablehnen())
            } else listOf(antwort.ablehnen())
            val vorzug = entscheide(basis.copy(spieler = basis.spieler.map { it.copy(passwortHash = "") }),
                antwort.an, auswahl, emptySet())
            val entscheidung = vorzug?.aktion?.takeIf { it in auswahl } ?: antwort.ablehnen()
            return synchronized(sitzung) {
                if (revision != sitzung.revision || fort != sitzung.botFortschritt) return true
                sitzung.aktionAnwenden(entscheidung).getOrThrow()
                sitzung.botFortschritt = fort.copy(
                    meldung = vorzug?.begruendung ?: "Der Bot lehnt das Waffenstillstandsangebot ab.",
                )
                true
            }
        }
        if (offene.isNotEmpty() && basis.spieler.any { it.id == basis.aktiverSpieler && it.steuerung == SpielerSteuerung.BOT }) {
            return synchronized(sitzung) {
                if (revision != sitzung.revision || fort != sitzung.botFortschritt) return true
                sitzung.botFortschritt = fort.copy(
                    pausiert = false,
                    wartetAufMenschen = true,
                    meldung = "Der Bot wartet auf die Antwort auf ein Waffenstillstandsangebot.",
                )
                false
            }
        }
        fun offeneAntwort(bot: Spieler): Boolean = bot.id!=basis.aktiverSpieler && basis.handelsAngebote.any { angebot ->
            angebot.status==HandelsAngebotStatus.OFFEN && angebot.anbieter==basis.aktiverSpieler &&
                (angebot.empfaenger==null || angebot.empfaenger==bot.id) &&
                listOf(SpielAktion.HandelsangebotAnnehmen(bot.id,angebot.id),SpielAktion.HandelsangebotAblehnen(bot.id,angebot.id))
                    .none { "${bot.id}:${AktionsAuswertung.aktionsSchluessel(it)}" in fort.reaktionen }
        }
        val bots = basis.spieler.filter { it.steuerung == SpielerSteuerung.BOT && it.id !in basis.ausgeschiedeneSpieler }
            .sortedWith(compareBy<Spieler> { if(offeneAntwort(it)) 0 else if(it.id==basis.aktiverSpieler) 1 else 2 }.thenBy { it.id.wert })
        for (bot in bots) {
            if (bot.botStrategieVersion != 1) {
                return synchronized(sitzung) {
                    if (revision != sitzung.revision || fort != sitzung.botFortschritt) return true
                    sitzung.botFortschritt = fort.copy(pausiert = true, meldung = "Unbekannte Bot-Strategieversion ${bot.botStrategieVersion}.")
                    false
                }
            }
            val eigen = basis.aktiverSpieler == bot.id
            val stand = synchronized(sitzung) {
                if (revision != sitzung.revision || fort != sitzung.botFortschritt) return true
                if (eigen && sitzung.planAuswertung(bot.id)?.konflikte?.isNotEmpty() == true) {
                    sitzung.planZuruecksetzen(bot.id).getOrThrow()
                    sitzung.botFortschritt = fort.copy(ausgefuehrt = emptySet(),
                        meldung = "${bot.name}: Nach einer verbindlichen Änderung die eigene Phase neu planen.")
                    return true
                }
                if (eigen) sitzung.vorschauZustand else basis
            }
            val phase = "${basis.rundenzähler}:${basis.aktiverSpieler}:${basis.zugStatus?.zugId}:${basis.zugStatus?.phase}:${basis.spielabschnitt}"
            val aktuell = if (fort.phase == phase) fort.copy(wartetAufMenschen = false)
                else fort.copy(phase = phase, schritte = 0, ausgefuehrt = emptySet(),
                    bauPlan = emptyList(), wartetAufMenschen = false)
            // Insolvenz/Sieg können bereits in der Vorschau den Spieler oder die Phase wechseln.
            // Dann muss die ursprüngliche Phase atomar gebucht werden, bevor ein weiterer Bot entscheidet.
            val phaseBeendet = eigen && basis.spielabschnitt == Spielabschnitt.REGULAER &&
                (stand.ergebnis != null || stand.aktiverSpieler != bot.id ||
                    stand.zugStatus?.zugId != basis.zugStatus?.zugId || stand.zugStatus?.phase != basis.zugStatus?.phase)
            val aktionen = if (phaseBeendet) listOf(
                if (basis.zugStatus?.phase == ZugPhase.Prozug) SpielAktion.ProzugAbschliessen(requireNotNull(basis.zugStatus).zugId)
                else SpielAktion.ZugBeenden) else if (eigen && stand.spielabschnitt == Spielabschnitt.RUNDE_NULL &&
                aktuell.bauPlan.firstOrNull()?.let { de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false).pruefe(stand, it).isSuccess } == true)
                listOf(aktuell.bauPlan.first()) else BotAktionsAuswahl.erlaubteAktionen(stand, bot.id)
            val ausserhalb = aktionen.filter { it is SpielAktion.HandelsangebotAnnehmen || it is SpielAktion.HandelsangebotAblehnen ||
                it is SpielAktion.AnleihenangebotAnnehmen || it is SpielAktion.AnleihenangebotAblehnen ||
                it is SpielAktion.FriedensvertragAnnehmen || it is SpielAktion.WaffenstillstandAnnehmen }
                .filter { "${bot.id}:${AktionsAuswertung.aktionsSchluessel(it)}" !in aktuell.reaktionen }
            val lagerEntscheidung = if (eigen && stand.zugStatus?.phase == ZugPhase.Prozug &&
                stand.zugStatus?.prozug?.let { prozug ->
                    prozug.verwaltungsVerpflichtungen.none { it.id !in prozug.versorgteStandorte &&
                        it.id.ecke !in prozug.abgetrennteStandorte }
                } == true && aktionen.any { it is SpielAktion.LagerAktion.UeberschussBehandeln }
            ) aktionen.firstOrNull {
                it is SpielAktion.AnlageErrichten && it.anlage == FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER)
            } ?: aktionen.firstOrNull { it is SpielAktion.LagerAktion.UeberschussBehandeln } else null
            val entscheidung = if (phaseBeendet) BotEntscheidung(aktionen.single(), "Abgewickelte Phase einschließlich Insolvenz verbindlich abschließen.")
            else if (lagerEntscheidung != null) BotEntscheidung(lagerEntscheidung, "Lagerüberschuss auflösen.")
            else if (eigen && aktuell.schritte >= 64) {
                aktionen.firstOrNull { it is SpielAktion.ProzugAbschliessen || it == SpielAktion.ZugBeenden }
                    ?.let { BotEntscheidung(it, "Aktionsgrenze erreicht; Phase regelgerecht abschließen.") }
            }
            else if (eigen && stand.spielabschnitt == Spielabschnitt.RUNDE_NULL && aktuell.bauPlan.firstOrNull() in aktionen)
                BotEntscheidung(aktuell.bauPlan.first(), "Geprüften Gesamtaufbau fortsetzen.", aktuell.bauPlan.drop(1))
            else entscheide(stand.copy(spieler = stand.spieler.map { it.copy(passwortHash = "") }), bot.id, if (eigen) aktionen else ausserhalb,
                if (eigen) aktuell.ausgefuehrt else emptySet())
            if (entscheidung == null) {
                if (eigen) {
                    return synchronized(sitzung) {
                        if (revision != sitzung.revision || fort != sitzung.botFortschritt) return true
                        sitzung.botFortschritt = aktuell.copy(pausiert = true,
                            meldung = "${bot.name}: Kein sicherer Fortschritt möglich; Bot pausiert. ${aktuell.meldung}")
                        false
                    }
                }
                continue
            }
            return synchronized(sitzung) {
                if (revision != sitzung.revision || fort != sitzung.botFortschritt) return true
                if (entscheidung.aktion is SpielAktion.ZahlungsunfaehigkeitFeststellen) {
                    val menschen = basis.spieler.filter { it.steuerung == SpielerSteuerung.MENSCH && it.id !in basis.ausgeschiedeneSpieler }
                    val offeneAntwort = basis.handelsAngebote.filter { it.anbieter == bot.id && it.status == HandelsAngebotStatus.OFFEN }
                        .any { angebot -> menschen.any { mensch ->
                            (angebot.empfaenger == null || angebot.empfaenger == mensch.id) &&
                                de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false)
                                    .pruefe(basis, SpielAktion.HandelsangebotAnnehmen(mensch.id, angebot.id)).isSuccess
                        } }
                    if (offeneAntwort) {
                        sitzung.botFortschritt = aktuell.copy(pausiert = true, wartetAufMenschen = true,
                            meldung = "${bot.name}: Bitte offene Handelsangebote beantworten, bevor ich Zahlungsunfähigkeit feststelle.")
                        return false
                    }
                }
                val ergebnis = if (eigen) sitzung.planungsAktionAnwenden(entscheidung.aktion)
                    else sitzung.aktionAnwenden(entscheidung.aktion)
                if (ergebnis.isFailure) {
                    sitzung.botFortschritt = aktuell.copy(pausiert = true,
                        meldung = "${bot.name}: ${ergebnis.exceptionOrNull()?.message}")
                    return false
                }
                val key = AktionsAuswertung.aktionsSchluessel(entscheidung.aktion)
                // Versorgung/Verarbeitung dürfen mehrfach mit unterschiedlichen verbleibenden Kontingenten auftreten.
                val wiederholbar = entscheidung.aktion is SpielAktion.VerarbeitungAusfuehren || entscheidung.aktion is SpielAktion.MitAuslandHandeln
                sitzung.botFortschritt = aktuell.copy(schritte = aktuell.schritte + if (eigen) 1 else 0,
                    meldung = "${bot.name}: ${entscheidung.begruendung}",
                    bauPlan = if (eigen) entscheidung.folgePlan else aktuell.bauPlan,
                    ausgefuehrt = if (eigen && !wiederholbar) aktuell.ausgefuehrt + key else aktuell.ausgefuehrt,
                    reaktionen = if (!eigen) aktuell.reaktionen + "${bot.id}:$key" else aktuell.reaktionen)
                true
            }
        }
        return false
    }
}
