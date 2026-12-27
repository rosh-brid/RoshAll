package lib.app

import lib.R
import lib.action.Click

import android.app.Activity
import android.view.*
import android.widget.*
import android.view.ViewGroup

class Dialog(private val kelas:Activity){

    private val item:View 
    private val pop:PopupWindow 
    
    init{
        item = LayoutInflater.from(kelas).inflate(R.layout.pop_dialog, null)
        pop = PopupWindow(item, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, true)
        
        val inti = item.findViewById<LinearLayout>(R.id.inti)
        val anak = item.findViewById<LinearLayout>(R.id.anak)
        
        inti.setOnClickListener{pop.dismiss()}
        anak.setOnClickListener{}
    }
    
    fun setIcon(terima:Int):Dialog{
        val g = item.findViewById<ImageView>(R.id.gambar_judul)
        g.setImageResource(terima)
        return this
    }
    
    fun setTitle(terima:String):Dialog{
        val j = item.findViewById<TextView>(R.id.judul)
        j.text = terima
        return this
    }
    
    fun setMessage(terima:String):Dialog{
        val p = item.findViewById<TextView>(R.id.pesan)
        p.text = terima
        return this
    }
    
    fun setPositiveButton(terima:String, aksi: (() -> Unit)? = null):Dialog{
        val positive = item.findViewById<TextView>(R.id.positive)
        positive.visibility = View.VISIBLE
        positive.text = terima
        Click(positive).one{
            if(aksi != null){
                pop.dismiss()
                aksi.invoke()
            }else{ pop.dismiss() }
        }
        return this
    }
    
    fun setNegativeButton(terima:String, aksi: (() -> Unit)? = null):Dialog{
        val negative = item.findViewById<TextView>(R.id.negative)
        negative.visibility = View.VISIBLE
        negative.text = terima
        Click(negative).one{
            if(aksi != null){
                pop.dismiss()
                aksi.invoke()
            }else{ pop.dismiss() }
        }
        return this
    }
    
    fun setMoreButton(terima:String, aksi: (() -> Unit)? = null):Dialog{
        val more = item.findViewById<TextView>(R.id.more)
        more.visibility = View.VISIBLE
        more.text = terima
        Click(more).one{
            if(aksi != null){
                pop.dismiss()
                aksi.invoke()
            }else{ pop.dismiss() }
        }
        return this
    }
    
    fun show():Dialog{
        pop.animationStyle = android.R.style.Animation_Dialog
        pop.showAtLocation(kelas.window.decorView, Gravity.CENTER, 0,0)
        return this
    }
    
    fun dismiss(){
        pop.dismiss()
    }
}
