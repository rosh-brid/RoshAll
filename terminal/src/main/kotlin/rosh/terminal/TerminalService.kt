package rosh.terminal

import android.app.Service
import android.content.Intent
import android.os.IBinder
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

data class Session(
    val sesiSekarang: Int,
    val totalSesi: Int
)

class TerminalService : Service() {

    private lateinit var proot: File
    private lateinit var root: File

    private var proses: Process? = null
    private var write: BufferedWriter? = null
    private var read: BufferedReader? = null

    override fun onCreate() {
        super.onCreate()

        proot = File(applicationInfo.nativeLibraryDir, "libproot.so")
        root = File(filesDir, "device")

        val linker64 = File("/system/bin/linker64")
        val linker = if (linker64.exists()) linker64.absolutePath else "/system/bin/linker"

        mulaiProot(linker)
    }

    private fun mulaiProot(linker: String) {
        if (!proot.exists()) return
        if (!root.exists()) root.mkdirs()

        val tmpDir = File(cacheDir, "proot_tmp").apply { mkdirs() }

        val pb = ProcessBuilder(
            linker,
            proot.absolutePath,
            "--kill-on-exit",
            "-r", root.absolutePath,
            "-0",
            "-w", "/",
            "/bin/sh"
        )

        pb.environment().apply {
            put("PROOT_TMP_DIR", tmpDir.absolutePath)
            put("HOME", "/home")
            put("ANDROID_HOME", "/home/android-sdk")
            put("PATH", "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin")
            put("TERM", "xterm-256color")
        }

        pb.redirectErrorStream(true)

        val p = pb.start()
        proses = p
        write = BufferedWriter(OutputStreamWriter(p.outputStream))
        read = BufferedReader(InputStreamReader(p.inputStream))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        try {
            write?.close()
            read?.close()
        } catch (_: Exception) {
        }
        proses?.destroy()
        super.onDestroy()
    }
}
