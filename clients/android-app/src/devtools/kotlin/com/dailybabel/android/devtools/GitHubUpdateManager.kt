package com.dailybabel.android.devtools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.dailybabel.android.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Which release track to poll. Chrome strings are English per AGENTS §3. */
enum class UpdateChannel(val label: String) {
    DEV_LATEST("Dev Latest"),
    STABLE("Stable"),
}

@Serializable
data class RemoteVersionInfo(
    val versionCode: Int = 0,
    val commitSha: String = "",
    val shortSha: String = "",
    val sha256: String = "",
    val tag: String = "",
    val apkName: String = "dailybabel-arm64.apk",
)

@Serializable
private data class GitHubReleaseAsset(
    val name: String = "",
    val url: String = "",
)

@Serializable
private data class GitHubReleaseJson(
    val tag_name: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList(),
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data object UpToDate : UpdateCheckState
    data class UpdateAvailable(val info: RemoteVersionInfo) : UpdateCheckState
    data class Downloading(val progress: Float) : UpdateCheckState
    data object Verifying : UpdateCheckState
    data class ReadyToInstall(val info: RemoteVersionInfo, val apkFile: File) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

/**
 * Android-only GitHub release updater (devtools flavor).
 *
 * Identity comparison is commitSha-first: version.json's versionCode is the CI
 * run number while the Gradle versionCode only tracks it for CI-built devtools
 * APKs, so a SHA mismatch (or an unknown "local" build) is the authoritative
 * "update available" signal.
 */
class GitHubUpdateManager(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val state: StateFlow<UpdateCheckState> = _state.asStateFlow()

    fun destroy() = scope.cancel()

    fun checkForUpdate(channel: UpdateChannel) {
        scope.launch {
            _state.value = UpdateCheckState.Checking
            try {
                val info = when (channel) {
                    UpdateChannel.DEV_LATEST -> fetchDevLatestVersionJson()
                    UpdateChannel.STABLE -> fetchStableVersionJson()
                }
                val installed = BuildConfig.GIT_COMMIT_SHA
                // CI publishes full SHAs; local/dev builds may carry short ones.
                val sameCommit = installed != "local" &&
                    (installed.startsWith(info.commitSha) || info.commitSha.startsWith(installed))
                val newerVersion = info.versionCode > BuildConfig.VERSION_CODE
                _state.value = if (sameCommit && !newerVersion) {
                    UpdateCheckState.UpToDate
                } else {
                    UpdateCheckState.UpdateAvailable(info)
                }
            } catch (t: Throwable) {
                _state.value = UpdateCheckState.Error(t.message ?: "Network error")
            }
        }
    }

    fun downloadAndVerify(info: RemoteVersionInfo) {
        scope.launch {
            try {
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val target = File(dir, info.apkName)
                if (target.exists()) target.delete()
                val url = "https://github.com/${BuildConfig.UPDATE_REPO}" +
                    "/releases/download/${info.tag}/${info.apkName}"
                val connection = open(url)
                try {
                    val total = connection.contentLengthLong
                    connection.inputStream.use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                            var written = 0L
                            _state.value = UpdateCheckState.Downloading(0f)
                            var read = input.read(buffer)
                            while (read >= 0) {
                                output.write(buffer, 0, read)
                                written += read
                                if (total > 0L) {
                                    _state.value = UpdateCheckState.Downloading(
                                        (written.toFloat() / total.toFloat()).coerceIn(0f, 1f),
                                    )
                                }
                                read = input.read(buffer)
                            }
                        }
                    }
                } finally {
                    connection.disconnect()
                }
                _state.value = UpdateCheckState.Verifying
                val actual = sha256Of(target)
                if (!actual.equals(info.sha256, ignoreCase = true)) {
                    target.delete()
                    _state.value = UpdateCheckState.Error("SHA-256 mismatch — APK deleted")
                } else {
                    _state.value = UpdateCheckState.ReadyToInstall(info, target)
                }
            } catch (t: Throwable) {
                _state.value = UpdateCheckState.Error(t.message ?: "Download failed")
            }
        }
    }

    /** Returns true when the installer intent could be launched. */
    fun launchInstaller(info: RemoteVersionInfo, apkFile: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(intent) }.isSuccess
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW, uri)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK,
            )
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    private fun fetchDevLatestVersionJson(): RemoteVersionInfo {
        val raw = httpGetBytes(
            "https://github.com/${BuildConfig.UPDATE_REPO}" +
                "/releases/download/dailybabel-dev-latest/version.json",
        )
        return json.decodeFromString(raw.decodeToString())
    }

    private suspend fun fetchStableVersionJson(): RemoteVersionInfo {
        val releaseJson = httpGetBytes(
            "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest",
        )
        val release = json.decodeFromString<GitHubReleaseJson>(releaseJson.decodeToString())
        val asset = release.assets.firstOrNull { it.name == "version.json" }
            ?: error("Stable release ${release.tag_name} has no version.json asset")
        val raw = httpGet(asset.url) { stream -> stream.readBytes() }
        return json.decodeFromString<RemoteVersionInfo>(raw.decodeToString()).let {
            it.copy(tag = if (it.tag.isBlank()) release.tag_name else it.tag)
        }
    }

    private fun <T> httpGet(url: String, read: (java.io.InputStream) -> T): T {
        val connection = open(url)
        try {
            return connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }

    private fun httpGetBytes(url: String): ByteArray = httpGet(url) { it.readBytes() }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = true
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Accept", "application/octet-stream")
        val status = connection.responseCode
        check(status in 200..299) { "HTTP $status for $url" }
        return connection
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
