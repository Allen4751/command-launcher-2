package com.example.data

import android.app.ActivityOptions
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
import android.util.LruCache
import android.view.View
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
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil

/**
 * High-performance app repository using a memory-bounded [LruCache] for rendered icon bitmaps,
 * background pre-warming for instant first-frame icons, live package change monitoring,
 * and smooth scale-up app launch transitions.
 */
@Singleton
class AppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val iconPackManager: IconPackManager
) {
    private val pm: PackageManager = context.packageManager
    private val maxCacheKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 10L)
        .toInt()
        .coerceIn(8 * 1024, 32 * 1024)

    private val iconBitmapCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val targetIconSizePx = (context.resources.displayMetrics.density * 62f)
        .toInt()
        .coerceIn(96, 192)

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
     * Pre-renders visible apps into the LRU cache on a background thread so home/drawer scrolling stays silky.
     */
    suspend fun preloadIcons(apps: List<AppInfo>, iconPackPackage: String?) =
        withContext(Dispatchers.Default) {
            apps.take(40).forEach { app ->
                getAppIconBitmap(app, iconPackPackage)
            }
        }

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

    fun getCachedIconBitmap(app: AppInfo, iconPackPackage: String?): Bitmap? {
        val cacheKey = "${iconPackPackage ?: "default"}::${app.componentKey}"
        return iconBitmapCache.get(cacheKey)
    }

    suspend fun getAppIconBitmap(app: AppInfo, iconPackPackage: String?): Bitmap? =
        withContext(Dispatchers.IO) {
            val cacheKey = "${iconPackPackage ?: "default"}::${app.componentKey}"
            iconBitmapCache.get(cacheKey)?.let { return@withContext it }

            val drawable: Drawable? = iconPackManager.getThemedIcon(app.componentKey)
                ?: runCatching {
                    val component = ComponentName(app.packageName, app.activityName)
                    pm.getActivityIcon(component)
                }.getOrNull()
                ?: runCatching { pm.getApplicationIcon(app.packageName) }.getOrNull()

            drawable?.let { d ->
                renderIconToBitmap(d, targetIconSizePx).also { bmp ->
                    iconBitmapCache.put(cacheKey, bmp)
                }
            }
        }

    fun clearIconCache() {
        iconBitmapCache.evictAll()
        iconPackManager.clearCache()
    }

    private fun renderIconToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (drawable is AdaptiveIconDrawable) {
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

    fun launchApp(app: AppInfo, sourceView: View? = null): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = ComponentName(app.packageName, app.activityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        val options = sourceView?.let { v ->
            val w = v.width.coerceAtLeast(1)
            val h = v.height.coerceAtLeast(1)
            ActivityOptions.makeScaleUpAnimation(v, w / 2, h / 2, w / 4, h / 4).toBundle()
        }
        return runCatching {
            if (options != null) {
                context.startActivity(intent, options)
            } else {
                context.startActivity(intent)
            }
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
