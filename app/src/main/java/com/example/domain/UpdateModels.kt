package com.example.domain

import androidx.compose.runtime.Immutable

@Immutable
data class UpdateCheckConfig(
    val repoOwner: String = "Allen4751",
    val repoName: String = "command-launcher-2",
    val branch: String = "main",
    val autoCheckEnabled: Boolean = true,
    val checkIntervalHours: Int = 12,
    val lastCheckedAtMillis: Long = 0L,
    val lastETag: String? = null,
    val cachedContentRevision: Int = 1
) {
    val fullRepoPath: String get() = "$repoOwner/$repoName"
}

sealed interface UpdateStatus {
    @Immutable
    data object Idle : UpdateStatus

    @Immutable
    data object Checking : UpdateStatus

    @Immutable
    data class UpToDate(
        val currentVersion: String,
        val checkedAtMillis: Long,
        val message: String = "Launcher is up to date"
    ) : UpdateStatus

    /**
     * Lightweight data-only update (JSON metadata / changelog / presets) was fetched via ETag
     * without re-downloading the whole launcher APK.
     */
    @Immutable
    data class ConfigUpdated(
        val contentRevision: Int,
        val downloadedBytes: Int,
        val changedModules: List<String>,
        val changelog: List<String>,
        val checkedAtMillis: Long
    ) : UpdateStatus

    /**
     * A newer signed APK release exists on GitHub Releases.
     */
    @Immutable
    data class ReleaseAvailable(
        val remoteVersionName: String,
        val remoteVersionCode: Int,
        val currentVersionName: String,
        val changelog: List<String>,
        val changedModules: List<String>,
        val assetSizeBytes: Long,
        val releaseUrl: String,
        val checkedAtMillis: Long
    ) : UpdateStatus

    @Immutable
    data class Error(
        val reason: String,
        val checkedAtMillis: Long
    ) : UpdateStatus
}
