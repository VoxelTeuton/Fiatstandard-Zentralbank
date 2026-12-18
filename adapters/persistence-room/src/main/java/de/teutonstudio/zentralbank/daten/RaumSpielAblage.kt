package de.teutonstudio.zentralbank.daten

import androidx.room.withTransaction
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielAblage
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.daten.zuordnung.alsNeustart
import de.teutonstudio.zentralbank.daten.zuordnung.zuEntitaet
import de.teutonstudio.zentralbank.daten.zuordnung.zuGespeichertemSpiel
import de.teutonstudio.zentralbank.datenbank.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow

class RaumSpielAblage(
    private val datenbank: AppDatabase,
) : SpielAblage {
    private val spielstandDao = datenbank.spielstandDao()

    override fun spielstaendeBeobachten(): Flow<List<SpielstandUebersicht>> = flow {
        // Jeder Sammler hat seinen eigenen, sequenziell verwendeten Cache.
        val leser = SpielstandUebersichtLeser(spielstandDao::spielstandLaden)
        spielstandDao.spielstandIdsBeobachten().collect { ids ->
            emit(leser.lesen(ids))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun spielLaden(id: Long): GespeichertesSpiel? = withContext(Dispatchers.IO) {
        spielstandDao.spielstandLaden(id)?.zuGespeichertemSpiel()
    }

    override suspend fun neustartLaden(id: Long): GespeichertesSpiel? = withContext(Dispatchers.IO) {
        spielstandDao.spielstandLaden(id)?.alsNeustart()
    }

    override suspend fun spielSpeichern(spiel: GespeichertesSpiel) = withContext(Dispatchers.IO) {
        require(spiel.id >= 0) { "Spielstand-ID darf nicht negativ sein." }
        spielstandDao.spielstandSpeichern(spiel.zuEntitaet())
    }

    override suspend fun speichernFallsAktuell(bisher: GespeichertesSpiel, neu: GespeichertesSpiel) {
        datenbank.withTransaction {
            val alt = spielstandDao.spielstandLaden(neu.id)?.zuGespeichertemSpiel()?.fuerAktuelleRegeln()
            require(alt == bisher) { "Die gespeicherte Partie wurde inzwischen geändert." }
            val datensatz = neu.zuEntitaet()
            check(datensatz.zuGespeichertemSpiel() == neu) { "Wiederladeprüfung fehlgeschlagen." }
            spielstandDao.spielstandSpeichern(datensatz)
        }
    }

    override suspend fun spielLoeschen(id: Long) {
        require(id >= 0) { "Spielstand-ID darf nicht negativ sein." }
        datenbank.withTransaction {
            spielstandDao.spielstandLoeschen(id)
            id.alsTabellenIdOderNull()?.let { tabellenId ->
                datenbank.contractDao().deleteBySpiel(tabellenId)
                datenbank.creditDao().deleteBySpiel(tabellenId)
                datenbank.tradeDao().deleteBySpiel(tabellenId)
                datenbank.roundDao().deleteBySpiel(tabellenId)
                datenbank.controlDao().deleteBySpiel(tabellenId)
                datenbank.buildDAO().deleteBySpiel(tabellenId)
                datenbank.playerDao().deleteBySpiel(tabellenId)
                datenbank.gameDao().deleteById(tabellenId)
            }
        }
    }
}

private fun Long.alsTabellenIdOderNull(): Int? =
    takeIf { id -> id in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() }?.toInt()
