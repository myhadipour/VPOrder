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

  val gold = 0xFFFFCC00.toInt()
  val ink = 0xFFF2F3F7.toInt()
  private val page = 0xFF0E0F13.toInt()
  private val card1 = 0xFF1A1C23.toInt()
  private var tab = 0
  private val tabs = mutableListOf<Pair<ImageView, TextView>>()
  val width get() = resources.displayMetrics.widthPixels

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    window.statusBarColor = page; window.navigationBarColor = card1
    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(page); layoutDirection = View.LAYOUT_DIRECTION_RTL; fitsSystemWindows = true }
    val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(page); setPadding(dp(14), dp(10), dp(14), dp(10)) }
    top.addView(ImageView(this).apply { setImageResource(R.drawable.vp_mark) }, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(10) })
    top.addView(EditText(this).apply {
      hint = "جستجوی پلاگین، اسکریپت، پریست…"; textSize = 13f; typeface = font; background = round(card1, 22); setPadding(dp(18), dp(10), dp(18), dp(10))
      setSingleLine(); imeOptions = EditorInfo.IME_ACTION_SEARCH
      setOnEditorActionListener { v, _, _ -> if (v.text.isNotBlank()) list("نتایج جستجو", "&s=" + Uri.encode(v.text.toString())); false }
    }, LinearLayout.LayoutParams(0, -2, 1f))
    root.addView(top)
    body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(16)) }
    scroll = ScrollView(this).apply { addView(body) }
    refresh = androidx.swiperefreshlayout.widget.SwipeRefreshLayout(this).apply {
      setColorSchemeColors(0xFFE0A800.toInt()); addView(scroll)
      setOnRefreshListener { home(); postDelayed({ isRefreshing = false }, 1200) }
      setOnChildScrollUpCallback { _, _ -> tab != 0 || inList || scroll.scrollY > 0 }
    }
    root.addView(refresh, LinearLayout.LayoutParams(-1, 0, 1f))
    val nav = LinearLayout(this).apply { setBackgroundColor(card1); elevation = dp(8).toFloat() }
    listOf(R.drawable.n_home to "خانه", R.drawable.n_grid to "دسته‌ها", R.drawable.n_bell to "تازه‌ها").forEachIndexed { i, (icon, name) ->
      val image = ImageView(this).apply { setImageResource(icon); setPadding(dp(18), dp(4), dp(18), dp(4)) }
      val label = text(name, 11f).apply { gravity = Gravity.CENTER }
      tabs.add(image to label)
      nav.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
        addView(image, LinearLayout.LayoutParams(dp(60), dp(30))); addView(label)
        setOnClickListener { when (i) { 0 -> home(); 1 -> categories(); else -> news() } }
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
      val box = View(this).apply { background = round(0xFF1A1C23.toInt(), 20) }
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

  private val categoryList = listOf("after-effects" to "افتر افکت", "davinci-resolve" to "داوینچی", "premiere-pro" to "پریمیر پرو", "photoshop" to "فتوشاپ", "cinema-4d" to "سینما فوردی",
    "footage" to "فوتیج", "software" to "نرم‌افزار", "blender" to "بلندر", "illustrator" to "ایلاستریتور", "ai" to "هوش مصنوعی")

  // every cover keeps the site's 1280x512 ratio
  fun cover(o: JSONObject, w: Int): View = FrameLayout(this).apply {
    val h = w * 512 / 1280
    val pic = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(0xFF252833.toInt(), 16); clipToOutline = true }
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

  private fun card(o: JSONObject, w: Int): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; background = round(card1, 20); setPadding(dp(6), dp(6), dp(6), dp(10)); elevation = dp(2).toFloat()
    val inner = w - dp(12)
    addView(cover(o, inner))
    addView(text(o.getString("title"), 12.5f, ink).apply { setLines(2); ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(6), dp(8), dp(6), 0) }, LinearLayout.LayoutParams(inner, -2))
    addView(text(price(o).ifEmpty { "مشاهده مطلب ‹" }, 11f, gold).apply { setPadding(dp(6), dp(4), dp(6), 0) })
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

  private fun home() {
    inList = false; select(0); scroll.scrollTo(0, 0)
    load("home", "home2") { json ->
      val o = JSONObject(json)
      val rows = o.getJSONArray("rows")
      strip(categoryList.map { (slug, name) -> text(name, 12f, ink).apply { background = round(card1, 18); setPadding(dp(16), dp(8), dp(16), dp(8)); setOnClickListener { list(name, "&cat=$slug") } } })
      for (i in 0 until rows.length()) {
        val r = rows.getJSONObject(i); val a = r.getJSONArray("items"); val slug = r.getString("slug")
        if (a.length() == 0) continue
        val name = r.getString("name")
        header(name) { list(name, "&cat=$slug") }
        if (slug.isEmpty()) {
          val slides = (0 until minOf(6, a.length())).map { card(a.getJSONObject(it), width - dp(28)) }
          body.addView(Slider(this, slides), LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(2), dp(14), 0) })
        } else strip((0 until a.length()).map { card(a.getJSONObject(it), width * 66 / 100) })
      }
    }
  }

  private fun categories() {
    ++request; inList = false; select(1); body.removeAllViews(); scroll.scrollTo(0, 0)
    header("دسته‌بندی‌ها")
    val colors = listOf(0xFF4B3F9E, 0xFF1F6F8B, 0xFF6B2D8F, 0xFF0B4F8A, 0xFF1D3F72, 0xFF8A4B23, 0xFF2F6B4F, 0xFFB35A12, 0xFF8A3D0C, 0xFF23262F)
    categoryList.chunked(2).forEachIndexed { row, pair ->
      body.addView(LinearLayout(this).apply {
        setPadding(dp(11), dp(5), dp(11), dp(5))
        pair.forEachIndexed { k, (slug, name) ->
          addView(text(name, 15f, Color.WHITE).apply { gravity = Gravity.CENTER; background = round(colors[row * 2 + k].toInt(), 22); setOnClickListener { list(name, "&cat=$slug") } },
            LinearLayout.LayoutParams(0, dp(86), 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
        }
      })
    }
  }

  fun menu(title: String, strong: Boolean, run: () -> Unit) = body.addView(text(title, 14f, if (strong) 0xFF15161B.toInt() else ink).apply {
    background = round(if (strong) gold else card1, 18); setPadding(dp(20), dp(17), dp(20), dp(17)); setOnClickListener { run() }
  }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16), dp(6), dp(16), dp(6)) })

  // everything that was published or updated lately
  private fun news() {
    inList = false; select(2); scroll.scrollTo(0, 0)
    load("events", "events") { json ->
      val a = JSONArray(json)
      header("تازه‌ترین خبرها")
      if (a.length() == 0) body.addView(text("هنوز خبری نیست", 13f, ink).apply { gravity = Gravity.CENTER; setPadding(0, dp(50), 0, 0) })
      for (i in a.length() - 1 downTo 0) {
        val e = a.getJSONObject(i); val updated = e.getString("type") == "2"
        val time = android.text.format.DateUtils.getRelativeTimeSpanString(e.getLong("time") * 1000)
        body.addView(LinearLayout(this).apply {
          orientation = LinearLayout.VERTICAL; background = round(card1, 18); setPadding(dp(16), dp(12), dp(16), dp(12))
          addView(text((if (updated) "● آپدیت شد" else "● منتشر شد") + "  ·  " + time, 11f, if (updated) 0xFFFF9B3D.toInt() else 0xFF3DDC84.toInt()))
          addView(text(e.getString("title"), 13.5f, ink).apply { setPadding(0, dp(5), 0, 0) })
          setOnClickListener { web(e.getString("url")) }; pressable(); rise(minOf(i, 8) * 30L)
        }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(5), dp(14), dp(5)) })
      }
    }
  }

  // full-width cards with "load more"
  private fun list(title: String, query: String, number: Int = 1, old: List<JSONObject> = emptyList()) {
    inList = true
    val at = if (number > 1) scroll.scrollY else 0
    load("posts$query&page=$number", null) { json ->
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
