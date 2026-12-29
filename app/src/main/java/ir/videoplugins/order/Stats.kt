package ir.videoplugins.order
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import java.util.Calendar
import java.util.Locale

// the statistics screen; amounts are in Toman, the unit is written once at the top
object Stats {
  fun build(box: LinearLayout, p: Palette, orders: List<Order>, range: Int, state: String, pick: (Int) -> Unit) {
    val c = box.context
    val cur = orders.firstOrNull()?.cur.orEmpty().uppercase()
    fun num(v: Double) = String.format(Locale.US, "%,.0f", if (cur == "IRR" || cur == "RIAL") v / 10 else v).fa()
    fun int(n: Int) = n.toString().fa()
    fun note(t: String) = box.addView(c.tv(t, 11f, p.sub).apply { setPadding(c.dp(4), 0, c.dp(4), c.dp(10)) })
    fun card() = LinearLayout(c).apply {
      orientation = LinearLayout.VERTICAL; background = c.pill(p.card, 20, 1, p.line); setPadding(c.dp(16), c.dp(12), c.dp(16), c.dp(12))
      box.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = c.dp(12) })
    }
    fun title(t: String) = c.tv(t, 13f, p.text, true).apply { setPadding(c.dp(4), c.dp(4), c.dp(4), c.dp(8)); box.addView(this) }
    fun row(k: LinearLayout, name: String, value: String, share: Double = -1.0) {
      k.addView(LinearLayout(c).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(0, c.dp(7), 0, c.dp(3))
        addView(c.tv(name, 12f, p.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = c.dp(8) })
        addView(c.tv(value, 12f, p.text, true))
      })
      if (share >= 0) k.addView(LinearLayout(c).apply {
        background = c.pill(p.field, 4); weightSum = 1f
        addView(View(c).apply { background = c.pill(p.accent, 4) }, LinearLayout.LayoutParams(0, -1, share.toFloat().coerceIn(0f, 1f)))
      }, LinearLayout.LayoutParams(-1, c.dp(5)))
    }
    // two tiles per row, so long amounts never get cut off
    fun tiles(items: List<Pair<String, String>>) = items.chunked(2).forEach { pair ->
      box.addView(LinearLayout(c).apply {
        pair.forEachIndexed { i, (label, value) ->
          addView(LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = c.pill(p.card, 18, 1, p.line); setPadding(c.dp(8), c.dp(12), c.dp(8), c.dp(12))
            addView(c.tv(value, 17f, p.text, true).apply { gravity = Gravity.CENTER })
            addView(c.tv(label, 11f, p.sub).apply { gravity = Gravity.CENTER })
          }, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) marginStart = c.dp(10) })
        }
      }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = c.dp(10) })
    }

    box.addView(LinearLayout(c).apply {
      listOf(1 to "امروز", 7 to "۷ روز", 30 to "۳۰ روز", 90 to "۹۰ روز", 0 to "همه").forEach { (days, name) ->
        val on = days == range
        addView(c.tv(name, 12f, if (on) p.onAccent else p.text, on).apply {
          gravity = Gravity.CENTER; setPadding(0, c.dp(8), 0, c.dp(8)); background = c.pill(if (on) p.accent else p.card, 14)
          setOnClickListener { pick(days) }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = c.dp(3); marginEnd = c.dp(3) })
      }
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = c.dp(10) })
    note("مبالغ به تومان · ${int(orders.size)} سفارش دریافت شده")
    if (state.isNotEmpty()) note(state)

    val list = if (range == 0) orders else orders.filter { daysAgo(it.created) in 0 until range }
    val paid = list.filter { it.done && it.total > 0 }
    val total = paid.sumOf { it.total }
    val lost = list.filter { !it.done }
    fun who(o: Order) = FollowRule.phoneKey(o.phone).ifEmpty { o.email.lowercase().ifEmpty { o.id.toString() } }
    val buyers = paid.groupBy { who(it) }
    var change = "—"
    if (range > 0) {
      // same length of time, cut at the same hour of the day, and only when the data reaches that far back
      val span = range * 86_400_000L
      val start = midnight(System.currentTimeMillis()) - (range - 1) * 86_400_000L
      val covered = orders.any { it.created < start - span }
      val prev = if (!covered) 0.0 else orders.filter { it.done && it.created >= start - span && it.created <= System.currentTimeMillis() - span }.sumOf { it.total }
      if (prev > 0) change = (if (total >= prev) "▲ " else "▼ ") + int(Math.round(Math.abs(total - prev) * 100 / prev).toInt()) + "٪"
    }
    tiles(listOf(
      "فروش" to num(total), "نسبت به دوره قبل" to change,
      "سفارش موفق" to int(paid.size), "همه سفارش‌ها" to int(list.size),
      "میانگین هر خرید" to num(if (paid.isEmpty()) 0.0 else total / paid.size), "نرخ تکمیل پرداخت" to int(if (list.isEmpty()) 0 else paid.size * 100 / list.size) + "٪",
      "خریداران" to int(buyers.size), "خریداران تکراری" to int(buyers.count { it.value.size > 1 }),
      "ناتمام" to int(lost.count { it.unfinished }), "مبلغ ناتمام" to num(lost.filter { it.unfinished }.sumOf { it.total }),
      "ناموفق یا مسترد" to int(lost.count { !it.unfinished }), "سفارش رایگان" to int(list.count { it.done && it.total <= 0 })
    ))
    title("نتیجه پیگیری")
    val res = Follow.results(c, orders, if (range == 0) 0L else midnight(System.currentTimeMillis()) - (range - 1) * 86_400_000L)
    val k0 = card()
    if (res.isEmpty()) k0.addView(c.tv("از این به بعد هر پیگیری ثبت می‌شود و نتیجه‌اش اینجا می‌آید", 12f, p.sub))
    else {
      row(k0, "فروش برگشته", num(res.sumOf { it.money }))
      res.forEach { row(k0, "${it.label}: ${int(it.bought)} خرید از ${int(it.sent)} پیام", int(it.bought * 100 / maxOf(1, it.sent)) + "٪", it.bought.toDouble() / maxOf(1, it.sent)) }
      k0.addView(c.tv("خرید تا ۷ روز بعد از پیام حساب می‌شود؛ شاید بعضی بدون پیام هم می‌خریدند", 10f, p.sub).apply { setPadding(0, c.dp(8), 0, 0) })
    }
    if (list.isEmpty()) return

    // chart: the last 7 days
    val now = System.currentTimeMillis()
    val sums = DoubleArray(7)
    for (o in orders) { val d = daysAgo(o.created); if (d in 0..6 && o.done) sums[d] += o.total }
    title("نمودار ۷ روز اخیر")
    card().addView(WeekChart(c, sums, (0..6).map { weekLetter(now - it * 86_400_000L) }, p.accent, p.line, p.sub), LinearLayout.LayoutParams(-1, c.dp(130)))

    title("جزئیات روزانه")
    card().let { k -> (0..6).forEach { d ->
      val day = paid.filter { daysAgo(it.created) == d }
      if (range == 0 || d < range) row(k, dayLabel(System.currentTimeMillis() - d * 86_400_000L) + " · " + int(day.size) + " فروش", num(day.sumOf { it.total }))
    } }
    orders.minOfOrNull { it.created }?.let { note("قدیمی‌ترین سفارش دریافت‌شده: " + dayLabel(it)) }

    fun cal(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }
    fun bars(head: String, data: List<Pair<String, Double>>) {
      if (data.isEmpty()) return
      title(head); val k = card(); val max = data.maxOf { it.second }.coerceAtLeast(1.0)
      data.forEach { (n, v) -> row(k, n, num(v), v / max) }
    }
    bars("فروش ماهانه", orders.filter { it.done }.groupBy {
      val d = cal(it.created); val j = jalali(d.get(Calendar.YEAR), d.get(Calendar.MONTH) + 1, d.get(Calendar.DAY_OF_MONTH)); j.first * 100 + j.second
    }.entries.sortedByDescending { it.key }.take(6).map { e -> "${months[e.key % 100 - 1]} ${int(e.key / 100)}" to e.value.sumOf { it.total } })

    val week = listOf(Calendar.SATURDAY to "شنبه", Calendar.SUNDAY to "یکشنبه", Calendar.MONDAY to "دوشنبه", Calendar.TUESDAY to "سه‌شنبه", Calendar.WEDNESDAY to "چهارشنبه", Calendar.THURSDAY to "پنجشنبه", Calendar.FRIDAY to "جمعه")
    bars("فروش بر اساس روز هفته", week.map { (day, n) -> n to paid.filter { cal(it.created).get(Calendar.DAY_OF_WEEK) == day }.sumOf { it.total } })
    bars("فروش بر اساس ساعت", listOf("بامداد (۰ تا ۶)", "صبح (۶ تا ۱۲)", "ظهر و عصر (۱۲ تا ۱۸)", "شب (۱۸ تا ۲۴)").mapIndexed { i, n ->
      n to paid.filter { cal(it.created).get(Calendar.HOUR_OF_DAY) / 6 == i }.sumOf { it.total } })

    val products = paid.flatMap { it.items }.map { it.split(" × ") }.groupBy { it[0].trim() }
      .map { e -> e.key to e.value.sumOf { it.getOrNull(1)?.trim()?.toIntOrNull() ?: 1 } }.sortedByDescending { it.second }.take(10)
    if (products.isNotEmpty()) { title("پرفروش‌ترین محصولات"); val k = card(); products.forEach { row(k, it.first, int(it.second) + " عدد", it.second.toDouble() / products[0].second) } }

    val best = buyers.values.sortedByDescending { l -> l.sumOf { it.total } }.take(5)
    if (best.isNotEmpty()) { title("بهترین مشتری‌ها"); val k = card(); best.forEach { l -> row(k, l[0].name.ifEmpty { l[0].email } + " · " + int(l.size) + " خرید", num(l.sumOf { it.total })) } }
  }
}
