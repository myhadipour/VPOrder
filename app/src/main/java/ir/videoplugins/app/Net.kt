package ir.videoplugins.app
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
  fun api(path: String, token: String? = null, post: org.json.JSONObject? = null, claim: String? = null): String {
    val c = URL("$SITE/?rest_route=/vpapp/v1/$path").openConnection() as HttpURLConnection
    c.connectTimeout = 15000; c.readTimeout = 25000
    try {
      if (token != null) c.setRequestProperty("X-VP-Token", token)
      if (!claim.isNullOrEmpty()) c.setRequestProperty("X-VP-Claim", claim)
      if (post != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(post.toString().toByteArray()) } }
      if (c.responseCode >= 400) {
        val m = try { org.json.JSONObject(String(c.errorStream.readBytes())).getString("message") } catch (e: Exception) { "خطای سایت ${c.responseCode}" }
        throw ApiError(c.responseCode, m)
      }
      return c.inputStream.use { String(it.readBytes()) }
    } finally { c.disconnect() }
  }
}

class ApiError(val code: Int, message: String) : Exception(message)

// anonymous usage counts for the site's statistics page
object Track {
  private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
  fun send(c: Context, type: String, ref: Long = 0) {
    val p = c.getSharedPreferences("track", 0)
    val id = p.getString("id", null) ?: java.util.UUID.randomUUID().toString().also { p.edit().putString("id", it).apply() }
    io.execute {
      try {
        val version = c.packageManager.getPackageInfo(c.packageName, 0).versionName
        val body = org.json.JSONObject().put("device", id).put("type", type).put("ref", ref).put("info", "$version · Android ${Build.VERSION.RELEASE}")
        val con = URL("$SITE/?rest_route=/vpapp/v1/track").openConnection() as HttpURLConnection
        con.connectTimeout = 10000; con.readTimeout = 10000; con.doOutput = true
        con.setRequestProperty("Content-Type", "application/json")
        con.outputStream.use { it.write(body.toString().toByteArray()) }
        con.inputStream.close(); con.disconnect()
      } catch (e: Exception) { }
    }
  }
  // at most once in 12 hours
  fun alive(c: Context) {
    val p = c.getSharedPreferences("track", 0)
    if (System.currentTimeMillis() - p.getLong("ping", 0) < 43_200_000L) return
    p.edit().putLong("ping", System.currentTimeMillis()).apply(); send(c, "install")
  }
}

// notifies once for every new badge event of the site
object Events {
  @Synchronized
  fun check(c: Context) {
    if (!c.getSharedPreferences("prefs", 0).getBoolean("notify", true)) return
    val a = JSONArray(Net.api("news&_=" + System.currentTimeMillis()))
    val p = c.getSharedPreferences("events", 0)
    val last = p.getLong("last", -1)
    var top = maxOf(last, 0)
    val nm = c.getSystemService(NotificationManager::class.java)
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("posts", "محصولات جدید و آپدیت", NotificationManager.IMPORTANCE_HIGH))
    for (i in 0 until a.length()) {
      val e = a.getJSONObject(i); val id = e.getLong("id")
      top = maxOf(top, id)
      if (last < 0 || id <= last) continue       // first run stays quiet
      val open = PendingIntent.getActivity(c, e.getInt("post"), Intent(c, WebActivity::class.java).putExtra("url", e.getString("url")).putExtra("event", id / 1000), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
      val picture = try {
        val raw = Net.bytes(e.getString("image"))
        BitmapFactory.decodeByteArray(raw, 0, raw.size)
      } catch (x: Exception) { null }
      try {
        nm.notify(e.getInt("post"), NotificationCompat.Builder(c, "posts").setSmallIcon(R.drawable.ic_stat_vp)
          .setLargeIcon(BitmapFactory.decodeResource(c.resources, R.drawable.vp_mark))
          .setContentTitle(if (e.getString("type") == "2") "محصول آپدیت شد" else "محصول جدید منتشر شد")
          .setContentText(e.getString("title")).setColor(0xFFFFCC00.toInt())
          .setStyle(if (picture != null) NotificationCompat.BigPictureStyle().bigPicture(picture) else NotificationCompat.BigTextStyle().bigText(e.getString("title"))).setContentIntent(open).setAutoCancel(true).build())
        if (nm.areNotificationsEnabled()) Track.send(c, "received", id / 1000)
      } catch (x: SecurityException) { }
    }
    p.edit().putLong("last", top).apply()
    stories(c, nm)
  }
  // one notification for a story that was not announced yet
  private fun stories(c: Context, nm: NotificationManager) {
    val a = try { JSONArray(Net.api("stories&_=" + System.currentTimeMillis())) } catch (e: Exception) { return }
    val p = c.getSharedPreferences("events", 0)
    val last = p.getLong("story", -1)
    val all = (0 until a.length()).map { a.getJSONObject(it) }
    val newest = all.maxByOrNull { it.getLong("id") }
    val id = newest?.getLong("id") ?: 0L
    p.edit().putLong("story", maxOf(id, last, 0L)).apply()
    if (newest == null || last < 0 || id <= last) return
    if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("story", "استوری", NotificationManager.IMPORTANCE_HIGH))
    val picture = try { val raw = Net.bytes(newest.getString("image")); BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = 2 }) } catch (e: Exception) { null }
    val open = PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java).putExtra("story", true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    val n = NotificationCompat.Builder(c, "story").setSmallIcon(R.drawable.ic_stat_vp).setColor(0xFFFFCC00.toInt())
      .setContentTitle("استوری جدید Video Plugins").setContentText("برای دیدن بزن").setContentIntent(open).setAutoCancel(true)
    if (picture != null) n.setLargeIcon(picture).setStyle(NotificationCompat.BigPictureStyle().bigPicture(picture))
    try { nm.notify(-7, n.build()); if (nm.areNotificationsEnabled()) Track.send(c, "story_got", id) } catch (e: SecurityException) { }
  }

  fun schedule(c: Context) { Alarm.set(c); work(c) }
  private fun work(c: Context) = WorkManager.getInstance(c).enqueueUniquePeriodicWork("events", ExistingPeriodicWorkPolicy.KEEP,
    PeriodicWorkRequestBuilder<EventWorker>(15, TimeUnit.MINUTES).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
}

class EventWorker(c: Context, p: WorkerParameters) : Worker(c, p) {
  override fun doWork(): Result = try { Track.alive(applicationContext); Events.check(applicationContext); Result.success() } catch (e: Exception) { Result.retry() }
}

// a precise alarm between the 15 minute background jobs
class Alarm : android.content.BroadcastReceiver() {
  override fun onReceive(c: Context, i: Intent) {
    set(c)
    val pending = goAsync()
    Thread { try { Events.check(c.applicationContext) } catch (e: Exception) { } finally { pending.finish() } }.start()
  }
  companion object {
    fun set(c: Context) {
      val minutes = c.getSharedPreferences("prefs", 0).getInt("every", 5)
      val am = c.getSystemService(android.app.AlarmManager::class.java)
      val p = PendingIntent.getBroadcast(c, 1, Intent(c, Alarm::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
      val at = android.os.SystemClock.elapsedRealtime() + minutes * 60_000L
      try { am.setExactAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, at, p) }
      catch (e: SecurityException) { am.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP, at, p) }
    }
  }
}
