package dev.mooner.starlight.ui.projects

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.mooner.starlight.MainActivity
import dev.mooner.starlight.R
import dev.mooner.starlight.languages.ScriptErrors
import dev.mooner.starlight.plugincore.event.EventHandler
import dev.mooner.starlight.plugincore.event.Events
import dev.mooner.starlight.plugincore.event.on
import dev.mooner.starlight.plugincore.project.ProjectID
import dev.mooner.starlight.utils.canPostNotification
import dev.mooner.starlight.utils.createNotificationChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Tells the user that an error turned a project off, which in the background nothing else does: the bot just stops
 * answering. A project has one notification, which goes once the project is compiled again or deleted.
 */
internal object TurnedOffNotifier {

    private const val CHANNEL = "project_turned_off"
    private const val NOTIFICATION_ID = 0x5C2

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    fun start(context: Context) {
        val appContext = context.applicationContext
        EventHandler.on<Events.Project.TurnOff>(scope) { appContext.notifyTurnedOff(this) }
        EventHandler.on<Events.Project.Compile>(scope) { appContext.cancel(project.info.id) }
        EventHandler.on<Events.Project.Delete>(scope) { appContext.cancel(projectId) }
    }

    private fun Context.notifyTurnedOff(event: Events.Project.TurnOff) {
        if (!canPostNotification())
            return
        createNotificationChannel(CHANNEL, getString(R.string.project_off_channel))

        val project = event.project
        val reason = getString(if (event.isStarting) R.string.project_off_starting else R.string.project_off_running)
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(this, R.color.main_bright))
            .setContentTitle(getString(R.string.project_off_title, project.info.name))
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("$reason\n${ScriptErrors.describe(event.error, project.directory)}"))
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(project.info.id.toString(), NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    private fun Context.cancel(id: ProjectID) =
        NotificationManagerCompat.from(this).cancel(id.toString(), NOTIFICATION_ID)
}
