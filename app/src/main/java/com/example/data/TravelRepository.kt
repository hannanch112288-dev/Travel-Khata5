package com.example.data

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class TravelRepository(private val context: Context) {
    private val TAG = "TravelRepository"
    private val db = TravelKhataDatabase.getInstance(context)
    private val partyDao = db.partyDao()
    private val teaItemDao = db.teaItemDao()
    private val transactionDao = db.transactionDao()
    private val cloudSync = LedgerCloudSyncManager(context)
    private val stockCloudSync = StockCloudSyncManager(context)
    val warehouseDirectory = WarehouseDirectory(context)

    fun observeCloudParties(uid: String, teamId: String): Flow<Int> =
        cloudSync.observeCloudParties(uid, teamId)

    fun observeCloudTransactions(uid: String, teamId: String): Flow<Int> =
        cloudSync.observeCloudTransactions(uid, teamId)

    fun observeCloudTeaItems(uid: String, teamId: String): Flow<Int> =
        stockCloudSync.observeCloudTeaItems(uid, teamId)

    suspend fun syncAllLocalToCloud(): Result<Pair<Int, Int>> {
        val localParties = partyDao.getAllOnce().map { it.toDomain() }
        val localTxs = transactionDao.getAllOnce().map { it.toDomain() }
        return cloudSync.pushAllLocalData(localParties, localTxs)
    }

    suspend fun syncAllStockToCloud(): Result<Int> {
        val localItems = teaItemDao.getAllOnce().map { it.toDomain() }
        return stockCloudSync.pushAllLocalItems(localItems)
    }

    fun observeParties(): Flow<List<Party>> =
        partyDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeItems(): Flow<List<TeaItem>> =
        teaItemDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeTransactions(): Flow<List<TransactionRecord>> =
        transactionDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun seedInitialDataIfNeeded() {
        val prefs = context.getSharedPreferences("travel_khata_prefs_v4", Context.MODE_PRIVATE)
        if (prefs.getBoolean("initial_seeded_warehouse_v4", false)) return

        try {
            if (partyDao.count() == 0) {
                partyDao.upsert(
                    Party(
                        id = UUID.randomUUID().toString(),
                        name = "Rahim Tea Trader",
                        phone = "+92 300 1122334",
                        address = "Main Tea Market",
                        partyType = "Distributor",
                        currentBalance = 15400.0
                    ).toEntity()
                )
                partyDao.upsert(
                    Party(
                        id = UUID.randomUUID().toString(),
                        name = "Al-Madina Wholesalers",
                        phone = "+92 321 9876543",
                        address = "Wholesale Bazar",
                        partyType = "Wholesaler",
                        currentBalance = -5200.0
                    ).toEntity()
                )
                partyDao.upsert(
                    Party(
                        id = UUID.randomUUID().toString(),
                        name = "Kashmir Tea & Co.",
                        phone = "+92 333 4455667",
                        address = "City Center",
                        partyType = "Retailer",
                        currentBalance = 8500.0
                    ).toEntity()
                )
            }
            if (teaItemDao.count() == 0) {
                val defaultItems = listOf(
                    TeaItem(
                        id = UUID.randomUUID().toString(),
                        serialNo = 1,
                        name = "Travel Chai 950g Family Pack",
                        category = "CTN",
                        ctnWeightKg = 19.0,
                        pktWeightKg = 0.95,
                        bdlWeightKg = 4.75,
                        pktsPerCtn = 20,
                        bdlsPerCtn = 4,
                        stockCtns = 35,
                        stockPkts = 12,
                        stockBdls = 2,
                        ctnStockKgs = 665.0,
                        pktStockKgs = 11.4,
                        bdlStockKgs = 9.5,
                        stockKgs = 685.9,
                        minStockAlert = 10,
                        purchasePktRate = 300.0,
                        purchaseCtnRate = 6000.0,
                        salePktRate = 340.0,
                        saleCtnRate = 6800.0,
                        pricePerKg = 357.89
                    ),
                    TeaItem(
                        id = UUID.randomUUID().toString(),
                        serialNo = 2,
                        name = "Travel Chai 450g Standard",
                        category = "PKT",
                        ctnWeightKg = 18.0,
                        pktWeightKg = 0.45,
                        bdlWeightKg = 4.5,
                        pktsPerCtn = 40,
                        bdlsPerCtn = 4,
                        stockCtns = 22,
                        stockPkts = 18,
                        stockBdls = 3,
                        ctnStockKgs = 396.0,
                        pktStockKgs = 8.1,
                        bdlStockKgs = 13.5,
                        stockKgs = 417.6,
                        minStockAlert = 8,
                        purchasePktRate = 135.0,
                        purchaseCtnRate = 5400.0,
                        salePktRate = 150.0,
                        saleCtnRate = 6000.0,
                        pricePerKg = 333.33
                    ),
                    TeaItem(
                        id = UUID.randomUUID().toString(),
                        serialNo = 3,
                        name = "Travel Chai Bundle Special",
                        category = "BDL",
                        ctnWeightKg = 20.0,
                        pktWeightKg = 1.0,
                        bdlWeightKg = 5.0,
                        pktsPerCtn = 20,
                        bdlsPerCtn = 4,
                        stockCtns = 15,
                        stockPkts = 0,
                        stockBdls = 6,
                        ctnStockKgs = 300.0,
                        pktStockKgs = 0.0,
                        bdlStockKgs = 30.0,
                        stockKgs = 330.0,
                        minStockAlert = 5,
                        purchasePktRate = 285.0,
                        purchaseCtnRate = 5700.0,
                        salePktRate = 315.0,
                        saleCtnRate = 6300.0,
                        pricePerKg = 315.0
                    ),
                    TeaItem(
                        id = UUID.randomUUID().toString(),
                        serialNo = 4,
                        name = "Travel Chai Loose Hotel Pack",
                        category = "KGS",
                        ctnWeightKg = 25.0,
                        pktWeightKg = 1.0,
                        bdlWeightKg = 5.0,
                        pktsPerCtn = 25,
                        bdlsPerCtn = 5,
                        stockCtns = 4,
                        stockPkts = 10,
                        stockBdls = 2,
                        ctnStockKgs = 100.0,
                        pktStockKgs = 10.0,
                        bdlStockKgs = 10.0,
                        stockKgs = 120.0,
                        minStockAlert = 8,
                        purchasePktRate = 260.0,
                        purchaseCtnRate = 6500.0,
                        salePktRate = 290.0,
                        saleCtnRate = 7250.0,
                        pricePerKg = 290.0
                    )
                )

                defaultItems.forEach { item ->
                    teaItemDao.upsert(item.toEntity())
                }
            }
            prefs.edit().putBoolean("initial_seeded_warehouse_v4", true).apply()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error seeding initial data", e)
        }
    }

    suspend fun saveParty(party: Party): Result<Unit> {
        return try {
            val id = party.id.ifBlank { UUID.randomUUID().toString() }
            val savedParty = party.copy(id = id)
            partyDao.upsert(savedParty.toEntity(idOverride = id))
            if (!Firebase.auth.currentUser?.uid.isNullOrBlank()) {
                cloudSync.pushParty(savedParty, deleted = false)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error saving party", e)
            Result.failure(e)
        }
    }

    suspend fun deleteParty(partyId: String): Result<Unit> {
        return try {
            val existing = partyDao.getById(partyId)
            partyDao.deleteById(partyId)
            if (existing != null && !Firebase.auth.currentUser?.uid.isNullOrBlank()) {
                cloudSync.pushParty(existing.toDomain(), deleted = true)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting party", e)
            Result.failure(e)
        }
    }

    suspend fun saveTeaItem(item: TeaItem): Result<Unit> {
        return try {
            val id = item.id.ifBlank { UUID.randomUUID().toString() }
            val resolvedSerial = if (item.serialNo > 0) {
                item.serialNo
            } else {
                (teaItemDao.maxSerialNo() ?: 0) + 1
            }
            val cleanWarehouse = item.warehouseName.trim().ifBlank { DEFAULT_WAREHOUSE_NAME }
            warehouseDirectory.addWarehouse(cleanWarehouse)
            val finalItem = item.copy(
                id = id,
                serialNo = resolvedSerial,
                warehouseName = cleanWarehouse,
                updatedAt = System.currentTimeMillis()
            )
            teaItemDao.upsert(finalItem.toEntity(idOverride = id))
            if (!Firebase.auth.currentUser?.uid.isNullOrBlank()) {
                stockCloudSync.pushTeaItem(finalItem, deleted = false)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error saving tea item", e)
            Result.failure(e)
        }
    }

    suspend fun adjustStock(
        itemId: String,
        deltaCtns: Int,
        deltaPkts: Int,
        deltaBdls: Int,
        deltaKgs: Double
    ): Result<Unit> {
        return try {
            val existing = teaItemDao.getById(itemId) ?: throw IllegalArgumentException("Item not found")
            val newCtns = (existing.stockCtns + deltaCtns).coerceAtLeast(0)
            val newPkts = (existing.stockPkts + deltaPkts).coerceAtLeast(0)
            val newBdls = (existing.stockBdls + deltaBdls).coerceAtLeast(0)
            val newCtnKgs = (newCtns * existing.ctnWeightKg).coerceAtLeast(0.0)
            val newPktKgs = (newPkts * existing.pktWeightKg).coerceAtLeast(0.0)
            val newBdlKgs = (newBdls * existing.bdlWeightKg).coerceAtLeast(0.0)
            val newTotalKgs = if (deltaCtns == 0 && deltaPkts == 0 && deltaBdls == 0 && deltaKgs != 0.0) {
                (existing.stockKgs + deltaKgs).coerceAtLeast(0.0)
            } else {
                newCtnKgs + newPktKgs + newBdlKgs
            }
            val updated = existing.copy(
                stockCtns = newCtns,
                stockPkts = newPkts,
                stockBdls = newBdls,
                ctnStockKgs = newCtnKgs,
                pktStockKgs = newPktKgs,
                bdlStockKgs = newBdlKgs,
                stockKgs = newTotalKgs,
                updatedAt = System.currentTimeMillis()
            )
            teaItemDao.upsert(updated)
            if (!Firebase.auth.currentUser?.uid.isNullOrBlank()) {
                stockCloudSync.pushTeaItem(updated.toDomain(), deleted = false)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error adjusting stock", e)
            Result.failure(e)
        }
    }

    suspend fun transferStockBetweenWarehouses(
        sourceItemId: String,
        targetWarehouseRaw: String,
        moveCtns: Int,
        movePkts: Int,
        moveBdls: Int,
        moveKgs: Double
    ): Result<Unit> {
        return try {
            val targetWarehouse = targetWarehouseRaw.trim().ifBlank { DEFAULT_WAREHOUSE_NAME }
            if (moveCtns <= 0 && movePkts <= 0 && moveBdls <= 0 && moveKgs <= 0.0) {
                return Result.failure(IllegalArgumentException("Enter a quantity to transfer"))
            }
            var updatedSource: TeaItemEntity? = null
            var updatedTarget: TeaItemEntity? = null
            db.withTransaction {
                val source = teaItemDao.getById(sourceItemId)
                    ?: throw IllegalArgumentException("Source item not found")
                if (source.warehouseName.equals(targetWarehouse, ignoreCase = true)) {
                    throw IllegalArgumentException("Source and destination warehouse must be different")
                }
                val effCtns = moveCtns.coerceIn(0, source.stockCtns)
                val effPkts = movePkts.coerceIn(0, source.stockPkts)
                val effBdls = moveBdls.coerceIn(0, source.stockBdls)
                if (effCtns == 0 && effPkts == 0 && effBdls == 0 && moveKgs <= 0.0) {
                    throw IllegalArgumentException("Not enough stock available to transfer")
                }

                val now = System.currentTimeMillis()
                val srcNewCtns = (source.stockCtns - effCtns).coerceAtLeast(0)
                val srcNewPkts = (source.stockPkts - effPkts).coerceAtLeast(0)
                val srcNewBdls = (source.stockBdls - effBdls).coerceAtLeast(0)
                val srcCtnKgs = srcNewCtns * source.ctnWeightKg
                val srcPktKgs = srcNewPkts * source.pktWeightKg
                val srcBdlKgs = srcNewBdls * source.bdlWeightKg
                val srcTotalKgs = if (effCtns == 0 && effPkts == 0 && effBdls == 0) {
                    (source.stockKgs - moveKgs).coerceAtLeast(0.0)
                } else {
                    (srcCtnKgs + srcPktKgs + srcBdlKgs).coerceAtLeast(0.0)
                }
                val srcSaved = source.copy(
                    stockCtns = srcNewCtns,
                    stockPkts = srcNewPkts,
                    stockBdls = srcNewBdls,
                    ctnStockKgs = srcCtnKgs,
                    pktStockKgs = srcPktKgs,
                    bdlStockKgs = srcBdlKgs,
                    stockKgs = srcTotalKgs,
                    updatedAt = now
                )
                teaItemDao.upsert(srcSaved)
                updatedSource = srcSaved

                val allItems = teaItemDao.getAllOnce()
                val existingTarget = allItems.firstOrNull {
                    it.id != source.id &&
                        it.warehouseName.equals(targetWarehouse, ignoreCase = true) &&
                        it.name.equals(source.name, ignoreCase = true)
                }

                val tgtSaved = if (existingTarget != null) {
                    val tCtns = existingTarget.stockCtns + effCtns
                    val tPkts = existingTarget.stockPkts + effPkts
                    val tBdls = existingTarget.stockBdls + effBdls
                    val tCtnKgs = tCtns * existingTarget.ctnWeightKg
                    val tPktKgs = tPkts * existingTarget.pktWeightKg
                    val tBdlKgs = tBdls * existingTarget.bdlWeightKg
                    val tTotalKgs = if (effCtns == 0 && effPkts == 0 && effBdls == 0) {
                        (existingTarget.stockKgs + moveKgs).coerceAtLeast(0.0)
                    } else {
                        tCtnKgs + tPktKgs + tBdlKgs
                    }
                    existingTarget.copy(
                        stockCtns = tCtns,
                        stockPkts = tPkts,
                        stockBdls = tBdls,
                        ctnStockKgs = tCtnKgs,
                        pktStockKgs = tPktKgs,
                        bdlStockKgs = tBdlKgs,
                        stockKgs = tTotalKgs,
                        updatedAt = now
                    )
                } else {
                    val nextSerial = (teaItemDao.maxSerialNo() ?: 0) + 1
                    val tCtnKgs = effCtns * source.ctnWeightKg
                    val tPktKgs = effPkts * source.pktWeightKg
                    val tBdlKgs = effBdls * source.bdlWeightKg
                    val tTotalKgs = if (effCtns == 0 && effPkts == 0 && effBdls == 0) {
                        moveKgs.coerceAtLeast(0.0)
                    } else {
                        tCtnKgs + tPktKgs + tBdlKgs
                    }
                    source.copy(
                        id = UUID.randomUUID().toString(),
                        serialNo = nextSerial,
                        warehouseName = targetWarehouse,
                        stockCtns = effCtns,
                        stockPkts = effPkts,
                        stockBdls = effBdls,
                        ctnStockKgs = tCtnKgs,
                        pktStockKgs = tPktKgs,
                        bdlStockKgs = tBdlKgs,
                        stockKgs = tTotalKgs,
                        updatedAt = now
                    )
                }
                teaItemDao.upsert(tgtSaved)
                updatedTarget = tgtSaved
            }
            warehouseDirectory.addWarehouse(targetWarehouse)
            if (!Firebase.auth.currentUser?.uid.isNullOrBlank()) {
                updatedSource?.let { stockCloudSync.pushTeaItem(it.toDomain(), deleted = false) }
                updatedTarget?.let { stockCloudSync.pushTeaItem(it.toDomain(), deleted = false) }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error transferring stock", e)
            Result.failure(e)
        }
    }

    suspend fun deleteTeaItem(itemId: String): Result<Unit> {
        return try {
            val existing = teaItemDao.getById(itemId)
            teaItemDao.deleteById(itemId)
            if (existing != null && !Firebase.auth.currentUser?.uid.isNullOrBlank()) {
                stockCloudSync.pushTeaItem(existing.toDomain(), deleted = true)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting tea item", e)
            Result.failure(e)
        }
    }

    suspend fun addTransaction(tx: TransactionRecord): Result<Unit> {
        return try {
            val id = tx.id.ifBlank { UUID.randomUUID().toString() }
            val finalTx = tx.copy(id = id)
            var updatedParty: PartyEntity? = null
            var affectedItems: List<TeaItemEntity> = emptyList()
            db.withTransaction {
                transactionDao.upsert(finalTx.toEntity(idOverride = id))

                if (finalTx.partyId.isNotBlank()) {
                    val party = partyDao.getById(finalTx.partyId)
                    if (party != null) {
                        val delta = balanceDeltaFor(finalTx)
                        val saved = party.copy(currentBalance = party.currentBalance + delta)
                        partyDao.upsert(saved)
                        updatedParty = saved
                    }
                }

                affectedItems = when (finalTx.type) {
                    "PURCHASE", "SALE_RETURN" -> adjustInventoryStock(finalTx.items, 1)
                    "SALE" -> adjustInventoryStock(finalTx.items, -1)
                    else -> emptyList()
                }
            }
            syncTransactionToCloud(finalTx, listOfNotNull(updatedParty?.toDomain()), affectedItems.map { it.toDomain() })
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error adding transaction", e)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(tx: TransactionRecord): Result<Unit> {
        return try {
            if (tx.id.isBlank()) throw IllegalArgumentException("Invalid transaction ID")
            var updatedParty: PartyEntity? = null
            var affectedItems: List<TeaItemEntity> = emptyList()
            db.withTransaction {
                transactionDao.deleteById(tx.id)

                if (tx.partyId.isNotBlank()) {
                    val party = partyDao.getById(tx.partyId)
                    if (party != null) {
                        val delta = balanceDeltaFor(tx)
                        val saved = party.copy(currentBalance = party.currentBalance - delta)
                        partyDao.upsert(saved)
                        updatedParty = saved
                    }
                }

                affectedItems = when (tx.type) {
                    "PURCHASE", "SALE_RETURN" -> adjustInventoryStock(tx.items, -1)
                    "SALE" -> adjustInventoryStock(tx.items, 1)
                    else -> emptyList()
                }
            }
            deleteTransactionFromCloud(tx, updatedParty?.toDomain(), affectedItems.map { it.toDomain() })
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting transaction", e)
            Result.failure(e)
        }
    }

    suspend fun updateTransaction(oldTx: TransactionRecord, newTx: TransactionRecord): Result<Unit> {
        return try {
            val id = oldTx.id.ifBlank { newTx.id.ifBlank { UUID.randomUUID().toString() } }
            val finalTx = newTx.copy(id = id)
            val updatedPartyIds = mutableSetOf<String>()
            val updatedItemIds = mutableSetOf<String>()
            db.withTransaction {
                // 1. Reverse old transaction balance and inventory impact
                if (oldTx.partyId.isNotBlank()) {
                    val oldParty = partyDao.getById(oldTx.partyId)
                    if (oldParty != null) {
                        val oldDelta = balanceDeltaFor(oldTx)
                        partyDao.upsert(oldParty.copy(currentBalance = oldParty.currentBalance - oldDelta))
                        updatedPartyIds.add(oldParty.id)
                    }
                }
                val oldAdjusted = when (oldTx.type) {
                    "PURCHASE", "SALE_RETURN" -> adjustInventoryStock(oldTx.items, -1)
                    "SALE" -> adjustInventoryStock(oldTx.items, 1)
                    else -> emptyList()
                }
                oldAdjusted.forEach { updatedItemIds.add(it.id) }

                // 2. Save updated transaction using the same ID
                transactionDao.upsert(finalTx.toEntity(idOverride = id))

                // 3. Apply new transaction balance and inventory impact
                if (finalTx.partyId.isNotBlank()) {
                    val newParty = partyDao.getById(finalTx.partyId)
                    if (newParty != null) {
                        val newDelta = balanceDeltaFor(finalTx)
                        partyDao.upsert(newParty.copy(currentBalance = newParty.currentBalance + newDelta))
                        updatedPartyIds.add(newParty.id)
                    }
                }
                val newAdjusted = when (finalTx.type) {
                    "PURCHASE", "SALE_RETURN" -> adjustInventoryStock(finalTx.items, 1)
                    "SALE" -> adjustInventoryStock(finalTx.items, -1)
                    else -> emptyList()
                }
                newAdjusted.forEach { updatedItemIds.add(it.id) }
            }
            val affectedParties = updatedPartyIds.mapNotNull { partyDao.getById(it)?.toDomain() }
            val affectedItems = updatedItemIds.mapNotNull { teaItemDao.getById(it)?.toDomain() }
            syncTransactionToCloud(finalTx, affectedParties, affectedItems)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error updating transaction", e)
            Result.failure(e)
        }
    }

    private suspend fun syncTransactionToCloud(
        tx: TransactionRecord,
        affectedParties: List<Party>,
        affectedItems: List<TeaItem> = emptyList()
    ) {
        // 1. Team Activity Mirror
        try {
            val teamRepo = TeamRepository(context)
            val entryType = when (tx.type) {
                "SALE" -> "SALE"
                "SALE_RETURN" -> "CLAIM"
                "PAYMENT_IN", "RECOVERY" -> "RECOVERY"
                "EXPENSE" -> "EXPENSE"
                else -> "NOTE"
            }
            val amount = if (tx.type == "PAYMENT_IN" || tx.type == "RECOVERY") tx.paidAmount else tx.totalAmount
            val teamEntry = TeamEntry(
                id = "tx_${tx.id}",
                memberId = "owner",
                memberName = tx.partyName.ifBlank { "Khata User" },
                entryType = entryType,
                partyName = tx.partyName,
                amount = amount,
                notes = "Invoice #${tx.invoiceNo} ${tx.notes}".trim(),
                dateMillis = tx.date
            )
            teamRepo.saveEntry(teamEntry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to mirror transaction to team sync", e)
        }

        // 2. Named-DB Real-Time Firestore Sync (Personal or Active Team Workspace)
        if (!Firebase.auth.currentUser?.uid.isNullOrBlank()) {
            cloudSync.pushTransaction(tx, deleted = false)
            for (party in affectedParties) {
                cloudSync.pushParty(party, deleted = false)
            }
            for (item in affectedItems) {
                stockCloudSync.pushTeaItem(item, deleted = false)
            }
        }
    }

    private suspend fun deleteTransactionFromCloud(
        tx: TransactionRecord,
        updatedParty: Party?,
        affectedItems: List<TeaItem> = emptyList()
    ) {
        try {
            val teamRepo = TeamRepository(context)
            teamRepo.deleteEntry("tx_${tx.id}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete team entry for tx", e)
        }
        if (!Firebase.auth.currentUser?.uid.isNullOrBlank()) {
            cloudSync.pushTransaction(tx, deleted = true)
            if (updatedParty != null) {
                cloudSync.pushParty(updatedParty, deleted = false)
            }
            for (item in affectedItems) {
                stockCloudSync.pushTeaItem(item, deleted = false)
            }
        }
    }

    private fun balanceDeltaFor(tx: TransactionRecord): Double = when (tx.type) {
        "SALE" -> (tx.totalAmount - tx.paidAmount)
        "SALE_RETURN" -> -(tx.totalAmount - tx.paidAmount)
        "CLAIM" -> -tx.totalAmount
        "PURCHASE" -> -(tx.totalAmount - tx.paidAmount)
        "PAYMENT_IN" -> -tx.paidAmount
        "PAYMENT_OUT" -> tx.paidAmount
        "EXPENSE" -> 0.0
        else -> 0.0
    }

    private suspend fun adjustInventoryStock(txItems: List<TransactionItem>, sign: Int): List<TeaItemEntity> {
        val updated = mutableListOf<TeaItemEntity>()
        for (txItem in txItems) {
            if (txItem.itemId.isBlank()) continue
            val stockItem = teaItemDao.getById(txItem.itemId) ?: continue
            val updatedCtns = (stockItem.stockCtns + sign * txItem.ctns).coerceAtLeast(0)
            val updatedPkts = (stockItem.stockPkts + sign * txItem.pkts).coerceAtLeast(0)
            val updatedBdls = (stockItem.stockBdls + sign * txItem.bdls).coerceAtLeast(0)
            val updatedCtnKgs = updatedCtns * stockItem.ctnWeightKg
            val updatedPktKgs = updatedPkts * stockItem.pktWeightKg
            val updatedBdlKgs = updatedBdls * stockItem.bdlWeightKg
            val updatedTotalKgs = (updatedCtnKgs + updatedPktKgs + updatedBdlKgs).coerceAtLeast(0.0)
            val saved = stockItem.copy(
                stockCtns = updatedCtns,
                stockPkts = updatedPkts,
                stockBdls = updatedBdls,
                ctnStockKgs = updatedCtnKgs,
                pktStockKgs = updatedPktKgs,
                bdlStockKgs = updatedBdlKgs,
                stockKgs = updatedTotalKgs,
                updatedAt = System.currentTimeMillis()
            )
            teaItemDao.upsert(saved)
            updated.add(saved)
        }
        return updated
    }
}
