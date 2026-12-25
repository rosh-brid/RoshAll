package lib.io

import lib.R

import android.app.Activity
import android.net.Uri
import android.content.*
import android.widget.Toast

import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class Zip(private val kelas: Activity) {
    
    private var target : Uri?
    private var root : String?
    
    init{
        target = null
        root = null
    }
    
    fun getList():List<String>{
        return listOf("")
    }
    
    fun setFile(terima:File):Zip{
        //target = fileToUri(terima)
        return this
    }
    
    fun setUri(terima:Uri):Zip{
        target = terima
        return this
    }
    
    private fun NotSupport(){
        Toast.makeText(kelas, "File not support",Toast.LENGTH_SHORT).show()
    }
}
