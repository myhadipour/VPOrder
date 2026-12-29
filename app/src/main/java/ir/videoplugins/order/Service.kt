package ir.videoplugins.order
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

// keeps the app alive (Xiaomi kills plain alarms) and checks the site on a steady loop
class WatchService : Service() {
  @Volatile private var alive = false

  override fun onBind(i: Intent?): IBinder? = null

  override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
    val s = Store(this)
    if (s.token == null || !s.live) { stopSelf(); return START_NOT_STICKY }
    if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java)
      .createNotificationChannel(NotificationChannel("live", "بررسی دائمی سفارش‌ها", NotificationManager.IMPORTANCE_LOW))
    val n = NotificationCompat.Builder(this, "live").setSmallIcon(R.drawable.ic_stat_vp).setContentTitle("VP Order روشن است")
      .setContentText("سفارش‌های سایت بررسی می‌شوند").setOngoing(true)
      .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()
    if (Build.VERSION.SDK_INT >= 34) startForeground(5, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(5, n)
    if (!alive) {
      alive = true
      val c = applicationContext
      Thread {
        while (alive && Store(c).token != null) {
          try { Checker.run(c, quick = true) } catch (e: Exception) { }
          try { Thread.sleep(Store(c).every.coerceAtLeast(1) * 60_000L) } catch (e: InterruptedException) { break }
        }
      }.start()
    }
    return START_STICKY
  }

  override fun onDestroy() { alive = false; super.onDestroy() }

  companion object {
    fun start(c: Context) {
      if (Crash.file(c).exists()) return
      if (!Store(c).live) { c.stopService(Intent(c, WatchService::class.java)); return }
      try {
        val i = Intent(c, WatchService::class.java)
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
      } catch (e: Exception) { }   // the system may refuse from the background; alarms still run
    }
  }
}

// when the site was last read successfully, so a silent failure is visible
object Health {
  private fun p(c: Context) = c.getSharedPreferences("health", Context.MODE_PRIVATE)
  fun ok(c: Context) = p(c).edit().putLong("ok", System.currentTimeMillis()).remove("err").apply()
  fun fail(c: Context, m: String) = p(c).edit().putString("err", m).apply()
  fun last(c: Context) = p(c).getLong("ok", 0L)
  fun error(c: Context) = p(c).getString("err", "").orEmpty()
}
