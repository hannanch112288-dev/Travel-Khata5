package com.example.data

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.UUID

val TEAM_ROLES = listOf("Owner", "Salesman", "Recovery", "Driver", "Helper")
val TEAM_ENTRY_TYPES = listOf("SALE", "RECOVERY", "VISIT", "CLAIM", "EXPENSE", "NOTE")

@Keep
@IgnoreExtraProperties
data class CloudTeamMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val role: String = "Salesman",
    val phone: String = "",
    val area: String = "",
    val dailyTarget: Double = 0.0,
    val active: Boolean = true,
    val deleted: Boolean = false,
    val updatedAtMillis: Double = 0.0,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudTeamEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val entryType: String = "VISIT",
    val partyName: String = "",
    val amount: Double = 0.0,
    val notes: String = "",
    val dateMillis: Double = 0.0,
    val deleted: Boolean = false,
    val updatedAtMillis: Double = 0.0,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeamWorkspace(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val teamName: String = "",
    val joinCode: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class TeamRepository(
    context: Context,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    )
) {
    private val appContext = context.applicationContext
    private val tag = "TeamRepository"
    private val auth = Firebase.auth
    private val localDb = TeamLocalDatabase.getInstance(appContext)
    private val memberDao = localDb.teamMemberDao()
    private val entryDao = localDb.teamEntryDao()
    private val prefs = appContext.getSharedPreferences("team_workspace_prefs", Context.MODE_PRIVATE)

    fun getSavedTeamId(): String = prefs.getString("active_team_id", "") ?: ""
    fun getSavedTeamName(): String = prefs.getString("active_team_name", "") ?: ""
    fun getSavedJoinCode(): String = prefs.getString("active_join_code", "") ?: ""

    private fun saveActiveTeam(teamId: String, teamName: String, joinCode: String) {
        prefs.edit()
            .putString("active_team_id", teamId)
            .putString("active_team_name", teamName)
            .putString("active_join_code", joinCode)
            .apply()
    }

    fun clearActiveTeam() {
        prefs.edit()
            .remove("active_team_id")
            .remove("active_team_name")
            .remove("active_join_code")
            .apply()
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to sync team data.")
    }

    fun observeMembers(): Flow<List<TeamMember>> =
        memberDao.observeActive().map { list -> list.map { it.toDomain() } }

    fun observeEntries(): Flow<List<TeamEntry>> =
        entryDao.observeActive().map { list -> list.map { it.toDomain() } }

    fun observePendingMemberCount(): Flow<Int> = memberDao.observePendingCount()
    fun observePendingEntryCount(): Flow<Int> = entryDao.observePendingCount()

    // --- OFFLINE-FIRST LOCAL WRITES (always instant, queued for cloud sync) ---

    suspend fun saveMember(member: TeamMember): Result<Unit> {
        return try {
            val cleanName = member.name.trim().take(120)
            require(cleanName.isNotEmpty()) { "Member name is required" }
            val cleanRole = if (member.role in TEAM_ROLES) member.role else "Salesman"
            val id = member.id.ifBlank { UUID.randomUUID().toString() }
            val now = System.currentTimeMillis()
            val entity = member.copy(
                id = id,
                name = cleanName,
                role = cleanRole,
                phone = member.phone.trim().take(40),
                area = member.area.trim().take(120),
                dailyTarget = member.dailyTarget.coerceIn(0.0, 1_000_000_000.0),
                pendingSync = true,
                deleted = false,
                updatedAtMillis = now
            ).toEntity(idOverride = id)
            memberDao.upsert(entity)
            if (!auth.currentUser?.uid.isNullOrBlank()) {
                pushSingleMember(entity)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(tag, "Error saving team member", e)
            Result.failure(e)
        }
    }

    suspend fun deleteMember(memberId: String): Result<Unit> {
        return try {
            val existing = memberDao.getById(memberId) ?: return Result.success(Unit)
            val updated = existing.copy(
                deleted = true,
                pendingSync = true,
                updatedAtMillis = System.currentTimeMillis()
            )
            memberDao.upsert(updated)
            if (!auth.currentUser?.uid.isNullOrBlank()) {
                pushSingleMember(updated)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(tag, "Error deleting team member", e)
            Result.failure(e)
        }
    }

    suspend fun saveEntry(entry: TeamEntry): Result<Unit> {
        return try {
            val cleanType = if (entry.entryType in TEAM_ENTRY_TYPES) entry.entryType else "VISIT"
            val id = entry.id.ifBlank { UUID.randomUUID().toString() }
            val now = System.currentTimeMillis()
            val entity = entry.copy(
                id = id,
                memberId = entry.memberId.take(128),
                memberName = entry.memberName.trim().take(120),
                entryType = cleanType,
                partyName = entry.partyName.trim().take(120),
                amount = entry.amount.coerceIn(0.0, 1_000_000_000.0),
                notes = entry.notes.trim().take(600),
                dateMillis = if (entry.dateMillis > 0L) entry.dateMillis else now,
                pendingSync = true,
                deleted = false,
                updatedAtMillis = now
            ).toEntity(idOverride = id)
            entryDao.upsert(entity)
            if (!auth.currentUser?.uid.isNullOrBlank()) {
                pushSingleEntry(entity)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(tag, "Error saving team entry", e)
            Result.failure(e)
        }
    }

    suspend fun deleteEntry(entryId: String): Result<Unit> {
        return try {
            val existing = entryDao.getById(entryId) ?: return Result.success(Unit)
            val updated = existing.copy(
                deleted = true,
                pendingSync = true,
                updatedAtMillis = System.currentTimeMillis()
            )
            entryDao.upsert(updated)
            if (!auth.currentUser?.uid.isNullOrBlank()) {
                pushSingleEntry(updated)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(tag, "Error deleting team entry", e)
            Result.failure(e)
        }
    }

    // --- CLOUD REAL-TIME LISTENERS (Firestore -> Local Room cache) ---

    fun observeCloudMembers(uid: String, teamId: String): Flow<Int> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required" }
        val query = if (teamId.isNotBlank()) {
            firestore.collection("teams").document(teamId).collection("members")
                .whereArrayContains("memberUids", uid)
        } else {
            firestore.collection("users").document(uid).collection("teamMembers")
        }
        val path = if (teamId.isNotBlank()) "teams/$teamId/members" else "users/$uid/teamMembers"
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    val cloudItems = snapshot.toObjects(
                        CloudTeamMember::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    var applied = 0
                    for (cloud in cloudItems) {
                        if (cloud.id.isBlank()) continue
                        val local = memberDao.getById(cloud.id)
                        val cloudTime = cloud.updatedAtMillis.toLong()
                        if (local == null || (!local.pendingSync && cloudTime >= local.updatedAtMillis)) {
                            memberDao.upsert(
                                TeamMemberEntity(
                                    id = cloud.id,
                                    name = cloud.name,
                                    role = cloud.role,
                                    phone = cloud.phone,
                                    area = cloud.area,
                                    dailyTarget = cloud.dailyTarget,
                                    active = cloud.active,
                                    pendingSync = false,
                                    deleted = cloud.deleted,
                                    updatedAtMillis = cloudTime
                                )
                            )
                            applied++
                        }
                    }
                    applied
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudEntries(uid: String, teamId: String): Flow<Int> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required" }
        val query = if (teamId.isNotBlank()) {
            firestore.collection("teams").document(teamId).collection("entries")
                .whereArrayContains("memberUids", uid)
        } else {
            firestore.collection("users").document(uid).collection("teamEntries")
        }
        val path = if (teamId.isNotBlank()) "teams/$teamId/entries" else "users/$uid/teamEntries"
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    val cloudItems = snapshot.toObjects(
                        CloudTeamEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    var applied = 0
                    for (cloud in cloudItems) {
                        if (cloud.id.isBlank()) continue
                        val local = entryDao.getById(cloud.id)
                        val cloudTime = cloud.updatedAtMillis.toLong()
                        if (local == null || (!local.pendingSync && cloudTime >= local.updatedAtMillis)) {
                            entryDao.upsert(
                                TeamEntryEntity(
                                    id = cloud.id,
                                    memberId = cloud.memberId,
                                    memberName = cloud.memberName,
                                    entryType = cloud.entryType,
                                    partyName = cloud.partyName,
                                    amount = cloud.amount,
                                    notes = cloud.notes,
                                    dateMillis = cloud.dateMillis.toLong(),
                                    pendingSync = false,
                                    deleted = cloud.deleted,
                                    updatedAtMillis = cloudTime
                                )
                            )
                            applied++
                        }
                    }
                    applied
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- PUSH PENDING LOCAL RECORDS TO FIRESTORE ---

    suspend fun syncAllPending(): Result<Int> {
        return try {
            requireUserId()
            val pendingMembers = memberDao.getPendingSync()
            val pendingEntries = entryDao.getPendingSync()
            var synced = 0
            for (m in pendingMembers) {
                if (pushSingleMember(m).isSuccess) synced++
            }
            for (e in pendingEntries) {
                if (pushSingleEntry(e).isSuccess) synced++
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "team_sync")
            Result.failure(e)
        }
    }

    private suspend fun getTeamMemberUidsOrSelf(uid: String, teamId: String): List<String> {
        if (teamId.isBlank()) return listOf(uid)
        return try {
            val snap = firestore.collection("teams").document(teamId).get().await()
            val list = (snap.get("memberUids") as? List<*>)
                ?.mapNotNull { it as? String }
                ?.distinct()
                ?.take(50)
            if (list.isNullOrEmpty() || uid !in list) listOf(uid) else list
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            listOf(uid)
        }
    }

    private suspend fun pushSingleMember(entity: TeamMemberEntity): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.failure(IllegalStateException("Not signed in"))
        val teamId = getSavedTeamId()
        val docRef = if (teamId.isNotBlank()) {
            firestore.collection("teams").document(teamId).collection("members").document(entity.id)
        } else {
            firestore.collection("users").document(uid).collection("teamMembers").document(entity.id)
        }
        return try {
            val existingSnap = docRef.get().await()
            val memberUids = if (teamId.isNotBlank()) getTeamMemberUidsOrSelf(uid, teamId) else emptyList()
            if (!existingSnap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "name" to entity.name.take(120),
                    "role" to (if (entity.role in TEAM_ROLES) entity.role else "Salesman"),
                    "phone" to entity.phone.take(40),
                    "area" to entity.area.take(120),
                    "dailyTarget" to entity.dailyTarget.coerceIn(0.0, 1_000_000_000.0),
                    "active" to entity.active,
                    "deleted" to entity.deleted,
                    "updatedAtMillis" to entity.updatedAtMillis.toDouble(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (teamId.isNotBlank()) payload["memberUids"] = memberUids
                docRef.set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "name" to entity.name.take(120),
                    "role" to (if (entity.role in TEAM_ROLES) entity.role else "Salesman"),
                    "phone" to entity.phone.take(40),
                    "area" to entity.area.take(120),
                    "dailyTarget" to entity.dailyTarget.coerceIn(0.0, 1_000_000_000.0),
                    "active" to entity.active,
                    "deleted" to entity.deleted,
                    "updatedAtMillis" to entity.updatedAtMillis.toDouble(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (teamId.isNotBlank()) updatePayload["memberUids"] = memberUids
                docRef.update(updatePayload).await()
            }
            memberDao.upsert(entity.copy(pendingSync = false))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    private suspend fun pushSingleEntry(entity: TeamEntryEntity): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.failure(IllegalStateException("Not signed in"))
        val teamId = getSavedTeamId()
        val docRef = if (teamId.isNotBlank()) {
            firestore.collection("teams").document(teamId).collection("entries").document(entity.id)
        } else {
            firestore.collection("users").document(uid).collection("teamEntries").document(entity.id)
        }
        return try {
            val existingSnap = docRef.get().await()
            val memberUids = if (teamId.isNotBlank()) getTeamMemberUidsOrSelf(uid, teamId) else emptyList()
            if (!existingSnap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "memberId" to entity.memberId.take(128),
                    "memberName" to entity.memberName.take(120),
                    "entryType" to (if (entity.entryType in TEAM_ENTRY_TYPES) entity.entryType else "VISIT"),
                    "partyName" to entity.partyName.take(120),
                    "amount" to entity.amount.coerceIn(0.0, 1_000_000_000.0),
                    "notes" to entity.notes.take(600),
                    "dateMillis" to entity.dateMillis.toDouble(),
                    "deleted" to entity.deleted,
                    "updatedAtMillis" to entity.updatedAtMillis.toDouble(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (teamId.isNotBlank()) payload["memberUids"] = memberUids
                docRef.set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "memberId" to entity.memberId.take(128),
                    "memberName" to entity.memberName.take(120),
                    "entryType" to (if (entity.entryType in TEAM_ENTRY_TYPES) entity.entryType else "VISIT"),
                    "partyName" to entity.partyName.take(120),
                    "amount" to entity.amount.coerceIn(0.0, 1_000_000_000.0),
                    "notes" to entity.notes.take(600),
                    "dateMillis" to entity.dateMillis.toDouble(),
                    "deleted" to entity.deleted,
                    "updatedAtMillis" to entity.updatedAtMillis.toDouble(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (teamId.isNotBlank()) updatePayload["memberUids"] = memberUids
                docRef.update(updatePayload).await()
            }
            entryDao.upsert(entity.copy(pendingSync = false))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    // --- SHARED TEAM WORKSPACE (Create / Join with Join Code) ---

    suspend fun createSharedTeam(teamName: String): Result<TeamWorkspace> {
        var path = "teams"
        return try {
            val uid = requireUserId()
            val cleanName = teamName.trim().take(100)
            require(cleanName.isNotEmpty()) { "Team name is required" }
            val teamId = UUID.randomUUID().toString()
            val joinCode = generateJoinCode()

            val teamRef = firestore.collection("teams").document(teamId)
            val inviteRef = firestore.collection("teamInvites").document(joinCode)
            path = teamRef.path

            val batch = firestore.batch()
            batch.set(
                teamRef,
                mapOf(
                    "ownerId" to uid,
                    "teamName" to cleanName,
                    "joinCode" to joinCode,
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                inviteRef,
                mapOf(
                    "ownerId" to uid,
                    "teamId" to teamId,
                    "teamName" to cleanName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            saveActiveTeam(teamId, cleanName, joinCode)
            Result.success(
                TeamWorkspace(
                    id = teamId,
                    ownerId = uid,
                    teamName = cleanName,
                    joinCode = joinCode,
                    memberUids = listOf(uid)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinSharedTeam(rawJoinCode: String): Result<TeamWorkspace> {
        val code = rawJoinCode.trim().uppercase()
        var path = "teamInvites/$code"
        return try {
            val uid = requireUserId()
            require(code.length in 6..16 && code.all { it.isLetterOrDigit() }) {
                "Enter a valid 6-16 character Team Code"
            }
            val inviteSnap = firestore.collection("teamInvites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Team Code not found"))
            }
            val teamId = inviteSnap.getString("teamId")
                ?: return Result.failure(IllegalStateException("Invalid invite record"))
            val teamName = inviteSnap.getString("teamName") ?: "Shared Team"

            val teamRef = firestore.collection("teams").document(teamId)
            path = teamRef.path
            // Join via self-join rule: adds own UID with matching lastJoinCode
            teamRef.update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "lastJoinCode" to code,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            saveActiveTeam(teamId, teamName, code)
            Result.success(
                TeamWorkspace(
                    id = teamId,
                    teamName = teamName,
                    joinCode = code,
                    memberUids = listOf(uid)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun loadMyTeams(): Result<List<TeamWorkspace>> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.success(emptyList())
        return try {
            val snap = firestore.collection("teams")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val list = snap.toObjects(
                TeamWorkspace::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "teams")
            Result.failure(e)
        }
    }

    fun selectTeamWorkspace(team: TeamWorkspace?) {
        if (team == null) clearActiveTeam()
        else saveActiveTeam(team.id, team.teamName, team.joinCode)
    }

    private fun generateJoinCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        return (1..6).map { chars[random.nextInt(chars.length)] }.joinToString("")
    }
}
