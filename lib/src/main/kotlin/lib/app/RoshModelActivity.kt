package lib.app

import android.net.Uri
import android.os.Bundle
import android.view.Choreographer
import android.view.SurfaceView
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import com.google.android.filament.utils.Manipulator
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import java.nio.ByteBuffer
import com.google.android.filament.IndirectLight

data class mainBox(val long: Float = 10f, val height: Float = 10f, val width: Float = 10f)
data class mainHeadCam(val right: Int = 0)
data class mainCam(
    val long: Float = 1f,
    val height: Float = 0f,
    val width: Float = 5f,
    val view: mainHeadCam = mainHeadCam(),
    val head: Boolean = false
)
data class mainMap(val long: Float = 0f, val height: Float = 0f, val width: Float = 0f)
data class mainChar(val long: Float = 0f, val height: Float = 0f, val width: Float = 0f)

open class RoshModelActivity : ComponentActivity() {

    protected lateinit var root: FrameLayout
        private set
    private lateinit var surface: SurfaceView
    private var viewer: ModelViewer? = null

    private var ruang = mainBox()
    private var kamera = mainCam()
    private var peta = mainMap()
    private var karakter = mainChar()

    private val choreographer by lazy { Choreographer.getInstance() }
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            choreographer.postFrameCallback(this)
            viewer?.render(frameTimeNanos)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Utils.init()
        surface = SurfaceView(this)
        root = FrameLayout(this)
        root.addView(surface)
        setContentView(root)
    }

    fun setBox(data: mainBox) { ruang = data }
    fun setCam(data: mainCam) { kamera = data }

    fun mulai() {
    val manipulator = Manipulator.Builder()
        .targetPosition(0f, 0f, -4f)
        .orbitHomePosition(kamera.long, kamera.height, -4f + kamera.width)
        .viewport(1, 1) 
        .build(Manipulator.Mode.ORBIT)

    viewer = ModelViewer(surface, manipulator = manipulator).also {
        surface.setOnTouchListener(it) 

        it.scene.indirectLight = IndirectLight.Builder()
            .irradiance(1, floatArrayOf(1f, 1f, 1f)) 
            .intensity(30_000f)
            .build(it.engine)
    }
}

    // Hanya file .glb
    fun setChar(uri: Uri, data: mainChar = mainChar()) {
        karakter = data
        muatModel(uri)
    }

    fun setMap(uri: Uri, data: mainMap = mainMap()) {
        peta = data
        muatModel(uri) // sementara: menggantikan model yang sedang tampil
    }

    private fun muatModel(uri: Uri) {
        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
        val buffer = ByteBuffer.allocateDirect(bytes.size).put(bytes)
        buffer.flip()
        viewer?.loadModelGlb(buffer)
        viewer?.transformToUnitCube()
    }

    override fun onResume() {
        super.onResume()
        choreographer.postFrameCallback(frameCallback)
    }

    override fun onPause() {
        super.onPause()
        choreographer.removeFrameCallback(frameCallback)
    }
}
