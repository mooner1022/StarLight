/*
 * ApplicationSession.kt created by Minki Moon(mooner1022) on 4/25/23, 1:12 AM
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.core

import android.content.Context
import android.content.pm.PackageInfo
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import dev.mooner.starlight.BuildConfig
import dev.mooner.starlight.CA_PLUGIN
import dev.mooner.starlight.CF_SAFE_MODE
import dev.mooner.starlight.R
import dev.mooner.starlight.api.ApiLevels
import dev.mooner.starlight.api.CoreApis
import dev.mooner.starlight.diagnostics.DiagnosticNotifier
import dev.mooner.starlight.diagnostics.Diagnostics
import dev.mooner.starlight.plugincore.project.ProjectCallGate
import dev.mooner.starlight.plugincore.project.ProjectErrorListener
import dev.mooner.starlight.script.chat.ChatWaits
import dev.mooner.starlight.script.errors.ProjectErrors
import dev.mooner.starlight.script.errors.UncaughtErrors
import dev.mooner.starlight.script.lint.EngineLinters
import dev.mooner.starlight.script.schedule.ScheduleAlarms
import dev.mooner.starlight.languages.neonjs.JSNeon
import dev.mooner.starlight.languages.rhino.JSRhino
import dev.mooner.starlight.listener.NotificationListener
import dev.mooner.starlight.listener.RoomRestore
import dev.mooner.starlight.listener.specs.AndroidRParserSpec
import dev.mooner.starlight.listener.specs.ConversationShortcutParserSpec
import dev.mooner.starlight.listener.specs.DefaultParserSpec
import dev.mooner.starlight.media.MediaSharing
import dev.mooner.starlight.plugincore.Info
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.chat.ParserSpecManager
import dev.mooner.starlight.plugincore.config.GlobalConfig
import dev.mooner.starlight.plugincore.logger.LoggerFactory
import dev.mooner.starlight.plugincore.plugin.PluginContext
import dev.mooner.starlight.plugincore.project.event.ProjectEventBuilder
import dev.mooner.starlight.plugincore.project.event.ProjectEventManager
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.utils.NetworkUtil
import dev.mooner.starlight.plugincore.utils.getStarLightDirectory
import dev.mooner.starlight.plugincore.version.Version
import dev.mooner.starlight.stats.LogStats
import dev.mooner.starlight.stats.MessageStats
import dev.mooner.starlight.stats.ScriptWidgetEntries
import dev.mooner.starlight.ui.agent.AgentWidget
import dev.mooner.starlight.ui.debugroom.DebugRoomFragment
import dev.mooner.starlight.ui.widget.*
import dev.mooner.starlight.utils.callPlugin
import dev.mooner.starlight.utils.getKakaoTalkVersion
import dev.mooner.starlight.utils.hideFromGallery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import java.io.File
import kotlin.system.exitProcess

private val logger = LoggerFactory.logger {  }

object ApplicationSession {

    var kakaoTalkVersion: Version? = null
        private set

    var initMillis: Long = 0L
        private set

    @JvmStatic
    // Read by the notification listener's thread as the app starts.
    @Volatile
    var initState: Session.InitState = Session.InitState.None
        private set

    val isInitComplete
        get() = initState == Session.InitState.Done

    internal fun init(context: Context): Flow<String> = flow {
        if (initState != Session.InitState.None) {
            logger.warn { "Rejecting re-init of ApplicationSession" }
            return@flow
        }
        RoomRestore.appStarted()
        initState = Session.InitState.Processing

        setExceptionHandler(context)
        CrashGuard.startBegan()
        LogStats.start()
        MessageStats.start()
        ScriptWidgetEntries.start()
        //ConfigDSL.registerAdapterImpl(::ParentConfigAdapterImpl)

        emit(context.getString(R.string.step_check_kakaotalk_version))
        context.getKakaoTalkVersion()?.let { version ->
            if (Version.check(version))
                kakaoTalkVersion = Version.fromString(version)
            else
                logger.error { "카카오톡 버전 파싱에 실패했어요. (버전: ${version})" }
        }
        logger.info { "카카오톡 버전: $kakaoTalkVersion" }

        emit(context.getString(R.string.step_plugincore_init))

        val locale = context.getString(R.string.locale_name)
            .runCatching(Locale::valueOf)
            .getOrNull() ?: Locale.ENGLISH
        logger.debug { "Initializing with locale $locale" }

        val pContext = Session.init(locale, getStarLightDirectory(), context.codeCacheDir)
            ?: error("PluginCore session is already initialized")

        Session.languageManager.apply {
            //addLanguage("", JSV8())
            addLanguage(pContext, JSRhino())
            addLanguage(pContext, JSNeon())
            //addLanguage(GraalVMLang())
        }

        // Before plugins load: the built-in MediaSharer takes the name, and an installed Media Sharer plugin's Api is
        // then skipped as a duplicate.
        MediaSharing.init(context)
        CoreApis.earlyApis().forEach { Session.apiManager.addApi(it) }
        // Before any project compiles: a message a script waits for with Chat.waitFor is held back from the others.
        ProjectCallGate.current = ChatWaits
        ProjectErrorListener.current = UncaughtErrors.listener
        // Before the projects load, as one that fails to compile then is told of too.
        Diagnostics.start(context)
        DiagnosticNotifier.start(context)
        // The editor asks these for what it marks in a script as one types.
        EngineLinters.install()
        // Before any project compiles, as compiling scripts schedule their tasks (Schedule).
        ScheduleAlarms.init(context)

        if (!BuildConfig.DYNAMIC_PLUGINS) {
            logger.info { "Plugins aren't available in this build" }
        } else if (!GlobalApplication.isSafeStart && !GlobalConfig.category(CA_PLUGIN).getBoolean(CF_SAFE_MODE, false)) {
            Session.pluginLoader.loadPlugins(context)
                .flowOn(Dispatchers.Default)
                .catch { logger.error(it) }
                .onEach { value ->
                    if (value is String)
                        emit(context.getString(R.string.step_plugins).format(value))
                }
                .collect()
        } else {
            logger.info { "Skipping plugin load..." }
            Session.pluginLoader.scanPlugins()
        }

        emit(context.getString(R.string.step_default_lib))

        ParserSpecManager.apply {
            registerSpec(DefaultParserSpec())
            registerSpec(AndroidRParserSpec())
            registerSpec(ConversationShortcutParserSpec())
        }

        CoreApis.apis().forEach { Session.apiManager.addApi(it) }

        Session.widgetManager.apply {
            //val name = "기본 위젯"
            addWidget(pContext, StatusWidget)
            addWidget(pContext, UptimeWidget)
            addWidget(pContext, LogsWidget)
            addWidget(pContext, ErrorMonitorWidget)
            addWidget(pContext, JobsWidget)
            addWidget(pContext, MessageActivityWidget)
            addWidget(pContext, ScriptWidget)
            addWidget(pContext, AgentWidget)
            if (GlobalConfig.category("dev").getBoolean("dev_mode", false)) {
                addWidget(pContext, DummyWidgetSlim::class.java)
                addWidget(pContext, LogGenWidget::class.java)
            }
            //addWidget(pContext, DashboardWidget::class.java)
        }

        registerProjectEvents(pContext) {
            for ((category, events) in CoreApis.events)
                category(category) { events.forEach { plus(it) } }
        }

        // After the APIs and events, whose names the levels list; before the projects, whose events the levels gate.
        ApiLevels.register(context)

        emit(context.getString(R.string.step_projects))
        Session.projectLoader.loadProjects(force = false, precompile = !GlobalApplication.isSafeStart)
        // Not before: as the app starts, the projects compile in the version they had.
        ProjectErrors.start()
        for (project in Session.projectManager.getProjects())
            ApiLevels.migrate(project)
        // Debug rooms kept the bots' files where the gallery listed them, before their folders were hidden from it.
        for (project in Session.projectManager.getProjects())
            project.directory.resolve(DebugRoomFragment.DIR_NAME).takeIf(File::isDirectory)?.hideFromGallery(context)

        setNetworkHandler(context)

        initState = Session.InitState.Done
        NotificationListener.onAppReady()
        initMillis = System.currentTimeMillis()
        CrashGuard.startFinished()
    }

    internal fun shutdown() {
        try {
            Session.shutdown()
        } catch (e: Exception) {
            logger.wtf { "Failed to gracefully shutdown Session: ${e.localizedMessage}\ncause:\n${e.stackTrace}" }
        }
    }

    private fun registerProjectEvents(coreContext: PluginContext, builder: ProjectEventBuilder.() -> Unit) {
        val events = ProjectEventBuilder(coreContext).apply(builder).build()

        for ((id, event) in events) {
            ProjectEventManager.register(id, event)
        }
    }

    private fun setNetworkHandler(context: Context) {
        NetworkUtil.registerNetworkStatusListener(context)
        NetworkUtil.addOnNetworkStateChangedListener { state ->
            // Each listener by itself: this runs on the system's connectivity thread, where one that throws would
            // take the app down, and would keep the change from the listeners after it.
            for (plugin in Session.pluginManager.plugins)
                for (listener in plugin.getListeners())
                    callPlugin({ logger.error { "Failed to call network event for plugin '${plugin.info.id}': $it" } }) {
                        listener.onNetworkStateChanged(state)
                    }
        }
    }

    private fun setExceptionHandler(context: Context) {
        // The platform's handler tells the system that the app crashed: it then finishes the activity that crashed
        // instead of starting it again in a new process, as it would after a plain exit.
        val platformHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { paramThread, paramThrowable ->
            val pInfo: PackageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val versionCode = PackageInfoCompat.getLongVersionCode(pInfo)

            val errMsg = """
            |*** 치명적인 오류가 발생했습니다. 앱을 종료하는 중... ***
            |[버그 제보시 아래 메세지를 첨부해주세요.]
            |──────────
            |StarLight v${pInfo.versionName}(build ${versionCode})
            |PluginCore v${Info.PLUGINCORE_VERSION}
            |Build.VERSION.SDK_INT: ${Build.VERSION.SDK_INT}
            |Build.DEVICE: ${Build.DEVICE}
            |thread  : ${paramThread.name}
            |message : ${paramThrowable.localizedMessage}
            |cause   : ${paramThrowable.cause}
            |┉┉┉┉┉┉┉┉┉┉
            |Stack Trace:
            |
            """.trimMargin() + paramThrowable.stackTraceToString() + "\n──────────"

            try {
                CrashGuard.record(paramThrowable, errMsg, whileStarting = !isInitComplete)
            } catch (e: Throwable) {
                e.printStackTrace()
            } finally {
                logger.wtf { errMsg }
                shutdown()
                platformHandler?.uncaughtException(paramThread, paramThrowable)
                exitProcess(2)
            }
        }
    }
}