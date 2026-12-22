package id.kasaku.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    private val _availableUpdate = MutableStateFlow<UpdateManifest?>(null)
    val availableUpdate: StateFlow<UpdateManifest?> = _availableUpdate.asStateFlow()
    @Volatile private var lastBgCheckMillis = 0L

    suspend fun checkInBackgroundIfDue(
        manifestUrl: String,
        currentVersionCode: Int,
        currentVersionName: String,
        authToken: String = "",
        force: Boolean = false,
    ): UpdateManifest? {
        val now = System.currentTimeMillis()
        if (!force && lastBgCheckMillis > 0L && (now - lastBgCheckMillis) < BG_CHECK_COOLDOWN_MS) {
            return _availableUpdate.value
        }
        lastBgCheckMillis = now
        val result = checkForUpdate(manifestUrl, currentVersionCode, currentVersionName, authToken)
        return when (result) {
            is UpdateCheckResult.Available -> {
                val notifyKey = "${result.manifest.versionCode}_${result.manifest.versionName}"
                val lastNotified = prefs.getString(KEY_LAST_NOTIFIED_VERSION, null)
                if (notifyKey != lastNotified) {
                    UpdateNotificationHelper.postUpdateAvailable(context, result.manifest)
                    prefs.edit().putString(KEY_LAST_NOTIFIED_VERSION, notifyKey).apply()
                }
                result.manifest
            }
            else -> null
        }
    }

    suspend fun checkForUpdate(
        manifestUrl: String,
        currentVersionCode: Int,
        currentVersionName: String,
        authToken: String = "",
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val trimmedUrl = manifestUrl.trim()
        if (!UpdateManifestParser.isSafeUpdateUrl(trimmedUrl)) {
            return@withContext UpdateCheckResult.Error("Invalid update URL")
        }

        val cleanToken = authToken.trim()
        val request = Request.Builder()
            .url(trimmedUrl)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache")
            .header("Pragma", "no-cache")
            .header("User-Agent", "Kasaku-Android/$currentVersionName")
            .apply {
                if (cleanToken.isNotEmpty()) {
                    header("Authorization", "Bearer $cleanToken")
                }
            }
            .get()
            .build()

        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@use UpdateCheckResult.Error("HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val manifest = UpdateManifestParser.parse(body)
                    ?: return@use UpdateCheckResult.Error("Manifest APK tidak ditemukan")

                if (UpdateManifestParser.isNewerVersion(manifest, currentVersionCode, currentVersionName)) {
                    _availableUpdate.value = manifest
                    UpdateCheckResult.Available(manifest)
                } else {
                    _availableUpdate.value = null
                    UpdateCheckResult.UpToDate
                }
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.message ?: "Network error")
        }
    }

    fun downloadApk(
        apkUrl: String,
        expectedSha256: String? = null,
        authToken: String = "",
        apiAssetUrl: String? = null,
    ): Flow<UpdateDownloadState> = flow {
        val cleanToken = authToken.trim()
        val useApiAsset = cleanToken.isNotEmpty() && !apiAssetUrl.isNullOrBlank() && UpdateManifestParser.isSafeUpdateUrl(apiAssetUrl)
        val trimmedUrl = (if (useApiAsset) apiAssetUrl else apkUrl).orEmpty().trim()
        if (!UpdateManifestParser.isSafeUpdateUrl(trimmedUrl)) {
            emit(UpdateDownloadState.Error("URL APK tidak valid"))
            return@flow
        }

        emit(UpdateDownloadState.Downloading(0))

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val tempFile = File(updatesDir, "kasaku-update.apk.tmp")
        val targetFile = File(updatesDir, "kasaku-update.apk")
        tempFile.delete()

        val request = Request.Builder()
            .url(trimmedUrl)
            .header("User-Agent", "Kasaku-Android-Updater")
            .apply {
                if (useApiAsset) {
                    header("Accept", "application/octet-stream")
                    header("Authorization", "Bearer $cleanToken")
                } else if (cleanToken.isNotEmpty()) {
                    header("Authorization", "Bearer $cleanToken")
                }
            }
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(UpdateDownloadState.Error("HTTP ${response.code}"))
                    return@flow
                }
                val body = response.body ?: run {
                    emit(UpdateDownloadState.Error("Empty response"))
                    return@flow
                }
                val totalBytes = body.contentLength()
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastPct = -1

                body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct && (pct - lastPct >= 3 || pct == 100)) {
                                    lastPct = pct
                                    emit(UpdateDownloadState.Downloading(pct))
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (!expectedSha256.isNullOrBlank()) {
                    val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actualHex.equals(expectedSha256.trim(), ignoreCase = true)) {
                        tempFile.delete()
                        emit(UpdateDownloadState.Error("SHA-256 checksum mismatch"))
                        return@flow
                    }
                }

                targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                emit(UpdateDownloadState.ReadyToInstall(targetFile))
            }
        } catch (e: Exception) {
            tempFile.delete()
            emit(UpdateDownloadState.Error(e.message ?: "Download failed"))
        }
    }.flowOn(Dispatchers.IO)

    fun canInstallPackages(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.packageManager.canRequestPackageInstalls()
    } else {
        true
    }

    fun launchApkInstaller(activityContext: Context, apkFile: File): Boolean {
        if (!canInstallPackages()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activityContext.packageName}"),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { activityContext.startActivity(settingsIntent) }
            }
            return false
        }

        val apkUri = FileProvider.getUriForFile(
            activityContext,
            "${activityContext.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        activityContext.startActivity(installIntent)
        return true
    }

    companion object {
        private const val PREFS_NAME = "kasaku_update_prefs"
        private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
        private const val BG_CHECK_COOLDOWN_MS = 6L * 60L * 60L * 1000L
    }
}
