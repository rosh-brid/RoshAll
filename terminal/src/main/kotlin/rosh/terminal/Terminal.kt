package rosh.terminal

import lib.app.RoshActivity
import lib.action.Click
import lib.widget.TerminalView
import lib.app.Dialog

import android.os.*
import android.widget.*

import androidx.drawerlayout.widget.DrawerLayout
import androidx.core.view.*

class Terminal : RoshActivity(){

    private lateinit var pusat:DrawerLayout 
    private lateinit var terminal:TerminalView

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        setView(R.layout.terminal)
        
        PasangId()
        Tombol()
    }
    
    private fun PasangId(){
        pusat = findViewById(R.id.pusat)
        terminal = findViewById(R.id.terminal)
    }
    
    private fun Keluar(){
        Dialog(this)
            .setTitle("Exit Terminal")
            .setMessage("Back Home, close all session?")
            .setPositiveButton("Sure"){finish()}
            .setNegativeButton("Cencel")
            .setMoreButton("exit, dont close"){finish()}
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
        
        terminal.onRunTerminalListener{ cmd ->
            when(cmd){
                "clear" -> terminal.clearAll()
                "exit" -> Keluar()
                "getProotDir" -> terminal.append(applicationInfo.nativeLibraryDir)
                else -> Jalankan(cmd)
            }
        }
    }
    
    private fun Jalankan(terima:String){
        
    }
}