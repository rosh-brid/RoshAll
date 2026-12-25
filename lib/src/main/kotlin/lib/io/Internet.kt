package lib.io

import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.app.Dialog
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class Internet(private val kelas: Activity) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var pesan: String = ""
    private var persen: Int = 0

    private var activeDialog: AlertDialog? = null
    private var downloadJob: Job? = null
    private var activeConnection: HttpURLConnection? = null
    @Volatile private var cancelRequested: Boolean = false

    fun pingTest(
        targetUrl: String = "https://clients3.google.com/generate_204",
        timeoutMs: Int = 5_000,
        onResult: (Boolean) -> Unit
    ) {
        scope.launch {
            val reachable = withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        connectTimeout = timeoutMs
                        readTimeout = timeoutMs
                        instanceFollowRedirects = true
                    }
                    conn.connect()
                    conn.responseCode in 200..399
                } catch (_: Exception) {
                    false
                } finally {
                    conn?.disconnect()
                }
            }
            if (!kelas.isFinishing && !kelas.isDestroyed) {
                onResult(reachable)
            }
        }
    }

    fun searchWeb(
        link: String,
        jalur: String = "/sdcard/roshWeb",
        onComplete: ((Result<File>) -> Unit)? = null
    ) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    val dir = File(jalur).apply { mkdirs() }
                    val fileName = suggestFileName(link, fallback = "page.html")
                    val outFile = File(dir, fileName)

                    conn = openConnection(link)
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        return@withContext Result.failure<File>(IOException("HTTP $code"))
                    }

                    conn.inputStream.use { input ->
                        FileOutputStream(outFile).use { output ->
                            copyStream(input, output, totalBytes = conn.contentLengthLong)
                        }
                    }
                    Result.success(outFile)
                } catch (e: Exception) {
                    Result.failure(e)
                } finally {
                    conn?.disconnect()
                }
            }
            if (!kelas.isFinishing && !kelas.isDestroyed) {
                onComplete?.invoke(result)
            }
        }
    }

    fun download(
        link: String,
        jalur: String = "/sdcard/Download",
        onComplete: ((Result<File>) -> Unit)? = null
    ) {
        downloadJob?.cancel()
        cancelRequested = false
        pesan = "Menyiapkan unduhan..."
        persen = 0
        showDialog()

        downloadJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                var outFile: File? = null
                try {
                    val dir = File(jalur).apply { mkdirs() }
                    val fileName = suggestFileName(link, fallback = "download.bin")
                    outFile = File(dir, fileName)

                    conn = openConnection(link).also { activeConnection = it }
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        return@withContext Result.failure<File>(IOException("HTTP $code"))
                    }

                    val totalBytes = conn.contentLengthLong
                    updateProgress("Mengunduh $fileName...", 0)

                    conn.inputStream.use { input ->
                        FileOutputStream(outFile).use { output ->
                            copyStream(input, output, totalBytes) { downloaded, total ->
                                if (total > 0L) {
                                    val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                    updateProgress("Mengunduh $fileName...", pct)
                                } else {
                                    updateProgress("Mengunduh ${downloaded / 1024} KB...", 0)
                                }
                            }
                        }
                    }

                    if (cancelRequested) {
                        outFile.delete()
                        Result.failure(IOException("Download dibatalkan"))
                    } else {
                        updateProgress("Selesai: $fileName", 100)
                        Result.success(outFile)
                    }
                } catch (e: Exception) {
                    outFile?.delete()
                    Result.failure(e)
                } finally {
                    activeConnection = null
                    conn?.disconnect()
                }
            }

            if (!kelas.isFinishing && !kelas.isDestroyed) {
                dismissDialog()
                onComplete?.invoke(result)
            }
        }
    }

    fun release() {
        cancelDownload()
        dismissDialog()
        scope.cancel()
    }

    private fun cancelDownload() {
        cancelRequested = true
        downloadJob?.cancel()
        activeConnection?.disconnect()
        pesan = "Membatalkan..."
    }

    private suspend fun updateProgress(message: String, percent: Int) {
        withContext(Dispatchers.Main.immediate) {
            pesan = message
            persen = percent
            showDialog()
        }
    }

    private fun showDialog() {
        if (kelas.isFinishing || kelas.isDestroyed) return
        dismissDialog()

        // Assumes lib.app.Dialog exposes/returns an AlertDialog or compatible builder;
        // adjust if your wrapper's show() returns Unit instead of AlertDialog.
        val built = Dialog(kelas)
            .setTitle("Download")
            .setMessage("$pesan\n$persen%")
            .setPositiveButton("Hide") {
                dismissDialog()
                null
            }
            .setNegativeButton("Cancel Download") {
                cancelDownload()
                dismissDialog()
                null
            }
            .show()

        if (built is AlertDialog) {
            activeDialog = built
        }
    }

    private fun dismissDialog() {
        activeDialog?.dismiss()
        activeDialog = null
    }

    private fun openConnection(link: String): HttpURLConnection {
        return (URL(link).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
        }
    }

    private fun copyStream(
        input: InputStream,
        output: FileOutputStream,
        totalBytes: Long,
        onProgress: (suspend (downloaded: Long, total: Long) -> Unit)? = null
    ) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var downloaded = 0L
        var lastReportedPct = -1

        while (!cancelRequested) {
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            downloaded += read

            if (onProgress != null && totalBytes > 0L) {
                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                if (pct != lastReportedPct) {
                    lastReportedPct = pct
                    scope.launch { onProgress(downloaded, totalBytes) }
                }
            }
        }
        output.flush()
    }

    private fun suggestFileName(link: String, fallback: String): String {
        val lastSegment = Uri.parse(link).lastPathSegment?.substringAfterLast('/')
        return lastSegment?.takeIf { it.isNotBlank() } ?: fallback
    }

    private fun start(): String = ""
}
