package lib.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.annotation.ColorInt
import lib.R
import kotlin.math.atan2
import kotlin.math.min

class SnackBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val landPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val snackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private var snackColor: Int = context.getColor(R.color.text)
    private var landColor: Int = context.getColor(R.color.pop)

    private val infinityPath = Path()
    private val snackPath = Path()
    private val pathMeasure = PathMeasure()
    private var pathLength = 0f

    private var headFraction = 0f
    private val snakeLengthFraction = 0.28f

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1800L
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.RESTART
        interpolator = LinearInterpolator()
        addUpdateListener { anim ->
            headFraction = anim.animatedValue as Float
            invalidate()
        }
    }

    init {
        landPaint.color = landColor
        snackPaint.color = snackColor
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildInfinityPath(w, h)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncAnimationState()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        syncAnimationState()
    }

    override fun onDraw(kertas: Canvas) {
        super.onDraw(kertas)
        if (pathLength <= 0f) return

        LandInfinity(kertas)
        SnackInfinity(kertas)
    }

    private fun LandInfinity(kertas: Canvas) {
        landPaint.color = landColor
        kertas.drawPath(infinityPath, landPaint)
    }

    private fun SnackInfinity(kertas: Canvas) {
        snackPaint.color = snackColor

        val snakeLen = pathLength * snakeLengthFraction
        val headDist = headFraction * pathLength
        val startDist = headDist - snakeLen

        snackPath.reset()
        if (startDist >= 0f) {
            pathMeasure.getSegment(startDist, headDist, snackPath, true)
        } else {
            pathMeasure.getSegment(pathLength + startDist, pathLength, snackPath, true)
            pathMeasure.getSegment(0f, headDist, snackPath, true)
        }

        // Simpan state asli paint untuk dikembalikan nanti
        val originalStyle = snackPaint.style
        val originalCap = snackPaint.strokeCap

        // 1. Gambar Badan (===) dengan cap BUTT agar sambungan ke kepala/ekor rapi
        snackPaint.strokeCap = Paint.Cap.BUTT
        kertas.drawPath(snackPath, snackPaint)

        // 2. Gambar Ekor (O)
        val tailPos = FloatArray(2)
        val actualStartDist = if (startDist >= 0f) startDist else pathLength + startDist
        pathMeasure.getPosTan(actualStartDist, tailPos, null)
        
        snackPaint.style = Paint.Style.FILL
        // Radius 0.6x dari strokeWidth membuat ekor terlihat sedikit lebih besar dari badan (bentuk O)
        kertas.drawCircle(tailPos[0], tailPos[1], snackPaint.strokeWidth * 0.6f, snackPaint)

        // 3. Gambar Kepala (===>)
        val headPos = FloatArray(2)
        val headTan = FloatArray(2)
        pathMeasure.getPosTan(headDist, headPos, headTan)
        
        // Hitung sudut rotasi berdasarkan arah tangent jalur (gunakan Math.toDegrees bawaan Java/Kotlin)
        val angleRad = atan2(headTan[1].toDouble(), headTan[0].toDouble())
        val angleDeg = Math.toDegrees(angleRad).toFloat()
        
        kertas.save()
        kertas.translate(headPos[0], headPos[1])
        kertas.rotate(angleDeg)
        
        val headSize = snackPaint.strokeWidth * 2.2f
        val headPath = Path()
        headPath.moveTo(0f, 0f)                 // Ujung mata panah (tepat di akhir jalur)
        headPath.lineTo(-headSize, -headSize * 0.6f)  // Sayap atas
        headPath.lineTo(-headSize * 0.4f, 0f)         // Lekukan dalam (membuat efek panah tajam)
        headPath.lineTo(-headSize, headSize * 0.6f)   // Sayap bawah
        headPath.close()
        
        kertas.drawPath(headPath, snackPaint)
        kertas.restore()

        // Kembalikan state paint ke kondisi semula
        snackPaint.style = originalStyle
        snackPaint.strokeCap = originalCap
    }

    fun setSnackColor(@ColorInt terima: Int) {
        snackColor = terima
        invalidate()
    }

    fun setLandColor(@ColorInt terima: Int) {
        landColor = terima
        invalidate()
    }

    private fun syncAnimationState() {
        if (!isAttachedToWindow || visibility != VISIBLE) {
            animator.pause()
            return
        }
        if (!animator.isStarted) {
            animator.start()
        } else if (animator.isPaused) {
            animator.resume()
        }
    }

    private fun rebuildInfinityPath(w: Int, h: Int) {
        infinityPath.reset()

        val strokeWidth = min(w, h) * 0.10f
        landPaint.strokeWidth = strokeWidth
        snackPaint.strokeWidth = strokeWidth

        val pad = strokeWidth * 0.6f + 4f
        val left = paddingLeft + pad
        val top = paddingTop + pad
        val right = w - paddingRight - pad
        val bottom = h - paddingBottom - pad

        val width = (right - left).coerceAtLeast(1f)
        val height = (bottom - top).coerceAtLeast(1f)
        val cx = left + width / 2f
        val cy = top + height / 2f

        val rx = width / 2f
        val ry = height / 2f

        infinityPath.moveTo(cx, cy)
        infinityPath.cubicTo(
            cx + rx * 0.55f, cy - ry * 1.35f,
            cx + rx * 1.35f, cy - ry * 0.65f,
            cx + rx * 1.35f, cy
        )
        infinityPath.cubicTo(
            cx + rx * 1.35f, cy + ry * 0.65f,
            cx + rx * 0.55f, cy + ry * 1.35f,
            cx, cy
        )
        infinityPath.cubicTo(
            cx - rx * 0.55f, cy - ry * 1.35f,
            cx - rx * 1.35f, cy - ry * 0.65f,
            cx - rx * 1.35f, cy
        )
        infinityPath.cubicTo(
            cx - rx * 1.35f, cy + ry * 0.65f,
            cx - rx * 0.55f, cy + ry * 1.35f,
            cx, cy
        )
        infinityPath.close()

        pathMeasure.setPath(infinityPath, false)
        pathLength = pathMeasure.length
    }
    
    fun setProgress(terima: Float) {
        headFraction = terima
        invalidate()
    }

}