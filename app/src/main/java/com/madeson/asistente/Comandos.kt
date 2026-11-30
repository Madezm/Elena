package com.madeson.asistente

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer

object Comandos {

    // PEGA TU CLAVE ENTRE LAS COMILLAS (solo en esta linea)
    private const val CLAVE = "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"

    private fun hablar(tts: TextToSpeech?, texto: String) {
        tts?.speak(texto, TextToSpeech.QUEUE_FLUSH, null, "elena")
    }

    private fun limpiarNombre(texto: String): String {
        val sinAcentos = Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return sinAcentos
            .replace("tic toc", "tiktok")
            .replace("tik tok", "tiktok")
            .replace(" ", "")
    }

    private fun abrirApp(context: Context, nombre: String): Boolean {
        val buscado = limpiarNombre(nombre)
        val pm = context.packageManager
        val intentBase = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intentBase, 0)
        for (info in apps) {
            val etiqueta = limpiarNombre(info.loadLabel(pm).toString())
            if (etiqueta.contains(buscado) || buscado.contains(etiqueta)) {
                val lanzar = pm.getLaunchIntentForPackage(info.activityInfo.packageName)
                if (lanzar != null) {
                    lanzar.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(lanzar)
                    return true
                }
            }
        }
        return false
    }

    private fun buscarEnGoogle(context: Context, consulta: String) {
        val url = "https://www.google.com/search?q=" + URLEncoder.encode(consulta, "UTF-8")
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }

    private fun buscarEnYoutube(context: Context, consulta: String) {
        val url = "https://www.youtube.com/results?search_query=" + URLEncoder.encode(consulta, "UTF-8")
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }

    private fun consultarIA(pregunta: String): String {
        if (CLAVE == "PEGA_AQUI_TU_CLAVE") {
            return "Falta poner mi clave de inteligencia en el codigo."
        }
        return try {
            val url = URL("https://openrouter.ai/api/v1/chat/completions")
            val con = url.openConnection() as HttpURLConnection
            con.requestMethod = "POST"
            con.connectTimeout = 15000
            con.readTimeout = 30000
            con.setRequestProperty("Content-Type", "application/json")
            con.setRequestProperty("Authorization", "Bearer " + CLAVE)
            con.doOutput = true

            val mensajes = JSONArray()
            mensajes.put(JSONObject()
                .put("role", "system")
                .put("content", "Eres Elena, una asistente de voz en español. Responde corto y claro, en máximo tres frases, sin símbolos ni listas."))
            mensajes.put(JSONObject()
                .put("role", "user")
                .put("content", pregunta))

            val cuerpo = JSONObject()
                .put("model", "openrouter/free")
                .put("messages", mensajes)

            con.outputStream.use { it.write(cuerpo.toString().toByteArray()) }

            val codigo = con.responseCode
            if (codigo == 401) return "Mi clave no funciona. Revisa que este bien pegada."
            if (codigo == 429) return "Ya use todas mis preguntas gratis por ahora. Intenta en un rato."
            if (codigo != 200) return "Tuve un problema. Codigo " + codigo

            val texto = con.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(texto)
            json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
                .trim()
        } catch (e: Exception) {
            "No pude conectarme. Revisa internet."
        }
    }

    fun ejecutar(context: Context, frase: String, tts: TextToSpeech?) {
        val f = frase.lowercase().trim()

        when {
            f.startsWith("abre ") || f.startsWith("abrir ") -> {
                val nombre = f.substringAfter(" ")
                if (abrirApp(context, nombre)) {
                    hablar(tts, "Abriendo " + nombre)
                } else {
                    hablar(tts, "No encontre " + nombre)
                }
            }
            f.contains("youtube") && (f.startsWith("busca") || f.startsWith("buscar")) -> {
                val q = f.substringAfter("busca").replace("en youtube", "").replace("youtube", "").trim()
                hablar(tts, "Buscando en YouTube")
                buscarEnYoutube(context, q)
            }
            f.startsWith("busca ") || f.startsWith("buscar ") -> {
                val q = f.substringAfter(" ").trim()
                hablar(tts, "Buscando " + q)
                buscarEnGoogle(context, q)
            }
            else -> {
                Thread {
                    val respuesta = consultarIA(frase)
                    hablar(tts, respuesta)
                }.start()
            }
        }
    }
}
