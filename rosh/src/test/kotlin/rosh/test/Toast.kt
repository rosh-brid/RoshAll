package rosh.test

import android.widget.Toast
import android.app.Axtivity

class Toast(private val kelas: Activity) {

    private val t:Toast
    
    init{
        t = Toast()
    }

    fun setMessage(terima:String):Toast{
        t.makeText(this, terima, Toast.LENGTH_SHORT)
        return this
    }
    fun show(){
        t.show()
    }
}
