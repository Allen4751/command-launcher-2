package com.example.data

import android.app.ActivityOptions
import android.app.PendingIntent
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
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil

/**
 * High-performance app repository using:
 * - A disk cache (`aura_apps_cache.json`) so cold starts display apps on the first frame
 * - A memory-bounded [LruCache] + lightweight WebP disk cache for instant squircle icons
 * - Parallel priority pre-warming (dock + first page first)
 * - Live package change monitoring and smooth scale-up app launch transitions
 */
@Singleton
class AppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val iconPackManager: IconPackManager,
    moshi: Moshi
) {
    private val pm: PackageManager = context.packageManager
    private val appsCacheFile = File(context.filesDir, "aura_apps_cache.json")
    private val iconsDiskCacheDir = File(context.cacheDir, "aura_icons").apply { mkdirs() }
    private val appListAdapter = moshi.adapter<List<AppInfo>>(
        Types.newParameterizedType(List::class.java, AppInfo::class.java)
    )

    private val maxCacheKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 10L)
        .toInt()
        .coerceIn(8 * 1024, 32 * 1024)

    private val iconBitmapCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val targetIconSizePx = (context.resources.displayMetrics.density * 62f)
        .toInt()
        .coerceIn(96, 192)

    suspend fun loadCachedApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        if (!appsCacheFile.exists()) return@withContext emptyList()
        runCatching {
            appListAdapter.fromJson(appsCacheFile.readText()).orEmpty()
        }.getOrDefault(emptyList())
    }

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

        val apps = resolved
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

        if (apps.isNotEmpty()) {
            runCatching {
                appsCacheFile.writeText(appListAdapter.toJson(apps))
            }
        }
        apps
    }

    /**
     * Pre-renders visible apps into the LRU cache in parallel batches so home/drawer icons appear rapidly.
     */
    suspend fun preloadIcons(apps: List<AppInfo>, iconPackPackage: String?) =
        withContext(Dispatchers.IO) {
            apps.take(200).chunked(6).forEach { batch ->
                coroutineScope {
                    batch.map { app ->
                        async { getAppIconBitmap(app, iconPackPackage) }
                    }.awaitAll()
                }
            }
        }

    fun isPackageInstalled(packageName: String): Boolean = runCatching {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(packageName, 0)
    }.isSuccess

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
        val cacheKey = iconCacheKey(app, iconPackPackage)
        return iconBitmapCache.get(cacheKey)
    }

    suspend fun getAppIconBitmap(app: AppInfo, iconPackPackage: String?): Bitmap? =
        withContext(Dispatchers.IO) {
            val cacheKey = iconCacheKey(app, iconPackPackage)
            iconBitmapCache.get(cacheKey)?.let { return@withContext it }

            val diskFile = iconDiskFile(cacheKey)
            if (diskFile.exists()) {
                val decoded = runCatching {
                    android.graphics.BitmapFactory.decodeFile(diskFile.absolutePath)
                }.getOrNull()
                if (decoded != null) {
                    iconBitmapCache.put(cacheKey, decoded)
                    return@withContext decoded
                }
            }

            val drawable: Drawable? = iconPackManager.themedIconFrom(iconPackPackage, app.componentKey)
                ?: runCatching {
                    val component = ComponentName(app.packageName, app.activityName)
                    pm.getActivityIcon(component)
                }.getOrNull()
                ?: runCatching { pm.getApplicationIcon(app.packageName) }.getOrNull()

            drawable?.let { d ->
                renderIconToBitmap(d, targetIconSizePx).also { bmp ->
                    iconBitmapCache.put(cacheKey, bmp)
                    runCatching {
                        FileOutputStream(diskFile).use { out ->
                            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                Bitmap.CompressFormat.WEBP_LOSSY
                            } else {
                                @Suppress("DEPRECATION")
                                Bitmap.CompressFormat.WEBP
                            }
                            bmp.compress(format, 92, out)
                        }
                    }
                }
            }
        }

    fun clearIconCache() {
        iconBitmapCache.evictAll()
        iconPackManager.clearCache()
        runCatching {
            iconsDiskCacheDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun iconCacheKey(app: AppInfo, iconPackPackage: String?): String =
        "${iconPackPackage ?: "default"}::${app.componentKey}"

    private fun iconDiskFile(cacheKey: String): File {
        val digest = java.security.MessageDigest.getInstance("SHA-1")
            .digest(cacheKey.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(24)
        return File(iconsDiskCacheDir, "ic_${hex}_${targetIconSizePx}.webp")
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

    /** Fires a notification's tap action. Android 14+ blocks its activity unless the sender opts in. */
    fun sendNotificationIntent(intent: PendingIntent): Boolean = runCatching {
        val options = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
                .toBundle()
        } else {
            null
        }
        intent.send(context, 0, null, null, null, null, options)
        true
    }.getOrDefault(false)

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
