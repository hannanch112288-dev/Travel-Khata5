package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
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
            logoCache.evictAll()
            logoFile.absolutePath
        }.getOrNull()
    }

    fun removeLogo() {
        val currentPath = prefs.getString("dist_logo_path", "") ?: ""
        if (currentPath.isNotBlank()) {
            runCatching { File(currentPath).delete() }
        }
        runCatching { File(context.filesDir, "distribution_logo.jpg").delete() }
        logoCache.evictAll()
        prefs.edit().remove("dist_logo_path").apply()
    }

    companion object {
        private val logoCache = object : LruCache<String, Bitmap>(8) {}

        fun loadLogoBitmap(logoPath: String): Bitmap? {
            if (logoPath.isBlank()) return null
            val file = File(logoPath)
            if (!file.exists() || file.length() == 0L) return null
            val cacheKey = "${file.absolutePath}|${file.lastModified()}|${file.length()}"
            synchronized(logoCache) {
                logoCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }
            }
            val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
            synchronized(logoCache) {
                logoCache.put(cacheKey, decoded)
            }
            return decoded
        }

        fun loadLogoBitmapUncached(logoPath: String): Bitmap? {
            if (logoPath.isBlank()) return null
            val file = File(logoPath)
            if (!file.exists() || file.length() == 0L) return null
            return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        }
    }
}

/**
 * Isolated Company configuration strictly for the Distributor Ledger section.
 * Stored in its own SharedPreferences ("distributor_company_prefs") so it never
 * interferes with the main Travel Khata DistributionProfileManager.
 */
data class DistributorCompanyProfile(
    val companyName: String = "",
    val address: String = "",
    val city: String = "",
    val logoPath: String = "",
    val savedCompanies: List<String> = emptyList()
)

private data class SavedDistributorCompanyEntry(
    val name: String,
    val address: String = "",
    val city: String = "",
    val logoPath: String = ""
)

class DistributorCompanyManager(private val context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("distributor_company_prefs", Context.MODE_PRIVATE)

    private fun readCompanyEntries(): MutableList<SavedDistributorCompanyEntry> {
        val rawJson = prefs.getString("dist_ledger_companies_json", "").orEmpty()
        val list = mutableListOf<SavedDistributorCompanyEntry>()
        if (rawJson.isNotBlank()) {
            runCatching {
                val arr = org.json.JSONArray(rawJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val n = obj.optString("name", "").trim()
                    if (n.isNotBlank()) {
                        list.add(
                            SavedDistributorCompanyEntry(
                                name = n,
                                address = obj.optString("address", ""),
                                city = obj.optString("city", ""),
                                logoPath = obj.optString("logoPath", "")
                            )
                        )
                    }
                }
            }
        }
        // Migrate legacy fields if JSON store wasn't populated yet
        if (list.isEmpty()) {
            val activeName = prefs.getString("dist_ledger_company_name", "")?.trim().orEmpty()
            val activeAddress = prefs.getString("dist_ledger_company_address", "")?.trim().orEmpty()
            val activeCity = prefs.getString("dist_ledger_company_city", "")?.trim().orEmpty()
            val rawList = prefs.getString("dist_ledger_company_list", "").orEmpty()
            val names = buildList {
                if (activeName.isNotBlank()) add(activeName)
                rawList.split("||").map { it.trim() }.filter { it.isNotBlank() }.forEach { n ->
                    if (none { it.equals(n, ignoreCase = true) }) add(n)
                }
            }
            names.forEach { n ->
                val isFirst = n.equals(activeName, ignoreCase = true)
                list.add(
                    SavedDistributorCompanyEntry(
                        name = n,
                        address = if (isFirst) activeAddress else "",
                        city = if (isFirst) activeCity else "",
                        logoPath = ""
                    )
                )
            }
        }
        return list
    }

    private fun writeCompanyEntries(
        activeName: String,
        activeAddress: String,
        activeCity: String,
        activeLogoPath: String,
        entries: List<SavedDistributorCompanyEntry>
    ) {
        val arr = org.json.JSONArray()
        entries.forEach { e ->
            arr.put(
                org.json.JSONObject().apply {
                    put("name", e.name)
                    put("address", e.address)
                    put("city", e.city)
                    put("logoPath", e.logoPath)
                }
            )
        }
        prefs.edit().apply {
            putString("dist_ledger_company_name", activeName)
            putString("dist_ledger_company_address", activeAddress)
            putString("dist_ledger_company_city", activeCity)
            putString("dist_ledger_company_logo_path", activeLogoPath)
            putString("dist_ledger_company_list", entries.joinToString("||") { it.name })
            putString("dist_ledger_companies_json", arr.toString())
            apply()
        }
    }

    fun getCompanyProfile(): DistributorCompanyProfile {
        val activeName = prefs.getString("dist_ledger_company_name", "")?.trim().orEmpty()
        val entries = readCompanyEntries()
        val matched = entries.firstOrNull { it.name.equals(activeName, ignoreCase = true) }
        val activeLogo = matched?.logoPath?.ifBlank {
            prefs.getString("dist_ledger_company_logo_path", "").orEmpty()
        } ?: prefs.getString("dist_ledger_company_logo_path", "").orEmpty()

        return DistributorCompanyProfile(
            companyName = matched?.name ?: activeName,
            address = matched?.address ?: (prefs.getString("dist_ledger_company_address", "") ?: ""),
            city = matched?.city ?: (prefs.getString("dist_ledger_company_city", "") ?: ""),
            logoPath = activeLogo,
            savedCompanies = entries.map { it.name }
        )
    }

    fun saveCompanyProfile(
        companyName: String,
        address: String = "",
        city: String = "",
        logoPath: String? = null
    ): DistributorCompanyProfile {
        val cleanName = companyName.trim()
        val cleanAddress = address.trim()
        val cleanCity = city.trim()
        val entries = readCompanyEntries()
        val existingIdx = entries.indexOfFirst { it.name.equals(cleanName, ignoreCase = true) }
        val currentActiveLogo = prefs.getString("dist_ledger_company_logo_path", "").orEmpty()
        val resolvedLogo = logoPath
            ?: if (existingIdx >= 0) entries[existingIdx].logoPath.ifBlank { currentActiveLogo } else currentActiveLogo

        val updatedEntries = if (cleanName.isNotBlank()) {
            val newEntry = SavedDistributorCompanyEntry(
                name = cleanName,
                address = cleanAddress,
                city = cleanCity,
                logoPath = resolvedLogo
            )
            buildList {
                add(newEntry)
                entries.forEach { e ->
                    if (!e.name.equals(cleanName, ignoreCase = true)) add(e)
                }
            }
        } else {
            entries
        }

        writeCompanyEntries(
            activeName = cleanName,
            activeAddress = cleanAddress,
            activeCity = cleanCity,
            activeLogoPath = resolvedLogo,
            entries = updatedEntries
        )
        return getCompanyProfile()
    }

    fun selectActiveCompany(companyName: String): DistributorCompanyProfile {
        val entries = readCompanyEntries()
        val target = entries.firstOrNull { it.name.equals(companyName.trim(), ignoreCase = true) }
        return if (target != null) {
            writeCompanyEntries(
                activeName = target.name,
                activeAddress = target.address,
                activeCity = target.city,
                activeLogoPath = target.logoPath,
                entries = entries
            )
            getCompanyProfile()
        } else {
            saveCompanyProfile(companyName)
        }
    }

    fun deleteSavedCompany(companyName: String): DistributorCompanyProfile {
        val clean = companyName.trim()
        val current = getCompanyProfile()
        val entries = readCompanyEntries()
        val removed = entries.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        val remaining = entries.filterNot { it.name.equals(clean, ignoreCase = true) }

        if (removed != null && removed.logoPath.isNotBlank() &&
            remaining.none { it.logoPath == removed.logoPath }
        ) {
            runCatching { File(removed.logoPath).delete() }
            companyLogoCache.evictAll()
        }

        val nextEntry = if (current.companyName.equals(clean, ignoreCase = true)) {
            remaining.firstOrNull()
        } else {
            remaining.firstOrNull { it.name.equals(current.companyName, ignoreCase = true) }
        }

        writeCompanyEntries(
            activeName = nextEntry?.name ?: "",
            activeAddress = nextEntry?.address ?: "",
            activeCity = nextEntry?.city ?: "",
            activeLogoPath = nextEntry?.logoPath ?: "",
            entries = remaining
        )
        return getCompanyProfile()
    }

    fun saveCompanyLogoFromUri(uri: Uri, companyNameHint: String = ""): String? {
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

            val logoDir = File(context.filesDir, "dist_company_logos").apply { mkdirs() }
            val safeSlug = companyNameHint.trim()
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "active" }
            val logoFile = File(logoDir, "company_logo_${safeSlug}_${System.currentTimeMillis()}.png")
            FileOutputStream(logoFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            scaled.recycle()

            val current = getCompanyProfile()
            val targetName = companyNameHint.trim().ifBlank { current.companyName }
            val oldLogo = current.logoPath
            if (oldLogo.isNotBlank() && oldLogo != logoFile.absolutePath) {
                val entries = readCompanyEntries()
                val stillUsedByOther = entries.any {
                    !it.name.equals(targetName, ignoreCase = true) && it.logoPath == oldLogo
                }
                if (!stillUsedByOther) {
                    runCatching { File(oldLogo).delete() }
                }
            }

            if (targetName.isNotBlank()) {
                saveCompanyProfile(
                    companyName = targetName,
                    address = current.address,
                    city = current.city,
                    logoPath = logoFile.absolutePath
                )
            } else {
                prefs.edit().putString("dist_ledger_company_logo_path", logoFile.absolutePath).apply()
            }
            companyLogoCache.evictAll()
            logoFile.absolutePath
        }.getOrNull()
    }

    fun removeCompanyLogo(companyNameHint: String = ""): DistributorCompanyProfile {
        val current = getCompanyProfile()
        val targetName = companyNameHint.trim().ifBlank { current.companyName }
        val currentLogo = current.logoPath
        val entries = readCompanyEntries()
        if (currentLogo.isNotBlank()) {
            val usedElsewhere = entries.any {
                !it.name.equals(targetName, ignoreCase = true) && it.logoPath == currentLogo
            }
            if (!usedElsewhere) {
                runCatching { File(currentLogo).delete() }
            }
        }
        companyLogoCache.evictAll()
        return if (targetName.isNotBlank()) {
            saveCompanyProfile(
                companyName = targetName,
                address = current.address,
                city = current.city,
                logoPath = ""
            )
        } else {
            prefs.edit().putString("dist_ledger_company_logo_path", "").apply()
            getCompanyProfile()
        }
    }

    fun exportToJson(): org.json.JSONObject {
        val current = getCompanyProfile()
        val entries = readCompanyEntries()
        val arr = org.json.JSONArray()
        entries.forEach { e ->
            arr.put(
                org.json.JSONObject().apply {
                    put("name", e.name)
                    put("address", e.address)
                    put("city", e.city)
                    put("logoPath", e.logoPath)
                }
            )
        }
        return org.json.JSONObject().apply {
            put("activeName", current.companyName)
            put("activeAddress", current.address)
            put("activeCity", current.city)
            put("activeLogoPath", current.logoPath)
            put("companies", arr)
        }
    }

    fun importFromJson(obj: org.json.JSONObject?) {
        if (obj == null) return
        val activeName = obj.optString("activeName", "").trim()
        val activeAddress = obj.optString("activeAddress", "").trim()
        val activeCity = obj.optString("activeCity", "").trim()
        val arr = obj.optJSONArray("companies")
        val existingEntries = readCompanyEntries()
        val merged = mutableListOf<SavedDistributorCompanyEntry>()

        if (arr != null) {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val n = item.optString("name", "").trim()
                if (n.isNotBlank() && merged.none { it.name.equals(n, ignoreCase = true) }) {
                    val existingLogo = existingEntries.firstOrNull {
                        it.name.equals(n, ignoreCase = true)
                    }?.logoPath.orEmpty()
                    val importedLogo = item.optString("logoPath", "").let { path ->
                        if (path.isNotBlank() && File(path).exists()) path else existingLogo
                    }
                    merged.add(
                        SavedDistributorCompanyEntry(
                            name = n,
                            address = item.optString("address", ""),
                            city = item.optString("city", ""),
                            logoPath = importedLogo
                        )
                    )
                }
            }
        }
        if (activeName.isNotBlank() && merged.none { it.name.equals(activeName, ignoreCase = true) }) {
            merged.add(
                0,
                SavedDistributorCompanyEntry(
                    name = activeName,
                    address = activeAddress,
                    city = activeCity,
                    logoPath = ""
                )
            )
        }
        val activeEntry = merged.firstOrNull { it.name.equals(activeName, ignoreCase = true) } ?: merged.firstOrNull()
        writeCompanyEntries(
            activeName = activeEntry?.name ?: activeName,
            activeAddress = activeEntry?.address ?: activeAddress,
            activeCity = activeEntry?.city ?: activeCity,
            activeLogoPath = activeEntry?.logoPath ?: "",
            entries = merged
        )
    }

    companion object {
        private val companyLogoCache = object : LruCache<String, Bitmap>(12) {}

        fun loadLogoBitmap(logoPath: String): Bitmap? {
            if (logoPath.isBlank()) return null
            val file = File(logoPath)
            if (!file.exists() || file.length() == 0L) return null
            val cacheKey = "${file.absolutePath}|${file.lastModified()}|${file.length()}"
            synchronized(companyLogoCache) {
                companyLogoCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }
            }
            val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
            synchronized(companyLogoCache) {
                companyLogoCache.put(cacheKey, decoded)
            }
            return decoded
        }

        fun loadLogoBitmapUncached(logoPath: String): Bitmap? {
            if (logoPath.isBlank()) return null
            val file = File(logoPath)
            if (!file.exists() || file.length() == 0L) return null
            return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        }
    }
}
