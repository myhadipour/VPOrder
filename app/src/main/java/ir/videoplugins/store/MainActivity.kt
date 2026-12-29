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
  private fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
  private fun text(t: String, size: Float, color: Int = 0xFF1C1C1E.toInt()) = TextView(this).apply { text = t; textSize = size; setTextColor(color); typeface = font }
  private fun web(url: String) = startActivity(Intent(this, WebActivity::class.java).putExtra("url", url))

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    window.statusBarColor = Color.WHITE; window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE); layoutDirection = View.LAYOUT_DIRECTION_RTL; fitsSystemWindows = true }
    val search = EditText(this).apply {
      hint = "جستجو در ویدیو پلاگین"; textSize = 13f; typeface = font; background = round(0xFFF1F2F4.toInt(), 24); setPadding(dp(18), dp(11), dp(18), dp(11))
      setSingleLine(); imeOptions = EditorInfo.IME_ACTION_SEARCH
      setOnEditorActionListener { v, _, _ -> if (v.text.isNotBlank()) list("نتایج جستجو", "&s=" + Uri.encode(v.text.toString())); false }
    }
    root.addView(search, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(10), dp(14), dp(8)) })
    body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    scroll = ScrollView(this).apply { addView(body) }
    root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
    root.addView(LinearLayout(this).apply {
      setBackgroundColor(0xFFFAFAFA.toInt())
      listOf<Pair<String, () -> Unit>>("خانه" to { home() }, "حساب من" to { web("$SITE/wp-login.php?redirect_to=" + Uri.encode(orders)) }, "خریدهای من" to { web(orders) }, "فراموشی رمز" to { web("$SITE/wp-login.php?action=lostpassword") }).forEach { (name, run) ->
        addView(text(name, 12f).apply { gravity = Gravity.CENTER; setPadding(0, dp(15), 0, dp(15)); setOnClickListener { run() } }, LinearLayout.LayoutParams(0, -2, 1f))
      }
    })
    setContentView(root)
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
    Events.schedule(this); home()
  }

  override fun onResume() { super.onResume(); io.execute { try { Events.check(this) } catch (e: Exception) { } } }
  override fun onBackPressed() { if (inList) home() else super.onBackPressed() }

  private fun load(path: String, cacheKey: String?, show: (String) -> Unit) {
    val mine = ++request
    val pref = getSharedPreferences("cache", 0)
    body.removeAllViews()
    val cached = cacheKey?.let { pref.getString(it, null) }
    if (cached != null) try { show(cached) } catch (e: Exception) { }
    else body.addView(ProgressBar(this), LinearLayout.LayoutParams(-1, dp(90)))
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

  private fun home() {
    inList = false
    load("home", "home") { json ->
      val o = JSONObject(json); orders = o.getString("orders")
      val rows = o.getJSONArray("rows")
      for (i in 0 until rows.length()) {
        val r = rows.getJSONObject(i); val items = r.getJSONArray("items")
        if (items.length() == 0) continue
        body.addView(LinearLayout(this).apply {
          setPadding(dp(16), dp(18), dp(16), dp(8)); gravity = Gravity.CENTER_VERTICAL
          addView(text(r.getString("name"), 15f).apply { paint.isFakeBoldText = true }, LinearLayout.LayoutParams(0, -2, 1f))
          addView(text("بیشتر ‹", 12f, 0xFFB98900.toInt()))
          setOnClickListener { list(r.getString("name"), "&cat=" + r.getString("slug")) }
        })
        val line = LinearLayout(this).apply { setPadding(dp(10), 0, dp(10), 0) }
        for (j in 0 until items.length()) line.addView(card(items.getJSONObject(j)), LinearLayout.LayoutParams(dp(148), -2).apply { marginStart = dp(5); marginEnd = dp(5) })
        body.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; layoutDirection = View.LAYOUT_DIRECTION_RTL; addView(line) })
      }
    }
  }

  // a two-column grid with "load more"
  private fun list(title: String, query: String, page: Int = 1, old: List<JSONObject> = emptyList()) {
    inList = true; scroll.scrollTo(0, 0)
    val y = scroll.scrollY
    load("posts$query&page=$page", null) { json ->
      val a = JSONArray(json)
      val all = old + (0 until a.length()).map { a.getJSONObject(it) }
      body.addView(text(title, 16f).apply { setPadding(dp(16), dp(10), dp(16), dp(10)) })
      if (all.isEmpty()) body.addView(text("چیزی پیدا نشد", 13f).apply { gravity = Gravity.CENTER })
      all.chunked(2).forEach { pair ->
        body.addView(LinearLayout(this).apply {
          setPadding(dp(10), 0, dp(10), dp(12))
          for (k in 0..1) addView(pair.getOrNull(k)?.let { card(it) } ?: View(context), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(5); marginEnd = dp(5) })
        })
      }
      if (a.length() == 20) body.addView(Button(this).apply { text = "نمایش بیشتر"; typeface = font; setOnClickListener { val at = scroll.scrollY; list(title, query, page + 1, all); scroll.post { scroll.scrollTo(0, at) } } })
      if (page > 1) scroll.post { scroll.scrollTo(0, y) }
    }
  }

  private fun card(o: JSONObject): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val pic = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(0xFFF1F2F4.toInt(), 16); clipToOutline = true }
    addView(FrameLayout(context).apply {
      addView(pic, FrameLayout.LayoutParams(-1, dp(110)))
      val badge = o.optString("badge")
      if (badge == "1" || badge == "2") addView(text(if (badge == "1") "جدید" else "آپدیت", 10f, Color.WHITE).apply { background = round(if (badge == "1") 0xFF17A34A.toInt() else 0xFFEA7A1E.toInt(), 12); setPadding(dp(9), dp(2), dp(9), dp(2)) },
        FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply { setMargins(dp(7), 0, dp(7), dp(7)) })
    })
    addView(text(o.getString("title"), 12f).apply { setLines(2); ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(2), dp(6), dp(2), 0) })
    val price = o.optString("price").toDoubleOrNull()
    if (price != null) addView(text(if (price <= 0) "رایگان" else String.format("%,.0f تومان", price), 11f, 0xFF17A34A.toInt()))
    setOnClickListener { web(o.getString("url")) }
    image(pic, o.optString("image"))
  }

  private fun image(v: ImageView, url: String) {
    if (url.isEmpty()) return
    images.get(url)?.let { v.setImageBitmap(it); return }
    io.execute {
      try {
        val raw = Net.bytes(url)
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return@execute
        images.put(url, bmp); runOnUiThread { v.setImageBitmap(bmp) }
      } catch (e: Exception) { }
    }
  }
}
