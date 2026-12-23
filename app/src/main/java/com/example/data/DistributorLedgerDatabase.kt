package com.example.data

import android.content.Context
import android.util.Log
import androidx.room.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

@Entity(tableName = "dist_parties")
data class DistPartyEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val address: String,
    val partyType: String,
    val openingBalance: Double,
    val currentBalance: Double,
    val createdAt: Long
)

@Entity(tableName = "dist_transactions")
data class DistTransactionEntity(
    @PrimaryKey val id: String,
    val partyId: String,
    val partyName: String,
    val type: String,
    val invoiceNo: String,
    val itemsJson: String,
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val totalAmount: Double,
    val paidAmount: Double,
    val previousBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val notes: String,
    val date: Long
)

private fun DistPartyEntity.toDomain() = Party(
    id = id,
    name = name,
    phone = phone,
    address = address,
    partyType = partyType,
    openingBalance = openingBalance,
    currentBalance = currentBalance,
    createdAt = createdAt
)

private fun Party.toDistEntity(idOverride: String = id) = DistPartyEntity(
    id = idOverride,
    name = name,
    phone = phone,
    address = address,
    partyType = partyType,
    openingBalance = openingBalance,
    currentBalance = currentBalance,
    createdAt = createdAt
)

private fun DistTransactionEntity.toDomain() = TransactionRecord(
    id = id,
    partyId = partyId,
    partyName = partyName,
    type = type,
    invoiceNo = invoiceNo,
    items = deserializeTransactionItems(itemsJson),
    subtotal = subtotal,
    discountAmount = discountAmount,
    taxAmount = taxAmount,
    totalAmount = totalAmount,
    paidAmount = paidAmount,
    previousBalance = previousBalance,
    currentBalance = currentBalance,
    notes = notes,
    date = date
)

private fun TransactionRecord.toDistEntity(idOverride: String = id) = DistTransactionEntity(
    id = idOverride,
    partyId = partyId,
    partyName = partyName,
    type = type,
    invoiceNo = invoiceNo,
    itemsJson = serializeTransactionItems(items),
    subtotal = subtotal,
    discountAmount = discountAmount,
    taxAmount = taxAmount,
    totalAmount = totalAmount,
    paidAmount = paidAmount,
    previousBalance = previousBalance,
    currentBalance = currentBalance,
    notes = notes,
    date = date
)

@Dao
interface DistPartyDao {
    @Query("SELECT * FROM dist_parties ORDER BY name ASC")
    fun observeAll(): Flow<List<DistPartyEntity>>

    @Query("SELECT * FROM dist_parties ORDER BY name ASC")
    suspend fun getAllOnce(): List<DistPartyEntity>

    @Query("SELECT * FROM dist_parties WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DistPartyEntity?

    @Query("SELECT * FROM dist_parties WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getByName(name: String): DistPartyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(party: DistPartyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(parties: List<DistPartyEntity>)

    @Query("DELETE FROM dist_parties WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM dist_parties")
    suspend fun deleteAll()
}

@Dao
interface DistTransactionDao {
    @Query("SELECT * FROM dist_transactions ORDER BY date DESC")
    fun observeAll(): Flow<List<DistTransactionEntity>>

    @Query("SELECT * FROM dist_transactions ORDER BY date DESC")
    suspend fun getAllOnce(): List<DistTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tx: DistTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(txs: List<DistTransactionEntity>)

    @Query("DELETE FROM dist_transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM dist_transactions")
    suspend fun deleteAll()
}

/**
 * Completely isolated Room database exclusively for Distributor Ledger data.
 * Never shares tables or mutates the main Travel Khata database (travel_khata.db).
 */
@Database(
    entities = [DistPartyEntity::class, DistTransactionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class DistributorLedgerDatabase : RoomDatabase() {
    abstract fun distPartyDao(): DistPartyDao
    abstract fun distTransactionDao(): DistTransactionDao

    companion object {
        @Volatile
        private var INSTANCE: DistributorLedgerDatabase? = null

        fun getInstance(context: Context): DistributorLedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DistributorLedgerDatabase::class.java,
                    "distributor_ledger.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class DistributorLedgerRepository(context: Context) {
    private val tag = "DistLedgerRepo"
    private val db = DistributorLedgerDatabase.getInstance(context)
    private val partyDao = db.distPartyDao()
    private val txDao = db.distTransactionDao()

    fun observeParties(): Flow<List<Party>> =
        partyDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeTransactions(): Flow<List<TransactionRecord>> =
        txDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun saveParty(party: Party): Result<Unit> {
        return try {
            val id = party.id.ifBlank { UUID.randomUUID().toString() }
            partyDao.upsert(party.toDistEntity(idOverride = id))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(tag, "Error saving distributor party", e)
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
            Log.e(tag, "Error deleting distributor party", e)
            Result.failure(e)
        }
    }

    suspend fun addTransaction(tx: TransactionRecord): Result<Unit> {
        return try {
            db.withTransaction {
                val txId = tx.id.ifBlank { UUID.randomUUID().toString() }
                val resolvedPartyId = resolveOrCreatePartyId(tx)
                val finalTx = tx.copy(id = txId, partyId = resolvedPartyId)
                txDao.upsert(finalTx.toDistEntity(idOverride = txId))

                if (resolvedPartyId.isNotBlank()) {
                    val party = partyDao.getById(resolvedPartyId)
                    if (party != null) {
                        val delta = distBalanceDeltaFor(finalTx)
                        partyDao.upsert(party.copy(currentBalance = party.currentBalance + delta))
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(tag, "Error adding distributor transaction", e)
            Result.failure(e)
        }
    }

    suspend fun updateTransaction(oldTx: TransactionRecord, newTx: TransactionRecord): Result<Unit> {
        return try {
            db.withTransaction {
                if (oldTx.partyId.isNotBlank()) {
                    val oldParty = partyDao.getById(oldTx.partyId)
                    if (oldParty != null) {
                        val oldDelta = distBalanceDeltaFor(oldTx)
                        partyDao.upsert(oldParty.copy(currentBalance = oldParty.currentBalance - oldDelta))
                    }
                }

                val id = oldTx.id.ifBlank { newTx.id.ifBlank { UUID.randomUUID().toString() } }
                val resolvedPartyId = resolveOrCreatePartyId(newTx)
                val finalTx = newTx.copy(id = id, partyId = resolvedPartyId)
                txDao.upsert(finalTx.toDistEntity(idOverride = id))

                if (resolvedPartyId.isNotBlank()) {
                    val newParty = partyDao.getById(resolvedPartyId)
                    if (newParty != null) {
                        val newDelta = distBalanceDeltaFor(finalTx)
                        partyDao.upsert(newParty.copy(currentBalance = newParty.currentBalance + newDelta))
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(tag, "Error updating distributor transaction", e)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(tx: TransactionRecord): Result<Unit> {
        return try {
            if (tx.id.isBlank()) throw IllegalArgumentException("Invalid transaction ID")
            db.withTransaction {
                txDao.deleteById(tx.id)
                if (tx.partyId.isNotBlank()) {
                    val party = partyDao.getById(tx.partyId)
                    if (party != null) {
                        val delta = distBalanceDeltaFor(tx)
                        partyDao.upsert(party.copy(currentBalance = party.currentBalance - delta))
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(tag, "Error deleting distributor transaction", e)
            Result.failure(e)
        }
    }

    private suspend fun resolveOrCreatePartyId(tx: TransactionRecord): String {
        if (tx.type == "EXPENSE") return ""
        if (tx.type == "CLAIM" && tx.partyId.isBlank() &&
            (tx.partyName.isBlank() || tx.partyName.equals("Company Claim", ignoreCase = true))
        ) {
            return ""
        }
        if ((tx.type == "GIFT_SCHEME" || tx.type == "SPECIAL_SCHEME") && tx.partyId.isBlank() &&
            (tx.partyName.isBlank() || tx.partyName.startsWith("Company", ignoreCase = true))
        ) {
            return ""
        }
        if (tx.partyId.isNotBlank()) {
            val existingById = partyDao.getById(tx.partyId)
            if (existingById != null) return existingById.id
        }
        val cleanName = tx.partyName.trim()
        if (cleanName.isBlank() || cleanName.equals("Cash", ignoreCase = true) ||
            cleanName.equals("Walk-in", ignoreCase = true)
        ) {
            return ""
        }
        val existingByName = partyDao.getByName(cleanName)
        if (existingByName != null) return existingByName.id

        val newId = UUID.randomUUID().toString()
        partyDao.upsert(
            DistPartyEntity(
                id = newId,
                name = cleanName,
                phone = "",
                address = "",
                partyType = "Distributor",
                openingBalance = 0.0,
                currentBalance = 0.0,
                createdAt = System.currentTimeMillis()
            )
        )
        return newId
    }

    private fun distBalanceDeltaFor(tx: TransactionRecord): Double = when (tx.type) {
        "SALE" -> (tx.totalAmount - tx.paidAmount)
        "SALE_RETURN" -> -(tx.totalAmount - tx.paidAmount)
        "CLAIM" -> -tx.totalAmount
        "PURCHASE" -> -(tx.totalAmount - tx.paidAmount)
        "PAYMENT_IN" -> -tx.paidAmount
        "PAYMENT_OUT" -> tx.paidAmount
        "EXPENSE" -> 0.0
        "GIFT_SCHEME" -> 0.0
        "SPECIAL_SCHEME" -> 0.0
        else -> 0.0
    }
}
