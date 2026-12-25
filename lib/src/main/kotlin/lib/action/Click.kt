package lib.action

import android.view.*

class Click(private val v:View) {
    fun one(aksi: () -> Unit){
        v.setOnClickListener {
            v.animate()
                .scaleX(0.50f)
                .scaleY(0.50f)
                .setDuration(90)
                .withEndAction {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(90)
                        .withEndAction {
                            aksi()
                        }
                        .start()
                }
                .start()
        }
    }
    
    fun long(aksi: () -> Unit){
        v.setOnLongClickListener {
            v.animate()
                .scaleX(0.50f)
                .scaleY(0.50f)
                .setDuration(90)
                .withEndAction {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(90)
                        .withEndAction {
                            aksi()
                        }
                        .start()
                }
                .start()
            true
        }
    }
}
