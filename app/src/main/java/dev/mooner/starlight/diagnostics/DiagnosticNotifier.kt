package dev.mooner.starlight.diagnostics

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.mooner.starlight.MainActivity
import dev.mooner.starlight.R
import dev.mooner.starlight.core.ApplicationSession
import dev.mooner.starlight.utils.canPostNotification
import dev.mooner.starlight.utils.createNotificationChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold

/**
 * Shows the problems that alert ([Diagnostic.isAlerting]) as system notifications: in the background nothing else tells
 * that a bot stopped answering. Each stays as long as its problem does.
 */
internal object DiagnosticNotifier {

    private const val CHANNEL = "diagnostics"
    private const val NOTIFICATION_ID = 0x5C2

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    fun start(context: Context) {
        val appContext = context.applicationContext
        Diagnostics.state
            .map { state -> state.filter { it.isProblem && it.diagnostic.isAlerting } }
            .runningFold(emptyList<Diagnosis>()) { shown, alerting ->
                val manager = NotificationManagerCompat.from(appContext)
                val solved = shown.map { it.diagnostic.id } + manager.leftIds() - alerting.map { it.diagnostic.id }.toSet()
                for (id in solved)
                    manager.cancel(id, NOTIFICATION_ID)
                for (diagnosis in alerting - shown.toSet())
                    appContext.post(manager, diagnosis)
                alerting
            }
            .launchIn(scope)
    }

    /** Those on show, from before the app restarted too. Until the projects are loaded, none of theirs can be told solved. */
    private fun NotificationManagerCompat.leftIds(): List<String> =
        if (ApplicationSession.isInitComplete)
            activeNotifications.filter { it.id == NOTIFICATION_ID }.mapNotNull { it.tag }
        else
            emptyList()

    private fun Context.post(manager: NotificationManagerCompat, diagnosis: Diagnosis) {
        if (!canPostNotification())
            return
        createNotificationChannel(CHANNEL, getString(R.string.notices_problems))
        try {
            manager.notify(diagnosis.diagnostic.id, NOTIFICATION_ID, createNotification(diagnosis))
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    private fun Context.createNotification(diagnosis: Diagnosis): Notification {
        val (_, result) = diagnosis
        val open = PendingIntent.getActivity(this, 0,
            MainActivity.noticesIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(this, R.color.main_bright))
            .setContentTitle(result.summary)
            .setContentText(result.detail)
            .apply { result.millis?.let { setWhen(it).setShowWhen(true) } }
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setContentIntent(open)
            // Out of the bundle the system makes of an app's notifications, a tap on which only opens the app.
            .setGroup(CHANNEL)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
    }
}
