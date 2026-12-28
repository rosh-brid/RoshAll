package rosh.model

import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import lib.app.RoshModelActivity
import lib.app.mainBox
import lib.app.mainCam

class ModelViewActivity : RoshModelActivity() {

    private val pilihFile =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { setChar(it) }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setBox(mainBox(100f, 100f, 100f))
        setCam(mainCam(long = 1f, height = 1f, width = 4f))
        mulai()

        val tombol = Button(this).apply {
            text = "Buka model (.glb)"
            setOnClickListener { pilihFile.launch(arrayOf("*/*")) }
        }
        root.addView(tombol, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = 64 })
    }
}
