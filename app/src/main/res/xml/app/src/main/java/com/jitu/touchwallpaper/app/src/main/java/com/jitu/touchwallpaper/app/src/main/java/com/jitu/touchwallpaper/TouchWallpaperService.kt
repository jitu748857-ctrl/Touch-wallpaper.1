package com.jitu.touchwallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import java.io.File
import kotlin.math.exp
import kotlin.math.sin

class TouchWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = TouchEngine()

    inner class TouchEngine : Engine() {

        private val handler = Handler(Looper.getMainLooper())
        private var bitmap: Bitmap? = null
        private val points = mutableListOf<FloatArray>()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var visible = false
        private var width = 0
        private var height = 0

        private var activePoint = -1
        private var startTime = 0L
        private val duration = 700L

        private val drawRunner = object : Runnable {
            override fun run() {
                drawFrame()
            }
        }

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            setTouchEventsEnabled(true)
            loadData()
        }

        private fun loadData() {
            val img = File(filesDir, "wall.jpg")
            if (img.exists()) {
                bitmap = BitmapFactory.decodeFile(img.absolutePath)
            }
            points.clear()
            val pf = File(filesDir, "points.txt")
            if (pf.exists()) {
                val text = pf.readText().trim()
                if (text.isNotEmpty()) {
                    for (item in text.split(";")) {
                        val xy = item.split(",")
                        if (xy.size == 2) {
                            points.add(
                                floatArrayOf(xy[0].toFloat(), xy[1].toFloat())
                            )
                        }
                    }
                }
            }
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder, format: Int, w: Int, h: Int
        ) {
            super.onSurfaceChanged(holder, format, w, h)
            width = w
            height = h
            drawFrame()
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            if (v) {
                loadData()
                drawFrame()
            } else {
                handler.removeCallbacks(drawRunner)
            }
        }

        override fun onDestroy() {
            super.onDestroy()
            handler.removeCallbacks(drawRunner)
        }

        override fun onTouchEvent(event: MotionEvent) {
            if (event.action != MotionEvent.ACTION_DOWN) return
            if (width == 0 || height == 0) return
            val nx = event.x / width
            val ny = event.y / height
            var best = -1
            var bestDist = 0.12f
            for (i in points.indices) {
                val dx = points[i][0] - nx
                val dy = points[i][1] - ny
                val d = kotlin.math.sqrt(dx * dx + dy * dy)
                if (d < bestDist) {
                    bestDist = d
                    best = i
                }
            }
            if (best >= 0) {
                activePoint = best
                startTime = System.currentTimeMillis()
                vibrate()
                drawFrame()
            }
        }

        private fun vibrate() {
            val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE)
                    as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            v.vibrate(
                VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }

        private fun drawFrame() {
            handler.removeCallbacks(drawRunner)
            val holder = surfaceHolder
            val canvas: Canvas? = try {
                holder.lockCanvas()
            } catch (e: Exception) {
                null
            }
            if (canvas == null) return
            try {
                canvas.drawColor(Color.BLACK)
                val bmp = bitmap
                if (bmp != null) {
                    drawWobble(canvas, bmp)
                }
            } finally {
                holder.unlockCanvasAndPost(canvas)
            }
            if (visible && activePoint >= 0) {
                val t = System.currentTimeMillis() - startTime
                if (t < duration) {
                    handler.postDelayed(drawRunner, 16)
                } else {
                    activePoint = -1
                    handler.postDelayed(drawRunner, 16)
                }
            }
        }

        private fun drawWobble(canvas: Canvas, bmp: Bitmap) {
            val s = maxOf(
                width / bmp.width.toFloat(),
                height / bmp.height.toFloat()
            )
            val dx = (width - bmp.width * s) / 2f
            val dy = (height - bmp.height * s) / 2f

            if (activePoint < 0) {
                val m = Matrix()
                m.postScale(s, s)
                m.postTranslate(dx, dy)
                canvas.drawBitmap(bmp, m, paint)
                return
            }

            val t = (System.currentTimeMillis() - startTime).toFloat()
            val progress = (t / duration).coerceIn(0f, 1f)
            val decay = exp(-4.0 * progress).toFloat()
            val wave = sin(progress * 30f) * decay

            val cx = points[activePoint][0] * width
            val cy = points[activePoint][1] * height
            val radius = width * 0.22f

            val m = Matrix()
            m.postScale(s, s)
            m.postTranslate(dx, dy)
            canvas.drawBitmap(bmp, m, paint)

            val scaleUp = 1f + 0.10f * wave
            val srcHalf = radius / s
            val srcCx = (cx - dx) / s
            val srcCy = (cy - dy) / s
            val src = Rect(
                (srcCx - srcHalf).toInt().coerceAtLeast(0),
                (srcCy - srcHalf).toInt().coerceAtLeast(0),
                (srcCx + srcHalf).toInt().coerceAtMost(bmp.width),
                (srcCy + srcHalf).toInt().coerceAtMost(bmp.height)
            )
            val half = radius * scaleUp
            val dst = Rect(
                (cx - half).toInt(),
                (cy - half).toInt(),
                (cx + half).toInt(),
                (cy + half).toInt()
            )
            canvas.save()
            val clip = android.graphics.Path()
            clip.addCircle(cx, cy, radius, android.graphics.Path.Direction.CW)
            canvas.clipPath(clip)
            canvas.drawBitmap(bmp, src, dst, paint)
            canvas.restore()
        }
    }
}
