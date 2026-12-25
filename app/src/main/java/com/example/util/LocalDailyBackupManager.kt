package com.example.util

import android.content.Context
import android.util.Log
import com.example.drive.GoogleDriveBackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LocalDailyBackupManager {
    private const val TAG = "LocalDailyBackupManager"

    suspend fun performDailyLocalBackup(context: Context, uid: String, email: String = "local_user@travelkhata.app") {
        withContext(Dispatchers.IO) {
            try {
                val prefs = context.applicationContext.getSharedPreferences("local_daily_backup_prefs", Context.MODE_PRIVATE)
                val todayStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                val lastBackupDate = prefs.getString("last_local_backup_date", "") ?: ""

                // Backup once per calendar day automatically to local storage
                if (lastBackupDate == todayStr) {
                    return@withContext
                }

                val (jsonPayload, _, timestamp) = GoogleDriveBackupManager.buildBackupPayload(context, email, uid)
                val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
                val backupFile = File(backupDir, "travel_khata_local_daily_backup_$todayStr.json")
                FileOutputStream(backupFile).use { out ->
                    out.write(jsonPayload.toByteArray(Charsets.UTF_8))
                }

                prefs.edit()
                    .putString("last_local_backup_date", todayStr)
                    .putLong("last_local_backup_timestamp", timestamp)
                    .apply()

                Log.d(TAG, "Daily local backup saved successfully to ${backupFile.absolutePath}")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to perform daily local backup", e)
            }
        }
    }
}
