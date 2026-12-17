package com.chessai
import android.app.*
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf

class CaptureService : Service() {
    companion object { val shot = mutableStateOf<Bitmap?>(null) }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("cap", "Захват", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "cap").setContentTitle("Снимок экрана через 5 секунд")
            .setSmallIcon(android.R.drawable.ic_menu_camera).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, 32) else startForeground(1, n)
        @Suppress("DEPRECATION") val data = intent?.getParcelableExtra<Intent>("data") ?: return START_NOT_STICKY
        val projection = getSystemService(MediaProjectionManager::class.java)
            .getMediaProjection(intent.getIntExtra("code", 0), data) ?: return START_NOT_STICKY
        val handler = Handler(Looper.getMainLooper())
        projection.registerCallback(object : MediaProjection.Callback() {}, handler)
        val m = resources.displayMetrics
        val reader = ImageReader.newInstance(m.widthPixels, m.heightPixels, PixelFormat.RGBA_8888, 3)
        val display = projection.createVirtualDisplay("cap", m.widthPixels, m.heightPixels, m.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, handler)
        handler.postDelayed({
            reader.acquireLatestImage()?.use { img ->
                val p = img.planes[0]
                val b = Bitmap.createBitmap(p.rowStride / p.pixelStride, img.height, Bitmap.Config.ARGB_8888)
                b.copyPixelsFromBuffer(p.buffer)
                shot.value = Bitmap.createBitmap(b, 0, 0, img.width, img.height)
                Toast.makeText(this, "Снимок готов, вернитесь в Chess AI", Toast.LENGTH_LONG).show()
            }
            display?.release(); reader.close(); projection.stop(); stopSelf()
        }, 5000)
        return START_NOT_STICKY
    }
}
