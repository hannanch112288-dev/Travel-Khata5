package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

data class DistributionProfile(
    val name: String,
    val address: String,
    val city: String,
    val mobile1: String,
    val mobile2: String,
    val logoPath: String = ""
)

class DistributionProfileManager(private val context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("distribution_profile_prefs", Context.MODE_PRIVATE)

    fun getProfile(): DistributionProfile {
        return DistributionProfile(
            name = prefs.getString("dist_name", "Travel Chai Distribution") ?: "Travel Chai Distribution",
            address = prefs.getString("dist_address", "Main Tea Market, Sylhet Road") ?: "Main Tea Market, Sylhet Road",
            city = prefs.getString("dist_city", "Sylhet") ?: "Sylhet",
            mobile1 = prefs.getString("dist_mobile1", "+92 300 1234567") ?: "+92 300 1234567",
            mobile2 = prefs.getString("dist_mobile2", "+92 321 7654321") ?: "+92 321 7654321",
            logoPath = prefs.getString("dist_logo_path", "") ?: ""
        )
    }

    fun saveProfile(profile: DistributionProfile) {
        prefs.edit().apply {
            putString("dist_name", profile.name.trim())
            putString("dist_address", profile.address.trim())
            putString("dist_city", profile.city.trim())
            putString("dist_mobile1", profile.mobile1.trim())
            putString("dist_mobile2", profile.mobile2.trim())
            putString("dist_logo_path", profile.logoPath)
            apply()
        }
    }

    fun saveLogoFromUri(uri: Uri): String? {
        return runCatching {
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return null

            val maxDim = 512
            val largest = max(rawBitmap.width, rawBitmap.height)
            val scaled = if (largest > maxDim) {
                val ratio = maxDim.toFloat() / largest.toFloat()
                val newW = (rawBitmap.width * ratio).toInt().coerceAtLeast(1)
                val newH = (rawBitmap.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(rawBitmap, newW, newH, true).also {
                    if (it != rawBitmap) rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }

            val logoFile = File(context.filesDir, "distribution_logo.jpg")
            FileOutputStream(logoFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            scaled.recycle()

            prefs.edit().putString("dist_logo_path", logoFile.absolutePath).apply()
            logoFile.absolutePath
        }.getOrNull()
    }

    fun removeLogo() {
        val currentPath = prefs.getString("dist_logo_path", "") ?: ""
        if (currentPath.isNotBlank()) {
            runCatching { File(currentPath).delete() }
        }
        runCatching { File(context.filesDir, "distribution_logo.jpg").delete() }
        prefs.edit().remove("dist_logo_path").apply()
    }

    companion object {
        fun loadLogoBitmap(logoPath: String): Bitmap? {
            if (logoPath.isBlank()) return null
            val file = File(logoPath)
            if (!file.exists() || file.length() == 0L) return null
            return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        }
    }
}
