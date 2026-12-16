package com.jitu.touchwallpaper

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import java.io.File

class MainActivity : Activity() {

    private var bitmap: Bitmap? = null
    private val points = mutableListOf<FloatArray>()
    private lateinit var preview: PreviewView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL

        preview = PreviewView()
        root.addView(preview, LinearLayout.LayoutParams(-1, 0, 1f))

        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER

        val pick = Button(this)
        pick.text = "Photo"
        val undo = Button(this)
        undo.text = "Undo"
        val save = Button(this)
        save.text = "Set wallpaper"
        row.addView(pick)
        row.addView(undo)
        row.addView(save)
        root.addView(row)
        setContentView(root)

        pick.setOnClickListener {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "image/*"
            startActivityForResult(i, 1)
        }
        undo.setOnClickListener {
            if (points.isNotEmpty()) points.removeAt(points.size - 1)
            preview.invalidate()
        }
        save.setOnClickListener { saveAndApply() }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) loadImage(uri)
        }
    }

    private fun loadImage(uri: Uri) {
        val input = contentResolver.openInputStream(uri) ?: return
        val opts = BitmapFactory.Options()
        opts.inSampleSize = 2
        val bmp = BitmapFactory.decodeStream(input, null, opts)
        input.close()
        if (bmp == null) return
        bitmap = bmp
        points.clear()
        preview.invalidate()
    }

    private fun saveAndApply() {
        val bmp = bitmap
        if (bmp == null) {
            Toast.makeText(this, "Pick a photo first", Toast.LENGTH_SHORT).show()
            return
        }
        File(filesDir, "wall.jpg").outputStream().use {
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, it)
        }
        val text = points.joinToString(";") { "${it[0]},${it[1]}" }
        File(filesDir, "points.txt").writeText(text)

        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        intent.putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(this, TouchWallpaperService::class.java)
        )
        startActivity(intent)
    }

    inner class PreviewView : View(this@MainActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(Color.BLACK)
            val bmp = bitmap ?: return
            val s = maxOf(width / bmp.width.toFloat(), height / bmp.height.toFloat())
            val dx = (width - bmp.width * s) / 2f
            val dy = (height - bmp.height * s) / 2f
            canvas.save()
            canvas.translate(dx, dy)
            canvas.scale(s, s)
            canvas.drawBitmap(bmp, 0f, 0f, null)
            canvas.restore()
            paint.color = Color.argb(200, 255, 80, 80)
            for (p in points) {
                canvas.drawCircle(p[0] * width, p[1] * height, 36f, paint)
            }
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.action == MotionEvent.ACTION_DOWN && bitmap != null) {
                points.add(floatArrayOf(e.x / width, e.y / height))
                invalidate()
            }
            return true
        }
    }
}
