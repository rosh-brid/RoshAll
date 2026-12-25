package rosh.code.core

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile
import org.json.JSONArray
import org.json.JSONObject

data class PluginData(
    val name: String,
    val icon: Bitmap? = null,
    val keywords: List<String> = emptyList(),
    val keywordColor: Int = 0xFFFF99FF.toInt(),
    val types: List<String> = emptyList(),
    val typeColor: Int = 0xFF00AAFF.toInt(),
    val operators: List<String> = emptyList(),
    val operatorColor: Int = 0xFF00FF99.toInt(),
    val stringStart: String? = "\"",
    val stringEnd: String? = "\"",
    val stringColor: Int = 0xFF005500.toInt(),
    val commentLine: String? = null,
    val commentColor: Int = 0xFF858585.toInt(),
    val autocomplete: List<String> = emptyList()
)

class PluginView(private val kelas: Activity) {

    private var pluginDir: File? = null

    fun setPluginDir(terima: File) {
        pluginDir = terima.apply { if (!exists()) mkdirs() }
    }

    fun getList(): List<String> {
        val dir = pluginDir ?: return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.extension.equals("zip", ignoreCase = true) }
            ?.map { it.nameWithoutExtension }
            ?.sortedBy { it.lowercase() }
            ?: emptyList()
    }

    fun ada(nama: String): Boolean = fileZip(nama)?.exists() == true

    fun tambah(uri: Uri, namaOverride: String? = null): Boolean {
        val dir = pluginDir ?: return false
        val namaBersih = (namaOverride ?: ambilNamaDariUri(uri))
            .substringAfterLast('/')
            .removeSuffix(".zip")
            .trim()
            .ifEmpty { return false }

        val tujuan = File(dir, "$namaBersih.zip")
        return runCatching {
            kelas.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tujuan).use { output -> input.copyTo(output) }
            } != null
        }.getOrDefault(false)
    }

    fun hapus(nama: String): Boolean {
        val file = fileZip(nama) ?: return false
        return file.exists() && file.delete()
    }

    fun muat(nama: String): PluginData {
        val file = fileZip(nama)
        if (file == null || !file.exists()) return PluginData(name = nama)

        return runCatching {
            ZipFile(file).use { zip ->
                val icon = bacaBitmap(zip, "icon.png")
                val keywords = bacaArray(zip, "keyword/source.json")
                val keywordColor = bacaWarna(zip, "keyword/color.json", 0xFFFF99FF.toInt())

                val types = bacaArray(zip, "type/source.json")
                val typeColor = bacaWarna(zip, "type/color.json", 0xFF00AAFF.toInt())

                val operators = bacaArray(zip, "operator/source.json")
                val operatorColor = bacaWarna(zip, "operator/color.json", 0xFF00FF99.toInt())

                val commentLines = bacaArray(zip, "comment/source.json")
                val commentLine = commentLines.firstOrNull()
                val commentColor = bacaWarna(zip, "comment/color.json", 0xFF858585.toInt())

                val autocomplete = bacaArray(zip, "autocomplete/source.json")
                    .ifEmpty { (keywords + types).distinct().sorted() }

                PluginData(
                    name = nama,
                    icon = icon,
                    keywords = keywords,
                    keywordColor = keywordColor,
                    types = types,
                    typeColor = typeColor,
                    operators = operators,
                    operatorColor = operatorColor,
                    commentLine = commentLine,
                    commentColor = commentColor,
                    autocomplete = autocomplete
                )
            }
        }.getOrDefault(PluginData(name = nama))
    }

    private fun fileZip(nama: String): File? {
        val dir = pluginDir ?: return null
        val bersih = nama.removeSuffix(".zip")
        return File(dir, "$bersih.zip")
    }

    private fun ambilNamaDariUri(uri: Uri): String {
        val raw = uri.lastPathSegment ?: "plugin"
        return Uri.decode(raw).substringAfterLast(':').substringAfterLast('/')
    }

    private fun bacaArray(zip: ZipFile, path: String): List<String> {
        val entry = zip.getEntry(path) ?: return emptyList()
        val teks = zip.getInputStream(entry).bufferedReader().use { it.readText() }.trim()
        if (teks.isEmpty()) return emptyList()

        return runCatching {
            val arr = JSONArray(teks)
            List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun bacaWarna(zip: ZipFile, path: String, fallback: Int): Int {
        val entry = zip.getEntry(path) ?: return fallback
        val teks = zip.getInputStream(entry).bufferedReader().use { it.readText() }.trim()
        if (teks.isEmpty()) return fallback

        return runCatching {
            val hex = if (teks.startsWith("{")) {
                JSONObject(teks).optString("color", "")
            } else {
                teks.trim('"')
            }
            Color.parseColor(hex)
        }.getOrDefault(fallback)
    }

    private fun bacaBitmap(zip: ZipFile, path: String): Bitmap? {
        val entry = zip.getEntry(path) ?: return null
        return zip.getInputStream(entry).use { BitmapFactory.decodeStream(it) }
    }
}
