package com.multilingo.app.ui.soft

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.os.Build
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb

/** The paint of a soft shadow: a blurred rounded rectangle. */
internal class BlurredRect(color: Color, blur: Float) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        if (supported && blur > 0f) maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
    }

    fun draw(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, radius: Float) =
        canvas.nativeCanvas.drawRoundRect(left, top, right, bottom, radius, radius, paint)

    companion object { val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P }
}
