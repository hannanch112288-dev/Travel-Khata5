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

private val VALID_STOCK_CATEGORIES = setOf("CTN", "PKT", "BDL", "KGS")

enum class StockSyncStatus {
    OFFLINE,
    SYNCING,
    LIVE,
    ERROR
}

data class StockSyncState(
    val status: StockSyncStatus = StockSyncStatus.OFFLINE,
    val scopeLabel: String = "Local Only",
    val syncedItemCount: Int = 0,
    val lastSyncedAtMillis: Long = 0L,
    val errorMessage: String? = null
)

@Keep
@IgnoreExtraProperties
data class CloudTeaItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val serialNo: Int = 0,
    val name: String = "",
    val category: String = "CTN",
    val warehouseName: String = DEFAULT_WAREHOUSE_NAME,
    val ctnWeightKg: Double = 20.0,
    val pktWeightKg: Double = 1.0,
    val bdlWeightKg: Double = 5.0,
    val pktsPerCtn: Int = 20,
    val bdlsPerCtn: Int = 4,
    val stockCtns: Int = 0,
    val stockPkts: Int = 0,
    val stockBdls: Int = 0,
    val ctnStockKgs: Double = 0.0,
    val pktStockKgs: Double = 0.0,
    val bdlStockKgs: Double = 0.0,
    val stockKgs: Double = 0.0,
    val minStockAlert: Int = 5,
    val purchasePktRate: Double = 0.0,
    val purchaseCtnRate: Double = 0.0,
    val salePktRate: Double = 0.0,
    val saleCtnRate: Double = 0.0,
    val pricePerKg: Double = 0.0,
    val deleted: Boolean = false,
    val updatedAtMillis: Double = 0.0,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class StockCloudSyncManager(
    context: Context,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    )
) {
    private val appContext = context.applicationContext
    private val tag = "StockCloudSync"
    private val auth = FirebaseAuth.getInstance()
    private val db = TravelKhataDatabase.getInstance(appContext)
    private val teaItemDao = db.teaItemDao()

    private val teamPrefs = appContext.getSharedPreferences("team_workspace_prefs", Context.MODE_PRIVATE)
    private val tsPrefs = appContext.getSharedPreferences("stock_sync_timestamps", Context.MODE_PRIVATE)

    private val inFlightIds = ConcurrentHashMap.newKeySet<String>()
    private val cachedMemberUids = ConcurrentHashMap<String, Pair<Long, List<String>>>()

    private fun activeTeamId(): String = teamPrefs.getString("active_team_id", "").orEmpty()

    private fun activeScopeKey(uid: String, teamId: String): String =
        if (teamId.isNotBlank()) "team_$teamId" else "user_$uid"

    private fun tsKey(scopeKey: String, id: String) = "w_${scopeKey}_$id"

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        return cleaned.ifBlank { "item_${System.currentTimeMillis()}" }
    }

    private fun safeNonNegative(value: Double, max: Double): Double =
        if (value.isFinite()) value.coerceIn(0.0, max) else 0.0

    private fun safeCategory(raw: String): String {
        val upper = raw.trim().uppercase()
        return if (upper in VALID_STOCK_CATEGORIES) upper else "CTN"
    }

    private fun collectionRef(uid: String, teamId: String) =
        if (teamId.isNotBlank()) {
            firestore.collection("teams").document(teamId).collection("teaItems")
        } else {
            firestore.collection("users").document(uid).collection("teaItems")
        }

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

    fun observeCloudTeaItems(uid: String, teamId: String): Flow<Int> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required" }
        val scopeKey = activeScopeKey(uid, teamId)
        val baseCol = collectionRef(uid, teamId)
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
                        CloudTeaItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    val editor = tsPrefs.edit()
                    var tsChanged = false
                    var activeCount = 0

                    for (cloud in cloudItems) {
                        if (cloud.id.isBlank()) continue
                        if (!cloud.deleted) activeCount++
                        if (cloud.id in inFlightIds) continue

                        val key = tsKey(scopeKey, cloud.id)
                        val lastApplied = tsPrefs.getLong(key, -1L)
                        val cloudTime = cloud.updatedAtMillis.toLong().coerceAtLeast(0L)

                        if (cloudTime < lastApplied) continue

                        if (cloud.deleted) {
                            teaItemDao.deleteById(cloud.id)
                            if (cloudTime > lastApplied) {
                                editor.putLong(key, cloudTime)
                                tsChanged = true
                            }
                        } else {
                            if (cloudTime == lastApplied && lastApplied > 0L) continue
                            val cleanWarehouse = cloud.warehouseName.trim().ifBlank { DEFAULT_WAREHOUSE_NAME }.take(100)
                            teaItemDao.upsert(
                                TeaItemEntity(
                                    id = cloud.id,
                                    serialNo = cloud.serialNo.coerceAtLeast(0),
                                    name = cloud.name,
                                    category = safeCategory(cloud.category),
                                    warehouseName = cleanWarehouse,
                                    ctnWeightKg = cloud.ctnWeightKg,
                                    pktWeightKg = cloud.pktWeightKg,
                                    bdlWeightKg = cloud.bdlWeightKg,
                                    pktsPerCtn = cloud.pktsPerCtn.coerceAtLeast(0),
                                    bdlsPerCtn = cloud.bdlsPerCtn.coerceAtLeast(0),
                                    stockCtns = cloud.stockCtns.coerceAtLeast(0),
                                    stockPkts = cloud.stockPkts.coerceAtLeast(0),
                                    stockBdls = cloud.stockBdls.coerceAtLeast(0),
                                    ctnStockKgs = cloud.ctnStockKgs.coerceAtLeast(0.0),
                                    pktStockKgs = cloud.pktStockKgs.coerceAtLeast(0.0),
                                    bdlStockKgs = cloud.bdlStockKgs.coerceAtLeast(0.0),
                                    stockKgs = cloud.stockKgs.coerceAtLeast(0.0),
                                    minStockAlert = cloud.minStockAlert.coerceAtLeast(0),
                                    purchasePktRate = cloud.purchasePktRate.coerceAtLeast(0.0),
                                    purchaseCtnRate = cloud.purchaseCtnRate.coerceAtLeast(0.0),
                                    salePktRate = cloud.salePktRate.coerceAtLeast(0.0),
                                    saleCtnRate = cloud.saleCtnRate.coerceAtLeast(0.0),
                                    pricePerKg = cloud.pricePerKg.coerceAtLeast(0.0),
                                    updatedAt = cloudTime.takeIf { it > 0L } ?: System.currentTimeMillis()
                                )
                            )
                            if (cloudTime > lastApplied) {
                                editor.putLong(key, cloudTime)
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

    suspend fun pushTeaItem(item: TeaItem, deleted: Boolean = false): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val teamId = activeTeamId()
        val scopeKey = activeScopeKey(uid, teamId)
        val docId = sanitizeDocId(item.id)
        val docRef = collectionRef(uid, teamId).document(docId)
        val nowMillis = System.currentTimeMillis()

        inFlightIds.add(docId)
        return try {
            val cleanName = item.name.trim().take(160).ifBlank { "Unnamed Tea Item" }
            val cleanWarehouse = item.warehouseName.trim().take(100).ifBlank { DEFAULT_WAREHOUSE_NAME }
            val cleanCategory = safeCategory(item.category)
            val memberUids = if (teamId.isNotBlank()) resolveMemberUids(uid, teamId) else emptyList()

            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "serialNo" to item.serialNo.coerceIn(0, 1_000_000),
                    "name" to cleanName,
                    "category" to cleanCategory,
                    "warehouseName" to cleanWarehouse,
                    "ctnWeightKg" to safeNonNegative(item.ctnWeightKg, 100_000.0),
                    "pktWeightKg" to safeNonNegative(item.pktWeightKg, 100_000.0),
                    "bdlWeightKg" to safeNonNegative(item.bdlWeightKg, 100_000.0),
                    "pktsPerCtn" to item.pktsPerCtn.coerceIn(0, 100_000),
                    "bdlsPerCtn" to item.bdlsPerCtn.coerceIn(0, 100_000),
                    "stockCtns" to item.stockCtns.coerceIn(0, 100_000_000),
                    "stockPkts" to item.stockPkts.coerceIn(0, 100_000_000),
                    "stockBdls" to item.stockBdls.coerceIn(0, 100_000_000),
                    "ctnStockKgs" to safeNonNegative(item.ctnStockKgs, 1_000_000_000.0),
                    "pktStockKgs" to safeNonNegative(item.pktStockKgs, 1_000_000_000.0),
                    "bdlStockKgs" to safeNonNegative(item.bdlStockKgs, 1_000_000_000.0),
                    "stockKgs" to safeNonNegative(item.stockKgs, 1_000_000_000.0),
                    "minStockAlert" to item.minStockAlert.coerceIn(0, 1_000_000),
                    "purchasePktRate" to safeNonNegative(item.purchasePktRate, 100_000_000.0),
                    "purchaseCtnRate" to safeNonNegative(item.purchaseCtnRate, 100_000_000.0),
                    "salePktRate" to safeNonNegative(item.salePktRate, 100_000_000.0),
                    "saleCtnRate" to safeNonNegative(item.saleCtnRate, 100_000_000.0),
                    "pricePerKg" to safeNonNegative(item.pricePerKg, 100_000_000.0),
                    "deleted" to deleted,
                    "updatedAtMillis" to nowMillis.toDouble(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (teamId.isNotBlank()) payload["memberUids"] = memberUids
                docRef.set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "serialNo" to item.serialNo.coerceIn(0, 1_000_000),
                    "name" to cleanName,
                    "category" to cleanCategory,
                    "warehouseName" to cleanWarehouse,
                    "ctnWeightKg" to safeNonNegative(item.ctnWeightKg, 100_000.0),
                    "pktWeightKg" to safeNonNegative(item.pktWeightKg, 100_000.0),
                    "bdlWeightKg" to safeNonNegative(item.bdlWeightKg, 100_000.0),
                    "pktsPerCtn" to item.pktsPerCtn.coerceIn(0, 100_000),
                    "bdlsPerCtn" to item.bdlsPerCtn.coerceIn(0, 100_000),
                    "stockCtns" to item.stockCtns.coerceIn(0, 100_000_000),
                    "stockPkts" to item.stockPkts.coerceIn(0, 100_000_000),
                    "stockBdls" to item.stockBdls.coerceIn(0, 100_000_000),
                    "ctnStockKgs" to safeNonNegative(item.ctnStockKgs, 1_000_000_000.0),
                    "pktStockKgs" to safeNonNegative(item.pktStockKgs, 1_000_000_000.0),
                    "bdlStockKgs" to safeNonNegative(item.bdlStockKgs, 1_000_000_000.0),
                    "stockKgs" to safeNonNegative(item.stockKgs, 1_000_000_000.0),
                    "minStockAlert" to item.minStockAlert.coerceIn(0, 1_000_000),
                    "purchasePktRate" to safeNonNegative(item.purchasePktRate, 100_000_000.0),
                    "purchaseCtnRate" to safeNonNegative(item.purchaseCtnRate, 100_000_000.0),
                    "salePktRate" to safeNonNegative(item.salePktRate, 100_000_000.0),
                    "saleCtnRate" to safeNonNegative(item.saleCtnRate, 100_000_000.0),
                    "pricePerKg" to safeNonNegative(item.pricePerKg, 100_000_000.0),
                    "deleted" to deleted,
                    "updatedAtMillis" to nowMillis.toDouble(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (teamId.isNotBlank()) updatePayload["memberUids"] = memberUids
                docRef.update(updatePayload).await()
            }

            tsPrefs.edit().putLong(tsKey(scopeKey, docId), nowMillis).apply()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Log.w(tag, "Stock sync deferred (${docRef.path}): ${e.localizedMessage}")
            Result.failure(e)
        } finally {
            inFlightIds.remove(docId)
        }
    }

    suspend fun pushAllLocalItems(items: List<TeaItem>): Result<Int> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Sign in with Google to sync warehouse stock online"))
        return try {
            val teamId = activeTeamId()
            if (teamId.isNotBlank()) {
                resolveMemberUids(uid, teamId)
            }
            var synced = 0
            for (item in items) {
                if (item.id.isNotBlank() && pushTeaItem(item, deleted = false).isSuccess) {
                    synced++
                }
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stock_sync_all")
            Result.failure(e)
        }
    }
}
