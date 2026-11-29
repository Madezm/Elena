package com.madeson.asistente

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator

object LucesElena {

    private var vista: LucesVista? = null
    private var animador: ValueAnimator? = null
    private val manejador = Handler(Looper.getMainLooper())
    private val ocultarLuego = Runnable { ocultar() }

    fun mostrar(contexto: Context, segundos: Long) {
        manejador.post {
            val app = contexto.applicationContext
            if (!Settings.canDrawOverlays(app)) return@post
            manejador.removeCallbacks(ocultarLuego)
            if (vista == null) {
                try {
                    val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    val v = LucesVista(app)
                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                        PixelFormat.TRANSLUCENT
                    )
                    wm.addView(v, params)
                    vista = v
                    animador = ValueAnimator.ofFloat(0f, 360f).apply {
                        duration = 3000
                        repeatCount = ValueAnimator.INFINITE
                        interpolator = LinearInterpolator()
                        addUpdateListener {
                            v.fase = it.animatedValue as Float
                            v.invalidate()
                        }
                        start()
                    }
                } catch (e: Exception) {
                    vista = null
                }
            }
            manejador.postDelayed(ocultarLuego, segundos * 1000)
        }
    }

    fun ocultar() {
        manejador.post {
            manejador.removeCallbacks(ocultarLuego)
            animador?.cancel()
            animador = null
            val v = vista
            if (v != null) {
                try {
                    val wm = v.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    wm.removeView(v)
                } catch (e: Exception) {
                }
            }
            vista = null
        }
    }

    class LucesVista(contexto: Context) : View(contexto) {
        var fase = 0f

        private val colores = intArrayOf(
            0xFF2979FF.toInt(), 0xFFFF9100.toInt(), 0xFFAA00FF.toInt(),
            0xFF00E5FF.toInt(), 0xFF2979FF.toInt()
        )
        private val brillo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 46f
            alpha = 70
        }
        private val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 12f
        }
        private val abajo = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()

            val barrido = SweepGradient(w / 2, h / 2, colores, null)
            val m = Matrix()
            m.postRotate(fase, w / 2, h / 2)
            barrido.setLocalMatrix(m)
            brillo.shader = barrido
            borde.shader = barrido

            val marco = RectF(10f, 10f, w - 10f, h - 10f)
            canvas.drawRoundRect(marco, 70f, 70f, brillo)
            canvas.drawRoundRect(marco, 70f, 70f, borde)

            abajo.shader = LinearGradient(
                0f, h - 260f, 0f, h,
                Color.TRANSPARENT, 0xCC2979FF.toInt(),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, h - 260f, w, h, abajo)
        }
    }
}
