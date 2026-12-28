package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.example.domain.UpdateCheckConfig
import com.example.domain.UpdateStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Policy-compliant background update repository backed by GitHub.
 *
 * Strategy:
 * 1. Sends an ETag-conditional HTTPS GET (`If-None-Match`) for `update-manifest.json`
 *    so unchanged checks return `304 Not Modified` with zero body downloaded.
 * 2. If `contentRevision` increased without a new `versionCode`, syncs only the lightweight
 *    JSON metadata (changelog / changed module tags) without re-downloading the APK.
 * 3. If `versionCode` increased (or a newer GitHub Release exists), alerts the user with
 *    what changed and links to the signed release APK. Never performs dynamic code loading.
 */
@Singleton
class UpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefsRepository: LauncherPreferencesRepository
) {
    companion object {
        const val UPDATE_CHANNEL_ID = "aura_updates_channel"
        private const val UPDATE_NOTIFICATION_ID = 7001
        private const val TIMEOUT_MS = 8000
    }

    suspend fun checkForUpdates(
        config: UpdateCheckConfig,
        notifyIfFound: Boolean = false
    ): UpdateStatus = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val owner = config.repoOwner.trim()
        val repo = config.repoName.trim()
        val branch = config.branch.trim().ifBlank { "main" }

        if (owner.isBlank() || repo.isBlank()) {
            return@withContext UpdateStatus.Error(
                reason = "Configure a valid GitHub owner and repository name in Updates.",
                checkedAtMillis = now
            )
        }

        val manifestUrl = "https://raw.githubusercontent.com/$owner/$repo/$branch/update-manifest.json"
        val manifestResult = fetchUrlWithETag(manifestUrl, config.lastETag)

        when (manifestResult) {
            is FetchResult.NotModified -> {
                prefsRepository.recordUpdateCheck(now, config.lastETag, config.cachedContentRevision)
                UpdateStatus.UpToDate(
                    currentVersion = BuildConfig.VERSION_NAME,
                    checkedAtMillis = now,
                    message = "Aura is up to date (verified via ETag — 0 KB downloaded)"
                )
            }

            is FetchResult.Success -> {
                parseManifestResponse(
                    body = manifestResult.body,
                    etag = manifestResult.etag,
                    config = config,
                    checkedAt = now,
                    notifyIfFound = notifyIfFound
                )
            }

            is FetchResult.HttpError -> {
                if (manifestResult.code == 404) {
                    // Fallback to GitHub Releases API when update-manifest.json is not yet published
                    checkGitHubLatestRelease(owner, repo, config, now, notifyIfFound)
                } else {
                    UpdateStatus.Error(
                        reason = if (manifestResult.code == 401 || manifestResult.code == 403) {
                            "GitHub rejected access (HTTP ${manifestResult.code}). Repository may be private or rate-limited."
                        } else {
                            "Couldn't check GitHub (HTTP ${manifestResult.code})."
                        },
                        checkedAtMillis = now
                    )
                }
            }

            is FetchResult.NetworkFailure -> {
                UpdateStatus.Error(
                    reason = manifestResult.message.ifBlank { "Offline — couldn't reach GitHub." },
                    checkedAtMillis = now
                )
            }
        }
    }

    private suspend fun parseManifestResponse(
        body: String,
        etag: String?,
        config: UpdateCheckConfig,
        checkedAt: Long,
        notifyIfFound: Boolean
    ): UpdateStatus {
        return runCatching {
            val json = JSONObject(body)
            val remoteVersionCode = json.optInt("versionCode", BuildConfig.VERSION_CODE)
            val remoteVersionName = json.optString("versionName", BuildConfig.VERSION_NAME)
            val contentRevision = json.optInt("contentRevision", config.cachedContentRevision)
            val changelog = json.optJSONArray("changelog").toStringList()
            val changedModules = json.optJSONArray("changedModules").toStringList()
            val deltaBytes = json.optLong("deltaConfigBytes", body.toByteArray().size.toLong())
            val releaseUrl = json.optString(
                "releaseUrl",
                "https://github.com/${config.fullRepoPath}/releases/latest"
            )

            prefsRepository.recordUpdateCheck(checkedAt, etag, maxOf(contentRevision, config.cachedContentRevision))

            when {
                remoteVersionCode > BuildConfig.VERSION_CODE -> {
                    val status = UpdateStatus.ReleaseAvailable(
                        remoteVersionName = remoteVersionName,
                        remoteVersionCode = remoteVersionCode,
                        currentVersionName = BuildConfig.VERSION_NAME,
                        changelog = changelog,
                        changedModules = changedModules,
                        assetSizeBytes = deltaBytes,
                        releaseUrl = releaseUrl,
                        checkedAtMillis = checkedAt
                    )
                    if (notifyIfFound) {
                        postUpdateNotification(
                            title = "Aura update v$remoteVersionName available",
                            body = changedModules.takeIf { it.isNotEmpty() }
                                ?.joinToString(", ", prefix = "Changed: ")
                                ?: changelog.firstOrNull()
                                ?: "Tap to view the new Git release."
                        )
                    }
                    status
                }

                contentRevision > config.cachedContentRevision -> {
                    val status = UpdateStatus.ConfigUpdated(
                        contentRevision = contentRevision,
                        downloadedBytes = body.toByteArray().size,
                        changedModules = changedModules,
                        changelog = changelog,
                        checkedAtMillis = checkedAt
                    )
                    if (notifyIfFound) {
                        postUpdateNotification(
                            title = "Aura synced config update #$contentRevision",
                            body = "Downloaded ${(body.toByteArray().size / 1024).coerceAtLeast(1)} KB metadata — no full app download needed."
                        )
                    }
                    status
                }

                else -> {
                    UpdateStatus.UpToDate(
                        currentVersion = BuildConfig.VERSION_NAME,
                        checkedAtMillis = checkedAt,
                        message = "Aura is up to date (v${BuildConfig.VERSION_NAME})"
                    )
                }
            }
        }.getOrElse { err ->
            UpdateStatus.Error(
                reason = "Invalid update manifest format: ${err.localizedMessage ?: "parse error"}",
                checkedAtMillis = checkedAt
            )
        }
    }

    private suspend fun checkGitHubLatestRelease(
        owner: String,
        repo: String,
        config: UpdateCheckConfig,
        checkedAt: Long,
        notifyIfFound: Boolean
    ): UpdateStatus {
        val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
        return when (val result = fetchUrlWithETag(apiUrl, null)) {
            is FetchResult.Success -> {
                runCatching {
                    val json = JSONObject(result.body)
                    val tagName = json.optString("tag_name").removePrefix("v").trim()
                    val htmlUrl = json.optString(
                        "html_url",
                        "https://github.com/$owner/$repo/releases/latest"
                    )
                    val bodyNotes = json.optString("body")
                        .lines()
                        .map { it.trim().removePrefix("-").removePrefix("*").trim() }
                        .filter { it.isNotBlank() }
                        .take(5)
                    val assets = json.optJSONArray("assets")
                    val apk = (0 until (assets?.length() ?: 0))
                        .mapNotNull { assets?.optJSONObject(it) }
                        .firstOrNull { it.optString("name").endsWith(".apk") }
                    val apkSize = apk?.optLong("size", 0L) ?: 0L
                    val downloadUrl = apk?.optString("browser_download_url")
                        ?.takeIf { it.startsWith("https://") } ?: htmlUrl

                    prefsRepository.recordUpdateCheck(checkedAt, config.lastETag, config.cachedContentRevision)

                    if (tagName.isNotBlank() && isNewerSemanticVersion(tagName, BuildConfig.VERSION_NAME)) {
                        if (notifyIfFound) {
                            postUpdateNotification(
                                title = "Aura v$tagName available",
                                body = bodyNotes.firstOrNull() ?: "A new signed release is ready on GitHub."
                            )
                        }
                        UpdateStatus.ReleaseAvailable(
                            remoteVersionName = tagName,
                            remoteVersionCode = BuildConfig.VERSION_CODE + 1,
                            currentVersionName = BuildConfig.VERSION_NAME,
                            changelog = bodyNotes,
                            changedModules = emptyList(),
                            assetSizeBytes = apkSize,
                            releaseUrl = downloadUrl,
                            checkedAtMillis = checkedAt
                        )
                    } else {
                        UpdateStatus.UpToDate(
                            currentVersion = BuildConfig.VERSION_NAME,
                            checkedAtMillis = checkedAt,
                            message = "Aura is up to date (v${BuildConfig.VERSION_NAME})"
                        )
                    }
                }.getOrElse {
                    UpdateStatus.Error("Couldn't parse GitHub release metadata.", checkedAt)
                }
            }

            is FetchResult.HttpError -> {
                val msg = when (result.code) {
                    404 -> "No public repo or release found at $owner/$repo. Make sure the repo is public or publish update-manifest.json."
                    401, 403 -> "GitHub access denied (HTTP ${result.code}). Private repos require a release mirror or making the repo public."
                    else -> "GitHub check failed (HTTP ${result.code})."
                }
                UpdateStatus.Error(msg, checkedAt)
            }

            is FetchResult.NotModified -> {
                UpdateStatus.UpToDate(BuildConfig.VERSION_NAME, checkedAt)
            }

            is FetchResult.NetworkFailure -> {
                UpdateStatus.Error(result.message.ifBlank { "Offline — couldn't reach GitHub." }, checkedAt)
            }
        }
    }

    private fun fetchUrlWithETag(urlStr: String, etag: String?): FetchResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "AuraLauncher/${BuildConfig.VERSION_NAME}")
                if (!etag.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", etag)
                }
            }
            val code = conn.responseCode
            when (code) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> FetchResult.NotModified
                in 200..299 -> {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val newETag = conn.getHeaderField("ETag")
                    FetchResult.Success(body = body, etag = newETag)
                }
                else -> FetchResult.HttpError(code)
            }
        } catch (e: Exception) {
            FetchResult.NetworkFailure(e.localizedMessage ?: "Network unavailable")
        } finally {
            conn?.disconnect()
        }
    }

    fun openReleaseUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun postUpdateNotification(title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            UPDATE_CHANNEL_ID,
            context.getString(R.string.updates_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.updates_channel_desc)
        }
        manager.createNotificationChannel(channel)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(UPDATE_NOTIFICATION_ID, notification)
    }

    private fun isNewerSemanticVersion(remote: String, current: String): Boolean {
        val rParts = remote.split('.').map { it.toIntOrNull() ?: 0 }
        val cParts = current.split('.').map { it.toIntOrNull() ?: 0 }
        val len = maxOf(rParts.size, cParts.size)
        for (i in 0 until len) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val item = optString(i).trim()
                if (item.isNotBlank()) add(item)
            }
        }
    }

    private sealed interface FetchResult {
        data object NotModified : FetchResult
        data class Success(val body: String, val etag: String?) : FetchResult
        data class HttpError(val code: Int) : FetchResult
        data class NetworkFailure(val message: String) : FetchResult
    }
}
