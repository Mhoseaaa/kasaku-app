package id.kasaku.app.update

import java.io.File

data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String = "",
    val sha256: String? = null,
    val apiAssetUrl: String? = null,
)

sealed interface UpdateCheckResult {
    data class Available(val manifest: UpdateManifest) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Error(val detail: String) : UpdateCheckResult
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data object Checking : UpdateDownloadState
    data object UpToDate : UpdateDownloadState
    data class Available(val manifest: UpdateManifest) : UpdateDownloadState
    data class Downloading(val progressPercent: Int) : UpdateDownloadState
    data class ReadyToInstall(val apkFile: File) : UpdateDownloadState
    data object PermissionRequired : UpdateDownloadState
    data class Error(val detail: String) : UpdateDownloadState
}
