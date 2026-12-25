package lib.app

import android.os.*

import androidx.appcompat.app.*
import androidx.activity.enableEdgeToEdge
import android.view.*
import androidx.core.view.*
import androidx.core.view.WindowCompat
import androidx.activity.OnBackPressedCallback

open class RoshActivity : AppCompatActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        
        WindowCompat.enableEdgeToEdge(window)
        inset(findViewById(android.R.id.content))
        
    }
    
    fun setView(terima:Int){
        setContentView(terima)
    }
    
    fun backPressedSystem(aksi:(() -> Unit)) {
         onBackPressedDispatcher.addCallback(this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    aksi.invoke()
                }
            }
        )
    }
    
    private fun inset(view: View) {
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars()
            )

        v.setPadding( bars.left, bars.top, bars.right, bars.bottom )
        windowInsets
        }
    }
}
