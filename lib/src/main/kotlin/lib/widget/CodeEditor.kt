package lib.widget

import lib.R

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.*
import android.text.InputType
import android.text.TextUtils
import android.util.AttributeSet
import android.view.*
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.ListPopupWindow
import android.widget.OverScroller

import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

private class Token(val teks: String, val warna: Int, val lebar: Float)

/** Satu perubahan teks, dipakai Activity untuk undo/redo */
data class Perubahan(val posisi: Int, val lama: String, val baru: String)

private const val TANPA = 0
private const val GAGANG_AWAL = 1
private const val GAGANG_AKHIR = 2
private const val GAGANG_KURSOR = 3
private const val UKURAN_MIN = 16f
private const val UKURAN_MAKS = 90f

class CodeEditor @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val style = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }

    private var colorBg = safeColor(R.color.bg, Color.parseColor("#1E1E1E"))
    private var colorGlobalText = safeColor(R.color.text, Color.parseColor("#D4D4D4"))
    private var colorNumber = safeColor(R.color.text, Color.parseColor("#858585"))
    private var colorCursor = Color.parseColor("#00ffff")
    private var colorString = Color.parseColor("#6AAB73")
    private var colorInt = Color.parseColor("#00aaff")
    private var colorKeyword = Color.parseColor("#ff99ff")
    private var colorOperator = Color.parseColor("#00ff99")
    private var colorSelection = safeColor(R.color.log_parent, Color.parseColor("#33264F78"))

    private var codeOn = true

    // Tampilan tambahan
    private var ketebalan = 1f
    private var ukuranTab = 4
    private var colorBaris = Color.parseColor("#18FFFFFF")
    private var colorGaris = Color.parseColor("#33888888")
    private var colorKomentar = Color.parseColor("#6A9955")
    private var komentar: String? = "//"

    // Data teks
    private var fullText = mutableListOf("")
    private var totalPanjang = 0
    private val cacheToken = mutableListOf<List<Token>?>(null)
    private val cacheLebar = mutableListOf(-1f)
    private val cacheTampil = mutableListOf<String?>(null)
    private var lebarMaks = -1f

    // Scratch objek untuk mengurangi alokasi di onDraw / touch
    private val titikScratch = FloatArray(2)
    private val rectGaris = RectF()
    private val rectSorot = RectF()
    private val rectSeleksi = RectF()
    private val rectKursor = RectF()

    // Kursor, seleksi, komposisi keyboard
    private var lokasiKursor = 0
    private var mulaiSeleksi = -1
    private var akhirSeleksi = -1
    private var komposisiAwal = -1
    private var komposisiAkhir = -1
    private var batch = 0

    private var listKeyword: List<String> = emptyList()
    private var setKeyword: Set<String> = emptySet()
    private var listOperator: List<String> = emptyList()
    private var setOperator: Set<String> = emptySet()
    private var stringAwal: String? = "\""
    private var stringAkir: String? = "\""
    private var polaToken: Regex? = null

    private var repairTextCallback: ((String) -> Unit)? = null
    private val kirimTeks = Runnable { repairTextCallback?.invoke(getText()) }

    /** Dipanggil setiap teks berubah (kecuali lewat setText) */
    var onUbah: ((Perubahan) -> Unit)? = null

    private val pasangan = mapOf("{" to "}", "(" to ")", "[" to "]", "\"" to "\"", "'" to "'")

    // Tampilan
    private var geserX = 0f
    private var geserY = 0f
    private var ikutiKursor = true
    private var tinggiKeyboard = 0
    private val scroller = OverScroller(context)
    private val rectLayar = Rect()
    private var listenerLayout: ViewTreeObserver.OnGlobalLayoutListener? = null
    private var menuSeleksi: ActionMode? = null

    // Kursor kedip
    private var kursorNyala = true
    private val kedip = object : Runnable {
        override fun run() {
            kursorNyala = !kursorNyala
            invalidate()
            postDelayed(this, 500L)
        }
    }

    // Gagang "tetesan air"
    private val radius = dpToPx(11).toFloat()
    private val bentukGagang = Path()
    private var gagangKursorTampil = false
    private val sembunyiGagang = Runnable {
        gagangKursorTampil = false
        invalidate()
    }
    private var pegang = TANPA
    private var selisihX = 0f
    private var selisihY = 0f

    // Autocomplete
    private var daftarSaran: List<String> = emptyList()
    private val adapterSaran = ArrayAdapter<String>(
        context, android.R.layout.simple_list_item_1, mutableListOf()
    )
    private val popup = ListPopupWindow(context).apply {
        setAdapter(adapterSaran)
        anchorView = this@CodeEditor
        width = dpToPx(220)
        isModal = false
        inputMethodMode = ListPopupWindow.INPUT_METHOD_NEEDED
        setOnItemClickListener { _, _, posisi, _ ->
            adapterSaran.getItem(posisi)?.let { pilihSaran(it) }
        }
    }

    private val gestur = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            scroller.forceFinished(true)
            return true
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (!codeOn) return true
            menuSeleksi?.finish()
            popup.dismiss()
            resetSeleksi()
            selesaiKomposisi()
            lokasiKursor = koordinatKeLokasi(e.x, e.y)
            bukaKeyboard()
            tampilkanGagangKursor()
            segarkan()
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            val (baris, kolom) = posisiDari(koordinatKeLokasi(e.x, e.y))
            val teks = fullText[baris]
            fun kata(c: Char) = c.isLetterOrDigit() || c == '_'
            var a = kolom.coerceIn(0, teks.length)
            var b = a
            while (a > 0 && kata(teks[a - 1])) a--
            while (b < teks.length && kata(teks[b])) b++
            val awalBaris = offsetBaris(baris)

            requestFocus()
            popup.dismiss()
            selesaiKomposisi()
            lokasiKursor = awalBaris + b
            if (a == b) {
                resetSeleksi()
                tampilkanGagangKursor()
            } else {
                mulaiSeleksi = awalBaris + a
                akhirSeleksi = awalBaris + b
            }
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            segarkan()
            tampilkanMenu()
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            ikutiKursor = false
            popup.dismiss()
            geserX = (geserX + dx).coerceIn(0f, batasX())
            geserY = (geserY + dy).coerceIn(0f, batasY())
            menuSeleksi?.invalidateContentRect()
            invalidate()
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            ikutiKursor = false
            popup.dismiss()
            scroller.fling(
                geserX.toInt(), geserY.toInt(), (-vx).toInt(), (-vy).toInt(),
                0, batasX().toInt(), 0, batasY().toInt()
            )
            invalidate()
            return true
        }
    })

    // Cubit untuk memperbesar/memperkecil
    private val cubit = ScaleGestureDetector(context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean {
                val lama = style.textSize
                val baru = (lama * d.scaleFactor).coerceIn(UKURAN_MIN, UKURAN_MAKS)
                if (baru == lama) return true
                val rasio = baru / lama
                style.textSize = baru
                buangCache()
                geserX = ((geserX + d.focusX) * rasio - d.focusX).coerceIn(0f, batasX())
                geserY = ((geserY + d.focusY) * rasio - d.focusY).coerceIn(0f, batasY())
                invalidate()
                return true
            }
        }
    ).apply { isQuickScaleEnabled = false }
    private var sedangCubit = false

    init {
        style.textSize = 30f
        isFocusable = true
        isFocusableInTouchMode = true

        ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            val baru = if (ime > 0) (ime - nav).coerceAtLeast(0) else 0
            if (baru != tinggiKeyboard) {
                tinggiKeyboard = baru
                geserY = geserY.coerceIn(0f, batasY())
                if (isFocused && codeOn) ikutiKursor = true
                invalidate()
            }
            ViewCompat.onApplyWindowInsets(v, insets)
        }
    }

    // ---------- 1. onDraw ----------

    override fun onDraw(kertas: Canvas) {
        super.onDraw(kertas)
        kertas.drawColor(colorBg)

        val batasBawah = tinggiLayarEfektif().toFloat()
        if (ikutiKursor) {
            aturGeser(batasBawah)
            ikutiKursor = false
        }
        geserX = geserX.coerceIn(0f, batasX())
        geserY = geserY.coerceIn(0f, batasY())

        kertas.save()
        kertas.clipRect(0f, 0f, width.toFloat(), batasBawah)

        kertas.save()
        kertas.translate(0f, -geserY)
        sorotBaris(kertas)
        nomor(kertas)

        val gutter = gutterWidthPx()
        val garis = gutter - 6f
        style.color = colorGaris
        rectGaris.set(garis, geserY, garis + 1.5f, geserY + batasBawah)
        kertas.drawRect(rectGaris, style)

        kertas.clipRect(gutter, geserY, width.toFloat(), geserY + batasBawah)
        kertas.translate(-geserX, 0f)
        editor(kertas, gutter)
        kertas.restore()

        gambarGagang(kertas)
        kertas.restore()
    }

    // ---------- 2. Fun Publik ----------

    private fun warnaDari(nilai: Any, cadangan: Int, alpha: Float = 1f): Int {
        val dasar = when (nilai) {
            is Int ->
                if (runCatching { resources.getResourceTypeName(nilai) }.getOrNull() == "color")
                    ContextCompat.getColor(context, nilai)
                else nilai
            is Long -> nilai.toInt()
            is String ->
                if (nilai.equals("transparent", true)) Color.TRANSPARENT
                else runCatching { Color.parseColor(nilai) }.getOrDefault(cadangan)
            else -> cadangan
        }
        val a = (Color.alpha(dasar) * alpha.coerceIn(0f, 1f)).toInt()
        return (dasar and 0x00FFFFFF) or (a shl 24)
    }

    fun setBackgroundEditor(warna: Any, alpha: Float = 1f) {
        colorBg = warnaDari(warna, colorBg, alpha)
        invalidate()
    }

    fun setTextColor(warna: Any) {
        colorGlobalText = warnaDari(warna, colorGlobalText)
        buangCache()
        invalidate()
    }

    fun setNumberEditor(warna: Any) {
        colorNumber = warnaDari(warna, colorNumber)
        invalidate()
    }

    fun setCursorColor(warna: Any) {
        colorCursor = warnaDari(warna, colorCursor)
        invalidate()
    }

    fun setColorSelection(warna: Any, alpha: Float = 1f) {
        colorSelection = warnaDari(warna, colorSelection, alpha)
        invalidate()
    }

    /** Sorotan baris aktif. "transparent" untuk mematikan */
    fun setColorLine(warna: Any, alpha: Float = 1f) {
        colorBaris = warnaDari(warna, colorBaris, alpha)
        invalidate()
    }

    /** 0 = tipis, 1 = sedang, 2 = tebal */
    fun setTextWeight(nilai: Number) {
        ketebalan = nilai.toFloat().coerceIn(0f, 3f)
        invalidate()
    }

    /** Ukuran dalam pixel, sama seperti sebelumnya */
    fun setTextSize(ukuran: Number) {
        style.textSize = ukuran.toFloat().coerceIn(UKURAN_MIN, UKURAN_MAKS)
        buangCache()
        segarkan()
    }

    fun setTabSize(jumlah: Number) {
        ukuranTab = jumlah.toInt().coerceIn(1, 8)
        buangCache()
        segarkan()
    }

    fun setTypeKeyword(list: List<String>, warna: Any) {
        listKeyword = list
        setKeyword = list.toHashSet()
        colorKeyword = warnaDari(warna, colorKeyword)
        buangCache()
        invalidate()
    }

    fun setTypeOperator(list: List<String>, warna: Any) {
        listOperator = list
        setOperator = list.toHashSet()
        colorOperator = warnaDari(warna, colorOperator)
        polaToken = null
        buangCache()
        invalidate()
    }

    fun setTypeInt(warna: Any) {
        colorInt = warnaDari(warna, colorInt)
        buangCache()
        invalidate()
    }

    fun setTypeString(awal: String?, akir: String?, warna: Any) {
        stringAwal = awal
        stringAkir = akir
        colorString = warnaDari(warna, colorString)
        polaToken = null
        buangCache()
        invalidate()
    }

    /** Komentar satu baris, misal "//" atau "#". null = mati */
    fun setTypeComment(awal: String?, warna: Any = colorKomentar) {
        komentar = awal
        colorKomentar = warnaDari(warna, colorKomentar)
        polaToken = null
        buangCache()
        invalidate()
    }

    fun statusEditor(terima: Boolean) {
        codeOn = terima
        isFocusable = terima
        isFocusableInTouchMode = terima
        menuSeleksi?.finish()
        popup.dismiss()
        selesaiKomposisi()
        gagangKursorTampil = false
        if (!terima) imm()?.hideSoftInputFromWindow(windowToken, 0)
        imm()?.restartInput(this)
        mulaiKedip()
        invalidate()
    }

    fun append(terima: String) {
        selesaiKomposisi()
        ubah(totalPanjang, totalPanjang, terima)
    }

    /** Memuat dokumen baru. Activity sebaiknya mengosongkan riwayat undo */
    fun setText(terima: String) {
        menuSeleksi?.finish()
        popup.dismiss()
        fullText = terima.replace("\r\n", "\n").split("\n").toMutableList()
        if (fullText.isEmpty()) fullText.add("")
        totalPanjang = fullText.sumOf { it.length } + fullText.size - 1
        resetCacheUkuran(fullText.size)
        lebarMaks = -1f
        lokasiKursor = lokasiKursor.coerceIn(0, totalPanjang)
        resetSeleksi()
        komposisiAwal = -1
        komposisiAkhir = -1
        gagangKursorTampil = false
        imm()?.restartInput(this)
        jadwalkanKirimTeks()
        segarkan()
    }

    fun getText(): String = fullText.joinToString("\n")

    /** Pintu untuk undo/redo */
    fun gantiRentang(mulai: Int, akhir: Int, teks: String) {
        selesaiKomposisi()
        popup.dismiss()
        ubah(mulai, akhir, teks)
    }

    /** Untuk bar simbol: berperilaku sama seperti ketikan */
    fun insertSymbol(teks: String) {
        if (!codeOn) return
        selesaiKomposisi()
        ketik(teks)
        perbaruiSaran()
    }

    /** R.font.xxx, Typeface, path file .ttf, atau nama seperti "monospace" */
    fun setFont(font: Any) {
        style.typeface = runCatching {
            when (font) {
                is Int -> ResourcesCompat.getFont(context, font)
                is Typeface -> font
                is java.io.File -> Typeface.createFromFile(font)
                is String ->
                    if (java.io.File(font).isFile) Typeface.createFromFile(font)
                    else Typeface.create(font, Typeface.NORMAL)
                else -> null
            }
        }.getOrNull() ?: Typeface.MONOSPACE
        buangCache()
        segarkan()
    }

    fun setRepairText(back: ((String) -> Unit)?) {
        repairTextCallback = back
    }

    fun setAutoComplite(list: List<String>) {
        daftarSaran = list.distinct().sorted()
    }

    fun pilihSemua() {
        selesaiKomposisi()
        mulaiSeleksi = 0
        akhirSeleksi = totalPanjang
        lokasiKursor = totalPanjang
        segarkan()
    }

    fun salin() {
        if (!adaSeleksi()) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("code", ambil(mulaiSeleksi, akhirSeleksi)))
    }

    fun potong() {
        if (!codeOn || !adaSeleksi()) return
        salin()
        selesaiKomposisi()
        ubah(mulaiSeleksi, akhirSeleksi, "")
    }

    fun tempel() {
        if (!codeOn) return
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = cm.primaryClip ?: return
        if (clip.itemCount == 0) return
        val isi = clip.getItemAt(0)?.coerceToText(context)?.toString() ?: return
        selesaiKomposisi()
        ubah(awalPilih(), akhirPilih(), isi)
    }

    // ---------- 3. Override Lainnya ----------

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)

        if (listenerLayout == null) {
            listenerLayout = ViewTreeObserver.OnGlobalLayoutListener {
                rootView.getWindowVisibleDisplayFrame(rectLayar)
                val terlihat = rectLayar.height()
                val tinggiRoot = rootView.height
                if (tinggiRoot > 0 && terlihat in 1..tinggiRoot) {
                    val kira = (tinggiRoot - terlihat - paddingBottom).coerceAtLeast(0)
                    val baru = if (kira > dpToPx(120)) kira else 0
                    val insetsAktif = ViewCompat.getRootWindowInsets(this)
                        ?.isVisible(WindowInsetsCompat.Type.ime()) == true
                    if (!insetsAktif && baru != tinggiKeyboard) {
                        tinggiKeyboard = baru
                        geserY = geserY.coerceIn(0f, batasY())
                        invalidate()
                    }
                }
            }
            viewTreeObserver.addOnGlobalLayoutListener(listenerLayout)
        }
        mulaiKedip()
    }

    override fun onDetachedFromWindow() {
        menuSeleksi?.finish()
        popup.dismiss()
        removeCallbacks(kedip)
        removeCallbacks(sembunyiGagang)
        removeCallbacks(kirimTeks)
        listenerLayout?.let { viewTreeObserver.removeOnGlobalLayoutListener(it) }
        listenerLayout = null
        super.onDetachedFromWindow()
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previous: Rect?) {
        super.onFocusChanged(gainFocus, direction, previous)
        if (!gainFocus) {
            popup.dismiss()
            selesaiKomposisi()
        }
        mulaiKedip()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) mulaiKedip() else removeCallbacks(kedip)
    }

    override fun onCheckIsTextEditor(): Boolean = codeOn

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        if (!codeOn) return null
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_FLAG_NO_ENTER_ACTION
        outAttrs.initialSelStart = awalPilih()
        outAttrs.initialSelEnd = akhirPilih()
        komposisiAwal = -1
        komposisiAkhir = -1
        batch = 0

        return object : BaseInputConnection(this, false) {
            override fun beginBatchEdit(): Boolean {
                batch++
                return true
            }

            override fun endBatchEdit(): Boolean {
                if (batch > 0) batch--
                kabariIme()
                return batch > 0
            }

            override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
                val t = text.toString()
                beginBatchEdit()
                if (komposisiAwal >= 0) {
                    gantiKomposisi(t, newCursorPosition, false)
                } else {
                    ketik(t)
                }
                endBatchEdit()
                perbaruiSaran()
                return true
            }

            override fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean {
                beginBatchEdit()
                gantiKomposisi(text.toString(), newCursorPosition, true)
                endBatchEdit()
                perbaruiSaran()
                return true
            }

            override fun setComposingRegion(start: Int, end: Int): Boolean {
                val a = minOf(start, end).coerceIn(0, totalPanjang)
                val b = maxOf(start, end).coerceIn(0, totalPanjang)
                komposisiAwal = if (a < b) a else -1
                komposisiAkhir = if (a < b) b else -1
                kabariIme()
                return true
            }

            override fun finishComposingText(): Boolean {
                selesaiKomposisi()
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                selesaiKomposisi()
                if (beforeLength == 1 && afterLength == 0) {
                    hapusMundur()
                } else {
                    val a = awalPilih()
                    val b = akhirPilih()
                    beginBatchEdit()
                    if (afterLength > 0) {
                        val endAfter = snapSurrogateForward((b + afterLength).coerceAtMost(totalPanjang))
                        ubah(b, endAfter, "")
                    }
                    if (beforeLength > 0) {
                        val startBefore = snapSurrogateBackward((a - beforeLength).coerceAtLeast(0))
                        ubah(startBefore, a, "")
                    }
                    endBatchEdit()
                }
                perbaruiSaran()
                return true
            }

            override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence {
                val a = awalPilih()
                val start = snapSurrogateBackward((a - n.coerceAtMost(a)).coerceAtLeast(0))
                return ambil(start, a)
            }

            override fun getTextAfterCursor(n: Int, flags: Int): CharSequence {
                val b = akhirPilih()
                val end = snapSurrogateForward((b + n.coerceAtMost(totalPanjang - b)).coerceAtMost(totalPanjang))
                return ambil(b, end)
            }

            override fun getSelectedText(flags: Int): CharSequence? =
                if (adaSeleksi()) ambil(mulaiSeleksi, akhirSeleksi) else null

            override fun getCursorCapsMode(reqModes: Int): Int {
                val before = getTextBeforeCursor(100, 0)
                return TextUtils.getCapsMode(before, before.length, reqModes)
            }

            override fun setSelection(start: Int, end: Int): Boolean {
                val a = snapSurrogateBackward(start.coerceIn(0, totalPanjang))
                val b = snapSurrogateForward(end.coerceIn(0, totalPanjang))
                if (a == b) resetSeleksi() else {
                    mulaiSeleksi = minOf(a, b)
                    akhirSeleksi = maxOf(a, b)
                }
                lokasiKursor = b
                segarkan()
                return true
            }

            override fun performContextMenuAction(id: Int): Boolean {
                when (id) {
                    android.R.id.selectAll -> pilihSemua()
                    android.R.id.copy -> salin()
                    android.R.id.cut -> potong()
                    android.R.id.paste -> tempel()
                    else -> return false
                }
                return true
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!codeOn) return super.onKeyDown(keyCode, event)

        if (event.isCtrlPressed) {
            when (keyCode) {
                KeyEvent.KEYCODE_A -> pilihSemua()
                KeyEvent.KEYCODE_C -> salin()
                KeyEvent.KEYCODE_X -> potong()
                KeyEvent.KEYCODE_V -> tempel()
                else -> return super.onKeyDown(keyCode, event)
            }
            return true
        }

        when (keyCode) {
            KeyEvent.KEYCODE_DEL -> {
                selesaiKomposisi()
                hapusMundur()
                perbaruiSaran()
            }
            KeyEvent.KEYCODE_FORWARD_DEL -> {
                selesaiKomposisi()
                if (adaSeleksi()) ubah(mulaiSeleksi, akhirSeleksi, "")
                else ubah(lokasiKursor, langkah(lokasiKursor, 1), "")
                popup.dismiss()
            }
            KeyEvent.KEYCODE_ENTER -> insertSymbol("\n")
            KeyEvent.KEYCODE_TAB -> insertSymbol("\t")
            KeyEvent.KEYCODE_DPAD_LEFT -> pindahKursor(langkah(lokasiKursor, -1))
            KeyEvent.KEYCODE_DPAD_RIGHT -> pindahKursor(langkah(lokasiKursor, 1))
            KeyEvent.KEYCODE_DPAD_UP -> pindahBaris(-1)
            KeyEvent.KEYCODE_DPAD_DOWN -> pindahBaris(1)
            else -> {
                val c = event.unicodeChar
                if (c <= 0) return super.onKeyDown(keyCode, event)
                insertSymbol(String(Character.toChars(c)))
            }
        }
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        cubit.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) sedangCubit = false
        if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            sedangCubit = true
            pegang = TANPA
            ikutiKursor = false
            popup.dismiss()
            menuSeleksi?.finish()
            val batal = MotionEvent.obtain(event)
            batal.action = MotionEvent.ACTION_CANCEL
            gestur.onTouchEvent(batal)
            batal.recycle()
        }
        if (sedangCubit) return true

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pegang = gagangDi(event.x, event.y)
                if (pegang != TANPA) {
                    scroller.forceFinished(true)
                    parent?.requestDisallowInterceptTouchEvent(true)
                    selesaiKomposisi()
                    popup.dismiss()
                    removeCallbacks(sembunyiGagang)
                    isiTitikTeks(posisiGagang(pegang), titikScratch)
                    selisihX = titikScratch[0] - event.x
                    selisihY = titikScratch[1] - style.fontSpacing / 2f - event.y
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> if (pegang != TANPA) {
                geserGagang(koordinatKeLokasi(event.x + selisihX, event.y + selisihY))
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (pegang != TANPA) {
                pegang = TANPA
                if (adaSeleksi()) tampilkanMenu() else tampilkanGagangKursor()
                return true
            }
        }
        return gestur.onTouchEvent(event)
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            geserX = scroller.currX.toFloat().coerceIn(0f, batasX())
            geserY = scroller.currY.toFloat().coerceIn(0f, batasY())
            menuSeleksi?.invalidateContentRect()
            postInvalidateOnAnimation()
        }
    }

    // ---------- 4. Ubah teks (satu pintu) ----------

    private fun ubah(mulai: Int, akhir: Int, teks: String) {
        val a = mulai.coerceIn(0, totalPanjang)
        val z = akhir.coerceIn(a, totalPanjang)
        val baru = teks.replace("\r\n", "\n")
        if (a == z && baru.isEmpty()) return

        menuSeleksi?.finish()
        val lama = if (onUbah != null) ambil(a, z) else ""

        val (b1, k1) = posisiDari(a)
        val (b2, k2) = posisiDari(z)
        val barisBaru = (fullText[b1].substring(0, k1) + baru + fullText[b2].substring(k2)).split("\n")

        fullText.subList(b1, b2 + 1).clear()
        fullText.addAll(b1, barisBaru)
        cacheToken.subList(b1, b2 + 1).clear()
        cacheToken.addAll(b1, MutableList(barisBaru.size) { null })
        cacheLebar.subList(b1, b2 + 1).clear()
        cacheLebar.addAll(b1, MutableList(barisBaru.size) { -1f })
        cacheTampil.subList(b1, b2 + 1).clear()
        cacheTampil.addAll(b1, MutableList(barisBaru.size) { null })
        lebarMaks = -1f
        totalPanjang += baru.length - (z - a)

        resetSeleksi()
        komposisiAwal = -1
        komposisiAkhir = -1
        lokasiKursor = (a + baru.length).coerceIn(0, totalPanjang)
        gagangKursorTampil = false

        onUbah?.invoke(Perubahan(a, lama, baru))
        jadwalkanKirimTeks()
        segarkan()
    }

    private fun ketik(t: String) {
        val a = awalPilih()
        val z = akhirPilih()
        val (b, k) = posisiDari(a)
        val kiri = fullText[b].take(k)
        val kanan = ambil(z, z + 1)
        val tutup = pasangan[t]
        val petik = t == "\"" || t == "'"

        when {
            a != z && tutup != null -> ubah(a, z, t + ambil(a, z) + tutup)
            a == z && t in pasangan.values && kanan == t -> pindahKursor(a + 1)
            tutup != null && (kanan.isEmpty() || kanan[0].isWhitespace() || kanan in pasangan.values) &&
                !(petik && kiri.lastOrNull()?.isLetterOrDigit() == true) -> {
                ubah(a, z, t + tutup)
                pindahKursor(a + 1)
            }
            t == "\n" -> {
                val indent = kiri.takeWhile { it == ' ' || it == '\t' }
                val buka = kiri.trimEnd().takeLast(1)
                val blok = buka == "{" || buka == "(" || buka == "["
                val dalam = "\n" + indent + (if (blok) "    " else "")
                if (blok && kanan == pasangan[buka]) {
                    ubah(a, z, "$dalam\n$indent")
                    pindahKursor(a + dalam.length)
                } else {
                    ubah(a, z, dalam)
                }
            }
            else -> ubah(a, z, t)
        }
    }

    private fun hapusMundur() {
        if (adaSeleksi()) {
            ubah(mulaiSeleksi, akhirSeleksi, "")
            return
        }
        val k = lokasiKursor
        if (k <= 0) return
        val kiri = ambil(k - 1, k)
        if (pasangan[kiri] != null && ambil(k, k + 1) == pasangan[kiri]) ubah(k - 1, k + 1, "")
        else ubah(langkah(k, -1), k, "")
    }

    private fun gantiKomposisi(t: String, posisiBaru: Int, tetapKomposisi: Boolean) {
        val a = if (komposisiAwal >= 0) komposisiAwal else awalPilih()
        val z = if (komposisiAwal >= 0) komposisiAkhir else akhirPilih()
        ubah(a, z, t)
        if (tetapKomposisi && t.isNotEmpty()) {
            komposisiAwal = a
            komposisiAkhir = (a + t.length).coerceAtMost(totalPanjang)
        }
        val kursor = if (posisiBaru > 0) a + t.length + posisiBaru - 1 else a + posisiBaru
        lokasiKursor = kursor.coerceIn(0, totalPanjang)
        kabariIme()
    }

    private fun selesaiKomposisi() {
        if (komposisiAwal < 0) return
        komposisiAwal = -1
        komposisiAkhir = -1
        kabariIme()
    }

    private fun kabariIme() {
        if (batch > 0) return
        imm()?.updateSelection(this, awalPilih(), akhirPilih(), komposisiAwal, komposisiAkhir)
    }

    private fun jadwalkanKirimTeks() {
        if (repairTextCallback == null) return
        removeCallbacks(kirimTeks)
        postDelayed(kirimTeks, 300L)
    }

    // ---------- 5. Kursor, kedip, gagang ----------

    private fun segarkan() {
        ikutiKursor = true
        mulaiKedip()
        kabariIme()
        invalidate()
    }

    private fun mulaiKedip() {
        removeCallbacks(kedip)
        kursorNyala = true
        if (codeOn && isFocused) postDelayed(kedip, 500L)
        invalidate()
    }

    private fun pindahKursor(posisi: Int) {
        menuSeleksi?.finish()
        popup.dismiss()
        selesaiKomposisi()
        resetSeleksi()
        lokasiKursor = posisi.coerceIn(0, totalPanjang)
        segarkan()
    }

    private fun pindahBaris(arah: Int) {
        val (baris, kolom) = posisiKursor()
        val tujuan = (baris + arah).coerceIn(0, fullText.lastIndex)
        var k = kolom.coerceAtMost(fullText[tujuan].length)
        if (k > 0 && k < fullText[tujuan].length && fullText[tujuan][k].isLowSurrogate()) k--
        pindahKursor(offsetBaris(tujuan) + k)
    }

    private fun snapSurrogateBackward(pos: Int): Int {
        val p = pos.coerceIn(0, totalPanjang)
        if (p <= 0 || p >= totalPanjang) return p
        val (b, k) = posisiDari(p)
        val line = fullText[b]
        if (k in 1 until line.length && line[k - 1].isHighSurrogate() && line[k].isLowSurrogate()) {
            return p - 1
        }
        return p
    }

    private fun snapSurrogateForward(pos: Int): Int {
        val p = pos.coerceIn(0, totalPanjang)
        if (p <= 0 || p >= totalPanjang) return p
        val (b, k) = posisiDari(p)
        val line = fullText[b]
        if (k in 1 until line.length && line[k - 1].isHighSurrogate() && line[k].isLowSurrogate()) {
            return p + 1
        }
        return p
    }

    // Maju/mundur satu code point tanpa membelah emoji/surrogate pair
    private fun langkah(posisi: Int, arah: Int): Int {
        val clamped = posisi.coerceIn(0, totalPanjang)
        if (arah < 0) {
            if (clamped <= 0) return 0
            val (b, k) = posisiDari(clamped)
            if (k == 0) return clamped - 1
            val line = fullText[b]
            val step = if (k >= 2 && line[k - 1].isLowSurrogate() && line[k - 2].isHighSurrogate()) 2 else 1
            return (clamped - step).coerceAtLeast(0)
        } else {
            if (clamped >= totalPanjang) return totalPanjang
            val (b, k) = posisiDari(clamped)
            val line = fullText[b]
            if (k >= line.length) return clamped + 1
            val step = if (k + 1 < line.length && line[k].isHighSurrogate() && line[k + 1].isLowSurrogate()) 2 else 1
            return (clamped + step).coerceAtMost(totalPanjang)
        }
    }

    private fun tampilkanGagangKursor() {
        gagangKursorTampil = true
        removeCallbacks(sembunyiGagang)
        postDelayed(sembunyiGagang, 4000L)
        invalidate()
    }

    private fun posisiGagang(jenis: Int) = when (jenis) {
        GAGANG_AWAL -> mulaiSeleksi
        GAGANG_AKHIR -> akhirSeleksi
        else -> lokasiKursor
    }

    private fun isiTitikTeks(posisi: Int, out: FloatArray) {
        val (b, k) = posisiDari(posisi)
        val line = fullText[b]
        val prefix = tampilBaris(b, line).substring(0, k.coerceIn(0, line.length))
        out[0] = gutterWidthPx() - geserX + style.measureText(prefix)
        out[1] = (b + 1) * style.fontSpacing - geserY
    }

    private fun gagangDi(x: Float, y: Float): Int {
        if (!codeOn) return TANPA
        fun kena(jenis: Int, geser: Float, turun: Float): Boolean {
            isiTitikTeks(posisiGagang(jenis), titikScratch)
            val tx = titikScratch[0]
            val ty = titikScratch[1]
            val dx = x - (tx + geser)
            val dy = y - (ty + turun)
            return tx >= gutterWidthPx() - 1f && dx * dx + dy * dy <= 4f * radius * radius
        }
        return when {
            adaSeleksi() && kena(GAGANG_AKHIR, radius, radius) -> GAGANG_AKHIR
            adaSeleksi() && kena(GAGANG_AWAL, -radius, radius) -> GAGANG_AWAL
            !adaSeleksi() && gagangKursorTampil && kena(GAGANG_KURSOR, 0f, radius * 1.4f) -> GAGANG_KURSOR
            else -> TANPA
        }
    }

    private fun geserGagang(p: Int) {
        menuSeleksi?.finish()
        when (pegang) {
            GAGANG_KURSOR -> {
                if (p == lokasiKursor) return
                lokasiKursor = p
            }
            GAGANG_AWAL -> {
                if (p == akhirSeleksi || p == mulaiSeleksi) return
                if (p > akhirSeleksi) {
                    mulaiSeleksi = akhirSeleksi
                    akhirSeleksi = p
                    pegang = GAGANG_AKHIR
                } else mulaiSeleksi = p
                lokasiKursor = p
            }
            GAGANG_AKHIR -> {
                if (p == mulaiSeleksi || p == akhirSeleksi) return
                if (p < mulaiSeleksi) {
                    akhirSeleksi = mulaiSeleksi
                    mulaiSeleksi = p
                    pegang = GAGANG_AWAL
                } else akhirSeleksi = p
                lokasiKursor = p
            }
        }
        segarkan()
    }

    private fun gambarGagang(kertas: Canvas) {
        if (!codeOn) return
        if (adaSeleksi()) {
            gambarTetes(kertas, mulaiSeleksi, GAGANG_AWAL)
            gambarTetes(kertas, akhirSeleksi, GAGANG_AKHIR)
        } else if (gagangKursorTampil && isFocused) {
            gambarTetes(kertas, lokasiKursor, GAGANG_KURSOR)
        }
    }

    private fun gambarTetes(kertas: Canvas, posisi: Int, jenis: Int) {
        isiTitikTeks(posisi, titikScratch)
        val tx = titikScratch[0]
        val ty = titikScratch[1]
        if (tx < gutterWidthPx() - 1f) return

        val r = radius
        val arah = if (jenis == GAGANG_AWAL) -1f else 1f
        bentukGagang.reset()
        bentukGagang.addCircle(tx + arah * r, ty + r, r, Path.Direction.CW)
        bentukGagang.addRect(
            minOf(tx, tx + arah * r), ty,
            maxOf(tx, tx + arah * r), ty + r,
            Path.Direction.CW
        )

        style.color = colorCursor
        kertas.save()
        if (jenis == GAGANG_KURSOR) kertas.rotate(45f, tx, ty)
        kertas.drawPath(bentukGagang, style)
        kertas.restore()
    }

    // ---------- 6. Autocomplete & menu ----------

    private fun awalanKata(): String {
        val (baris, kolom) = posisiKursor()
        return fullText[baris].substring(0, kolom.coerceIn(0, fullText[baris].length))
            .takeLastWhile { it.isLetterOrDigit() || it == '_' }
    }

    private fun perbaruiSaran() {
        val awalan = awalanKata()
        val cocok = daftarSaran.asSequence()
            .filter { it != awalan && it.startsWith(awalan) }
            .take(20).toList()
        if (!isFocused || awalan.isEmpty() || cocok.isEmpty()) {
            popup.dismiss()
            return
        }
        adapterSaran.clear()
        adapterSaran.addAll(cocok)

        val h = style.fontSpacing
        isiTitikTeks(lokasiKursor, titikScratch)
        val tx = titikScratch[0]
        val ty = titikScratch[1]
        val x = tx.toInt().coerceIn(0, (width - popup.width).coerceAtLeast(0))
        val tinggi = minOf(cocok.size, 4) * dpToPx(48)
        val y = if (ty + tinggi > tinggiLayarEfektif()) {
            (ty - h - tinggi).coerceAtLeast(0f)
        } else {
            ty.coerceAtLeast(0f)
        }

        popup.height = tinggi
        popup.horizontalOffset = x
        popup.verticalOffset = y.toInt() - height
        popup.show()
    }

    private fun pilihSaran(kata: String) {
        selesaiKomposisi()
        ubah(lokasiKursor - awalanKata().length, lokasiKursor, kata)
        popup.dismiss()
    }

    private fun tampilkanMenu() {
        menuSeleksi?.finish()
        menuSeleksi = startActionMode(object : ActionMode.Callback2() {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                if (adaSeleksi()) {
                    if (codeOn) menu.add(0, android.R.id.cut, 0, android.R.string.cut)
                    menu.add(0, android.R.id.copy, 1, android.R.string.copy)
                }
                if (codeOn) menu.add(0, android.R.id.paste, 2, android.R.string.paste)
                menu.add(0, android.R.id.selectAll, 3, android.R.string.selectAll)
                return true
            }

            override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false

            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                when (item.itemId) {
                    android.R.id.cut -> potong()
                    android.R.id.copy -> salin()
                    android.R.id.paste -> tempel()
                    android.R.id.selectAll -> {
                        pilihSemua()
                        post { tampilkanMenu() }
                    }
                    else -> return false
                }
                mode.finish()
                return true
            }

            override fun onDestroyActionMode(mode: ActionMode) {
                if (menuSeleksi === mode) menuSeleksi = null
            }

            override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
                isiTitikTeks(if (adaSeleksi()) mulaiSeleksi else lokasiKursor, titikScratch)
                val bawah = titikScratch[1]
                val atas = (bawah - style.fontSpacing).toInt().coerceIn(0, tinggiLayarEfektif())
                outRect.set(0, atas, width, (atas + style.fontSpacing + radius * 2).toInt())
            }
        }, ActionMode.TYPE_FLOATING)
    }

    // ---------- 7. Gambar & hitung ----------

    private fun safeColor(resId: Int, fallback: Int): Int = try {
        ContextCompat.getColor(context, resId)
    } catch (_: Exception) {
        fallback
    }

    private fun imm() = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    private fun tinggiLayarEfektif(): Int = (height - tinggiKeyboard).coerceAtLeast(0)

    private fun batasX(): Float =
        (gutterWidthPx() + 40f - width + lebarTerpanjang()).coerceAtLeast(0f)

    private fun batasY(): Float =
        (fullText.size * style.fontSpacing + radius * 3 - tinggiLayarEfektif()).coerceAtLeast(0f)

    private fun lebarTerpanjang(): Float {
        if (lebarMaks < 0f) {
            var maks = 0f
            for (i in fullText.indices) {
                if (cacheLebar[i] < 0f) {
                    cacheLebar[i] = style.measureText(tampilBaris(i, fullText[i]))
                }
                if (cacheLebar[i] > maks) maks = cacheLebar[i]
            }
            lebarMaks = maks
        }
        return lebarMaks
    }

    private fun aturGeser(tinggi: Float) {
        val h = style.fontSpacing
        if (h <= 0f) return
        val (baris, kolom) = posisiKursor()

        val atas = baris * h
        val bawah = atas + h
        if (atas < geserY) geserY = atas
        if (bawah > geserY + tinggi) geserY = bawah - tinggi
        geserY = geserY.coerceIn(0f, batasY())

        val lebarViewport = (width - gutterWidthPx()).coerceAtLeast(0f)
        if (lebarViewport > 0f) {
            val prefix = tampilBaris(baris, fullText[baris]).substring(0, kolom.coerceIn(0, fullText[baris].length))
            val kursorX = style.measureText(prefix)
            val jeda = style.measureText("    ")
            if (kursorX < geserX) geserX = (kursorX - jeda).coerceAtLeast(0f)
            if (kursorX + jeda > geserX + lebarViewport) geserX = kursorX + jeda - lebarViewport
            geserX = geserX.coerceIn(0f, batasX())
        }
    }

    private fun koordinatKeLokasi(touchX: Float, touchY: Float): Int {
        val h = style.fontSpacing.coerceAtLeast(1f)
        val baris = ((touchY + geserY) / h).toInt().coerceIn(0, fullText.lastIndex)
        val teksX = (touchX - gutterWidthPx() + geserX).coerceAtLeast(0f)
        val teks = fullText[baris]

        var kolom = 0
        var lebarPrev = 0f
        while (kolom < teks.length) {
            val n = Character.charCount(teks.codePointAt(kolom))
            val end = (kolom + n).coerceAtMost(teks.length)
            val lebar = style.measureText(tampilBaris(baris, teks).substring(0, end))
            if (lebar >= teksX) {
                if (teksX - lebarPrev > lebar - teksX) kolom = end
                break
            }
            lebarPrev = lebar
            kolom = end
        }
        return offsetBaris(baris) + kolom
    }

    private fun barisTerlihat(): IntRange {
        val h = style.fontSpacing.coerceAtLeast(1f)
        val pertama = (geserY / h).toInt().coerceIn(0, fullText.lastIndex)
        val terakhir = (pertama + (tinggiLayarEfektif() / h).toInt() + 2)
            .coerceAtMost(fullText.lastIndex)
        return pertama..terakhir
    }

    private fun sorotBaris(kertas: Canvas) {
        if (!codeOn || adaSeleksi()) return
        val h = style.fontSpacing
        val baris = posisiKursor().first
        style.color = colorBaris
        rectSorot.set(0f, baris * h, width.toFloat(), (baris + 1) * h)
        kertas.drawRect(rectSorot, style)
    }

    private fun tebalkan() {
        if (ketebalan <= 0f) return
        style.style = Paint.Style.FILL_AND_STROKE
        style.strokeWidth = style.textSize * 0.02f * ketebalan
    }

    private fun nomor(kertas: Canvas) {
        val h = style.fontSpacing
        val naik = style.ascent()
        val kanan = gutterWidthPx() - 14f
        style.color = colorNumber
        style.textAlign = Paint.Align.RIGHT
        for (i in barisTerlihat()) {
            kertas.drawText((i + 1).toString(), kanan, i * h - naik, style)
        }
        style.textAlign = Paint.Align.LEFT
    }

    private fun editor(kertas: Canvas, gutter: Float) {
        val h = style.fontSpacing
        val naik = style.ascent()

        if (adaSeleksi()) gambarSeleksi(kertas, gutter, h)

        for (i in barisTerlihat()) gambarBaris(kertas, i, gutter, i * h - naik)

        if (codeOn && isFocused && kursorNyala) {
            val (baris, kolom) = posisiKursor()
            val prefix = tampilBaris(baris, fullText[baris]).substring(0, kolom.coerceIn(0, fullText[baris].length))
            val kiri = gutter + style.measureText(prefix)
            style.color = colorCursor
            rectKursor.set(kiri, baris * h, kiri + 3f, (baris + 1) * h)
            kertas.drawRect(rectKursor, style)
        }
    }

    private fun gambarSeleksi(kertas: Canvas, startX: Float, tinggi: Float) {
        val terlihat = barisTerlihat()
        var offset = offsetBaris(terlihat.first)
        style.color = colorSelection
        for (i in terlihat) {
            val baris = fullText[i]
            val awalBaris = offset
            val akhirBaris = offset + baris.length
            offset = akhirBaris + 1

            if (akhirSeleksi <= awalBaris || mulaiSeleksi > akhirBaris) continue

            val k1 = (mulaiSeleksi - awalBaris).coerceIn(0, baris.length)
            val k2 = (akhirSeleksi - awalBaris).coerceIn(k1, baris.length)
            val displayed = tampilBaris(i, baris)
            val x1 = startX + style.measureText(displayed.substring(0, k1))
            var x2 = startX + style.measureText(displayed.substring(0, k2))
            if (akhirSeleksi > akhirBaris) x2 += style.measureText("  ")
            rectSeleksi.set(x1, i * tinggi, x2, (i + 1) * tinggi)
            kertas.drawRect(rectSeleksi, style)
        }
    }

    private fun tampilBaris(index: Int, raw: String): String {
        cacheTampil.getOrNull(index)?.let { return it }
        val hasil = if ('\t' in raw) raw.replace("\t", " ".repeat(ukuranTab)) else raw
        if (index in cacheTampil.indices) cacheTampil[index] = hasil
        return hasil
    }

    private fun buatPola(): Regex {
        val bagian = mutableListOf<String>()
        val awal = stringAwal
        val akir = stringAkir
        komentar?.takeIf { it.isNotEmpty() }?.let { bagian += Regex.escape(it) + ".*" }
        if (!awal.isNullOrEmpty() && !akir.isNullOrEmpty()) {
            val a = Regex.escape(awal)
            val b = Regex.escape(akir)
            bagian += "$a(?:\\\\.|(?!$b).)*(?:$b)?"
        }
        bagian += "\\d+(?:\\.\\d+)?"
        bagian += "[A-Za-z_]\\w*"
        listOperator.filter { it.isNotEmpty() }
            .sortedByDescending { it.length }
            .forEach { bagian += Regex.escape(it) }
        bagian += "\\s+"
        bagian += "."
        return Regex(bagian.joinToString("|"))
    }

    private fun tokenBaris(i: Int): List<Token> {
        cacheToken[i]?.let { return it }
        val pola = polaToken ?: buatPola().also { polaToken = it }
        val awal = stringAwal
        val line = fullText[i]
        return pola.findAll(line).map { hasil ->
            val token = hasil.value
            val tanda = komentar
            val warna = when {
                !tanda.isNullOrEmpty() && token.startsWith(tanda) -> colorKomentar
                !awal.isNullOrEmpty() && token.startsWith(awal) -> colorString
                token in setKeyword -> colorKeyword
                token in setOperator -> colorOperator
                token.isNotEmpty() && token[0].isDigit() -> colorInt
                else -> colorGlobalText
            }
            val teks = if ('\t' in token) token.replace("\t", " ".repeat(ukuranTab)) else token
            Token(teks, warna, style.measureText(teks))
        }.toList().also { cacheToken[i] = it }
    }

    private fun gambarBaris(kertas: Canvas, i: Int, startX: Float, y: Float) {
        var x = startX
        val batasKanan = geserX + width
        tebalkan()
        for (token in tokenBaris(i)) {
            if (x > batasKanan) break
            if (x + token.lebar >= geserX) {
                style.color = token.warna
                kertas.drawText(token.teks, x, y, style)
            }
            x += token.lebar
        }
        style.style = Paint.Style.FILL
    }

    private fun resetCacheUkuran(size: Int) {
        cacheToken.clear()
        cacheLebar.clear()
        cacheTampil.clear()
        repeat(size) {
            cacheToken.add(null)
            cacheLebar.add(-1f)
            cacheTampil.add(null)
        }
    }

    private fun buangCache() {
        for (i in cacheToken.indices) cacheToken[i] = null
        for (i in cacheLebar.indices) cacheLebar[i] = -1f
        for (i in cacheTampil.indices) cacheTampil[i] = null
        lebarMaks = -1f
    }

    private fun offsetBaris(baris: Int): Int {
        var offset = 0
        val limit = baris.coerceAtMost(fullText.size)
        for (i in 0 until limit) offset += fullText[i].length + 1
        return offset
    }

    private fun posisiDari(offset: Int): Pair<Int, Int> {
        if (fullText.isEmpty()) return 0 to 0
        var sisa = offset.coerceAtLeast(0)
        for (i in fullText.indices) {
            if (sisa <= fullText[i].length) return i to sisa
            sisa -= fullText[i].length + 1
        }
        return fullText.lastIndex to fullText.last().length
    }

    private fun ambil(mulai: Int, akhir: Int): String {
        val a = mulai.coerceIn(0, totalPanjang)
        val z = akhir.coerceIn(a, totalPanjang)
        val (b1, k1) = posisiDari(a)
        val (b2, k2) = posisiDari(z)
        if (b1 == b2) return fullText[b1].substring(k1.coerceAtMost(fullText[b1].length), k2.coerceAtMost(fullText[b1].length))
        return buildString {
            append(fullText[b1].substring(k1.coerceAtMost(fullText[b1].length))).append('\n')
            for (i in b1 + 1 until b2) append(fullText[i]).append('\n')
            append(fullText[b2].substring(0, k2.coerceAtMost(fullText[b2].length)))
        }
    }

    private fun posisiKursor(): Pair<Int, Int> = posisiDari(lokasiKursor)

    private fun gutterWidthPx(): Float {
        val digit = fullText.size.toString().length.coerceAtLeast(2)
        return style.measureText("9".repeat(digit)) + 28f
    }

    private fun adaSeleksi(): Boolean =
        mulaiSeleksi in 0 until akhirSeleksi && akhirSeleksi <= totalPanjang

    private fun awalPilih() = if (adaSeleksi()) mulaiSeleksi else lokasiKursor

    private fun akhirPilih() = if (adaSeleksi()) akhirSeleksi else lokasiKursor

    private fun resetSeleksi() {
        mulaiSeleksi = -1
        akhirSeleksi = -1
    }

    private fun bukaKeyboard() {
        if (!codeOn) return
        requestFocus()
        imm()?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }
}
