package lib.system

import lib.R

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

// Context (bukan Activity) supaya bisa dipakai dari Service juga
class Notification(context: Context, private val id: Int = 1) {

    private val app = context.applicationContext
    private val manager = NotificationManagerCompat.from(app)

    private var judul = ""
    private var isi = ""
    private var menetap = false
    private var ikon = R.drawable.ikon

    // urutan tombol: 0 = positif, 1 = negatif, 2 = lainnya
    private val tombol = arrayOfNulls<Pair<String, (() -> Unit)?>>(3)

    fun setTitle(terima: String) { judul = terima }
    fun setText(terima: String) { isi = terima }

    // true = menetap (untuk service), false = biasa
    fun notifType(terima: Boolean) { menetap = terima }

    fun setIcon(terima: Int) { ikon = terima }

    fun setPositiveButton(nama: String, aksi: (() -> Unit)?) { tombol[0] = nama to aksi }
    fun setNegativeButton(nama: String, aksi: (() -> Unit)?) { tombol[1] = nama to aksi }
    fun setMoreButton(nama: String, aksi: (() -> Unit)?) { tombol[2] = nama to aksi }

    // Dipakai service: startForeground(id, notif.build())
    fun build(): android.app.Notification {
        val channel = if (menetap) "rosh_menetap" else "rosh_biasa"
        val penting = if (menetap) NotificationManagerCompat.IMPORTANCE_LOW
                      else NotificationManagerCompat.IMPORTANCE_DEFAULT

        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(channel, penting)
                .setName(if (menetap) "Proses berjalan" else "Pemberitahuan")
                .build()
        )

        val builder = NotificationCompat.Builder(app, channel)
            .setSmallIcon(ikon)
            .setContentTitle(judul)
            .setContentText(isi)
            .setOngoing(menetap)
            .setOnlyAlertOnce(true)

        tombol.forEachIndexed { i, data ->
            val (nama, aksi) = data ?: return@forEachIndexed
            val kunci = "$id:$i"
            if (aksi != null) daftarAksi[kunci] = aksi else daftarAksi.remove(kunci)

            val intent = Intent(app, NotificationReceiver::class.java).setAction(kunci)
            val pending = PendingIntent.getBroadcast(
                app, id * 10 + i, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, nama, pending)
        }

        return builder.build()
    }

    // false kalau notifikasi belum diizinkan
    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        manager.notify(id, build())
        return true
    }

    fun stop() {
        manager.cancel(id)
        repeat(3) { daftarAksi.remove("$id:$it") }
    }

    internal companion object {
        val daftarAksi = mutableMapOf<String, () -> Unit>()
    }
}

class NotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Notification.daftarAksi[intent.action]?.invoke()
    }
}
