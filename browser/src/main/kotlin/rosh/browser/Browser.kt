package rosh.browser

import lib.app.RoshActivity

import android.os.*

class Browser : RoshActivity(){
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        setView(R.layout.browser)
        
    }
}