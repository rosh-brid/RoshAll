package lib.widget

import lib.R

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.text.InputType
import android.util.AttributeSet
import android.view.ActionMode
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.OverScroller

import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.hypot

class TerminalView @JvmOverloads constructor(
    c: Context,
    attr: AttributeSet? = null
) : View(c, attr) {

    private class Entri(val prefix: String, val isi: String, val warnaIsi: Int)

    private class InfoBaris(
        val entriId: Int,
        val startIdx: Int,
        val endIdx: Int,
        val yBaseline: Float,
        val posisiX: FloatArray
    )

    private val warna: Paint
    private val warnaBar: Paint

    private val warnaBackground: Int
    private val warnaTextGlobal: Int
    private val warnaTextFolder: Int
    private val warnaKursor: Int
    private val warnaError: Int
    private val warnaScrollbar: Int
    private val warnaSeleksi: Int
    private val warnaHandle: Int
    private val warnaBarBg: Int
    private val warnaTombolNormal: Int
    private val warnaTombolTekan: Int
    private val warnaTombolAktif: Int
    private val warnaTeksAktif: Int
    private val warnaGarisBar: Int

    private val imm: InputMethodManager
    private val clipboard: ClipboardManager
    private val scroller: OverScroller
    private val touchSlop: Int
    private val minFlingVelocity: Int
    private val maxFlingVelocity: Int
    private val longPressTimeout: Long
    private var velocityTracker: VelocityTracker? = null

    private var jalurSekarang: String
    private var fullText: String
    private var posisiKursor: Int
    private var runListener: ((String) -> Unit)?
    private var rawInputListener: ((String) -> Unit)?

    private val riwayat: ArrayList<Entri>
    private val riwayatPerintah: ArrayList<String>
    private var indeksRiwayatPerintah: Int = -1
    private var drafPerintah: String = ""
    private var inputAktif: Boolean

    private val marginKiri: Float
    private val barisY: Float
    private val tinggiBaris: Float
    private val paddingBawah: Float
    private val batasRiwayat: Int

    private var tinggiKeyboard: Float = 0f
    private val areaTerlihat = Rect()
    private val kursorRect = Rect()
    private val posisiWindow = IntArray(2)

    private var scrollYOffset: Float = 0f
    private var maxScroll: Float = 0f
    private var autoScrollBawah: Boolean = true
    private var ySentuhAwal: Float = 0f
    private var xSentuhAwal: Float = 0f
    private var ySentuhTerakhir: Float = 0f
    private var sedangDrag: Boolean = false
    private var sudahLongPress: Boolean = false
    
    private var waktuTapSebelumnya: Long = 0L
    private var koordinatTapSebelumnya: Pair<Float, Float>? = null
    private val DOUBLE_TAP_TIMEOUT = 300L
    private val DOUBLE_TAP_SLOP = 50f

    private val daftarInfoBaris = ArrayList<InfoBaris>()
    private var tinggiAreaTeksSekarang: Float = 0f

    private var seleksiEntri: Int = -1
    private var seleksiAwal: Int = -1
    private var seleksiAkhir: Int = -1
    private var handleAktif: Int = 0
    private var handleAwalX: Float = -1f
    private var handleAwalY: Float = -1f
    private var handleAkhirX: Float = -1f
    private var handleAkhirY: Float = -1f
    private val rectSeleksi = Rect()
    private var actionMode: ActionMode? = null
    
    // [BARU] Mode khusus untuk memilih semua teks (multi-line)
    private var modePilihSemua: Boolean = false

    // [BARU] Variabel untuk animasi kedip kursor
    private var isCursorVisible: Boolean = true
    private var lastTypingTime: Long = 0L

    private val radiusHandle = 16f
    private val areaSentuhHandle = 48f

    private val labelTombol = arrayOf("ESC", "TAB", "CTRL", "ALT", "←", "↓", "↑", "→")
    private val tinggiBarTombol: Float
    private val rectBarTombol = RectF()
    private val rectTombolItem = RectF()
    private var ctrlAktif: Boolean = false
    private var altAktif: Boolean = false
    private var selaluTampilkanBar: Boolean = false
    private var sedangTekanBar: Boolean = false
    private var indeksTombolDitekan: Int = -1

    companion object {
        private const val MENU_SALIN = 1
        private const val MENU_TEMPEL = 2
        private const val MENU_PILIH_SEMUA = 3

        private const val BTN_ESC = 0
        private const val BTN_TAB = 1
        private const val BTN_CTRL = 2
        private const val BTN_ALT = 3
        private const val BTN_KIRI = 4
        private const val BTN_BAWAH = 5
        private const val BTN_ATAS = 6
        private const val BTN_KANAN = 7

        const val PANAH_KIRI = 1
        const val PANAH_BAWAH = 2
        const val PANAH_ATAS = 3
        const val PANAH_KANAN = 4
    }

    private val pantauLayout = ViewTreeObserver.OnGlobalLayoutListener {
        val kbBaru = hitungTinggiKeyboard()
        if (kbBaru != tinggiKeyboard) {
            tinggiKeyboard = kbBaru
            if (kbBaru > 0f) autoScrollBawah = true
            invalidate()
            actionMode?.invalidateContentRect()
        }
    }

    private val aksiLongPress = Runnable {
        if (!sedangDrag && handleAktif == 0 && !sedangTekanBar) {
            sudahLongPress = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            tanganiLongPress(xSentuhAwal, ySentuhAwal)
        }
    }

    private val aksiUlangPanah = object : Runnable {
        override fun run() {
            if (sedangTekanBar && indeksTombolDitekan in BTN_KIRI..BTN_KANAN) {
                eksekusiTombolBar(indeksTombolDitekan)
                postDelayed(this, 65L)
            }
        }
    }

    // [BARU] Runnable untuk mengontrol kedipan kursor
    private val blinkRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            // Jika pengguna sudah berhenti mengetik selama 800ms, aktifkan mode kedip
            if (now - lastTypingTime > 800) {
                isCursorVisible = !isCursorVisible
                invalidate()
            }
            // Jadwalkan cek berikutnya setiap 500ms
            postDelayed(this, 500)
        }
    }

    init {
        val density = c.resources.displayMetrics.density

        warna = Paint(Paint.ANTI_ALIAS_FLAG)
        warnaBar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 12f * density
            isFakeBoldText = true
        }

        warnaBackground = ContextCompat.getColor(c, R.color.log)
        warnaTextGlobal = ContextCompat.getColor(c, R.color.text)
        warnaTextFolder = ContextCompat.getColor(c, R.color.color_main)
        warnaKursor = Color.parseColor("#00ffdd")
        warnaError = Color.parseColor("#ff5555")
        warnaScrollbar = Color.argb(90, 255, 255, 255)
        warnaSeleksi = Color.argb(95, 0, 255, 221)
        warnaHandle = Color.parseColor("#00ffdd")

        warnaBarBg = Color.argb(245, 20, 24, 30)
        warnaTombolNormal = Color.argb(38, 255, 255, 255)
        warnaTombolTekan = Color.argb(95, 255, 255, 255)
        warnaTombolAktif = Color.parseColor("#00ffdd")
        warnaTeksAktif = Color.parseColor("#101418")
        warnaGarisBar = Color.argb(45, 255, 255, 255)

        imm = c.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        clipboard = c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        scroller = OverScroller(c)
        val vc = ViewConfiguration.get(c)
        touchSlop = vc.scaledTouchSlop
        minFlingVelocity = vc.scaledMinimumFlingVelocity
        maxFlingVelocity = vc.scaledMaximumFlingVelocity
        longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()

        jalurSekarang = "localHost $"
        fullText = ""
        posisiKursor = 0
        runListener = null
        rawInputListener = null

        riwayat = ArrayList()
        riwayatPerintah = ArrayList()
        inputAktif = true

        marginKiri = 20f
        barisY = 50f
        tinggiBaris = 40f
        paddingBawah = 20f
        batasRiwayat = 1000
        tinggiBarTombol = 40f * density

        isFocusable = true
        isFocusableInTouchMode = true
        
        // [BARU] Inisialisasi waktu mengetik
        lastTypingTime = System.currentTimeMillis()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalLayoutListener(pantauLayout)
        // [BARU] Mulai animasi kedip kursor saat view dilampirkan
        post(blinkRunnable)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(aksiLongPress)
        removeCallbacks(aksiUlangPanah)
        removeCallbacks(blinkRunnable) // [BARU] Hentikan animasi kedip
        tutupActionMode()
        if (viewTreeObserver.isAlive) {
            viewTreeObserver.removeOnGlobalLayoutListener(pantauLayout)
        }
        velocityTracker?.recycle()
        velocityTracker = null
        super.onDetachedFromWindow()
    }

    override fun onDraw(kertas: Canvas) {
        super.onDraw(kertas)
        tinggiKeyboard = hitungTinggiKeyboard()
        gambarBackground(kertas)
        gambarSemua(kertas)
    }

    private fun hitungTinggiKeyboard(): Float {
        if (height <= 0) return 0f
        getWindowVisibleDisplayFrame(areaTerlihat)
        getLocationInWindow(posisiWindow)
        val bawahView = posisiWindow[1] + height
        return maxOf(0, bawahView - areaTerlihat.bottom).toFloat()
    }

    private fun harusTampilkanBar(): Boolean {
        return selaluTampilkanBar || tinggiKeyboard > 0f
    }

    private fun gambarBackground(kertas: Canvas) {
        warna.color = warnaBackground
        kertas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), warna)
    }

    private fun gambarSemua(kertas: Canvas) {
        warna.textSize = 30f
        val lebarMax = (width - marginKiri * 2).coerceAtLeast(1f)
        val tinggiTerlihat = (height - tinggiKeyboard).coerceAtLeast(tinggiBaris + paddingBawah)
        val tampilBar = harusTampilkanBar()
        val tinggiAreaTeks = if (tampilBar) {
            (tinggiTerlihat - tinggiBarTombol).coerceAtLeast(tinggiBaris + paddingBawah)
        } else {
            tinggiTerlihat
        }
        tinggiAreaTeksSekarang = tinggiAreaTeks

        posisiKursor = posisiKursor.coerceIn(0, fullText.length)

        val semuaEntri = ArrayList<Entri>(riwayat.size + 1)
        semuaEntri.addAll(riwayat)
        val idPrompt = if (inputAktif) {
            semuaEntri.add(Entri("$jalurSekarang ", fullText, warnaTextGlobal))
            semuaEntri.size - 1
        } else {
            -1
        }

        val daftar = ArrayList<Pair<Entri, List<String>>>(semuaEntri.size)
        for (e in semuaEntri) {
            daftar.add(Pair(e, pecahBaris(e.prefix + e.isi, lebarMax)))
        }

        var barisTotal = 0
        for (d in daftar) barisTotal += d.second.size

        if (inputAktif && daftar.isNotEmpty() && posisiKursor == fullText.length) {
            val barisTerakhir = daftar.last().second.lastOrNull().orEmpty()
            if (marginKiri + warna.measureText(barisTerakhir) + 6f > width - marginKiri) {
                barisTotal += 1
            }
        }

        val tinggiKonten = barisY + barisTotal * tinggiBaris + paddingBawah
        maxScroll = maxOf(0f, tinggiKonten - tinggiAreaTeks)

        if (autoScrollBawah) {
            scrollYOffset = maxScroll
        } else {
            scrollYOffset = scrollYOffset.coerceIn(0f, maxScroll)
            if (scrollYOffset >= maxScroll - 5f) {
                autoScrollBawah = true
            }
        }

        daftarInfoBaris.clear()
        handleAwalX = -1f
        handleAwalY = -1f
        handleAkhirX = -1f
        handleAkhirY = -1f
        rectSeleksi.setEmpty()

        val selMin = minOf(seleksiAwal, seleksiAkhir)
        val selMax = maxOf(seleksiAwal, seleksiAkhir)
        val adaSeleksi = seleksiEntri >= 0 && selMin >= 0 && selMax > selMin

        kertas.save()
        kertas.clipRect(0f, 0f, width.toFloat(), tinggiAreaTeks)

        var y = barisY - scrollYOffset
        var xKursor = marginKiri
        var yKursor = y
        var ketemuKursor = false

        for (entriId in daftar.indices) {
            val d = daftar[entriId]
            val e = d.first
            val indeksTargetKursor = e.prefix.length + posisiKursor
            var indeks = 0

            for (b in d.second) {
                val startBaris = indeks
                val endBaris = indeks + b.length
                val posisiX = FloatArray(b.length + 1)
                var x = marginKiri

                for (i in b.indices) {
                    posisiX[i] = x
                    if (entriId == idPrompt && indeks == indeksTargetKursor) {
                        xKursor = x
                        yKursor = y
                        ketemuKursor = true
                    }
                    x += warna.measureText(b[i].toString())
                    indeks++
                }
                posisiX[b.length] = x

                if (entriId == idPrompt && !ketemuKursor && indeks == indeksTargetKursor) {
                    xKursor = x
                    yKursor = y
                    ketemuKursor = true
                }

                daftarInfoBaris.add(
                    InfoBaris(
                        entriId = entriId,
                        startIdx = startBaris,
                        endIdx = endBaris,
                        yBaseline = y,
                        posisiX = posisiX
                    )
                )

                val kelihatan = y > -tinggiBaris && y < tinggiAreaTeks + tinggiBaris

                // [BARU] Logika highlight untuk mode Pilih Semua (Multi-line)
                if (modePilihSemua) {
                    val topSel = y - tinggiBaris + 8f
                    val botSel = y + 8f
                    val x1 = marginKiri
                    val x2 = width - marginKiri

                    if (kelihatan) {
                        warna.color = warnaSeleksi
                        kertas.drawRect(x1, topSel, x2, botSel, warna)
                    }

                    if (rectSeleksi.isEmpty) {
                        rectSeleksi.set(x1.toInt(), topSel.toInt(), x2.toInt(), botSel.toInt())
                    } else {
                        rectSeleksi.union(x1.toInt(), topSel.toInt(), x2.toInt(), botSel.toInt())
                    }
                } 
                // Logika highlight seleksi biasa (single-line)
                else if (adaSeleksi && entriId == seleksiEntri) {
                    val s = maxOf(selMin, startBaris)
                    val endSel = minOf(selMax, endBaris)
                    if (s < endSel) {
                        val x1 = posisiX[s - startBaris]
                        val x2 = posisiX[endSel - startBaris]
                        val topSel = y - tinggiBaris + 8f
                        val botSel = y + 8f

                        if (kelihatan) {
                            warna.color = warnaSeleksi
                            kertas.drawRect(x1, topSel, x2, botSel, warna)
                        }

                        if (rectSeleksi.isEmpty) {
                            rectSeleksi.set(x1.toInt(), topSel.toInt(), x2.toInt(), botSel.toInt())
                        } else {
                            rectSeleksi.union(x1.toInt(), topSel.toInt(), x2.toInt(), botSel.toInt())
                        }
                    }

                    if (selMin in startBaris..endBaris) {
                        handleAwalX = posisiX[selMin - startBaris]
                        handleAwalY = y + 8f
                    }
                    if (selMax in startBaris..endBaris) {
                        handleAkhirX = posisiX[selMax - startBaris]
                        handleAkhirY = y + 8f
                    }
                }

                if (kelihatan) {
                    var idxTulis = startBaris
                    for (i in b.indices) {
                        warna.color = if (idxTulis < e.prefix.length) warnaTextFolder else e.warnaIsi
                        kertas.drawText(b[i].toString(), posisiX[i], y, warna)
                        idxTulis++
                    }
                }

                y += tinggiBaris
            }
        }

        // [BARU] Gambar kursor hanya jika isCursorVisible = true
        if (inputAktif && isCursorVisible) {
            if (!ketemuKursor) {
                yKursor = y - tinggiBaris
                xKursor = marginKiri
            }
            if (xKursor + 6f > width - marginKiri) {
                xKursor = marginKiri
                yKursor += tinggiBaris
            }

            warna.color = warnaKursor
            kertas.drawRect(
                xKursor,
                yKursor - tinggiBaris + 10f,
                xKursor + 4f,
                yKursor + 6f,
                warna
            )

            kursorRect.set(
                xKursor.toInt().coerceAtLeast(marginKiri.toInt()),
                (yKursor - tinggiBaris).toInt().coerceAtLeast(0),
                (xKursor + 40f).toInt().coerceAtMost(width),
                (yKursor + paddingBawah).toInt().coerceAtMost(tinggiAreaTeks.toInt())
            )
        }

        if (adaSeleksi || modePilihSemua) {
            gambarHandleSeleksi(kertas)
        }

        gambarScrollbar(kertas, tinggiKonten, tinggiAreaTeks)
        kertas.restore()

        if (tampilBar) {
            gambarBarTombol(kertas, tinggiAreaTeks, tinggiTerlihat)
        } else {
            rectBarTombol.setEmpty()
        }
    }

    private fun gambarBarTombol(kertas: Canvas, yTop: Float, yBottom: Float) {
        rectBarTombol.set(0f, yTop, width.toFloat(), yBottom)
        warna.color = warnaBarBg
        kertas.drawRect(rectBarTombol, warna)
        warna.color = warnaGarisBar
        kertas.drawRect(0f, yTop, width.toFloat(), yTop + 2f, warna)

        val jumlah = labelTombol.size
        val jarak = 6f
        val lebarSlot = (width - jarak * (jumlah + 1)) / jumlah
        val padVertikal = 6f
        val radius = 10f

        val fm = warnaBar.fontMetrics
        val offsetYText = (fm.ascent + fm.descent) / 2f

        for (i in 0 until jumlah) {
            val left = jarak + i * (lebarSlot + jarak)
            val right = left + lebarSlot
            val top = yTop + padVertikal
            val bottom = yBottom - padVertikal
            rectTombolItem.set(left, top, right, bottom)

            val aktifSticky = (i == BTN_CTRL && ctrlAktif) || (i == BTN_ALT && altAktif)
            val ditekan = i == indeksTombolDitekan

            warna.color = when {
                aktifSticky -> warnaTombolAktif
                ditekan -> warnaTombolTekan
                else -> warnaTombolNormal
            }
            kertas.drawRoundRect(rectTombolItem, radius, radius, warna)

            warnaBar.color = if (aktifSticky) warnaTeksAktif else warnaTextGlobal
            kertas.drawText(
                labelTombol[i],
                rectTombolItem.centerX(),
                rectTombolItem.centerY() - offsetYText,
                warnaBar
            )
        }
    }

    private fun gambarHandleSeleksi(kertas: Canvas) {
        // [BARU] Sembunyikan handle jika mode pilih semua aktif (karena tidak ada titik awal/akhir tunggal)
        if (modePilihSemua) return

        warna.color = warnaHandle
        if (handleAwalX >= 0f && handleAwalY > 0f && handleAwalY < tinggiAreaTeksSekarang + tinggiBaris) {
            kertas.drawRect(handleAwalX - 2f, handleAwalY - tinggiBaris, handleAwalX + 2f, handleAwalY, warna)
            kertas.drawCircle(handleAwalX, handleAwalY + radiusHandle, radiusHandle, warna)
        }
        if (handleAkhirX >= 0f && handleAkhirY > 0f && handleAkhirY < tinggiAreaTeksSekarang + tinggiBaris) {
            kertas.drawRect(handleAkhirX - 2f, handleAkhirY - tinggiBaris, handleAkhirX + 2f, handleAkhirY, warna)
            kertas.drawCircle(handleAkhirX, handleAkhirY + radiusHandle, radiusHandle, warna)
        }
    }

    private fun gambarScrollbar(kertas: Canvas, tinggiKonten: Float, tinggiAreaTeks: Float) {
        if (maxScroll <= 0f || tinggiKonten <= 0f) return
        val marginBar = 6f
        val lebarBar = 5f
        val areaTrack = (tinggiAreaTeks - marginBar * 2).coerceAtLeast(20f)
        val tinggiThumb = (areaTrack * (tinggiAreaTeks / tinggiKonten)).coerceIn(36f, areaTrack)
        val rasio = (scrollYOffset / maxScroll).coerceIn(0f, 1f)
        val topThumb = marginBar + rasio * (areaTrack - tinggiThumb)

        warna.color = warnaScrollbar
        kertas.drawRoundRect(
            width - marginBar - lebarBar,
            topThumb,
            width - marginBar,
            topThumb + tinggiThumb,
            lebarBar / 2f,
            lebarBar / 2f,
            warna
        )
    }

    private fun cariTombolBarDi(x: Float, y: Float): Int {
        if (rectBarTombol.isEmpty || !rectBarTombol.contains(x, y) || width <= 0) return -1
        val jumlah = labelTombol.size
        val idx = ((x / width) * jumlah).toInt()
        return idx.coerceIn(0, jumlah - 1)
    }

    private fun eksekusiTombolBar(idx: Int) {
        when (idx) {
            BTN_ESC -> kirimEsc()
            BTN_TAB -> kirimTab()
            BTN_CTRL -> toggleCtrl()
            BTN_ALT -> toggleAlt()
            BTN_KIRI -> kirimPanah(PANAH_KIRI)
            BTN_BAWAH -> kirimPanah(PANAH_BAWAH)
            BTN_ATAS -> kirimPanah(PANAH_ATAS)
            BTN_KANAN -> kirimPanah(PANAH_KANAN)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain()
        velocityTracker?.addMovement(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!scroller.isFinished) scroller.abortAnimation()
                xSentuhAwal = event.x
                ySentuhAwal = event.y
                ySentuhTerakhir = event.y
                sedangDrag = false
                sudahLongPress = false

                handleAktif = cekSentuhHandle(event.x, event.y)
                if (handleAktif != 0) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }

                val idxBar = cariTombolBarDi(event.x, event.y)
                if (idxBar >= 0) {
                    sedangTekanBar = true
                    indeksTombolDitekan = idxBar
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    if (idxBar in BTN_KIRI..BTN_KANAN) {
                        eksekusiTombolBar(idxBar)
                        postDelayed(aksiUlangPanah, 350L)
                    }
                    invalidate()
                    return true
                }

                postDelayed(aksiLongPress, longPressTimeout)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (sedangTekanBar) {
                    val idxBaru = cariTombolBarDi(event.x, event.y)
                    if (idxBaru != indeksTombolDitekan) {
                        indeksTombolDitekan = idxBaru
                        if (idxBaru !in BTN_KIRI..BTN_KANAN) removeCallbacks(aksiUlangPanah)
                        invalidate()
                    }
                    return true
                }

                if (handleAktif != 0) {
                    geserHandleSeleksi(event.x, event.y)
                    return true
                }

                val dx = abs(event.x - xSentuhAwal)
                val dyTotal = abs(event.y - ySentuhAwal)
                if (!sedangDrag && (dx > touchSlop || dyTotal > touchSlop)) {
                    removeCallbacks(aksiLongPress)
                    if (dyTotal > touchSlop && maxScroll > 0f) {
                        sedangDrag = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }

                if (sedangDrag) {
                    val dy = ySentuhTerakhir - event.y
                    scrollYOffset = (scrollYOffset + dy).coerceIn(0f, maxScroll)
                    autoScrollBawah = scrollYOffset >= maxScroll - 5f
                    invalidate()
                    actionMode?.invalidateContentRect()
                }
                ySentuhTerakhir = event.y
                return true
            }

            MotionEvent.ACTION_UP -> {
                removeCallbacks(aksiLongPress)

                if (sedangTekanBar) {
                    removeCallbacks(aksiUlangPanah)
                    if (indeksTombolDitekan in BTN_ESC..BTN_ALT) eksekusiTombolBar(indeksTombolDitekan)
                    sedangTekanBar = false
                    indeksTombolDitekan = -1
                    resetVelocityTracker()
                    invalidate()
                    return true
                }

                if (handleAktif != 0) {
                    handleAktif = 0
                    actionMode?.invalidateContentRect()
                    resetVelocityTracker()
                    return true
                }

                if (sedangDrag) {
                    velocityTracker?.computeCurrentVelocity(1000, maxFlingVelocity.toFloat())
                    val velY = velocityTracker?.yVelocity ?: 0f
                    if (abs(velY) > minFlingVelocity && maxScroll > 0f) {
                        scroller.fling(0, scrollYOffset.toInt(), 0, -velY.toInt(), 0, 0, 0, maxScroll.toInt())
                        postInvalidateOnAnimation()
                    }
                } else if (!sudahLongPress) {
                    val now = System.currentTimeMillis()
                    val lastTap = koordinatTapSebelumnya
                    
                    if (lastTap != null && 
                        (now - waktuTapSebelumnya) < DOUBLE_TAP_TIMEOUT &&
                        hypot(event.x - lastTap.first, event.y - lastTap.second) < DOUBLE_TAP_SLOP
                    ) {
                        tanganiDoubleTap(event.x, event.y)
                        waktuTapSebelumnya = 0L
                        koordinatTapSebelumnya = null
                    } else {
                        tanganiTap(event.x, event.y)
                        waktuTapSebelumnya = now
                        koordinatTapSebelumnya = Pair(event.x, event.y)
                    }
                }

                resetVelocityTracker()
                sedangDrag = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(aksiLongPress)
                removeCallbacks(aksiUlangPanah)
                sedangTekanBar = false
                indeksTombolDitekan = -1
                handleAktif = 0
                resetVelocityTracker()
                sedangDrag = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun cekSentuhHandle(x: Float, y: Float): Int {
        if (seleksiEntri < 0) return 0
        val jarakAwal = if (handleAwalX >= 0f) hypot(x - handleAwalX, y - (handleAwalY + radiusHandle)) else Float.MAX_VALUE
        val jarakAkhir = if (handleAkhirX >= 0f) hypot(x - handleAkhirX, y - (handleAkhirY + radiusHandle)) else Float.MAX_VALUE

        if (jarakAwal <= areaSentuhHandle && jarakAwal <= jarakAkhir) return 1
        if (jarakAkhir <= areaSentuhHandle) return 2
        return 0
    }

    private fun geserHandleSeleksi(x: Float, y: Float) {
        val target = cariKarakterDi(x, y - radiusHandle, khususEntri = seleksiEntri) ?: return
        val teksEntri = ambilTeksEntri(seleksiEntri)
        val indeksBaru = target.second.coerceIn(0, teksEntri.length)

        if (handleAktif == 1) {
            if (indeksBaru != seleksiAkhir) seleksiAwal = indeksBaru
        } else if (handleAktif == 2) {
            if (indeksBaru != seleksiAwal) seleksiAkhir = indeksBaru
        }
        invalidate()
    }

    private fun tanganiTap(x: Float, y: Float) {
        if (seleksiEntri >= 0 || actionMode != null || modePilihSemua) {
            hapusSeleksi()
        }

        if (inputAktif) {
            val idPrompt = riwayat.size
            val hasil = cariKarakterDi(x, y, khususEntri = idPrompt)
            if (hasil != null) {
                val panjangPrefix = "$jalurSekarang ".length
                posisiKursor = (hasil.second - panjangPrefix).coerceIn(0, fullText.length)
                resetKedipKursor() // [BARU] Reset kedip saat memindahkan kursor
                invalidate()
            }
        }
        performClick()
    }
    
    private fun tanganiDoubleTap(x: Float, y: Float) {
        val hasil = cariKarakterDi(x, y)
        if (hasil != null) {
            val (entriId, indeksKarakter) = hasil
            val teksEntri = ambilTeksEntri(entriId)
            val batasKata = cariBatasKata(teksEntri, indeksKarakter)

            if (batasKata != null) {
                seleksiEntri = entriId
                seleksiAwal = batasKata.first
                seleksiAkhir = batasKata.second
                
                if (inputAktif && entriId == riwayat.size) {
                    val panjangPrefix = "$jalurSekarang ".length
                    posisiKursor = (seleksiAkhir - panjangPrefix).coerceIn(0, fullText.length)
                }
                resetKedipKursor() // [BARU]
                invalidate()
                tampilkanMenuClipboard()
            }
        }
    }

    private fun tanganiLongPress(x: Float, y: Float) {
        val hasil = cariKarakterDi(x, y)
        if (hasil != null) {
            val (entriId, indeksKarakter) = hasil
            val teksEntri = ambilTeksEntri(entriId)
            val batasKata = cariBatasKata(teksEntri, indeksKarakter)

            if (batasKata != null) {
                seleksiEntri = entriId
                seleksiAwal = batasKata.first
                seleksiAkhir = batasKata.second

                if (inputAktif && entriId == riwayat.size) {
                    val panjangPrefix = "$jalurSekarang ".length
                    posisiKursor = (seleksiAkhir - panjangPrefix).coerceIn(0, fullText.length)
                }
                resetKedipKursor() // [BARU]
                invalidate()
                tampilkanMenuClipboard()
                return
            }
        }

        hapusSeleksi()
        if (inputAktif) {
            val hasilPrompt = cariKarakterDi(x, y, khususEntri = riwayat.size)
            if (hasilPrompt != null) {
                val panjangPrefix = "$jalurSekarang ".length
                posisiKursor = (hasilPrompt.second - panjangPrefix).coerceIn(0, fullText.length)
                resetKedipKursor() // [BARU]
                invalidate()
            }
        }
        if (adaTeksClipboard() || (inputAktif && fullText.isNotEmpty())) {
            tampilkanMenuClipboard()
        }
    }

    private fun cariBatasKata(teks: String, indeks: Int): Pair<Int, Int>? {
        if (teks.isEmpty() || indeks < 0 || indeks >= teks.length) return null
        var idx = indeks
        
        if (teks[idx].isWhitespace()) {
            while (idx > 0 && teks[idx].isWhitespace()) idx--
            if (teks[idx].isWhitespace()) return null
        }

        var awal = idx
        while (awal > 0 && !teks[awal - 1].isWhitespace()) awal--

        var akhir = idx + 1
        while (akhir < teks.length && !teks[akhir].isWhitespace()) akhir++

        return if (akhir > awal) Pair(awal, akhir) else null
    }

    private fun cariKarakterDi(x: Float, y: Float, khususEntri: Int? = null): Pair<Int, Int>? {
        if (daftarInfoBaris.isEmpty()) return null

        var barisTerpilih: InfoBaris? = null
        var jarakVertikalMin = Float.MAX_VALUE

        for (b in daftarInfoBaris) {
            if (khususEntri != null && b.entriId != khususEntri) continue
            val top = b.yBaseline - tinggiBaris + 6f
            val bottom = b.yBaseline + 10f

            if (y in top..bottom) {
                barisTerpilih = b
                break
            }

            val tengahY = (top + bottom) / 2f
            val jarak = abs(y - tengahY)
            if (jarak < jarakVertikalMin) {
                jarakVertikalMin = jarak
                barisTerpilih = b
            }
        }

        if (khususEntri != null && barisTerpilih != null) {
            val top = barisTerpilih.yBaseline - tinggiBaris - 12f
            val bottom = barisTerpilih.yBaseline + paddingBawah + 12f
            if (y !in top..bottom) return null
        }

        val baris = barisTerpilih ?: return null
        val panjangBaris = baris.endIdx - baris.startIdx
        if (panjangBaris <= 0) return Pair(baris.entriId, baris.startIdx)

        for (i in 0 until panjangBaris) {
            val xKiri = baris.posisiX[i]
            val xKanan = baris.posisiX[i + 1]
            val tengahX = (xKiri + xKanan) / 2f
            if (x <= tengahX) {
                return Pair(baris.entriId, baris.startIdx + i)
            }
        }
        return Pair(baris.entriId, baris.endIdx)
    }

    private fun ambilTeksEntri(entriId: Int): String {
        if (entriId in riwayat.indices) {
            val e = riwayat[entriId]
            return e.prefix + e.isi
        }
        if (inputAktif && entriId == riwayat.size) {
            return "$jalurSekarang $fullText"
        }
        return ""
    }

    private fun ambilTeksTerseleksi(): String {
        // [BARU] Jika mode pilih semua aktif, gabungkan SEMUA teks
        if (modePilihSemua) {
            val sb = StringBuilder()
            for (e in riwayat) {
                sb.append(e.prefix).append(e.isi).append("\n")
            }
            if (inputAktif) {
                sb.append(jalurSekarang).append(" ").append(fullText)
            }
            return sb.toString()
        }

        // Fallback ke seleksi single-line biasa
        if (seleksiEntri < 0) return ""
        try {
            val teksEntri = ambilTeksEntri(seleksiEntri)
            if (teksEntri.isEmpty()) return ""
            val s = minOf(seleksiAwal, seleksiAkhir).coerceIn(0, teksEntri.length)
            val e = maxOf(seleksiAwal, seleksiAkhir).coerceIn(0, teksEntri.length)
            return if (e > s) teksEntri.substring(s, e) else ""
        } catch (ex: Exception) {
            return ""
        }
    }

    private fun tampilkanMenuClipboard() {
        tutupActionMode()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                actionMode = startActionMode(callbackClipboard, ActionMode.TYPE_FLOATING)
            } else {
                actionMode = startActionMode(callbackClipboard)
            }
        } catch (e: IllegalStateException) {
            // Ignore
        }
    }

    private fun tutupActionMode() {
        try {
            actionMode?.finish()
        } catch (e: Exception) {
            // Ignore
        } finally {
            actionMode = null
        }
    }

    private fun hapusSeleksi() {
        seleksiEntri = -1
        seleksiAwal = -1
        seleksiAkhir = -1
        handleAktif = 0
        modePilihSemua = false // [BARU] Reset mode pilih semua
        rectSeleksi.setEmpty()
        tutupActionMode()
        invalidate()
    }

    private fun salinTeks(teks: String) {
        if (teks.isEmpty()) return
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("terminal", teks))
        } catch (e: Exception) {
            // Ignore
        }
    }

    private fun adaTeksClipboard(): Boolean {
        try {
            if (!clipboard.hasPrimaryClip()) return false
            val item = clipboard.primaryClip?.getItemAt(0) ?: return false
            return !item.coerceToText(context).isNullOrEmpty()
        } catch (e: Exception) {
            return false
        }
    }

    private fun ambilTeksClipboard(): String? {
        try {
            if (!clipboard.hasPrimaryClip()) return null
            val item = clipboard.primaryClip?.getItemAt(0) ?: return null
            return item.coerceToText(context)?.toString()
        } catch (e: Exception) {
            return null
        }
    }

    private fun tempelDariClipboard() {
        if (!inputAktif) return
        val teksClip = ambilTeksClipboard() ?: return
        val bersih = teksClip.replace("\r\n", "\n").replace("\r", "\n")

        hapusSeleksi() // [BARU] Hapus seleksi sebelum menempel
        
        val idPrompt = riwayat.size
        val panjangPrefix = "$jalurSekarang ".length

        // Logika tempel sederhana di posisi kursor
        posisiKursor = posisiKursor.coerceIn(0, fullText.length)
        fullText = fullText.substring(0, posisiKursor) + bersih + fullText.substring(posisiKursor)
        posisiKursor += bersih.length
        autoScrollBawah = true
        resetKedipKursor() // [BARU]
        invalidate()
    }

    // [BARU] Fungsi Pilih Semua yang sebenarnya
    private fun pilihSemuaBaris() {
        modePilihSemua = true
        seleksiEntri = -1 // Nonaktifkan seleksi single-line
        
        if (inputAktif) {
            posisiKursor = fullText.length
        }
        
        resetKedipKursor() // Pastikan kursor terlihat
        invalidate()
        actionMode?.invalidate()
        actionMode?.invalidateContentRect()
        
        // Langsung salin ke clipboard agar user tahu aksi berhasil
        salinTeks(ambilTeksTerseleksi())
    }

    private val callbackClipboard = object : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            val teks = ambilTeksTerseleksi()
            if (teks.isNotEmpty()) {
                menu.add(0, MENU_SALIN, 1, android.R.string.copy)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            }
            if (inputAktif && adaTeksClipboard()) {
                menu.add(0, MENU_TEMPEL, 2, android.R.string.paste)
                    .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
            }
            menu.add(0, MENU_PILIH_SEMUA, 3, android.R.string.selectAll)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            menu.clear()
            return onCreateActionMode(mode, menu)
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            return when (item.itemId) {
                MENU_SALIN -> {
                    salinTeks(ambilTeksTerseleksi())
                    hapusSeleksi()
                    true
                }
                MENU_TEMPEL -> {
                    tempelDariClipboard()
                    true
                }
                MENU_PILIH_SEMUA -> {
                    pilihSemuaBaris()
                    true
                }
                else -> false
            }
        }

        override fun onDestroyActionMode(mode: ActionMode) {
            actionMode = null
            if (seleksiEntri >= 0 || modePilihSemua) {
                seleksiEntri = -1
                seleksiAwal = -1
                seleksiAkhir = -1
                handleAktif = 0
                modePilihSemua = false
                rectSeleksi.setEmpty()
                invalidate()
            }
        }

        override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
            if (!rectSeleksi.isEmpty) {
                outRect.set(rectSeleksi)
            } else if (!kursorRect.isEmpty) {
                outRect.set(kursorRect)
            } else {
                outRect.set(0, 0, width, tinggiBaris.toInt())
            }
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        tampilkanKeyboard()
        return true
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollYOffset = scroller.currY.toFloat().coerceIn(0f, maxScroll)
            if (scrollYOffset >= maxScroll - 5f) {
                autoScrollBawah = true
            }
            postInvalidateOnAnimation()
        }
    }

    private fun resetVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }

    private fun pecahBaris(teks: String, lebarMax: Float): List<String> {
        val hasil = ArrayList<String>()
        var sisa = teks
        warna.textSize = 30f

        while (sisa.isNotEmpty()) {
            val muat = warna.breakText(sisa, true, lebarMax, null)
            if (muat <= 0) break
            hasil.add(sisa.substring(0, muat))
            sisa = sisa.substring(muat)
        }
        if (hasil.isEmpty()) hasil.add("")
        return hasil
    }

    private fun tampilkanKeyboard() {
        autoScrollBawah = true
        scroller.abortAnimation()
        requestFocus()
        invalidate()
        post {
            imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    override fun getFocusedRect(r: Rect) {
        if (!kursorRect.isEmpty) {
            r.set(kursorRect)
        } else {
            super.getFocusedRect(r)
        }
    }

    fun setDir(terima: String) {
        post {
            jalurSekarang = terima
            invalidate()
        }
    }

    fun onRunTerminalListener(aksi: (String) -> Unit) {
        runListener = aksi
    }

    fun onRawInputListener(aksi: (String) -> Unit) {
        rawInputListener = aksi
    }

    fun setSelaluTampilkanBar(selalu: Boolean) {
        post {
            selaluTampilkanBar = selalu
            invalidate()
        }
    }

    fun toggleCtrl() {
        ctrlAktif = !ctrlAktif
        invalidate()
    }

    fun toggleAlt() {
        altAktif = !altAktif
        invalidate()
    }

    fun kirimTab() {
        rawInputListener?.invoke("\t")
        if (inputAktif && rawInputListener == null) {
            sisipkanKePrompt("    ")
        }
    }

    fun kirimEsc() {
        if (seleksiEntri >= 0 || modePilihSemua) hapusSeleksi()
        if (ctrlAktif || altAktif) {
            ctrlAktif = false
            altAktif = false
            invalidate()
        }
        rawInputListener?.invoke("\u001B")
    }

    fun kirimPanah(arah: Int) {
        when (arah) {
            PANAH_KIRI -> {
                rawInputListener?.invoke("\u001B[D")
                if (inputAktif && posisiKursor > 0) {
                    posisiKursor--
                    autoScrollBawah = true
                    resetKedipKursor() // [BARU]
                    invalidate()
                }
            }
            PANAH_KANAN -> {
                rawInputListener?.invoke("\u001B[C")
                if (inputAktif && posisiKursor < fullText.length) {
                    posisiKursor++
                    autoScrollBawah = true
                    resetKedipKursor() // [BARU]
                    invalidate()
                }
            }
            PANAH_ATAS -> {
                rawInputListener?.invoke("\u001B[A")
                if (inputAktif) navigasiRiwayatPerintah(-1)
            }
            PANAH_BAWAH -> {
                rawInputListener?.invoke("\u001B[B")
                if (inputAktif) navigasiRiwayatPerintah(1)
            }
        }
    }

    fun append(terima: String, error: Boolean = false) {
        post {
            val w = if (error) warnaError else warnaTextGlobal
            for (baris in terima.replace("\r", "").split("\n")) {
                riwayat.add(Entri("", baris, w))
            }
            while (riwayat.size > batasRiwayat) riwayat.removeAt(0)
            invalidate()
        }
    }

    fun clearAll() {
        post {
            hapusSeleksi()
            riwayat.clear()
            fullText = ""
            posisiKursor = 0
            scrollYOffset = 0f
            autoScrollBawah = true
            scroller.abortAnimation()
            invalidate()
        }
    }

    fun setInputAktif(aktif: Boolean) {
        post {
            inputAktif = aktif
            if (aktif) autoScrollBawah = true
            invalidate()
        }
    }

    fun scrollToBottom() {
        post {
            autoScrollBawah = true
            scroller.abortAnimation()
            invalidate()
        }
    }

    private fun navigasiRiwayatPerintah(arah: Int) {
        if (riwayatPerintah.isEmpty()) return

        if (arah < 0) {
            if (indeksRiwayatPerintah == -1) {
                drafPerintah = fullText
                indeksRiwayatPerintah = riwayatPerintah.size - 1
            } else if (indeksRiwayatPerintah > 0) {
                indeksRiwayatPerintah--
            }
            fullText = riwayatPerintah[indeksRiwayatPerintah]
            posisiKursor = fullText.length
            autoScrollBawah = true
            resetKedipKursor() // [BARU]
            invalidate()
        } else if (arah > 0 && indeksRiwayatPerintah != -1) {
            if (indeksRiwayatPerintah < riwayatPerintah.size - 1) {
                indeksRiwayatPerintah++
                fullText = riwayatPerintah[indeksRiwayatPerintah]
            } else {
                indeksRiwayatPerintah = -1
                fullText = drafPerintah
            }
            posisiKursor = fullText.length
            autoScrollBawah = true
            resetKedipKursor() // [BARU]
            invalidate()
        }
    }

    private fun konversiKarakterCtrl(ch: Char): String? {
        val upper = ch.uppercaseChar()
        return when (upper) {
            in 'A'..'Z' -> (upper.code - 64).toChar().toString()
            '@', ' ' -> "\u0000"
            '[' -> "\u001B"
            '\\' -> "\u001C"
            ']' -> "\u001D"
            '^' -> "\u001E"
            '_' -> "\u001F"
            '?' -> "\u007F"
            else -> null
        }
    }

    private fun tanganiKombinasiModifier(ch: Char): Boolean {
        val pakaiCtrl = ctrlAktif
        val pakaiAlt = altAktif
        if (!pakaiCtrl && !pakaiAlt) return false

        ctrlAktif = false
        altAktif = false
        invalidate()

        if (pakaiCtrl) {
            val kodeCtrl = konversiKarakterCtrl(ch)
            if (kodeCtrl != null) {
                val payload = if (pakaiAlt) "\u001B$kodeCtrl" else kodeCtrl
                rawInputListener?.invoke(payload)
                terapkanAksiCtrlLokal(ch.uppercaseChar())
                return true
            }
        }

        if (pakaiAlt) {
            rawInputListener?.invoke("\u001B$ch")
            terapkanAksiAltLokal(ch.lowercaseChar())
            return true
        }

        return false
    }

    private fun terapkanAksiCtrlLokal(hurufBesar: Char) {
        when (hurufBesar) {
            'C' -> {
                if (inputAktif) {
                    riwayat.add(Entri("$jalurSekarang ", "$fullText^C", warnaTextGlobal))
                    fullText = ""
                    posisiKursor = 0
                    indeksRiwayatPerintah = -1
                    autoScrollBawah = true
                    invalidate()
                }
            }
            'L' -> {
                if (rawInputListener == null) clearAll()
            }
            'U' -> {
                if (inputAktif && posisiKursor > 0) {
                    fullText = fullText.substring(posisiKursor)
                    posisiKursor = 0
                    invalidate()
                }
            }
            'A' -> {
                if (inputAktif) {
                    posisiKursor = 0
                    invalidate()
                }
            }
            'E' -> {
                if (inputAktif) {
                    posisiKursor = fullText.length
                    invalidate()
                }
            }
        }
    }

    private fun terapkanAksiAltLokal(hurufKecil: Char) {
        if (!inputAktif) return
        when (hurufKecil) {
            'b' -> {
                var idx = posisiKursor
                while (idx > 0 && fullText[idx - 1].isWhitespace()) idx--
                while (idx > 0 && !fullText[idx - 1].isWhitespace()) idx--
                posisiKursor = idx
                invalidate()
            }
            'f' -> {
                var idx = posisiKursor
                while (idx < fullText.length && fullText[idx].isWhitespace()) idx++
                while (idx < fullText.length && !fullText[idx].isWhitespace()) idx++
                posisiKursor = idx
                invalidate()
            }
        }
    }

    private fun jalankan() {
        if (!inputAktif) return

        hapusSeleksi()
        val cmd = fullText
        riwayat.add(Entri("$jalurSekarang ", cmd, warnaTextGlobal))
        if (cmd.isNotBlank()) {
            if (riwayatPerintah.lastOrNull() != cmd) {
                riwayatPerintah.add(cmd)
            }
            if (riwayatPerintah.size > 200) riwayatPerintah.removeAt(0)
        }
        fullText = ""
        posisiKursor = 0
        indeksRiwayatPerintah = -1
        drafPerintah = ""
        autoScrollBawah = true
        scroller.abortAnimation()
        invalidate()

        if (cmd.isNotBlank()) runListener?.invoke(cmd)
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_FULLSCREEN
        return Koneksi()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.isCtrlPressed && event.unicodeChar != 0) {
            ctrlAktif = true
            if (event.isAltPressed) altAktif = true
            if (tanganiKombinasiModifier(event.unicodeChar.toChar())) return true
        }

        when (keyCode) {
            KeyEvent.KEYCODE_ENTER -> { jalankan(); return true }
            KeyEvent.KEYCODE_DEL -> { hapusTeks(1); return true }
            KeyEvent.KEYCODE_TAB -> { kirimTab(); return true }
            KeyEvent.KEYCODE_ESCAPE -> { kirimEsc(); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { kirimPanah(PANAH_KIRI); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { kirimPanah(PANAH_KANAN); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { kirimPanah(PANAH_ATAS); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { kirimPanah(PANAH_BAWAH); return true }
            KeyEvent.KEYCODE_MOVE_HOME -> {
                if (inputAktif) { posisiKursor = 0; resetKedipKursor(); invalidate() }
                return true
            }
            KeyEvent.KEYCODE_MOVE_END -> {
                if (inputAktif) { posisiKursor = fullText.length; resetKedipKursor(); invalidate() }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun sisipkanKePrompt(t: CharSequence) {
        if (seleksiEntri >= 0 || modePilihSemua) hapusSeleksi()
        posisiKursor = posisiKursor.coerceIn(0, fullText.length)
        fullText = fullText.substring(0, posisiKursor) + t + fullText.substring(posisiKursor)
        posisiKursor += t.length
        autoScrollBawah = true
        scroller.abortAnimation()
        resetKedipKursor() // [BARU]
        invalidate()
    }

    private fun tambahTeks(t: CharSequence) {
        if (t.isEmpty()) return

        if (ctrlAktif || altAktif) {
            val sisa = if (t.length > 1) t.subSequence(1, t.length) else ""
            tanganiKombinasiModifier(t[0])
            if (sisa.isNotEmpty() && inputAktif) {
                sisipkanKePrompt(sisa)
            }
            return
        }

        if (!inputAktif) return
        sisipkanKePrompt(t)
    }

    private fun hapusTeks(jumlah: Int) {
        if (!inputAktif) return
        if (seleksiEntri >= 0 || modePilihSemua) hapusSeleksi()

        posisiKursor = posisiKursor.coerceIn(0, fullText.length)
        if (posisiKursor <= 0) return

        val hapusSebanyak = minOf(jumlah, posisiKursor)
        val batasHapus = posisiKursor - hapusSebanyak
        fullText = fullText.substring(0, batasHapus) + fullText.substring(posisiKursor)
        posisiKursor = batasHapus
        autoScrollBawah = true
        scroller.abortAnimation()
        resetKedipKursor() // [BARU]
        invalidate()
    }

    // [BARU] Fungsi untuk mereset timer kedip kursor saat ada interaksi pengetikan
    private fun resetKedipKursor() {
        lastTypingTime = System.currentTimeMillis()
        isCursorVisible = true
    }

    private inner class Koneksi : BaseInputConnection(this, false) {
        override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
            tambahTeks(text)
            return true
        }

        override fun deleteSurroundingText(before: Int, after: Int): Boolean {
            hapusTeks(maxOf(before, 1))
            return true
        }

        override fun performEditorAction(actionCode: Int): Boolean {
            jalankan()
            return true
        }
    }
}