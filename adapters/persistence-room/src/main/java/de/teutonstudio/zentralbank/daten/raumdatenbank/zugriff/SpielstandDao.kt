package de.teutonstudio.zentralbank.daten.raumdatenbank.zugriff

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import de.teutonstudio.zentralbank.daten.raumdatenbank.entitaet.SpielstandEntitaet
import kotlinx.coroutines.flow.Flow

private const val JSON_STUECK_ZEICHEN = 65536

data class SpielstandKopf(
    val spielId: Long,
    val formatVersion: Int,
    val startLaenge: Int,
    val ereignisLaenge: Int,
    val arbeitsbereichLaenge: Int,
    val planungLaenge: Int,
)

data class SpielstandJsonStueck(
    val startzustandJson: String,
    val ereignisseJson: String,
    val arbeitsbereicheJson: String,
    val planungJson: String,
)

@Dao
abstract class SpielstandDao {
    @Query("SELECT spielId FROM FachSpielstand ORDER BY spielId ASC")
    abstract fun spielstandIdsBeobachten(): Flow<List<Long>>

    @Query("""SELECT spielId, formatVersion, length(startzustandJson) AS startLaenge,
        length(ereignisseJson) AS ereignisLaenge, length(arbeitsbereicheJson) AS arbeitsbereichLaenge,
        length(planungJson) AS planungLaenge FROM FachSpielstand WHERE spielId = :id LIMIT 1""")
    abstract suspend fun spielstandKopf(id: Long): SpielstandKopf?

    @Query("""SELECT substr(startzustandJson, :anfang, :anzahl) AS startzustandJson,
        substr(ereignisseJson, :anfang, :anzahl) AS ereignisseJson,
        substr(arbeitsbereicheJson, :anfang, :anzahl) AS arbeitsbereicheJson,
        substr(planungJson, :anfang, :anzahl) AS planungJson
        FROM FachSpielstand WHERE spielId = :id LIMIT 1""")
    abstract suspend fun spielstandStueck(id: Long, anfang: Int, anzahl: Int): SpielstandJsonStueck?

    /** Kleine Cursorzeilen; die Transaktion hält alle Stücke auf derselben Revision.
     * SQLite zählt Unicode-Codepunkte, sodass auch Surrogatpaare nicht geteilt werden. */
    @Transaction
    open suspend fun spielstandLaden(id: Long): SpielstandEntitaet? {
        val kopf = spielstandKopf(id) ?: return null
        val start = StringBuilder()
        val ereignisse = StringBuilder()
        val arbeitsbereiche = StringBuilder()
        val planung = StringBuilder()
        val laenge = maxOf(kopf.startLaenge, kopf.ereignisLaenge, kopf.arbeitsbereichLaenge, kopf.planungLaenge)
        for (versatz in 0 until laenge step JSON_STUECK_ZEICHEN) {
            val stueck = requireNotNull(spielstandStueck(id, versatz + 1, JSON_STUECK_ZEICHEN))
            start.append(stueck.startzustandJson)
            ereignisse.append(stueck.ereignisseJson)
            arbeitsbereiche.append(stueck.arbeitsbereicheJson)
            planung.append(stueck.planungJson)
        }
        return SpielstandEntitaet(kopf.spielId, kopf.formatVersion, start.toString(), ereignisse.toString(),
            arbeitsbereiche.toString(), planung.toString())
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun spielstandSpeichern(spielstand: SpielstandEntitaet)

    @Query("DELETE FROM FachSpielstand WHERE spielId = :id")
    abstract suspend fun spielstandLoeschen(id: Long)
}
