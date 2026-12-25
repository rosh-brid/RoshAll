package lib.widget

import lib.R
import lib.view.IconFile

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.widget.OverScroller

import androidx.documentfile.provider.DocumentFile

import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class FolderView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val style = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
    }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rectBaris = RectF()

    private var colorBg = context.getColor(R.color.bg)
    private var colorText = context.getColor(R.color.text)
    private var colorMark = context.getColor(R.color.color_main)
    private var colorSelection = Color.argb(56, 80, 140, 255)
    private var colorConnector = Color.argb(72, 160, 160, 160)
    private var colorError = Color.parseColor("#E57373")

    private var ukuranText = 30f
    private val jarakX = 22f
    private val jarakY get() = ukuranText + 22f

    private val mainHandler = Handler(Looper.getMainLooper())
    private var executor: ExecutorService = createExecutor()
    private val scroller = OverScroller(context)

    // SnackBar dipakai sebagai "stempel": tidak dipasang ke layout,
    // hanya digambar di canvas ini
    private val snack = SnackBar(context)

    private var isAttached = false
    private val rootGeneration = AtomicInteger(0)

    // Multi-selection opsional (tetap menjaga kontrak callback Uri)
    private val selectedUris = linkedSetOf<Uri>()
    var multiSelectEnabled: Boolean = true

    // Data tree. Nama & tipe disimpan supaya onDraw tidak query SAF terus
    private class TreeItem(
        val document: DocumentFile,
        val uri: Uri,
        val depth: Int,
        val isDir: Boolean,
        var nama: String
    ) {
        val children = mutableListOf<TreeItem>()
        var expanded = false
        var expandProgress = 0f
        var loaded = false
        var loading = false
        var errorMessage: String? = null
        val versi = AtomicInteger(0)
        var ikon: Drawable? = null
        var animator: ValueAnimator? = null
    }

    private var root: TreeItem? = null

    // Cache daftar terlihat & lebar konten
    private val visibleCache = mutableListOf<TreeItem>()
    private var visibleCacheDirty = true
    private var maxContentWidth = 0f
    private var contentWidthDirty = true

    // Cache drawable ikon standar
    private val folderClosedDrawable: Drawable? by lazy {
        runCatching { context.getDrawable(R.drawable.folder) }.getOrNull()
    }
    private val folderOpenDrawable: Drawable? by lazy {
        val resId = context.resources.getIdentifier("folder_open", "drawable", context.packageName)
        if (resId != 0) runCatching { context.getDrawable(resId) }.getOrNull() else folderClosedDrawable
    }
    private val iconDrawableCache = HashMap<Int, Drawable?>()

    // Callback publik (kontrak dipertahankan)
    private var aksiFile: ((Uri) -> Unit)? = null
    private var aksiNull: (() -> Unit)? = null
    private var aksiLong: ((Uri) -> Unit)? = null

    init {
        isClickable = true
        isLongClickable = true
        ukurSnack()
    }

    private fun createExecutor(): ExecutorService =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "FolderView-IO").apply { isDaemon = true }
        }

    private fun ukurSnack() {
        val w = (ukuranText * 0.95f).toInt().coerceAtLeast(12)
        val h = (ukuranText * 0.72f).toInt().coerceAtLeast(10)
        snack.measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        )
        snack.layout(0, 0, w, h)
    }

    private fun invalidateTreeCache() {
        visibleCacheDirty = true
        contentWidthDirty = true
    }

    private fun ensureVisibleCache(): List<TreeItem> {
        if (!visibleCacheDirty) return visibleCache
        visibleCache.clear()

        fun kumpulkan(item: TreeItem) {
            visibleCache.add(item)
            if (item.expanded || item.expandProgress > 0.01f) {
                for (child in item.children) {
                    kumpulkan(child)
                }
            }
        }

        root?.let { kumpulkan(it) }
        visibleCacheDirty = false
        return visibleCache
    }

    private fun ensureMaxContentWidth(): Float {
        if (!contentWidthDirty) return maxContentWidth
        style.textSize = ukuranText
        var maxW = width.toFloat()
        for (item in ensureVisibleCache()) {
            val indent = jarakX + item.depth * 28f
            val textW = style.measureText(item.nama)
            val totalW = indent + 30f + ukuranText + 16f + textW + 32f
            if (totalW > maxW) maxW = totalW
        }
        maxContentWidth = maxW
        contentWidthDirty = false
        return maxContentWidth
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isAttached = true
        if (executor.isShutdown || executor.isTerminated) {
            executor = createExecutor()
        }
    }

    override fun onDetachedFromWindow() {
        isAttached = false
        mainHandler.removeCallbacksAndMessages(null)
        clearAllAnimators()
        scroller.forceFinished(true)
        executor.shutdownNow()
        super.onDetachedFromWindow()
    }

    private fun clearAllAnimators() {
        fun stop(item: TreeItem) {
            item.animator?.cancel()
            item.animator = null
            item.children.forEach { stop(it) }
        }
        root?.let { stop(it) }
    }

    override fun onDraw(kertas: Canvas) {
        super.onDraw(kertas)
        kertas.drawColor(colorBg)

        val currentRoot = root
        if (currentRoot == null) {
            gambarKosong(kertas)
            return
        }

        val items = ensureVisibleCache()
        if (items.isEmpty()) {
            gambarKosong(kertas)
            return
        }

        val rowHeight = jarakY
        val firstVisible = ((scrollY / rowHeight).toInt() - 1).coerceAtLeast(0)
        val lastVisible = ((scrollY + height) / rowHeight).toInt() + 1

        var adaLoading = false
        var adaAnimasi = false

        // Gambar connector vertikal untuk baris terlihat
        gambarConnectors(kertas, items, firstVisible, lastVisible.coerceAtMost(items.lastIndex))

        for (index in firstVisible..lastVisible.coerceAtMost(items.lastIndex)) {
            val item = items[index]
            val top = index * rowHeight
            val bottom = top + rowHeight
            if (bottom < scrollY || top > scrollY + height) continue

            // Background seleksi
            if (selectedUris.contains(item.uri)) {
                highlightPaint.color = colorSelection
                rectBaris.set(0f, top, maxOf(width.toFloat(), ensureMaxContentWidth()), bottom)
                kertas.drawRect(rectBaris, highlightPaint)
            }

            gambarBaris(kertas, item, top, bottom)

            if (item.loading) adaLoading = true
            if (item.animator?.isRunning == true) adaAnimasi = true
        }

        if (adaLoading || adaAnimasi) {
            postInvalidateOnAnimation()
        }
    }

    private fun gambarKosong(kertas: Canvas) {
        style.color = colorText
        style.textSize = ukuranText
        style.textAlign = Paint.Align.CENTER

        val y = height / 2f - (style.ascent() + style.descent()) / 2f
        kertas.drawText("No file selected", width / 2f, y, style)
    }

    private fun gambarConnectors(kertas: Canvas, items: List<TreeItem>, startIdx: Int, endIdx: Int) {
        linePaint.color = colorConnector
        val rowHeight = jarakY
        for (i in startIdx..endIdx) {
            val item = items[i]
            if (item.depth <= 0) continue
            val top = i * rowHeight
            val bottom = top + rowHeight
            for (d in 1..item.depth) {
                val x = jarakX + (d - 1) * 28f + 8f
                kertas.drawLine(x, top, x, bottom, linePaint)
            }
        }
    }

    private fun gambarBaris(kertas: Canvas, item: TreeItem, top: Float, bottom: Float) {
        val x = jarakX + item.depth * 28f
        val ikonX = x + 30f
        val baseline = top + rowBaselineOffset()

        style.textSize = ukuranText
        style.textAlign = Paint.Align.LEFT

        // Indikator loading / expand-collapse
        if (item.loading) {
            snack.setProgress((SystemClock.uptimeMillis() % 1800L) / 1800f)
            kertas.save()
            kertas.translate(x - 4f, baseline - ukuranText * 0.85f)
            snack.draw(kertas)
            kertas.restore()
        } else if (item.isDir) {
            style.color = colorMark
            val chevron = if (item.expanded) "v" else ">"
            kertas.drawText(chevron, x, baseline, style)
        }

        // Ikon (ter-cache, membedakan folder terbuka & tertutup)
        val drawable = ambilDrawable(item)
        if (drawable != null) {
            val iconTop = (baseline - ukuranText * 0.86f).toInt()
            val iconBottom = (baseline + ukuranText * 0.14f).toInt()
            drawable.setBounds(
                ikonX.toInt(),
                iconTop,
                (ikonX + ukuranText).toInt(),
                iconBottom
            )
            drawable.draw(kertas)
        }

        val label = if (item.errorMessage != null) "${item.nama} (retry)" else item.nama
        style.color = if (item.errorMessage != null) colorError else colorText
        kertas.drawText(label, ikonX + ukuranText + 12f, baseline, style)

        // Garis pemisah tipis opsional di bawah baris aktif/terpilih
        if (selectedUris.contains(item.uri)) {
            linePaint.color = colorMark
            kertas.drawLine(x, bottom - 1f, ikonX + ukuranText + 12f + style.measureText(label), bottom - 1f, linePaint)
        }
    }

    private fun rowBaselineOffset(): Float {
        style.textSize = ukuranText
        val metrics = style.fontMetrics
        return jarakY / 2f - (metrics.ascent + metrics.descent) / 2f
    }

    private fun ambilDrawable(item: TreeItem): Drawable? {
        if (item.isDir) {
            return if (item.expanded) folderOpenDrawable else folderClosedDrawable
        }
        item.ikon?.let { return it }

        val activity = context as? Activity
        val resId = if (activity != null) {
            runCatching { IconFile(activity).apply { setUri(item.uri) }.getSource() }.getOrDefault(0)
        } else {
            0
        }

        val drawable = if (resId != 0) {
            iconDrawableCache.getOrPut(resId) {
                runCatching { context.getDrawable(resId) }.getOrNull()
            }
        } else {
            null
        }
        item.ikon = drawable
        return drawable
    }

    private fun animateExpand(item: TreeItem, targetExpanded: Boolean) {
        item.animator?.cancel()
        val startVal = item.expandProgress
        val endVal = if (targetExpanded) 1f else 0f
        if (startVal == endVal) {
            invalidateTreeCache()
            invalidate()
            return
        }

        item.animator = ValueAnimator.ofFloat(startVal, endVal).apply {
            duration = 160L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                if (!isAttached) return@addUpdateListener
                item.expandProgress = anim.animatedValue as Float
                invalidateTreeCache()
                clampScrollPosition()
                invalidate()
            }
            start()
        }
    }

    // Load children di background dengan versi pembatalan
    private fun muatFolder(item: TreeItem, force: Boolean = false) {
        if (!force && (item.loaded || item.loading)) return

        val gen = rootGeneration.get()
        val versi = item.versi.incrementAndGet()
        item.loading = true
        item.errorMessage = null
        invalidate()

        val targetExecutor = executor
        if (targetExecutor.isShutdown || targetExecutor.isTerminated) return

        targetExecutor.execute {
            val hasil = runCatching {
                val files = item.document.listFiles()
                files.map { child ->
                    TreeItem(
                        document = child,
                        uri = child.uri,
                        depth = item.depth + 1,
                        isDir = child.isDirectory,
                        nama = child.name ?: "Unknown"
                    )
                }.sortedWith(
                    compareBy<TreeItem>({ !it.isDir }, { it.nama.lowercase() })
                )
            }

            mainHandler.post {
                if (!isAttached || gen != rootGeneration.get() || versi != item.versi.get()) {
                    return@post
                }

                item.loading = false

                hasil.onSuccess { list ->
                    item.children.clear()
                    item.children.addAll(list)
                    item.loaded = true
                    item.errorMessage = null
                }.onFailure { err ->
                    item.loaded = false
                    item.errorMessage = err.message ?: "Failed to load"
                    item.expanded = false
                    animateExpand(item, false)
                }

                invalidateTreeCache()
                clampScrollPosition()
                invalidate()
            }
        }
    }

    private fun toggleFolder(item: TreeItem) {
        if (item.errorMessage != null) {
            item.expanded = true
            animateExpand(item, true)
            muatFolder(item, force = true)
            return
        }

        item.expanded = !item.expanded
        animateExpand(item, item.expanded)
        if (item.expanded) {
            muatFolder(item)
        }
        invalidateTreeCache()
        clampScrollPosition()
        invalidate()
    }

    // Scroll helpers
    private fun batasScrollY(): Int =
        (ensureVisibleCache().size * jarakY + 12f - height).toInt().coerceAtLeast(0)

    private fun batasScrollX(): Int =
        (ensureMaxContentWidth() - width).toInt().coerceAtLeast(0)

    private fun clampScrollPosition() {
        val clampedY = scrollY.coerceIn(0, batasScrollY())
        val clampedX = scrollX.coerceIn(0, batasScrollX())
        if (clampedX != scrollX || clampedY != scrollY) {
            scrollTo(clampedX, clampedY)
        }
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(
                scroller.currX.coerceIn(0, batasScrollX()),
                scroller.currY.coerceIn(0, batasScrollY())
            )
            postInvalidateOnAnimation()
        }
    }

    // Touch
    private fun itemDi(event: MotionEvent): TreeItem? {
        val index = ((event.y + scrollY) / jarakY).toInt()
        if (index < 0) return null
        return ensureVisibleCache().getOrNull(index)
    }

    private fun updateSelectionOnTap(uri: Uri) {
        if (!multiSelectEnabled) {
            selectedUris.clear()
            selectedUris.add(uri)
        } else if (selectedUris.size == 1 && selectedUris.contains(uri)) {
            // Biarkan tetap terpilih atau toggle sesuai kebutuhan
        } else if (selectedUris.isEmpty()) {
            selectedUris.add(uri)
        } else {
            if (selectedUris.contains(uri)) selectedUris.remove(uri) else selectedUris.add(uri)
        }
    }

    private val gesture = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {

            override fun onDown(e: MotionEvent): Boolean {
                scroller.forceFinished(true)
                return true
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                performClick()

                if (root == null) {
                    aksiNull?.invoke()
                    return true
                }

                val target = itemDi(e) ?: return true
                if (target.isDir) {
                    if (!multiSelectEnabled) selectedUris.clear()
                    toggleFolder(target)
                } else {
                    selectedUris.clear()
                    selectedUris.add(target.uri)
                    invalidate()
                    aksiFile?.invoke(target.uri)
                }
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                val target = itemDi(e) ?: return
                updateSelectionOnTap(target.uri)
                invalidate()
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                aksiLong?.invoke(target.uri)
            }

            override fun onScroll(
                e1: MotionEvent?, e2: MotionEvent,
                distanceX: Float, distanceY: Float
            ): Boolean {
                val nextX = (scrollX + distanceX.toInt()).coerceIn(0, batasScrollX())
                val nextY = (scrollY + distanceY.toInt()).coerceIn(0, batasScrollY())
                scrollTo(nextX, nextY)
                return true
            }

            override fun onFling(
                e1: MotionEvent?, e2: MotionEvent,
                velocityX: Float, velocityY: Float
            ): Boolean {
                scroller.fling(
                    scrollX,
                    scrollY,
                    (-velocityX).toInt(),
                    (-velocityY).toInt(),
                    0,
                    batasScrollX(),
                    0,
                    batasScrollY()
                )
                postInvalidateOnAnimation()
                return true
            }
        }
    )

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val handled = gesture.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) return true
        return handled
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // Public API (dipertahankan)
    fun setBackgroundView(terima: Int) {
        colorBg = terima
        invalidate()
    }

    fun setColorText(terima: Int) {
        colorText = terima
        invalidate()
    }

    fun setColorMark(terima: Int) {
        colorMark = terima
        invalidate()
    }

    fun setTextSize(terima: Float) {
        ukuranText = terima.coerceAtLeast(12f)
        ukurSnack()
        invalidateTreeCache()
        clampScrollPosition()
        invalidate()
    }

    fun setFile(terima: File) {
        setRoot(DocumentFile.fromFile(terima))
    }

    fun setUri(terima: Uri) {
        setRoot(DocumentFile.fromTreeUri(context, terima))
    }

    private fun setRoot(folder: DocumentFile?) {
        val gen = rootGeneration.incrementAndGet()
        clearAllAnimators()
        selectedUris.clear()

        root = folder?.let {
            TreeItem(
                document = it,
                uri = it.uri,
                depth = 0,
                isDir = true,
                nama = "..."
            )
        }
        invalidateTreeCache()
        scroller.forceFinished(true)
        scrollTo(0, 0)

        val currentRoot = root ?: run {
            invalidate()
            return
        }

        val targetExecutor = executor
        if (!targetExecutor.isShutdown && !targetExecutor.isTerminated) {
            targetExecutor.execute {
                val nama = runCatching { currentRoot.document.name }.getOrNull() ?: "Folder"
                mainHandler.post {
                    if (!isAttached || gen != rootGeneration.get()) return@post
                    currentRoot.nama = nama
                    invalidateTreeCache()
                    invalidate()
                }
            }
        }
        invalidate()
    }

    fun onClickFile(aksi: ((Uri) -> Unit)?) {
        aksiFile = aksi
    }

    fun onClickNull(aksi: (() -> Unit)?) {
        aksiNull = aksi
    }

    fun onLongClick(aksi: ((Uri) -> Unit)?) {
        aksiLong = aksi
    }

    fun refresh() {
        val currentRoot = root ?: run {
            scrollTo(0, 0)
            invalidate()
            return
        }

        clearAllAnimators()
        currentRoot.versi.incrementAndGet()
        currentRoot.loading = false
        currentRoot.loaded = false
        currentRoot.errorMessage = null
        currentRoot.children.clear()
        currentRoot.expandProgress = if (currentRoot.expanded) 1f else 0f
        invalidateTreeCache()

        if (currentRoot.expanded) {
            muatFolder(currentRoot, force = true)
        }

        scrollTo(0, 0)
        invalidate()
    }

    fun getSelectedUris(): Set<Uri> = selectedUris.toSet()

    fun clearSelection() {
        selectedUris.clear()
        invalidate()
    }
}
