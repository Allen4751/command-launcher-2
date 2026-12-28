package com.example.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.data.LauncherPreferencesRepository
import com.example.data.UpdateRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Lightweight native [JobService] that periodically checks GitHub for launcher updates
 * in the background without adding WorkManager APK overhead.
 */
class UpdateCheckJobService : JobService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface UpdateJobEntryPoint {
        fun updateRepository(): UpdateRepository
        fun prefsRepository(): LauncherPreferencesRepository
    }

    private val jobScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            UpdateJobEntryPoint::class.java
        )
        jobScope.launch {
            runCatching {
                val config = entryPoint.prefsRepository().updateConfigFlow.first()
                if (config.autoCheckEnabled) {
                    entryPoint.updateRepository().checkForUpdates(config, notifyIfFound = true)
                }
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        jobScope.cancel()
        return true
    }

    override fun onDestroy() {
        jobScope.cancel()
        super.onDestroy()
    }
}

object UpdateScheduler {
    private const val JOB_ID = 4751

    fun schedule(context: Context, enabled: Boolean, intervalHours: Int = 12) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        if (!enabled) {
            scheduler.cancel(JOB_ID)
            return
        }
        val periodMs = (intervalHours.coerceIn(1, 72) * 60L * 60L * 1000L)
            .coerceAtLeast(JobInfo.getMinPeriodMillis())
        val component = ComponentName(context, UpdateCheckJobService::class.java)
        val jobInfo = JobInfo.Builder(JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(periodMs)
            .build()
        runCatching { scheduler.schedule(jobInfo) }
    }
}
