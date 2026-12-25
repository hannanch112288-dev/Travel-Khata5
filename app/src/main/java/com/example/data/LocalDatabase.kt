package com.example.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "parties")
data class PartyEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val address: String,
    val partyType: String,
    val openingBalance: Double,
    val currentBalance: Double,
    val createdAt: Long
)

@Entity(tableName = "tea_items")
data class TeaItemEntity(
    @PrimaryKey val id: String,
    val serialNo: Int = 0,
    val name: String,
    val category: String,
    val warehouseName: String = DEFAULT_WAREHOUSE_NAME,
    val ctnWeightKg: Double = 20.0,
    val pktWeightKg: Double = 1.0,
    val bdlWeightKg: Double = 5.0,
    val pktsPerCtn: Int = 20,
    val bdlsPerCtn: Int = 4,
    val stockCtns: Int,
    val stockPkts: Int,
    val stockBdls: Int = 0,
    val ctnStockKgs: Double = 0.0,
    val pktStockKgs: Double = 0.0,
    val bdlStockKgs: Double = 0.0,
    val stockKgs: Double,
    val minStockAlert: Int = 5,
    val purchasePktRate: Double = 0.0,
    val purchaseCtnRate: Double = 0.0,
    val salePktRate: Double = 0.0,
    val saleCtnRate: Double = 0.0,
    val pricePerKg: Double,
    val updatedAt: Long
)

@Entity(tableName = "transactions")
data class TransactionEntity(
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

fun PartyEntity.toDomain() = Party(
    id = id,
    name = name,
    phone = phone,
    address = address,
    partyType = partyType,
    openingBalance = openingBalance,
    currentBalance = currentBalance,
    createdAt = createdAt
)

fun Party.toEntity(idOverride: String = id) = PartyEntity(
    id = idOverride,
    name = name,
    phone = phone,
    address = address,
    partyType = partyType,
    openingBalance = openingBalance,
    currentBalance = currentBalance,
    createdAt = createdAt
)

fun TeaItemEntity.toDomain() = TeaItem(
    id = id,
    serialNo = serialNo,
    name = name,
    category = category,
    warehouseName = warehouseName.ifBlank { DEFAULT_WAREHOUSE_NAME },
    ctnWeightKg = ctnWeightKg,
    pktWeightKg = pktWeightKg,
    bdlWeightKg = bdlWeightKg,
    pktsPerCtn = pktsPerCtn,
    bdlsPerCtn = bdlsPerCtn,
    stockCtns = stockCtns,
    stockPkts = stockPkts,
    stockBdls = stockBdls,
    ctnStockKgs = ctnStockKgs,
    pktStockKgs = pktStockKgs,
    bdlStockKgs = bdlStockKgs,
    stockKgs = stockKgs,
    minStockAlert = minStockAlert,
    purchasePktRate = purchasePktRate,
    purchaseCtnRate = purchaseCtnRate,
    salePktRate = salePktRate,
    saleCtnRate = saleCtnRate,
    pricePerKg = pricePerKg,
    updatedAt = updatedAt
)

fun TeaItem.toEntity(idOverride: String = id) = TeaItemEntity(
    id = idOverride,
    serialNo = serialNo,
    name = name,
    category = category,
    warehouseName = warehouseName.trim().ifBlank { DEFAULT_WAREHOUSE_NAME },
    ctnWeightKg = ctnWeightKg,
    pktWeightKg = pktWeightKg,
    bdlWeightKg = bdlWeightKg,
    pktsPerCtn = pktsPerCtn,
    bdlsPerCtn = bdlsPerCtn,
    stockCtns = stockCtns,
    stockPkts = stockPkts,
    stockBdls = stockBdls,
    ctnStockKgs = ctnStockKgs,
    pktStockKgs = pktStockKgs,
    bdlStockKgs = bdlStockKgs,
    stockKgs = stockKgs,
    minStockAlert = minStockAlert,
    purchasePktRate = purchasePktRate,
    purchaseCtnRate = purchaseCtnRate,
    salePktRate = salePktRate,
    saleCtnRate = saleCtnRate,
    pricePerKg = pricePerKg,
    updatedAt = updatedAt
)

fun serializeTransactionItems(items: List<TransactionItem>): String {
    val array = JSONArray()
    items.forEach { item ->
        val obj = JSONObject()
        obj.put("itemId", item.itemId)
        obj.put("itemName", item.itemName)
        obj.put("ctns", item.ctns)
        obj.put("pkts", item.pkts)
        obj.put("bdls", item.bdls)
        obj.put("ctnKgs", item.ctnKgs)
        obj.put("pktKgs", item.pktKgs)
        obj.put("bdlKgs", item.bdlKgs)
        obj.put("kgs", item.kgs)
        obj.put("ratePerKg", item.ratePerKg)
        obj.put("unit", item.unit)
        obj.put("quantity", item.quantity)
        obj.put("unitPrice", item.unitPrice)
        obj.put("itemDiscountRs", item.itemDiscountRs)
        obj.put("itemDiscountPercent", item.itemDiscountPercent)
        obj.put("finalRate", item.finalRate)
        obj.put("amount", item.amount)
        array.put(obj)
    }
    return array.toString()
}

fun deserializeTransactionItems(json: String): List<TransactionItem> {
    if (json.isBlank()) return emptyList()
    return try {
        val array = JSONArray(json)
        (0 until array.length()).map { idx ->
            val obj = array.getJSONObject(idx)
            TransactionItem(
                itemId = obj.optString("itemId", ""),
                itemName = obj.optString("itemName", ""),
                ctns = obj.optInt("ctns", 0),
                pkts = obj.optInt("pkts", 0),
                bdls = obj.optInt("bdls", 0),
                ctnKgs = obj.optDouble("ctnKgs", 0.0),
                pktKgs = obj.optDouble("pktKgs", 0.0),
                bdlKgs = obj.optDouble("bdlKgs", 0.0),
                kgs = obj.optDouble("kgs", 0.0),
                ratePerKg = obj.optDouble("ratePerKg", 0.0),
                unit = obj.optString("unit", "Ctn"),
                quantity = obj.optDouble("quantity", 0.0),
                unitPrice = obj.optDouble("unitPrice", 0.0),
                itemDiscountRs = obj.optDouble("itemDiscountRs", 0.0),
                itemDiscountPercent = obj.optDouble("itemDiscountPercent", 0.0),
                finalRate = obj.optDouble("finalRate", 0.0),
                amount = obj.optDouble("amount", 0.0)
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

fun TransactionEntity.toDomain() = TransactionRecord(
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

fun TransactionRecord.toEntity(idOverride: String = id) = TransactionEntity(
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
interface PartyDao {
    @Query("SELECT * FROM parties ORDER BY name ASC")
    fun observeAll(): Flow<List<PartyEntity>>

    @Query("SELECT * FROM parties ORDER BY name ASC")
    suspend fun getAllOnce(): List<PartyEntity>

    @Query("SELECT * FROM parties WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PartyEntity?

    @Query("SELECT COUNT(*) FROM parties")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(party: PartyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(parties: List<PartyEntity>)

    @Query("DELETE FROM parties WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM parties")
    suspend fun deleteAll()
}

@Dao
interface TeaItemDao {
    @Query("SELECT * FROM tea_items ORDER BY CASE WHEN serialNo > 0 THEN 0 ELSE 1 END ASC, serialNo ASC, name ASC")
    fun observeAll(): Flow<List<TeaItemEntity>>

    @Query("SELECT * FROM tea_items ORDER BY CASE WHEN serialNo > 0 THEN 0 ELSE 1 END ASC, serialNo ASC, name ASC")
    suspend fun getAllOnce(): List<TeaItemEntity>

    @Query("SELECT * FROM tea_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TeaItemEntity?

    @Query("SELECT COUNT(*) FROM tea_items")
    suspend fun count(): Int

    @Query("SELECT MAX(serialNo) FROM tea_items")
    suspend fun maxSerialNo(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: TeaItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<TeaItemEntity>)

    @Query("DELETE FROM tea_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tea_items")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY date DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tx: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(txs: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Database(
    entities = [PartyEntity::class, TeaItemEntity::class, TransactionEntity::class],
    version = 8,
    exportSchema = false
)
abstract class TravelKhataDatabase : RoomDatabase() {
    abstract fun partyDao(): PartyDao
    abstract fun teaItemDao(): TeaItemDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        @Volatile
        private var INSTANCE: TravelKhataDatabase? = null

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tea_items ADD COLUMN serialNo INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    UPDATE tea_items
                    SET serialNo = (
                        SELECT COUNT(*)
                        FROM tea_items AS t2
                        WHERE t2.name < tea_items.name OR (t2.name = tea_items.name AND t2.id <= tea_items.id)
                    )
                    WHERE serialNo = 0
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tea_items ADD COLUMN warehouseName TEXT NOT NULL DEFAULT 'Main Warehouse'")
            }
        }

        fun getInstance(context: Context): TravelKhataDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TravelKhataDatabase::class.java,
                    "travel_khata.db"
                )
                    .addMigrations(MIGRATION_6_7, MIGRATION_7_8)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
