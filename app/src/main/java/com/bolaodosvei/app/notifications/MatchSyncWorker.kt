package com.bolaodosvei.app.notifications

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.bolaodosvei.app.data.AppRepository
import com.bolaodosvei.app.model.League
import com.bolaodosvei.app.model.MatchStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MatchSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val repository = AppRepository(applicationContext)
            val notificationManager = MatchNotificationManager(applicationContext)
            val settings = repository.loadNotificationSettings()
            // Ele só avisa que um jogo começou: sem permissão ou sem liga ligada, nem consulta a ESPN; com elas,
            // só as ligas ligadas e só hoje (antes, as 7 ligas × 5 dias a cada 15 min)
            val leagues = League.entries.filter { settings.isEnabled(it) }
            if (leagues.isEmpty() || !NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) {
                return Result.success()
            }
            val matches = repository.fetchScheduleMatches(leagues = leagues, days = 1) ?: return Result.retry()

            val prefs = applicationContext.getSharedPreferences("bolao_worker_prefs", Context.MODE_PRIVATE)
            val todayKey = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val storedDay = prefs.getString("notified_day", null)
            val notifiedIds = if (storedDay == todayKey) {
                prefs.getStringSet("notified_live_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
            } else {
                mutableSetOf()
            }

            var changed = storedDay != todayKey
            matches.filter { it.status == MatchStatus.LIVE }.forEach { liveMatch ->
                if (notifiedIds.add(liveMatch.id)) {
                    notificationManager.notifyMatchStarted(liveMatch, settings)
                    changed = true
                }
            }

            if (changed) {
                prefs.edit()
                    .putString("notified_day", todayKey)
                    .putStringSet("notified_live_ids", notifiedIds)
                    .apply()
            }

            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "bolao_periodic_match_sync"

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<MatchSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
