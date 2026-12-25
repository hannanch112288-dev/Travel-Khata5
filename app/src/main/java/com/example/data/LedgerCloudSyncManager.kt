package com.example.data

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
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
import java.util.concurrent.ConcurrentHashMap

private val VALID_TRANSACTION_TYPES = setOf(
    "SALE",
    "PURCHASE",
    "SALE_RETURN",
    "PAYMENT_IN",
    "PAYMENT_OUT",
    "RECOVERY",
    "EXPENSE",
    "CLAIM",
    "GIFT_SCHEME",
    "SPECIAL_SCHEME"
)

private const val MAX_AMOUNT_ABS = 10_000_000_000.0

enum class LedgerSyncStatus {
    OFFLINE,
    SYNCING,
    LIVE,
    ERROR
}

data class LedgerSyncState(
    val status: LedgerSyncStatus = LedgerSyncStatus.OFFLINE,
    val scopeLabel: String = "Local Only",
    val syncedPartiesCount: Int = 0,
    val syncedTransactionsCount: Int = 0,
    val lastSyncedAtMillis: Long = 0L,
    val errorMessage: String? = null
)

@Keep
@IgnoreExtraProperties
data class CloudParty(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val town: String = "",
    val partyType: String = "Distributor",
    val openingBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val deleted: Boolean = false,
    val updatedAtMillis: Double = 0.0,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudTransactionItem(
    val itemId: String = "",
    val itemName: String = "",
    val ctns: Int = 0,
    val pkts: Int = 0,
    val bdls: Int = 0,
    val ctnKgs: Double = 0.0,
    val pktKgs: Double = 0.0,
    val bdlKgs: Double = 0.0,
    val kgs: Double = 0.0,
    val ratePerKg: Double = 0.0,
    val unit: String = "Ctn",
    val quantity: Double = 0.0,
    val unitPrice: Double = 0.0,
    val itemDiscountRs: Double = 0.0,
    val itemDiscountPercent: Double = 0.0,
    val finalRate: Double = 0.0,
    val amount: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class CloudTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val partyId: String = "",
    val partyName: String = "",
    val type: String = "SALE",
    val invoiceNo: String = "",
    val items: List<CloudTransactionItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val previousBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val notes: String = "",
    val dateMillis: Double = 0.0,
    val deleted: Boolean = false,
    val updatedAtMillis: Double = 0.0,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class LedgerCloudSyncManager(
    context: Context,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    )
) {
    private val appContext = context.applicationContext
    private val tag = "LedgerCloudSync"
    private val auth = FirebaseAuth.getInstance()
    private val db = TravelKhataDatabase.getInstance(appContext)
    private val partyDao = db.partyDao()
    private val transactionDao = db.transactionDao()

    private val teamPrefs = appContext.getSharedPreferences("team_workspace_prefs", Context.MODE_PRIVATE)
    private val tsPrefs = appContext.getSharedPreferences("ledger_sync_timestamps", Context.MODE_PRIVATE)

    private val inFlightPartyIds = ConcurrentHashMap.newKeySet<String>()
    private val inFlightTxIds = ConcurrentHashMap.newKeySet<String>()
    private val cachedMemberUids = ConcurrentHashMap<String, Pair<Long, List<String>>>()

    private fun activeTeamId(): String = teamPrefs.getString("active_team_id", "").orEmpty()

    private fun activeScopeKey(uid: String, teamId: String): String =
        if (teamId.isNotBlank()) "team_$teamId" else "user_$uid"

    private fun partyTimestampKey(scopeKey: String, id: String) = "p_${scopeKey}_$id"
    private fun txTimestampKey(scopeKey: String, id: String) = "t_${scopeKey}_$id"

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { "rec_${System.currentTimeMillis()}" }
    }

    private fun safeAmount(value: Double): Double =
        if (value.isFinite()) value.coerceIn(-MAX_AMOUNT_ABS, MAX_AMOUNT_ABS) else 0.0

    private fun safeTxType(raw: String): String =
        if (raw in VALID_TRANSACTION_TYPES) raw else "SALE"

    private suspend fun resolveMemberUids(uid: String, teamId: String): List<String> {
        if (teamId.isBlank()) return listOf(uid)
        val now = System.currentTimeMillis()
        cachedMemberUids[teamId]?.let { (cachedAt, uids) ->
            if (now - cachedAt < 30_000L && uid in uids) return uids
        }
        return try {
            val snap = firestore.collection("teams").document(teamId).get().await()
            val list = (snap.get("memberUids") as? List<*>)
                ?.mapNotNull { (it as? String)?.takeIf { s -> s.isNotBlank() && s.length <= 128 } }
                ?.toMutableList()
                ?: mutableListOf()
            if (uid !in list) list.add(uid)
            val normalized = list.distinct().take(50)
            cachedMemberUids[teamId] = now to normalized
            normalized
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            listOf(uid)
        }
    }

    private fun partyCollection(uid: String, teamId: String) =
        if (teamId.isNotBlank()) {
            firestore.collection("teams").document(teamId).collection("parties")
        } else {
            firestore.collection("users").document(uid).collection("parties")
        }

    private fun txCollection(uid: String, teamId: String) =
        if (teamId.isNotBlank()) {
            firestore.collection("teams").document(teamId).collection("transactions")
        } else {
            firestore.collection("users").document(uid).collection("transactions")
        }

    // --- REAL-TIME LISTENERS (Firestore -> Local Room) ---

    fun observeCloudParties(uid: String, teamId: String): Flow<Int> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required" }
        val scopeKey = activeScopeKey(uid, teamId)
        val baseCol = partyCollection(uid, teamId)
        val query = if (teamId.isNotBlank()) {
            baseCol.whereArrayContains("memberUids", uid)
        } else {
            baseCol
        }
        val path = baseCol.path

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    val cloudItems = snapshot.toObjects(
                        CloudParty::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val editor = tsPrefs.edit()
                    var tsChanged = false
                    var activeCount = 0

                    for (cloud in cloudItems) {
                        if (cloud.id.isBlank()) continue
                        if (!cloud.deleted) activeCount++
                        if (cloud.id in inFlightPartyIds) continue

                        val tsKey = partyTimestampKey(scopeKey, cloud.id)
                        val lastApplied = tsPrefs.getLong(tsKey, -1L)
                        val cloudTime = cloud.updatedAtMillis.toLong().coerceAtLeast(0L)

                        if (cloudTime < lastApplied) continue

                        val local = partyDao.getById(cloud.id)
                        if (cloud.deleted) {
                            if (local != null) {
                                partyDao.deleteById(cloud.id)
                            }
                            if (cloudTime > lastApplied) {
                                editor.putLong(tsKey, cloudTime)
                                tsChanged = true
                            }
                        } else {
                            val shouldUpsert = local == null ||
                                cloudTime > lastApplied ||
                                local.name != cloud.name ||
                                local.phone != cloud.phone ||
                                local.address != cloud.address ||
                                local.partyType != cloud.partyType ||
                                local.openingBalance != cloud.openingBalance ||
                                local.currentBalance != cloud.currentBalance
                            if (shouldUpsert) {
                                partyDao.upsert(
                                    PartyEntity(
                                        id = cloud.id,
                                        name = cloud.name,
                                        phone = cloud.phone,
                                        address = cloud.address,
                                        partyType = cloud.partyType.ifBlank { "Distributor" },
                                        openingBalance = cloud.openingBalance,
                                        currentBalance = cloud.currentBalance,
                                        createdAt = cloud.createdAt?.toDate()?.time
                                            ?: local?.createdAt
                                            ?: cloudTime.takeIf { it > 0L }
                                            ?: System.currentTimeMillis()
                                    )
                                )
                            }
                            if (cloudTime > lastApplied) {
                                editor.putLong(tsKey, cloudTime)
                                tsChanged = true
                            }
                        }
                    }

                    if (tsChanged) editor.apply()
                    activeCount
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

    fun observeCloudTransactions(uid: String, teamId: String): Flow<Int> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required" }
        val scopeKey = activeScopeKey(uid, teamId)
        val baseCol = txCollection(uid, teamId)
        val query = if (teamId.isNotBlank()) {
            baseCol.whereArrayContains("memberUids", uid)
        } else {
            baseCol
        }
        val path = baseCol.path

        emitAll(
            query.snapshots()
                .map { snapshot ->
                    val cloudItems = snapshot.toObjects(
                        CloudTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val editor = tsPrefs.edit()
                    var tsChanged = false
                    var activeCount = 0

                    for (cloud in cloudItems) {
                        if (cloud.id.isBlank()) continue
                        if (!cloud.deleted) activeCount++
                        if (cloud.id in inFlightTxIds) continue

                        val tsKey = txTimestampKey(scopeKey, cloud.id)
                        val lastApplied = tsPrefs.getLong(tsKey, -1L)
                        val cloudTime = cloud.updatedAtMillis.toLong().coerceAtLeast(0L)

                        if (cloudTime < lastApplied) continue

                        if (cloud.deleted) {
                            transactionDao.deleteById(cloud.id)
                            if (cloudTime > lastApplied) {
                                editor.putLong(tsKey, cloudTime)
                                tsChanged = true
                            }
                        } else {
                            if (cloudTime == lastApplied && lastApplied > 0L) continue
                            val domainItems = cloud.items.map { it.toDomain() }
                            val itemsJson = serializeTransactionItems(domainItems)
                            val dateMillis = cloud.dateMillis.toLong().takeIf { it > 0L }
                                ?: cloud.createdAt?.toDate()?.time
                                ?: System.currentTimeMillis()
                            transactionDao.upsert(
                                TransactionEntity(
                                    id = cloud.id,
                                    partyId = cloud.partyId,
                                    partyName = cloud.partyName,
                                    type = cloud.type.ifBlank { "SALE" },
                                    invoiceNo = cloud.invoiceNo,
                                    itemsJson = itemsJson,
                                    subtotal = cloud.subtotal,
                                    discountAmount = cloud.discountAmount,
                                    taxAmount = cloud.taxAmount,
                                    totalAmount = cloud.totalAmount,
                                    paidAmount = cloud.paidAmount,
                                    previousBalance = cloud.previousBalance,
                                    currentBalance = cloud.currentBalance,
                                    notes = cloud.notes,
                                    date = dateMillis
                                )
                            )
                            if (cloudTime > lastApplied) {
                                editor.putLong(tsKey, cloudTime)
                                tsChanged = true
                            }
                        }
                    }

                    if (tsChanged) editor.apply()
                    activeCount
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

    // --- PUSH WRITES (Local -> Firestore) ---

    suspend fun pushParty(party: Party, deleted: Boolean = false): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val teamId = activeTeamId()
        val scopeKey = activeScopeKey(uid, teamId)
        val docId = sanitizeDocId(party.id)
        val docRef = partyCollection(uid, teamId).document(docId)
        val nowMillis = System.currentTimeMillis()

        inFlightPartyIds.add(docId)
        return try {
            val cleanName = party.name.trim().take(160).ifBlank { "Unnamed Account" }
            val cleanType = party.partyType.trim().take(40).ifBlank { "Distributor" }
            val cleanPhone = party.phone.trim().take(60)
            val cleanAddress = party.address.trim().take(240)
            val cleanTown = party.town.trim().take(120)
            val memberUids = if (teamId.isNotBlank()) resolveMemberUids(uid, teamId) else emptyList()

            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "name" to cleanName,
                    "phone" to cleanPhone,
                    "address" to cleanAddress,
                    "partyType" to cleanType,
                    "openingBalance" to safeAmount(party.openingBalance),
                    "currentBalance" to safeAmount(party.currentBalance),
                    "deleted" to deleted,
                    "updatedAtMillis" to nowMillis.toDouble(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanTown.isNotBlank()) payload["town"] = cleanTown
                if (teamId.isNotBlank()) payload["memberUids"] = memberUids
                docRef.set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "name" to cleanName,
                    "phone" to cleanPhone,
                    "address" to cleanAddress,
                    "partyType" to cleanType,
                    "openingBalance" to safeAmount(party.openingBalance),
                    "currentBalance" to safeAmount(party.currentBalance),
                    "deleted" to deleted,
                    "updatedAtMillis" to nowMillis.toDouble(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanTown.isNotBlank()) updatePayload["town"] = cleanTown
                if (teamId.isNotBlank()) updatePayload["memberUids"] = memberUids
                docRef.update(updatePayload).await()
            }

            tsPrefs.edit().putLong(partyTimestampKey(scopeKey, docId), nowMillis).apply()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Log.w(tag, "Party sync deferred (${docRef.path}): ${e.localizedMessage}")
            Result.failure(e)
        } finally {
            inFlightPartyIds.remove(docId)
        }
    }

    suspend fun pushTransaction(tx: TransactionRecord, deleted: Boolean = false): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val teamId = activeTeamId()
        val scopeKey = activeScopeKey(uid, teamId)
        val docId = sanitizeDocId(tx.id)
        val docRef = txCollection(uid, teamId).document(docId)
        val nowMillis = System.currentTimeMillis()

        inFlightTxIds.add(docId)
        return try {
            val memberUids = if (teamId.isNotBlank()) resolveMemberUids(uid, teamId) else emptyList()
            val itemMaps: List<Map<String, Any>> = tx.items.take(100).map { it.toCloudMap() }
            val safeDateMillis = if (tx.date > 0L) tx.date.toDouble() else nowMillis.toDouble()
            val existingSnap = docRef.get().await()

            if (!existingSnap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "partyId" to tx.partyId.trim().take(128),
                    "partyName" to tx.partyName.trim().take(160),
                    "type" to safeTxType(tx.type),
                    "invoiceNo" to tx.invoiceNo.trim().take(64),
                    "items" to itemMaps,
                    "subtotal" to safeAmount(tx.subtotal),
                    "discountAmount" to safeAmount(tx.discountAmount),
                    "taxAmount" to safeAmount(tx.taxAmount),
                    "totalAmount" to safeAmount(tx.totalAmount),
                    "paidAmount" to safeAmount(tx.paidAmount),
                    "previousBalance" to safeAmount(tx.previousBalance),
                    "currentBalance" to safeAmount(tx.currentBalance),
                    "notes" to tx.notes.trim().take(1000),
                    "dateMillis" to safeDateMillis,
                    "deleted" to deleted,
                    "updatedAtMillis" to nowMillis.toDouble(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (teamId.isNotBlank()) payload["memberUids"] = memberUids
                docRef.set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "partyId" to tx.partyId.trim().take(128),
                    "partyName" to tx.partyName.trim().take(160),
                    "type" to safeTxType(tx.type),
                    "invoiceNo" to tx.invoiceNo.trim().take(64),
                    "items" to itemMaps,
                    "subtotal" to safeAmount(tx.subtotal),
                    "discountAmount" to safeAmount(tx.discountAmount),
                    "taxAmount" to safeAmount(tx.taxAmount),
                    "totalAmount" to safeAmount(tx.totalAmount),
                    "paidAmount" to safeAmount(tx.paidAmount),
                    "previousBalance" to safeAmount(tx.previousBalance),
                    "currentBalance" to safeAmount(tx.currentBalance),
                    "notes" to tx.notes.trim().take(1000),
                    "dateMillis" to safeDateMillis,
                    "deleted" to deleted,
                    "updatedAtMillis" to nowMillis.toDouble(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (teamId.isNotBlank()) updatePayload["memberUids"] = memberUids
                docRef.update(updatePayload).await()
            }

            tsPrefs.edit().putLong(txTimestampKey(scopeKey, docId), nowMillis).apply()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Log.w(tag, "Transaction sync deferred (${docRef.path}): ${e.localizedMessage}")
            Result.failure(e)
        } finally {
            inFlightTxIds.remove(docId)
        }
    }

    suspend fun pushAllLocalData(
        parties: List<Party>,
        transactions: List<TransactionRecord>
    ): Result<Pair<Int, Int>> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Sign in with Google to sync ledger online"))
        return try {
            val teamId = activeTeamId()
            if (teamId.isNotBlank()) {
                resolveMemberUids(uid, teamId)
            }
            var syncedParties = 0
            var syncedTxs = 0
            for (party in parties) {
                if (party.id.isNotBlank() && pushParty(party, deleted = false).isSuccess) {
                    syncedParties++
                }
            }
            for (tx in transactions) {
                if (tx.id.isNotBlank() && pushTransaction(tx, deleted = false).isSuccess) {
                    syncedTxs++
                }
            }
            Result.success(syncedParties to syncedTxs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "ledger_sync_all")
            Result.failure(e)
        }
    }

    private fun TransactionItem.toCloudMap(): Map<String, Any> = mapOf(
        "itemId" to itemId.take(128),
        "itemName" to itemName.take(160),
        "ctns" to ctns,
        "pkts" to pkts,
        "bdls" to bdls,
        "ctnKgs" to safeAmount(ctnKgs),
        "pktKgs" to safeAmount(pktKgs),
        "bdlKgs" to safeAmount(bdlKgs),
        "kgs" to safeAmount(kgs),
        "ratePerKg" to safeAmount(ratePerKg),
        "unit" to unit.take(24),
        "quantity" to safeAmount(quantity),
        "unitPrice" to safeAmount(unitPrice),
        "itemDiscountRs" to safeAmount(itemDiscountRs),
        "itemDiscountPercent" to safeAmount(itemDiscountPercent),
        "finalRate" to safeAmount(finalRate),
        "amount" to safeAmount(amount)
    )

    private fun CloudTransactionItem.toDomain(): TransactionItem = TransactionItem(
        itemId = itemId,
        itemName = itemName,
        ctns = ctns,
        pkts = pkts,
        bdls = bdls,
        ctnKgs = ctnKgs,
        pktKgs = pktKgs,
        bdlKgs = bdlKgs,
        kgs = kgs,
        ratePerKg = ratePerKg,
        unit = unit.ifBlank { "Ctn" },
        quantity = quantity,
        unitPrice = unitPrice,
        itemDiscountRs = itemDiscountRs,
        itemDiscountPercent = itemDiscountPercent,
        finalRate = finalRate,
        amount = amount
    )
}
