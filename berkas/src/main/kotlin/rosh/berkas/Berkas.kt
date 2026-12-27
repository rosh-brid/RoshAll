package rosh.berkas

import lib.app.RoshActivity
import lib.action.Click
import lib.app.Dialog
import lib.system.Storage

import android.os.*
import android.widget.*
import android.content.*
import android.view.*

import androidx.core.view.*
import androidx.drawerlayout.widget.*

class Berkas : RoshActivity(){

    private lateinit var pusat:DrawerLayout 

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        setView(R.layout.berkas)
        
        PasangId()
        Awal()
        Tombol()
    }
    
    private fun PasangId(){
        pusat = findViewById(R.id.pusat)
    }
    
    private fun Awal(){
        
    }
    
    private fun Keluar(){
        Dialog(this)
            .setTitle("Exit File Explorer")
            .setMessage("You will back Home")
            .setPositiveButton("exit"){finish()}
            .setNegativeButton("cancel")
            .show()
    }
    
    private fun Tombol(){
        backPressedSystem{
            if(pusat.isDrawerOpen(GravityCompat.START)){
                pusat.closeDrawer(GravityCompat.START)
            }else{Keluar()}
        }
        Click(findViewById<ImageView>(R.id.nav)).one{
             pusat.openDrawer(GravityCompat.START)
        }
    }
}