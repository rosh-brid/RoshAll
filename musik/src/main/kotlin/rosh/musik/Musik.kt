package rosh.musik

import lib.app.RoshActivity
import lib.app.RoshService
import lib.app.Dialog

import android.os.*
import android.content.*

class Musik : RoshActivity(){

    private lateinit var service:Intent

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        setView(R.layout.musik)
        
        PasangId()
        Awal()
        Tombol()
    }
    
    private fun PasangId(){
         service = Intent(this, RoshService::class.java)
    }
    
    private fun Awal(){
        startForegroundService(service)
    }
    
    private fun Keluar(){
        Dialog(this)
            .setTitle("Back home")
            .setMessage("You will exit Music player")
            .setPositiveButton("sure"){
                finish()
                stopService(service)
            }
            .setNegativeButton("cancel")
            .show()
    }
    
    private fun Tombol(){
        backPressedSystem(){
            Keluar()
        }
    }
}