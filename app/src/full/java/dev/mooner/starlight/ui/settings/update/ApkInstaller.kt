package dev.mooner.starlight.ui.settings.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri

private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

/** Hands a downloaded StarLight APK to the system installer. */
internal fun Context.requestApkInstall(uri: Uri) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, APK_MIME_TYPE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(intent)
}

/** Has the download's notification install the APK once it is done, for when the screen that asked is gone by then. */
internal fun DownloadManager.Request.installFromNotification(): DownloadManager.Request =
    setMimeType(APK_MIME_TYPE)
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
