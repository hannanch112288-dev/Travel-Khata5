package com.example.data

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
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
            partyDao.upsert(party.toEntity(idOverride = id))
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
            partyDao.deleteById(partyId)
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
            teaItemDao.upsert(
                item.copy(
                    serialNo = resolvedSerial,
                    updatedAt = System.currentTimeMillis()
                ).toEntity(idOverride = id)
            )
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
            teaItemDao.upsert(
                existing.copy(
                    stockCtns = newCtns,
                    stockPkts = newPkts,
                    stockBdls = newBdls,
                    ctnStockKgs = newCtnKgs,
                    pktStockKgs = newPktKgs,
                    bdlStockKgs = newBdlKgs,
                    stockKgs = newTotalKgs,
                    updatedAt = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error adjusting stock", e)
            Result.failure(e)
        }
    }

    suspend fun deleteTeaItem(itemId: String): Result<Unit> {
        return try {
            teaItemDao.deleteById(itemId)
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
            db.withTransaction {
                val id = tx.id.ifBlank { UUID.randomUUID().toString() }
                transactionDao.upsert(tx.toEntity(idOverride = id))

                if (tx.partyId.isNotBlank()) {
                    val party = partyDao.getById(tx.partyId)
                    if (party != null) {
                        val delta = balanceDeltaFor(tx)
                        partyDao.upsert(party.copy(currentBalance = party.currentBalance + delta))
                    }
                }

                when (tx.type) {
                    "PURCHASE", "SALE_RETURN" -> adjustInventoryStock(tx.items, 1)
                    "SALE" -> adjustInventoryStock(tx.items, -1)
                }
            }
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
            db.withTransaction {
                transactionDao.deleteById(tx.id)

                if (tx.partyId.isNotBlank()) {
                    val party = partyDao.getById(tx.partyId)
                    if (party != null) {
                        val delta = balanceDeltaFor(tx)
                        partyDao.upsert(party.copy(currentBalance = party.currentBalance - delta))
                    }
                }

                when (tx.type) {
                    "PURCHASE", "SALE_RETURN" -> adjustInventoryStock(tx.items, -1)
                    "SALE" -> adjustInventoryStock(tx.items, 1)
                }
            }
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
            db.withTransaction {
                // 1. Reverse old transaction balance and inventory impact
                if (oldTx.partyId.isNotBlank()) {
                    val oldParty = partyDao.getById(oldTx.partyId)
                    if (oldParty != null) {
                        val oldDelta = balanceDeltaFor(oldTx)
                        partyDao.upsert(oldParty.copy(currentBalance = oldParty.currentBalance - oldDelta))
                    }
                }
                when (oldTx.type) {
                    "PURCHASE", "SALE_RETURN" -> adjustInventoryStock(oldTx.items, -1)
                    "SALE" -> adjustInventoryStock(oldTx.items, 1)
                }

                // 2. Save updated transaction using the same ID
                val id = oldTx.id.ifBlank { newTx.id.ifBlank { UUID.randomUUID().toString() } }
                val finalTx = newTx.copy(id = id)
                transactionDao.upsert(finalTx.toEntity(idOverride = id))

                // 3. Apply new transaction balance and inventory impact
                if (finalTx.partyId.isNotBlank()) {
                    val newParty = partyDao.getById(finalTx.partyId)
                    if (newParty != null) {
                        val newDelta = balanceDeltaFor(finalTx)
                        partyDao.upsert(newParty.copy(currentBalance = newParty.currentBalance + newDelta))
                    }
                }
                when (finalTx.type) {
                    "PURCHASE", "SALE_RETURN" -> adjustInventoryStock(finalTx.items, 1)
                    "SALE" -> adjustInventoryStock(finalTx.items, -1)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error updating transaction", e)
            Result.failure(e)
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

    private suspend fun adjustInventoryStock(txItems: List<TransactionItem>, sign: Int) {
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
            teaItemDao.upsert(
                stockItem.copy(
                    stockCtns = updatedCtns,
                    stockPkts = updatedPkts,
                    stockBdls = updatedBdls,
                    ctnStockKgs = updatedCtnKgs,
                    pktStockKgs = updatedPktKgs,
                    bdlStockKgs = updatedBdlKgs,
                    stockKgs = updatedTotalKgs,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }
}
