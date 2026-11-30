package com.madeson.asistente

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var texto: TextView
    private lateinit var estado: TextView
    private var escucharDespues = false

    private val voz = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { resultado ->
        val frases = resultado.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val frase = frases?.firstOrNull()?.lowercase(Locale.getDefault())
        if (frase != null) {
            texto.text = frase
            Comandos.ejecutar(this, frase, null)
        }
    }

    private val permisos = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { concedidos ->
        if (concedidos[Manifest.permission.RECORD_AUDIO] == true) {
            arrancarServicio()
            if (escucharDespues) escuchar()
        } else {
            Toast.makeText(this, "Necesito el micrófono", Toast.LENGTH_SHORT).show()
        }
        actualizarEstado()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construirPantalla()
        if (debeEscuchar(intent)) {
            iniciar(true)
        } else {
            arrancarServicio()
        }
    }

    override fun onResume() {
        super.onResume()
        actualizarEstado()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (debeEscuchar(intent)) iniciar(true)
    }

    private fun construirPantalla() {
        val caja = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 60, 40, 60)
        }

        val titulo = TextView(this).apply {
            text = "Elena"
            textSize = 30f
        }
        caja.addView(titulo)

        estado = TextView(this).apply {
            textSize = 16f
            setPadding(0, 20, 0, 20)
        }
        caja.addView(estado)

        texto = TextView(this).apply {
            textSize = 18f
            setPadding(0, 10, 0, 20)
        }
        caja.addView(texto)

        agregarBoton(caja, "Hablar") { iniciar(true) }
        agregarBoton(caja, "1. Dar permisos (micrófono y contactos)") { iniciar(false) }
        agregarBoton(caja, "2. Activar accesibilidad") {
            abrirAjuste(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        agregarBoton(caja, "3. Elegir Elena como asistente") {
            try {
                startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
            } catch (e: Exception) {
                abrirAjuste(Intent(Settings.ACTION_SETTINGS))
            }
        }
        agregarBoton(caja, "4. Mostrar sobre otras apps") {
            abrirAjuste(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
        agregarBoton(caja, "5. Batería: poner Sin restricciones") {
            abrirAjuste(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
        }
        agregarBoton(caja, "Encender Hey Elena") {
            arrancarServicio()
            Toast.makeText(this, "Hey Elena encendido", Toast.LENGTH_SHORT).show()
        }
        agregarBoton(caja, "Apagar Hey Elena") {
            stopService(Intent(this, EscuchaElena::class.java))
            Toast.makeText(this, "Hey Elena apagado", Toast.LENGTH_SHORT).show()
        }

        val scroll = ScrollView(this)
        scroll.addView(
            caja,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        setContentView(scroll)
    }

    private fun agregarBoton(caja: LinearLayout, titulo: String, accion: () -> Unit) {
        val b = Button(this).apply {
            text = titulo
            textSize = 16f
            setOnClickListener { accion() }
        }
        val params = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.topMargin = 16
        caja.addView(b, params)
    }

    private fun abrirAjuste(i: Intent) {
        try {
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, "No pude abrir ese ajuste", Toast.LENGTH_SHORT).show()
        }
    }

    private fun tienePermiso(p: String): Boolean {
        return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    }

    private fun actualizarEstado() {
        val micro = tienePermiso(Manifest.permission.RECORD_AUDIO)
        val contactos = tienePermiso(Manifest.permission.READ_CONTACTS)
        val habilitados = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""
        val accesibilidad = habilitados.contains(packageName)
        val sobre = Settings.canDrawOverlays(this)
        fun si(b: Boolean) = if (b) "SÍ" else "NO"
        estado.text = "Micrófono: ${si(micro)}\n" +
            "Contactos: ${si(contactos)}\n" +
            "Accesibilidad: ${si(accesibilidad)}\n" +
            "Mostrar sobre otras apps: ${si(sobre)}"
    }

    private fun debeEscuchar(i: Intent?): Boolean {
        if (i == null) return false
        return i.getBooleanExtra("escuchar", false) ||
            i.getBooleanExtra("escuchar_al_abrir", false) ||
            i.action == Intent.ACTION_ASSIST
    }

    private fun arrancarServicio() {
        if (!tienePermiso(Manifest.permission.RECORD_AUDIO)) return
        try {
            ContextCompat.startForegroundService(this, Intent(this, EscuchaElena::class.java))
        } catch (e: Exception) {
            Toast.makeText(this, "No pude activar Hey Elena", Toast.LENGTH_SHORT).show()
        }
    }

    private fun iniciar(conEscucha: Boolean) {
        escucharDespues = conEscucha
        val lista = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= 33) {
            lista.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val faltan = lista.filter { !tienePermiso(it) }
        if (faltan.isEmpty()) {
            arrancarServicio()
            if (conEscucha) escuchar()
            actualizarEstado()
        } else {
            permisos.launch(faltan.toTypedArray())
        }
    }

    private fun escuchar() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Dime qué hacer")
        }
        voz.launch(intent)
    }
}
