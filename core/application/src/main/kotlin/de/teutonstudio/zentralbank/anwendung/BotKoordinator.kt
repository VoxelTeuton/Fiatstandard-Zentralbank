package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.SpielSchrittErgebnis
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag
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
    val handelsblatt: HandelsAngebotId? = null,
    val letzteChance: Boolean = false,
    val zumAblauf: Set<HandelsAngebotId> = emptySet(),
)

data class BotStatus(val aktiv: Boolean = false, val pausiert: Boolean = false, val meldung: String = "",
    val handelsblatt: HandelsAngebotId? = null, val letzteChance: Boolean = false,
    val manuellerZug: SpielerId? = null)

/** Ein Schritt ist einschließlich Revisionsprüfung und Fortschritt atomar zur Spielsitzung.
 * Der Aufrufer führt Schritte seriell im Hintergrund aus und speichert danach. */
class BotKoordinator(
    private val sitzung: SpielSitzung,
    strategie: BotStrategie = BotStrategie(),
    private val entscheide: (SpielZustand, SpielerId, List<SpielAktion>, Set<String>) -> BotEntscheidung? = strategie::entscheiden,
) {
    fun status(aktiv: Boolean = false): BotStatus = synchronized(sitzung) {
        val fort = sitzung.botFortschritt
        val s = sitzung.zustand
        val manuell = s.aktiverSpieler?.takeIf { id ->
            fort.pausiert && !fort.wartetAufMenschen && fort.handelsblatt == null &&
                s.ergebnis == null && s.spielabschnitt == Spielabschnitt.REGULAER && s.zugStatus?.phase == ZugPhase.Zug &&
                s.spieler.any { it.id == id && it.steuerung == SpielerSteuerung.BOT }
        }
        BotStatus(aktiv, fort.pausiert, fort.meldung, fort.handelsblatt, fort.letzteChance, manuell)
    }

    fun pause(pausiert: Boolean) = synchronized(sitzung) {
        sitzung.botFortschritt = sitzung.botFortschritt.copy(pausiert = pausiert, wartetAufMenschen = false,
            meldung = if (pausiert) "Bot-Steuerung pausiert." else "Bot-Steuerung fortgesetzt.")
    }

    fun vertragOeffnen(id: HandelsAngebotId) = synchronized(sitzung) {
        val fort = sitzung.botFortschritt
        val s = sitzung.vorschauZustand
        if (fort.handelsblatt != null || id in fort.zumAblauf) return@synchronized
        val angebot = s.handelsAngebote.singleOrNull { it.id == id && it.status == HandelsAngebotStatus.OFFEN }
            ?: return@synchronized
        if (angebot.anbieter == s.aktiverSpieler && s.mk3 &&
            s.spieler.any { it.id == angebot.anbieter && it.steuerung == SpielerSteuerung.BOT } &&
            s.spieler.any { it.id == angebot.empfaenger && it.steuerung == SpielerSteuerung.MENSCH }) {
            sitzung.botFortschritt = fort.copy(handelsblatt = id, wartetAufMenschen = true)
        }
    }

    fun zurueckstellen(id: HandelsAngebotId, verfallen: Boolean) = synchronized(sitzung) {
        val fort = sitzung.botFortschritt
        val s = sitzung.vorschauZustand
        val angebot = s.handelsAngebote.singleOrNull { it.id == id && it.status == HandelsAngebotStatus.OFFEN }
        if (angebot == null || angebot.anbieter != s.aktiverSpieler || fort.handelsblatt != id ||
            fort.letzteChance != verfallen) return@synchronized
        sitzung.botFortschritt = fort.copy(handelsblatt = null, wartetAufMenschen = false,
            letzteChance = false, zumAblauf = if (verfallen) fort.zumAblauf + id else fort.zumAblauf)
    }

    private fun letzteChance(stand: SpielZustand, bot: SpielerId, fort: BotFortschritt): Boolean {
        val offen = stand.handelsAngebote.firstOrNull { a ->
            a.anbieter == bot && a.status == HandelsAngebotStatus.OFFEN && a.id !in fort.zumAblauf &&
                a.empfaenger !in stand.ausgeschiedeneSpieler &&
                stand.spieler.any { it.id == a.empfaenger && it.steuerung == SpielerSteuerung.MENSCH }
        } ?: return false
        sitzung.botFortschritt = fort.copy(handelsblatt = offen.id, letzteChance = true,
            wartetAufMenschen = true, meldung = "Vor Zugende verfällt dieses Angebot.")
        return true
    }

    /** Nur den angezeigten Zug abschließen. Die nächste Entscheidung trifft wieder der jeweilige Spieler. */
    fun pausiertenZugBeenden(spieler: SpielerId, zugId: Long): Result<SpielSchrittErgebnis> = synchronized(sitzung) {
        runCatching {
            require(status().manuellerZug == spieler && sitzung.zustand.zugStatus?.zugId == zugId) {
                "Dieser Bot-Zug ist nicht mehr zur manuellen Bearbeitung pausiert."
            }
            val stand = sitzung.vorschauZustand
            require(!letzteChance(stand, spieler, sitzung.botFortschritt)) {
                "Bitte zuerst das offene Handelsangebot beantworten."
            }
            val schritt = sitzung.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
            pause(false)
            schritt
        }
    }

    fun schritt(interaktiv: Boolean = false): Boolean = try {
        schrittIntern(interaktiv)
    } catch (fehler: java.util.concurrent.CancellationException) {
        throw fehler
    } catch (fehler: Exception) {
        synchronized(sitzung) {
            sitzung.botFortschritt = sitzung.botFortschritt.copy(pausiert = true,
                meldung = "Bot-Steuerung angehalten: ${fehler.message ?: fehler.javaClass.simpleName}")
        }
        false
    }

    private fun schrittIntern(interaktiv: Boolean): Boolean {
        val snapshot = synchronized(sitzung) { Triple(sitzung.zustand, sitzung.revision, sitzung.botFortschritt) }
        val (basis, revision, fort) = snapshot
        if (fort.pausiert || basis.ergebnis != null || fort.handelsblatt != null) return false
        for (u in basis.kriegsurkunden) {
            val bot = basis.spieler.firstOrNull {
                it.steuerung == SpielerSteuerung.BOT && it.id !in basis.ausgeschiedeneSpieler && u.darfZeichnen(it.id)
            } ?: continue
            val ablehnen = u.offen && bot.id in u.vertrag.verlierer &&
                (bot.botProfil == BotProfil.AGGRESSIV || u.vertrag.schuldUebertragungen.any {
                    it.verlierer == bot.id && it.betrag > it.marktwertVorFrieden
                })
            val aktion = SpielAktion.KriegsurkundeBeantworten(bot.id, u.vertrag.id, u.fassung,
                ablehnen, if (ablehnen) "" else bot.botZeichen())
            return synchronized(sitzung) {
                if (revision != sitzung.revision || fort != sitzung.botFortschritt) return true
                sitzung.planungsAktionAnwenden(aktion).getOrThrow()
                true
            }
        }
        // Im Ereignisstand ist die Offerte bis zur Buchung noch offen.
        val gebunden = synchronized(sitzung) {
            sitzung.einigungen.filter { it.status == de.teutonstudio.zentralbank.fachlogik.planung.EinigungsStatus.AUSSTEHEND }
                .mapNotNull { (it.aktion as? SpielAktion.HandelsangebotAnnehmen)?.angebot }.toSet()
        }
        val offene = de.teutonstudio.zentralbank.fachlogik.auswertung.WaffenstillstandsAuswertung.offeneAngebote(basis)
        val antwort = offene.firstOrNull { angebot ->
            basis.spieler.any { it.id == angebot.an && it.steuerung == SpielerSteuerung.BOT }
        }
        if (antwort != null) {
            val auswahl = if (basis.zugStatus?.phase != ZugPhase.Prozug) {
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
            angebot.status==HandelsAngebotStatus.OFFEN && angebot.id !in gebunden && angebot.anbieter==basis.aktiverSpieler &&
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
            val vorschau = synchronized(sitzung) {
                if (revision != sitzung.revision || fort != sitzung.botFortschritt) return true
                if (eigen && sitzung.planAuswertung(bot.id)?.konflikte?.isNotEmpty() == true) {
                    sitzung.planZuruecksetzen(bot.id).getOrThrow()
                    sitzung.botFortschritt = fort.copy(ausgefuehrt = emptySet(),
                        meldung = "${bot.name}: Nach einer verbindlichen Änderung die eigene Phase neu planen.")
                    return true
                }
                if (eigen && sitzung.versorgungsbereichWaehlen()) return true
                if (eigen) sitzung.vorschauZustand else basis
            }
            val karte = vorschau.karte?.fuerPlanung()
            val stand = if (karte === vorschau.karte) vorschau else vorschau.copy(karte = karte)
            val phase = "${basis.rundenzähler}:${basis.aktiverSpieler}:${basis.zugStatus?.zugId}:${basis.zugStatus?.phase}:${basis.spielabschnitt}"
            val aktuell = if (fort.phase == phase) fort.copy(wartetAufMenschen = false)
                else fort.copy(phase = phase, schritte = 0, ausgefuehrt = emptySet(),
                    bauPlan = emptyList(), wartetAufMenschen = false, zumAblauf = emptySet())
            // Insolvenz/Sieg können bereits in der Vorschau den Spieler oder die Phase wechseln.
            // Dann muss die ursprüngliche Phase atomar gebucht werden, bevor ein weiterer Bot entscheidet.
            val phaseBeendet = eigen && basis.spielabschnitt == Spielabschnitt.REGULAER &&
                (stand.ergebnis != null || stand.aktiverSpieler != bot.id ||
                    stand.zugStatus?.zugId != basis.zugStatus?.zugId || stand.zugStatus?.phase != basis.zugStatus?.phase)
            // Angebote binden sofort Mittel im Ereignisstand. Erträge und unterschriebene
            // Verträge im Zugplan werden dagegen erst mit dem Abschluss gebucht.
            val gebucht by lazy(LazyThreadSafetyMode.NONE) { basis.frei(bot.id) }
            val geplant by lazy(LazyThreadSafetyMode.NONE) { stand.frei(bot.id) }
            fun reservierbar(aktion: SpielAktion): Boolean {
                if (!eigen || !basis.mk3 || stand.entwurf == null || aktion !is SpielAktion.HandelsangebotErstellen) return true
                fun FreierBestand.decktAngebot() =
                    (aktion.angebotenerGeldbetrag.istNull() || geld >= aktion.angebotenerGeldbetrag) &&
                        aktion.angeboteneRohstoffe.all { (art, menge) -> rohstoffe.getOrDefault(art, 0) >= menge }
                if (!geplant.decktAngebot()) return false
                val ort = stand.entwurf?.quelle ?: return gebucht.decktAngebot()
                return StandardSpielEngine(false).pruefe(basis, aktion.copy(bereich = ort)).isSuccess
            }
            val aktionen = if (phaseBeendet) listOf(
                if (basis.zugStatus?.phase == ZugPhase.Prozug) SpielAktion.ProzugAbschliessen(requireNotNull(basis.zugStatus).zugId)
                else SpielAktion.ZugBeenden) else if (eigen && stand.spielabschnitt == Spielabschnitt.RUNDE_NULL &&
                aktuell.bauPlan.firstOrNull()?.let { de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false).pruefe(stand, it).isSuccess } == true)
                listOf(aktuell.bauPlan.first()) else BotAktionsAuswahl.erlaubteAktionen(stand, bot.id).filter(::reservierbar)
            val ausserhalb = aktionen.filterNot {
                (it is SpielAktion.HandelsangebotAnnehmen && it.angebot in gebunden) ||
                    (it is SpielAktion.HandelsangebotAblehnen && it.angebot in gebunden)
            }.filter { it is SpielAktion.HandelsangebotAnnehmen || it is SpielAktion.HandelsangebotAblehnen ||
                it is SpielAktion.AnleihenangebotAnnehmen || it is SpielAktion.AnleihenangebotAblehnen ||
                it is SpielAktion.FriedensvertragAnnehmen || it is SpielAktion.WaffenstillstandAnnehmen }
                .filter { "${bot.id}:${AktionsAuswertung.aktionsSchluessel(it)}" !in aktuell.reaktionen }
            val lagerEntscheidung = if (eigen && stand.zugStatus?.phase != ZugPhase.Epizug &&
                stand.zugStatus?.prozug?.let { prozug ->
                    prozug.verwaltungsVerpflichtungen.none { it.id !in prozug.versorgteStandorte &&
                        it.id.ecke !in prozug.abgetrennteStandorte }
                } == true && aktionen.any { it is SpielAktion.LagerAktion.UeberschussBehandeln }
            ) aktionen.firstOrNull {
                it is SpielAktion.AnlageErrichten && it.anlage == FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER)
            } ?: aktionen.filterIsInstance<SpielAktion.LagerAktion.UeberschussBehandeln>().firstOrNull()
                ?.let { lagerueberschuss(stand, it) } else null
            val pflicht = if (eigen && stand.entwurf != null && aktuell.schritte < 64 && !phaseBeendet)
                BotPflichtPlaner.naechsterSchritt(basis, stand, bot.id, aktionen, aktuell.ausgefuehrt, ::reservierbar)
            else null
            val vorschlag = if (phaseBeendet) BotEntscheidung(aktionen.single(), "Abgewickelte Phase einschließlich Insolvenz verbindlich abschließen.")
            else if (pflicht != null) pflicht
            else if (lagerEntscheidung != null) BotEntscheidung(lagerEntscheidung, "Lagerüberschuss auflösen.")
            else if (eigen && aktuell.schritte >= 64) {
                aktionen.firstOrNull { it is SpielAktion.ProzugAbschliessen || it == SpielAktion.ZugBeenden }
                    ?.let { BotEntscheidung(it, "Aktionsgrenze erreicht; Phase regelgerecht abschließen.") }
            }
            else if (eigen && stand.spielabschnitt == Spielabschnitt.RUNDE_NULL && aktuell.bauPlan.firstOrNull() in aktionen)
                BotEntscheidung(aktuell.bauPlan.first(), "Geprüften Gesamtaufbau fortsetzen.", aktuell.bauPlan.drop(1))
            else entscheide(stand.copy(spieler = stand.spieler.map { it.copy(passwortHash = "") }), bot.id, if (eigen) aktionen else ausserhalb,
                if (eigen) aktuell.ausgefuehrt else emptySet())
            // Nur gedeckte freiwillige Schritte übernehmen. Die menschliche Planung darf
            // vorübergehend ins Minus gehen, die Bot-Strategie plant jeweils einen Schritt.
            val entscheidung = if (eigen && stand.entwurf != null && vorschlag != null &&
                vorschlag.aktion != SpielAktion.ZugBeenden && SpielAktion.ZugBeenden in aktionen) {
                // Die Strategie kann aus einer abgelehnten Direktanfrage zusätzlich ein Marktangebot bilden.
                val pruefaktion = when (val a = vorschlag.aktion) {
                    is SpielAktion.AnleiheEmittieren -> if (a.erwerber == KontoId.Bank) a.copy(zeichnung = bot.bankZeichnung()) else a
                    else -> a
                }
                val probe = if (!reservierbar(pruefaktion)) null else StandardSpielEngine(false)
                    .anwenden(stand, pruefaktion).getOrNull()?.zustand
                val frei = probe?.frei(bot.id)
                if (frei == null || frei.geld.istNegativ() || frei.rohstoffe.values.any { it < 0 })
                    BotEntscheidung(SpielAktion.ZugBeenden, "Die Vorräte für den Zug sind gedeckt.")
                else vorschlag
            } else vorschlag
            if (eigen && stand.entwurf != null && aktuell.schritte < 64 &&
                (entscheidung == null || entscheidung.aktion is SpielAktion.ZahlungsunfaehigkeitFeststellen)) {
                synchronized(sitzung) {
                    if (revision != sitzung.revision || fort != sitzung.botFortschritt) return true
                    if (sitzung.versorgungEntlasten(bot.id)) {
                        sitzung.botFortschritt = aktuell.copy(schritte = aktuell.schritte + 1,
                            meldung = "${bot.name}: Instandhaltung eines nicht versorgbaren Nebenstandorts für diesen Zug aussetzen.")
                        return true
                    }
                }
            }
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
                val abschluss = entscheidung.aktion == SpielAktion.ZugBeenden ||
                    entscheidung.aktion is SpielAktion.ZahlungsunfaehigkeitFeststellen ||
                    entscheidung.aktion is SpielAktion.SchuldenstrichDurchfuehren
                if (interaktiv && eigen && basis.mk3 && abschluss) {
                    if (letzteChance(stand, bot.id, aktuell)) return false
                } else if (entscheidung.aktion is SpielAktion.ZahlungsunfaehigkeitFeststellen) {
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
                val aktion = when (val a = entscheidung.aktion) {
                    is SpielAktion.AnleiheEmittieren -> if (a.erwerber == KontoId.Bank)
                        a.copy(zeichnung = bot.bankZeichnung()) else a
                    is SpielAktion.AnleiheAufstocken -> if (a.alteAnleihe in basis.bankAnleihen)
                        a.copy(zeichnung = bot.bankZeichnung()) else a
                    is SpielAktion.AnleihenangebotErstellen -> a.copy(verkaeuferZeichen = bot.botZeichen())
                    is SpielAktion.AnleihenangebotAnnehmen -> if (basis.anleihenAngebote.any {
                        it.id == a.angebot && it.verkaeuferZeichen.isNotBlank()
                    }) a.copy(kaeuferZeichen = bot.botZeichen()) else a
                    is SpielAktion.HandelsangebotErstellen -> if (basis.mk3) a.copy(kuerzel = bot.botZeichen()) else a
                    is SpielAktion.HandelsangebotAnnehmen -> if (basis.mk3) a.copy(kuerzel = bot.botZeichen()) else a
                    else -> a
                }
                val ergebnis = if (eigen) sitzung.planungsAktionAnwenden(aktion)
                    else sitzung.aktionAnwenden(aktion)
                if (ergebnis.isFailure) {
                    sitzung.botFortschritt = aktuell.copy(pausiert = true,
                        meldung = "${bot.name}: ${ergebnis.exceptionOrNull()?.message}")
                    return false
                }
                val direkt = if (interaktiv && basis.mk3 && aktion is SpielAktion.HandelsangebotErstellen &&
                    basis.spieler.any { it.id == aktion.empfaenger && it.steuerung == SpielerSteuerung.MENSCH })
                    sitzung.zustand.handelsAngebote.lastOrNull {
                        it.id.wert == basis.naechsteAngebotsNummer && it.status == HandelsAngebotStatus.OFFEN
                    }?.id else null
                val key = AktionsAuswertung.aktionsSchluessel(entscheidung.aktion)
                // Versorgung/Verarbeitung dürfen mehrfach mit unterschiedlichen verbleibenden Kontingenten auftreten.
                val wiederholbar = entscheidung.aktion is SpielAktion.VerarbeitungAusfuehren || entscheidung.aktion is SpielAktion.MitAuslandHandeln
                sitzung.botFortschritt = aktuell.copy(schritte = aktuell.schritte + if (eigen) 1 else 0,
                    handelsblatt = direkt, wartetAufMenschen = direkt != null,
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

internal fun Spieler.bankZeichnung() = AnleiheZeichnung(botZeichen(),
    AnleiheUnterschriften(botZeichen(), AnleiheUnterschriften.BANK))

/** Letzte Möglichkeit bei Rohstoffmangel ohne ausführbaren Handel oder Finanzierung.
 * Eine ausgeplante Instandhaltung entfernt auch Erträge und kann Hafenpreise ändern. */
private fun SpielSitzung.versorgungEntlasten(id: SpielerId): Boolean {
    val plan = planFuer(id) ?: return false
    val bereich = planAuswertung(id)?.verlauf?.bereiche?.firstOrNull {
        it.ende.rohstoffe.values.any { n -> n < 0 }
    } ?: return false
    val vorher = bereich.ende.rohstoffe
    val kandidaten = bereich.pflichten.filter { ort ->
        ort.typ != EckGebaeudeTyp.HAUPTBAHNHOF && ort.id.ecke !in plan.unversorgt &&
            ort.bedarf.keys.any { vorher.getOrDefault(it, 0) < 0 }
    }.sortedBy { it.typ.frachterLiegeplaetze }
    for (ort in kandidaten) {
        val auftrag = Bereichsauftrag(Bereichsauftrag.Art.AUSPLANEN, ort.id.ecke)
        val probe = SpielSitzung(zustand, planungen = planungen, einigungen = einigungen)
        if (probe.bereichAendern(id, auftrag).isFailure) continue
        val auswertung = probe.planAuswertung(id) ?: continue
        if (auswertung.konflikte.isNotEmpty() || probe.vorschauZustand.frei(id).geld.istNegativ()) continue
        val nachher = auswertung.verlauf?.bereiche?.find { it.ort == bereich.ort }?.ende?.rohstoffe ?: continue
        if (nachher.any { (r, q) -> q < minOf(0, vorher.getOrDefault(r, 0)) }) continue
        if (vorher.any { (r, q) -> q < 0 && nachher.getOrDefault(r, 0) > q })
            return bereichAendern(id, auftrag).isSuccess
    }
    return false
}
