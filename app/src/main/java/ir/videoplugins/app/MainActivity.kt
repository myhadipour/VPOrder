package ir.videoplugins.app
import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

class MainActivity : Activity() {
  val io = Executors.newFixedThreadPool(4)
  private val images = object : LruCache<String, android.graphics.Bitmap>(24 * 1024 * 1024) { override fun sizeOf(k: String, v: android.graphics.Bitmap) = v.byteCount }
  private val font: Typeface by lazy { resources.getFont(R.font.vazir) }
  lateinit var body: LinearLayout
  lateinit var scroll: ScrollView
  var inList = false
  var request = 0

  private fun web(url: String) = startActivity(Intent(this, WebActivity::class.java).putExtra("url", url))
  fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
  private lateinit var refresh: androidx.swiperefreshlayout.widget.SwipeRefreshLayout
  fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
  fun text(t: String, size: Float, color: Int = 0xFF1C1C1E.toInt()) = TextView(this).apply { text = t; textSize = size; setTextColor(color); typeface = font }

  private val prefs get() = getSharedPreferences("prefs", 0)
  private val dark get() = when (prefs.getInt("theme", 0)) { 1 -> false; 2 -> true; else -> resources.configuration.uiMode and 48 == 32 }
  val gold = 0xFFFFCC00.toInt()
  private val green = 0xFF0A7D55.toInt()
  private val navy = 0xFF282C3A.toInt()
  val ink get() = if (dark) 0xFFF2F3F7.toInt() else 0xFF23252D.toInt()
  private val page get() = if (dark) 0xFF14161D.toInt() else 0xFFF1F2F5.toInt()
  private val card1 get() = if (dark) 0xFF20232D.toInt() else 0xFFFFFFFF.toInt()
  private var tab = 0
  private val tabs = mutableListOf<Pair<ImageView, TextView>>()
  val width get() = resources.displayMetrics.widthPixels

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    window.navigationBarColor = card1
    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(page); layoutDirection = View.LAYOUT_DIRECTION_RTL; fitsSystemWindows = true }
    window.statusBarColor = navy
    window.decorView.systemUiVisibility = if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(navy); setPadding(dp(14), dp(10), dp(14), dp(10)) }
    top.addView(ImageView(this).apply { setImageResource(R.drawable.vp_mark) }, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(8) })
    top.addView(text("VIDEO\nPLUGINS", 11f, Color.WHITE).apply { paint.isFakeBoldText = true; setLineSpacing(0f, 0.85f) }, LinearLayout.LayoutParams(0, -2, 1f))
    top.addView(text("حساب من", 12f, gold).apply { background = round(0x22FFFFFF, 18); setPadding(dp(14), dp(7), dp(14), dp(7)); setOnClickListener { web("$SITE/wp-login.php") } })
    root.addView(top)
    val searchBar = LinearLayout(this).apply { setBackgroundColor(green); setPadding(dp(14), dp(8), dp(14), dp(8)) }
    searchBar.addView(EditText(this).apply {
      hint = "جستجو در ویدیو پلاگین …"; textSize = 13f; typeface = font; setTextColor(Color.WHITE); setHintTextColor(0xBBFFFFFF.toInt())
      background = round(0x33000000, 22); setPadding(dp(18), dp(9), dp(18), dp(9)); setSingleLine(); imeOptions = EditorInfo.IME_ACTION_SEARCH
      setOnEditorActionListener { v, _, _ -> if (v.text.isNotBlank()) list("نتایج جستجو", "&s=" + Uri.encode(v.text.toString())); false }
    }, LinearLayout.LayoutParams(-1, -2))
    root.addView(searchBar)
    body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(16)) }
    scroll = ScrollView(this).apply { addView(body) }
    refresh = androidx.swiperefreshlayout.widget.SwipeRefreshLayout(this).apply {
      setColorSchemeColors(0xFFE0A800.toInt()); addView(scroll)
      setOnRefreshListener { home(); postDelayed({ isRefreshing = false }, 1200) }
      setOnChildScrollUpCallback { _, _ -> tab != 0 || inList || scroll.scrollY > 0 }
    }
    root.addView(refresh, LinearLayout.LayoutParams(-1, 0, 1f))
    val nav = LinearLayout(this).apply { setBackgroundColor(card1); elevation = dp(8).toFloat() }
    listOf(R.drawable.n_home to "خانه", R.drawable.n_grid to "دسته‌ها", R.drawable.n_bell to "تازه‌ها", R.drawable.n_user to "تنظیمات").forEachIndexed { i, (icon, name) ->
      val image = ImageView(this).apply { setImageResource(icon); setPadding(dp(18), dp(4), dp(18), dp(4)) }
      val label = text(name, 11f).apply { gravity = Gravity.CENTER }
      tabs.add(image to label)
      nav.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
        addView(image, LinearLayout.LayoutParams(dp(60), dp(30))); addView(label)
        setOnClickListener { when (i) { 0 -> home(); 1 -> categories(); 2 -> news(); else -> settings() } }
      }, LinearLayout.LayoutParams(0, -2, 1f))
    }
    root.addView(nav)
    setContentView(root)
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
    Events.schedule(this); Track.alive(this); home()
    if (b == null) splash(this)
  }

  private fun select(i: Int) {
    tab = i
    tabs.forEachIndexed { n, (image, label) ->
      image.background = if (n == i) round(gold, 16) else null
      image.setColorFilter(if (n == i) 0xFF15161B.toInt() else 0xFF8A8D96.toInt()); label.setTextColor(if (n == i) ink else 0xFF8A8D96.toInt())
    }
  }

  override fun onResume() { super.onResume(); io.execute { try { Events.check(this) } catch (e: Exception) { } } }
  override fun onBackPressed() { if (inList || tab != 0) home() else super.onBackPressed() }

  private fun load(path: String, cacheKey: String?, show: (String) -> Unit) {
    val mine = ++request
    val pref = getSharedPreferences("cache", 0)
    body.removeAllViews()
    val cached = cacheKey?.let { pref.getString(it, null) }
    if (cached != null) try { show(cached) } catch (e: Exception) { }
    else repeat(3) {
      val box = View(this).apply { background = round(card1, 20) }
      body.addView(box, LinearLayout.LayoutParams(-1, (width - dp(28)) * 512 / 1280).apply { setMargins(dp(14), dp(14), dp(14), 0) }); pulse(box)
    }
    io.execute {
      try {
        val fresh = Net.api(path)
        runOnUiThread { if (mine == request && fresh != cached) try { body.removeAllViews(); show(fresh); cacheKey?.let { pref.edit().putString(it, fresh).apply() } } catch (e: Exception) { failed() } }
      } catch (e: Exception) { runOnUiThread { if (mine == request && cached == null) failed() } }
    }
  }

  private fun failed() {
    body.removeAllViews()
    body.addView(text("اتصال برقرار نشد. برای تلاش دوباره بزن.", 13f).apply { gravity = Gravity.CENTER; setPadding(0, dp(60), 0, dp(60)); setOnClickListener { home() } })
  }

  // every cover keeps the site's 1280x512 ratio
  fun cover(o: JSONObject, w: Int): View = FrameLayout(this).apply {
    val h = w * 512 / 1280
    val pic = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(if (dark) 0xFF252833.toInt() else 0xFFE4E6EB.toInt(), 16); clipToOutline = true }
    addView(pic, FrameLayout.LayoutParams(w, h))
    val badge = o.optString("badge")
    if (badge == "1" || badge == "2") addView(text(if (badge == "1") "جدید" else "آپدیت", 10f, Color.WHITE).apply { background = round(if (badge == "1") 0xFF17A34A.toInt() else 0xFFEA7A1E.toInt(), 10); setPadding(dp(9), dp(2), dp(9), dp(2)) },
      FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { setMargins(dp(8), dp(8), dp(8), 0) })
    image(pic, o.optString("image"))
  }

  private fun price(o: JSONObject): String {
    val p = o.optString("price").toDoubleOrNull() ?: return ""
    return if (p <= 0) "رایگان" else String.format("%,.0f تومان", p)
  }

  private fun chip(t: String, bg: Int, color: Int, size: Float = 10f) = text(t, size, color).apply { background = round(bg, 14); setPadding(dp(9), dp(3), dp(9), dp(3)) }

  private fun card(o: JSONObject, w: Int): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; background = round(card1, 22); setPadding(dp(7), dp(7), dp(7), dp(10))
    val inner = w - dp(14)
    addView(FrameLayout(context).apply {
      addView(cover(o, inner))
      addView(LinearLayout(context).apply {
        val cats = o.optJSONArray("cats") ?: JSONArray()
        for (i in 0 until cats.length()) addView(chip(cats.getString(i), gold, 0xFF1D1D1D.toInt(), 9f), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(4) })
      }, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { setMargins(dp(8), dp(8), dp(8), 0) })
    }, LinearLayout.LayoutParams(inner, -2))
    addView(LinearLayout(context).apply {
      listOf(o.optString("date"), o.optString("version").let { if (it.isEmpty()) "" else "نسخه $it" }, "👁 " + o.optInt("views")).filter { it.isNotEmpty() }
        .forEach { addView(chip(it, page, 0xFF8A8D96.toInt()), LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(5) }) }
    }, LinearLayout.LayoutParams(inner, -2).apply { topMargin = dp(8) })
    addView(text(o.getString("title"), 12.5f, ink).apply { setLines(2); gravity = Gravity.CENTER; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(inner, -2).apply { topMargin = dp(6) })
    setOnClickListener { Track.send(context, "view", o.getLong("id")); web(o.getString("url")) }
    pressable()
  }

  fun header(title: String, more: (() -> Unit)? = null) = body.addView(LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(18), dp(16), dp(8))
    addView(View(context).apply { background = round(gold, 3) }, LinearLayout.LayoutParams(dp(5), dp(18)).apply { marginEnd = dp(8) })
    addView(text(title, 15.5f, ink).apply { paint.isFakeBoldText = true }, LinearLayout.LayoutParams(0, -2, 1f))
    if (more != null) { addView(text("مشاهده همه", 11f, ink).apply { background = round(card1, 14); setPadding(dp(12), dp(4), dp(12), dp(4)) }); setOnClickListener { more() } }
  })

  private fun strip(views: List<View>) {
    val line = LinearLayout(this).apply { setPadding(dp(11), dp(3), dp(11), dp(6)); clipToPadding = false }
    views.forEach { line.addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5); marginEnd = dp(5) }) }
    body.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; layoutDirection = View.LAYOUT_DIRECTION_RTL; addView(line) })
  }

  private val sorts = listOf("new" to "جدیدترین", "old" to "قدیمی‌ترین", "views" to "پربازدیدترین", "comments" to "بیشترین نظر", "random" to "رندوم")
  private var rows = JSONArray()

  // the site's rows, in the user's own order
  private fun ordered(): List<JSONObject> {
    if (rows.length() == 0) try { rows = JSONObject(getSharedPreferences("cache", 0).getString("feed", "{}")!!).getJSONArray("rows") } catch (e: Exception) { }
    val all = (0 until rows.length()).map { rows.getJSONObject(it) }.filter { it.getString("slug").isNotEmpty() }
    val order = prefs.getString("order", "")!!.split(",")
    return all.sortedBy { val i = order.indexOf(it.getString("slug")); if (i < 0) 999 else i }
  }
  private fun hidden(slug: String) = prefs.getBoolean("hide_$slug", false)

  private fun icon(r: JSONObject, size: Int): View {
    val url = r.optString("icon")
    val v: View = if (url.isEmpty()) text(r.getString("name").take(1), 15f, green).apply { gravity = Gravity.CENTER }
    else ImageView(this).also { image(it, url) }
    v.layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
    return v
  }

  private fun home() {
    inList = false; select(0); scroll.scrollTo(0, 0)
    load("feed", "feed") { json ->
      val o = JSONObject(json); rows = o.getJSONArray("rows"); val banner = o.optString("banner")
      if (banner.isNotEmpty()) body.addView(text("✓ $banner", 11f, 0xFF3A2A00.toInt()).apply { gravity = Gravity.CENTER; setBackgroundColor(0xFFFFD43B.toInt()); setPadding(dp(10), dp(7), dp(10), dp(7)) })
      strip(ordered().filter { !hidden(it.getString("slug")) }.map { r ->
        LinearLayout(this).apply {
          gravity = Gravity.CENTER_VERTICAL; background = round(card1, 16); setPadding(dp(10), dp(8), dp(10), dp(8))
          addView(icon(r, 30)); addView(chip(r.optInt("count").toString(), page, ink), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10) })
          setOnClickListener { list(r.getString("name"), "&cat=" + r.getString("slug")) }; pressable()
        }
      })
      section(rows.getJSONObject(0))
      ordered().filter { !hidden(it.getString("slug")) }.forEach { section(it) }
    }
  }

  private fun section(r: JSONObject) {
    val slug = r.getString("slug"); val name = r.getString("name")
    val line = LinearLayout(this).apply { setPadding(dp(11), dp(3), dp(11), dp(6)) }
    fun fill(a: JSONArray) {
      line.removeAllViews()
      for (i in 0 until a.length()) line.addView(card(a.getJSONObject(i), width * 84 / 100), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5); marginEnd = dp(5) })
    }
    var sort = sorts[0]
    body.addView(LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL; background = round(if (dark) 0xFF1B2A26.toInt() else 0xFFE7F3EE.toInt(), 22); setPadding(dp(12), dp(8), dp(8), dp(8))
      addView(text(name, 14f, ink).apply { paint.isFakeBoldText = true }, LinearLayout.LayoutParams(0, -2, 1f))
      val pick = chip(sort.second + "  ▾", green, Color.WHITE, 11f)
      pick.setOnClickListener {
        val popup = PopupMenu(this@MainActivity, pick)
        sorts.forEachIndexed { i, x -> popup.menu.add(0, i, i, x.second) }
        popup.setOnMenuItemClickListener { item ->
          sort = sorts[item.itemId]; pick.text = sort.second + "  ▾"; line.alpha = 0.4f
          io.execute {
            try { val a = JSONArray(Net.api("list&cat=$slug&sort=${sort.first}&_=" + System.currentTimeMillis())); runOnUiThread { fill(a); line.alpha = 1f } }
            catch (e: Exception) { runOnUiThread { line.alpha = 1f; Toast.makeText(this@MainActivity, "اتصال برقرار نشد", Toast.LENGTH_SHORT).show() } }
          }
          true
        }
        popup.show()
      }
      addView(pick)
      addView(chip("مشاهده همه", card1, ink, 11f).apply { setOnClickListener { list(name, "&cat=$slug&sort=" + sort.first) } }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
    }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(12), dp(14), dp(12), dp(6)) })
    fill(r.getJSONArray("items"))
    body.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; layoutDirection = View.LAYOUT_DIRECTION_RTL; addView(line) })
  }

  private fun categories() {
    ++request; inList = false; select(1); body.removeAllViews(); scroll.scrollTo(0, 0)
    header("دسته‌بندی‌ها")
    ordered().chunked(2).forEach { pair ->
      val row = LinearLayout(this).apply { setPadding(dp(11), dp(5), dp(11), dp(5)) }
      for (k in 0..1) {
        val r = pair.getOrNull(k)
        val cell: View = if (r == null) View(this) else LinearLayout(this).apply {
          orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = round(card1, 22); setPadding(0, dp(16), 0, dp(14))
          addView(icon(r, 44))
          addView(text(r.getString("name"), 14f, ink).apply { gravity = Gravity.CENTER })
          addView(text(r.optInt("count").toString() + " مطلب", 10f, 0xFF8A8D96.toInt()).apply { gravity = Gravity.CENTER })
          setOnClickListener { list(r.getString("name"), "&cat=" + r.getString("slug")) }; pressable()
        }
        row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
      }
      body.addView(row)
    }
  }

  private fun news(filter: String = "") {
    inList = false; select(2); scroll.scrollTo(0, 0)
    load("news", "news") { json ->
      val a = JSONArray(json)
      header("تازه‌ها")
      strip(listOf("" to "همه", "1" to "منتشر شده", "2" to "آپدیت شده").map { (key, name) ->
        chip(name, if (key == filter) green else card1, if (key == filter) Color.WHITE else ink, 12f).apply { setOnClickListener { news(key) } }
      })
      val all = (a.length() - 1 downTo 0).map { a.getJSONObject(it) }.filter { filter.isEmpty() || it.getString("type") == filter }
      if (all.isEmpty()) body.addView(text("هنوز خبری نیست", 13f, ink).apply { gravity = Gravity.CENTER; setPadding(0, dp(50), 0, 0) })
      var group = ""
      all.forEachIndexed { i, e ->
        val ms = e.getLong("time") * 1000
        val day = if (android.text.format.DateUtils.isToday(ms)) "امروز" else if (android.text.format.DateUtils.isToday(ms + 86_400_000L)) "دیروز" else "قبل‌تر"
        if (day != group) { group = day; header(day) }
        val updated = e.getString("type") == "2"
        body.addView(LinearLayout(this).apply {
          orientation = LinearLayout.VERTICAL; background = round(card1, 22); setPadding(dp(7), dp(7), dp(7), dp(12))
          addView(cover(JSONObject().put("image", e.optString("image")).put("badge", e.getString("type")), width - dp(42)))
          addView(text((if (updated) "● آپدیت شد" else "● منتشر شد") + "  ·  " + android.text.format.DateUtils.getRelativeTimeSpanString(ms), 11f, if (updated) 0xFFE8861E.toInt() else 0xFF17A34A.toInt()).apply { setPadding(dp(8), dp(8), dp(8), 0) })
          addView(text(e.getString("title"), 13.5f, ink).apply { setPadding(dp(8), dp(4), dp(8), 0) })
          setOnClickListener { web(e.getString("url")) }; pressable(); rise(minOf(i, 6) * 40L)
        }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(5), dp(14), dp(5)) })
      }
    }
  }

  private fun settings() {
    ++request; inList = false; select(3); body.removeAllViews(); scroll.scrollTo(0, 0)
    header("ظاهر")
    val themes = listOf("مثل گوشی", "روشن", "تاریک"); val t = prefs.getInt("theme", 0)
    menu("پوسته: " + themes[t], false) { prefs.edit().putInt("theme", (t + 1) % 3).apply(); recreate() }
    header("اعلان‌ها")
    val on = prefs.getBoolean("notify", true)
    menu("اعلان مطالب جدید: " + if (on) "روشن" else "خاموش", on) { prefs.edit().putBoolean("notify", !on).apply(); settings() }
    val every = prefs.getInt("every", 5)
    menu("فاصله بررسی: $every دقیقه", false) { prefs.edit().putInt("every", when (every) { 5 -> 10; 10 -> 15; else -> 5 }).apply(); Alarm.set(this); settings() }
    menu("اجازه اجرا در پس‌زمینه (مهم)", false) { openSettings(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
    menu("شروع خودکار (شیائومی)", false) { openSettings(Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")) }
    header("ترتیب دسته‌ها در خانه")
    val slugs = ordered().map { it.getString("slug") }
    ordered().forEachIndexed { i, r ->
      val slug = r.getString("slug")
      fun move(to: Int) {
        if (to !in slugs.indices) return
        val next = slugs.toMutableList(); next.removeAt(i); next.add(to, slug)
        val y = scroll.scrollY
        prefs.edit().putString("order", next.joinToString(",")).apply(); settings(); scroll.post { scroll.scrollTo(0, y) }
      }
      val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = round(card1, 16); setPadding(dp(14), dp(6), dp(8), dp(6)) }
      row.addView(text(r.getString("name"), 13f, ink), LinearLayout.LayoutParams(0, -2, 1f))
      val eye = chip(if (hidden(slug)) "پنهان" else "نمایش", page, ink, 11f)
      eye.setOnClickListener { prefs.edit().putBoolean("hide_$slug", !hidden(slug)).apply(); eye.text = if (hidden(slug)) "پنهان" else "نمایش" }
      row.addView(eye)
      listOf("▲" to i - 1, "▼" to i + 1).forEach { (arrow, to) -> row.addView(text(arrow, 16f, green).apply { setPadding(dp(12), dp(8), dp(12), dp(8)); setOnClickListener { move(to) } }) }
      body.addView(row, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(3), dp(14), dp(3)) })
    }
  }

  private fun openSettings(i: Intent) {
    try { startActivity(i) } catch (e: Exception) { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
  }

  fun menu(title: String, strong: Boolean, run: () -> Unit) = body.addView(text(title, 14f, if (strong) 0xFF15161B.toInt() else ink).apply {
    background = round(if (strong) gold else card1, 18); setPadding(dp(20), dp(17), dp(20), dp(17)); setOnClickListener { run() }
  }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16), dp(6), dp(16), dp(6)) })

  // full-width cards with "load more"
  private fun list(title: String, query: String, number: Int = 1, old: List<JSONObject> = emptyList()) {
    inList = true
    val at = if (number > 1) scroll.scrollY else 0
    load("list$query&page=$number", null) { json ->
      val a = JSONArray(json)
      val all = old + (0 until a.length()).map { a.getJSONObject(it) }
      header(title)
      if (all.isEmpty()) body.addView(text("چیزی پیدا نشد", 13f).apply { gravity = Gravity.CENTER })
      all.forEach { body.addView(card(it, width - dp(28)), LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(14), dp(6), dp(14), dp(6)) }) }
      if (a.length() == 20) menu("نمایش بیشتر", false) { list(title, query, number + 1, all) }
      scroll.post { scroll.scrollTo(0, at) }
    }
  }

  fun image(v: ImageView, url: String) {
    if (url.isEmpty()) return
    images.get(url)?.let { v.setImageBitmap(it); return }
    if (Build.VERSION.SDK_INT >= 28 && url.substringBefore('?').endsWith(".gif", true)) {
      io.execute {
        try {
          val d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(Net.bytes(url))))
          runOnUiThread { v.setImageDrawable(d); (d as? android.graphics.drawable.AnimatedImageDrawable)?.start() }
        } catch (e: Exception) { }
      }
      return
    }
    io.execute {
      try {
        val raw = Net.bytes(url)
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return@execute
        images.put(url, bmp); runOnUiThread { v.setImageBitmap(bmp); v.imageAlpha = 0; android.animation.ValueAnimator.ofInt(0, 255).apply { duration = 250; addUpdateListener { v.imageAlpha = it.animatedValue as Int }; start() } }
      } catch (e: Exception) { }
    }
  }
}
