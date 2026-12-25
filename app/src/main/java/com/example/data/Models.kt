package com.example.data

data class Party(
    val id: String = "",
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val town: String = "",
    val partyType: String = "Distributor", // Distributor, Wholesaler, Retailer
    val openingBalance: Double = 0.0,
    val currentBalance: Double = 0.0, // Positive = Receivable (They owe us), Negative = Payable (We owe them)
    val createdAt: Long = System.currentTimeMillis()
)

const val DEFAULT_WAREHOUSE_NAME = "Main Warehouse"

data class TeaItem(
    val id: String = "",
    val serialNo: Int = 0,
    val name: String = "",
    val category: String = "CTN", // Only: CTN, PKT, BDL, KGS
    val warehouseName: String = DEFAULT_WAREHOUSE_NAME,
    // Separate weight (KGS) for each unit
    val ctnWeightKg: Double = 20.0,
    val pktWeightKg: Double = 1.0,
    val bdlWeightKg: Double = 5.0,
    // Packing counts
    val pktsPerCtn: Int = 20,
    val bdlsPerCtn: Int = 4,
    // Quantities per unit
    val stockCtns: Int = 0,
    val stockPkts: Int = 0,
    val stockBdls: Int = 0,
    // Separate KGS stock per unit + combined total
    val ctnStockKgs: Double = 0.0,
    val pktStockKgs: Double = 0.0,
    val bdlStockKgs: Double = 0.0,
    val stockKgs: Double = 0.0,
    val minStockAlert: Int = 5,
    // Purchase Rate (PKT -> Auto CTN)
    val purchasePktRate: Double = 0.0,
    val purchaseCtnRate: Double = 0.0,
    // Sale Rate (PKT -> Auto CTN)
    val salePktRate: Double = 0.0,
    val saleCtnRate: Double = 0.0,
    // Derived sale rate per KG for billing compatibility
    val pricePerKg: Double = 0.0,
    val updatedAt: Long = System.currentTimeMillis()
)

data class TransactionItem(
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
    // Wholesale invoice breakdown fields
    val unit: String = "Ctn", // Ctn, Pkt, Bdl, Kg
    val quantity: Double = 0.0,
    val unitPrice: Double = 0.0,
    val itemDiscountRs: Double = 0.0,
    val itemDiscountPercent: Double = 0.0,
    val finalRate: Double = 0.0,
    val amount: Double = 0.0
)

data class TransactionRecord(
    val id: String = "",
    val partyId: String = "",
    val partyName: String = "",
    val type: String = "SALE", // SALE, PURCHASE, PAYMENT_IN, PAYMENT_OUT
    val invoiceNo: String = "",
    val items: List<TransactionItem> = emptyList(),
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val previousBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val notes: String = "",
    val date: Long = System.currentTimeMillis()
)
