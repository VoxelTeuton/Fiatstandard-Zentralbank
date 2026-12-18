package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import org.junit.Assert.*
import org.junit.Test

class BotLangzeitPartieTest {
    private fun start(): SpielZustand {
        val text = requireNotNull(javaClass.getResource("/bot/begrenzte-vorkommen.json")).readText()
        val basis = Json { classDiscriminator = "art"; ignoreUnknownKeys = true }.decodeFromString<SpielZustand>(text)
        return basis.copy(rundeNullRestbestand = basis.rundeNullRestbestand?.mapValues { (_, rest) ->
            rest + (BauteilTyp.SCHREINER to 1)
        }, spieler = basis.spieler.mapIndexed { i, p ->
            p.copy(steuerung = SpielerSteuerung.BOT, botProfil = BotProfil.entries[i % BotProfil.entries.size])
        })
    }

    @Test fun letzteZiegelSichernZuerstEigeneNachproduktionBeiAllenProfilen() {
        val sitzung = SpielSitzung(start())
        val bots = BotKoordinator(sitzung)
        var schritte = 0
        while (sitzung.vorschauZustand.zugStatus?.phase != ZugPhase.Epizug && schritte++ < 60)
            assertTrue(sitzung.botFortschritt.meldung, bots.schritt())
        val basis = sitzung.vorschauZustand
        val id = requireNotNull(basis.aktiverSpieler)
        assertEquals(ZugPhase.Epizug, basis.zugStatus!!.phase)
        for (profil in BotProfil.entries) {
            val s = basis.copy(spieler = basis.spieler.map { if (it.id == id) it.copy(botProfil = profil) else it })
            val aktionen = BotAktionsAuswahl.erlaubteAktionen(s, id)
            val entscheidung = requireNotNull(BotStrategie().entscheiden(s, id, aktionen))
            assertTrue(entscheidung.begruendung, entscheidung.aktion is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten)
            val bau = entscheidung.aktion as de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten
            assertEquals(FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER), bau.anlage)
            assertTrue(entscheidung.begruendung.contains("Nachproduktion"))
            val nachBau = de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false).anwenden(s, bau).getOrThrow().zustand
            val gebaut = nachBau.copy(spieler = nachBau.spieler.map { if (it.id == id)
                it.copy(rohstoffe = s.spieler.single { p -> p.id == id }.rohstoffe) else it })
            val fertig = BotBauPlaner(gebaut, gebaut.spieler.single { it.id == id })
            val nochmal = BotAktionsAuswahl.erlaubteAktionen(gebaut, id)
                .filterIsInstance<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten>()
            assertTrue(nochmal.any { it.anlage == FeldAnlage.Wirtschaftsregion(BauteilTyp.ZIEGELBRENNER) })
            assertTrue(nochmal.all { fertig.bewerten(it)?.second?.contains("Nachproduktion") != true })
            val knapp = s.copy(spieler = s.spieler.map { if (it.id == id) it.copy(rohstoffe = it.rohstoffe + (Rohstoff.NAHRUNG to 4)) else it })
            val wert = BotBauPlaner(knapp, knapp.spieler.single { it.id == id }).bewerten(bau)
            assertFalse(wert?.second?.contains("Nachproduktion") == true)
            val ohneLehm = s.copy(spieler = s.spieler.map { if (it.id == id) it.copy(rohstoffe = it.rohstoffe + (Rohstoff.LEHM to 0)) else it })
            // Nachwuchslehm aus der Mine zählt weiterhin als realer Nachschub.
            val ohneMine = ohneLehm.copy(karte = ohneLehm.karte!!.copy(belegung = ohneLehm.karte!!.belegung.copy(
                felder = ohneLehm.karte!!.belegung.felder.filterNot { it.anlage == FeldAnlage.Wirtschaftsregion(BauteilTyp.LEHMINE) })))
            assertNull(BotBauPlaner(ohneMine, ohneMine.spieler.single { it.id == id }).bewerten(bau))
        }
    }

    @Test fun tabletKarteMitDreiProfilenWirdUeberDenAufbauHinausGespielt() = spiele(start(), true)

    @Test fun vertauschteProfileSpielenDieGleicheKarteOhneTechnischePause() {
        val s = start()
        for (versatz in 1..2) {
            println("BOT_PROFILVERSATZ wert=$versatz")
            spiele(s.copy(spieler = s.spieler.mapIndexed { i,p ->
                p.copy(botProfil = BotProfil.entries[(i+versatz) % BotProfil.entries.size]) }), true)
        }
    }

    @Test fun laengerePartieMitAuffaelligerLiquiditaetsverschiebung() {
        val s = start()
        spiele(s.copy(spieler = s.spieler.mapIndexed { i,p ->
            p.copy(botProfil = BotProfil.entries[(i+2) % BotProfil.entries.size]) }), true, 24)
    }

    @Test fun sechsVorgegebeneAnlagenWerdenMitDreiProfilenWeitergespielt() {
        val s = start()
        val ausstattung = mapOf(BauteilTyp.HAUPTBAHNHOF to 1, BauteilTyp.BAHNHOF to 1,
            BauteilTyp.EISENBAHNLINIE to 6, BauteilTyp.VIEHHOF to 1, BauteilTyp.LEHMINE to 1,
            BauteilTyp.FOERSTER to 1, BauteilTyp.BOHRTURM to 1, BauteilTyp.KOHLEMINE to 1, BauteilTyp.EISENMINE to 1)
        spiele(s.copy(rundeNullRestbestand = s.spieler.associate { it.id to ausstattung }), false)
    }

    @Test fun teilweiseGedeckteVersorgungBeruecksichtigtDenVerbleibendenVorrat() {
        // Diese Bewertungsprüfung braucht in beiden Varianten noch freie Bauplätze.
        // Eine laufende Partie kann sie inzwischen schon vor Runde vier bebauen.
        val id=SpielerId("bot")
        val hex=KartenHexagon(radius=5)
        val hbf=KartenEcke(0,0)
        val felder=angrenzendeFelder(hbf).take(2)
        val basis=SpielZustand(spieler=listOf(Spieler(id,"Bot",steuerung=SpielerSteuerung.BOT,
            rohstoffe=mapOf(Rohstoff.BRETTER to 10,Rohstoff.ZIEGEL to 10,Rohstoff.STAHL to 3)),Spieler(SpielerId("mensch"),"Mensch")),
            rundenzähler=4,aktiverSpieler=id,zugStatus=ZugStatus(1,id,ZugPhase.Epizug,ProzugStatus(begonnen=true,erfolgreichAbgeschlossen=true)),
            karte=Spielkarte(formatVersion=3,id="versorgungsdruck",name="Versorgungsdruck",hexagon=hex,
                gelaendefelder=hex.felder().map { GelaendeFeld(it,GelaendeTyp.EBENE) },
                belegung=KartenBelegung(ecken=listOf(EckBelegung(hbf,EckGebaeudeTyp.HAUPTBAHNHOF,id),
                    EckBelegung(KartenEcke(6,0),EckGebaeudeTyp.BAHNHOF,id)),
                    kanten=(0..2).map { KantenBelegung(KartenKante.zwischen(KartenEcke(it*2,0),KartenEcke((it+1)*2,0))) },
                    felder=felder.zip(listOf(BauteilTyp.VIEHHOF,BauteilTyp.KOHLEMINE)).map { (f,t) -> FeldBelegung(f,FeldAnlage.Wirtschaftsregion(t)) })))
        assertEquals(3,KartenAuswertung.abbauErtrag(basis.karte!!,id)[Rohstoff.NAHRUNG])
        assertEquals(3,KartenAuswertung.abbauErtrag(basis.karte!!,id)[Rohstoff.KOHLE])
        for ((kohle, nahrung, erwartet) in listOf(
            Triple(4, 100, BauteilTyp.KOHLEMINE), Triple(100, 8, BauteilTyp.VIEHHOF))) {
            val s = basis.copy(spieler = basis.spieler.map { if (it.id == id)
                it.copy(rohstoffe = it.rohstoffe + mapOf(Rohstoff.KOHLE to kohle, Rohstoff.NAHRUNG to nahrung)) else it })
            val p = s.spieler.single { it.id == id }
            val planer = BotBauPlaner(s,p)
            val erlaubt = BotAktionsAuswahl.erlaubteAktionen(s,id)
            val kohleBau = erlaubt.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten>()
                .filter { it.anlage == FeldAnlage.Wirtschaftsregion(BauteilTyp.KOHLEMINE) }
            val nahrungsBau = erlaubt.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten>()
                .filter { it.anlage == FeldAnlage.Wirtschaftsregion(BauteilTyp.VIEHHOF) }
            assertTrue(kohleBau.isNotEmpty()); assertTrue(nahrungsBau.isNotEmpty())
            val k = kohleBau.mapNotNull { planer.bewerten(it)?.first }.max()
            val n = nahrungsBau.mapNotNull { planer.bewerten(it)?.first }.max()
            assertTrue("Vorräte Kohle=$kohle Nahrung=$nahrung: Kohlewert=$k Nahrungswert=$n",
                if (erwartet == BauteilTyp.KOHLEMINE) k > n else n > k)
            val entscheidung = requireNotNull(BotStrategie().entscheiden(s,id,erlaubt))
            val bau = entscheidung.aktion as de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten
            assertEquals(FeldAnlage.Wirtschaftsregion(erwartet),bau.anlage)
            de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false).anwenden(s,bau).getOrThrow()
        }
    }

    @Test fun kohleNaheStartkandidatenWerdenAlsVollstaendigeAufstellungAnalysiert() {
        val s = start()
        val id = requireNotNull(s.aktiverSpieler)
        val p = s.spieler.single { it.id == id }
        val k = s.karte!!
        val kohle = k.landNachPosition.keys.filter { k.vorkommenAn(it) == VorkommensArt.KOHLE }
        val erlaubt = BotAktionsAuswahl.erlaubteAktionen(s,id)
        val kandidaten = erlaubt.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.HauptbahnhofPlatzieren>()
            .filter { a -> KartenAuswertung.felderImEinzugsgebiet(k,a.ecke,3).any { it in kohle } }
        var vollstaendig = 0
        for (a in kandidaten) {
            val plan = BotStartPlaner().planen(s,p,erlaubt.filter { it !is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.HauptbahnhofPlatzieren || it == a })
            if (plan != null) {
                vollstaendig++
                println("BOT_KOHLENAHER_START ecke=${a.ecke} schritte=${plan.folgePlan.size+1} ${plan.begruendung}")
            }
        }
        println("BOT_KOHLENAHER_START kandidaten=${kandidaten.size} vollstaendig=$vollstaendig")
        assertTrue(kandidaten.isNotEmpty())
    }

    @Test fun lehmNaheStartaufstellungenWerdenVollstaendigNachgespielt() {
        val basis=start()
        val engine=de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false)
        for(id in basis.spieler.map { it.id }) {
            val s=basis.copy(aktiverSpieler=id,zugStatus=basis.zugStatus?.copy(spieler=id))
            val k=s.karte!!
            val erlaubt=BotAktionsAuswahl.erlaubteAktionen(s,id)
            val kandidaten=erlaubt.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.HauptbahnhofPlatzieren>()
                .filter { a -> KartenAuswertung.felderImEinzugsgebiet(k,a.ecke,3).any { k.vorkommenAn(it)==VorkommensArt.LEHM } }.take(12)
            var vollstaendig=0
            for(a in kandidaten) {
                val plan=BotStartPlaner().planen(s,s.spieler.single { it.id==id },erlaubt.filter {
                    it !is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.HauptbahnhofPlatzieren || it==a }) ?: continue
                var probe=s
                for(schritt in listOf(plan.aktion)+plan.folgePlan) probe=engine.anwenden(probe,schritt).getOrThrow().zustand
                assertTrue(probe.rundeNullRestbestand?.get(id).orEmpty().values.all { it==0 })
                vollstaendig++
                println("BOT_LEHMSTART id=$id ecke=${a.ecke} ertrag=${KartenAuswertung.abbauErtrag(probe.karte!!,id)} schritte=${plan.folgePlan.size+1}")
            }
            println("BOT_LEHMSTART_SUMME id=$id kandidaten=${kandidaten.size} vollstaendig=$vollstaendig")
            assertTrue("Die Kontrollkarte muss eine legale lehmnahe Aufstellung anbieten",vollstaendig>0)
        }
    }

    @Test fun lehmnaherErsterSpielerWirdAlsExpliziteStartvarianteWeitergespielt() {
        val s=start()
        val erster=s.spieler.first().id
        val sitzung=SpielSitzung(s)
        val strategie=BotStrategie()
        val bots=BotKoordinator(sitzung,entscheide={ stand,id,aktionen,ausgeschlossen ->
            val auswahl=if(stand.spielabschnitt==Spielabschnitt.RUNDE_NULL && id==erster &&
                aktionen.any { it is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.HauptbahnhofPlatzieren })
                aktionen.filter { a -> a !is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.HauptbahnhofPlatzieren ||
                    KartenAuswertung.felderImEinzugsgebiet(stand.karte!!,a.ecke,3).any { stand.karte!!.vorkommenAn(it)==VorkommensArt.LEHM } }
                else aktionen
            strategie.entscheiden(stand,id,auswahl,ausgeschlossen)?.also { e ->
                if(stand.spielabschnitt==Spielabschnitt.REGULAER && stand.zugStatus?.phase==ZugPhase.Epizug &&
                    (e.aktion is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten || e.aktion==de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.ZugBeenden)) {
                    val p=stand.spieler.single { it.id==id }
                    val planer=BotBauPlaner(stand,p)
                    val bauen=auswahl.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten>()
                    println("BOT_KOHLEAUFBAU runde=${stand.rundenzähler} id=$id bestand=${p.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(stand.karte!!,id,stand.konflikte)} bewertet=${bauen.mapNotNull { a -> planer.bewerten(a)?.let { a.anlage to it.first } }.groupBy({it.first},{it.second}).mapValues { it.value.max() }} aktion=${e.aktion}")
                }
                if(id==erster && stand.spielabschnitt==Spielabschnitt.REGULAER) {
                    val p=stand.spieler.single { it.id==id }
                    println("BOT_LEHMRETTUNG runde=${stand.rundenzähler} phase=${stand.zugStatus?.phase} konto=${p.geldkonto} bestand=${p.rohstoffe} aktion=${e.aktion}")
                    if(e.aktion is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.ZahlungsunfaehigkeitFeststellen)
                        for(ziel in stand.spieler) println("BOT_LEHMRETTUNG_PARTNER id=${ziel.id} bestand=${ziel.rohstoffe} reserve=${strategie.reserve(stand,ziel.id)}")
                }
            }
        })
        var schritte=0
        while(sitzung.zustand.rundenzähler<12 && sitzung.zustand.ergebnis==null && schritte++<700)
            assertTrue(sitzung.botFortschritt.meldung,bots.schritt())
        val ende=sitzung.zustand
        println("BOT_LEHMVARIANTE schritte=$schritte runde=${ende.rundenzähler} ergebnis=${ende.ergebnis} anlagen=${ende.karte!!.belegung.felder.size}")
        for(p in ende.spieler) println("BOT_LEHMVARIANTE_SPIELER id=${p.id} konto=${p.geldkonto} bestand=${p.rohstoffe} ertrag=${KartenAuswertung.abbauErtrag(ende.karte!!,p.id,ende.konflikte)} ausgeschieden=${p.id in ende.ausgeschiedeneSpieler}")
        println("BOT_LEHMVARIANTE_EREIGNISSE ${sitzung.fachEreignisse.groupingBy { it.javaClass.simpleName }.eachCount()}")
        assertFalse(sitzung.botFortschritt.pausiert)
        assertEquals(ende,sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
    }

    private fun rohstoffWege(s: SpielZustand, id: SpielerId, art: VorkommensArt, typ: BauteilTyp, rohstoff: Rohstoff): String {
        val k = requireNotNull(s.karte)
        val ziele = k.landNachPosition.keys.filter { k.vorkommenAn(it) == art &&
            (it !in k.belegung.felderNachPosition || k.belegung.felderNachPosition[it]?.anlage == FeldAnlage.Wirtschaftsregion(typ)) }
        val bestehend = k.belegung.kanten.filter { it.zustand == BauwerkZustand.INTAKT }.map { it.position }.toSet()
        val graph = k.landNachPosition.keys.flatMap { it.kanten() }.distinct().filter { e ->
            angrenzendeFelder(e).all { it in k.landNachPosition } && !k.istSpezialfeldInnenkante(e)
        }.flatMap { listOf(it.anfang to it, it.ende to it) }.groupBy({it.first},{it.second})
        val hbf = k.belegung.ecken.single { it.besitzer == id && it.typ == EckGebaeudeTyp.HAUPTBAHNHOF }.position
        val offen = java.util.ArrayDeque<Pair<KartenEcke,List<KartenKante>>>()
        val distanz = mutableMapOf(hbf to 0)
        offen.add(hbf to emptyList())
        val engine = de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine(false)
        val projekte = mutableListOf<String>()
        while (offen.isNotEmpty()) {
            val (ort, weg) = offen.removeFirst()
            if (weg.size != distanz[ort]) continue
            if (weg.isNotEmpty()) for (feld in ziele.filter { it in KartenAuswertung.felderImEinzugsgebiet(k,ort,1) }) {
                // Finanzierung nur zur Diagnose der geometrisch legalen Gesamtfolge;
                // die tatsächlichen Bots erhalten keine zusätzlichen Rohstoffe.
                var probe = s.copy(spieler = s.spieler.map { if (it.id == id)
                    it.copy(rohstoffe = Rohstoff.entries.associateWith { 100 }) else it })
                val folge = weg.map { de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.SchieneBauen(id,it) } +
                    de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.EckGebaeudeBauen(id,ort,EckGebaeudeTyp.BAHNHOF)
                val gesamt = if (feld in k.belegung.felderNachPosition) folge else folge +
                    de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten(id,feld,FeldAnlage.Wirtschaftsregion(typ))
                var gueltig = true
                for (aktion in gesamt) {
                    val neu = engine.anwenden(probe,aktion).getOrNull()?.zustand
                    if (neu == null) { gueltig=false; break }; probe=neu
                }
                if (gueltig) projekte += "schienen=${weg.size} neueMine=${feld !in k.belegung.felderNachPosition} ertrag=${KartenAuswertung.abbauErtrag(probe.karte!!,id,probe.konflikte)[rohstoff]} feld=$feld"
            }
            if (weg.size >= 6) continue
            for (kante in graph[ort].orEmpty()) {
                val ziel = if (kante.anfang == ort) kante.ende else kante.anfang
                val neu = if (kante in bestehend) weg else weg+kante
                if (neu.size < distanz.getOrDefault(ziel,Int.MAX_VALUE)) {
                    distanz[ziel]=neu.size
                    if (kante in bestehend) offen.addFirst(ziel to neu) else offen.addLast(ziel to neu)
                }
            }
        }
        return projekte.take(5).toString()
    }

    private fun spiele(start: SpielZustand, nachproduktionPruefen: Boolean, maximaleRunde: Int = 12) {
        println("BOT_START ausstattung=${start.rundeNullRestbestand?.values?.first()}")
        val sitzung = SpielSitzung(start)
        val protokolliert = mutableSetOf<String>()
        val strategie = BotStrategie()
        val bots = BotKoordinator(sitzung, entscheide = { s, id, aktionen, ausgeschlossen ->
            if (s.rundenzähler <= 4 && s.zugStatus?.phase == ZugPhase.Epizug && protokolliert.add("${s.rundenzähler}:$id")) {
                val planer = BotBauPlaner(s, s.spieler.single { it.id == id })
                val karte = requireNotNull(s.karte)
                if (s.rundenzähler == 2) {
                    println("BOT_KOHLEWEGE id=$id ${rohstoffWege(s,id,VorkommensArt.KOHLE,BauteilTyp.KOHLEMINE,Rohstoff.KOHLE)}")
                    println("BOT_LEHMWEGE id=$id ${rohstoffWege(s,id,VorkommensArt.LEHM,BauteilTyp.LEHMINE,Rohstoff.LEHM)}")
                }
                val kohle = karte.landNachPosition.keys.filter { karte.vorkommenAn(it) == VorkommensArt.KOHLE }
                println("BOT_KOHLE runde=${s.rundenzähler} id=$id lager=${s.spieler.single { it.id == id }.rohstoffe} vorkommen=${kohle.map { it to KartenAuswertung.transportWeg(karte,it,id,s.konflikte)?.anschlussStaerke }} belegt=${kohle.map { karte.belegung.felderNachPosition[it] }} schienenprojekt=${planer.schienenProjekt(aktionen)}")
                val bau = aktionen.filterIsInstance<de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.AnlageErrichten>()
                println("BOT_BAUAUSWAHL id=$id erlaubt=${bau.groupingBy { it.anlage }.eachCount()} bewertet=${bau.mapNotNull { a -> planer.bewerten(a)?.let { a.anlage to it.first } }.groupBy({it.first},{it.second}).mapValues { it.value.max() }}")
            }
            strategie.entscheiden(s, id, aktionen, ausgeschlossen)?.also { entscheidung ->
                val a = entscheidung.aktion
                if (a is de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion.HandelsangebotAnnehmen) {
                    val angebot = s.handelsAngebote.single { it.id == a.angebot }
                    val p = s.spieler.single { it.id == id }
                    println("BOT_HANDEL runde=${s.rundenzähler} kaeufer=$id profil=${p.botProfil} konto=${p.geldkonto} bestand=${p.rohstoffe} reserve=${strategie.reserve(s,id)} angebot=$angebot")
                }
            }
        })
        var schritte = 0
        var runde = -1
        val ziegelNachproduziert = mutableSetOf<SpielerId>()
        while (schritte < 50 * maximaleRunde + 100 && sitzung.zustand.rundenzähler < maximaleRunde && sitzung.zustand.ergebnis == null) {
            val vorher = sitzung.vorschauZustand
            val zeit = System.nanoTime()
            val ok = bots.schritt()
            schritte++
            val s = sitzung.zustand
            val nachher = sitzung.vorschauZustand
            vorher.spieler.filter { p ->
                val neu = nachher.spieler.single { it.id == p.id }
                neu.rohstoffe.getOrDefault(Rohstoff.ZIEGEL, 0) > p.rohstoffe.getOrDefault(Rohstoff.ZIEGEL, 0) &&
                    neu.rohstoffe.getOrDefault(Rohstoff.LEHM, 0) < p.rohstoffe.getOrDefault(Rohstoff.LEHM, 0)
            }.forEach { ziegelNachproduziert += it.id }
            println("BOT_SPIEL schritt=$schritte runde=${s.rundenzähler} phase=${s.zugStatus?.phase} ms=${(System.nanoTime()-zeit)/1e6} ok=$ok meldung=${sitzung.botFortschritt.meldung}")
            if (runde != s.rundenzähler || !ok || s.ergebnis != null) {
                runde = s.rundenzähler
                for (p in s.spieler) println("BOT_WIRTSCHAFT runde=$runde profil=${p.botProfil} geld=${p.geldkonto} rohstoffe=${p.rohstoffe} ertrag=${s.karte?.let { KartenAuswertung.abbauErtrag(it,p.id,s.konflikte) }} ausgeschieden=${p.id in s.ausgeschiedeneSpieler}")
            }
            if (!ok) break
        }
        println("BOT_ENDE schritte=$schritte runde=${sitzung.zustand.rundenzähler} ergebnis=${sitzung.zustand.ergebnis} pausiert=${sitzung.botFortschritt.pausiert}")
        assertFalse(sitzung.botFortschritt.meldung, sitzung.botFortschritt.pausiert)
        assertTrue(sitzung.zustand.spielabschnitt == Spielabschnitt.REGULAER)
        assertEquals(sitzung.zustand, sitzung.alsGespeichertesSpiel(1).sitzung().zustand)
        if (nachproduktionPruefen) {
            assertEquals(start.spieler.map { it.id }.toSet(), ziegelNachproduziert)
            assertTrue("Kohlezugang soll frühe Insolvenzen überwinden", sitzung.zustand.rundenzähler >= 8)
        }
    }
}
