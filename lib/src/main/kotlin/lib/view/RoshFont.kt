package lib.view

import android.app.Activity
import android.graphics.Typeface
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import lib.R
import lib.action.Click

class RoshFont(
    private val kelas: Activity,
    private val onFontSelected: ((fontResId: Int, fontName: String, typeface: Typeface?) -> Unit)? = null
) {
    private var fontAktifResId: Int = 0
    private var fontTerpilih: Pair<Int, String>? = null

    fun getFont(): List<Pair<Int, String>> {
        val hasil = mutableListOf<Pair<Int, String>>()
        val fields = R.font::class.java.fields

        for (field in fields) {
            if (field.name.startsWith("$")) continue
            val resId = runCatching { field.getInt(null) }.getOrNull() ?: continue
            hasil.add(resId to field.name)
        }
        return hasil
    }

    fun showDialogFont() {
        val item = LayoutInflater.from(kelas).inflate(R.layout.pop_font, null)
        val pop = PopupWindow(
            item,
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
            true
        )

        val grid = item.findViewById<GridLayout>(R.id.grid)
        grid.removeAllViews()

        val daftarFont = getFont()
        val textViews = mutableListOf<Pair<Pair<Int, String>, TextView>>()

        fun renderHighlight() {
            val activeId = fontTerpilih?.first ?: fontAktifResId
            for ((pair, tv) in textViews) {
                if (pair.first == activeId && activeId != 0) {
                    tv.setBackgroundColor(kelas.getColor(R.color.color_main))
                } else {
                    tv.setBackgroundResource(0)
                }
            }
        }

        for (isi in daftarFont) {
            val typeface = ResourcesCompat.getFont(kelas, isi.first)
            val t = TextView(kelas).apply {
                setPadding(10, 10, 10, 10)
                layoutParams = GridLayout.LayoutParams().apply {
                    setMargins(10, 10, 10, 10)
                }
                if (typeface != null) {
                    this.typeface = typeface
                }
                text = isi.second
            }

            textViews.add(isi to t)

            Click(t).one {
                fontTerpilih = isi
                renderHighlight()
            }

            grid.addView(t)
        }

        renderHighlight()

        Click(item.findViewById<TextView>(R.id.n)).one { pop.dismiss() }

        Click(item.findViewById<TextView>(R.id.y)).one {
            fontTerpilih?.let { dipilih ->
                fontAktifResId = dipilih.first
                val tf = ResourcesCompat.getFont(kelas, dipilih.first)
                onFontSelected?.invoke(dipilih.first, dipilih.second, tf)
            }
            pop.dismiss()
        }

        val inti = item.findViewById<LinearLayout>(R.id.inti)
        val anak = item.findViewById<LinearLayout>(R.id.anak)
        inti.setOnClickListener { pop.dismiss() }
        anak.setOnClickListener { /* cegah tembus ke backdrop */ }

        pop.showAtLocation(kelas.window.decorView, Gravity.CENTER, 0, 0)
    }
}
