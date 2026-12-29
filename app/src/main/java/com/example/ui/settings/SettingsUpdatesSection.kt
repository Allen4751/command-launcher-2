package com.example.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Source
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.UpdateCheckConfig
import com.example.domain.UpdateStatus
import java.text.DateFormat
import java.util.Date

/**
 * Modular Updates section for SettingsScreen:
 * - Shows live ETag delta check status ("Aura is up to date" / "Synced X KB config" / "Update available" / error)
 * - Lists changed modules & changelog
 * - Toggles silent background JobScheduler checks (requesting POST_NOTIFICATIONS on Android 13+)
 * - Allows editing the target GitHub owner, repo, and branch
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsUpdatesSection(
    config: UpdateCheckConfig,
    status: UpdateStatus,
    onCheckNow: () -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onSaveRepoConfig: (owner: String, repo: String, branch: String) -> Unit,
    onInstallUpdate: (String) -> Unit,
    downloadPercent: Int?,
    installMessage: String?
) {
    val context = LocalContext.current
    var showRepoDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onToggleAutoCheck(true)
    }

    val lastCheckedLabel = remember(config.lastCheckedAtMillis) {
        if (config.lastCheckedAtMillis <= 0L) {
            null
        } else {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(config.lastCheckedAtMillis))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.settings_section_updates).uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp)
        )
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Status summary banner
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (status) {
                            UpdateStatus.Checking -> CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                            is UpdateStatus.UpToDate -> Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            is UpdateStatus.ConfigUpdated -> Icon(
                                imageVector = Icons.Outlined.CloudDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            is UpdateStatus.ReleaseAvailable -> Icon(
                                imageVector = Icons.Outlined.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            is UpdateStatus.Error -> Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(24.dp)
                            )
                            UpdateStatus.Idle -> Icon(
                                imageVector = Icons.Outlined.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            val titleText = when (status) {
                                UpdateStatus.Idle -> lastCheckedLabel?.let {
                                    stringResource(R.string.updates_last_checked, it)
                                } ?: stringResource(R.string.updates_never_checked)
                                UpdateStatus.Checking -> stringResource(R.string.updates_checking)
                                is UpdateStatus.UpToDate -> status.message
                                is UpdateStatus.ConfigUpdated -> stringResource(
                                    R.string.updates_config_updated,
                                    (status.downloadedBytes / 1024).coerceAtLeast(1)
                                )
                                is UpdateStatus.ReleaseAvailable -> stringResource(
                                    R.string.updates_available_title,
                                    status.remoteVersionName
                                )
                                is UpdateStatus.Error -> status.reason
                            }
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = if (status is UpdateStatus.Error) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            if (status != UpdateStatus.Idle && lastCheckedLabel != null) {
                                Text(
                                    text = stringResource(R.string.updates_last_checked, lastCheckedLabel),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Changed module pills & changelog when available
                    val changedModules = when (status) {
                        is UpdateStatus.ConfigUpdated -> status.changedModules
                        is UpdateStatus.ReleaseAvailable -> status.changedModules
                        else -> emptyList()
                    }
                    val changelog = when (status) {
                        is UpdateStatus.ConfigUpdated -> status.changelog
                        is UpdateStatus.ReleaseAvailable -> status.changelog
                        else -> emptyList()
                    }

                    if (changedModules.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.updates_changed_parts),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            changedModules.forEach { module ->
                                AssistChip(
                                    onClick = {},
                                    label = { Text(module, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    if (changelog.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            changelog.take(4).forEach { note ->
                                Text(
                                    text = "• $note",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onCheckNow,
                            enabled = status !is UpdateStatus.Checking,
                            shape = CircleShape,
                            modifier = Modifier.testTag("updates_check_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.updates_check_now))
                        }

                        if (status is UpdateStatus.ReleaseAvailable) {
                            TextButton(
                                onClick = { onInstallUpdate(status.releaseUrl) },
                                enabled = downloadPercent == null,
                                modifier = Modifier.testTag("updates_install_button")
                            ) {
                                Text(
                                    if (downloadPercent == null) {
                                        stringResource(R.string.updates_download_release)
                                    } else {
                                        stringResource(R.string.updates_downloading, downloadPercent)
                                    }
                                )
                            }
                        }
                    }

                    if (installMessage != null && status is UpdateStatus.ReleaseAvailable) {
                        Text(
                            text = installMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(start = 52.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                )

                // Background auto-check switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!config.autoCheckEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    return@clickable
                                }
                            }
                            onToggleAutoCheck(!config.autoCheckEnabled)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.updates_auto_check),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = stringResource(R.string.updates_auto_check_desc, config.checkIntervalHours),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.autoCheckEnabled,
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    return@Switch
                                }
                            }
                            onToggleAutoCheck(enable)
                        }
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(start = 52.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                )

                // Git Repository row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showRepoDialog = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Source,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.updates_repo_config),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = "${config.fullRepoPath} (${config.branch})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.updates_policy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                )
            }
        }
    }

    if (showRepoDialog) {
        var owner by remember { mutableStateOf(config.repoOwner) }
        var repo by remember { mutableStateOf(config.repoName) }
        var branch by remember { mutableStateOf(config.branch) }

        AlertDialog(
            onDismissRequest = { showRepoDialog = false },
            title = { Text(stringResource(R.string.updates_repo_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = owner,
                        onValueChange = { owner = it },
                        label = { Text(stringResource(R.string.updates_repo_owner_hint)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = repo,
                        onValueChange = { repo = it },
                        label = { Text(stringResource(R.string.updates_repo_name_hint)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = branch,
                        onValueChange = { branch = it },
                        label = { Text(stringResource(R.string.updates_repo_branch_hint)) },
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSaveRepoConfig(owner, repo, branch)
                    showRepoDialog = false
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRepoDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
