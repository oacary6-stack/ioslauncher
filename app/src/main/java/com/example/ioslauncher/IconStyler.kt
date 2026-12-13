package com.example.ioslauncher

import android.graphics.*
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable

/** Приводит любую иконку к единому виду: скруглённый квадрат как в iOS. */
object IconStyler {

    fun style(d: Drawable, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = size * 0.225f
        val path = Path().apply {
            addRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), r, r, Path.Direction.CW)
        }
        c.clipPath(path)

        if (d is AdaptiveIconDrawable) {
            // Слои адаптивной иконки 108dp, видимая часть 72dp -> растягиваем в 1.5 раза
            val q = size / 4
            val b = Rect(-q, -q, size + q, size + q)
            d.background?.let { it.bounds = b; it.draw(c) }
            d.foreground?.let { it.bounds = b; it.draw(c) }
        } else {
            val base = backgroundFor(d)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, 0f, 0f, size.toFloat(), lighten(base, 0.15f), base, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
            val inset = (size * 0.17f).toInt()
            d.setBounds(inset, inset, size - inset, size - inset)
            d.draw(c)
        }
        return bmp
    }

    private fun backgroundFor(d: Drawable): Int {
        val s = 24
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        d.setBounds(0, 0, s, s)
        d.draw(c)
        var rs = 0L; var gs = 0L; var bs = 0L; var n = 0
        for (y in 0 until s) for (x in 0 until s) {
            val px = bmp.getPixel(x, y)
            if (Color.alpha(px) > 128) {
                rs += Color.red(px); gs += Color.green(px); bs += Color.blue(px); n++
            }
        }
        if (n == 0) return Color.rgb(142, 142, 147)
        val avg = Color.rgb((rs / n).toInt(), (gs / n).toInt(), (bs / n).toInt())
        val light = mix(avg, Color.WHITE, 0.75f)
        val lum = (0.299 * Color.red(light) + 0.587 * Color.green(light) + 0.114 * Color.blue(light)) / 255
        // если иконка светлая и фон тоже светлый - делаем тёмный фон
        return if (lum > 0.88 && lum > 0 && n > 0 && isLight(avg)) Color.rgb(58, 58, 60) else light
    }

    private fun isLight(c: Int) =
        (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255 > 0.7

    private fun mix(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) * (1 - t) + Color.red(b) * t).toInt(),
        (Color.green(a) * (1 - t) + Color.green(b) * t).toInt(),
        (Color.blue(a) * (1 - t) + Color.blue(b) * t).toInt()
    )

    private fun lighten(c: Int, t: Float) = mix(c, Color.WHITE, t)
}
