package dev.mooner.starlight.diagnostics

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import dev.mooner.starlight.CA_GENERAL
import dev.mooner.starlight.R
import dev.mooner.starlight.agent.AgentHub
import dev.mooner.starlight.core.ApplicationSession
import dev.mooner.starlight.core.CrashGuard
import dev.mooner.starlight.event.ApplicationEvent
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.config.GlobalConfig
import dev.mooner.starlight.plugincore.event.EventHandler
import dev.mooner.starlight.plugincore.event.Events
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.script.errors.isError
import dev.mooner.starlight.ui.settings.notifications.NotificationRulesActivity
import dev.mooner.starlight.ui.settings.solver.readNotificationRuleFile
import dev.mooner.starlight.ui.settings.solver.unwrapData
import dev.mooner.starlight.ui.settings.update.availableUpdate
import dev.mooner.starlight.ui.settings.update.lastUpdateCheckMillis
import dev.mooner.starlight.utils.secureSettingChanges
import dev.mooner.starlight.utils.updatedMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach

private const val CF_GLOBAL_POWER = "global_power"
/** The system's setting that lists who may read notifications. */
private const val ENABLED_LISTENERS = "enabled_notification_listeners"
/** What changes in the meantime is asked about once: a bot can log errors faster than they need telling. */
private const val CHECK_INTERVAL_MILLIS = 200L

/**
 * Asks whether the bots can work and whether anything waits for the user, again each time an answer may have changed.
 * What shows the answers reads [state]; what solves a problem changes what was asked about, and the answer follows.
 */
object Diagnostics {

    val globalPower = diagnostic("global_power") {
        title {
            Locale.ENGLISH { "Power" }
            Locale.KOREAN  { "전원" }
        }
        icon = R.drawable.ic_round_power_settings_new_24
        check {
            if (GlobalConfig.category(CA_GENERAL).getBoolean(CF_GLOBAL_POWER, true))
                ok {
                    Locale.ENGLISH { "On" }
                    Locale.KOREAN  { "켜짐" }
                }
            else
                powerOff()
        }
        fix(R.string.diagnostic_turn_on) {
            GlobalConfig.edit {
                category(CA_GENERAL)[CF_GLOBAL_POWER] = true
            }
        }
    }

    internal fun DiagnosticCheckScope.powerOff(): DiagnosticResult =
        warning {
            Locale.ENGLISH { "The power is off" }
            Locale.KOREAN  { "전원이 꺼졌어요" }
        } detail {
            Locale.ENGLISH { "No bot answers" }
            Locale.KOREAN  { "모든 봇이 답하지 않아요" }
        }

    val notificationAccess = diagnostic("notification_access") {
        title {
            Locale.ENGLISH { "Notifications" }
            Locale.KOREAN  { "알림 접근" }
        }
        icon = R.drawable.ic_round_notifications_24
        isAlerting = true
        check { context ->
            if (context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context))
                ok {
                    Locale.ENGLISH { "Granted" }
                    Locale.KOREAN  { "허용됨" }
                }
            else
                notificationAccessOff()
        }
        fixOnScreen(R.string.diagnostic_turn_on) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
    }

    internal fun DiagnosticCheckScope.notificationAccessOff(): DiagnosticResult =
        error {
            Locale.ENGLISH { "Notification access is off" }
            Locale.KOREAN  { "알림 접근이 꺼졌어요" }
        } detail {
            Locale.ENGLISH { "No bot gets messages" }
            Locale.KOREAN  { "모든 봇이 메시지를 못 받아요" }
        }

    val packageRules = diagnostic("package_rules") {
        title {
            Locale.ENGLISH { "Package rules" }
            Locale.KOREAN  { "패키지 규칙" }
        }
        icon = R.drawable.ic_round_construction_24
        check {
            val count = readNotificationRuleFile()
                ?.let(::unwrapData)
                ?.size
                ?: 0
            // With automatic rules on, the saved rules aren't in use: there is nothing to add.
            if (GlobalConfig.category("noti_rules").getBoolean("auto_rule", true))
                ok {
                    Locale.ENGLISH { "Automatic" }
                    Locale.KOREAN  { "자동 설정" }
                }
            else if (count > 0)
                ok {
                    Locale.ENGLISH { "$count rules" }
                    Locale.KOREAN  { "${count}개" }
                }
            else
                noPackageRules()
        }
        fixOnScreen(R.string.diagnostic_add) { context ->
            Intent(context, NotificationRulesActivity::class.java)
        }
    }

    internal fun DiagnosticCheckScope.noPackageRules(): DiagnosticResult =
        error {
            Locale.ENGLISH { "There are no package rules" }
            Locale.KOREAN  { "패키지 규칙이 없어요" }
        } detail {
            Locale.ENGLISH { "No bot gets messages" }
            Locale.KOREAN  { "모든 봇이 메시지를 못 받아요" }
        }

    val projects = diagnostic("projects") {
        title {
            Locale.ENGLISH { "Projects" }
            Locale.KOREAN  { "프로젝트" }
        }
        icon = R.drawable.ic_round_projects_24
        check {
            if (!ApplicationSession.isInitComplete)
                return@check info {
                    Locale.ENGLISH { "Loading" }
                    Locale.KOREAN  { "불러오는 중" }
                }
            val total = Session.projectManager.getProjects().size
            val enabled = Session.projectManager.getEnabledProjects().size
            if (total == 0)
                info {
                    Locale.ENGLISH { "None" }
                    Locale.KOREAN  { "없음" }
                }
            else
                ok {
                    Locale.ENGLISH { "$enabled/$total active" }
                    Locale.KOREAN  { "${total}개 중 ${enabled}개 활성" }
                }
        }
    }

    /** What there is to ask now, in the order the answers are shown: first what stops every bot. */
    private fun questions(context: Context): List<Diagnostic> = buildList {
        add(notificationAccess)
        add(globalPower)
        add(packageRules)
        add(projects)
        if (ApplicationSession.isInitComplete)
            Session.projectManager.getProjects().mapNotNullTo(this) { projectDiagnostic(it, context) }
        AgentHub.instance.value?.runtime?.pendingApprovals?.value?.forEach { (conversationId, call) ->
            add(approvalDiagnostic(conversationId, callId = call.first, description = call.second))
        }
        availableUpdate.value?.let { add(updateDiagnostic(it.version.version, context.lastUpdateCheckMillis())) }
        // One from before the app was updated isn't news, and may be gone with it.
        CrashGuard.unseen.value?.takeIf { it.time > context.updatedMillis }?.let { add(crashDiagnostic(it)) }
    }

    /** Emits whenever an answer may have changed. The states in it emit at once, which makes the first check. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun changes(context: Context): Flow<*> = merge(
        EventHandler.eventFlow.filter { event ->
            when (event) {
                is Events.Config.GlobalConfigUpdate,
                is Events.Project.Create, is Events.Project.InfoUpdate,
                is Events.Project.Compile, is Events.Project.Delete,
                is ApplicationEvent.Session.StageUpdate -> true
                is Events.Log.Create -> event.log.isError && event.log.projectId != null
                else -> false
            }
        },
        context.secureSettingChanges(ENABLED_LISTENERS),
        AgentHub.instance.flatMapLatest { it?.runtime?.pendingApprovals ?: emptyFlow() },
        availableUpdate,
        CrashGuard.unseen,
        DiagnosticPreviews.shown,
    )

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val mState = MutableStateFlow(emptyList<Diagnosis>())
    /** What every diagnostic says now. All that shows it reads it here, so the parts of the app never disagree. */
    val state: StateFlow<List<Diagnosis>> = mState.asStateFlow()

    fun start(context: Context) {
        changes(context)
            .conflate()
            .onEach {
                mState.value = DiagnosticPreviews.over(questions(context)).map { Diagnosis(it, it.check(context)) }
                delay(CHECK_INTERVAL_MILLIS)
            }
            .launchIn(scope)
    }

    /** That the power is off, for the title of the home tab. */
    val powerWarning: String?
        get() = state.value
            .find { it.diagnostic.id == globalPower.id && it.isProblem }
            ?.let { "⚠ ${it.result.summary}" }
}
