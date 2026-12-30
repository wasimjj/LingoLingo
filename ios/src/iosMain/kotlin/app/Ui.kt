package com.multilingo.app.ui.soft

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect

/** The paint of a soft shadow: a blurred rounded rectangle. */
internal class BlurredRect(color: Color, blur: Float) {
    private val paint = Paint().apply {
        isAntiAlias = true
        this.color = color.toArgb()
        if (blur > 0f) maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, blur * .57735f + .5f) // Android's radius as Skia's sigma
    }

    fun draw(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, radius: Float) {
        canvas.nativeCanvas.drawRRect(RRect.makeLTRB(left, top, right, bottom, radius), paint)
    }

    companion object { const val supported = true }
}
