package com.example.data

import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import com.example.domain.IconPackInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Discovers installed third-party icon packs and parses their `appfilter.xml`
 * component-to-drawable mappings (supporting ADW, Nova, Apex, and GO themes).
 */
@Singleton
class IconPackManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val pm: PackageManager = context.packageManager

    private var loadedPackPackage: String? = null
    private var packResources: Resources? = null
    private val componentToDrawable = ConcurrentHashMap<String, String>()
    private val drawableCache = ConcurrentHashMap<String, Drawable>()

    private val themeActions = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.anddoes.launcher.THEME",
        "com.gau.go.launcherex.theme"
    )

    suspend fun getInstalledIconPacks(): List<IconPackInfo> = withContext(Dispatchers.IO) {
        val discovered = linkedMapOf<String, IconPackInfo>()
        for (action in themeActions) {
            val intent = Intent(action)
            val resolved = runCatching {
                pm.queryIntentActivities(intent, PackageManager.GET_META_DATA)
            }.getOrDefault(emptyList())
            for (info in resolved) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || discovered.containsKey(pkg)) continue
                val label = info.loadLabel(pm).toString().ifBlank { pkg }
                discovered[pkg] = IconPackInfo(packageName = pkg, label = label)
            }
        }
        discovered.values.sortedBy { it.label.lowercase() }
    }

    private val loadMutex = Mutex()

    /** Safe to call concurrently: callers wait until the pack is fully parsed. */
    suspend fun loadIconPack(packageName: String?) = loadMutex.withLock {
        parseIconPack(packageName)
    }

    /** Loads [packageName] and reads the icon under one lock, so packs can't be mixed up. */
    suspend fun themedIconFrom(packageName: String?, componentKey: String): Drawable? =
        loadMutex.withLock {
            parseIconPack(packageName)
            getThemedIcon(componentKey)
        }

    private suspend fun parseIconPack(packageName: String?) = withContext(Dispatchers.IO) {
        if (packageName == loadedPackPackage) return@withContext
        componentToDrawable.clear()
        drawableCache.clear()
        packResources = null
        loadedPackPackage = null

        if (packageName.isNullOrBlank()) return@withContext

        runCatching {
            val res = pm.getResourcesForApplication(packageName)
            packResources = res

            // Try res/xml/appfilter.xml first, then assets/appfilter.xml
            val xmlId = res.getIdentifier("appfilter", "xml", packageName)
            if (xmlId != 0) {
                res.getXml(xmlId).use { parser ->
                    parseAppFilter(parser)
                }
            } else {
                res.assets.open("appfilter.xml").use { input ->
                    val parser = Xml.newPullParser()
                    parser.setInput(input, "UTF-8")
                    parseAppFilter(parser)
                }
            }
        }
        loadedPackPackage = packageName
    }

    private fun parseAppFilter(parser: XmlPullParser) {
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && parser.name == "item") {
                val component = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (!component.isNullOrBlank() && !drawable.isNullOrBlank()) {
                    componentToDrawable[normalizeComponent(component)] = drawable
                }
            }
            eventType = parser.next()
        }
    }

    /**
     * Converts `ComponentInfo{pkg/cls}` to `pkg/cls` for consistent matching.
     */
    private fun normalizeComponent(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("ComponentInfo{") && trimmed.endsWith("}")) {
            trimmed.substring("ComponentInfo{".length, trimmed.length - 1)
        } else {
            trimmed
        }
    }

    fun getThemedIcon(componentKey: String): Drawable? {
        val pkg = loadedPackPackage ?: return null
        val res = packResources ?: return null

        drawableCache[componentKey]?.let { return it }

        val drawableName = componentToDrawable[componentKey] ?: return null
        val resId = res.getIdentifier(drawableName, "drawable", pkg)
        if (resId == 0) return null

        return runCatching {
            res.getDrawable(resId, null)?.also { drawableCache[componentKey] = it }
        }.getOrNull()
    }

    fun clearCache() {
        drawableCache.clear()
    }
}
