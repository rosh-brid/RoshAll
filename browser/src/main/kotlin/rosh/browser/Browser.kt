package rosh.browser

import lib.app.RoshActivity
import lib.app.Dialog
import lib.action.Click

import android.os.*
import android.webkit.*
import android.widget.*
import android.content.*
import android.view.*

import androidx.drawerlayout.widget.*
import androidx.core.view.*

class Browser : RoshActivity(){

    private lateinit var pusat:DrawerLayout 
    private lateinit var web:WebView
    private lateinit var mesin:LinearLayout
    private lateinit var gMesin:ImageView
    private lateinit var nMesin:TextView
    
    private val listMesin = listOf("Google", "Bing", "DuckDuckGo", "yahoo")

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        setView(R.layout.browser)
        
        PasangId()
        Awal()
        Tombol()
    }
    
    private fun PasangId(){
         pusat = findViewById(R.id.pusat)
         web = findViewById(R.id.web)
         mesin = findViewById(R.id.mesin)
         gMesin = findViewById(R.id.gambar_mesin)
         nMesin = findViewById(R.id.nama_mesin)
    }
    
    private fun Awal(){
         web.settings.javaScriptEnabled = true
         web.loadUrl("https://www.google.com")
    }
    
    private fun Keluar(){
        Dialog(this)
             .setTitle("Exit Browser")
             .setMessage("Back To home")
             .setPositiveButton("Sure"){finish()}
             .setNegativeButton("Cancel")
            .show()
    }
    
    private fun Tombol(){
        backPressedSystem{
            if(pusat.isDrawerOpen(GravityCompat.START)){
                 pusat.closeDrawer(GravityCompat.START)
            }else{
                 Keluar()
            }
        }
        
        Click(findViewById<ImageView>(R.id.nav)).one{
            pusat.openDrawer(GravityCompat.START)
        }
        
        Click(findViewById<ImageView>(R.id.tutup)).one{
            pusat.closeDrawer(GravityCompat.START)
        }
        
        Click(findViewById<ImageView>(R.id.keluar)).one{
            Keluar()
        }
        
        Click(mesin).one{
            MuatMesin()
        }
    }
    
    private fun MuatMesin(){
    
    }
}