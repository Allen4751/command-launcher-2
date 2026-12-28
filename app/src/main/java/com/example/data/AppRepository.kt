package com.example.data

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.example.domain.AppInfo
import com.example.domain.WidgetProviderOption
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil

/**
 * Loads launchable apps, renders crisp squircle-ready bitmaps (with optional icon pack overrides),
 * monitors package installs/updates/removals, and exposes installed AppWidget providers.
 */
@Singleton
class AppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val iconPackManager: IconPackManager
) {
    private val pm: PackageManager = context.packageManager
    private val iconBitmapCache = ConcurrentHashMap<String, Bitmap>()
    private val targetIconSizePx = (context.resources.displayMetrics.density * 68f).toInt().coerceIn(96, 256)

    suspend fun loadInstalledApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }
        }.getOrDefault(emptyList())

        resolved
            .mapNotNull { info ->
                val activityInfo = info.activityInfo ?: return@mapNotNull null
                val pkg = activityInfo.packageName ?: return@mapNotNull null
                // Hide Aura itself from cluttering the home grid / drawer
                if (pkg == context.packageName) return@mapNotNull null
                val cls = activityInfo.name ?: return@mapNotNull null
                val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
                    .ifBlank { pkg }
                val isSystem = (activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                AppInfo(
                    componentKey = "$pkg/$cls",
                    packageName = pkg,
                    activityName = cls,
                    label = label,
                    isSystemApp = isSystem
                )
            }
            .distinctBy { it.componentKey }
            .sortedBy { it.label.lowercase() }
    }

    /**
     * Emits Unit whenever an app is installed, removed, or updated on the device.
     */
    fun observePackageChanges(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        awaitClose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    suspend fun getAppIconBitmap(app: AppInfo, iconPackPackage: String?): Bitmap? =
        withContext(Dispatchers.IO) {
            val cacheKey = "${iconPackPackage ?: "default"}::${app.componentKey}"
            iconBitmapCache[cacheKey]?.let { return@withContext it }

            val drawable: Drawable? = iconPackManager.getThemedIcon(app.componentKey)
                ?: runCatching {
                    val component = ComponentName(app.packageName, app.activityName)
                    pm.getActivityIcon(component)
                }.getOrNull()
                ?: runCatching { pm.getApplicationIcon(app.packageName) }.getOrNull()

            drawable?.let { d ->
                renderIconToBitmap(d, targetIconSizePx).also { bmp ->
                    iconBitmapCache[cacheKey] = bmp
                }
            }
        }

    fun clearIconCache() {
        iconBitmapCache.clear()
        iconPackManager.clearCache()
    }

    /**
     * Renders any Drawable (adaptive or legacy square/circle) into a clean full-bleed square Bitmap
     * so our Compose SquircleShape clips every icon identically without ragged padding.
     */
    private fun renderIconToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (drawable is AdaptiveIconDrawable) {
            // Render slightly overscaled to avoid transparent outer safe-zone rings
            val inset = (-sizePx * 0.16f).toInt()
            drawable.setBounds(inset, inset, sizePx - inset, sizePx - inset)
            drawable.draw(canvas)
        } else {
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
        }
        return bitmap
    }

    suspend fun getAvailableWidgets(gridColumns: Int, gridRows: Int): List<WidgetProviderOption> =
        withContext(Dispatchers.IO) {
            val widgetManager = AppWidgetManager.getInstance(context)
            runCatching {
                widgetManager.installedProviders.mapNotNull { info ->
                    val component = info.provider ?: return@mapNotNull null
                    val appLabel = runCatching {
                        val ai = pm.getApplicationInfo(component.packageName, 0)
                        pm.getApplicationLabel(ai).toString()
                    }.getOrDefault(component.packageName)
                    val label = runCatching {
                        info.loadLabel(pm).orEmpty()
                    }.getOrDefault("").ifBlank { appLabel }

                    val minWidthDp = info.minWidth.takeIf { it > 0 }?.let {
                        (it / context.resources.displayMetrics.density).toInt()
                    } ?: 110
                    val minHeightDp = info.minHeight.takeIf { it > 0 }?.let {
                        (it / context.resources.displayMetrics.density).toInt()
                    } ?: 80

                    val colSpan = ceil((minWidthDp + 30) / 76f).toInt().coerceIn(1, gridColumns)
                    val rowSpan = ceil((minHeightDp + 30) / 96f).toInt().coerceIn(1, (gridRows - 1).coerceAtLeast(2))

                    WidgetProviderOption(
                        providerPackage = component.packageName,
                        providerClass = component.className,
                        label = label,
                        appName = appLabel,
                        minWidthDp = minWidthDp,
                        minHeightDp = minHeightDp,
                        defaultColSpan = colSpan,
                        defaultRowSpan = rowSpan
                    )
                }.sortedWith(compareBy({ it.appName.lowercase() }, { it.label.lowercase() }))
            }.getOrDefault(emptyList())
        }

    fun launchApp(app: AppInfo): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(app.packageName, app.activityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun requestUninstall(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun isDefaultLauncher(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = runCatching {
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrNull()
        return resolved?.activityInfo?.packageName == context.packageName
    }
}
