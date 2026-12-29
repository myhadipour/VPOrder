package ir.videoplugins.store
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

const val SITE = "https://www.video-plugins.ir"

object Net {
  fun bytes(url: String): ByteArray {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 12000; c.readTimeout = 15000
    try { return c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
  }
  fun api(path: String) = String(bytes("$SITE/?rest_route=/vpapp/v1/$path"))
}

// notifies once for every new badge event of the site
object Events {
  @Synchronized
  fun check(c: Context) {
    val a = JSONArray(Net.api("events&_=" + System.currentTimeMillis()))
    val p = c.getSharedPreferences("events", 0)
    val last = p.getLong("last", -1)
    var top = maxOf(last, 0)
    val nm = c.getSystemService(NotificationManager::class.java)
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("posts", "محصولات جدید و آپدیت", NotificationManager.IMPORTANCE_HIGH))
    for (i in 0 until a.length()) {
      val e = a.getJSONObject(i); val id = e.getLong("id")
      top = maxOf(top, id)
      if (last < 0 || id <= last) continue       // first run stays quiet
      val open = PendingIntent.getActivity(c, e.getInt("post"), Intent(c, WebActivity::class.java).putExtra("url", e.getString("url")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
      try {
        nm.notify(e.getInt("post"), NotificationCompat.Builder(c, "posts").setSmallIcon(R.drawable.ic_stat_vp)
          .setLargeIcon(BitmapFactory.decodeResource(c.resources, R.drawable.vp_mark))
          .setContentTitle(if (e.getString("type") == "2") "محصول آپدیت شد" else "محصول جدید منتشر شد")
          .setContentText(e.getString("title")).setContentIntent(open).setAutoCancel(true).build())
      } catch (x: SecurityException) { }
    }
    p.edit().putLong("last", top).apply()
  }
  fun schedule(c: Context) = WorkManager.getInstance(c).enqueueUniquePeriodicWork("events", ExistingPeriodicWorkPolicy.KEEP,
    PeriodicWorkRequestBuilder<EventWorker>(15, TimeUnit.MINUTES).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
}

class EventWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
  override fun doWork(): Result = try { Events.check(applicationContext); Result.success() } catch (e: Exception) { Result.retry() }
}
