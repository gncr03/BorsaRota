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
        get() = listOf(apkUrl, downloadUrl, releaseUrl)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }

    val resolvedReleasePageUrl: String?
        get() = listOf(releaseUrl, downloadUrl, apkUrl)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }

    val resolvedChangelog: String?
        get() = listOf(changelog, notes).firstOrNull { !it.isNullOrBlank() }?.trim()
}

@JsonClass(generateAdapter = true)
internal data class GitHubReleaseAssetDto(
    @Json(name = "name") val name: String? = null,
    @Json(name = "browser_download_url") val browserDownloadUrl: String? = null
)

@JsonClass(generateAdapter = true)
internal data class GitHubLatestReleaseDto(
    @Json(name = "tag_name") val tagName: String? = null,
    @Json(name = "html_url") val htmlUrl: String? = null,
    @Json(name = "assets") val assets: List<GitHubReleaseAssetDto> = emptyList()
)

data class AppUpdateInfo(
    val currentVersionCode: Int,
    val currentVersionName: String,
    val latestVersionCode: Int,
    val latestVersionName: String,
    val openUrl: String,
    val releasePageUrl: String = openUrl,
    val isDirectApkLink: Boolean = openUrl.endsWith(".apk", ignoreCase = true),
    val changelog: String?
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Policy-compliant version checker for BIST Analiz (BorsaRota).
 *
 * 1) Reads version.json on launch/resume (cache-busted) and compares remote versionCode
 *    against BuildConfig.VERSION_CODE.
 * 2) Verifies via the GitHub Releases API (or HTTP HEAD for custom hosts) that a real
 *    downloadable .apk asset is published BEFORE showing any update alert — preventing
 *    broken redirects to an empty GitHub Releases page.
 * 3) Resolves the direct .apk browser_download_url so Intent.ACTION_VIEW starts the APK
 *    download immediately without requiring the user to navigate GitHub web pages.
 *    Android's system installer updates in-place when versionCode increases with the same
 *    applicationId and signing certificate.
 */
object AppUpdateChecker {

    const val DEFAULT_VERSION_JSON_URL =
        "https://raw.githubusercontent.com/gncr03/BorsaRota/main/version.json"

    private const val FALLBACK_RELEASES_URL =
        "https://github.com/gncr03/BorsaRota/releases/latest"

    private val GITHUB_REPO_REGEX = Regex(
        """https://(?:raw\.githubusercontent\.com|github\.com)/([^/]+)/([^/]+)/""",
        RegexOption.IGNORE_CASE
    )

    private val moshi: Moshi = Moshi.Builder().build()
    private val manifestAdapter = moshi.adapter(AppVersionManifest::class.java)
    private val releaseAdapter = moshi.adapter(GitHubLatestReleaseDto::class.java)

    fun extractGitHubOwnerRepo(vararg urls: String?): Pair<String, String>? {
        for (url in urls) {
            if (url.isNullOrBlank()) continue
            val match = GITHUB_REPO_REGEX.find(url.trim()) ?: continue
            val owner = match.groupValues[1].trim()
            val repo = match.groupValues[2].trim().removeSuffix(".git")
            if (owner.isNotEmpty() && repo.isNotEmpty()) {
                return owner to repo
            }
        }
        return null
    }

    /**
     * Extracts the direct HTTPS `.apk` download URL from a GitHub Releases API JSON payload.
     * Prefers `BIST-Analiz.apk` or the first `.apk` asset so the browser triggers download directly.
     */
    fun extractDirectApkUrlFromReleaseJson(rawReleaseJson: String): String? {
        val release = runCatching { releaseAdapter.fromJson(rawReleaseJson) }.getOrNull()
            ?: return null
        val apkAssets = release.assets.filter { asset ->
            val name = asset.name.orEmpty()
            val url = asset.browserDownloadUrl.orEmpty()
            name.endsWith(".apk", ignoreCase = true) &&
                url.startsWith("https://", ignoreCase = true)
        }
        val preferred = apkAssets.firstOrNull {
            it.name.equals("BIST-Analiz.apk", ignoreCase = true)
        } ?: apkAssets.firstOrNull()
        return preferred?.browserDownloadUrl?.trim()
    }

    fun parseAndCompare(
        rawJson: String,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult {
        val manifest = runCatching { manifestAdapter.fromJson(rawJson) }.getOrNull()
            ?: return UpdateCheckResult.Error("Sürüm dosyası (version.json) okunamadı.")

        if (manifest.versionCode > currentVersionCode) {
            val targetUrl = manifest.resolvedDownloadUrl ?: FALLBACK_RELEASES_URL
            val releaseUrl = manifest.resolvedReleasePageUrl ?: FALLBACK_RELEASES_URL
            return UpdateCheckResult.UpdateAvailable(
                AppUpdateInfo(
                    currentVersionCode = currentVersionCode,
                    currentVersionName = currentVersionName,
                    latestVersionCode = manifest.versionCode,
                    latestVersionName = manifest.versionName?.takeIf { it.isNotBlank() }
                        ?: "v${manifest.versionCode}",
                    openUrl = targetUrl,
                    releasePageUrl = releaseUrl,
                    isDirectApkLink = targetUrl.endsWith(".apk", ignoreCase = true),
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
            val separator = if ('?' in cleanUrl) '&' else '?'
            val freshUrl = "$cleanUrl${separator}t=${System.currentTimeMillis()}"
            val request = Request.Builder()
                .url(freshUrl)
                .header("Cache-Control", "no-cache, no-store")
                .header("Pragma", "no-cache")
                .build()
            val body = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error(
                        "Sürüm bilgisine ulaşılamadı (HTTP ${response.code})."
                    )
                }
                response.body?.string().orEmpty()
            }
            if (body.isBlank()) {
                return@withContext UpdateCheckResult.Error("Sürüm dosyası boş döndü.")
            }

            val parsed = parseAndCompare(
                rawJson = body,
                currentVersionCode = currentVersionCode,
                currentVersionName = currentVersionName
            )
            if (parsed !is UpdateCheckResult.UpdateAvailable) {
                return@withContext parsed
            }

            // Verify that a real downloadable APK exists before showing any update alert!
            val info = parsed.info
            val githubRepo = extractGitHubOwnerRepo(info.openUrl, info.releasePageUrl, cleanUrl)
            if (githubRepo != null) {
                val (owner, repo) = githubRepo
                val verifiedDirectApkUrl = fetchVerifiedGitHubReleaseApkUrl(
                    httpClient = httpClient,
                    owner = owner,
                    repo = repo
                )
                if (verifiedDirectApkUrl != null) {
                    return@withContext UpdateCheckResult.UpdateAvailable(
                        info.copy(
                            openUrl = verifiedDirectApkUrl,
                            isDirectApkLink = true
                        )
                    )
                }
                // Fallback HEAD check on explicit apkUrl in case Releases API is rate-limited
                if (info.isDirectApkLink && isUrlReachable(httpClient, info.openUrl)) {
                    return@withContext UpdateCheckResult.UpdateAvailable(info)
                }
                return@withContext UpdateCheckResult.Error(
                    "v${info.latestVersionName} sürüm paketi (APK) henüz yayında değil. Derleme tamamlandığında doğrudan indirme aktif olacaktır."
                )
            }

            // Non-GitHub custom HTTPS host: verify direct APK reachability
            if (info.isDirectApkLink && !isUrlReachable(httpClient, info.openUrl)) {
                return@withContext UpdateCheckResult.Error(
                    "v${info.latestVersionName} APK dosyasına şu an ulaşılamıyor."
                )
            }
            UpdateCheckResult.UpdateAvailable(info)
        } catch (err: Exception) {
            UpdateCheckResult.Error("Güncelleme kontrol edilemedi: ${err.localizedMessage ?: "Bağlantı hatası"}")
        }
    }

    private fun fetchVerifiedGitHubReleaseApkUrl(
        httpClient: OkHttpClient,
        owner: String,
        repo: String
    ): String? {
        val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
        return runCatching {
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "BIST-Analiz-Android")
                .header("Cache-Control", "no-cache")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = resp.body?.string().orEmpty()
                if (json.isBlank()) return@use null
                extractDirectApkUrlFromReleaseJson(json)
            }
        }.getOrNull()
    }

    private fun isUrlReachable(httpClient: OkHttpClient, url: String): Boolean {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", "BIST-Analiz-Android")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                resp.isSuccessful
            }
        }.getOrDefault(false)
    }
}
