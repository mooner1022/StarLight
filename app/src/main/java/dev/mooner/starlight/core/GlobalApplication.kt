/*
 *     __. ,       .       .   ,
 *    (__ -+- _.._.|   * _ |_ -+-
 *    .__) | (_][  |___|(_][ ) |
 *                      ._|
 *        Project StarLight
 *
 * GlobalApplication.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.core

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.jakewharton.processphoenix.ProcessPhoenix
import dev.mooner.configdsl.ConfigDSL
import dev.mooner.starlight.BuildConfig
import dev.mooner.starlight.PREF_IS_INITIAL
import dev.mooner.starlight.R
import dev.mooner.starlight.event.ApplicationEvent
import dev.mooner.starlight.logging.LogCollector
import dev.mooner.starlight.plugincore.Info
import dev.mooner.starlight.plugincore.config.GlobalConfig
import dev.mooner.starlight.plugincore.event.EventHandler
import dev.mooner.starlight.plugincore.event.Events
import dev.mooner.starlight.plugincore.event.on
import dev.mooner.starlight.plugincore.logger.LoggerFactory
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.utils.getStarLightDirectory
import dev.mooner.starlight.plugincore.utils.setStarLightDirectory
import dev.mooner.starlight.ui.common.SheetDialogProvider
import dev.mooner.starlight.ui.crash.CrashNotifier
import dev.mooner.starlight.ui.crash.FatalErrorActivity
import dev.mooner.starlight.ui.splash.intro.IntroActivity
import dev.mooner.starlight.utils.checkPermissions
import dev.mooner.starlight.utils.info
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import java.io.File

private val LOG = LoggerFactory.logger {  }

class GlobalApplication: Application(), LifecycleEventObserver {

    override fun onCreate() {
        super.onCreate()
        // The short-lived process that restarts the app; it must not start a second copy of everything.
        if (ProcessPhoenix.isPhoenixProcess(this))
            return
        // Play builds keep everything in the app-specific folder, which needs no storage permission.
        if (!BuildConfig.SHARED_STORAGE)
            setStarLightDirectory(getExternalFilesDir(null) ?: filesDir)
        //Logger.v(T, "Application onCreate() called")
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        isStartupAborted = false // explicit reset
        blockedReport = null
        isSafeStart = false
        ConfigDSL.registerDialogProvider(SheetDialogProvider)
        ConfigDSL.registerDevModeProvider { GlobalConfig.category("dev").getBoolean("dev_mode", false) }
        // What a plugin's code threw inside its settings: kept from ending the screen, and told where logs are read.
        val configLog = LoggerFactory.logger("ConfigDSL")
        ConfigDSL.registerErrorHandler { optionId, what, error ->
            val message = {
                translate {
                    Locale.ENGLISH { "The $what of config option '$optionId' failed: $error" }
                    Locale.KOREAN  { "설정 항목 '$optionId'의 $what 처리 중 오류가 났어요: $error" }
                }
            }
            // A warning comes up as an alert. What the user did themselves was told to them on the row already.
            if (what == ConfigDSL.CALL_BINDING || what == ConfigDSL.CALL_VISIBLE_WHEN)
                configLog.warn(message)
            else
                configLog.info(message)
        }

        mContext = applicationContext
        CrashGuard.init(this)

        val pref = getSharedPreferences("general", 0)
        //pref.edit().clear().commit()
        val isInitial = pref.getBoolean(PREF_IS_INITIAL, true)

        val isPermissionsGrant = checkPermissions(IntroActivity.REQUIRED_PERMISSIONS)

        if (isInitial || !isPermissionsGrant)
            return

        if (BuildConfig.SHARED_STORAGE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            Toast.makeText(this, R.string.permission_storage_needed, Toast.LENGTH_LONG).show()
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                data = Uri.fromParts("package", packageName, null)
            }.also(::startActivity)
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, R.string.permission_overlay_needed, Toast.LENGTH_LONG).show()
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                data = Uri.fromParts("package", packageName, null)
            }.also(::startActivity)
        }

        // Earlier versions blocked the start on any crash with this file; the guard decides now.
        File(getStarLightDirectory(), "STARTUP.info").takeIf(File::isFile)?.delete()
        val verdict = CrashGuard.onProcessStart(System.currentTimeMillis()) {
            getString(R.string.crash_interrupted_report)
        }
        isSafeStart = verdict == CrashGuard.Verdict.SafeStart
        if (verdict is CrashGuard.Verdict.Blocked) {
            println("The same crash keeps coming back, aborting launch..")
            isStartupAborted = true
            blockedReport = verdict.crash.report
            startActivity(FatalErrorActivity.intent(this, verdict.crash.report, blocked = true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }

        // Init LogCollector
        LogCollector

        if (verdict is CrashGuard.Verdict.Recovered) {
            LOG.error { "Restarted after a crash: ${verdict.crash.summary}" }
            CrashNotifier.notifyRecovered(this, verdict.crash)
        }
        if (isSafeStart)
            LOG.warn { "Starting in safe mode: plugins aren't loaded and projects aren't compiled" }

        if (!ForegroundTask.isRunning) {
            LOG.verbose { "Starting foreground task..." }
            val intent = Intent(this, ForegroundTask::class.java)
            try {
                startForegroundService(intent)
                LOG.info(R.string.log_foreground_started)
            } catch (e: IllegalStateException) {
                LOG.error { "Failed to start foreground task: $e" }
            }
        }

        ApplicationSession.init(applicationContext)
            .onEach {
                lastStageValue = it
                EventHandler.fireEvent(ApplicationEvent.Session.StageUpdate(it))
            }
            .onCompletion { cause ->
                if (cause != null)
                    return@onCompletion
                lastStageValue = null
                EventHandler.fireEvent(ApplicationEvent.Session.StageUpdate(null))

                EventHandler.apply {
                    on(callback = ::onProjectCreated)
                    on(callback = ::onProjectInfoUpdated)
                    on(callback = ::onProjectCompiled)
                    on<Events.Scheme.SchemeOpenEvent> {
                        LOG.info { params }
                    }
                }
                LoggerFactory.logger("System").info {
                    """
                    || Project ✦ StarLight |
                    |Running PluginCore v${Info.PLUGINCORE_VERSION}
                    """.trimMargin()
                }
            }
            .launchIn(CoroutineScope(Dispatchers.Default))
    }

    private fun onProjectCreated(event: Events.Project.Create) {
        LOG.verbose { "ProjectCreateEvent called, event= $event, project= ${event.project}" }
    }

    private fun onProjectInfoUpdated(event: Events.Project.InfoUpdate) {
        LOG.verbose { "ProjectInfoUpdateEvent called, event= $event, project= ${event.project}" }
    }

    private fun onProjectCompiled(event: Events.Project.Compile) {
        LOG.verbose { "ProjectCompileEvent called, event= $event, project= ${event.project}" }
    }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        when(event) {
            Lifecycle.Event.ON_START -> {
                mState = STATE_FOREGROUND
                LOG.verbose { "Application state changing to STATE_FOREGROUND" }
            }
            Lifecycle.Event.ON_STOP  -> {
                mState = STATE_BACKGROUND
                LOG.verbose { "Application state changing to STATE_BACKGROUND" }
            }
            else -> {}
        }
        ApplicationEvent.Lifecycle.Update(source, event)
            .also(EventHandler::fireEventWithScope)
    }

    companion object {

        const val STATE_UNDEFINED  = -1
        const val STATE_FOREGROUND = 0
        const val STATE_BACKGROUND = 1

        private var mState: Int = STATE_UNDEFINED
        val state get() = mState

        internal var lastStageValue: String? = null

        @SuppressLint("StaticFieldLeak")
        @JvmStatic
        private var mContext: Context? = null
        fun requireContext(): Context = mContext!!

        var isStartupAborted: Boolean = false
            private set

        /**
         * The crash report of a start that was aborted. The screen showing it is opened as the process starts, which
         * Android doesn't allow from the background, and the user can close it: the splash opens it again from this.
         */
        var blockedReport: String? = null
            private set

        /** This process started without plugins and without compiling the projects, as the user chose after a crash. */
        var isSafeStart: Boolean = false
            private set
    }
}