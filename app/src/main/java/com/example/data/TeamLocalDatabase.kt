package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "team_members")
data class TeamMemberEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String, // Owner, Salesman, Recovery, Driver, Helper
    val phone: String,
    val area: String,
    val dailyTarget: Double,
    val active: Boolean = true,
    val pendingSync: Boolean = true,
    val deleted: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "team_entries")
data class TeamEntryEntity(
    @PrimaryKey val id: String,
    val memberId: String,
    val memberName: String,
    val entryType: String, // SALE, RECOVERY, VISIT, CLAIM, EXPENSE, NOTE
    val partyName: String,
    val amount: Double,
    val notes: String,
    val dateMillis: Long,
    val pendingSync: Boolean = true,
    val deleted: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class TeamMember(
    val id: String = "",
    val name: String = "",
    val role: String = "Salesman",
    val phone: String = "",
    val area: String = "",
    val dailyTarget: Double = 0.0,
    val active: Boolean = true,
    val pendingSync: Boolean = true,
    val deleted: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class TeamEntry(
    val id: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val entryType: String = "VISIT",
    val partyName: String = "",
    val amount: Double = 0.0,
    val notes: String = "",
    val dateMillis: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = true,
    val deleted: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

fun TeamMemberEntity.toDomain() = TeamMember(
    id = id,
    name = name,
    role = role,
    phone = phone,
    area = area,
    dailyTarget = dailyTarget,
    active = active,
    pendingSync = pendingSync,
    deleted = deleted,
    updatedAtMillis = updatedAtMillis
)

fun TeamMember.toEntity(idOverride: String = id) = TeamMemberEntity(
    id = idOverride,
    name = name,
    role = role,
    phone = phone,
    area = area,
    dailyTarget = dailyTarget,
    active = active,
    pendingSync = pendingSync,
    deleted = deleted,
    updatedAtMillis = updatedAtMillis
)

fun TeamEntryEntity.toDomain() = TeamEntry(
    id = id,
    memberId = memberId,
    memberName = memberName,
    entryType = entryType,
    partyName = partyName,
    amount = amount,
    notes = notes,
    dateMillis = dateMillis,
    pendingSync = pendingSync,
    deleted = deleted,
    updatedAtMillis = updatedAtMillis
)

fun TeamEntry.toEntity(idOverride: String = id) = TeamEntryEntity(
    id = idOverride,
    memberId = memberId,
    memberName = memberName,
    entryType = entryType,
    partyName = partyName,
    amount = amount,
    notes = notes,
    dateMillis = dateMillis,
    pendingSync = pendingSync,
    deleted = deleted,
    updatedAtMillis = updatedAtMillis
)

@Dao
interface TeamMemberDao {
    @Query("SELECT * FROM team_members WHERE deleted = 0 ORDER BY name ASC")
    fun observeActive(): Flow<List<TeamMemberEntity>>

    @Query("SELECT * FROM team_members ORDER BY name ASC")
    suspend fun getAllOnce(): List<TeamMemberEntity>

    @Query("SELECT * FROM team_members WHERE pendingSync = 1")
    suspend fun getPendingSync(): List<TeamMemberEntity>

    @Query("SELECT * FROM team_members WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TeamMemberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TeamMemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TeamMemberEntity>)

    @Query("DELETE FROM team_members WHERE id = :id")
    suspend fun deleteHard(id: String)

    @Query("DELETE FROM team_members")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM team_members WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface TeamEntryDao {
    @Query("SELECT * FROM team_entries WHERE deleted = 0 ORDER BY dateMillis DESC")
    fun observeActive(): Flow<List<TeamEntryEntity>>

    @Query("SELECT * FROM team_entries ORDER BY dateMillis DESC")
    suspend fun getAllOnce(): List<TeamEntryEntity>

    @Query("SELECT * FROM team_entries WHERE pendingSync = 1")
    suspend fun getPendingSync(): List<TeamEntryEntity>

    @Query("SELECT * FROM team_entries WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TeamEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TeamEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TeamEntryEntity>)

    @Query("DELETE FROM team_entries WHERE id = :id")
    suspend fun deleteHard(id: String)

    @Query("DELETE FROM team_entries")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM team_entries WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

/**
 * Offline-first local Room database for Team members and Team activity entries.
 * Syncs bidirectionally with Cloud Firestore when signed in with Google and online.
 */
@Database(
    entities = [TeamMemberEntity::class, TeamEntryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class TeamLocalDatabase : RoomDatabase() {
    abstract fun teamMemberDao(): TeamMemberDao
    abstract fun teamEntryDao(): TeamEntryDao

    companion object {
        @Volatile
        private var INSTANCE: TeamLocalDatabase? = null

        fun getInstance(context: Context): TeamLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TeamLocalDatabase::class.java,
                    "team_sync.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
