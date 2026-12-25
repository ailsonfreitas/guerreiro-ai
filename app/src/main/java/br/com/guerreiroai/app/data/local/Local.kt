package br.com.guerreiroai.app.data.local

import android.content.Context
import androidx.room.*

@Entity(tableName = "sessions")
data class SessionEntity(@PrimaryKey val id: String, val title: String, val updatedAt: Long)

@Entity(tableName = "items")
data class ItemEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,
    val text: String,
    val kind: String?,
    val detail: String,
    val createdAt: Long,
)

@Dao
interface GuerreiroDao {
    @Query("SELECT * FROM sessions ORDER BY updatedAt DESC")
    suspend fun sessions(): List<SessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(s: SessionEntity)

    @Query("SELECT * FROM items WHERE sessionId = :sid ORDER BY createdAt ASC")
    suspend fun items(sid: String): List<ItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<ItemEntity>)

    @Query("DELETE FROM items WHERE sessionId = :sid")
    suspend fun clearItems(sid: String)
}

@Database(entities = [SessionEntity::class, ItemEntity::class], version = 1, exportSchema = false)
abstract class GuerreiroDb : RoomDatabase() {
    abstract fun dao(): GuerreiroDao
    companion object {
        fun create(context: Context): GuerreiroDb =
            Room.databaseBuilder(context, GuerreiroDb::class.java, "guerreiro_v2.db").build()
    }
}
