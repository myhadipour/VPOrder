package ir.videoplugins.order
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject

// follow-up messages that were sent, the sales that came after them, and private notes per customer
object Follow {
  class Msg(val order: Int, val time: Long, val label: String)
  class Result(val label: String, val sent: Int, val bought: Int, val money: Double)
  private const val WINDOW = 7 * 86_400_000L

  private fun pref(c: Context) = c.getSharedPreferences("follow", Context.MODE_PRIVATE)

  private fun saved(c: Context): List<Msg> = try {
    val a = JSONArray(pref(c).getString("log", "[]"))
    (0 until a.length()).map { val j = a.getJSONObject(it); Msg(j.getInt("o"), j.getLong("t"), j.getString("l")) }
  } catch (e: Exception) { emptyList() }

  @Synchronized
  fun log(c: Context, o: Order, label: String) {
    if (o.done) return
    val a = JSONArray()
    (saved(c) + Msg(o.id, System.currentTimeMillis(), label)).takeLast(1500).forEach { a.put(JSONObject().put("o", it.order).put("t", it.time).put("l", it.label)) }
    pref(c).edit().putString("log", a.toString()).apply()
  }

  // one result per message text; a sale counts once, for the last message sent before it (within 7 days)
  fun results(c: Context, orders: List<Order>, since: Long): List<Result> {
    val byId = orders.associateBy { it.id }
    val msgs = saved(c).filter { it.time >= since && byId[it.order] != null }.sortedBy { it.time }
    val won = HashMap<Int, Msg>()   // paid order id -> message
    for (m in msgs) {
      val from = byId.getValue(m.order)
      orders.filter { it.done && it.total > 0 && (it.id == from.id || (it.sameCustomer(from) && it.created in m.time..m.time + WINDOW)) }.forEach { won[it.id] = m }
    }
    return msgs.groupBy { it.label }.map { (label, l) ->
      val sales = won.filter { it.value.label == label }
      Result(label, l.map { it.order }.distinct().size, sales.values.map { it.order }.distinct().size, sales.keys.sumOf { byId.getValue(it).total })
    }.sortedByDescending { it.money }
  }

  fun key(o: Order) = FollowRule.phoneKey(o.phone).ifEmpty { o.email.trim().lowercase().ifEmpty { "id" + o.id } }
  fun note(c: Context, o: Order) = pref(c).getString("note_" + key(o), "").orEmpty()
  fun saveNote(c: Context, o: Order, t: String) = pref(c).edit().putString("note_" + key(o), t.trim()).apply()
}

fun MainActivity.showCustomer(o: Order) {
  val mine = orders.filter { it.id == o.id || it.sameCustomer(o) }.sortedByDescending { it.created }
  val paid = mine.filter { it.done }
  val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(24)) }
  col.addView(initial(o.name, 64), LinearLayout.LayoutParams(dp(64), dp(64)).apply { gravity = Gravity.CENTER_HORIZONTAL })
  fun center(t: String, size: Float, color: Int, bold: Boolean = false) = col.addView(tv(t, size, color, bold).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
  center(o.name.ifEmpty { "مشتری" }, 17f, p.text, true)
  center(listOf(o.phone.fa(), o.email).filter { it.isNotEmpty() }.joinToString("  ·  "), 11f, p.sub)
  col.addView(LinearLayout(this).apply {
    listOf("مجموع خرید" to moneyText(paid.sumOf { it.total }, o.cur), "خرید موفق" to paid.size.toString().fa(), "همه سفارش‌ها" to mine.size.toString().fa()).forEach { (label, value) ->
      addView(LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; background = pill(p.field, 16); setPadding(dp(6), dp(10), dp(6), dp(10))
        addView(tv(value, 13f, p.text, true).apply { gravity = Gravity.CENTER })
        addView(tv(label, 10f, p.sub).apply { gravity = Gravity.CENTER })
      }, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
    }
  }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
  col.addView(tv("یادداشت من", 12f, p.sub, true).apply { setPadding(0, dp(16), 0, dp(6)) })
  val edit = android.widget.EditText(this).apply { setText(Follow.note(context, o)); hint = "مثلا: قول تخفیف دادم"; textSize = 13f; minLines = 2; typeface = font(); setTextColor(p.text); setHintTextColor(p.sub); background = pill(p.field, 14); setPadding(dp(12), dp(10), dp(12), dp(10)) }
  col.addView(edit, LinearLayout.LayoutParams(-1, -2))
  col.addView(tv("سفارش‌ها", 12f, p.sub, true).apply { setPadding(0, dp(16), 0, dp(4)) })
  val d = sheet(col)
  mine.forEach { x ->
    col.addView(LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(9), 0, dp(9))
      addView(View(context).apply { background = pill(p.chip(x.kind).first, 100) }, LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(10) })
      addView(tv(x.items.joinToString("، ").ifEmpty { "#" + x.number.fa() } + "\n" + dayLabel(x.created) + " · " + x.label, 11f, p.text), LinearLayout.LayoutParams(0, -2, 1f))
      addView(tv(x.amount, 12f, p.text, true))
      setOnClickListener { d.dismiss(); showOrder(x) }
    })
  }
  d.setOnDismissListener { Follow.saveNote(this, o, edit.text.toString()) }
}

// round badge with the first letter of the name
fun Context.initial(name: String, size: Int) = tv(name.trim().take(1).ifEmpty { "؟" }, size * 0.36f, listOf(0xFF2F6FED, 0xFF047C4E, 0xFF8B5CF6, 0xFFF2602F, 0xFF0E8F8A, 0xFFD6336C)[Math.floorMod(name.hashCode(), 6)].toInt(), true).apply {
  gravity = Gravity.CENTER; includeFontPadding = false; background = pill(currentTextColor and 0xFFFFFF or 0x22000000, size / 3)
}
