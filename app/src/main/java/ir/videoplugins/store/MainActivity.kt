package ir.videoplugins.store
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
  private val io = Executors.newFixedThreadPool(4)
  private val images = object : LruCache<String, android.graphics.Bitmap>(24 * 1024 * 1024) { override fun sizeOf(k: String, v: android.graphics.Bitmap) = v.byteCount }
  private val font: Typeface by lazy { resources.getFont(R.font.vazir) }
  private lateinit var body: LinearLayout
  private lateinit var scroll: ScrollView
  private var orders = "$SITE/"
  private var inList = false
  private var request = 0

  private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
  private lateinit var refresh: androidx.swiperefreshlayout.widget.SwipeRefreshLayout
  private fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
  private fun text(t: String, size: Float, color: Int = 0xFF1C1C1E.toInt()) = TextView(this).apply { text = t; textSize = size; setTextColor(color); typeface = font }
  private fun web(url: String) = startActivity(Intent(this, WebActivity::class.java).putExtra("url", url))

  private val gold = 0xFFFFCC00.toInt()
  private val ink = 0xFF15161B.toInt()
  private val page = 0xFFF5F6F8.toInt()
  private var tab = 0
  private val tabs = mutableListOf<Pair<ImageView, TextView>>()
  private val width get() = resources.displayMetrics.widthPixels

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    window.statusBarColor = Color.WHITE; window.navigationBarColor = Color.WHITE
    window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(page); layoutDirection = View.LAYOUT_DIRECTION_RTL; fitsSystemWindows = true }
    val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(Color.WHITE); setPadding(dp(14), dp(10), dp(14), dp(10)) }
    top.addView(ImageView(this).apply { setImageResource(R.drawable.vp_mark) }, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(10) })
    top.addView(EditText(this).apply {
      hint = "جستجوی پلاگین، اسکریپت، پریست…"; textSize = 13f; typeface = font; background = round(page, 22); setPadding(dp(18), dp(10), dp(18), dp(10))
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
    val nav = LinearLayout(this).apply { setBackgroundColor(Color.WHITE); elevation = dp(8).toFloat() }
    listOf(R.drawable.n_home to "خانه", R.drawable.n_grid to "دسته‌ها", R.drawable.n_user to "حساب من").forEachIndexed { i, (icon, name) ->
      val image = ImageView(this).apply { setImageResource(icon); setPadding(dp(18), dp(4), dp(18), dp(4)) }
      val label = text(name, 11f).apply { gravity = Gravity.CENTER }
      tabs.add(image to label)
      nav.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
        addView(image, LinearLayout.LayoutParams(dp(60), dp(30))); addView(label)
        setOnClickListener { when (i) { 0 -> home(); 1 -> categories(); else -> account() } }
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
      image.setColorFilter(if (n == i) ink else 0xFF8A8D96.toInt()); label.setTextColor(if (n == i) ink else 0xFF8A8D96.toInt())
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
      val box = View(this).apply { background = round(0xFFE4E6EB.toInt(), 20) }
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
  private fun cover(o: JSONObject, w: Int): View = FrameLayout(this).apply {
    val h = w * 512 / 1280
    val pic = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(0xFFE6E8EC.toInt(), 16); clipToOutline = true }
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
    orientation = LinearLayout.VERTICAL; background = round(Color.WHITE, 20); setPadding(dp(6), dp(6), dp(6), dp(10)); elevation = dp(2).toFloat()
    val inner = w - dp(12)
    addView(cover(o, inner))
    addView(text(o.getString("title"), 12.5f, ink).apply { setLines(2); ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(6), dp(8), dp(6), 0) }, LinearLayout.LayoutParams(inner, -2))
    addView(text(price(o).ifEmpty { "مشاهده جزئیات" }, 11f, 0xFF17A34A.toInt()).apply { setPadding(dp(6), dp(4), dp(6), 0) })
    setOnClickListener { detail(o) }
    pressable()
  }

  private fun header(title: String, more: (() -> Unit)? = null) = body.addView(LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(18), dp(16), dp(8))
    addView(View(context).apply { background = round(gold, 3) }, LinearLayout.LayoutParams(dp(5), dp(18)).apply { marginEnd = dp(8) })
    addView(text(title, 15.5f, ink).apply { paint.isFakeBoldText = true }, LinearLayout.LayoutParams(0, -2, 1f))
    if (more != null) { addView(text("مشاهده همه", 11f, ink).apply { background = round(Color.WHITE, 14); setPadding(dp(12), dp(4), dp(12), dp(4)) }); setOnClickListener { more() } }
  })

  private fun strip(views: List<View>) {
    val line = LinearLayout(this).apply { setPadding(dp(11), dp(3), dp(11), dp(6)); clipToPadding = false }
    views.forEach { line.addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5); marginEnd = dp(5) }) }
    body.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; layoutDirection = View.LAYOUT_DIRECTION_RTL; addView(line) })
  }

  private fun home() {
    inList = false; select(0); scroll.scrollTo(0, 0)
    load("home", "home2") { json ->
      val o = JSONObject(json); orders = o.getString("orders")
      val rows = o.getJSONArray("rows")
      strip(categoryList.map { (slug, name) -> text(name, 12f, ink).apply { background = round(Color.WHITE, 18); setPadding(dp(16), dp(8), dp(16), dp(8)); setOnClickListener { list(name, "&cat=$slug") } } })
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

  private fun menu(title: String, strong: Boolean, run: () -> Unit) = body.addView(text(title, 14f, ink).apply {
    background = round(if (strong) gold else Color.WHITE, 18); setPadding(dp(20), dp(17), dp(20), dp(17)); setOnClickListener { run() }
  }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16), dp(6), dp(16), dp(6)) })

  private fun account() {
    ++request; inList = false; select(2); body.removeAllViews(); scroll.scrollTo(0, 0)
    header("حساب من")
    menu("ورود به حساب", true) { web("$SITE/wp-login.php?redirect_to=" + Uri.encode(orders)) }
    menu("خریدها و دانلودهای من", false) { web(orders) }
    menu("♥  علاقه‌مندی‌های من", false) { favourites() }
    menu("فراموشی رمز عبور", false) { web("$SITE/wp-login.php?action=lostpassword") }
    menu("ورود به سایت", false) { web(SITE) }
  }

  // native product page; buying and downloading continue on the site
  private fun detail(o: JSONObject) {
    ++request; val mine = request; inList = true; body.removeAllViews(); scroll.scrollTo(0, 0)
    body.addView(cover(o, width - dp(28)), LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(14), dp(14), dp(14), 0) })
    body.addView(text(o.getString("title"), 17f, ink).apply { paint.isFakeBoldText = true; setPadding(dp(18), dp(16), dp(18), dp(6)) })
    if (price(o).isNotEmpty()) body.addView(text(price(o), 14f, 0xFF17A34A.toInt()).apply { setPadding(dp(18), 0, dp(18), 0) })
    Track.send(this, "view", o.getLong("id"))
    menu("خرید و دانلود", true) { Track.send(this, "buy", o.getLong("id")); web(o.getString("url")) }
    val fav = getSharedPreferences("fav", 0); val key = o.getInt("id").toString()
    lateinit var like: TextView
    fun label() = if (fav.contains(key)) "♥  در علاقه‌مندی‌ها" else "♡  افزودن به علاقه‌مندی‌ها"
    like = text(label(), 13f, ink).apply { gravity = Gravity.CENTER; background = round(Color.WHITE, 18); setPadding(0, dp(13), 0, dp(13)); pressable()
      setOnClickListener { if (fav.contains(key)) fav.edit().remove(key).apply() else fav.edit().putString(key, o.toString()).apply(); like.text = label() } }
    val share = text("اشتراک‌گذاری", 13f, ink).apply { gravity = Gravity.CENTER; background = round(Color.WHITE, 18); setPadding(0, dp(13), 0, dp(13)); pressable()
      setOnClickListener { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, o.getString("title") + "\n" + o.getString("url")), "اشتراک‌گذاری")) } }
    body.addView(LinearLayout(this).apply {
      addView(like, LinearLayout.LayoutParams(0, -2, 3f).apply { marginEnd = dp(8) }); addView(share, LinearLayout.LayoutParams(0, -2, 2f))
    }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16), dp(4), dp(16), dp(6)) })
    val info = text("در حال دریافت توضیحات…", 13f, 0xFF50535C.toInt()).apply { background = round(Color.WHITE, 18); setPadding(dp(18), dp(16), dp(18), dp(16)); setLineSpacing(0f, 1.35f) }
    body.addView(info, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16), dp(6), dp(16), 0) })
    io.execute {
      val text = try { JSONObject(Net.api("post&id=" + o.getInt("id"))).getString("text") } catch (e: Exception) { "توضیحات کامل را در سایت ببینید." }
      runOnUiThread { if (mine == request) info.text = text }
    }
  }

  private fun favourites() {
    ++request; inList = true; body.removeAllViews(); scroll.scrollTo(0, 0)
    header("علاقه‌مندی‌های من")
    val all = getSharedPreferences("fav", 0).all.values.map { JSONObject(it as String) }
    if (all.isEmpty()) body.addView(text("هنوز چیزی اضافه نکرده‌ای", 13f).apply { gravity = Gravity.CENTER; setPadding(0, dp(40), 0, 0) })
    all.forEach { body.addView(card(it, width - dp(28)), LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(14), dp(6), dp(14), dp(6)) }) }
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

  private fun image(v: ImageView, url: String) {
    if (url.isEmpty()) return
    images.get(url)?.let { v.setImageBitmap(it); return }
    io.execute {
      try {
        val raw = Net.bytes(url)
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return@execute
        images.put(url, bmp); runOnUiThread { v.setImageBitmap(bmp); v.imageAlpha = 0; android.animation.ValueAnimator.ofInt(0, 255).apply { duration = 250; addUpdateListener { v.imageAlpha = it.animatedValue as Int }; start() } }
      } catch (e: Exception) { }
    }
  }
}
