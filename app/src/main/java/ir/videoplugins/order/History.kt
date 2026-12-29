package ir.videoplugins.order
import android.content.Context
import java.io.File

// all orders of the site, kept on the phone; only the newest page is polled after the first download
object History {
  @Volatile var state = ""
  @Volatile private var running = false
  @Volatile private var nextTry = 0L
  private var cache: MutableMap<Int, Order>? = null

  private fun file(c: Context) = File(c.filesDir, "history.json")
  private fun pref(c: Context) = c.getSharedPreferences("history", Context.MODE_PRIVATE)

  private fun all(c: Context): MutableMap<Int, Order> =
    cache ?: Store(c).unpack(try { file(c).readText() } catch (e: Exception) { "[]" }).associateBy { it.id }.toMutableMap().also { cache = it }

  @Synchronized
  fun merge(c: Context, fresh: List<Order>): List<Order> {
    val m = all(c); fresh.forEach { m[it.id] = it }
    return m.values.sortedByDescending { it.created }
  }

  private fun save(c: Context) = synchronized(this) { file(c).writeText(Store(c).pack(all(c).values.toList())) }

  fun sync(ctx: Context, update: (List<Order>) -> Unit) {
    val c = ctx.applicationContext
    val pr = pref(c)
    if (running || System.currentTimeMillis() < nextTry || pr.getBoolean("done", false)) return
    val s = Store(c); val token = s.token ?: return
    running = true
    Thread {
      try {
        var page = pr.getInt("page", 2)
        var count = 0
        while (count < 20 && s.token == token) {     // at most 20 pages per run, the rest next time
          val list = Api.orders(s.base, token, 50, page = page)
          if (s.token != token) break
          val before = synchronized(this) { all(c).size }
          val merged = merge(c, list)
          if (list.isEmpty() || list.size < 50) { pr.edit().putBoolean("done", true).apply(); state = ""; save(c); update(merged); break }
          if (merged.size == before && page == 2) { state = "افزونه سایت صفحه‌بندی ندارد؛ فقط سفارش‌های آخر نمایش داده می‌شود"; nextTry = Long.MAX_VALUE; break }
          page++; count++
          pr.edit().putInt("page", page).apply(); save(c)
          state = "در حال دریافت سفارش‌های قدیمی‌تر: ${merged.size} سفارش".fa()
          update(merged)
          Thread.sleep(1500)
        }
      } catch (e: Exception) { state = "دریافت سفارش‌های قدیمی متوقف شد؛ بعدا ادامه می‌یابد"; nextTry = System.currentTimeMillis() + 600_000L }
      running = false
    }.start()
  }

  @Synchronized
  fun clear(c: Context) { cache = null; nextTry = 0; file(c).delete(); pref(c).edit().clear().apply(); state = "" }
}
