package rosh.browser

import lib.app.RoshActivity
import lib.app.Dialog
import lib.action.Click

import android.os.*
import android.webkit.*
import android.widget.*
import android.content.*
import android.view.*
import android.net.*

import androidx.drawerlayout.widget.*
import androidx.core.view.*

class Browser : RoshActivity() {

    private lateinit var pusat: DrawerLayout
    private lateinit var web: WebView
    private lateinit var mesin: LinearLayout
    private lateinit var gMesin: ImageView
    private lateinit var nMesin: TextView
    private lateinit var link: TextView
    private lateinit var rootProses: LinearLayout
    private lateinit var anakProses: LinearLayout
    private lateinit var desktopSwitch: Switch
    private lateinit var terjemahSwitch: Switch

    private val listMesin = listOf("Google", "Bing", "DuckDuckGo", "Yahoo")
    private var indeksMesin = 0
    private var defaultUserAgent: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setView(R.layout.browser)

        PasangId()
        Awal()
        Tombol()
    }

    private fun PasangId() {
        pusat = findViewById(R.id.pusat)
        web = findViewById(R.id.web)
        mesin = findViewById(R.id.mesin)
        gMesin = findViewById(R.id.gambar_mesin)
        nMesin = findViewById(R.id.nama_mesin)
        link = findViewById(R.id.link)
        rootProses = findViewById(R.id.root_proses)
        anakProses = findViewById(R.id.anak_proses)
        desktopSwitch = findViewById(R.id.desktop_switch)
        terjemahSwitch = findViewById(R.id.terjemah_switch)
    }

    private fun Awal() {
        defaultUserAgent = web.settings.userAgentString
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
        }

        web.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                url?.let { link.text = it }
                rootProses.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                url?.let { link.text = it }
                rootProses.visibility = View.GONE
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                val params = anakProses.layoutParams
                val totalWidth = rootProses.width
                if (totalWidth > 0) {
                    params.width = (totalWidth * newProgress) / 100
                    anakProses.layoutParams = params
                }
            }
        }

        TerapkanMesin()
        web.loadUrl("https://www.google.com")
    }

    private fun Keluar() {
        Dialog(this)
            .setTitle("Exit Browser")
            .setMessage("Back To home")
            .setPositiveButton("Sure") { finish() }
            .setNegativeButton("Cancel")
            .show()
    }

    private fun Tombol() {
        backPressedSystem {
            when {
                pusat.isDrawerOpen(GravityCompat.START) -> pusat.closeDrawer(GravityCompat.START)
                web.canGoBack() -> web.goBack()
                else -> Keluar()
            }
        }

        Click(findViewById<ImageView>(R.id.nav)).one {
            pusat.openDrawer(GravityCompat.START)
        }

        Click(findViewById<ImageView>(R.id.tutup)).one {
            pusat.closeDrawer(GravityCompat.START)
        }

        Click(findViewById<ImageView>(R.id.keluar)).one {
            Keluar()
        }

        Click(findViewById<ImageView>(R.id.bagi)).one {
            val currentUrl = web.url ?: link.text.toString()
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, currentUrl)
            }
            startActivity(Intent.createChooser(intent, "Share link"))
        }

        Click(mesin).one {
            MuatMesin()
        }

        Click(link).one {
            EditLink()
        }

        desktopSwitch.setOnCheckedChangeListener { _, isChecked ->
            web.settings.userAgentString = if (isChecked) {
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            } else {
                defaultUserAgent
            }
            web.reload()
        }

        terjemahSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                val currentUrl = web.url ?: return@setOnCheckedChangeListener
                if (!currentUrl.contains("translate.goog")) {
                    val encoded = Uri.encode(currentUrl)
                    web.loadUrl("https://translate.google.com/translate?sl=auto&tl=id&u=$encoded")
                }
            }
        }
    }

    private fun TerapkanMesin() {
        val nama = listMesin[indeksMesin]
        nMesin.text = nama
        val iconRes = when (nama) {
            "Google" -> lib.R.drawable.google
            else -> lib.R.drawable.browser // Replace with Bing/DuckDuckGo/Yahoo drawables when ready
        }
        gMesin.setImageResource(iconRes)
    }

    private fun MuatMesin() {
        indeksMesin = (indeksMesin + 1) % listMesin.size
        TerapkanMesin()
        Toast.makeText(this, "Engine: ${listMesin[indeksMesin]}", Toast.LENGTH_SHORT).show()
    }

    private fun FormatInputKeUrl(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (trimmed.contains(".") && !trimmed.contains(" ")) return "https://$trimmed"

        val query = Uri.encode(trimmed)
        return when (listMesin[indeksMesin]) {
            "Bing" -> "https://www.bing.com/search?q=$query"
            "DuckDuckGo" -> "https://duckduckgo.com/?q=$query"
            "Yahoo" -> "https://search.yahoo.com/search?p=$query"
            else -> "https://www.google.com/search?q=$query"
        }
    }

    private fun EditLink() {
        val rootView = findViewById<ViewGroup>(android.R.id.content)
        val item = LayoutInflater.from(this).inflate(R.layout.item_edit_link, rootView, false)
        val tulis = item.findViewById<EditText>(R.id.tulis)
        val kirim = item.findViewById<ImageView>(R.id.kirim)

        tulis.setText(web.url ?: link.text.toString())
        tulis.selectAll()

        val pop = PopupWindow(
            item,
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
        }

        Click(kirim).one {
            val targetUrl = FormatInputKeUrl(tulis.text.toString())
            link.text = targetUrl
            web.loadUrl(targetUrl)
            pop.dismiss()
        }

        pop.showAsDropDown(link, 0, 8, Gravity.BOTTOM)
    }
}
