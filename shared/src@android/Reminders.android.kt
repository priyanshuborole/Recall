package com.zerotwodev.recall

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.zerotwodev.recall.data.reminderMinuteOrNull
import com.zerotwodev.recall.domain.HabitRepository
import com.zerotwodev.recall.ui.lock.AppLockGrace
import com.zerotwodev.recall.domain.NotificationPermission
import com.zerotwodev.recall.domain.notLoggedLine
import com.zerotwodev.recall.domain.ReminderScheduler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import java.util.Calendar

private const val CHANNEL_ID = "nightly_question"
private const val NOTIFICATION_ID = 1
private const val ACTION_REMIND = "com.zerotwodev.recall.action.REMIND"
private const val ACTION_NOT_TONIGHT = "com.zerotwodev.recall.action.NOT_TONIGHT"
const val REMINDER_QUESTION = "What’s one thing from today worth remembering?"

/**
 * Uses an exact alarm when the phone allows it. Otherwise it falls back to an inexact one,
 * which Android may deliver up to an hour late.
 */
internal class AndroidReminderScheduler(private val context: Context) : ReminderScheduler {
    private val alarms get() = context.getSystemService(AlarmManager::class.java)

    override fun schedule(minuteOfDay: Int) {
        val at = nextTrigger(minuteOfDay)
        if (isOnTime()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(context))
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(context))
        }
    }

    override fun cancel() {
        alarms.cancel(alarmIntent(context))
    }

    override fun isOnTime(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    override fun openOnTimeSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        AppLockGrace.openingOwnScreen = true
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** The next time [minuteOfDay] comes round in the phone's time zone, at least a minute from now. */
internal fun nextTrigger(minuteOfDay: Int, now: Calendar = Calendar.getInstance()): Long {
    val next = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
        set(Calendar.MINUTE, minuteOfDay % 60)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (next.timeInMillis <= now.timeInMillis + 60_000) next.add(Calendar.DAY_OF_YEAR, 1)
    return next.timeInMillis
}

private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
    context,
    0,
    Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

/** Shows the question, then books tomorrow's. Also restores the alarm after a restart or clock change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val minute = readSettings(context).reminderMinuteOrNull()
        when (intent.action) {
            ACTION_NOT_TONIGHT -> {
                context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
                return
            }
        }
        val scheduler = AndroidReminderScheduler(context)
        if (minute == null) scheduler.cancel() else scheduler.schedule(minute)
        if (intent.action != ACTION_REMIND || minute == null) return
        val habits = (context.applicationContext as? HasAppContainer)?.container?.habitRepository
        if (habits == null) {
            showQuestion(context, null)
            return
        }
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val line = runCatching { withTimeout(5_000) { openHabitsLine(habits) } }.getOrNull()
            showQuestion(context, line)
            done.finish()
        }
    }

    private suspend fun openHabitsLine(habits: HabitRepository): String? {
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        return notLoggedLine(habits.observeHabits().first(), habits.observeLogs(today, today).first(), today)
    }

    private fun showQuestion(context: Context, habitsLine: String?) {
        if (!AndroidNotificationPermission(context).isGranted()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Nightly question", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "One gentle question at the time you chose"
            }
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val openApp = PendingIntent.getActivity(context, 1, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notTonight = PendingIntent.getBroadcast(
            context,
            2,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_NOT_TONIGHT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val icon = context.resources.getIdentifier("ic_notification", "drawable", context.packageName)
            .takeIf { it != 0 } ?: context.applicationInfo.icon
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(REMINDER_QUESTION)
            .apply { if (habitsLine != null) setContentText(habitsLine) }
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, "Hold to speak", openApp).build())
            .addAction(Notification.Action.Builder(null, "Not tonight", notTonight).build())
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}

/** The activity connects its permission launcher here. Before Android 13 no prompt is needed. */
class AndroidNotificationPermission(private val context: Context) : NotificationPermission {
    var launcher: (() -> Unit)? = null
    private var pending: CompletableDeferred<Boolean>? = null

    /** Also false when notifications, or the nightly question's channel, were turned off in the phone's settings. */
    override fun isGranted(): Boolean {
        val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val manager = context.getSystemService(NotificationManager::class.java)
        val channelOn = manager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
        return permitted && manager.areNotificationsEnabled() && channelOn
    }

    override fun openSettings() {
        AppLockGrace.openingOwnScreen = true
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    override suspend fun request(): Boolean {
        if (isGranted()) return true
        val launch = launcher ?: return false
        val result = CompletableDeferred<Boolean>()
        pending = result
        launch()
        return result.await()
    }

    fun onResult(granted: Boolean) {
        pending?.complete(granted)
        pending = null
    }
}

/** The Android Application implements this so the reminder can read today's habits. */
interface HasAppContainer {
    val container: AppContainer
}
