package com.example.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.domain.LauncherNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Listens to active system notifications (requires user-granted Notification Access) so Aura can:
 * - Display iOS-inspired frosted-glass notification banners & a glass notification center inside the launcher
 * - Render crisp unread badge dots/counts on Home, Dock, and App Drawer squircle icons
 * - Let users tap a glass card to open its PendingIntent or swipe/dismiss to clear it from the system
 */
class AuraNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
        refreshActiveNotifications()
    }

    override fun onListenerDisconnected() {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        val newItem = sbn?.let { toLauncherNotification(it) }
        val silentUpdate = sbn != null &&
            (sbn.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0 &&
            _notifications.value.any { it.key == sbn.key }
        refreshActiveNotifications()
        if (newItem != null && newItem.packageName != packageName && !isOngoingSystemNoise(sbn) &&
            !isGroupSummary(sbn) && !silentUpdate
        ) {
            // A newer notification takes the older one's place; the card animates the handover.
            _banners.value = (listOf(newItem) + _banners.value.filterNot { it.key == newItem.key })
                .take(MAX_BANNERS)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn != null) dismissBanner(sbn.key)
        refreshActiveNotifications()
    }

    private fun refreshActiveNotifications() {
        val current = runCatching { activeNotifications }.getOrNull() ?: emptyArray()
        val mapped = current
            .filter { sbn ->
                sbn.packageName != packageName &&
                    !isGroupSummary(sbn) &&
                    !isOngoingSystemNoise(sbn)
            }
            .mapNotNull { toLauncherNotification(it) }
            .sortedByDescending { it.timestamp }
            .take(40)

        _notifications.value = mapped
        _badgeCounts.value = mapped.groupingBy { it.packageName }.eachCount()
    }

    private fun isGroupSummary(sbn: StatusBarNotification): Boolean =
        (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

    private fun isOngoingSystemNoise(sbn: StatusBarNotification): Boolean {
        val isOngoing = (sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val category = sbn.notification.category
        return isOngoing && category != Notification.CATEGORY_MESSAGE && category != Notification.CATEGORY_CALL
    }

    private fun toLauncherNotification(sbn: StatusBarNotification): LauncherNotification? {
        val extras = sbn.notification.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return null

        val appName = runCatching {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(sbn.packageName)

        return LauncherNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = title.ifBlank { appName },
            text = text,
            timestamp = sbn.postTime,
            isClearable = sbn.isClearable,
            contentIntent = sbn.notification.contentIntent
        )
    }

    companion object {
        @Volatile
        private var instance: AuraNotificationListenerService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _notifications = MutableStateFlow<List<LauncherNotification>>(emptyList())
        val notifications: StateFlow<List<LauncherNotification>> = _notifications.asStateFlow()

        private val _badgeCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
        val badgeCounts: StateFlow<Map<String, Int>> = _badgeCounts.asStateFlow()

        private const val MAX_BANNERS = 1
        private val _banners = MutableStateFlow<List<LauncherNotification>>(emptyList())
        val banners: StateFlow<List<LauncherNotification>> = _banners.asStateFlow()

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, AuraNotificationListenerService::class.java).flattenToString()
            return flat.split(':').any { it.equals(target, ignoreCase = true) }
        }

        fun dismissBanner(key: String) {
            _banners.value = _banners.value.filterNot { it.key == key }
        }

        fun dismissNotification(key: String) {
            runCatching { instance?.cancelNotification(key) }
            dismissBanner(key)
            _notifications.value = _notifications.value.filterNot { it.key == key }
            _badgeCounts.value = _notifications.value.groupingBy { it.packageName }.eachCount()
        }

        fun clearAll() {
            runCatching { instance?.cancelAllNotifications() }
            _banners.value = emptyList()
            _notifications.value = emptyList()
            _badgeCounts.value = emptyMap()
        }

        fun requestReconnect(context: Context) {
            runCatching {
                requestRebind(ComponentName(context, AuraNotificationListenerService::class.java))
            }
        }

        fun forceRefresh() {
            instance?.refreshActiveNotifications()
        }
    }
}
