package com.knightonnatasha.yt

/** วางภาพให้เต็มที่สุดโดยไม่เสียสัดส่วน อยู่กึ่งกลาง */
data class Fit(val x: Int, val y: Int, val w: Int, val h: Int, private val srcW: Int, private val srcH: Int) {
    /** แปลงจุดบนจอปลายทางเป็นจุดบนภาพต้นทาง (อาจอยู่นอกภาพ) */
    fun toSourceX(px: Float) = (px - x) * srcW / w
    fun toSourceY(py: Float) = (py - y) * srcH / h

    companion object {
        fun of(srcW: Int, srcH: Int, dstW: Int, dstH: Int): Fit {
            val scale = minOf(dstW.toFloat() / srcW, dstH.toFloat() / srcH)
            val w = Math.round(srcW * scale).coerceAtLeast(1)
            val h = Math.round(srcH * scale).coerceAtLeast(1)
            return Fit((dstW - w) / 2, (dstH - h) / 2, w, h, srcW, srcH)
        }
    }
}
