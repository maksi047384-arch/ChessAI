package com.chessai
import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc

object Vision {
    private var templates = listOf<Pair<Char, Mat>>()
    val ready get() = templates.isNotEmpty()

    private fun cells(bmp: Bitmap): List<Mat> {
        val src = Mat(); Utils.bitmapToMat(bmp, src)
        val gray = Mat(); Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
        val edges = Mat(); Imgproc.Canny(gray, edges, 30.0, 90.0)
        Imgproc.dilate(edges, edges, Mat())
        val contours = mutableListOf<MatOfPoint>()
        Imgproc.findContours(edges, contours, Mat(), Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
        val side = minOf(gray.cols(), gray.rows())
        val board = contours.map { Imgproc.boundingRect(it) }
            .filter { it.width > side * 0.6 && kotlin.math.abs(it.width - it.height) < it.width * 0.03 }
            .maxByOrNull { it.area() }
            ?: Rect((gray.cols() - side) / 2, (gray.rows() - side) / 2, side, side)
        val full = Mat(); Imgproc.resize(Mat(gray, board), full, Size(512.0, 512.0))
        return (0..63).map { i ->
            val c = Mat(full, Rect(i % 8 * 64 + 4, i / 8 * 64 + 4, 56, 56)).clone()
            val px = ByteArray(56 * 56); c.get(0, 0, px)
            val bg = px[28 * 56 + 1].toInt() and 255
            for (j in px.indices) if (kotlin.math.abs((px[j].toInt() and 255) - bg) < 25) px[j] = 128.toByte()
            c.put(0, 0, px); c
        }
    }

    /** bmp: начальная позиция в нужной теме доски */
    fun calibrate(bmp: Bitmap, flipped: Boolean) {
        val c = cells(bmp)
        templates = (0..63).map { START[it] to c[if (flipped) 63 - it else it] }
    }

    fun recognize(bmp: Bitmap, flipped: Boolean): String {
        val s = cells(bmp).map { c -> templates.minBy { Core.norm(c, it.second, Core.NORM_L1) }.first }
            .joinToString("")
        return if (flipped) s.reversed() else s
    }
}
