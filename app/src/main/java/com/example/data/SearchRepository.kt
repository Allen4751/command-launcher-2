package com.example.data

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.domain.SearchItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides universal launcher search across device contacts, Android system Settings shortcuts,
 * and web search fallback.
 */
@Singleton
class SearchRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val settingsShortcuts = listOf(
        SearchItem.SettingShortcut(
            id = "wifi",
            title = "Wi-Fi",
            subtitle = "Network & Internet",
            keywords = listOf("wifi", "wi-fi", "internet", "network", "wireless"),
            intentAction = Settings.ACTION_WIFI_SETTINGS
        ),
        SearchItem.SettingShortcut(
            id = "bluetooth",
            title = "Bluetooth",
            subtitle = "Connected devices",
            keywords = listOf("bluetooth", "bt", "headphones", "devices", "pair"),
            intentAction = Settings.ACTION_BLUETOOTH_SETTINGS
        ),
        SearchItem.SettingShortcut(
            id = "display",
            title = "Display",
            subtitle = "Brightness, dark mode, screen timeout",
            keywords = listOf("display", "brightness", "screen", "dark", "font", "wallpaper"),
            intentAction = Settings.ACTION_DISPLAY_SETTINGS
        ),
        SearchItem.SettingShortcut(
            id = "sound",
            title = "Sound & Vibration",
            subtitle = "Volume, ringtones, haptics",
            keywords = listOf("sound", "volume", "audio", "ringtone", "vibrate", "dnd"),
            intentAction = Settings.ACTION_SOUND_SETTINGS
        ),
        SearchItem.SettingShortcut(
            id = "battery",
            title = "Battery",
            subtitle = "Power usage & saver",
            keywords = listOf("battery", "power", "charge", "saver"),
            intentAction = Intent.ACTION_POWER_USAGE_SUMMARY
        ),
        SearchItem.SettingShortcut(
            id = "storage",
            title = "Storage",
            subtitle = "Free space & disk usage",
            keywords = listOf("storage", "space", "memory", "files", "cleanup"),
            intentAction = Settings.ACTION_INTERNAL_STORAGE_SETTINGS
        ),
        SearchItem.SettingShortcut(
            id = "apps",
            title = "Apps",
            subtitle = "Manage installed apps & permissions",
            keywords = listOf("apps", "applications", "permissions", "uninstall", "default"),
            intentAction = Settings.ACTION_APPLICATION_SETTINGS
        ),
        SearchItem.SettingShortcut(
            id = "notifications",
            title = "Notifications",
            subtitle = "Alerts & Do Not Disturb",
            keywords = listOf("notifications", "alerts", "notify", "quiet"),
            intentAction = Settings.ACTION_APP_NOTIFICATION_SETTINGS
        ),
        SearchItem.SettingShortcut(
            id = "accessibility",
            title = "Accessibility",
            subtitle = "Screen lock gesture & services",
            keywords = listOf("accessibility", "gesture", "talkback", "lock"),
            intentAction = Settings.ACTION_ACCESSIBILITY_SETTINGS
        ),
        SearchItem.SettingShortcut(
            id = "security",
            title = "Security & Privacy",
            subtitle = "Screen lock, biometrics, privacy",
            keywords = listOf("security", "privacy", "pin", "fingerprint", "lock"),
            intentAction = Settings.ACTION_SECURITY_SETTINGS
        ),
        SearchItem.SettingShortcut(
            id = "airplane",
            title = "Airplane Mode",
            subtitle = "Mobile & wireless connections",
            keywords = listOf("airplane", "flight", "cellular", "mobile", "data"),
            intentAction = Settings.ACTION_AIRPLANE_MODE_SETTINGS
        ),
        SearchItem.SettingShortcut(
            id = "home_role",
            title = "Default Home App",
            subtitle = "Switch or set default launcher",
            keywords = listOf("home", "launcher", "default"),
            intentAction = Settings.ACTION_HOME_SETTINGS
        )
    )

    fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    fun searchSettings(query: String): List<SearchItem.SettingShortcut> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return settingsShortcuts.filter { item ->
            item.title.lowercase().contains(q) ||
                item.subtitle.lowercase().contains(q) ||
                item.keywords.any { it.contains(q) }
        }.take(4)
    }

    suspend fun searchContacts(query: String): List<SearchItem.ContactItem> =
        withContext(Dispatchers.IO) {
            val q = query.trim()
            if (q.length < 2 || !hasContactsPermission()) return@withContext emptyList()

            val results = mutableListOf<SearchItem.ContactItem>()
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
                ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} LIKE ? OR ${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
            val like = "%$q%"

            runCatching {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    projection,
                    selection,
                    arrayOf(like, like),
                    "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
                )?.use { cursor ->
                    val seenIds = mutableSetOf<Long>()
                    val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                    val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                    val lookupIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                    val numberIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (cursor.moveToNext() && results.size < 4) {
                        val id = cursor.getLong(idIdx)
                        if (!seenIds.add(id)) continue
                        val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: continue
                        results.add(
                            SearchItem.ContactItem(
                                id = id,
                                displayName = name,
                                lookupKey = cursor.getString(lookupIdx).orEmpty(),
                                phoneNumber = cursor.getString(numberIdx)
                            )
                        )
                    }
                }
            }
            results
        }

    fun openContact(contact: SearchItem.ContactItem) {
        val uri = ContactsContract.Contacts.getLookupUri(contact.id, contact.lookupKey)
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openSettingShortcut(shortcut: SearchItem.SettingShortcut) {
        val intent = Intent(shortcut.intentAction).apply {
            if (shortcut.intentAction == Settings.ACTION_APP_NOTIFICATION_SETTINGS) {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun openWebSearch(query: String) {
        val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            context.startActivity(webSearchIntent)
            true
        }.getOrDefault(false)

        if (!launched) {
            val browserIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(browserIntent) }
        }
    }
}
