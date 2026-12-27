package rosh.code

import android.content.*
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.net.*
import android.os.*
import android.provider.DocumentsContract
import android.view.*
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.GravityCompat
import androidx.documentfile.provider.DocumentFile
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.io.File
import lib.action.Click
import lib.app.*
import lib.widget.*
import rosh.code.core.PluginView

class Code : RoshActivity() {

    private lateinit var pusat: DrawerLayout
    private lateinit var tempatAlat: LinearLayout
    private lateinit var editor: CodeEditor
    private lateinit var pluginBtn: ImageView
    private lateinit var folderBtn: ImageView
    private lateinit var simpanBtn: View
    private lateinit var tandaSimpan: TextView
    private lateinit var judulFile: TextView
    private lateinit var gridFileTerpilih: GridLayout

    private lateinit var pluginDir: File
    private lateinit var localProject: File

    private val pluginManager by lazy {
        PluginView(this).apply { setPluginDir(pluginDir) }
    }

    private var folderViewAktif: FolderView? = null
    private var proyekAktif: Uri? = null
    private var aksiIntent: ((Uri) -> Unit)? = null
    private var drawerSekarang = 1
    private var activeFileUri: Uri? = null
    private var belumDisimpan = false
    private var popupTabAktif: PopupWindow? = null
    private var dialogProyekAktif: BottomSheetDialog? = null
    private var dialogAksiAktif: BottomSheetDialog? = null

    private val Kode = mutableListOf<Uri>()

    private val pilihFolder =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            val cb = aksiIntent
            aksiIntent = null
            uri?.let {
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }
                proyekAktif = it
                cb?.invoke(it)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setView(R.layout.code)

        PasangId()
        Awal()
        Tombol()
    }

    override fun onDestroy() {
        popupTabAktif?.dismiss()
        popupTabAktif = null
        dialogProyekAktif?.dismiss()
        dialogProyekAktif = null
        dialogAksiAktif?.dismiss()
        dialogAksiAktif = null
        super.onDestroy()
    }

    private fun PasangId() {
        pusat = findViewById(R.id.pusat)
        tempatAlat = findViewById(R.id.tempat_alat)
        editor = findViewById(R.id.editor)
        pluginBtn = findViewById(R.id.plugin)
        folderBtn = findViewById(R.id.folder)
        simpanBtn = findViewById(R.id.simpan)
        tandaSimpan = findViewById(R.id.tanda_simpan)
        judulFile = findViewById(R.id.judul_file)
        gridFileTerpilih = findViewById(R.id.grid_file_terpilih)

        pluginDir = File(getExternalFilesDir(null), "plugin").apply {
            if (!exists()) mkdirs()
        }
        localProject = (getExternalFilesDir("roshCode") ?: File(filesDir, "roshCode")).apply {
            if (!exists()) mkdirs()
        }

        editor.onUbah = {
            belumDisimpan = true
            tandaSimpan.visibility = View.VISIBLE
        }
    }

    private fun Awal() {
        AturEditor()
        when (drawerSekarang) {
            2 -> MuatPlugin()
            else -> MuatFolder()
        }
        renderTabFile()
    }

    private fun Keluar() {
        val dialog = Dialog(this)
            .setTitle("Back Home")
            .setMessage(
                if (belumDisimpan) "You have unsaved changes. Exit editor?"
                else "You will exit editor"
            )

        if (belumDisimpan) {
            dialog
                .setPositiveButton("Dont Save,Exit") { finish() }
                .setMoreButton("Save,Exit") {
                    simpanFileAktif()
                    finish()
                }
        } else {
            dialog.setPositiveButton("sure") { finish() }
        }

        dialog
            .setNegativeButton("cancel")
            .show()
    }

    private fun AturEditor() {
        editor.setBackgroundEditor(lib.R.drawable.bg_gradient)
        editor.setTextColor(lib.R.color.text)
        editor.setNumberEditor(lib.R.color.text)
    }

    private fun Tombol() {
        onBackPressedDispatcher.addCallback(
            this, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (popupTabAktif?.isShowing == true) {
                        popupTabAktif?.dismiss()
                        return
                    }
                    if (pusat.isDrawerOpen(GravityCompat.START)) {
                        pusat.closeDrawer(GravityCompat.START)
                    } else {
                        Keluar()
                    }
                }
            }
        )

        Click(findViewById<ImageView>(R.id.nav)).one {
            pusat.openDrawer(GravityCompat.START)
        }

        Click(findViewById<ImageView>(R.id.keluar)).one {
            Keluar()
        }

        Click(findViewById<ImageView>(R.id.tutup)).one {
            pusat.closeDrawer(GravityCompat.START)
        }

        Click(folderBtn).one { MuatFolder() }
        Click(pluginBtn).one { MuatPlugin() }

        Click(folderBtn).long {
            if (proyekAktif != null) {
                proyekAktif = null
                activeFileUri = null
                folderViewAktif?.let { fv ->
                    fv.refresh()
                    bukaDialogProyek(fv)
                }
                renderTabFile()
            }
        }

        Click(simpanBtn).one {
            simpanFileAktif()
        }
    }

    private fun bukaDialogProyek(fv: FolderView) {
        if (dialogProyekAktif?.isShowing == true) return

        val dialog = BottomSheetDialog(this)
        dialogProyekAktif = dialog
        dialog.setOnDismissListener {
            if (dialogProyekAktif === dialog) dialogProyekAktif = null
        }
        dialog.setContentView(R.layout.item_drawer_bottom)

        dialog.findViewById<LinearLayout>(R.id.intent)?.let { i ->
            Click(i).one {
                aksiIntent = { uri ->
                    proyekAktif = uri
                    fv.setUri(uri)
                }
                pilihFolder.launch(null)
                dialog.dismiss()
            }
        }
        
        dialog.findViewById<LinearLayout>(R.id.rosh)?.let { i ->
            Click(i).one{
                val folder = File("/sdcard/roshCode")
                fv.setFile(folder)
                dialog.dismiss()
            }
        }

        dialog.findViewById<LinearLayout>(R.id.app)?.let { app ->
            Click(app).one {
                proyekAktif = Uri.fromFile(filesDir)
                fv.setFile(filesDir)
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun MuatFolder() {
        drawerSekarang = 1

        val fv = folderViewAktif ?: FolderView(this).also { baru ->
            baru.onClickNull {
                if (proyekAktif == null) {
                    bukaDialogProyek(baru)
                }
            }

            baru.onClickFile { uri ->
                terapkanPluginDariUri(uri)
                bukaFile(uri, terapkanPlugin = false)
                pusat.closeDrawer(GravityCompat.START)
            }

            baru.onLongClick { target ->
                val doc = cariDocument(target) ?: return@onLongClick
                AksiTerpilihLong(doc.isDirectory, doc)
            }

            folderViewAktif = baru
        }

        if (fv.parent !== tempatAlat) {
            tempatAlat.removeAllViews()
            tempatAlat.addView(
                fv,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
    }

    private fun terapkanPluginDariUri(uri: Uri) {
        val ext = namaFile(uri).substringAfterLast('.', "").lowercase()
        val namaPlugin = when (ext) {
            "kt", "kts" -> "kotlin"
            "py" -> "python"
            "cpp", "cc", "cxx", "h", "hpp" -> "cpp"
            else -> null
        }

        if (namaPlugin == null || !pluginManager.ada(namaPlugin)) {
            editor.setTypeKeyword(emptyList(), Color.parseColor("#FF99FF"))
            editor.setTypeOperator(emptyList(), Color.parseColor("#00FF99"))
            editor.setTypeInt(Color.parseColor("#00AAFF"))
            editor.setTypeString("\"", "\"", Color.parseColor("#005500"))
            editor.setAutoComplite(emptyList())
            return
        }

        val data = pluginManager.muat(namaPlugin)
        editor.setTypeKeyword(data.keywords + data.types, data.keywordColor)
        editor.setTypeOperator(data.operators, data.operatorColor)
        editor.setTypeInt(data.typeColor)
        editor.setTypeString(data.stringStart, data.stringEnd, data.stringColor)
        editor.setAutoComplite(data.autocomplete)
    }

    private fun bukaFile(uri: Uri, terapkanPlugin: Boolean = true) {
        if (terapkanPlugin) terapkanPluginDariUri(uri)

        activeFileUri = uri
        if (Kode.none { it == uri }) {
            Kode.add(uri)
        }
        val isi = runCatching {
            contentResolver.openInputStream(uri)
                ?.bufferedReader()
                ?.use { it.readText() }
        }.getOrNull()

        editor.setText(isi ?: "")
        judulFile.text = namaFile(uri)
        belumDisimpan = false
        tandaSimpan.visibility = View.GONE
        renderTabFile()
    }

    private fun renderTabFile() {
        popupTabAktif?.dismiss()
        gridFileTerpilih.removeAllViews()
        gridFileTerpilih.columnCount = Kode.size.coerceAtLeast(1)

        val density = resources.displayMetrics.density
        val padX = (12 * density).toInt()
        val margin = (4 * density).toInt()

        Kode.forEachIndexed { index, uri ->
            val aktif = uri == activeFileUri
            val tab = TextView(this).apply {
                text = namaFile(uri)
                textSize = 12f
                maxLines = 1
                gravity = Gravity.CENTER_VERTICAL
                setPadding(padX, 0, padX, 0)
                setBackgroundResource(lib.R.drawable.bg_card)
                alpha = if (aktif) 1f else 0.65f
                setTextColor(if (aktif) Color.WHITE else Color.LTGRAY)

                layoutParams = GridLayout.LayoutParams().apply {
                    rowSpec = GridLayout.spec(0)
                    columnSpec = GridLayout.spec(index)
                    height = ViewGroup.LayoutParams.MATCH_PARENT
                    setMargins(margin, margin, margin, margin)
                }

                setOnClickListener { bukaFile(uri) }
                setOnLongClickListener { anchor ->
                    tampilkanPopupTab(anchor, uri)
                    true
                }
            }
            gridFileTerpilih.addView(tab)
        }
    }

    private fun tampilkanPopupTab(anchor: View, uri: Uri) {
        popupTabAktif?.dismiss()

        val density = resources.displayMetrics.density
        val opsi = listOf("Tutup file", "Tutup semua")

        val listView = ListView(this).apply {
            divider = ColorDrawable(Color.parseColor("#33FFFFFF"))
            dividerHeight = (1 * density).toInt().coerceAtLeast(1)
            adapter = object : ArrayAdapter<String>(
                this@Code,
                android.R.layout.simple_list_item_1,
                opsi
            ) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val v = super.getView(position, convertView, parent) as TextView
                    v.setTextColor(Color.WHITE)
                    v.textSize = 13f
                    return v
                }
            }
        }

        val popupWidth = (176 * density).toInt()
        val popup = PopupWindow(
            listView,
            popupWidth,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            setBackgroundDrawable(ColorDrawable(Color.parseColor("#242631")))
            elevation = 8 * density
            isOutsideTouchable = true
            setOnDismissListener {
                if (popupTabAktif === this) popupTabAktif = null
            }
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            popup.dismiss()
            when (position) {
                0 -> tutupTab(uri)
                1 -> tutupSemuaTab()
            }
        }

        popupTabAktif = popup
        popup.showAsDropDown(anchor, 0, (4 * density).toInt())
    }

    private fun tutupTab(uri: Uri) {
        val idx = Kode.indexOf(uri)
        if (idx < 0) return
        Kode.removeAt(idx)

        if (uri == activeFileUri) {
            val berikut = Kode.getOrNull(idx.coerceAtMost(Kode.lastIndex))
            if (berikut != null) {
                bukaFile(berikut)
            } else {
                bersihkanEditorKosong()
            }
        } else {
            renderTabFile()
        }
    }

    private fun tutupSemuaTab() {
        Kode.clear()
        bersihkanEditorKosong()
    }

    private fun bersihkanEditorKosong() {
        activeFileUri = null
        editor.setText("")
        judulFile.text = getString(R.string.code_app)
        belumDisimpan = false
        tandaSimpan.visibility = View.GONE
        renderTabFile()
    }

    private fun namaFile(uri: Uri): String {
        if (uri.scheme == "file") {
            uri.path?.substringAfterLast('/')?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        DocumentFile.fromSingleUri(this, uri)?.name?.takeIf { it.isNotEmpty() }?.let { return it }
        val raw = uri.lastPathSegment ?: return getString(R.string.code_app)
        return Uri.decode(raw).substringAfterLast(':').substringAfterLast('/')
    }

    private fun cariDocument(uri: Uri): DocumentFile? {
        if (uri.scheme == "file") {
            return uri.path?.let { DocumentFile.fromFile(File(it)) }
        }
        val treeRoot = proyekAktif?.let { DocumentFile.fromTreeUri(this, it) }
        if (treeRoot != null && DocumentsContract.isTreeUri(uri)) {
            DocumentFile.fromTreeUri(this, uri)?.let { return it }
        }
        val targetName = uri.lastPathSegment?.substringAfterLast('/')
        if (treeRoot != null && targetName != null) {
            treeRoot.findFile(targetName)?.let { return it }
        }
        return DocumentFile.fromSingleUri(this, uri)
    }

    private fun targetFolderUntukBuatDir(doc: DocumentFile): DocumentFile? {
        val parent = if (doc.isDirectory) doc else doc.parentFile
        val candidate = parent ?: proyekAktif?.let { DocumentFile.fromTreeUri(this, it) }
        if (candidate == null || !candidate.isDirectory) return null
        if (candidate.uri.scheme != "file" && !DocumentsContract.isTreeUri(candidate.uri)) {
            return null
        }
        return candidate
    }

    private fun AksiTerpilihLong(isDir: Boolean, doc: DocumentFile) {
        if (dialogAksiAktif?.isShowing == true) return

        val dialog = BottomSheetDialog(this)
        dialogAksiAktif = dialog
        dialog.setOnDismissListener {
            if (dialogAksiAktif === dialog) dialogAksiAktif = null
        }

        val l = ListView(this)
        val listItem = if (isDir) {
            listOf("create new file", "create new Dir", "rename", "delete")
        } else {
            listOf("rename", "delete")
        }

        l.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, listItem)
        l.setOnItemClickListener { _, _, pos, _ ->
            dialog.dismiss()
            when (listItem[pos]) {
                "create new file" -> dialogInput("New File", "main.kt") { nama ->
                    val targetParent = if (doc.isDirectory) doc else doc.parentFile
                    val dibuat = runCatching {
                        targetParent?.createFile("text/plain", nama)
                    }.getOrNull()
                    if (dibuat == null) {
                        Toast.makeText(this, "Gagal membuat file", Toast.LENGTH_SHORT).show()
                    }
                    folderViewAktif?.refresh()
                }

                "create new Dir" -> dialogInput("New Folder", "src") { nama ->
                    val targetParent = targetFolderUntukBuatDir(doc)
                    val dibuat = runCatching {
                        targetParent?.createDirectory(nama)
                    }.getOrNull()
                    if (dibuat == null) {
                        Toast.makeText(this, "Folder tree tidak valid untuk buat direktori", Toast.LENGTH_SHORT).show()
                    }
                    folderViewAktif?.refresh()
                }

                "rename" -> dialogInput("Rename", doc.name ?: "") { nama ->
                    val lamaUri = doc.uri
                    val ok = runCatching { doc.renameTo(nama) }.getOrDefault(false)
                    if (ok) {
                        val baruUri = doc.uri
                        val idx = Kode.indexOf(lamaUri)
                        if (idx >= 0) Kode[idx] = baruUri
                        if (activeFileUri == lamaUri) {
                            activeFileUri = baruUri
                            judulFile.text = namaFile(baruUri)
                        }
                    } else {
                        Toast.makeText(this, "Gagal rename", Toast.LENGTH_SHORT).show()
                    }
                    folderViewAktif?.refresh()
                    renderTabFile()
                }

                "delete" -> {
                    val targetUri = doc.uri
                    val dihapus = runCatching { doc.delete() }.getOrDefault(false)
                    if (!dihapus) {
                        Toast.makeText(this, "Gagal menghapus item", Toast.LENGTH_SHORT).show()
                        return@setOnItemClickListener
                    }
                    Kode.removeAll { it == targetUri }
                    if (targetUri == activeFileUri) {
                        val berikut = Kode.lastOrNull()
                        if (berikut != null) {
                            bukaFile(berikut)
                        } else {
                            bersihkanEditorKosong()
                        }
                    } else {
                        renderTabFile()
                    }
                    folderViewAktif?.refresh()
                }
            }
        }

        dialog.setContentView(l)
        dialog.show()
    }

    private fun dialogInput(judul: String, awal: String, onOk: (String) -> Unit) {
        val input = EditText(this).apply { setText(awal) }
        android.app.AlertDialog.Builder(this)
            .setTitle(judul)
            .setView(input)
            .setPositiveButton("ok") { _, _ ->
                val nama = input.text.toString().trim()
                if (nama.isNotEmpty()) onOk(nama)
            }
            .setNegativeButton("cancel", null)
            .show()
    }

    private fun simpanFileAktif() {
        val uri = activeFileUri ?: return
        val ok = runCatching {
            contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(editor.getText().toByteArray(Charsets.UTF_8))
            } != null
        }.getOrDefault(false)

        if (ok) {
            Toast.makeText(this, "File Saved", Toast.LENGTH_SHORT).show()
            belumDisimpan = false
            tandaSimpan.visibility = View.GONE
        }
    }

    private fun MuatPlugin() {
        drawerSekarang = 2
        tempatAlat.removeAllViews()

        val item = LayoutInflater.from(this).inflate(R.layout.item_plugin_alat, tempatAlat, false)
        val grid = item.findViewById<GridLayout>(R.id.grid)
        grid.columnCount = 1
        for (isi in pluginManager.getList()) {
            val view = LayoutInflater.from(this).inflate(R.layout.item_view_file_hor, grid, false)
            val nama = view.findViewById<TextView>(R.id.nama)
            nama.text = isi
            grid.addView(view)
        }

        tempatAlat.addView(item)
    }
    
    private fun PanelCode(){
        val item = LayoutInflater.from(this).inflate(R.layout.item_panel_coding, null)
        
    }
}
