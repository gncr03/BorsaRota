package com.example.data

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

@JsonClass(generateAdapter = true)
data class AppVersionManifest(
    @Json(name = "versionCode") val versionCode: Int,
    @Json(name = "versionName") val versionName: String? = null,
    @Json(name = "releaseUrl") val releaseUrl: String? = null,
    @Json(name = "apkUrl") val apkUrl: String? = null,
    @Json(name = "downloadUrl") val downloadUrl: String? = null,
    @Json(name = "changelog") val changelog: String? = null,
    @Json(name = "notes") val notes: String? = null
) {
    val resolvedDownloadUrl: String?
        get() = listOf(releaseUrl, downloadUrl, apkUrl)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }

    val resolvedChangelog: String?
        get() = listOf(changelog, notes).firstOrNull { !it.isNullOrBlank() }?.trim()
}

data class AppUpdateInfo(
    val currentVersionCode: Int,
    val currentVersionName: String,
    val latestVersionCode: Int,
    val latestVersionName: String,
    val openUrl: String,
    val changelog: String?
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Policy-compliant version checker for BIST Analiz (BorsaRota).
 * Reads version.json on launch and compares remote versionCode against BuildConfig.VERSION_CODE.
 * Update handoff opens the HTTPS release/download page via Intent.ACTION_VIEW in the browser.
 */
object AppUpdateChecker {

    const val DEFAULT_VERSION_JSON_URL =
        "https://raw.githubusercontent.com/gncr03/BorsaRota/main/version.json"

    private const val FALLBACK_RELEASES_URL =
        "https://github.com/gncr03/BorsaRota/releases/latest"

    private val moshi: Moshi = Moshi.Builder().build()
    private val adapter = moshi.adapter(AppVersionManifest::class.java)

    fun parseAndCompare(
        rawJson: String,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult {
        val manifest = runCatching { adapter.fromJson(rawJson) }.getOrNull()
            ?: return UpdateCheckResult.Error("Sürüm dosyası (version.json) okunamadı.")

        if (manifest.versionCode > currentVersionCode) {
            val targetUrl = manifest.resolvedDownloadUrl ?: FALLBACK_RELEASES_URL
            return UpdateCheckResult.UpdateAvailable(
                AppUpdateInfo(
                    currentVersionCode = currentVersionCode,
                    currentVersionName = currentVersionName,
                    latestVersionCode = manifest.versionCode,
                    latestVersionName = manifest.versionName?.takeIf { it.isNotBlank() }
                        ?: "v${manifest.versionCode}",
                    openUrl = targetUrl,
                    changelog = manifest.resolvedChangelog
                )
            )
        }
        return UpdateCheckResult.UpToDate(
            currentVersionName = currentVersionName,
            currentVersionCode = currentVersionCode
        )
    }

    suspend fun checkForUpdate(
        manifestUrl: String = DEFAULT_VERSION_JSON_URL,
        httpClient: OkHttpClient = YahooFinanceClient.okHttpClient,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanUrl = manifestUrl.trim().ifBlank { DEFAULT_VERSION_JSON_URL }
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext UpdateCheckResult.Error("Güncelleme adresi https:// ile başlamalıdır.")
        }
        try {
            val request = Request.Builder()
                .url(cleanUrl)
                .header("Cache-Control", "no-cache")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error(
                        "Sürüm bilgisine ulaşılamadı (HTTP ${response.code})."
                    )
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext UpdateCheckResult.Error("Sürüm dosyası boş döndü.")
                }
                parseAndCompare(
                    rawJson = body,
                    currentVersionCode = currentVersionCode,
                    currentVersionName = currentVersionName
                )
            }
        } catch (err: Exception) {
            UpdateCheckResult.Error("Güncelleme kontrol edilemedi: ${err.localizedMessage ?: "Bağlantı hatası"}")
        }
    }
}
