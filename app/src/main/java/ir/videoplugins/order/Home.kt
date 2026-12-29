package ir.videoplugins.order
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout

// the dashboard above the list of the last 15 orders
fun MainActivity.dashboard(box: LinearLayout) {
  val cur = orders.firstOrNull()?.cur.orEmpty()
  val paid = orders.filter { it.done }
  fun sum(from: Int, to: Int) = paid.filter { daysAgo(it.created) in from..to }.sumOf { it.total }
  val today = orders.filter { daysAgo(it.created) == 0 }
  val now = System.currentTimeMillis()

  val blocked = !getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
  val last = Health.last(this); val err = Health.error(this)
  val bad = blocked || err.isNotEmpty() || now - last > (s.every + 10) * 60_000L
  val state = when {
    blocked -> "اعلان برنامه خاموش است؛ برای روشن کردن بزن"
    err.isNotEmpty() -> "خطا در بررسی: $err"
    last == 0L -> "هنوز بررسی انجام نشده"
    else -> "آخرین بررسی موفق: ${((now - last) / 60_000L).toString().fa()} دقیقه پیش"
  }
  box.addView(tv("● $state", 11f, if (bad) 0xFFE5484D.toInt() else p.green, true).apply {
    setPadding(dp(14), dp(9), dp(14), dp(9)); background = pill(p.card, 14, 1, p.line)
    setOnClickListener { if (blocked) startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName"))) else load(true) }
  }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

  val white = 0xFFFFFFFF.toInt(); val soft = 0xB3FFFFFF.toInt()
  box.addView(LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(14))
    background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF2B2E3D.toInt(), 0xFF101116.toInt())).apply { cornerRadius = dp(28).toFloat() }
    addView(tv("فروش امروز", 12f, soft))
    addView(tv(moneyText(sum(0, 0), cur), 32f, p.accent, true).apply { setPadding(0, dp(2), 0, 0) })
    val y = sum(1, 1)
    addView(tv("${today.count { it.done }.toString().fa()} موفق از ${today.size.toString().fa()} سفارش  ·  دیروز ${moneyText(y, cur)}", 11f, soft))
    val days = DoubleArray(7) { sum(it, it) }
    addView(WeekChart(context, days, (0..6).map { weekLetter(now - it * 86_400_000L) }, p.accent, 0x22FFFFFF, soft), LinearLayout.LayoutParams(-1, dp(110)).apply { topMargin = dp(12) })
  }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

  val todo = orders.count { it.unfinished && it.phone.isNotEmpty() && daysAgo(it.created) <= 2 && !s.contacted(it.id) && !FollowRule.skip(it, orders) }
  fun cell(label: String, value: String, kind: String) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = ripple(pill(p.card, 20, 1, p.line), p.text, 25); setPadding(dp(8), dp(13), dp(8), dp(13))
    addView(tv(value, 15f, p.text, true).apply { gravity = Gravity.CENTER })
    addView(tv(label, 10f, p.sub).apply { gravity = Gravity.CENTER })
    setOnClickListener { openOrders(kind) }
  }
  listOf(listOf(cell("۷ روز اخیر", moneyText(sum(0, 6), cur), "ok"), cell("۳۰ روز اخیر", moneyText(sum(0, 29), cur), "ok")),
    listOf(cell("منتظر پیگیری", todo.toString().fa(), "muted"), cell("در حال پرداخت امروز", today.count { it.kind == "info" }.toString().fa(), "info"))).forEach { pair ->
    box.addView(LinearLayout(this).apply {
      pair.forEachIndexed { i, v -> addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = dp(10) }) }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
  }
}
