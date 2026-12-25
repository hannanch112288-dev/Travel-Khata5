package com.example.drive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.room.withTransaction
import com.example.data.*
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

data class DriveBackupFileInfo(
    val fileId: String,
    val name: String,
    val modifiedTime: String,
    val modifiedMillis: Long,
    val sizeBytes: Long,
    val accountEmail: String
)

data class DriveBackupSummary(
    val partiesCount: Int,
    val itemsCount: Int,
    val transactionsCount: Int,
    val distPartiesCount: Int,
    val distTransactionsCount: Int,
    val teamMembersCount: Int,
    val teamEntriesCount: Int
) {
    fun formatShort(): String =
        "$partiesCount Parties • $transactionsCount Bills • $itemsCount Stock • $distTransactionsCount Dist"
}

sealed class DriveTokenResult {
    data class Success(val accessToken: String) : DriveTokenResult()
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveTokenResult()
    data class Error(val message: String) : DriveTokenResult()
}

sealed class DriveOperationResult<out T> {
    data class Success<T>(val data: T) : DriveOperationResult<T>()
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveOperationResult<Nothing>()
    data class Failure(val message: String) : DriveOperationResult<Nothing>()
}

object GoogleDriveBackupManager {
    private const val TAG = "DriveBackupManager"
    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    private const val BACKUP_FOLDER_NAME = "Travel Khata Backups"
    private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
    private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
    private const val PREFS_NAME = "drive_backup_prefs_v1"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAutoBackupEnabled(context: Context, uid: String): Boolean =
        prefs(context).getBoolean("auto_backup_$uid", true)

    fun setAutoBackupEnabled(context: Context, uid: String, enabled: Boolean) {
        prefs(context).edit().putBoolean("auto_backup_$uid", enabled).apply()
    }

    fun isDriveAuthorized(context: Context, uid: String): Boolean =
        prefs(context).getBoolean("drive_authorized_$uid", false)

    fun setDriveAuthorized(context: Context, uid: String, authorized: Boolean) {
        prefs(context).edit().putBoolean("drive_authorized_$uid", authorized).apply()
    }

    fun getLastBackupTime(context: Context, uid: String): Long =
        prefs(context).getLong("last_backup_at_$uid", 0L)

    fun getLastBackupSummary(context: Context, uid: String): String =
        prefs(context).getString("last_backup_summary_$uid", "") ?: ""

    fun saveLastBackupMeta(context: Context, uid: String, timeMillis: Long, summary: String) {
        prefs(context).edit()
            .putLong("last_backup_at_$uid", timeMillis)
            .putString("last_backup_summary_$uid", summary)
            .putBoolean("drive_authorized_$uid", true)
            .apply()
    }

    suspend fun requestDriveAccessToken(context: Context): DriveTokenResult {
        return try {
            val authClient = Identity.getAuthorizationClient(context.applicationContext)
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .build()
            val result = authClient.authorize(request).await()
            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                if (pendingIntent != null) {
                    DriveTokenResult.NeedsConsent(pendingIntent)
                } else {
                    DriveTokenResult.Error("Google Drive permission intent missing")
                }
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    DriveTokenResult.Success(token)
                } else {
                    DriveTokenResult.Error("Could not obtain Google Drive access token")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Drive authorization failed", e)
            DriveTokenResult.Error(e.localizedMessage ?: "Google Drive authorization failed")
        }
    }

    fun extractTokenFromConsentIntent(context: Context, data: Intent?): String? {
        return try {
            val result = Identity.getAuthorizationClient(context.applicationContext)
                .getAuthorizationResultFromIntent(data)
            result.accessToken
        } catch (e: ApiException) {
            Log.e(TAG, "Drive consent intent error: ${e.statusCode}", e)
            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed parsing Drive consent intent", e)
            null
        }
    }

    private suspend fun clearAccessToken(context: Context, token: String) {
        try {
            Identity.getAuthorizationClient(context.applicationContext)
                .clearToken(ClearTokenRequest.builder().setToken(token).build())
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to clear stale Drive token: ${e.message}")
        }
    }

    suspend fun uploadBackupToDrive(
        context: Context,
        accountEmail: String,
        accountUid: String,
        allowConsentPrompt: Boolean
    ): DriveOperationResult<Pair<Long, DriveBackupSummary>> {
        val tokenRes = requestDriveAccessToken(context)
        return when (tokenRes) {
            is DriveTokenResult.NeedsConsent -> {
                if (allowConsentPrompt) {
                    DriveOperationResult.NeedsConsent(tokenRes.pendingIntent)
                } else {
                    DriveOperationResult.Failure("Drive consent required")
                }
            }
            is DriveTokenResult.Error -> DriveOperationResult.Failure(tokenRes.message)
            is DriveTokenResult.Success -> uploadWithTokenRetry(context, tokenRes.accessToken, accountEmail, accountUid)
        }
    }

    suspend fun uploadWithToken(
        context: Context,
        accessToken: String,
        accountEmail: String,
        accountUid: String
    ): DriveOperationResult<Pair<Long, DriveBackupSummary>> =
        uploadWithTokenRetry(context, accessToken, accountEmail, accountUid)

    private suspend fun uploadWithTokenRetry(
        context: Context,
        initialToken: String,
        accountEmail: String,
        accountUid: String
    ): DriveOperationResult<Pair<Long, DriveBackupSummary>> {
        val firstTry = performUpload(context, initialToken, accountEmail, accountUid)
        if (firstTry.isUnauthorized) {
            clearAccessToken(context, initialToken)
            return when (val refreshed = requestDriveAccessToken(context)) {
                is DriveTokenResult.Success -> performUpload(context, refreshed.accessToken, accountEmail, accountUid).result
                is DriveTokenResult.NeedsConsent -> DriveOperationResult.NeedsConsent(refreshed.pendingIntent)
                is DriveTokenResult.Error -> DriveOperationResult.Failure(refreshed.message)
            }
        }
        return firstTry.result
    }

    suspend fun listBackupsFromDrive(
        context: Context,
        accountEmail: String,
        allowConsentPrompt: Boolean
    ): DriveOperationResult<List<DriveBackupFileInfo>> {
        return when (val tokenRes = requestDriveAccessToken(context)) {
            is DriveTokenResult.NeedsConsent -> {
                if (allowConsentPrompt) DriveOperationResult.NeedsConsent(tokenRes.pendingIntent)
                else DriveOperationResult.Failure("Drive consent required")
            }
            is DriveTokenResult.Error -> DriveOperationResult.Failure(tokenRes.message)
            is DriveTokenResult.Success -> listWithTokenRetry(context, tokenRes.accessToken, accountEmail)
        }
    }

    suspend fun listWithTokenRetry(
        context: Context,
        initialToken: String,
        accountEmail: String
    ): DriveOperationResult<List<DriveBackupFileInfo>> {
        val first = performListBackups(initialToken, accountEmail)
        if (first.isUnauthorized) {
            clearAccessToken(context, initialToken)
            return when (val refreshed = requestDriveAccessToken(context)) {
                is DriveTokenResult.Success -> performListBackups(refreshed.accessToken, accountEmail).result
                is DriveTokenResult.NeedsConsent -> DriveOperationResult.NeedsConsent(refreshed.pendingIntent)
                is DriveTokenResult.Error -> DriveOperationResult.Failure(refreshed.message)
            }
        }
        return first.result
    }

    suspend fun restoreBackupFromDrive(
        context: Context,
        fileId: String,
        allowConsentPrompt: Boolean
    ): DriveOperationResult<DriveBackupSummary> {
        return when (val tokenRes = requestDriveAccessToken(context)) {
            is DriveTokenResult.NeedsConsent -> {
                if (allowConsentPrompt) DriveOperationResult.NeedsConsent(tokenRes.pendingIntent)
                else DriveOperationResult.Failure("Drive consent required")
            }
            is DriveTokenResult.Error -> DriveOperationResult.Failure(tokenRes.message)
            is DriveTokenResult.Success -> restoreWithTokenRetry(context, tokenRes.accessToken, fileId)
        }
    }

    suspend fun restoreWithTokenRetry(
        context: Context,
        initialToken: String,
        fileId: String
    ): DriveOperationResult<DriveBackupSummary> {
        val first = performDownloadAndRestore(context, initialToken, fileId)
        if (first.isUnauthorized) {
            clearAccessToken(context, initialToken)
            return when (val refreshed = requestDriveAccessToken(context)) {
                is DriveTokenResult.Success -> performDownloadAndRestore(context, refreshed.accessToken, fileId).result
                is DriveTokenResult.NeedsConsent -> DriveOperationResult.NeedsConsent(refreshed.pendingIntent)
                is DriveTokenResult.Error -> DriveOperationResult.Failure(refreshed.message)
            }
        }
        return first.result
    }

    private data class HttpAttempt<T>(
        val result: DriveOperationResult<T>,
        val isUnauthorized: Boolean = false
    )

    private suspend fun performUpload(
        context: Context,
        accessToken: String,
        accountEmail: String,
        accountUid: String
    ): HttpAttempt<Pair<Long, DriveBackupSummary>> = withContext(Dispatchers.IO) {
        try {
            val (jsonPayload, summary, timestamp) = buildBackupPayload(context, accountEmail, accountUid)
            val folderId = findOrCreateBackupFolder(accessToken)
                ?: return@withContext HttpAttempt(DriveOperationResult.Failure("Failed to access Google Drive backup folder"), isUnauthorized = true)

            val fileName = backupFileNameForEmail(accountEmail)
            val existingFileId = findExistingFileInFolder(accessToken, folderId, fileName)

            val metadataObj = JSONObject().apply {
                put("name", fileName)
                put("mimeType", "application/json")
                put("description", "Travel Khata complete backup for $accountEmail")
                put("appProperties", JSONObject().apply {
                    put("app", "travel_khata")
                    put("accountEmail", accountEmail.lowercase())
                })
                if (existingFileId == null) {
                    put("parents", JSONArray().put(folderId))
                }
            }

            val boundary = "tk_drive_${UUID.randomUUID().toString().replace("-", "")}"
            val multipartString = buildString {
                append("--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(metadataObj.toString())
                append("\r\n--$boundary\r\n")
                append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                append(jsonPayload)
                append("\r\n--$boundary--")
            }

            val requestBody = multipartString.toRequestBody("multipart/related; boundary=$boundary".toMediaType())
            val reqBuilder = Request.Builder()
                .addHeader("Authorization", "Bearer $accessToken")

            if (existingFileId != null) {
                reqBuilder
                    .url("$DRIVE_UPLOAD_URL/$existingFileId?uploadType=multipart&fields=id,name,modifiedTime")
                    .patch(requestBody)
            } else {
                reqBuilder
                    .url("$DRIVE_UPLOAD_URL?uploadType=multipart&fields=id,name,modifiedTime")
                    .post(requestBody)
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401) {
                    return@withContext HttpAttempt(DriveOperationResult.Failure("Drive session expired"), isUnauthorized = true)
                }
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    Log.e(TAG, "Drive upload failed HTTP ${resp.code}: $err")
                    return@withContext HttpAttempt(DriveOperationResult.Failure("Drive upload error (${resp.code})"))
                }
                saveLastBackupMeta(context, accountUid, timestamp, summary.formatShort())
                HttpAttempt(DriveOperationResult.Success(timestamp to summary))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Drive upload exception", e)
            HttpAttempt(DriveOperationResult.Failure(e.localizedMessage ?: "Failed to upload backup to Google Drive"))
        }
    }

    private suspend fun performListBackups(
        accessToken: String,
        accountEmail: String
    ): HttpAttempt<List<DriveBackupFileInfo>> = withContext(Dispatchers.IO) {
        try {
            val q = "trashed = false and mimeType = 'application/json' and name contains 'travel_khata_backup_'"
            val encodedQ = URLEncoder.encode(q, "UTF-8")
            val fields = URLEncoder.encode("files(id,name,modifiedTime,size,appProperties)", "UTF-8")
            val orderBy = URLEncoder.encode("modifiedTime desc", "UTF-8")
            val url = "$DRIVE_FILES_URL?q=$encodedQ&fields=$fields&orderBy=$orderBy&pageSize=20"

            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401) {
                    return@withContext HttpAttempt(DriveOperationResult.Failure("Drive session expired"), isUnauthorized = true)
                }
                if (!resp.isSuccessful) {
                    return@withContext HttpAttempt(DriveOperationResult.Failure("Failed to list Drive backups (${resp.code})"))
                }
                val body = resp.body?.string().orEmpty()
                val filesArr = JSONObject(body).optJSONArray("files") ?: JSONArray()
                val list = mutableListOf<DriveBackupFileInfo>()
                for (i in 0 until filesArr.length()) {
                    val obj = filesArr.optJSONObject(i) ?: continue
                    val appProps = obj.optJSONObject("appProperties")
                    val propEmail = appProps?.optString("accountEmail", "").orEmpty()
                    val name = obj.optString("name", "")
                    val modTime = obj.optString("modifiedTime", "")
                    val size = obj.optString("size", "0").toLongOrNull() ?: 0L
                    list.add(
                        DriveBackupFileInfo(
                            fileId = obj.optString("id", ""),
                            name = name,
                            modifiedTime = modTime,
                            modifiedMillis = parseIsoTime(modTime),
                            sizeBytes = size,
                            accountEmail = propEmail.ifBlank { accountEmail }
                        )
                    )
                }
                val sorted = list.sortedByDescending {
                    (if (it.accountEmail.equals(accountEmail, ignoreCase = true)) 1_000_000_000_000L else 0L) + it.modifiedMillis
                }
                HttpAttempt(DriveOperationResult.Success(sorted))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Drive list exception", e)
            HttpAttempt(DriveOperationResult.Failure(e.localizedMessage ?: "Failed to check Google Drive backups"))
        }
    }

    private suspend fun performDownloadAndRestore(
        context: Context,
        accessToken: String,
        fileId: String
    ): HttpAttempt<DriveBackupSummary> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$DRIVE_FILES_URL/$fileId?alt=media")
                .addHeader("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val jsonString = httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401) {
                    return@withContext HttpAttempt(DriveOperationResult.Failure("Drive session expired"), isUnauthorized = true)
                }
                if (!resp.isSuccessful) {
                    return@withContext HttpAttempt(DriveOperationResult.Failure("Failed to download backup (${resp.code})"))
                }
                resp.body?.string().orEmpty()
            }

            if (jsonString.isBlank()) {
                return@withContext HttpAttempt(DriveOperationResult.Failure("Backup file is empty"))
            }
            val summary = restoreFromBackupJson(context, jsonString)
            HttpAttempt(DriveOperationResult.Success(summary))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Drive restore exception", e)
            HttpAttempt(DriveOperationResult.Failure(e.localizedMessage ?: "Failed to restore backup from Drive"))
        }
    }

    private fun findOrCreateBackupFolder(accessToken: String): String? {
        val q = "trashed = false and mimeType = 'application/vnd.google-apps.folder' and name = '$BACKUP_FOLDER_NAME'"
        val encodedQ = URLEncoder.encode(q, "UTF-8")
        val searchReq = Request.Builder()
            .url("$DRIVE_FILES_URL?q=$encodedQ&fields=files(id,name)&pageSize=5")
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(searchReq).execute().use { resp ->
            if (resp.code == 401) return null
            if (resp.isSuccessful) {
                val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files")
                if (files != null && files.length() > 0) {
                    val existingId = files.getJSONObject(0).optString("id", "")
                    if (existingId.isNotBlank()) return existingId
                }
            }
        }

        val createObj = JSONObject().apply {
            put("name", BACKUP_FOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
        }
        val createReq = Request.Builder()
            .url("$DRIVE_FILES_URL?fields=id")
            .addHeader("Authorization", "Bearer $accessToken")
            .post(createObj.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()

        httpClient.newCall(createReq).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val id = JSONObject(resp.body?.string().orEmpty()).optString("id", "")
            return id.ifBlank { null }
        }
    }

    private fun findExistingFileInFolder(accessToken: String, folderId: String, fileName: String): String? {
        val safeName = fileName.replace("'", "\\'")
        val q = "trashed = false and '$folderId' in parents and name = '$safeName'"
        val encodedQ = URLEncoder.encode(q, "UTF-8")
        val req = Request.Builder()
            .url("$DRIVE_FILES_URL?q=$encodedQ&fields=files(id)&pageSize=1")
            .addHeader("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files")
            return files?.optJSONObject(0)?.optString("id", "")?.takeIf { it.isNotBlank() }
        }
    }

    suspend fun buildBackupPayload(
        context: Context,
        accountEmail: String,
        accountUid: String
    ): Triple<String, DriveBackupSummary, Long> = withContext(Dispatchers.IO) {
        val mainDb = TravelKhataDatabase.getInstance(context)
        val distDb = DistributorLedgerDatabase.getInstance(context)
        val teamDb = TeamLocalDatabase.getInstance(context)
        val profile = DistributionProfileManager(context).getProfile()

        val parties = mainDb.partyDao().getAllOnce()
        val items = mainDb.teaItemDao().getAllOnce()
        val txs = mainDb.transactionDao().getAllOnce()
        val distParties = distDb.distPartyDao().getAllOnce()
        val distTxs = distDb.distTransactionDao().getAllOnce()
        val teamMembers = teamDb.teamMemberDao().getAllOnce()
        val teamEntries = teamDb.teamEntryDao().getAllOnce()

        val now = System.currentTimeMillis()
        val summary = DriveBackupSummary(
            partiesCount = parties.size,
            itemsCount = items.size,
            transactionsCount = txs.size,
            distPartiesCount = distParties.size,
            distTransactionsCount = distTxs.size,
            teamMembersCount = teamMembers.size,
            teamEntriesCount = teamEntries.size
        )

        val root = JSONObject().apply {
            put("schemaVersion", 1)
            put("exportedAtMillis", now)
            put("accountEmail", accountEmail)
            put("accountUid", accountUid)
            put("distributionProfile", JSONObject().apply {
                put("name", profile.name)
                put("address", profile.address)
                put("city", profile.city)
                put("mobile1", profile.mobile1)
                put("mobile2", profile.mobile2)
            })
            put("distributorCompany", DistributorCompanyManager(context).exportToJson())
            put("mainKhata", JSONObject().apply {
                put("parties", JSONArray().apply {
                    parties.forEach { p ->
                        put(JSONObject().apply {
                            put("id", p.id)
                            put("name", p.name)
                            put("phone", p.phone)
                            put("address", p.address)
                            put("partyType", p.partyType)
                            put("openingBalance", p.openingBalance)
                            put("currentBalance", p.currentBalance)
                            put("createdAt", p.createdAt)
                        })
                    }
                })
                put("teaItems", JSONArray().apply {
                    items.forEach { item ->
                        put(JSONObject().apply {
                            put("id", item.id)
                            put("serialNo", item.serialNo)
                            put("name", item.name)
                            put("category", item.category)
                            put("ctnWeightKg", item.ctnWeightKg)
                            put("pktWeightKg", item.pktWeightKg)
                            put("bdlWeightKg", item.bdlWeightKg)
                            put("pktsPerCtn", item.pktsPerCtn)
                            put("bdlsPerCtn", item.bdlsPerCtn)
                            put("stockCtns", item.stockCtns)
                            put("stockPkts", item.stockPkts)
                            put("stockBdls", item.stockBdls)
                            put("ctnStockKgs", item.ctnStockKgs)
                            put("pktStockKgs", item.pktStockKgs)
                            put("bdlStockKgs", item.bdlStockKgs)
                            put("stockKgs", item.stockKgs)
                            put("minStockAlert", item.minStockAlert)
                            put("purchasePktRate", item.purchasePktRate)
                            put("purchaseCtnRate", item.purchaseCtnRate)
                            put("salePktRate", item.salePktRate)
                            put("saleCtnRate", item.saleCtnRate)
                            put("pricePerKg", item.pricePerKg)
                            put("updatedAt", item.updatedAt)
                        })
                    }
                })
                put("transactions", JSONArray().apply {
                    txs.forEach { tx ->
                        put(JSONObject().apply {
                            put("id", tx.id)
                            put("partyId", tx.partyId)
                            put("partyName", tx.partyName)
                            put("type", tx.type)
                            put("invoiceNo", tx.invoiceNo)
                            put("itemsJson", tx.itemsJson)
                            put("subtotal", tx.subtotal)
                            put("discountAmount", tx.discountAmount)
                            put("taxAmount", tx.taxAmount)
                            put("totalAmount", tx.totalAmount)
                            put("paidAmount", tx.paidAmount)
                            put("previousBalance", tx.previousBalance)
                            put("currentBalance", tx.currentBalance)
                            put("notes", tx.notes)
                            put("date", tx.date)
                        })
                    }
                })
            })
            put("distributorLedger", JSONObject().apply {
                put("distParties", JSONArray().apply {
                    distParties.forEach { p ->
                        put(JSONObject().apply {
                            put("id", p.id)
                            put("name", p.name)
                            put("phone", p.phone)
                            put("address", p.address)
                            put("partyType", p.partyType)
                            put("openingBalance", p.openingBalance)
                            put("currentBalance", p.currentBalance)
                            put("createdAt", p.createdAt)
                        })
                    }
                })
                put("distTransactions", JSONArray().apply {
                    distTxs.forEach { tx ->
                        put(JSONObject().apply {
                            put("id", tx.id)
                            put("partyId", tx.partyId)
                            put("partyName", tx.partyName)
                            put("type", tx.type)
                            put("invoiceNo", tx.invoiceNo)
                            put("itemsJson", tx.itemsJson)
                            put("subtotal", tx.subtotal)
                            put("discountAmount", tx.discountAmount)
                            put("taxAmount", tx.taxAmount)
                            put("totalAmount", tx.totalAmount)
                            put("paidAmount", tx.paidAmount)
                            put("previousBalance", tx.previousBalance)
                            put("currentBalance", tx.currentBalance)
                            put("notes", tx.notes)
                            put("date", tx.date)
                        })
                    }
                })
            })
            put("teamSync", JSONObject().apply {
                put("teamMembers", JSONArray().apply {
                    teamMembers.forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("name", m.name)
                            put("role", m.role)
                            put("phone", m.phone)
                            put("area", m.area)
                            put("dailyTarget", m.dailyTarget)
                            put("active", m.active)
                            put("pendingSync", m.pendingSync)
                            put("deleted", m.deleted)
                            put("updatedAtMillis", m.updatedAtMillis)
                        })
                    }
                })
                put("teamEntries", JSONArray().apply {
                    teamEntries.forEach { e ->
                        put(JSONObject().apply {
                            put("id", e.id)
                            put("memberId", e.memberId)
                            put("memberName", e.memberName)
                            put("entryType", e.entryType)
                            put("partyName", e.partyName)
                            put("amount", e.amount)
                            put("notes", e.notes)
                            put("dateMillis", e.dateMillis)
                            put("pendingSync", e.pendingSync)
                            put("deleted", e.deleted)
                            put("updatedAtMillis", e.updatedAtMillis)
                        })
                    }
                })
            })
        }

        Triple(root.toString(), summary, now)
    }

    suspend fun restoreFromBackupJson(
        context: Context,
        jsonString: String
    ): DriveBackupSummary = withContext(Dispatchers.IO) {
        val root = JSONObject(jsonString)
        val schemaVersion = root.optInt("schemaVersion", 0)
        require(schemaVersion >= 1) { "Invalid Travel Khata backup format" }

        val mainKhata = root.optJSONObject("mainKhata") ?: JSONObject()
        val distLedger = root.optJSONObject("distributorLedger") ?: JSONObject()
        val teamSync = root.optJSONObject("teamSync") ?: JSONObject()

        val parties = parseParties(mainKhata.optJSONArray("parties"))
        val items = parseTeaItems(mainKhata.optJSONArray("teaItems"))
        val txs = parseTransactions(mainKhata.optJSONArray("transactions"))

        val distParties = parseDistParties(distLedger.optJSONArray("distParties"))
        val distTxs = parseDistTransactions(distLedger.optJSONArray("distTransactions"))

        val teamMembers = parseTeamMembers(teamSync.optJSONArray("teamMembers"))
        val teamEntries = parseTeamEntries(teamSync.optJSONArray("teamEntries"))

        context.applicationContext
            .getSharedPreferences("travel_khata_prefs_v4", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("initial_seeded_warehouse_v4", true)
            .apply()

        val mainDb = TravelKhataDatabase.getInstance(context)
        mainDb.withTransaction {
            mainDb.partyDao().deleteAll()
            mainDb.teaItemDao().deleteAll()
            mainDb.transactionDao().deleteAll()
            if (parties.isNotEmpty()) mainDb.partyDao().upsertAll(parties)
            if (items.isNotEmpty()) mainDb.teaItemDao().upsertAll(items)
            if (txs.isNotEmpty()) mainDb.transactionDao().upsertAll(txs)
        }

        val distDb = DistributorLedgerDatabase.getInstance(context)
        distDb.withTransaction {
            distDb.distPartyDao().deleteAll()
            distDb.distTransactionDao().deleteAll()
            if (distParties.isNotEmpty()) distDb.distPartyDao().upsertAll(distParties)
            if (distTxs.isNotEmpty()) distDb.distTransactionDao().upsertAll(distTxs)
        }

        val teamDb = TeamLocalDatabase.getInstance(context)
        teamDb.withTransaction {
            teamDb.teamMemberDao().deleteAll()
            teamDb.teamEntryDao().deleteAll()
            if (teamMembers.isNotEmpty()) teamDb.teamMemberDao().upsertAll(teamMembers)
            if (teamEntries.isNotEmpty()) teamDb.teamEntryDao().upsertAll(teamEntries)
        }

        root.optJSONObject("distributionProfile")?.let { prof ->
            val manager = DistributionProfileManager(context)
            val existingLogo = manager.getProfile().logoPath
            manager.saveProfile(
                DistributionProfile(
                    name = prof.optString("name", "Travel Chai Distribution"),
                    address = prof.optString("address", ""),
                    city = prof.optString("city", ""),
                    mobile1 = prof.optString("mobile1", ""),
                    mobile2 = prof.optString("mobile2", ""),
                    logoPath = existingLogo
                )
            )
        }

        root.optJSONObject("distributorCompany")?.let { companyObj ->
            DistributorCompanyManager(context).importFromJson(companyObj)
        }

        DriveBackupSummary(
            partiesCount = parties.size,
            itemsCount = items.size,
            transactionsCount = txs.size,
            distPartiesCount = distParties.size,
            distTransactionsCount = distTxs.size,
            teamMembersCount = teamMembers.size,
            teamEntriesCount = teamEntries.size
        )
    }

    private fun parseParties(arr: JSONArray?): List<PartyEntity> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").ifBlank { return@mapNotNull null }
            PartyEntity(
                id = id,
                name = o.optString("name", ""),
                phone = o.optString("phone", ""),
                address = o.optString("address", ""),
                partyType = o.optString("partyType", "Retailer"),
                openingBalance = o.optDouble("openingBalance", 0.0),
                currentBalance = o.optDouble("currentBalance", 0.0),
                createdAt = o.optLong("createdAt", System.currentTimeMillis())
            )
        }
    }

    private fun parseTeaItems(arr: JSONArray?): List<TeaItemEntity> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").ifBlank { return@mapNotNull null }
            TeaItemEntity(
                id = id,
                serialNo = o.optInt("serialNo", 0),
                name = o.optString("name", ""),
                category = o.optString("category", "CTN"),
                ctnWeightKg = o.optDouble("ctnWeightKg", 20.0),
                pktWeightKg = o.optDouble("pktWeightKg", 1.0),
                bdlWeightKg = o.optDouble("bdlWeightKg", 5.0),
                pktsPerCtn = o.optInt("pktsPerCtn", 20),
                bdlsPerCtn = o.optInt("bdlsPerCtn", 4),
                stockCtns = o.optInt("stockCtns", 0),
                stockPkts = o.optInt("stockPkts", 0),
                stockBdls = o.optInt("stockBdls", 0),
                ctnStockKgs = o.optDouble("ctnStockKgs", 0.0),
                pktStockKgs = o.optDouble("pktStockKgs", 0.0),
                bdlStockKgs = o.optDouble("bdlStockKgs", 0.0),
                stockKgs = o.optDouble("stockKgs", 0.0),
                minStockAlert = o.optInt("minStockAlert", 5),
                purchasePktRate = o.optDouble("purchasePktRate", 0.0),
                purchaseCtnRate = o.optDouble("purchaseCtnRate", 0.0),
                salePktRate = o.optDouble("salePktRate", 0.0),
                saleCtnRate = o.optDouble("saleCtnRate", 0.0),
                pricePerKg = o.optDouble("pricePerKg", 0.0),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
            )
        }
    }

    private fun parseTransactions(arr: JSONArray?): List<TransactionEntity> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").ifBlank { return@mapNotNull null }
            TransactionEntity(
                id = id,
                partyId = o.optString("partyId", ""),
                partyName = o.optString("partyName", ""),
                type = o.optString("type", "SALE"),
                invoiceNo = o.optString("invoiceNo", ""),
                itemsJson = o.optString("itemsJson", "[]"),
                subtotal = o.optDouble("subtotal", 0.0),
                discountAmount = o.optDouble("discountAmount", 0.0),
                taxAmount = o.optDouble("taxAmount", 0.0),
                totalAmount = o.optDouble("totalAmount", 0.0),
                paidAmount = o.optDouble("paidAmount", 0.0),
                previousBalance = o.optDouble("previousBalance", 0.0),
                currentBalance = o.optDouble("currentBalance", 0.0),
                notes = o.optString("notes", ""),
                date = o.optLong("date", System.currentTimeMillis())
            )
        }
    }

    private fun parseDistParties(arr: JSONArray?): List<DistPartyEntity> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").ifBlank { return@mapNotNull null }
            DistPartyEntity(
                id = id,
                name = o.optString("name", ""),
                phone = o.optString("phone", ""),
                address = o.optString("address", ""),
                partyType = o.optString("partyType", "Distributor"),
                openingBalance = o.optDouble("openingBalance", 0.0),
                currentBalance = o.optDouble("currentBalance", 0.0),
                createdAt = o.optLong("createdAt", System.currentTimeMillis())
            )
        }
    }

    private fun parseDistTransactions(arr: JSONArray?): List<DistTransactionEntity> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").ifBlank { return@mapNotNull null }
            DistTransactionEntity(
                id = id,
                partyId = o.optString("partyId", ""),
                partyName = o.optString("partyName", ""),
                type = o.optString("type", "SALE"),
                invoiceNo = o.optString("invoiceNo", ""),
                itemsJson = o.optString("itemsJson", "[]"),
                subtotal = o.optDouble("subtotal", 0.0),
                discountAmount = o.optDouble("discountAmount", 0.0),
                taxAmount = o.optDouble("taxAmount", 0.0),
                totalAmount = o.optDouble("totalAmount", 0.0),
                paidAmount = o.optDouble("paidAmount", 0.0),
                previousBalance = o.optDouble("previousBalance", 0.0),
                currentBalance = o.optDouble("currentBalance", 0.0),
                notes = o.optString("notes", ""),
                date = o.optLong("date", System.currentTimeMillis())
            )
        }
    }

    private fun parseTeamMembers(arr: JSONArray?): List<TeamMemberEntity> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").ifBlank { return@mapNotNull null }
            TeamMemberEntity(
                id = id,
                name = o.optString("name", ""),
                role = o.optString("role", "Salesman"),
                phone = o.optString("phone", ""),
                area = o.optString("area", ""),
                dailyTarget = o.optDouble("dailyTarget", 0.0),
                active = o.optBoolean("active", true),
                pendingSync = o.optBoolean("pendingSync", false),
                deleted = o.optBoolean("deleted", false),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }
    }

    private fun parseTeamEntries(arr: JSONArray?): List<TeamEntryEntity> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").ifBlank { return@mapNotNull null }
            TeamEntryEntity(
                id = id,
                memberId = o.optString("memberId", ""),
                memberName = o.optString("memberName", ""),
                entryType = o.optString("entryType", "VISIT"),
                partyName = o.optString("partyName", ""),
                amount = o.optDouble("amount", 0.0),
                notes = o.optString("notes", ""),
                dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                pendingSync = o.optBoolean("pendingSync", false),
                deleted = o.optBoolean("deleted", false),
                updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        }
    }

    fun backupFileNameForEmail(email: String): String {
        val clean = email.trim().lowercase().replace(Regex("[^a-z0-9._-]"), "_")
        return "travel_khata_backup_${clean.ifBlank { "account" }}.json"
    }

    private fun parseIsoTime(iso: String): Long {
        if (iso.isBlank()) return 0L
        return try {
            val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }
            fmt.parse(iso)?.time ?: 0L
        } catch (_: Exception) {
            try {
                val fmt2 = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                fmt2.parse(iso)?.time ?: 0L
            } catch (_: Exception) {
                0L
            }
        }
    }
}
