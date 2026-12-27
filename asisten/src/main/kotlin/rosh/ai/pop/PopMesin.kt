package rosh.ai.pop

import rosh.ai.R
import lib.action.Click

import android.app.Activity
import android.widget.*
import android.view.*

import java.io.File

class PopMesin (private val kelas: Activity){

    private lateinit var item:View
    private lateinit var pop:PopupWindow
    
    private var target : File? = null
    
    init{
        item = LayoutInflater.from(kelas).inflate(R.layout.pop_mesin, null)
        pop = PopupWindow(item, ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT, true)
    }
    
    fun setFile(terima:String):PopMesin{
        target = File(terima)
        return this
    }
    
    fun setPositiveButton(aksi:((String) -> Unit)):PopMesin{
        val y = item.findViewById<TextView>(R.id.y)
        Click(y).one{
            aksi.invoke(target?.absolutePath ?: "")
            pop.dismiss()
        }
        return this
    }
    
    fun show(){
        MuatGrid()
        pop.showAtLocation(kelas.window.decorView, Gravity.CENTER, 0,0)
    }
    
    private fun MuatGrid(){
        val grid = item.findViewById<GridLayout>(R.id.grid)
        grid.removeAllViews()
        val l = target?.listFiles()?:return
        for(isi in l){
            val t = TextView(kelas)
            t.text = isi.name
            
            grid.addView(t)
        }
    }
}
