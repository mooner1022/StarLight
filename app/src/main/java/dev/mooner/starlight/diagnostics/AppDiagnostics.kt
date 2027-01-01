package dev.mooner.starlight.diagnostics

import android.content.Context
import android.content.Intent
import dev.mooner.starlight.R
import dev.mooner.starlight.core.CrashGuard
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.ui.agent.AgentChatActivity
import dev.mooner.starlight.ui.crash.FatalErrorActivity
import dev.mooner.starlight.ui.settings.update.CheckUpdateConfigActivity
import dev.mooner.starlight.ui.settings.update.seeAvailableUpdate
import dev.mooner.configdsl.R as SlR

/** Asked of each thing the AI may do only once the user allows it. */
internal fun approvalDiagnostic(conversationId: String, callId: String, description: String): Diagnostic =
    diagnostic("agent_approval/$callId") {
        title("AI")
        icon = SlR.drawable.ic_sl_sparkle
        check {
            warning {
                Locale.ENGLISH { "The AI waits for your approval" }
                Locale.KOREAN  { "AI가 승인을 기다려요" }
            } detail description
        }
        fixOnScreen(R.string.diagnostic_open) { context ->
            AgentChatActivity.intent(context, conversationId)
        }
    }

/** Asked of a newer [version] of the app, which the check at [checkedMillis] found. */
internal fun updateDiagnostic(version: String, checkedMillis: Long): Diagnostic =
    diagnostic("app_update/$version") {
        title {
            Locale.ENGLISH { "Update" }
            Locale.KOREAN  { "업데이트" }
        }
        icon = SlR.drawable.ic_sl_download
        check {
            news {
                Locale.ENGLISH { "$version is available" }
                Locale.KOREAN  { "$version 업데이트가 있어요" }
            } since checkedMillis
        }
        fixOnScreen(R.string.diagnostic_open) { context ->
            Intent(context, CheckUpdateConfigActivity::class.java)
        }
        seen(Context::seeAvailableUpdate)
    }

/** Asked of a [crash] that the app came back from. */
internal fun crashDiagnostic(crash: CrashGuard.Crash): Diagnostic =
    diagnostic("app_crash/${crash.time}") {
        title {
            Locale.ENGLISH { "App" }
            Locale.KOREAN  { "앱" }
        }
        icon = SlR.drawable.ic_sl_refresh
        check {
            news {
                Locale.ENGLISH { "The app stopped and started again" }
                Locale.KOREAN  { "앱이 멈췄다가 다시 켜졌어요" }
            } since crash.time
        }
        fixOnScreen(R.string.diagnostic_open) { context ->
            FatalErrorActivity.intent(context, crash.report, blocked = false)
        }
        seen { CrashGuard.see() }
    }
