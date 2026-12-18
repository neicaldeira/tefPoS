package br.com.varejoforte.tefpos.dados

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import br.com.varejoforte.tefpos.domain.Envio
import br.com.varejoforte.tefpos.domain.OutboxStore
import br.com.varejoforte.tefpos.domain.TipoEnvio
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "outbox")
data class EnvioEntidade(
    @PrimaryKey val id: String,
    val tipo: String,
    val ordemId: Long?,
    val corpo: String,
    val criadoEm: Long,
    val tentativas: Int,
    val erro: String?,
    val recusado: Boolean,
) {
    fun paraDominio() = Envio(id, TipoEnvio.valueOf(tipo), ordemId, corpo, criadoEm, tentativas, erro, recusado)

    companion object {
        fun de(e: Envio) = EnvioEntidade(e.id, e.tipo.name, e.ordemId, e.corpo, e.criadoEm, e.tentativas, e.erro, e.recusado)
    }
}

@Dao
interface OutboxDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun gravar(e: EnvioEntidade)

    @Query("DELETE FROM outbox WHERE id = :id")
    suspend fun remover(id: String)

    @Query("SELECT * FROM outbox ORDER BY criadoEm")
    suspend fun todos(): List<EnvioEntidade>

    @Query("SELECT COUNT(*) FROM outbox")
    fun contar(): Flow<Int>
}

/** Banco local. A etapa 5 acrescenta o catálogo (seções, produtos, formas) aqui. */
@Database(entities = [EnvioEntidade::class], version = 1, exportSchema = true)
abstract class Banco : RoomDatabase() {
    abstract fun outbox(): OutboxDao

    companion object {
        fun abrir(context: Context): Banco = Room.databaseBuilder(context, Banco::class.java, "tefpos.db").build()
    }
}

class OutboxRoom(private val dao: OutboxDao) : OutboxStore {
    override suspend fun gravar(envio: Envio) = dao.gravar(EnvioEntidade.de(envio))
    override suspend fun remover(id: String) = dao.remover(id)
    override suspend fun todos(): List<Envio> = dao.todos().map { it.paraDominio() }
}
