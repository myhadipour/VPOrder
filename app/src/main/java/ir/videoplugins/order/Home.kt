package ir.videoplugins.order
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout

// the dashboard above the list of the last 15 orders
fun MainActivity.dashboard(box: LinearLayout) {
  val cur = orders.firstOrNull()?.cur.orEmpty()
  val paid = orders.filter { it.done }
  fun sum(from: Int, to: Int) = paid.filter { daysAgo(it.created) in from..to }.sumOf { it.total }
  val today = orders.filter { daysAgo(it.created) == 0 }
  val now = System.currentTimeMillis()

  val white = 0xFFFFFFFF.toInt(); val soft = 0xCCFFFFFF.toInt()
  box.addView(LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(10))
    background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF07905B.toInt(), 0xFF046441.toInt())).apply {
      cornerRadius = dp(22).toFloat(); setStroke(dp(1), 0x66FFFFFF, dp(5).toFloat(), dp(3).toFloat()) }
    val y = sum(1, 1)
    addView(tv("فروش امروز · ${today.count { it.done }.toString().fa()} موفق از ${today.size.toString().fa()}", 11f, soft))
    addView(tv(moneyText(sum(0, 0), cur), 26f, 0xFFFFCC00.toInt(), true))
    addView(tv("دیروز ${moneyText(y, cur)}", 11f, soft))
    val days = DoubleArray(7) { sum(it, it) }
    addView(WeekChart(context, days, (0..6).map { weekLetter(now - it * 86_400_000L) }, 0xFFFFCC00.toInt(), 0x33FFFFFF, soft), LinearLayout.LayoutParams(-1, dp(78)).apply { topMargin = dp(6) })
  }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

  val todo = orders.count { it.unfinished && it.phone.isNotEmpty() && daysAgo(it.created) <= 2 && !s.contacted(it.id) && !FollowRule.skip(it, orders) }
  // pastel tiles with dashed borders, like the category row of the site
  fun cell(icon: Int, label: String, value: String, color: Int, kind: String) = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), dp(9), dp(10), dp(9))
    background = ripple(pill(color and 0xFFFFFF or 0x1A000000, 16).apply { setStroke(dp(1), color and 0xFFFFFF or 0x66000000, dp(4).toFloat(), dp(3).toFloat()) }, color, 40)
    addView(android.widget.ImageView(context).apply { setImageResource(icon); setColorFilter(color) }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(8) })
    addView(LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      addView(tv(value, 13f, p.text, true)); addView(tv(label, 10f, p.sub))
    }, LinearLayout.LayoutParams(0, -2, 1f))
    setOnClickListener { openOrders(kind) }
  }
  listOf(
    listOf(cell(R.drawable.i_chart, "۷ روز", moneyText(sum(0, 6), cur), 0xFF2F6FED.toInt(), "ok"), cell(R.drawable.i_bag, "۳۰ روز", moneyText(sum(0, 29), cur), 0xFF8B5CF6.toInt(), "ok")),
    listOf(cell(R.drawable.i_sms, "منتظر پیگیری", todo.toString().fa(), 0xFFF2602F.toInt(), "muted"), cell(R.drawable.i_clock, "در پرداخت امروز", today.count { it.kind == "info" }.toString().fa(), 0xFF0EA5A0.toInt(), "info"))
  ).forEach { pair ->
    box.addView(LinearLayout(this).apply {
      pair.forEachIndexed { i, v -> addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = dp(8) }) }
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
  }
}
