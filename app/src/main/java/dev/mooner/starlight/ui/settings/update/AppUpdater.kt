package dev.mooner.starlight.ui.settings.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.database.getLongOrNull
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import dev.mooner.peekalert.PeekAlert
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.config.GlobalConfig
import dev.mooner.starlight.plugincore.logger.LoggerFactory
import dev.mooner.starlight.ui.common.showSheet
import dev.mooner.starlight.utils.PeekLevel
import dev.mooner.starlight.utils.VersionChecker
import dev.mooner.starlight.utils.createSimplePeek
import dev.mooner.starlight.utils.getAppVersionCode
import dev.mooner.starlight.utils.getPackageInfo
import dev.mooner.starlight.utils.look
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

private val LOG = LoggerFactory.logger("UpdateChecker")

private const val CA_UPDATE_CONFIG = "update_config"

sealed interface UpdateCheckResult {
    data class Available(val version: VersionChecker.VersionInfo, val changelog: String?): UpdateCheckResult
    data object UpToDate: UpdateCheckResult
    data object Failed: UpdateCheckResult
}

val isAutoUpdateCheckEnabled: Boolean
    get() = GlobalConfig.category(CA_UPDATE_CONFIG).getBoolean("auto_check", true)

private val updateChannel: VersionChecker.Channel
    get() = GlobalConfig.category(CA_UPDATE_CONFIG)
        .getInt("channel", VersionChecker.Channel.STABLE.ordinal)
        .let { VersionChecker.Channel.entries.getOrElse(it) { VersionChecker.Channel.STABLE } }

private val mAvailableUpdate = MutableStateFlow<UpdateCheckResult.Available?>(null)
/** The newer version that the last check found, until the user has seen it. */
val availableUpdate: StateFlow<UpdateCheckResult.Available?> = mAvailableUpdate.asStateFlow()

/** The user has seen that there is a newer version; the one after it is told of again. */
fun Context.seeAvailableUpdate() {
    val update = mAvailableUpdate.getAndUpdate { null } ?: return
    getSharedPreferences("general", 0).edit {
        putInt("seenUpdate", update.version.versionCode)
    }
}

private fun Context.isUpdateSeen(update: UpdateCheckResult.Available): Boolean =
    getSharedPreferences("general", 0).getInt("seenUpdate", 0) >= update.version.versionCode

fun Context.lastUpdateCheckMillis(): Long =
    getSharedPreferences("general", 0).getLong("lastUpdateCheck", 0)

suspend fun Context.checkForUpdate(): UpdateCheckResult =
    withContext(Dispatchers.IO) {
        val checker = VersionChecker()
        val channel = updateChannel
        val version = checker.fetchVersion(channel)
        LOG.debug { "checkUpdate channel: $channel, version: $version" }
        if (version == null)
            return@withContext UpdateCheckResult.Failed

        getSharedPreferences("general", 0).edit {
            putLong("lastUpdateCheck", System.currentTimeMillis())
        }
        val result = if (version.versionCode <= getAppVersionCode())
            UpdateCheckResult.UpToDate
        else
            UpdateCheckResult.Available(version, checker.fetchChangeLog(version))
        mAvailableUpdate.value = (result as? UpdateCheckResult.Available)?.takeUnless { isUpdateSeen(it) }
        result
    }

class AppUpdater(private val activity: ComponentActivity) {

    private var onPermissionResult: ((Boolean) -> Unit)? = null

    private val permissionLauncher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        onPermissionResult?.invoke(activity.packageManager.canRequestPackageInstalls())
        onPermissionResult = null
    }

    fun showUpdateDialog(update: UpdateCheckResult.Available) {
        val version = update.version
        activity.showSheet {
            title = activity.getString(R.string.app_update_title)
            markdown = """
                |${activity.getString(R.string.app_update_available)}
                |${activity.getPackageInfo().versionName} >> ${version.version}
                |${activity.getString(R.string.app_update_ask)}
                |
                |
                |${update.changelog ?: activity.getString(R.string.app_update_no_changelog)}
                """.trimMargin()
            icon = dev.mooner.configdsl.R.drawable.ic_sl_download
            cancelOnTouchOutside = false
            positive(R.string.ok) { download(version) }
            negative(R.string.cancel)
        }
    }

    private fun download(version: VersionChecker.VersionInfo) {
        val dest = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!!
            .resolve("sl_update")
            .also(File::mkdirs)
            .resolve("sl_${version.version}_${version.versionCode}.apk")

        val alert = activity.createSimplePeek(text = activity.getString(R.string.app_update_downloading)) {
            position = PeekAlert.Position.Bottom
            iconRes = dev.mooner.configdsl.R.drawable.ic_sl_download
            autoHideMillis = null
        }.also { it.peek() }

        downloadFile(version.downloadUrl, dest)
            .onEach { status ->
                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        alert.look(activity, PeekLevel.SUCCESS, activity.getString(R.string.app_update_downloaded)).peek()
                        if (!ensureInstallPermission()) {
                            Toast.makeText(activity, R.string.app_update_no_permission, Toast.LENGTH_LONG).show()
                            return@onEach
                        }
                        requestInstall(FileProvider.getUriForFile(activity, "dev.mooner.starlight.provider", dest))
                    }
                    DownloadManager.STATUS_FAILED -> {
                        alert.look(activity, PeekLevel.ERROR, activity.getString(R.string.app_update_download_failed)).peek()
                    }
                }
            }
            .launchIn(activity.lifecycleScope)
    }

    private suspend fun ensureInstallPermission(): Boolean {
        if (activity.packageManager.canRequestPackageInstalls())
            return true
        Toast.makeText(activity, R.string.app_update_allow_install, Toast.LENGTH_LONG).show()
        return suspendCancellableCoroutine { cont ->
            onPermissionResult = { granted -> cont.resume(granted) }
            permissionLauncher.launch(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                    .setData("package:${activity.packageName}".toUri())
            )
        }
    }

    private fun downloadFile(url: String, dest: File): Flow<Int> {
        val downloadManager = activity.getSystemService(DownloadManager::class.java)
        val downloadId = downloadManager.findDownload(dest) ?: run {
            dest.delete()
            val request = DownloadManager.Request(url.toUri())
                .setDestinationUri(Uri.fromFile(dest))
                .installFromNotification()
                .setTitle(activity.getString(R.string.app_update_download_title))
                .setDescription(activity.getString(R.string.app_update_download_description))
            downloadManager.enqueue(request)
        }

        return flow {
            while (true) {
                val status = downloadManager.query(DownloadManager.Query().setFilterById(downloadId)).use { cursor ->
                    if (!cursor.moveToFirst())
                        return@use null
                    val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    if (status == DownloadManager.STATUS_RUNNING) {
                        val total = cursor.getLongOrNull(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val downloaded = cursor.getLongOrNull(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        LOG.verbose { "update download: $downloaded / $total" }
                    }
                    status
                }
                if (status == DownloadManager.STATUS_SUCCESSFUL || status == DownloadManager.STATUS_FAILED) {
                    emit(status)
                    break
                }
                delay(100.milliseconds)
            }
        }.flowOn(Dispatchers.IO)
    }

    /** The download into [dest] that an earlier screen started, if it goes on or its file is there. */
    private fun DownloadManager.findDownload(dest: File): Long? =
        query(DownloadManager.Query().setFilterByStatus(DownloadManager.STATUS_FAILED.inv())).use { cursor ->
            val id = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
            val uri = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI)
            val status = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
            generateSequence { cursor.takeIf(Cursor::moveToNext) }
                .firstOrNull {
                    it.getString(uri) == Uri.fromFile(dest).toString() &&
                        (it.getInt(status) != DownloadManager.STATUS_SUCCESSFUL || dest.isFile)
                }
                ?.getLong(id)
        }

    private fun requestInstall(uri: Uri) =
        activity.requestApkInstall(uri)
}
