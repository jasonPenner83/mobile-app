package io.music_assistant.client.carscreen

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Updates this install from the fork's [RELEASE_URL] release. The APK goes in through Shizuku with
 * `pm install -r -i com.android.vending`, so the app keeps its sign-in and the Play Store installer
 * record that Android Auto needs to list it.
 */
internal object FullScreenUpdater {
    private const val RELEASE_URL =
        "https://github.com/jasonPenner83/mobile-app/releases/download/ma-fullscreen-latest"
    private const val APK_NAME = "Music-Assistant-Full-Screen.apk"
    private const val PLAY_STORE = "com.android.vending"
    private const val SHIZUKU_REQUEST = 4713
    private const val MIN_APK_BYTES = 1_000_000L

    enum class ShizukuState { NOT_RUNNING, NEEDS_PERMISSION, READY }

    /** The published build number if it is newer than this install, else null. */
    suspend fun newerBuild(context: Context): Long? = withContext(Dispatchers.IO) {
        val published = open("$RELEASE_URL/version.txt") { connection ->
            connection.inputStream.bufferedReader().use { it.readText() }.trim().toLong()
        }
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
        published.takeIf { it > installed }
    }

    fun shizukuState(): ShizukuState = runCatching {
        when {
            !Shizuku.pingBinder() || Shizuku.isPreV11() -> ShizukuState.NOT_RUNNING
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShizukuState.READY
            else -> ShizukuState.NEEDS_PERMISSION
        }
    }.getOrDefault(ShizukuState.NOT_RUNNING)

    /** The permission prompt opens on the phone. */
    fun requestShizuku(onResult: (granted: Boolean) -> Unit) {
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode != SHIZUKU_REQUEST) return
                Shizuku.removeRequestPermissionResultListener(this)
                onResult(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        runCatching {
            Shizuku.addRequestPermissionResultListener(listener)
            Shizuku.requestPermission(SHIZUKU_REQUEST)
        }.onFailure {
            Shizuku.removeRequestPermissionResultListener(listener)
            onResult(false)
        }
    }

    /** Android closes the app when the update lands, so a normal return is rarely seen. */
    suspend fun install(context: Context, onProgress: (percent: Int) -> Unit) =
        withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "fullscreen-update.apk")
            try {
                open("$RELEASE_URL/$APK_NAME") { download(it, file, onProgress) }
                check(file.length() > MIN_APK_BYTES) { "the download is incomplete" }
                installWithShizuku(file)
            } finally {
                file.delete()
            }
        }

    private fun download(connection: HttpURLConnection, file: File, onProgress: (Int) -> Unit) {
        val total = connection.contentLengthLong
        connection.inputStream.use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(256 * 1024)
                var done = 0L
                var reported = -1
                generateSequence { input.read(buffer).takeIf { it >= 0 } }.forEach { read ->
                    output.write(buffer, 0, read)
                    done += read
                    val percent = if (total > 0) (done * 100 / total).toInt() else 0
                    if (percent != reported) {
                        reported = percent
                        onProgress(percent)
                    }
                }
                check(total <= 0 || done == total) { "the download was cut off" }
            }
        }
    }

    private fun installWithShizuku(file: File) {
        val command = "pm install -r -i $PLAY_STORE -S ${file.length()} 2>&1"
        val process = shizukuProcess(arrayOf("sh", "-c", command))
        file.inputStream().use { input -> process.outputStream.use { input.copyTo(it) } }
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        process.waitFor()
        check("Success" in output) { output.ifEmpty { "the install failed" } }
    }

    /** Shizuku API 13 hides newProcess, but it still works. proguard-rules.pro keeps it. */
    private fun shizukuProcess(command: Array<String>): Process {
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        method.isAccessible = true
        return method.invoke(null, command, null, null) as Process
    }

    private fun <T> open(url: String, use: (HttpURLConnection) -> T): T {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                "GitHub answered ${connection.responseCode}"
            }
            use(connection)
        } finally {
            connection.disconnect()
        }
    }
}
