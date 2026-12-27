package rosh.ai

import lib.app.RoshActivity
import lib.app.Dialog
import lib.action.Click

import android.net.Uri
import android.os.*
import android.provider.OpenableColumns
import android.widget.*
import android.view.*

import java.io.*
import kotlin.concurrent.thread

import androidx.activity.result.contract.ActivityResultContracts
import androidx.drawerlayout.widget.DrawerLayout
import androidx.core.view.*

class Asisten : RoshActivity(){

    private lateinit var pusat:DrawerLayout
    private lateinit var tulis:TextView
    private lateinit var grid:GridLayout
    private lateinit var tempatModel:File
    private lateinit var tempatMesin:File

    private var proses:java.lang.Process? = null
    private var write:BufferedWriter? = null

    private var mesinTerpilih:String? = null
    private var modelTerpilih:File? = null

    // gelembung chat yang sedang menerima jawaban
    @Volatile private var target:TextView? = null

    private val pilihModel =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { SalinModel(it) }
        }

    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setView(R.layout.asisten)

        PasangId()
        Tombol()
        Muat()
    }

    private fun PasangId(){
        pusat = findViewById(R.id.pusat)
        tulis = findViewById(R.id.tulis)
        grid = findViewById(R.id.grid)
        tempatModel = File(filesDir, "ai/model")
        tempatModel.mkdirs()
        tempatMesin = File(applicationInfo.nativeLibraryDir)
    }

    // pakai lagi pilihan terakhir
    private fun Muat(){
        val simpan = getPreferences(MODE_PRIVATE)
        mesinTerpilih = simpan.getString("mesin", null)
        modelTerpilih = simpan.getString("model", null)
            ?.let{ File(tempatModel, it) }
            ?.takeIf{ it.exists() }
        if(mesinTerpilih != null && modelTerpilih != null) MulaiMesin()
    }

    private fun Keluar(){
        Dialog(this)
            .setTitle("Exit Assistant")
            .setMessage("You will back Home")
            .setNegativeButton("Cancel")
            .setPositiveButton("Sure"){finish()}
            .show()
    }

    private fun Tombol(){
        backPressedSystem{
            if(pusat.isDrawerOpen(GravityCompat.START)){
                pusat.closeDrawer(GravityCompat.START)
            }else{
                Keluar()
            }
        }

        Click(findViewById<ImageView>(R.id.nav)).one{
            pusat.openDrawer(GravityCompat.START)
        }

        Click(findViewById<ImageView>(R.id.tutup)).one{
            pusat.closeDrawer(GravityCompat.START)
        }

        Click(findViewById<ImageView>(R.id.keluar)).one{
            Keluar()
        }

        Click(findViewById<ImageView>(R.id.kirim)).one{
            KirimPesan()
        }

        Click(findViewById<TextView>(R.id.tombol_mesin)).one{
            rosh.ai.pop.PopMesin(this)
                .setFile(tempatMesin.absolutePath)
                .setPositiveButton{ dipilih ->
                    mesinTerpilih = dipilih
                    getPreferences(MODE_PRIVATE).edit().putString("mesin", dipilih).apply()
                    MulaiMesin()
                }
                .show()
        }

        Click(findViewById<TextView>(R.id.tombol_model)).one{
            pilihModel.launch(arrayOf("*/*"))
        }
    }

    private fun Info(teks:String){
        Toast.makeText(this, teks, Toast.LENGTH_SHORT).show()
    }

    private fun NamaFile(uri:Uri):String{
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use{
            if(it.moveToFirst()) return it.getString(0)
        }
        return "model.gguf"
    }

    private fun SalinModel(uri:Uri){
        Info("Copying model...")
        // model besar, jadi disalin di luar UI thread
        thread{
            val hasil = runCatching{
                val nama = File(NamaFile(uri)).name
                val tujuan = File(tempatModel, nama)
                if(!tujuan.exists()){
                    val sementara = File(tempatModel, "$nama.tmp")
                    contentResolver.openInputStream(uri)!!.use{ masuk ->
                        sementara.outputStream().use{ keluar -> masuk.copyTo(keluar) }
                    }
                    check(sementara.renameTo(tujuan)){ "Rename failed" }
                }
                tujuan
            }
            runOnUiThread{
                hasil.onSuccess{
                    modelTerpilih = it
                    getPreferences(MODE_PRIVATE).edit().putString("model", it.name).apply()
                    Info("Model ready: ${it.name}")
                    MulaiMesin()
                }.onFailure{
                    Info("Failed: ${it.message}")
                }
            }
        }
    }

    private fun KirimPesan(){
        val baca = tulis.text.toString().replace('\n', ' ').trim()
        if(baca.isEmpty()) return

        if(proses == null){
            pusat.openDrawer(GravityCompat.START)
            Info(when{
                mesinTerpilih == null -> "Select machine first"
                modelTerpilih == null -> "Select model first"
                else -> "Engine not running, select machine again"
            })
            return
        }

        Kirim(baca)
        tulis.text = ""
    }

    private fun Gelembung(layout:Int, teks:String):TextView{
        val item = LayoutInflater.from(this).inflate(layout, grid, false)
        val pesan = item.findViewById<TextView>(R.id.pesan)
        pesan.text = teks
        grid.addView(item)
        return pesan
    }

    private fun Kirim(terima:String){
        Gelembung(R.layout.item_kirim, terima)
        target = Gelembung(R.layout.item_terima, "")

        val tujuan = write ?: return
        thread{
            runCatching{
                tujuan.write(terima)
                tujuan.newLine()
                tujuan.flush()
            }.onFailure{
                runOnUiThread{ Info("Engine stopped") }
            }
        }
    }

    private fun MulaiMesin(){
        val mesin = mesinTerpilih ?: return Info("Select machine first")
        val model = modelTerpilih ?: return Info("Now select a model")

        MatikanMesin()

        // File(parent, child) salah kalau child sudah path lengkap
        val berkas = File(mesin).let{ if(it.isAbsolute) it else File(tempatMesin, mesin) }

        runCatching{
            val builder = ProcessBuilder(
                berkas.absolutePath,
                "-m", model.absolutePath,
                "-cnv",
                "--simple-io",
                "--no-display-prompt"
            )
            builder.environment()["LD_LIBRARY_PATH"] = applicationInfo.nativeLibraryDir

            val baru = builder.start()
            proses = baru
            write = baru.outputStream.bufferedWriter()
            BacaJawaban(baru)
            Info("Engine starting...")
        }.onFailure{
            Info("Cannot start: ${it.message}")
        }
    }

    private fun BacaJawaban(p:java.lang.Process){
        var logAkhir = ""

        // log llama.cpp keluar di stderr, dipisah supaya tidak masuk chat
        val bacaLog = thread{
            runCatching{
                p.errorStream.bufferedReader().forEachLine{ logAkhir = it }
            }
        }

        thread{
            runCatching{
                val masuk = p.inputStream.reader()
                val buffer = CharArray(256)
                while(true){
                    val n = masuk.read(buffer)
                    if(n < 0) break
                    val potongan = String(buffer, 0, n)
                    runOnUiThread{
                        if(proses === p){
                            target?.let{
                                it.text = (it.text.toString() + potongan).removeSuffix("> ").trimStart()
                            }
                        }
                    }
                }
            }
            bacaLog.join()
            runOnUiThread{
                if(proses === p){
                    proses = null
                    write = null
                    Info("Engine stopped: $logAkhir")
                }
            }
        }
    }

    private fun MatikanMesin(){
        val lama = proses
        proses = null
        write = null
        target = null
        lama?.destroy()
    }

    override fun onDestroy(){
        MatikanMesin()
        super.onDestroy()
    }
}
