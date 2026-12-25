package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.drive.DriveBackupSummary
import com.example.drive.GoogleDriveBackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class JsonBackupPreview(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val distributionName: String,
    val partiesCount: Int,
    val teaItemsCount: Int,
    val transactionsCount: Int,
    val distPartiesCount: Int,
    val distTransactionsCount: Int,
    val teamMembersCount: Int,
    val teamEntriesCount: Int,
    val companiesCount: Int,
    val rawJson: String
)

object JsonBackupManager {

    fun defaultBackupFileName(timestampMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(timestampMillis))
        return "TravelKhata_Backup_$stamp.json"
    }

    suspend fun generateFormattedJsonBackup(
        context: Context,
        email: String = "",
        uid: String = "manual_local"
    ): Triple<String, DriveBackupSummary, Long> = withContext(Dispatchers.IO) {
        val (rawJson, summary, timestamp) = GoogleDriveBackupManager.buildBackupPayload(
            context = context,
            accountEmail = email.ifBlank { "manual_export@travelkhata.app" },
            accountUid = uid.ifBlank { "manual_local" }
        )
        val pretty = JSONObject(rawJson).toString(2)
        Triple(pretty, summary, timestamp)
    }

    suspend fun exportJsonToUri(
        context: Context,
        destinationUri: Uri,
        email: String = "",
        uid: String = "manual_local"
    ): Result<DriveBackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val (prettyJson, summary, _) = generateFormattedJsonBackup(context, email, uid)
            val outputStream = context.contentResolver.openOutputStream(destinationUri, "wt")
                ?: context.contentResolver.openOutputStream(destinationUri)
                ?: throw IllegalStateException("Could not open destination file for writing")
            outputStream.use { out ->
                out.write(prettyJson.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            summary
        }
    }

    suspend fun createShareableJsonFile(
        context: Context,
        email: String = "",
        uid: String = "manual_local"
    ): Result<Pair<File, DriveBackupSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val (prettyJson, summary, timestamp) = generateFormattedJsonBackup(context, email, uid)
            val dir = File(context.cacheDir, "backups").apply { mkdirs() }
            val file = File(dir, defaultBackupFileName(timestamp))
            FileOutputStream(file).use { out ->
                out.write(prettyJson.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            file to summary
        }
    }

    fun launchShareJsonIntent(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            putExtra(
                Intent.EXTRA_TEXT,
                "Travel Khata Full JSON Backup (${file.name})"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Travel Khata JSON Backup"))
    }

    suspend fun inspectJsonUri(
        context: Context,
        sourceUri: Uri
    ): Result<JsonBackupPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val rawText = context.contentResolver.openInputStream(sourceUri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: throw IllegalStateException("Could not read selected file")

            val trimmed = rawText.trim().removePrefix("\uFEFF")
            if (trimmed.isBlank()) {
                throw IllegalArgumentException("Selected JSON file is empty")
            }

            val root = JSONObject(trimmed)
            val schemaVersion = root.optInt("schemaVersion", 0)
            require(schemaVersion >= 1) {
                "Unsupported file format. Please select a valid Travel Khata JSON backup."
            }
            require(
                root.has("mainKhata") || root.has("distributorLedger") || root.has("distributionProfile")
            ) {
                "This JSON file does not contain Travel Khata backup sections."
            }

            val distProf = root.optJSONObject("distributionProfile")
            val distCompany = root.optJSONObject("distributorCompany")
            val mainKhata = root.optJSONObject("mainKhata") ?: JSONObject()
            val distLedger = root.optJSONObject("distributorLedger") ?: JSONObject()
            val teamSync = root.optJSONObject("teamSync") ?: JSONObject()

            val companiesCount = distCompany?.optJSONArray("companies")?.length()
                ?: if (!distCompany?.optString("activeName", "").isNullOrBlank()) 1 else 0

            JsonBackupPreview(
                schemaVersion = schemaVersion,
                exportedAtMillis = root.optLong("exportedAtMillis", 0L),
                distributionName = distProf?.optString("name", "")?.ifBlank { "Travel Khata" } ?: "Travel Khata",
                partiesCount = mainKhata.optJSONArray("parties")?.length() ?: 0,
                teaItemsCount = mainKhata.optJSONArray("teaItems")?.length() ?: 0,
                transactionsCount = mainKhata.optJSONArray("transactions")?.length() ?: 0,
                distPartiesCount = distLedger.optJSONArray("distParties")?.length() ?: 0,
                distTransactionsCount = distLedger.optJSONArray("distTransactions")?.length() ?: 0,
                teamMembersCount = teamSync.optJSONArray("teamMembers")?.length() ?: 0,
                teamEntriesCount = teamSync.optJSONArray("teamEntries")?.length() ?: 0,
                companiesCount = companiesCount,
                rawJson = trimmed
            )
        }
    }

    suspend fun restoreFromPreview(
        context: Context,
        preview: JsonBackupPreview
    ): Result<DriveBackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            GoogleDriveBackupManager.restoreFromBackupJson(context, preview.rawJson)
        }
    }
}
