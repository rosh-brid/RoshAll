package lib.io

import android.app.Activity
import android.net.Uri

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import lib.app.Dialog
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

class Internet(private val kelas: Activity) {

    private class Tugas {
        val batal = AtomicBoolean(false)
        @Volatile var koneksi: HttpURLConnection? = null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tugasAktif: Tugas? = null
    private var dialogAktif: Dialog? = null

    fun pingTest(
        targetUrl: String = "https://clients3.google.com/generate_204",
        timeoutMs: Int = 5_000,
        onResult: (Boolean) -> Unit
    ) {
        scope.launch {
            val tersambung = withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        connectTimeout = timeoutMs
                        readTimeout = timeoutMs
                    }
                    conn.responseCode in 200..399
                } catch (_: Exception) {
                    false
                } finally {
                    conn?.disconnect()
                }
            }
            if (hidup()) onResult(tersambung)
        }
    }

    fun searchWeb(
        link: String,
        jalur: String = "/sdcard/roshWeb",
        onComplete: ((Result<File>) -> Unit)? = null
    ) {
        scope.launch {
            val hasil = withContext(Dispatchers.IO) {
                simpan(link, jalur, "page.html", Tugas())
            }
            if (hidup()) onComplete?.invoke(hasil)
        }
    }

    fun download(
        link: String,
        jalur: String = "/sdcard/Download",
        onComplete: ((Result<File>) -> Unit)? = null
    ) {
        cancelDownload()
        dismissDialog()

        val tugas = Tugas()
        tugasAktif = tugas
        val dialog = start("Menyiapkan unduhan...")

        scope.launch {
            val hasil = withContext(Dispatchers.IO) {
                simpan(link, jalur, "download.bin", tugas) { teks ->
                    scope.launch { dialog.setMessage(teks) }
                }
            }
            // Unduhan lama tidak boleh menutup dialog unduhan baru
            if (tugasAktif === tugas) {
                tugasAktif = null
                dismissDialog()
            }
            if (hidup()) onComplete?.invoke(hasil)
        }
    }

    fun cancelDownload() {
        val tugas = tugasAktif ?: return
        tugas.batal.set(true)
        tugas.koneksi?.disconnect()
    }

    fun release() {
        cancelDownload()
        dismissDialog()
        scope.cancel()
    }

    private fun start(teks: String): Dialog {
        val dialog = Dialog(kelas)
            .setTitle("Download")
            .setMessage(teks)
            .setPositiveButton("Hide")
            .setNegativeButton("Cancel") { cancelDownload() }
        if (hidup()) dialog.show()
        dialogAktif = dialog
        return dialog
    }

    private fun dismissDialog() {
        dialogAktif?.dismiss()
        dialogAktif = null
    }

    private fun hidup() = !kelas.isFinishing && !kelas.isDestroyed

    // Dijalankan di Dispatchers.IO
    private fun simpan(
        link: String,
        jalur: String,
        namaCadangan: String,
        tugas: Tugas,
        onProgress: ((String) -> Unit)? = null
    ): Result<File> {
        var sementara: File? = null
        return try {
            val folder = File(jalur)
            if (!folder.isDirectory && !folder.mkdirs()) {
                throw IOException("Tidak bisa membuat folder $jalur")
            }
            val nama = Uri.parse(link).lastPathSegment
                ?.substringAfterLast('/')
                ?.takeUnless { it.isBlank() || it == "." || it == ".." }
                ?: namaCadangan
            val tujuan = File(folder, nama)
            val part = File.createTempFile("unduh", ".part", folder)
            sementara = part

            val conn = (URL(link).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
            }
            tugas.koneksi = conn
            if (conn.responseCode !in 200..299) {
                throw IOException("HTTP ${conn.responseCode}")
            }

            val total = conn.contentLengthLong
            var terunduh = 0L
            var terakhir = -1L
            conn.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (!tugas.batal.get()) {
                        val n = input.read(buffer)
                        if (n == -1) break
                        output.write(buffer, 0, n)
                        terunduh += n

                        // Per 1%, atau per 100 KB jika ukuran tidak diketahui
                        val langkah = if (total > 0) terunduh * 100 / total else terunduh / 102_400
                        if (langkah != terakhir) {
                            terakhir = langkah
                            val info = if (total > 0) "$langkah%" else "${terunduh / 1024} KB"
                            onProgress?.invoke("Mengunduh $nama...\n$info")
                        }
                    }
                }
            }

            if (tugas.batal.get()) throw IOException("Download dibatalkan")
            if (total > 0 && terunduh < total) throw IOException("Unduhan tidak lengkap")
            if (!part.renameTo(tujuan)) throw IOException("Gagal menyimpan $nama")
            Result.success(tujuan)
        } catch (e: Exception) {
            sementara?.delete()
            Result.failure(if (tugas.batal.get()) IOException("Download dibatalkan") else e)
        } finally {
            tugas.koneksi?.disconnect()
            tugas.koneksi = null
        }
    }
}
