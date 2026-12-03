package com.yc.navigator.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String? = null
)

class UpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchLatest(): UpdateInfo = withContext(Dispatchers.IO) {
        val url = "$VERSION_URL?t=${System.currentTimeMillis()}"
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TimeUnit.SECONDS.toMillis(20).toInt()
            readTimeout = TimeUnit.SECONDS.toMillis(20).toInt()
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "YC-Navigator-Updater")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Pragma", "no-cache")
        }
        try {
            if (connection.responseCode !in 200..299) {
                error("Update check failed: HTTP ${connection.responseCode}")
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val info = json.decodeFromString<UpdateInfo>(body)
            require(info.versionCode > 0) { "Invalid version code" }
            require(info.versionName.isNotBlank()) { "Invalid version name" }
            require(isTrustedDownloadUrl(info.apkUrl)) { "APK URL must point to a GitHub Release" }
            info.sha256?.let {
                require(it.matches(Regex("(?i)[a-f0-9]{64}"))) { "Invalid SHA-256 checksum" }
            }
            info
        } finally {
            connection.disconnect()
        }
    }

    suspend fun download(info: UpdateInfo): File = withContext(Dispatchers.IO) {
        require(isTrustedDownloadUrl(info.apkUrl)) { "Untrusted APK download host" }

        val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }

        val safeVersion = info.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(dir, "YC-navigator-$safeVersion.apk")
        val connection = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = TimeUnit.SECONDS.toMillis(20).toInt()
            readTimeout = TimeUnit.SECONDS.toMillis(90).toInt()
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "YC-Navigator-Updater")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            if (connection.responseCode !in 200..299) {
                error("Download failed: HTTP ${connection.responseCode}")
            }
            require(connection.url.host.lowercase(Locale.ROOT) in RELEASE_HOSTS) {
                "APK download redirected to an untrusted host"
            }
            connection.inputStream.use { input ->
                file.outputStream().use { output -> input.copyTo(output) }
            }
        } finally {
            connection.disconnect()
        }

        require(file.length() in MIN_APK_SIZE..MAX_APK_SIZE) { "Downloaded APK has an invalid size" }
        info.sha256?.let { expected ->
            val actual = sha256(file)
            require(actual.equals(expected, ignoreCase = true)) { "APK SHA-256 checksum mismatch" }
        }
        verifyApk(file, info)
        file
    }

    private fun verifyApk(file: File, expected: UpdateInfo) {
        @Suppress("DEPRECATION")
        val archiveInfo = appContext.packageManager.getPackageArchiveInfo(
            file.absolutePath,
            PackageManager.GET_SIGNING_CERTIFICATES
        ) ?: error("Downloaded file is not a valid Android APK")

        require(archiveInfo.packageName == appContext.packageName) {
            "Downloaded APK belongs to a different application"
        }
        require(archiveInfo.longVersionCode == expected.versionCode.toLong()) {
            "APK version code does not match update metadata"
        }
        require(archiveInfo.versionName == expected.versionName) {
            "APK version name does not match update metadata"
        }

        @Suppress("DEPRECATION")
        val installedInfo = appContext.packageManager.getPackageInfo(
            appContext.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES
        )
        val installedSigning = installedInfo.signingInfo
            ?: error("Cannot read the installed application's signing certificate")
        val downloadedSigning = archiveInfo.signingInfo
            ?: error("Downloaded APK has no verifiable signing certificate")

        val downloadedSigners = downloadedSigning.apkContentsSigners
            .map { sha256(it.toByteArray()) }
            .toSet()
        require(downloadedSigners.isNotEmpty()) { "Downloaded APK is not signed" }

        val trustedSigners = if (installedSigning.hasMultipleSigners()) {
            installedSigning.apkContentsSigners
                .map { sha256(it.toByteArray()) }
                .toSet()
        } else {
            installedSigning.signingCertificateHistory
                .map { sha256(it.toByteArray()) }
                .toSet()
        }
        require(downloadedSigning.hasMultipleSigners() == installedSigning.hasMultipleSigners()) {
            "APK signing configuration does not match the installed application"
        }
        if (installedSigning.hasMultipleSigners()) {
            require(downloadedSigners == trustedSigners) {
                "APK signer set does not match the installed application"
            }
        } else {
            require(downloadedSigners.size == 1 && downloadedSigners.single() in trustedSigners) {
                "APK signing certificate does not match the installed application"
            }
        }
    }

    private fun sha256(file: File): String =
        file.inputStream().use { input ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            digest.digest().toHex()
        }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    private fun ByteArray.toHex(): String =
        joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    private fun isTrustedDownloadUrl(value: String): Boolean = runCatching {
        val url = URL(value)
        url.protocol == "https" && url.host.lowercase(Locale.ROOT) == "github.com" &&
            url.path.contains("/releases/download/")
    }.getOrDefault(false)

    fun canInstallPackages(): Boolean =
        appContext.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${appContext.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
    }

    fun install(file: File) {
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
    }

    companion object {
        private const val VERSION_URL =
            "https://raw.githubusercontent.com/souljourneyair/YC-Navigator/main/version.json"
        private const val MIN_APK_SIZE = 1024L * 1024L
        private const val MAX_APK_SIZE = 150L * 1024L * 1024L
        private val RELEASE_HOSTS = setOf(
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )
    }
}
