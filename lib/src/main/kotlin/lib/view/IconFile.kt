package lib.view

import lib.R

import android.app.Activity
import android.net.Uri
import java.io.File

class IconFile(private val kelas:Activity) {

    private var target:String = "txt"

    fun setUri(terima:Uri){
        target = UriExtension(terima)
    }

    fun setFile(terima:File){
        target = terima.extension.lowercase()
    }

    private fun UriExtension(terima:Uri):String{
        return terima.lastPathSegment
            ?.substringAfterLast('.', "")
            ?.lowercase() ?: ""
    }

    fun getSource():Int{
        return when(target){
            "kt" -> R.drawable.file_kotlin
            "py","pyc" -> R.drawable.file_python
            "go" -> R.drawable.file_golang
            "apk" -> R.drawable.file_apk
            "c","h" -> R.drawable.file_c
            "cpp" -> R.drawable.file_cpp
            "css" -> R.drawable.file_css
            "html" -> R.drawable.file_html
            "js" -> R.drawable.file_javascript
            "gradle","bat","gradlew" -> R.drawable.file_gradle
            "kts" -> R.drawable.file_kts
            "java" -> R.drawable.file_java
            "json" -> R.drawable.file_json
            "xml" -> R.drawable.file_xml 
            "txt","properties" -> R.drawable.file_properties
            "mp4","3gp" -> R.drawable.file_video
            //"mp3","wav","rec" -> R.drawable.file_music
            //"png","jpg","jpeg","gif","webp" -> R.drawable.file_photos
            else -> R.drawable.file
        }
    }
}