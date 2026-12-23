package com.madeson.asistente

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.speech.tts.TextToSpeech
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

object Comandos {

    // PEGA TU CLAVE ENTRE LAS COMILLAS (solo en esta linea)
       private const val CLAVE = " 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"

    private var voz: TextToSpeech? = null
    private var vozLista = false
    private var pendiente: String? = null

    private fun hablar(contexto: Context, texto: String) {
        if (voz == null) {
            voz = TextToSpeech(contexto.applicationContext) { estado ->
                if (estado == TextToSpeech.SUCCESS) {
                    voz?.language = Locale("es")
                    vozLista = true
                    pendiente?.let { voz?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "elena") }
                    pendiente = null
                }
            }
        }
        if (vozLista) voz?.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "elena")
        else pendiente = texto
    }

    fun ejecutar(contexto: Context, fraseOriginal: String) {
        val frase = fraseOriginal.lowercase(Locale.getDefault()).trim()

        val busqueda = extraerBusqueda(frase)
        if (busqueda != null) {
            if (frase.contains("youtube")) {
                val q = busqueda.replace(" en youtube", "").trim()
                hablar(contexto, "Buscando $q en YouTube")
                buscarEnYouTube(contexto, q)
            } else {
                hablar(contexto, "Buscando $busqueda")
                buscarEnGoogle(contexto, busqueda)
            }
            return
        }

        val contacto = extraerContacto(frase)
        if (contacto != null) {
            llamarPorWhatsApp(contexto, contacto)
            return
        }

        val app = extraerApp(frase)
        if (app != null) {
            abrirApp(contexto, app)
            return
        }

        preguntarALaIA(contexto, fraseOriginal)
    }

    private fun preguntarALaIA(contexto: Context, pregunta: String) {
        if (CLAVE == "PEGA_AQUI_TU_CLAVE") {
            aviso(contexto, "Falta poner la clave de la inteligencia")
            return
        }
        hablar(contexto, "Un momento")
        Thread {
            val respuesta = try {
                consultarIA(pregunta)
            } catch (e: Exception) {
                "No pude conectarme. Revisa internet"
            }
            Handler(Looper.getMainLooper()).post {
                aviso(contexto, respuesta)
            }
        }.start()
    }

    private fun consultarIA(pregunta: String): String {
        val url = URL("https://openrouter.ai/api/v1/chat/completions")
        val con = url.openConnection() as HttpURLConnection
        con.requestMethod = "POST"
        con.connectTimeout = 15000
        con.readTimeout = 30000
        con.setRequestProperty("Content-Type", "application/json")
        con.setRequestProperty("Authorization", "Bearer " + CLAVE)
        con.doOutput = true

        val mensajes = JSONArray()
        mensajes.put(
            JSONObject()
                .put("role", "system")
                .put(
                    "content",
                    "Eres Elena, una asistente de voz en español. Responde corto y claro, en máximo tres frases, sin símbolos ni listas."
                )
        )
        mensajes.put(
            JSONObject()
                .put("role", "user")
                .put("content", pregunta)
        )

        val cuerpo = JSONObject()
            .put("model", "openrouter/free")
            .put("messages", mensajes)

        con.outputStream.use { it.write(cuerpo.toString().toByteArray()) }

        val codigo = con.responseCode
        if (codigo == 401) return "Mi clave no funciona. Revisa que esté bien pegada"
        if (codigo == 429) return "Ya usé todas mis preguntas gratis por ahora. Intenta en un rato"
        if (codigo != 200) return "Tuve un problema. Código $codigo"

        val texto = con.inputStream.bufferedReader().use { it.readText() }
        return JSONObject(texto)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
            .trim()
    }

    private fun extraerBusqueda(frase: String): String? {
        val marcas = listOf("búscame ", "busca ", "buscar ", "búsqueme ")
        for (m in marcas) {
            val i = frase.indexOf(m)
            if (i >= 0) {
                val texto = frase.substring(i + m.length).trim()
                if (texto.isNotEmpty()) return texto
            }
        }
        return null
    }

    private fun extraerContacto(frase: String): String? {
        val marcas = listOf("llama a ", "llamar a ", "llamada a ", "llámale a ")
        for (m in marcas) {
            val i = frase.indexOf(m)
            if (i >= 0) {
                val nombre = frase.substring(i + m.length)
                    .replace(" por whatsapp", "")
                    .replace(" en whatsapp", "")
                    .trim()
                if (nombre.isNotEmpty()) return nombre
            }
        }
        return null
    }

    private fun extraerApp(frase: String): String? {
        val marcas = listOf("abre ", "abrir ", "abra ", "ejecuta ")
        for (m in marcas) {
            val i = frase.indexOf(m)
            if (i >= 0) {
                return frase.substring(i + m.length)
                    .replace("la aplicación de ", "")
                    .replace("la aplicación ", "")
                    .replace("la app de ", "")
                    .replace("la app ", "")
                    .replace("el ", "")
                    .replace("la ", "")
                    .trim()
            }
        }
        return null
    }

    private fun limpiarNombre(texto: String): String {
        var t = texto.lowercase(Locale.getDefault()).replace(" ", "")
        t = t.replace("tictoc", "tiktok").replace("tiktoc", "tiktok").replace("ticktock", "tiktok")
        return t
    }

    private fun abrirApp(contexto: Context, nombre: String) {
        val pm = contexto.packageManager
        val lanzador = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val buscado = limpiarNombre(nombre)
        val app = pm.queryIntentActivities(lanzador, 0).firstOrNull {
            limpiarNombre(it.loadLabel(pm).toString()).contains(buscado)
        }
        val abrir = app?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
        if (abrir != null) {
            hablar(contexto, "Abriendo $nombre")
            contexto.startActivity(abrir)
        } else {
            aviso(contexto, "No encontré $nombre")
        }
    }

    private fun buscarEnGoogle(contexto: Context, texto: String) {
        val q = URLEncoder.encode(texto, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        contexto.startActivity(intent)
    }

    private fun buscarEnYouTube(contexto: Context, texto: String) {
        val q = URLEncoder.encode(texto, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$q"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        contexto.startActivity(intent)
    }

    private fun llamarPorWhatsApp(contexto: Context, nombre: String) {
        val numero = buscarNumero(contexto, nombre)
        if (numero == null) {
            aviso(contexto, "No encontré a $nombre en tus contactos")
            return
        }
        val limpio = numero.filter { it.isDigit() }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$limpio"))
        intent.setPackage("com.whatsapp")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            LlamadaAccesibilidad.pedirLlamada()
            contexto.startActivity(intent)
            aviso(contexto, "Llamando a $nombre por WhatsApp")
        } catch (e: Exception) {
            aviso(contexto, "No pude abrir WhatsApp")
        }
    }

    private fun buscarNumero(contexto: Context, nombre: String): String? {
        val cursor = contexto.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null, null, null
        ) ?: return null
        cursor.use {
            while (it.moveToNext()) {
                val n = it.getString(0)?.lowercase(Locale.getDefault()) ?: continue
                if (n.contains(nombre)) return it.getString(1)
            }
        }
        return null
    }

    private fun aviso(contexto: Context, texto: String) {
        Toast.makeText(contexto, texto, Toast.LENGTH_LONG).show()
        hablar(contexto, texto)
    }
}
