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
  fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat(); if (color == card1) setStroke(dp(1), if (dark) 0xFF35363E.toInt() else 0xFFD6E7DE.toInt()) }
  fun text(t: String, size: Float, color: Int = 0xFF1C1C1E.toInt()) = TextView(this).apply { text = t.replace('\u200c', ' '); textSize = size * prefs.getFloat("scale", 1.14f); setTextColor(color); typeface = font; textDirection = View.TEXT_DIRECTION_RTL }

  private val prefs get() = getSharedPreferences("prefs", 0)
  private val dark get() = when (prefs.getInt("theme", 0)) { 1 -> false; 2 -> true; else -> resources.configuration.uiMode and 48 == 32 }
  private val accents = listOf(0xFFFFCC00, 0xFF34D399, 0xFF5AB0FF, 0xFFFF9F43, 0xFFFF7AA2).map { it.toInt() }
  val gold get() = accents[prefs.getInt("accent", 0)]
  private val green get() = if (dark) 0xFF48484A.toInt() else 0xFF1C1C1E.toInt()
  private val navy get() = if (dark) 0xFF3A3E48.toInt() else 0xFFCFEFDF.toInt()
  val ink get() = if (dark) 0xFFF2F2F7.toInt() else 0xFF1C1C1E.toInt()
  private val page get() = if (dark) 0xFF121316.toInt() else 0xFFF2F2F7.toInt()
  private val card1 get() = if (dark) 0xFF202126.toInt() else 0xFFFFFFFF.toInt()
  private var tab = 0
  private val tabs = mutableListOf<Pair<ImageView, TextView>>()
  val screenW get() = resources.displayMetrics.widthPixels

  override fun attachBaseContext(base: android.content.Context) {
    val config = android.content.res.Configuration(base.resources.configuration)
    config.densityDpi = (config.densityDpi * 0.85f).toInt()
    super.attachBaseContext(base.createConfigurationContext(config))
  }

  private fun build() {
    kept = null
    window.navigationBarColor = card1
    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(page); layoutDirection = View.LAYOUT_DIRECTION_RTL; fitsSystemWindows = true }
    window.statusBarColor = navy
    window.decorView.systemUiVisibility = if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    val top = FrameLayout(this).apply { setPadding(dp(16), dp(7), dp(16), dp(8))
      background = GradientDrawable().apply { setColor(Color.TRANSPARENT); val c = dp(18).toFloat(); cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, c, c, c, c) } }
    val title = TextView(this).apply {
      brand = this; text = prefs.getString("brand", "VIDEO  PLUGINS"); textSize = 17f; letterSpacing = 0.08f; setTextColor(0xFF1B1C22.toInt()); typeface = Typeface.create("sans-serif-black", Typeface.ITALIC)
      background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFFFFE259.toInt(), 0xFFFFB800.toInt())).apply { cornerRadius = dp(18).toFloat() }
      setPadding(dp(16), dp(8), dp(18), dp(9)); elevation = dp(1).toFloat(); setOnClickListener { web(SITE) }; pressable()
    }
    val cog = ImageView(this).apply {
      setImageResource(R.drawable.ic_cog); setColorFilter(ink); setPadding(dp(8), dp(8), dp(8), dp(8)); background = round(card1, 20); elevation = dp(1).toFloat()
      contentDescription = "تنظیمات"; setOnClickListener { settings() }; pressable()
    }
    cog.postDelayed(object : Runnable {
      override fun run() {
        if (!cog.isAttachedToWindow) return
        cog.animate().rotationBy(360f).setDuration(1100).setInterpolator(android.view.animation.AccelerateDecelerateInterpolator()).start()
        cog.postDelayed(this, 60000)
      }
    }, 2500)
    top.addView(LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL; clipChildren = false; clipToPadding = false
      addView(cog, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(8) })
      addView(title)
    }, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL))
    top.addView(ImageView(this).apply {
      setImageResource(R.drawable.vp_mark); setPadding(dp(9), dp(9), dp(9), dp(9)); elevation = dp(3).toFloat()
      background = GradientDrawable().apply { shape = GradientDrawable.OVAL; gradientType = GradientDrawable.RADIAL_GRADIENT; gradientRadius = dp(30).toFloat(); colors = intArrayOf(0xFF4A4D57.toInt(), 0xFF101114.toInt()) }
      setOnClickListener { if (stories.length() > 0) openStories() else home() }; pressable() },
      FrameLayout.LayoutParams(dp(50), dp(50), Gravity.START or Gravity.CENTER_VERTICAL).apply { marginStart = dp(4) })
    ring = object : View(this) {
      val paint = android.graphics.Paint(1).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = dp(3).toFloat() }
      override fun onDraw(c: android.graphics.Canvas) {
        paint.shader = android.graphics.SweepGradient(width / 2f, height / 2f, intArrayOf(0xFFFFCC00.toInt(), 0xFFFF2D75.toInt(), 0xFF34D399.toInt(), 0xFFFFCC00.toInt()), null)
        c.drawCircle(width / 2f, height / 2f, width / 2f - dp(2), paint)
      }
    }
    top.addView(ring, FrameLayout.LayoutParams(dp(58), dp(58), Gravity.START or Gravity.CENTER_VERTICAL))
    invite = text("استوری", 10f, 0xFF1B1C22.toInt()).apply { background = round(0xFFFFFFFF.toInt(), 14); setPadding(dp(10), dp(4), dp(10), dp(4)); elevation = dp(3).toFloat(); setOnClickListener { openStories() } }
    top.addView(invite, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL).apply { marginStart = dp(66) })
    ring.animate().cancel()
    android.animation.ObjectAnimator.ofFloat(ring, "rotation", 0f, 360f).apply { duration = 2600; repeatCount = -1; interpolator = android.view.animation.LinearInterpolator(); start() }
    pulse(invite)
    showStory()
    body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(16)) }
    scroll = ScrollView(this).apply { addView(body) }
    refresh = androidx.swiperefreshlayout.widget.SwipeRefreshLayout(this).apply {
      setColorSchemeColors(0xFFE0A800.toInt()); addView(scroll)
      setOnRefreshListener { forgetHome(); home(); postDelayed({ isRefreshing = false }, 1200) }
      setOnChildScrollUpCallback { _, _ -> tab != 0 || inList || scroll.scrollY > 0 }
    }
    val content = FrameLayout(this)
    content.addView(refresh, FrameLayout.LayoutParams(-1, -1))
    scroll.clipToPadding = false; scroll.setPadding(0, 0, 0, dp(104))
    root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
    scroll.setPadding(0, dp(74), 0, dp(124))
    refresh.setProgressViewOffset(false, dp(30), dp(96))
    val nav = LinearLayout(this).apply { setPadding(dp(7), dp(7), dp(7), dp(7)) }
    tabs.clear(); placed = false
    listOf(R.drawable.n_home to "خانه", R.drawable.n_grid to "دسته ها", R.drawable.n_bell to "تازه ها").forEachIndexed { i, (res, name) ->
      val image = ImageView(this).apply { setImageResource(res) }
      val label = text(name, 11.5f).apply { gravity = Gravity.CENTER }
      tabs.add(image to label)
      val holder = FrameLayout(this)
      holder.addView(image, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
      if (i == 2) {
        badge = text("", 9.5f, Color.WHITE).apply { gravity = Gravity.CENTER; includeFontPadding = false; background = round(0xFFFF3B30.toInt(), 9); visibility = View.GONE }
        badge?.apply { minWidth = dp(18); setPadding(dp(4), 0, dp(4), 0) }
        holder.addView(badge, FrameLayout.LayoutParams(-2, dp(18), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { leftMargin = dp(13) })
      }
      nav.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        addView(holder, LinearLayout.LayoutParams(dp(54), dp(32))); addView(label)
        setOnClickListener { when (i) { 0 -> home(); 1 -> categories(); 2 -> news(); else -> settings() } }
      }, LinearLayout.LayoutParams(0, dp(58), 1f))
    }
    val fade = fadeView(root, false)
    content.addView(fade, FrameLayout.LayoutParams(-1, dp(96), Gravity.BOTTOM))
    val topFade = fadeView(root, true)
    content.addView(topFade, FrameLayout.LayoutParams(-1, dp(92), Gravity.TOP))
    content.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
    // a dark dock with a golden drop that glides to the chosen tab
    val dock = FrameLayout(this).apply {
      background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF30323D.toInt(), 0xFF14151B.toInt())).apply { cornerRadius = dp(38).toFloat(); setStroke(dp(1), 0x55FFCC00) }
      elevation = dp(16).toFloat(); clipToOutline = true
    }
    pill = View(this).apply {
      background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFFFFE985.toInt(), 0xFFFFCC00.toInt(), 0xFFFF9F1A.toInt())).apply { cornerRadius = dp(30).toFloat() }
      alpha = 0f
    }
    dock.addView(pill, FrameLayout.LayoutParams(0, dp(58), Gravity.LEFT or Gravity.CENTER_VERTICAL))
    dock.addView(nav, FrameLayout.LayoutParams(-1, -2))
    content.addView(dock, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(20), 0, dp(20), dp(12)) })
    root.background = backdrop()
    setContentView(root)
  }

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    build()
    window.decorView.viewTreeObserver.apply { addOnScrollChangedListener { check() }; addOnGlobalLayoutListener { check() } }
    setup(); storyFrom(intent)
    Events.schedule(this); Track.alive(this)
    if (b == null) { splash(this, dark); window.decorView.postDelayed({ home() }, 300) } else home()
  }

  // charcoal to black, with a soft light from the top and a fine diagonal weave
  private fun backdrop(): android.graphics.drawable.Drawable {
    val day = !dark
    val base = GradientDrawable(GradientDrawable.Orientation.TL_BR, if (day) intArrayOf(0xFFCFEFDF.toInt(), 0xFFF7FAF9.toInt(), 0xFFFFF1C2.toInt()) else intArrayOf(0xFF3A3E48.toInt(), 0xFF262930.toInt(), 0xFF1C1E23.toInt()))
    val light = GradientDrawable().apply {
      gradientType = GradientDrawable.RADIAL_GRADIENT; gradientRadius = screenW * 0.9f; setGradientCenter(0.85f, 0.05f)
      colors = if (day) intArrayOf(0xCCFFFFFF.toInt(), 0x00FFFFFF) else intArrayOf(0x30FFFFFF, 0x00FFFFFF)
    }
    val n = dp(14)
    val tile = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(tile).drawLine(0f, n.toFloat(), n.toFloat(), 0f, android.graphics.Paint().apply { color = if (day) 0x170A7D55 else 0x0DFFFFFF; strokeWidth = dp(1).toFloat(); isAntiAlias = true })
    val weave = android.graphics.drawable.BitmapDrawable(resources, tile).apply { setTileModeXY(android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT) }
    return android.graphics.drawable.LayerDrawable(arrayOf(base, light, weave))
  }

  private lateinit var pill: View
  private var placed = false

  private fun select(i: Int) {
    val moved = tab != i
    tab = i
    tabs.forEachIndexed { n, (image, label) ->
      val on = n == i
      val color = if (on) 0xFF17181D.toInt() else 0xFFB9BCC8.toInt()
      image.setColorFilter(color); label.setTextColor(color)
      label.setTypeface(font, if (on) Typeface.BOLD else Typeface.NORMAL)
      image.animate().scaleX(if (on) 1.12f else 1f).scaleY(if (on) 1.12f else 1f).setDuration(220).start()
    }
    val chosen = tabs.getOrNull(i)
    if (chosen == null) { pill.animate().alpha(0f).scaleX(0.4f).scaleY(0.4f).setDuration(220).start(); placed = false; return }
    val image = chosen.first
    pill.postDelayed({
      val item = image.parent.parent as View
      val bar = item.parent as View
      val x = (bar.left + item.left).toFloat()
      pill.layoutParams = pill.layoutParams.apply { width = item.width }
      pill.animate().cancel()
      if (!placed) { pill.translationX = x; pill.scaleX = 0.4f; pill.scaleY = 0.4f; placed = true
        pill.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(android.view.animation.OvershootInterpolator(1.1f)).start()
      } else if (moved) {
        pill.alpha = 1f
        pill.animate().translationX(x).setDuration(420).setInterpolator(android.view.animation.OvershootInterpolator(0.6f)).start()
        // a gentle stretch while travelling, then settle like a drop
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
          duration = 420
          addUpdateListener { val k = Math.sin(Math.PI * (it.animatedValue as Float)).toFloat(); pill.scaleX = 1f + 0.12f * k; pill.scaleY = 1f - 0.08f * k }
          start()
        }
        image.translationY = dp(4).toFloat()
        image.animate().translationY(0f).setDuration(380).setInterpolator(android.view.animation.OvershootInterpolator(1.5f)).start()
      } else pill.translationX = x
    }, 60)
  }

  override fun onResume() { super.onResume(); countUnseen(); loadStories(); io.execute { try { Events.check(this) } catch (e: Exception) { } } }
  override fun onBackPressed() { if (inList || tab != 0) home() else super.onBackPressed() }

  private fun load(path: String, cacheKey: String?, show: (String) -> Unit) {
    val mine = ++request
    val pref = getSharedPreferences("cache", 0)
    body.removeAllViews()
    val cached = cacheKey?.let { pref.getString(it, null) }
    if (cached != null) try { show(cached) } catch (e: Exception) { }
    if (cached != null && System.currentTimeMillis() - pref.getLong("time_$cacheKey", 0) < fresh30 && cacheKey == "feed") return
    if (cached == null) repeat(3) {
      val box = View(this).apply { background = round(card1, 20) }
      body.addView(box, LinearLayout.LayoutParams(-1, (screenW - dp(28)) * 512 / 1280).apply { setMargins(dp(14), dp(14), dp(14), 0) }); pulse(box)
    }
    io.execute {
      try {
        val fresh = Net.api(path)
        cacheKey?.let { pref.edit().putLong("time_$it", System.currentTimeMillis()).apply() }
        runOnUiThread { if (mine == request && fresh.replace(Regex("\"views\":\\d+"), "") != cached?.replace(Regex("\"views\":\\d+"), "")) try { body.removeAllViews(); show(fresh); cacheKey?.let { pref.edit().putString(it, fresh).apply() } } catch (e: Exception) { failed() } }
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
    background = round(0x00000000, 18); clipToOutline = true
    val pic = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = round(if (dark) 0xFF252833.toInt() else 0xFFE4E6EB.toInt(), 18); clipToOutline = true
      outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(18).toFloat()) } }
    addView(pic, FrameLayout.LayoutParams(w, h))
    val badge = o.optString("badge")
    if (badge == "1" || badge == "2") addView(text(if (badge == "1") "جدید" else "آپدیت", 10f, Color.WHITE).apply { background = round(if (badge == "1") 0xFF17A34A.toInt() else 0xFFEA7A1E.toInt(), 10); setPadding(dp(9), dp(2), dp(9), dp(2)) },
      FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { setMargins(dp(8), dp(8), dp(8), 0) })
    later(pic, o.optString("image"))
  }

  private fun price(o: JSONObject): String {
    val p = o.optString("price").toDoubleOrNull() ?: return ""
    return if (p <= 0) "رایگان" else String.format("%,.0f تومان", p)
  }

  private fun fa(t: String) = t.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")
  private fun vector(res: Int, color: Int, size: Int) = ImageView(this).apply { setImageResource(res); setColorFilter(color); layoutParams = LinearLayout.LayoutParams(dp(size), dp(size)) }
  private fun meta(res: Int, t: String) = LinearLayout(this).apply {
    gravity = Gravity.CENTER; background = round(page, 14); setPadding(dp(9), dp(4), dp(9), dp(4))
    addView(vector(res, 0xFF8A8D96.toInt(), 13)); addView(text(fa(t), 10f, 0xFF8A8D96.toInt()).apply { setPaddingRelative(dp(7), 0, 0, 0) })
  }
  private fun ago(ms: Long): String {
    val m = (System.currentTimeMillis() - ms) / 60_000
    return fa(if (m < 1) "همین حالا" else if (m < 60) "$m دقیقه پیش" else if (m < 1440) "${m / 60} ساعت پیش" else "${m / 1440} روز پیش")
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
    if (prefs.getInt("own_meta", 1) == 1) addView(LinearLayout(context).apply {
      gravity = Gravity.CENTER
      listOf(R.drawable.ic_cal to o.optString("date"), R.drawable.ic_ver to o.optString("version"), R.drawable.ic_eye to o.optInt("views").toString()).filter { it.second.isNotEmpty() }
        .forEach { addView(meta(it.first, it.second), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(3); marginEnd = dp(3) }) }
    }, LinearLayout.LayoutParams(inner, -2).apply { topMargin = dp(8) })
    addView(text(o.getString("title"), 12.5f, ink).apply { setSingleLine(); gravity = Gravity.CENTER; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(inner, -2).apply { topMargin = dp(6) })
    setOnClickListener { Track.send(context, "view", o.getLong("id")); web(o.getString("url")) }
    pressable()
  }

  fun header(title: String, more: (() -> Unit)? = null) = body.addView(LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(18), dp(16), dp(8))
    addView(View(context).apply { background = round(gold, 3) }, LinearLayout.LayoutParams(dp(5), dp(18)).apply { marginEnd = dp(8) })
    addView(text(title, 15.5f, ink).apply { setTypeface(font, Typeface.BOLD) }, LinearLayout.LayoutParams(0, -2, 1f))
    if (more != null) { addView(text("مشاهده همه", 11f, ink).apply { background = round(card1, 14); setPadding(dp(12), dp(4), dp(12), dp(4)) }); setOnClickListener { more() } }
  })

  // a horizontal strip that always rests on its RTL start (the first items), and doesn't fight the page's own vertical scroll
  private fun hscroll(line: LinearLayout): HorizontalScrollView = HorizontalScrollView(this).apply {
    isHorizontalScrollBarEnabled = false; layoutDirection = View.LAYOUT_DIRECTION_RTL; overScrollMode = View.OVER_SCROLL_NEVER
    addView(line)
    setOnTouchListener { v, e ->
      when (e.action) { android.view.MotionEvent.ACTION_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
        android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false) }
      v.onTouchEvent(e)
    }
    post { if (line.width > width) scrollTo(line.width - width, 0) }
  }

  private fun strip(views: List<View>) {
    val line = LinearLayout(this).apply { setPadding(dp(9), dp(3), dp(9), dp(6)); clipToPadding = false }
    views.forEach { line.addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(4); marginEnd = dp(4) }) }
    body.addView(hscroll(line))
  }

  private val sorts = listOf("new" to "جدیدترین", "old" to "قدیمی ترین", "views" to "پربازدیدترین", "comments" to "بیشترین نظر", "random" to "رندوم")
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

  private var kept: List<View>? = null
  private var keptAt = 0L
  private var lastEvent = 0L
  private val fresh30 = 30 * 60_000L

  private fun forgetHome() { kept = null; getSharedPreferences("cache", 0).edit().remove("time_feed").apply() }

  // finds every horizontal strip under a view and snaps it back to its RTL start (the first cards, not the "بیشتر" tile)
  private fun snapStrips(v: View) {
    if (v is HorizontalScrollView) { val c = v.getChildAt(0); v.post { if (c != null && c.width > v.width) v.scrollTo(c.width - v.width, 0) else v.scrollTo(0, 0) } }
    else if (v is android.view.ViewGroup) for (i in 0 until v.childCount) snapStrips(v.getChildAt(i))
  }

  private fun home() {
    inList = false; select(0); scroll.scrollTo(0, 0)
    val old = kept
    if (old != null && System.currentTimeMillis() - keptAt < fresh30) {
      ++request; body.removeAllViews()
      old.forEach { (it.parent as? android.view.ViewGroup)?.removeView(it); body.addView(it); snapStrips(it) }
      return
    }
    kept = null
    load("feed", "feed") { json ->
      val o = JSONObject(json); rows = o.getJSONArray("rows"); o.optJSONObject("app")?.let { applyRemote(it) }
      val search = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = round(0xFF0A7D55.toInt(), 24); elevation = dp(4).toFloat(); setPadding(dp(16), dp(2), dp(16), dp(2)) }
      search.addView(vector(R.drawable.ic_search, Color.WHITE, 22))
      search.addView(EditText(this).apply {
        hint = "جستجو در ویدیو پلاگین…"; textSize = 13f; typeface = font; setTextColor(Color.WHITE); setHintTextColor(0xCCFFFFFF.toInt()); background = null; setSingleLine(); imeOptions = EditorInfo.IME_ACTION_SEARCH
        setOnEditorActionListener { v, _, _ -> if (v.text.isNotBlank()) list("نتایج جستجو", "&s=" + Uri.encode(v.text.toString())); false }
      }, LinearLayout.LayoutParams(0, -2, 1f))
      body.addView(search, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(12), dp(14), dp(6)) })
      if (prefs.getInt("own_circles", remote("circles", 1)) == 1) strip(ordered().filter { !hidden(it.getString("slug")) }.map { r ->
        LinearLayout(this).apply {
          orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
          addView(FrameLayout(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(card1); setStroke(dp(1), 0x1A000000) }
            elevation = dp(1).toFloat(); setPadding(dp(13), dp(13), dp(13), dp(13))
            addView(icon(r, 30))
          }, LinearLayout.LayoutParams(dp(60), dp(60)))
          addView(text(r.getString("name"), 10.5f, ink).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, dp(5), 0, 0) }, LinearLayout.LayoutParams(dp(68), -2))
          setOnClickListener { list(r.getString("name"), "&cat=" + r.getString("slug")) }; pressable()
        }
      })
      section(rows.getJSONObject(0))
      val rest = ordered().filter { !hidden(it.getString("slug")) }
      val mine = request
      fun next(i: Int) {
        if (mine != request || tab != 0 || inList) return
        if (i < rest.size) { section(rest[i]); body.postDelayed({ next(i + 1) }, 90) }
        else { kept = (0 until body.childCount).map { body.getChildAt(it) }; keptAt = System.currentTimeMillis() }
      }
      body.postDelayed({ next(0) }, 120)
    }
  }

  private fun section(r: JSONObject) {
    val slug = r.getString("slug"); val name = r.getString("name")
    val line = LinearLayout(this).apply { setPadding(dp(11), dp(3), dp(11), dp(6)) }
    val showcase = FrameLayout(this)
    var order = "new"
    fun fill(a: JSONArray) {
      if (slug.isEmpty()) {
        showcase.removeAllViews()
        val slides = (0 until minOf(remote("slides", 8), a.length())).map { card(a.getJSONObject(it), screenW - dp(28)) }
        if (slides.isNotEmpty()) showcase.addView(Slider(this, slides, prefs.getInt("slide", remote("slide", 5)) * 1000L))
        return
      }
      line.removeAllViews()
      for (i in 0 until a.length()) line.addView(card(a.getJSONObject(i), screenW * 84 / 100), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5); marginEnd = dp(5) })
      moreTile(line, slug, order, (0 until a.length()).map { a.getJSONObject(it).getInt("id") }.toMutableSet(), 1)
    }
    var sort = sorts[0]
    body.addView(LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL; background = round(card1, 22); elevation = dp(2).toFloat(); setPadding(dp(12), dp(9), dp(9), dp(9))
      addView(View(context).apply { background = round(gold, 3) }, LinearLayout.LayoutParams(dp(4), dp(22)).apply { marginEnd = dp(8) })
      addView(if (slug.isEmpty()) vector(R.drawable.ic_star, 0xFFE0A800.toInt(), 26) else icon(r, 28))
      addView(text(name, 14f, ink).apply { setTypeface(font, Typeface.BOLD); setPadding(dp(8), 0, dp(8), 0) }, LinearLayout.LayoutParams(0, -2, 1f))
      val pickText = text(sort.second, 11f, ink).apply { setPadding(dp(6), 0, 0, 0) }
      val pick = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; background = round(if (dark) 0xFF2E2F36.toInt() else 0xFFE2F4EB.toInt(), 16); setPadding(dp(10), dp(6), dp(10), dp(6)); addView(vector(R.drawable.ic_sort, ink, 16)); addView(pickText); pressable() }
      pick.setOnClickListener {
        sortSheet(name, sort.first) { chosen ->
          sort = chosen; order = chosen.first; pickText.text = chosen.second; line.alpha = 0.4f
          io.execute {
            try { val a = JSONArray(Net.api("list&cat=$slug&sort=${chosen.first}&_=" + System.currentTimeMillis())); runOnUiThread { fill(a); line.alpha = 1f } }
            catch (e: Exception) { runOnUiThread { line.alpha = 1f; Toast.makeText(this@MainActivity, "اتصال برقرار نشد", Toast.LENGTH_SHORT).show() } }
          }
        }
      }
      if (slug.isNotEmpty()) addView(pick)
      addView(chip("مشاهده همه", gold, 0xFF1C1C1E.toInt(), 11f).apply { setOnClickListener { list(name, "&cat=$slug&sort=" + sort.first) } }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
    }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(12), dp(34), dp(12), dp(10)) })
    fill(r.getJSONArray("items"))
    if (slug.isEmpty()) body.addView(showcase, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), 0, dp(14), 0) })
    else body.addView(hscroll(line))
  }

  private fun moreButton(run: () -> Unit) = LinearLayout(this).apply {
    gravity = Gravity.CENTER; setPadding(dp(30), dp(13), dp(30), dp(13))
    background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFFFFE259.toInt(), 0xFFFFCC00.toInt(), 0xFFFF9F1A.toInt())).apply { cornerRadius = dp(30).toFloat() }
    addView(vector(R.drawable.ic_down, 0xFF1B1C22.toInt(), 20)); addView(text("نمایش بیشتر", 13.5f, 0xFF1B1C22.toInt()).apply { setPaddingRelative(dp(8), 0, 0, 0) })
    setOnClickListener { run() }; pressable()
  }

  // the round button after the last card of a row: loads more in place
  private fun moreTile(line: LinearLayout, slug: String, sort: String, shown: MutableSet<Int>, page: Int) {
    val label = text("بیشتر", 12f, ink).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) }
    val tile = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
      addView(vector(R.drawable.ic_back, 0xFF1B1C22.toInt(), 58).apply { rotation = 180f; background = round(gold, 30); setPadding(dp(16), dp(16), dp(16), dp(16)) }); addView(label)
    }
    tile.setOnClickListener {
      tile.isEnabled = false; label.text = "…"
      io.execute {
        try {
          val a = JSONArray(Net.api("list&cat=$slug&sort=$sort&page=$page"))
          runOnUiThread {
            val strip = line.parent as HorizontalScrollView
            val oldWidth = line.width; val oldX = strip.scrollX
            strip.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
              override fun onPreDraw(): Boolean { strip.viewTreeObserver.removeOnPreDrawListener(this); strip.scrollTo(oldX + line.width - oldWidth, 0); return true }
            })
            line.removeView(tile)
            for (i in 0 until a.length()) a.getJSONObject(i).let { if (shown.add(it.getInt("id"))) line.addView(card(it, screenW * 84 / 100), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5); marginEnd = dp(5) }) }
            if (a.length() == 20) moreTile(line, slug, sort, shown, page + 1)
          }
        } catch (e: Exception) { runOnUiThread { tile.isEnabled = true; label.text = "دوباره" } }
      }
    }
    line.addView(tile, LinearLayout.LayoutParams(dp(110), -1))
  }

  private fun sortSheet(title: String, current: String, pick: (Pair<String, String>) -> Unit) {
    val d = android.app.Dialog(this)
    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL; setPadding(dp(16), dp(16), dp(16), dp(20))
      background = GradientDrawable().apply { setColor(card1); val c = dp(28).toFloat(); cornerRadii = floatArrayOf(c, c, c, c, 0f, 0f, 0f, 0f) } }
    col.addView(text("مرتب سازی $title", 15f, ink).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(12)) })
    val res = listOf(R.drawable.ic_star, R.drawable.ic_old, R.drawable.ic_eye, R.drawable.ic_comment, R.drawable.ic_shuffle)
    sorts.forEachIndexed { i, x ->
      val on = x.first == current; val color = if (on) 0xFF1B1C22.toInt() else ink
      col.addView(LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; background = round(if (on) gold else page, 18); setPadding(dp(16), dp(13), dp(16), dp(13))
        addView(vector(res[i], color, 20)); addView(text(x.second, 14f, color).apply { setPadding(dp(12), 0, dp(12), 0) })
        setOnClickListener { d.dismiss(); pick(x) }; pressable()
      }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
    }
    d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE); d.setContentView(col)
    d.window?.apply { setBackgroundDrawableResource(android.R.color.transparent); setGravity(Gravity.BOTTOM) }
    d.show(); d.window?.setLayout(-1, -2)
  }

  private fun categories() {
    ++request; inList = false; select(1); body.removeAllViews(); scroll.scrollTo(0, 0)
    val tints = listOf(0xFF4C3FB1 to 0xFF8E7CFF, 0xFF00695C to 0xFF26C6A6, 0xFF6A1B9A to 0xFFC158DC, 0xFF0D47A1 to 0xFF42A5F5, 0xFF1A237E to 0xFF5C6BC0,
      0xFFBF360C to 0xFFFF8A50, 0xFF1B5E20 to 0xFF66BB6A, 0xFFE65100 to 0xFFFFB74D, 0xFF7F2704 to 0xFFE0752D, 0xFF263238 to 0xFF607D8B)
    val all = ordered()
    fun tile(r: JSONObject, n: Int, wide: Boolean): View = FrameLayout(this).apply {
      val (from, to) = tints[n % tints.size]
      background = GradientDrawable(GradientDrawable.Orientation.BL_TR, intArrayOf(from.toInt(), to.toInt())).apply { cornerRadius = dp(30).toFloat(); setStroke(dp(1), 0x55FFFFFF) }
      clipToOutline = true; elevation = dp(6).toFloat()
      val mark = icon(r, 10).apply { alpha = 0.18f; rotation = -15f }
      addView(mark, FrameLayout.LayoutParams(dp(120), dp(120), Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, -dp(22), -dp(24)) })
      addView(FrameLayout(context).apply { background = round(Color.WHITE, 18); setPadding(dp(9), dp(9), dp(9), dp(9)); addView(icon(r, 34)) },
        FrameLayout.LayoutParams(dp(54), dp(54), Gravity.TOP or Gravity.START).apply { setMargins(dp(14), dp(14), dp(14), 0) })
      addView(LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(text(r.getString("name"), if (wide) 19f else 14.5f, Color.WHITE).apply { setTypeface(font, Typeface.BOLD); setSingleLine(); ellipsize = android.text.TextUtils.TruncateAt.END; setPaddingRelative(0, 0, dp(3), 0) })
        addView(text(fa(r.optInt("count").toString()) + " مطلب", 10.5f, 0xDDFFFFFF.toInt()).apply { background = round(0x33000000, 12); setPadding(dp(9), dp(2), dp(9), dp(2)) }, LinearLayout.LayoutParams(-2, -2))
      }, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply { setMargins(dp(16), 0, dp(16), dp(14)) })
      setOnClickListener { list(r.getString("name"), "&cat=" + r.getString("slug")) }; pressable(); rise(n * 45L)
    }
    all.chunked(2).forEachIndexed { line, pair ->
      val row = LinearLayout(this).apply { setPadding(dp(9), 0, dp(9), 0); clipToPadding = false; clipChildren = false }
      for (k in 0..1) {
        val r = pair.getOrNull(k)
        row.addView(if (r == null) View(this) else tile(r, line * 2 + k, false), LinearLayout.LayoutParams(0, dp(148), 1f).apply { setMargins(dp(5), dp(9), dp(5), dp(9)) })
      }
      body.addView(row)
    }
  }

  private var badge: TextView? = null
  private lateinit var brand: TextView
  private fun remote(key: String, def: Int) = prefs.getInt("r_$key", def)
  private fun applyRemote(app: JSONObject) {
    val e = prefs.edit()
    listOf("slide", "slides", "every", "theme", "circles").forEach { if (app.has(it)) e.putInt("r_$it", app.getInt(it)) }
    e.putString("brand", app.optString("brand", "VIDEO  PLUGINS"))
    if (!prefs.contains("every") || !prefs.getBoolean("own_every", false)) e.putInt("every", app.optInt("every", 5))
    e.apply(); brand.text = prefs.getString("brand", "")
  }
  private fun events(json: String) = JSONArray(json).let { a -> (a.length() - 1 downTo 0).map { a.getJSONObject(it) }.filter { System.currentTimeMillis() - it.getLong("time") * 1000 < 86_400_000L } }
  private fun showBadge(n: Int) { badge?.apply { text = fa(if (n > 9) "9+" else n.toString()); visibility = if (n > 0) View.VISIBLE else View.GONE } }
  private fun countUnseen() = io.execute {
    try {
      val all = events(Net.api("news&_=" + System.currentTimeMillis()))
      val seen = prefs.getLong("seen", 0)
      val newest = all.firstOrNull()?.getLong("id") ?: 0L
      runOnUiThread { if (newest > lastEvent) { if (lastEvent > 0) forgetHome(); lastEvent = newest }; if (tab != 2) showBadge(all.count { it.getLong("id") > seen }) }
    } catch (e: Exception) { }
  }

  private fun news(filter: String = "") {
    inList = false; select(2); body.removeAllViews(); scroll.scrollTo(0, 0); showBadge(0)
    val seen = prefs.getLong("seen", 0)
    load("news", "news") { json ->
      val everything = events(json)
      everything.firstOrNull()?.let { prefs.edit().putLong("seen", it.getLong("id")).apply() }
      val filters = LinearLayout(this).apply { setPadding(dp(10), dp(8), dp(10), dp(6)) }
      listOf("" to "همه", "1" to "منتشر شده", "2" to "آپدیت شده").forEach { (key, name) ->
        filters.addView(chip(name, if (key == filter) gold else card1, if (key == filter) 0xFF1B1C22.toInt() else ink, 12f).apply {
          gravity = Gravity.CENTER; setPadding(0, dp(11), 0, dp(11)); setOnClickListener { news(key) }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
      }
      body.addView(filters)
      val all = everything.filter { filter.isEmpty() || it.getString("type") == filter }
      if (all.isEmpty()) body.addView(text("در ۲۴ ساعت گذشته خبر تازه ای نبوده", 13f, ink).apply { gravity = Gravity.CENTER; setPadding(0, dp(50), 0, 0) })
      all.forEachIndexed { i, e ->
        val updated = e.getString("type") == "2"
        body.addView(LinearLayout(this).apply {
          orientation = LinearLayout.VERTICAL; background = round(card1, 24); setPadding(dp(8), dp(8), dp(8), dp(12))
          addView(cover(JSONObject().put("image", e.optString("image")), screenW - dp(44)), LinearLayout.LayoutParams(screenW - dp(44), (screenW - dp(44)) * 512 / 1280))
          addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(chip(if (updated) "آپدیت شد" else "منتشر شد", if (updated) 0xFFEA7A1E.toInt() else 0xFF17A34A.toInt(), Color.WHITE))
            if (e.getLong("id") > seen) addView(chip("ندیده", gold, 0xFF1B1C22.toInt()), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(5) })
            addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            addView(meta(R.drawable.ic_old, ago(e.getLong("time") * 1000)))
          }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
          addView(text(e.getString("title"), 13.5f, ink).apply { setSingleLine(); ellipsize = android.text.TextUtils.TruncateAt.END; gravity = Gravity.CENTER; setPadding(dp(6), dp(8), dp(6), 0) }, LinearLayout.LayoutParams(-1, -2))
          setOnClickListener { web(e.getString("url")) }; pressable(); rise(minOf(i, 6) * 40L)
        }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(6), dp(14), dp(6)) })
      }
    }
  }

  private fun repaint() {
    val y = Reveal.scrollY
    build(); settings(); scroll.post { scroll.scrollTo(0, y) }; Reveal.play(this)
  }

  private fun settings() {
    kept = null
    ++request; inList = false; select(3); body.removeAllViews(); scroll.scrollTo(0, 0)
    header("ظاهر برنامه")
    val current = prefs.getInt("theme", 0)
    val modes = LinearLayout(this).apply { setPadding(dp(10), 0, dp(10), 0) }
    listOf(R.drawable.ic_phone to "خودکار", R.drawable.ic_sun to "روز", R.drawable.ic_moon to "شب").forEachIndexed { i, (res, name) ->
      val on = i == current; val color = if (on) 0xFF1B1C22.toInt() else ink
      modes.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = round(if (on) gold else card1, 22); setPadding(0, dp(16), 0, dp(12))
        addView(vector(res, color, 30)); addView(text(name, 12f, color).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) })
        setOnClickListener { v ->
          if (!on) {
            val at = IntArray(2); v.getLocationInWindow(at)
            Reveal.take(window.decorView, at[0] + v.width / 2f, at[1] + v.height / 2f, scroll.scrollY)
            prefs.edit().putInt("theme", i).apply(); repaint()
          }
        }; pressable()
      }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
    }
    body.addView(modes)
    header("سرعت اسلایدر")
    val speed = prefs.getInt("slide", remote("slide", 5))
    val speeds = LinearLayout(this).apply { setPadding(dp(10), 0, dp(10), 0) }
    listOf(3 to "تند", 5 to "معمولی", 8 to "آرام", 0 to "ثابت").forEach { (sec, name) ->
      speeds.addView(chip(name, if (sec == speed) gold else card1, if (sec == speed) 0xFF1B1C22.toInt() else ink, 12f).apply {
        gravity = Gravity.CENTER; setPadding(0, dp(11), 0, dp(11)); setOnClickListener { prefs.edit().putInt("slide", sec).apply(); val y = scroll.scrollY; settings(); scroll.post { scroll.scrollTo(0, y) } }
      }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
    }
    body.addView(speeds)
    header("رنگ اصلی")
    val colors = LinearLayout(this).apply { gravity = Gravity.CENTER; background = round(card1, 22); setPadding(dp(8), dp(12), dp(8), dp(12)) }
    accents.forEachIndexed { i, c ->
      colors.addView(View(this).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c); if (i == prefs.getInt("accent", 0)) setStroke(dp(4), ink) }
        setOnClickListener { v ->
          val at = IntArray(2); v.getLocationInWindow(at)
          Reveal.take(window.decorView, at[0] + v.width / 2f, at[1] + v.height / 2f, scroll.scrollY)
          prefs.edit().putInt("accent", i).apply(); repaint()
        }; pressable()
      }, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginStart = dp(9); marginEnd = dp(9) })
    }
    body.addView(colors, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), 0, dp(14), 0) })
    header("اندازه نوشته")
    val sizes = LinearLayout(this).apply { setPadding(dp(10), 0, dp(10), 0) }
    listOf(1.0f to "کوچک", 1.14f to "استاندارد", 1.28f to "بزرگ").forEach { (value, name) ->
      val on = prefs.getFloat("scale", 1.14f) == value
      sizes.addView(chip(name, if (on) gold else card1, if (on) 0xFF1B1C22.toInt() else ink, 12f).apply {
        gravity = Gravity.CENTER; setPadding(0, dp(11), 0, dp(11)); setOnClickListener { Reveal.scrollY = scroll.scrollY; prefs.edit().putFloat("scale", value).apply(); repaint() }
      }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
    }
    body.addView(sizes)
    header("صفحه خانه")
    listOf("circles" to "نمایش دایره دسته ها", "meta" to "نمایش تاریخ و بازدید روی مطالب").forEach { (key, label) ->
      body.addView(Switch(this).apply {
        text = label; typeface = font; textSize = 14f; setTextColor(ink); background = round(card1, 18); setPadding(dp(16), dp(14), dp(16), dp(14))
        isChecked = prefs.getInt("own_$key", 1) == 1; setOnCheckedChangeListener { _, on -> prefs.edit().putInt("own_$key", if (on) 1 else 0).apply() }
      }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(4), dp(14), dp(4)) })
    }
    header("اعلان ها")
    body.addView(Switch(this).apply {
      text = "اعلان مطالب جدید و آپدیت"; typeface = font; textSize = 13f; setTextColor(ink); background = round(card1, 18); setPadding(dp(16), dp(14), dp(16), dp(14))
      isChecked = prefs.getBoolean("notify", true); setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("notify", on).apply() }
    }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), 0, dp(14), 0) })
    val power = getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
    helper(R.drawable.n_bell, "ارسال سریع تر در پس زمینه", if (power) "فعال است" else "اختیاری؛ برای رسیدن به موقع اعلان", power) { if (!power) battery() }
    if (Build.MANUFACTURER.equals("Xiaomi", true))
      helper(R.drawable.ic_ver, "شروع خودکار شیائومی", "اختیاری؛ اگر اعلان دیر می رسد", false) { openSettings(Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")) }
    header("چیدمان صفحه خانه")
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false }
    fun save() {
      val slugs = (0 until box.childCount).map { box.getChildAt(it).tag as String }
      prefs.edit().putString("order", slugs.joinToString(",")).apply()
      for (i in 0 until box.childCount) ((box.getChildAt(i) as LinearLayout).getChildAt(0) as TextView).text = fa((i + 1).toString())
    }
    fun move(row: View, step: Int) {
      val from = box.indexOfChild(row); val to = from + step
      if (to < 0 || to >= box.childCount) return
      val other = box.getChildAt(to)
      val distance = (other.top - row.top).toFloat()
      row.animate().cancel(); other.animate().cancel()
      box.removeView(row); box.addView(row, to)
      row.translationY = -distance; other.translationY = distance
      row.elevation = dp(10).toFloat(); row.scaleX = 1.04f; row.scaleY = 1.04f
      row.animate().translationY(0f).scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(android.view.animation.DecelerateInterpolator()).withEndAction { row.elevation = dp(2).toFloat() }.start()
      other.animate().translationY(0f).setDuration(320).start()
      save()
    }
    ordered().forEachIndexed { i, r ->
      val slug = r.getString("slug")
      val row = LinearLayout(this).apply { tag = slug; gravity = Gravity.CENTER_VERTICAL; background = round(card1, 20); elevation = dp(2).toFloat(); setPadding(dp(12), dp(8), dp(8), dp(8)) }
      row.addView(chip(fa((i + 1).toString()), gold, 0xFF1C1C1E.toInt(), 11f))
      row.addView(icon(r, 30).apply { (layoutParams as LinearLayout.LayoutParams).marginStart = dp(8) })
      val name = text(r.getString("name"), 13f, ink).apply { setPadding(dp(8), 0, dp(8), 0); alpha = if (hidden(slug)) 0.4f else 1f }
      row.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
      row.addView(Switch(this).apply { isChecked = !hidden(slug); setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("hide_$slug", !on).apply(); name.animate().alpha(if (on) 1f else 0.4f).start() } })
      listOf(R.drawable.ic_up to -1, R.drawable.ic_down to 1).forEach { (res, step) ->
        row.addView(vector(res, ink, 34).apply { background = round(page, 12); setPadding(dp(7), dp(7), dp(7), dp(7)); setOnClickListener { move(row, step) }; (layoutParams as LinearLayout.LayoutParams).marginStart = dp(5) })
      }
      box.addView(row, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(4), dp(14), dp(4)) })
    }
    body.addView(box)
  }

  private fun helper(res: Int, title: String, note: String, done: Boolean, run: () -> Unit) {
    val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = round(card1, 20); setPadding(dp(14), dp(12), dp(14), dp(12)); setOnClickListener { run() }; pressable() }
    row.addView(vector(res, 0xFF1B1C22.toInt(), 40).apply { background = round(if (done) 0xFF7BE0A8.toInt() else gold, 20); setPadding(dp(9), dp(9), dp(9), dp(9)) })
    row.addView(LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), 0)
      addView(text(title, 13f, ink)); addView(text(note, 10.5f, 0xFF8A8D96.toInt()))
    }, LinearLayout.LayoutParams(0, -2, 1f))
    body.addView(row, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(8), dp(14), 0) })
  }

  private fun setup() {
    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
  }
  private fun battery() {
    if (!getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(packageName))
      openSettings(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
  }

  private fun openSettings(i: Intent) {
    try { startActivity(i) } catch (e: Exception) { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
  }

  fun menu(title: String, strong: Boolean, run: () -> Unit) = body.addView(text(title, 14f, if (strong) 0xFF15161B.toInt() else ink).apply {
    background = round(if (strong) gold else card1, 18); setPadding(dp(20), dp(17), dp(20), dp(17)); setOnClickListener { run() }
  }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16), dp(6), dp(16), dp(6)) })

  private fun fadeView(root: View, top: Boolean) = object : View(this) {
    val back = backdrop()
    val mask = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
    override fun onDraw(c: android.graphics.Canvas) {
      val at = IntArray(2); getLocationInWindow(at); val base = IntArray(2); root.getLocationInWindow(base)
      val layer = c.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
      c.save(); c.translate((base[0] - at[0]).toFloat(), (base[1] - at[1]).toFloat()); back.setBounds(0, 0, root.width, root.height); back.draw(c); c.restore()
      val a = 0xD9000000.toInt(); val b = if (top) 0xC3000000.toInt() else 0x96000000.toInt()
      mask.shader = android.graphics.LinearGradient(0f, 0f, 0f, height.toFloat(), if (top) intArrayOf(a, b, 0) else intArrayOf(0, b, a), null, android.graphics.Shader.TileMode.CLAMP)
      c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), mask)
      c.restoreToCount(layer)
    }
  }

  // pictures and logos are downloaded once and kept on the phone
  private fun cached(url: String): ByteArray {
    val dir = java.io.File(filesDir, "img").apply { mkdirs() }
    val file = java.io.File(dir, Integer.toHexString(url.hashCode()) + "_" + url.length)
    if (file.length() > 0) return file.readBytes()
    val data = Net.bytes(url)
    file.writeBytes(data)
    dir.listFiles()?.let { all -> if (all.size > 400) all.sortedBy { it.lastModified() }.take(100).forEach { it.delete() } }
    return data
  }

  // full-width cards with "load more"
  private var stories = JSONArray()
  private lateinit var ring: View
  private lateinit var invite: TextView

  private fun newest() = (0 until stories.length()).maxOfOrNull { stories.getJSONObject(it).getLong("id") } ?: 0L
  private fun showStory() {
    val any = stories.length() > 0
    ring.visibility = if (any) View.VISIBLE else View.GONE
    invite.visibility = if (any && newest() > prefs.getLong("story_seen", 0)) View.VISIBLE else View.GONE
    if (invite.visibility == View.GONE) invite.clearAnimation()
  }
  private fun loadStories() = io.execute {
    try { val a = JSONArray(Net.api("stories&_=" + System.currentTimeMillis())); runOnUiThread { stories = a; showStory() } } catch (e: Exception) { }
  }

  private fun storyFrom(i: Intent) {
    if (!i.getBooleanExtra("story", false)) return
    i.removeExtra("story")
    io.execute {
      try { val a = JSONArray(Net.api("stories&_=" + System.currentTimeMillis())); runOnUiThread { stories = a; showStory(); openStories() } } catch (e: Exception) { }
    }
  }
  override fun onNewIntent(i: Intent) { super.onNewIntent(i); storyFrom(i) }

  private fun openStories() {
    if (stories.length() == 0) return
    prefs.edit().putLong("story_seen", newest()).apply(); showStory()
    val d = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
    val page = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()); layoutDirection = View.LAYOUT_DIRECTION_LTR }
    val picture = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
    page.addView(picture, FrameLayout.LayoutParams(-1, -1))
    val bars = LinearLayout(this)
    val fills = (0 until stories.length()).map {
      val track = FrameLayout(this).apply { setBackgroundColor(0x55FFFFFF) }
      val fill = View(this).apply { setBackgroundColor(Color.WHITE); pivotX = 0f; scaleX = 0f }
      track.addView(fill, FrameLayout.LayoutParams(-1, -1)); bars.addView(track, LinearLayout.LayoutParams(0, dp(3), 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
      fill
    }
    page.addView(bars, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { setMargins(dp(10), dp(14), dp(10), 0) })
    val age = text("", 11f, Color.WHITE).apply { background = round(0x66000000, 14); setPadding(dp(12), dp(5), dp(12), dp(5)) }
    page.addView(age, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { setMargins(dp(12), dp(30), 0, 0) })
    val open = text("مشاهده لینک مطلب", 14f, 0xFF1B1C22.toInt()).apply { gravity = Gravity.CENTER; background = round(0xFFFFCC00.toInt(), 28); setPadding(dp(46), dp(13), dp(46), dp(13)) }
    page.addView(open, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(44) })
    val close = text("بستن", 12f, Color.WHITE).apply { background = round(0x66000000, 16); setPadding(dp(14), dp(6), dp(14), dp(6)); setOnClickListener { d.dismiss() } }
    page.addView(close, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { setMargins(0, dp(30), dp(12), 0) })
    var at = 0
    var timer: android.animation.ValueAnimator? = null
    fun show(i: Int) {
      timer?.removeAllListeners(); timer?.cancel()
      if (i >= stories.length()) { d.dismiss(); return }
      at = maxOf(0, i)
      val minutes = (System.currentTimeMillis() / 1000 - stories.getJSONObject(at).getLong("id")) / 60
      val story = stories.getJSONObject(at); val link = story.optString("link")
      Track.send(this, "story", story.getLong("id"))
      age.post { age.text = fa(if (minutes < 60) "${maxOf(1L, minutes)} دقیقه پیش" else "${minutes / 60} ساعت پیش") + "  ·  " + fa("${at + 1} از ${stories.length()}") }
      picture.setImageDrawable(null); image(picture, story.getString("image"))
      open.visibility = if (link.isEmpty()) View.GONE else View.VISIBLE
      val go = View.OnClickListener { if (link.isNotEmpty()) { Track.send(this, "storyclick", story.getLong("id")); d.dismiss(); web(link) } }
      open.setOnClickListener(go)
      fills.forEachIndexed { n, f -> f.scaleX = if (n < at) 1f else 0f }
      timer = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 7000; interpolator = android.view.animation.LinearInterpolator()
        addUpdateListener { fills[at].scaleX = it.animatedValue as Float }
        addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { show(at + 1) } })
        start()
      }
    }
    // the right part goes forward, the left part goes back
    var downAt = 0L; var downY = 0f
    val chrome = listOf<View>(bars, close)
    picture.setOnTouchListener { v, e ->
      when (e.action) {
        android.view.MotionEvent.ACTION_DOWN -> {   // holding freezes the story
          downAt = e.eventTime; downY = e.y; timer?.pause()
          (chrome + open).forEach { it.animate().alpha(0f).setStartDelay(220).setDuration(160).start() }
        }
        android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
          (chrome + open).forEach { it.animate().cancel(); it.alpha = 1f }
          val swiped = e.y - downY > dp(90)
          timer?.resume()
          if (swiped) d.dismiss()
          else if (e.action == android.view.MotionEvent.ACTION_UP && e.eventTime - downAt < 250) show(if (e.x > v.width / 3f) at + 1 else at - 1)
        }
      }
      true
    }
    d.setOnDismissListener { timer?.removeAllListeners(); timer?.cancel() }
    d.setContentView(page); d.show(); show(0)
  }

  private val waiting = mutableListOf<Pair<ImageView, String>>()
  private var checking = false
  private fun later(v: ImageView, url: String) { if (url.isNotEmpty()) { waiting.add(v to url); check() } }
  private fun check() {
    if (checking) return
    checking = true
    window.decorView.postDelayed({
      checking = false
      val h = resources.displayMetrics.heightPixels; val at = IntArray(2)
      val near = waiting.filter { (v, _) ->
        if (!v.isShown || v.width == 0) false else { v.getLocationOnScreen(at); at[1] < h * 3 / 2 && at[1] > -h / 2 && at[0] < screenW * 3 / 2 && at[0] + v.width > -screenW / 2 }
      }
      near.forEach { waiting.remove(it); image(it.first, it.second) }
      if (waiting.size > 300) waiting.removeAll { !it.first.isAttachedToWindow }
    }, 60)
  }

  private fun list(title: String, query: String) {
    inList = true; scroll.scrollTo(0, 0)
    load("list$query&page=1", null) { json ->
      val a = JSONArray(json)
      header(title)
      if (a.length() == 0) body.addView(text("چیزی پیدا نشد", 13f).apply { gravity = Gravity.CENTER })
      val cards = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
      body.addView(cards)
      val shown = mutableSetOf<Int>()
      fun add(items: JSONArray) {
        for (i in 0 until items.length()) items.getJSONObject(i).let {
          if (shown.add(it.getInt("id"))) cards.addView(card(it, screenW - dp(28)), LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(14), dp(6), dp(14), dp(6)) })
        }
      }
      add(a)
      if (a.length() == 20) {
        var page = 2
        val mine = request
        lateinit var more: LinearLayout
        more = moreButton {
          val label = more.getChildAt(1) as TextView
          more.isEnabled = false; label.text = "در حال دریافت…"
          io.execute {
            try {
              val next = JSONArray(Net.api("list$query&page=$page"))
              runOnUiThread {
                if (mine == request) {
                  add(next); page++
                  more.isEnabled = true; label.text = "نمایش بیشتر"
                  if (next.length() < 20) more.visibility = View.GONE
                }
              }
            } catch (e: Exception) { runOnUiThread { more.isEnabled = true; label.text = "دوباره تلاش کن" } }
          }
        }
        body.addView(more, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(12); bottomMargin = dp(24) })
      }
    }
  }

  fun image(v: ImageView, url: String) {
    if (url.isEmpty()) return
    if (url.substringBefore('?').endsWith(".svg", true)) {
      images.get(url)?.let { v.setImageBitmap(it); return }
      io.execute {
        try {
          val svg = com.caverock.androidsvg.SVG.getFromInputStream(cached(url).inputStream())
          if (svg.documentViewBox == null && svg.documentWidth > 0) svg.setDocumentViewBox(0f, 0f, svg.documentWidth, svg.documentHeight)
          svg.setDocumentWidth("100%"); svg.setDocumentHeight("100%")
          val bmp = android.graphics.Bitmap.createBitmap(160, 160, android.graphics.Bitmap.Config.ARGB_8888)
          svg.renderToCanvas(android.graphics.Canvas(bmp))
          images.put(url, bmp); runOnUiThread { v.setImageBitmap(bmp) }
        } catch (e: Exception) { }
      }
      return
    }
    images.get(url)?.let { v.setImageBitmap(it); return }
    if (Build.VERSION.SDK_INT >= 28 && url.substringBefore('?').endsWith(".gif", true)) {
      io.execute {
        try {
          val d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(java.nio.ByteBuffer.wrap(cached(url))))
          runOnUiThread { v.setImageDrawable(d); (d as? android.graphics.drawable.AnimatedImageDrawable)?.start() }
        } catch (e: Exception) { }
      }
      return
    }
    io.execute {
      try {
        val raw = cached(url)
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, size)
        var sample = 1
        while (size.outWidth / (sample * 2) >= screenW * 3 / 4) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }.also { if (url.substringBefore('?').endsWith(".png", true)) it.inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888 }) ?: return@execute
        images.put(url, bmp); runOnUiThread { v.setImageBitmap(bmp); v.imageAlpha = 0; android.animation.ValueAnimator.ofInt(0, 255).apply { duration = 250; addUpdateListener { v.imageAlpha = it.animatedValue as Int }; start() } }
      } catch (e: Exception) { }
    }
  }
}
