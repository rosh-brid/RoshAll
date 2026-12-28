package rosh.rosh

import lib.app.Dialog
import lib.action.Click
import lib.app.RoshActivity
import lib.view.RoshFont

import android.os.*
import android.widget.*
import android.view.*
import android.content.*
import android.content.res.Configuration
import android.net.*

import androidx.drawerlayout.widget.DrawerLayout
import androidx.core.view.*
import androidx.appcompat.app.AppCompatDelegate
import androidx.activity.OnBackPressedCallback
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat

class Rosh : RoshActivity(){

    private lateinit var pusat:DrawerLayout 
    private lateinit var gTema:ImageView
    private lateinit var nTema:TextView

    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setView(R.layout.rosh)
        
        PasangId()
        Awal()
        Tombol()
    }
    
    private fun PasangId(){
        pusat = findViewById(R.id.pusat)
        gTema = findViewById(R.id.gambar_tema)
        nTema = findViewById(R.id.nama_tema)
    }
    
    private fun Awal(){
        AturTema()
    }
    
    private fun Keluar(){
        Dialog(this)
            .setTitle(getString(R.string.judul_keluar_app))
            .setMessage(getString(R.string.pesan_keluar_app))
            .setPositiveButton(getString(R.string.tombol_yakin)){finish()}
            .setNegativeButton(getString(R.string.tombol_batal))
            .show()
    }
    
    private fun RadioTelpon(){
        Dialog(this)
            .setIcon(lib.R.drawable.decpreted_phone)
            .setTitle(getString(R.string.judul_radio_telepon))
            .setNegativeButton(getString(R.string.tombol_batal))
            .setMessage(getString(R.string.pesan_radio_telepon))
            .setPositiveButton(getString(R.string.tombol_yakin)){
                val intent = Intent("android.intent.action.MAIN").apply {
                setClassName(
                        "com.android.phone",
                        "com.android.phone.settings.RadioInfo"
                    )
                }

                try {startActivity(intent)
                } catch (e: Exception) { e.printStackTrace() }
            }
            .show()
    }
    
    private fun AturTema(){
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        if(dark){
            gTema.setImageResource(lib.R.drawable.moon)
            nTema.text = "Dark"
        }else{
            gTema.setImageResource(lib.R.drawable.sun)
            nTema.text = "Light"
        }
    }
    
    private fun GantiTema(){
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        AppCompatDelegate.setDefaultNightMode(
            if (dark) AppCompatDelegate.MODE_NIGHT_NO
            else AppCompatDelegate.MODE_NIGHT_YES
        )
    }
    
    private fun BukaFont(){
         val f = RoshFont(this)
         f.showDialogFont()
    }
    
    private fun BukaGithub(){
         Dialog(this)
            .setIcon(lib.R.drawable.browser)
            .setTitle(getString(R.string.judul_buka_browser))
            .setMessage(getString(R.string.pesan_buka_browser))
            .setPositiveButton(getString(R.string.tombol_lokal_browser)){
                val link = "https://github.com/rosh-brid/RoshAll"
                val i = Intent(Intent.ACTION_VIEW)
                i.data = Uri.parse(link)
                startActivity(i)
            }
            .setMoreButton(getString(R.string.tombol_rosh_browser)){}
            .setNegativeButton(getString(R.string.tombol_batal))
            .show()
    }
    
    private fun BukaBahasa() {
        val item = LayoutInflater.from(this).inflate(R.layout.pop_bahasa, null)
        val pop = PopupWindow(item, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, true)
        val inti = item.findViewById<LinearLayout>(R.id.inti)
        val anak = item.findViewById<LinearLayout>(R.id.anak)
        val grid = item.findViewById<GridLayout>(R.id.grid)

        grid.removeAllViews()

        val daftarBahasa = listOf(
            "en" to "English",
            "in" to "Indonesia",
            "hi" to "हिन्दी",
            "ru" to "Русский",
            "zh" to "中文",
            "es" to "Español",
            "tr" to "Türkçe",
            "th" to "ไทย",
            "ja" to "日本語",
            "ko" to "한국어",
            "fr" to "Français",
             "ar" to "العربية"
        )

        val appLocales = AppCompatDelegate.getApplicationLocales()
        val aktifTag = if (!appLocales.isEmpty) {
            appLocales[0]?.language ?: "en"
        } else {
            resources.configuration.locales[0]?.language ?: "en"
        }

        var terpilihTag = aktifTag
        val itemViews = mutableListOf<Pair<String, View>>()

        fun renderPilihan() {
            for ((tag, view) in itemViews) {
                if (tag == terpilihTag) {
                    view.setBackgroundColor(getColor(lib.R.color.color_main))
                } else {
                    view.setBackgroundResource(0)
                }
            }
        }

        for ((tag, label) in daftarBahasa) {
            val isiItem = LayoutInflater.from(this).inflate(R.layout.item_pop_bahasa, grid, false)
            val nama = isiItem.findViewById<TextView>(R.id.nama)
            val gambar = isiItem.findViewById<ImageView>(R.id.gambar)

            nama.text = label
            gambar.setImageResource(
                when (tag) {
                    "en" -> lib.R.drawable.flag_en
                    "in" -> lib.R.drawable.flag_in
                    "hi" -> lib.R.drawable.flag_hi
                    "ru" -> lib.R.drawable.flag_ru
                    "zh" -> lib.R.drawable.flag_zh
                    "es" -> lib.R.drawable.flag_es
                    "tr" -> lib.R.drawable.flag_tr
                    "th" -> lib.R.drawable.flag_th
                    "ja" -> lib.R.drawable.flag_ja
                    "ko" -> lib.R.drawable.flag_ko
                    "fr" -> lib.R.drawable.flag_fr
                    "ar" -> lib.R.drawable.flag_ar
                    else -> lib.R.drawable.flag
                }
            )

            itemViews.add(tag to isiItem)

            Click(isiItem).one {
                terpilihTag = tag
                renderPilihan()
            }

            grid.addView(isiItem)
        }

        renderPilihan()

        anak.setOnClickListener {}
        inti.setOnClickListener { pop.dismiss() }
        Click(item.findViewById<TextView>(R.id.n)).one { pop.dismiss() }
        Click(item.findViewById<TextView>(R.id.y)).one {
            if (terpilihTag != aktifTag) {
                AppCompatDelegate.setApplicationLocales(
                    androidx.core.os.LocaleListCompat.forLanguageTags(terpilihTag)
                )
            }
            pop.dismiss()
        }

        pop.showAtLocation(window.decorView, Gravity.CENTER, 0, 0)
    }
    
    private fun RateUs() {
    val manager = com.google.android.play.core.review.ReviewManagerFactory.create(this)
    manager.requestReviewFlow().addOnCompleteListener { requestTask ->
        if (requestTask.isSuccessful) {
            val reviewInfo = requestTask.result
            manager.launchReviewFlow(this, reviewInfo).addOnCompleteListener {
                // Flow selesai (tidak ada info apakah user benar-benar memberi rating atau tidak)
            }
        } else {
            BukaPlayStoreRating()
           }
       }
   }

    private fun BukaPlayStoreRating() {
        val pkg = packageName
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
        )
        try {
             startActivity(marketIntent)
        } catch (_: Exception) {
             startActivity(webIntent)
        }
    }
    
    private fun KirimPesanDev(){
        
    }
    
    private fun Tombol(){
        onBackPressedDispatcher.addCallback(this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if(pusat.isDrawerOpen(GravityCompat.START)){
                        pusat.closeDrawer(GravityCompat.START)
                    }else{Keluar()}
                }
            }
        )
        Click(findViewById<ImageView>(R.id.nav)).one{
            pusat.openDrawer(GravityCompat.START)
        }
        
        Click(findViewById<ImageView>(R.id.tutup)).one{
            pusat.closeDrawer(GravityCompat.START)
        }
        
        Click(findViewById<ImageView>(R.id.keluar)).one{
            Keluar()
        }
        
        Click(findViewById<ImageView>(R.id.github)).one{
            BukaGithub()
        }
        
        Click(findViewById<LinearLayout>(R.id.tema)).one{
            GantiTema()
        }
        
        Click(findViewById<LinearLayout>(R.id.gambar)).one{
            startActivity(Intent(this, rosh.gambar.Gambar::class.java))
        }
        
        Click(findViewById<LinearLayout>(R.id.video)).one{
            startActivity(Intent(this, rosh.video.Video::class.java))
        }
        
        Click(findViewById<LinearLayout>(R.id.musik)).one{
            startActivity(Intent(this, rosh.musik.Musik::class.java))
        }
        
        Click(findViewById<LinearLayout>(R.id.berkas)).one{
            startActivity(Intent(this, rosh.berkas.Berkas::class.java))
        }
        
        Click(findViewById<LinearLayout>(R.id.terminal)).one{
            startActivity(Intent(this, rosh.terminal.Terminal::class.java))
        }
        
        Click(findViewById<LinearLayout>(R.id.pdf)).one{
            startActivity(Intent(this, rosh.pdf.PDF::class.java))
        }
        
        Click(findViewById<LinearLayout>(R.id.browser)).one{
            startActivity(Intent(this, rosh.browser.Browser::class.java))
        }
        
        Click(findViewById<LinearLayout>(R.id.code)).one{
            startActivity(Intent(this, rosh.code.Code::class.java))
        }
        
        Click(findViewById<LinearLayout>(R.id.bahasa)).one{
            BukaBahasa()
        }
        
        Click(findViewById<LinearLayout>(R.id.font)).one{
            BukaFont()
        }
        
        Click(findViewById<LinearLayout>(R.id.radio)).one{
            RadioTelpon()
        }
        
        Click(findViewById<LinearLayout>(R.id.rate)).one {
            RateUs()
        }
        
        Click(findViewById<LinearLayout>(R.id.lapor)).one {
            KirimPesanDev()
        }
        
        Click(findViewById<LinearLayout>(R.id.asisten)).one {
            startActivity(Intent(this, rosh.ai.Asisten::class.java))
        }
        
        Click(findViewById<LinearLayout>(R.id.model)).one {
            startActivity(Intent(this, rosh.model.ModelViewActivity::class.java))
        }
    }
}