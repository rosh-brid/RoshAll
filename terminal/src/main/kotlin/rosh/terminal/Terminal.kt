package rosh.terminal

import lib.app.RoshActivity
import lib.action.Click
import lib.widget.TerminalView
import lib.app.Dialog

import android.os.*
import android.widget.*

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

import androidx.drawerlayout.widget.DrawerLayout
import androidx.core.view.*

class Terminal : RoshActivity() {

    private lateinit var pusat: DrawerLayout
    private lateinit var terminal: TerminalView

    private val internet by lazy { lib.io.Internet(this) }

    private val prootFile by lazy { File(applicationInfo.nativeLibraryDir, "libproot.so") }
    private val rootDir by lazy { File(filesDir, "ubuntu") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setView(R.layout.terminal)

        pasangId()
        awal()
        tombol()
    }

    private fun pasangId() {
        pusat = findViewById(R.id.pusat)
        terminal = findViewById(R.id.terminal)
    }

    private fun awal() {
        cekBoot()
    }

    private fun keluar() {
        Dialog(this)
            .setTitle("Exit Terminal")
            .setMessage("Back Home, close all session?")
            .setPositiveButton("Sure") { finish() }
            .setNegativeButton("Cancel") { }
            .setMoreButton("Exit, don't close") { moveTaskToBack(true) }
            .show()
    }

    private fun PasangRoot() {
        Thread {
            val link = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz"
            val tujuan = File(filesDir, "ubuntu.tar.gz")

            if (tujuan.exists() && tujuan.length() > 0L) {
                runOnUiThread {
                    terminal.append("Ubuntu archive found, skipping download.\n")
                }
                ekstrakUbuntu(tujuan)
                return@Thread
            }

            try {
                runOnUiThread {
                    terminal.append("Connecting to Ubuntu server...\n")
                }

                val koneksi = URL(link).openConnection() as HttpURLConnection
                koneksi.requestMethod = "GET"
                koneksi.connectTimeout = 15000
                koneksi.readTimeout = 30000
                koneksi.connect()

                if (koneksi.responseCode != HttpURLConnection.HTTP_OK) {
                    throw Exception("HTTP ${koneksi.responseCode}")
                }

                val total = koneksi.contentLengthLong
                var terima = 0L
                var persenTerakhir = -1

                koneksi.inputStream.use { input ->
                    tujuan.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var baca: Int

                        while (input.read(buffer).also { baca = it } != -1) {
                            output.write(buffer, 0, baca)
                            terima += baca

                            if (total > 0) {
                                val persen = (terima * 100 / total).toInt()
                                if (persen != persenTerakhir) {
                                    persenTerakhir = persen
                                    runOnUiThread {
                                        terminal.append("Download: $persen%\n")
                                    }
                                }
                            }
                        }
                    }
                }

                koneksi.disconnect()

                runOnUiThread {
                    terminal.append("Ubuntu Base downloaded successfully!\n")
                }

                ekstrakUbuntu(tujuan)
            } catch (e: Exception) {
                tujuan.delete()
                runOnUiThread {
                    terminal.append("Download failed: ${e.message}\n")
                }
            }
        }.start()
    }

    private fun ekstrakUbuntu(arsip: File) {
        try {
            if (!rootDir.exists()) rootDir.mkdirs()

            runOnUiThread {
                terminal.append("Extracting Ubuntu Base (Java)...\n")
            }

            val rootCanonical = rootDir.canonicalPath
            var paxPrefix: String? = null

            GZIPInputStream(BufferedInputStream(FileInputStream(arsip), 65536)).use { gz ->
                val header = ByteArray(512)
                val buffer = ByteArray(65536)

                while (true) {
                    bacaPenuh(gz, header, 0, 512)
                    if (isBlokKosong(header)) break

                    val rawName = bacaStringTar(header, 0, 100)
                    val prefix = bacaStringTar(header, 345, 155)
                    val typeFlag = header[156].toInt().toChar()
                    val size = bacaOctalTar(header, 124, 12)
                    val linkName = bacaStringTar(header, 157, 100)

                    val fullName = when {
                        paxPrefix != null -> paxPrefix
                        prefix.isNotEmpty() -> "$prefix/$rawName"
                        else -> rawName
                    }.removePrefix("./")

                    if (typeFlag == 'x' || typeFlag == 'g') {
                        val paxBytes = bacaBytes(gz, size)
                        val paxText = String(paxBytes, StandardCharsets.UTF_8)
                        paxPrefix = ekstrakPaxPath(paxText) ?: paxPrefix
                        lewatkanPaddingTar(gz, size)
                        continue
                    }

                    paxPrefix = null

                    if (fullName.isNotEmpty()) {
                        val target = File(rootDir, fullName)
                        val targetCanonical = target.canonicalPath

                        // Cegah path traversal keluar dari rootDir
                        if (targetCanonical != rootCanonical && !targetCanonical.startsWith("$rootCanonical${File.separator}")) {
                            throw SecurityException("Invalid tar entry path: $fullName")
                        }

                        when (typeFlag) {
                            '5' -> { // Directory
                                target.mkdirs()
                            }
                            '0', '\u0000' -> { // Regular file
                                target.parentFile?.mkdirs()
                                target.outputStream().use { out ->
                                    salinBytes(gz, out, size, buffer)
                                }
                            }
                            '2' -> { // Symlink (Java IO tidak selalu bisa buat symlink di semua device Android)
                                target.parentFile?.mkdirs()
                                try {
                                    java.nio.file.Files.deleteIfExists(target.toPath())
                                    java.nio.file.Files.createSymbolicLink(
                                        target.toPath(),
                                        java.nio.file.Paths.get(linkName)
                                    )
                                } catch (_: Exception) {
                                    // Fallback diam-diam bila filesystem/Android memblokir symlink
                                }
                            }
                            else -> {
                                lewatiBytes(gz, size, buffer)
                            }
                        }
                    } else {
                        lewatiBytes(gz, size, buffer)
                    }

                    lewatkanPaddingTar(gz, size)
                }
            }

            val terhapus = !arsip.exists() || arsip.delete()
            runOnUiThread {
                terminal.append("Ubuntu Base extracted successfully!\n")
                if (terhapus) {
                    terminal.append("Archive removed to save storage.\n")
                } else {
                    terminal.append("Warning: failed to remove ${arsip.name}.\n")
                }
            }
        } catch (e: Exception) {
            runOnUiThread {
                terminal.append("Extraction error: ${e.message}\n")
            }
        }
    }

    private fun bacaPenuh(input: InputStream, dest: ByteArray, offset: Int, length: Int) {
        var totalBaca = 0
        while (totalBaca < length) {
            val n = input.read(dest, offset + totalBaca, length - totalBaca)
            if (n == -1) {
                if (totalBaca == 0) {
                    dest.fill(0)
                    return
                }
                throw java.io.EOFException("Unexpected end of tar archive")
            }
            totalBaca += n
        }
    }

    private fun salinBytes(input: InputStream, out: java.io.OutputStream, size: Long, buffer: ByteArray) {
        var sisa = size
        while (sisa > 0) {
            val mauBaca = minOf(sisa, buffer.size.toLong()).toInt()
            val n = input.read(buffer, 0, mauBaca)
            if (n == -1) throw java.io.EOFException("Unexpected EOF while reading file entry")
            out.write(buffer, 0, n)
            sisa -= n
        }
    }

    private fun lewatiBytes(input: InputStream, size: Long, buffer: ByteArray) {
        var sisa = size
        while (sisa > 0) {
            val mauBaca = minOf(sisa, buffer.size.toLong()).toInt()
            val n = input.read(buffer, 0, mauBaca)
            if (n == -1) throw java.io.EOFException("Unexpected EOF while skipping entry")
            sisa -= n
        }
    }

    private fun bacaBytes(input: InputStream, size: Long): ByteArray {
        val len = size.coerceAtMost(1024 * 1024L).toInt()
        val out = java.io.ByteArrayOutputStream(len)
        salinBytes(input, out, size, ByteArray(8192))
        return out.toByteArray()
    }

    private fun lewatkanPaddingTar(input: InputStream, size: Long) {
        val mod = (size % 512L).toInt()
        if (mod != 0) {
            val pad = 512 - mod
            lewatiBytes(input, pad.toLong(), ByteArray(512))
        }
    }

    private fun isBlokKosong(block: ByteArray): Boolean = block.all { it == 0.toByte() }

    private fun bacaStringTar(block: ByteArray, offset: Int, length: Int): String {
        var end = offset + length
        for (i in offset until offset + length) {
            if (block[i] == 0.toByte()) {
                end = i
                break
            }
        }
        return String(block, offset, end - offset, StandardCharsets.UTF_8).trim()
    }

    private fun bacaOctalTar(block: ByteArray, offset: Int, length: Int): Long {
        var result = 0L
        var started = false
        for (i in offset until offset + length) {
            val b = block[i].toInt() and 0xFF
            if (b == 0 || b == ' '.code) {
                if (started) break
                continue
            }
            if (b < '0'.code || b > '7'.code) break
            started = true
            result = (result shl 3) + (b - '0'.code)
        }
        return result
    }

    private fun ekstrakPaxPath(paxText: String): String? {
        for (line in paxText.lineSequence()) {
            val idx = line.indexOf(" path=")
            if (idx != -1) {
                return line.substring(idx + 6).trim()
            }
        }
        return null
    }

    private fun cekBoot() {
        if (!prootFile.exists()) {
            terminal.append("libproot.so tidak ditemukan di ${applicationInfo.nativeLibraryDir}\n")
            terminal.append("Terminal will close\n")

            Handler(Looper.getMainLooper()).postDelayed({
                if (!isFinishing && !isDestroyed) {
                    finish()
                }
            }, 1000L)
            return
        } else {
            if (!rootDir.exists()) { PasangRoot() }
        }
    }

    private fun tombol() {
        backPressedSystem {
            if (pusat.isDrawerOpen(GravityCompat.START)) {
                pusat.closeDrawer(GravityCompat.START)
            } else {
                keluar()
            }
        }

        Click(findViewById<ImageView>(R.id.nav)).one {
            pusat.openDrawer(GravityCompat.START)
        }

        Click(findViewById<ImageView>(R.id.tutup)).one {
            pusat.closeDrawer(GravityCompat.START)
        }

        Click(findViewById<ImageView>(R.id.keluar)).one {
            keluar()
        }

        terminal.onRunTerminalListener { cmd ->
            when (cmd.trim()) {
                "" -> Unit
                "clear" -> terminal.clearAll()
                "exit" -> keluar()
                "getProotDir" -> terminal.append("${applicationInfo.nativeLibraryDir}\n")
                else -> jalankan(cmd)
            }
        }
    }

    private fun jalankan(terima: String) {
        
    }
}
