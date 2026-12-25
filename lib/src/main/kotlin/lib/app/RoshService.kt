package lib.app

import lib.R

import android.app.*
import android.content.Intent
import android.os.*
import android.util.Log

import androidx.core.app.*

class RoshService : Service() {

    private var pesanNotif:String
    
    init{
        pesanNotif = ""
        Log.e("RoshService", "init terpanggil")
    }

    override fun onCreate() {
        super.onCreate()
        Log.e("RoshService", "onCreate terpanggil")
        postNotif()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    fun notification(judul: String?, aksi: String?) {
        pesanNotif = judul ?: ""
    }

    fun setLogic(aksi: (() -> Unit)?) {

    }

    private fun postNotif() {
          val channelId = "rosh_service"

    if (Build.VERSION.SDK_INT >= 26) {
        val channel = NotificationChannel(
            channelId,
            "Rosh Service",
            NotificationManager.IMPORTANCE_LOW
        )

        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    val notification = NotificationCompat.Builder(this, channelId)
        .setSmallIcon(R.drawable.ikon)
        .setContentTitle("RoshAll")
        .setContentText("Service sedang berjalan")
        .setOngoing(true)
        .build() 
        
        startForeground(1, notification)
    
    }
}