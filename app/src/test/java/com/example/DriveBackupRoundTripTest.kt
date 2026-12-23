package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.*
import com.example.drive.GoogleDriveBackupManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DriveBackupRoundTripTest {

    @Test
    fun `backup payload and restore preserves isolated databases and profile`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val mainDb = TravelKhataDatabase.getInstance(context)
        val distDb = DistributorLedgerDatabase.getInstance(context)
        val teamDb = TeamLocalDatabase.getInstance(context)
        val profileManager = DistributionProfileManager(context)

        profileManager.saveProfile(
            DistributionProfile(
                name = "Hannan Chai Co",
                address = "Tea Market",
                city = "Lahore",
                mobile1 = "03001234567",
                mobile2 = "03217654321"
            )
        )

        mainDb.partyDao().upsert(
            PartyEntity("p1", "Main Trader", "03001111111", "Lahore", "Wholesaler", 0.0, 5000.0, 1000L)
        )
        mainDb.teaItemDao().upsert(
            TeaItemEntity(
                id = "i1",
                serialNo = 1,
                name = "Travel Tea 950g",
                category = "CTN",
                stockCtns = 12,
                stockPkts = 5,
                stockKgs = 240.0,
                pricePerKg = 1100.0,
                updatedAt = 2000L
            )
        )
        mainDb.transactionDao().upsert(
            TransactionEntity(
                id = "tx1",
                partyId = "p1",
                partyName = "Main Trader",
                type = "SALE",
                invoiceNo = "INV-101",
                itemsJson = "[]",
                totalAmount = 12500.0,
                paidAmount = 7500.0,
                notes = "Main bill",
                date = 3000L
            )
        )

        distDb.distPartyDao().upsert(
            DistPartyEntity("dp1", "Dist Alpha", "03112223334", "Multan", "Distributor", 0.0, 9000.0, 1500L)
        )
        distDb.distTransactionDao().upsert(
            DistTransactionEntity(
                id = "dtx1",
                partyId = "dp1",
                partyName = "Dist Alpha",
                type = "SALE",
                invoiceNo = "DST-01",
                itemsJson = "[]",
                totalAmount = 9000.0,
                paidAmount = 0.0,
                notes = "Dist bill",
                date = 3500L
            )
        )

        teamDb.teamMemberDao().upsert(
            TeamMemberEntity("tm1", "Ali", "Salesman", "03451234567", "North", 50000.0, true, false, false, 4000L)
        )

        val (json, summary, _) = GoogleDriveBackupManager.buildBackupPayload(
            context = context,
            accountEmail = "user@gmail.com",
            accountUid = "uid-123"
        )

        assertEquals(1, summary.partiesCount)
        assertEquals(1, summary.itemsCount)
        assertEquals(1, summary.transactionsCount)
        assertEquals(1, summary.distPartiesCount)
        assertEquals(1, summary.distTransactionsCount)
        assertEquals(1, summary.teamMembersCount)
        assertTrue(json.contains("user@gmail.com"))

        // Wipe local DBs to simulate switching to a new phone
        mainDb.partyDao().deleteAll()
        mainDb.teaItemDao().deleteAll()
        mainDb.transactionDao().deleteAll()
        distDb.distPartyDao().deleteAll()
        distDb.distTransactionDao().deleteAll()
        teamDb.teamMemberDao().deleteAll()
        profileManager.saveProfile(DistributionProfile("Blank", "", "", "", ""))

        val restoredSummary = GoogleDriveBackupManager.restoreFromBackupJson(context, json)

        assertEquals(1, restoredSummary.partiesCount)
        assertEquals(1, restoredSummary.transactionsCount)
        assertEquals(1, restoredSummary.distTransactionsCount)
        assertEquals("Main Trader", mainDb.partyDao().getAllOnce().first().name)
        assertEquals("Dist Alpha", distDb.distPartyDao().getAllOnce().first().name)
        assertEquals("Hannan Chai Co", profileManager.getProfile().name)
        assertEquals("travel_khata_backup_user_gmail.com.json", GoogleDriveBackupManager.backupFileNameForEmail("User@Gmail.com"))
    }
}
