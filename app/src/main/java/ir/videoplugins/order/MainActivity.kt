package ir.videoplugins.order
import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.view.WindowCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import java.util.concurrent.Executors

class MainActivity : Activity() {
  private lateinit var s: Store
  private lateinit var p: Palette
  private val io = Executors.newFixedThreadPool(3)
  private val ui = Handler(Looper.getMainLooper())
  private var orders = listOf<Order>()
  private var filter = "all"
  private var query = ""
  private var tab = 0
  private var shell = false
  private var content: FrameLayout? = null
  private var navBar: LinearLayout? = null
  private var swipe: SwipeRefreshLayout? = null
  private var homeBox: LinearLayout? = null
  private var statsBox: LinearLayout? = null
  private var listBox: LinearLayout? = null
  private var chipBox: LinearLayout? = null
  private var searchBox: EditText? = null
  private var pendingSms: Triple<String, String, Int>? = null
  private val tick = object : Runnable {
    override fun run() { if (shell) load(false); ui.postDelayed(this, 20_000) }
  }

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    s = Store(this)
    // dialogs, lists and switches take their text colours from the theme, so it must match day or night
    setTheme(if (isNight(this, s.theme)) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar)
    p = Palette(isNight(this, s.theme), s.accentColor)
    // targetSdk 35 (Android 15) enforces edge-to-edge and ignores statusBarColor/navigationBarColor,
    // so without this the system draws its own black scrim behind the gesture bar in light mode.
    // We opt in explicitly and paint the inset areas ourselves (see root()/nav()) so it's always p.bg.
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.statusBarColor = Color.TRANSPARENT; window.navigationBarColor = Color.TRANSPARENT
    WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !p.dark
    WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !p.dark
    Notifier.channels(this)
    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
      requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    if (s.token == null) showLogin() else { showMain(); Alarms.schedule(this) }
    if (b == null) showSplash()
  }

  override fun onResume() { super.onResume(); if (isNight(this, s.theme) != p.dark) recreate(); ui.removeCallbacks(tick); ui.postDelayed(tick, 20_000); if (shell) load(false) }
  override fun onPause() { super.onPause(); ui.removeCallbacks(tick) }

  private fun root(content: View): View = FrameLayout(this).apply {
    setBackgroundColor(p.bg); layoutDirection = View.LAYOUT_DIRECTION_RTL
    addView(content, FrameLayout.LayoutParams(-1, -1))
    // edge-to-edge: pad by the real system-bar insets ourselves, painted in p.bg, so the
    // status bar / gesture bar area is never left to the system's own (black) fallback.
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
      val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
      v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
      insets
    }
  }

  private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

  private fun circle(size: Int, bg: Int, inner: View) = FrameLayout(this).apply {
    background = pill(bg, size / 2); addView(inner, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER)); layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
  }

  private fun glyph(res: Int, tint: Int) = ImageView(this).apply { setImageResource(res); setColorFilter(tint) }

  // ---------- splash ----------
  // a quiet, premium entrance: a gold glow breathes behind the mark, the logo drops in with a soft
  // overshoot, a single light sweep crosses it once, then the title rises in behind it.
  private fun showSplash() {
    val gold = 0xFFE8B84B.toInt()

    // two concentric rings that pulse outward and fade, like a slow heartbeat behind the mark
    fun ring(size: Int) = View(this).apply {
      background = android.graphics.drawable.GradientDrawable().apply {
        shape = android.graphics.drawable.GradientDrawable.OVAL
        gradientType = android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT
        gradientRadius = dp(size) / 2f
        colors = intArrayOf(0x55E8B84B, 0x00E8B84B)
      }
    }
    val ringOuter = ring(260); val ringInner = ring(190)

    val logoFrame = FrameLayout(this).apply { clipChildren = true; clipToPadding = true }
    // a white rounded card sits behind the mark -- it reads cleanly against the dark splash
    // background, with the glowing rings still visible around its edges
    val logoCard = View(this).apply { background = pill(Color.WHITE, 30); elevation = dp(10).toFloat() }
    val logo = ImageView(this).apply { setImageResource(R.drawable.ic_splash_mark) }
    // the diagonal light bar that will sweep across the logo once
    val shine = View(this).apply {
      rotation = 18f; alpha = 0f
      background = android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(0x00FFFFFF, 0x66FFFFFF, 0x00FFFFFF)
      )
    }
    logoFrame.addView(logoCard, FrameLayout.LayoutParams(dp(132), dp(132), Gravity.CENTER))
    logoFrame.addView(logo, FrameLayout.LayoutParams(dp(96), dp(96), Gravity.CENTER))
    logoFrame.addView(shine, FrameLayout.LayoutParams(dp(46), dp(220), Gravity.CENTER))

    val title = tv("VP Order", 27f, Color.WHITE, true).apply { gravity = Gravity.CENTER; alpha = 0f; translationY = dp(14).toFloat() }
    val subtitle = tv("مدیریت سفارش‌های ویدیو پلاگین", 13f, gold).apply { gravity = Gravity.CENTER; alpha = 0f; translationY = dp(10).toFloat(); setPadding(0, dp(6), 0, 0) }

    val stage = FrameLayout(this).apply {
      addView(ringOuter, FrameLayout.LayoutParams(dp(260), dp(260), Gravity.CENTER))
      addView(ringInner, FrameLayout.LayoutParams(dp(190), dp(190), Gravity.CENTER))
      addView(logoFrame, FrameLayout.LayoutParams(dp(150), dp(150), Gravity.CENTER))
    }
    val splash = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; isClickable = true
      background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF1A1C24.toInt(), getColor(R.color.ink)))
      addView(stage, LinearLayout.LayoutParams(dp(260), dp(260)))
      addView(title, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
      addView(subtitle)
    }
    addContentView(splash, ViewGroup.LayoutParams(-1, -1))

    // start state: everything hidden, logo slightly small and rotated, rings collapsed
    logo.alpha = 0f; logo.scaleX = .55f; logo.scaleY = .55f; logo.rotation = -10f

    fun pulse(v: View, delay: Long) {
      v.scaleX = .4f; v.scaleY = .4f; v.alpha = 0f
      v.animate().setStartDelay(delay).alpha(1f).scaleX(1f).scaleY(1f).setDuration(1100)
        .setInterpolator(android.view.animation.DecelerateInterpolator())
        .withEndAction {
          v.animate().setStartDelay(0).alpha(0f).scaleX(1.15f).scaleY(1.15f).setDuration(900)
            .setInterpolator(android.view.animation.AccelerateInterpolator()).withEndAction { if (splash.parent != null) pulse(v, 0) }.start()
        }.start()
    }
    pulse(ringOuter, 250); pulse(ringInner, 450)

    // the mark drops in with a soft overshoot, then the light sweeps across it once
    logo.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(0f).setStartDelay(150).setDuration(650)
      .setInterpolator(android.view.animation.OvershootInterpolator(1.6f))
      .withEndAction {
        shine.translationX = -dp(260).toFloat()
        shine.animate().alpha(1f).setDuration(120).start()
        shine.animate().translationX(dp(260).toFloat()).setStartDelay(0).setDuration(550)
          .setInterpolator(android.view.animation.DecelerateInterpolator())
          .withEndAction { shine.animate().alpha(0f).setDuration(150).start() }.start()
      }.start()

    // title and subtitle rise in just after the mark settles
    title.animate().alpha(1f).translationY(0f).setStartDelay(500).setDuration(500).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    subtitle.animate().alpha(1f).translationY(0f).setStartDelay(650).setDuration(500).setInterpolator(android.view.animation.DecelerateInterpolator()).start()

    // a calm exit: the whole scene lifts slightly and fades
    splash.postDelayed({
      splash.animate().alpha(0f).translationY(-dp(16).toFloat()).setDuration(400)
        .setInterpolator(android.view.animation.AccelerateInterpolator())
        .withEndAction { (splash.parent as? ViewGroup)?.removeView(splash) }.start()
    }, 2300)
  }

  // ---------- login ----------
  private fun input(hint: String, secret: Boolean, value: String = "") = EditText(this).apply {
    this.hint = hint; setText(value); textSize = 15f; setTextColor(p.text); setHintTextColor(p.sub); typeface = font()
    background = pill(p.field, 14, 1, p.line); setPadding(dp(16), 0, dp(16), 0); layoutDirection = View.LAYOUT_DIRECTION_LTR; gravity = Gravity.START or Gravity.CENTER_VERTICAL
    inputType = if (secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
    setSingleLine()
  }

  private fun showLogin() {
    listBox = null; swipe = null
    val user = input("نام کاربری یا ایمیل", false, s.user)
    val pass = input("رمز عبور", true)
    val site = input("آدرس سایت", false, s.base)
    val err = tv("", 12f, p.red).apply { gravity = Gravity.CENTER }
    lateinit var go: Button
    go = btn("ورود", p.accent, p.onAccent) {
      val u = user.text.toString().trim(); val pw = pass.text.toString(); val b = site.text.toString().trim().trimEnd('/')
      if (u.isEmpty() || pw.isEmpty()) { err.text = "نام کاربری و رمز عبور را وارد کنید"; return@btn }
      go.isEnabled = false; go.text = "در حال ورود…"; err.text = ""
      io.execute {
        try {
          Site.login(this, b, u, pw, "")
          ui.post {
            PollWorker.schedule(this); Alarms.schedule(this)
            showMain(); askBattery()
          }
        } catch (e: Api.Fail) { ui.post { err.text = e.message; go.isEnabled = true; go.text = "ورود" } }
      }
    }
    go.textSize = 15f
    val col = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(28), dp(48), dp(28), dp(24))
      addView(ImageView(context).apply { setImageResource(R.drawable.logo) }, LinearLayout.LayoutParams(dp(96), dp(96)))
      addView(tv("VP Order", 24f, p.text, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0) })
      addView(tv("با نام کاربری و رمز مدیریت سایت وارد شوید", 13f, p.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(28)) })
      for (v in listOf(user, pass, site)) addView(v, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(12) })
      addView(err, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
      addView(go, LinearLayout.LayoutParams(-1, dp(52)))
      addView(tv("فقط یک بار وارد می‌شوید و دیگر لازم نیست دوباره وارد شوید.", 11f, p.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) })
    }
    setContentView(root(ScrollView(this).apply { addView(col) }))
  }

  // ---------- shell: three tabs, like a payment app ----------
  private fun showMain() {
    shell = true
    val area = FrameLayout(this); content = area
    navBar = nav()
    // the nav bar FLOATS over the content (FrameLayout overlay, not a layout sibling below it) --
    // that's what lets scrolled rows actually pass behind the translucent glass bar, which is the
    // only thing that makes a frosted-glass surface visually read as glass in the first place.
    // a soft gradient scrim sits between the content and the bar -- not fully opaque, so scrolled
    // rows gradually melt into the background (like Telegram's list fade) instead of being sliced
    // off by a hard edge, while still letting a hint of them show through the glass above it
    val fade = View(this).apply {
      isClickable = false; isFocusable = false
      background = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(Color.argb(0, Color.red(p.bg), Color.green(p.bg), Color.blue(p.bg)),
                   Color.argb(235, Color.red(p.bg), Color.green(p.bg), Color.blue(p.bg)))
      )
    }
    val col = FrameLayout(this).apply {
      addView(area, FrameLayout.LayoutParams(-1, -1))
      addView(fade, FrameLayout.LayoutParams(-1, dp(150), Gravity.BOTTOM))
      addView(navBar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
    }
    setContentView(root(col))
    if (orders.isEmpty()) orders = s.loadOrders()
    selectTab(tab)
    load(true)
  }

  // a floating, minimal pill bar instead of a flat full-width strip
  private fun nav(): LinearLayout = LinearLayout(this).apply {
    // fully transparent -- it only exists to inset the floating pill; content must show through
    // everywhere else, or the glass bar would just be sitting on another opaque flat colour again.
    setPadding(dp(20), 0, dp(20), dp(20))
    val bar = LinearLayout(context).apply {
      // flat, solid bar -- Telegram-style, not glass/translucent
      background = pill(p.card, 26, 1, p.line); elevation = dp(10).toFloat(); setPadding(0, dp(12), 0, dp(12))
      listOf(Triple("خانه", R.drawable.i_home, 0), Triple("سفارش‌ها", R.drawable.i_list, 1), Triple("آمار", R.drawable.i_chart, 2), Triple("تنظیمات", R.drawable.i_gear, 3)).forEach { (name, res, i) ->
        // the icon itself is a fixed 20dp glyph inside a 38dp circular badge, so the badge stays a true circle, never a stretched pill
        val icon = glyph(res, p.sub)
        val holder = FrameLayout(context).apply {
          addView(icon, FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
          // the orders tab gets a small pending-count badge, built hidden and filled in by refreshNav()
          if (i == 1) addView(tv("", 9f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = pill(0xFFE5484D.toInt(), 100); visibility = View.GONE
          }, FrameLayout.LayoutParams(dp(16), dp(16), Gravity.TOP or Gravity.END).apply { topMargin = -dp(2); marginEnd = -dp(4) })
        }
        val item = LinearLayout(context).apply {
          orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; tag = i
          background = ripple(pill(Color.TRANSPARENT, 18), p.text)
          addView(holder, LinearLayout.LayoutParams(dp(38), dp(38)))
          addView(tv(name, 10f, p.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(5), 0, 0) })
          setOnClickListener { selectTab(i) }
        }
        addView(item, LinearLayout.LayoutParams(0, -2, 1f))
      }
    }
    addView(bar, LinearLayout.LayoutParams(-1, -2))
  }

  private fun refreshNav() {
    val bar = (navBar?.getChildAt(0) as? LinearLayout) ?: return
    for (k in 0 until bar.childCount) {
      val item = bar.getChildAt(k) as LinearLayout; val on = item.tag == tab
      val holder = item.getChildAt(0) as FrameLayout; val label = item.getChildAt(1) as TextView
      holder.background = if (on) pill(p.accent, 100) else null   // radius clamps to half the badge's size, so this is always a true circle
      (holder.getChildAt(0) as ImageView).setColorFilter(if (on) p.onAccent else p.sub)
      label.setTextColor(if (on) p.text else p.sub)
      if (holder.childCount > 1) (holder.getChildAt(1) as TextView).apply {
        val n = orders.count { !it.done }
        if (n > 0) { text = (if (n > 99) "۹۹+" else n.toString().fa()); visibility = View.VISIBLE } else visibility = View.GONE
      }
    }
  }

  private fun selectTab(i: Int) {
    tab = i; swipe = null; homeBox = null; statsBox = null; listBox = null; chipBox = null; searchBox = null
    val area = content ?: return
    area.removeAllViews()
    area.addView(when (i) { 0 -> homeView(); 1 -> ordersView(); 2 -> statsView(); else -> settingsView() }, FrameLayout.LayoutParams(-1, -1))
    refreshNav()
  }

  private fun refreshViews() { when (tab) { 0 -> fillHome(); 1 -> { renderChips(); renderOrders() }; 2 -> fillStats() } }

  private fun load(manual: Boolean) {
    if (manual) swipe?.isRefreshing = true
    io.execute {
      try {
        val l = Checker.run(this, notify = false)
        ui.post { if (l != null) orders = l; swipe?.isRefreshing = false; refreshViews(); refreshNav() }
      } catch (e: Api.Fail) {
        ui.post {
          swipe?.isRefreshing = false
          if (e.code == 401) { s.logout(); shell = false; showLogin() } else if (manual || orders.isEmpty()) toast(e.message ?: "خطا")
        }
      }
    }
  }

  private fun openOrders(f: String, search: Boolean = false) {
    filter = f; query = ""; selectTab(1)
    if (search) searchBox?.let { it.requestFocus(); (getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(it, 0) }
  }

  private fun kindIcon(kind: String) = when (kind) { "ok" -> R.drawable.i_done; "info" -> R.drawable.i_clock; else -> R.drawable.i_x }

  private fun tile(res: Int, name: String, color: Int, f: () -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; background = ripple(pill(p.card, 18, 1, p.line), p.text, 30); setPadding(dp(4), dp(12), dp(4), dp(10))
    addView(circle(42, color, glyph(res, if (color == p.accent) p.onAccent else Color.WHITE)))
    addView(tv(name, 11f, p.text, true).apply { gravity = Gravity.CENTER; maxLines = 1; setPadding(0, dp(7), 0, 0) })
    setOnClickListener { f() }
  }

  private fun tiles(vararg b: View) = LinearLayout(this).apply {
    b.forEach { addView(it, LinearLayout.LayoutParams(0, -1, 1f).apply { marginStart = dp(4); marginEnd = dp(4) }) }
  }

  private fun statusChip(o: Order, size: Float = 11f): TextView {
    val (fg, bg) = p.chip(o.kind)
    return tv(o.label, size, fg, true).apply { background = pill(bg, 12); setPadding(dp(10), dp(3), dp(10), dp(3)) }
  }

  private val photo get() = java.io.File(filesDir, "avatar.jpg")

  private fun avatar() = ImageView(this).apply {
    val b = if (photo.exists()) android.graphics.BitmapFactory.decodeFile(photo.path) else null
    if (b != null) { setImageBitmap(b); scaleType = ImageView.ScaleType.CENTER_CROP } else setImageResource(R.drawable.logo)
    background = ripple(pill(p.navy, 100), Color.WHITE); clipToOutline = true   // radius clamps to half the view's size, so this is a perfect circle at any size
    setOnClickListener {
      AlertDialog.Builder(context).setTitle("عکس پروفایل")
        .setItems(arrayOf("انتخاب از گالری", "دریافت از سایت", "حذف عکس")) { _, i ->
          when (i) {
            0 -> startActivityForResult(android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).setType("image/*"), 71)
            1 -> sitePhoto()
            else -> { photo.delete(); recreate() }
          }
        }.show().also { fontify(it) }
    }
  }

  // shrinks the picture before keeping it, so a large camera photo cannot exhaust memory
  private fun savePhoto(bytes: ByteArray): Boolean {
    val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    o.inSampleSize = maxOf(1, minOf(o.outWidth, o.outHeight) / 256); o.inJustDecodeBounds = false
    val b = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o) ?: return false
    photo.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
    return true
  }

  // the public WordPress profile of the signed-in user
  private fun sitePhoto() {
    Thread {
      val ok = try {
        val name = java.net.URLEncoder.encode(s.user.substringBefore('@'), "UTF-8")
        val a = org.json.JSONArray(java.net.URL("${s.base}/wp-json/wp/v2/users?slug=$name").readText())
        savePhoto(java.net.URL(a.getJSONObject(0).getJSONObject("avatar_urls").getString("96")).readBytes())
      } catch (e: Exception) { false }
      runOnUiThread { if (ok) recreate() else toast("عکس سایت در دسترس نیست؛ از گالری انتخاب کنید") }
    }.start()
  }

  @Deprecated("Deprecated in Java")
  override fun onActivityResult(code: Int, result: Int, data: android.content.Intent?) {
    super.onActivityResult(code, result, data)
    val uri = data?.data ?: return
    if (code != 71 || result != RESULT_OK) return
    val ok = try { contentResolver.openInputStream(uri)?.use { savePhoto(it.readBytes()) } == true } catch (e: Exception) { false }
    if (ok) recreate() else toast("این عکس باز نشد")
  }

  private fun orderCard(o: Order): View = LinearLayout(this).apply {
    val vPad = if (s.compact) dp(10) to dp(8) else dp(14) to dp(12)
    orientation = LinearLayout.VERTICAL; background = ripple(pill(p.card, 18, 1, p.line), p.text, 25); setPadding(dp(16), vPad.first, dp(16), vPad.second); elevation = dp(2).toFloat()
    fun line(a: TextView, b: View) = LinearLayout(context).apply {
      gravity = Gravity.CENTER_VERTICAL
      a.maxLines = 1; a.ellipsize = android.text.TextUtils.TruncateAt.END; a.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
      addView(a, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(12) })
      addView(b)
    }
    addView(line(tv(o.name.ifEmpty { "مشتری" }, 14f, p.text, true), tv(o.amount, 14f, p.text, true)))
    addView(line(tv(o.items.joinToString("، ").ifEmpty { "محصول نامشخص" }, 12f, p.sub), statusChip(o, 10f)),
      LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    if (!s.compact) {
      addView(View(context).apply { setBackgroundColor(p.line) }, LinearLayout.LayoutParams(-1, 1).apply { topMargin = dp(12); bottomMargin = dp(8) })
      addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(tv("#" + o.number.fa() + "  ·  " + timeOf(o.created) + if (s.contacted(o.id)) "  ·  پیگیری شد" else "", 11f, p.sub), LinearLayout.LayoutParams(0, -2, 1f))
        if (o.phone.isNotEmpty()) {
          val size = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginStart = dp(10) }
          addView(iconBtn(R.drawable.i_sms, p.text, p.field) { sendSmsDialog(o) }, size)
          addView(iconBtn(R.drawable.i_phone, p.text, p.field) { Actions.call(context, o.phone) }, LinearLayout.LayoutParams(size))
        }
      }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
    }
    setOnClickListener { showOrder(o) }
    setOnLongClickListener { quickActions(o); true }
  }

  // a long-press on any order gives the handful of things you'd otherwise open the full
  // detail sheet just to do -- faster triage when you're going through a list of orders
  private fun quickActions(o: Order) {
    val actions = mutableListOf<Pair<String, () -> Unit>>()
    if (!o.done) actions.add("تایید سفارش" to { approve(o) })
    if (o.phone.isNotEmpty()) {
      actions.add("تماس" to { Actions.call(this, o.phone) })
      actions.add("پیامک" to { sendSmsDialog(o) })
    }
    actions.add("ارسال رسید" to { resend(o) })
    actions.add("مشاهده کامل" to { showOrder(o) })
    AlertDialog.Builder(this).setTitle("سفارش #" + o.number.fa())
      .setItems(actions.map { it.first }.toTypedArray()) { _, i -> actions[i].second() }
      .setNegativeButton("انصراف", null).show().also { fontify(it) }
  }

  private fun group(rows: List<Order>): View = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    rows.forEach { addView(orderCard(it), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = if (s.compact) dp(8) else dp(12) }) }
  }

  private fun scroller(box: LinearLayout): SwipeRefreshLayout {
    // clipToPadding = false lets the list keep scrolling up INTO this padding instead of being cut
    // off by it -- so rows genuinely travel behind the floating glass bar instead of stopping short.
    box.setPadding(box.paddingLeft, box.paddingTop, box.paddingRight, box.paddingBottom + dp(110))
    val sw = SwipeRefreshLayout(this).apply {
      addView(ScrollView(context).apply { isVerticalScrollBarEnabled = false; clipToPadding = false; addView(box) })
      setOnRefreshListener { load(true) }; setColorSchemeColors(0xFFE8B84B.toInt())
    }
    swipe = sw; return sw
  }

  // ---------- home ----------
  private fun homeView(): View {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }
    homeBox = box; fillHome(); return scroller(box)
  }

  private fun fillHome() {
    val box = homeBox ?: return
    box.removeAllViews()
    val cur = orders.firstOrNull()?.cur.orEmpty()
    val sums = DoubleArray(7)
    var paid = 0; var waiting = 0; var unfinished = 0
    for (o in orders) {
      val d = daysAgo(o.created); if (d < 0 || d > 6) continue
      if (o.kind == "ok") sums[d] += o.total
      if (d == 0) when (o.kind) { "ok" -> paid++; "info" -> waiting++; else -> unfinished++ }
    }
    val header = LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL
      background = pill(p.bg, 0); setPadding(dp(2), dp(4), dp(2), dp(8))
      addView(avatar(), LinearLayout.LayoutParams(dp(46), dp(46)))
      addView(LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0)
        addView(tv("Video Plugins", 17f, p.text, true))
      }, LinearLayout.LayoutParams(0, -2, 1f))
      addView(iconBtn(R.drawable.i_bell, p.text, p.card) { toast("بررسی خودکار سفارش‌ها هر ${s.every.toString().fa()} دقیقه") }, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(8) })
      addView(iconBtn(R.drawable.i_refresh, p.text, p.card) { load(true) }, LinearLayout.LayoutParams(dp(42), dp(42)))
    }
    box.addView(header)
    // sales card
    fun mini(n: Int, t: String, kind: String) = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; background = ripple(pill(0x14FFFFFF, 14), Color.WHITE, 60); setPadding(dp(6), dp(9), dp(6), dp(9))
      addView(tv(n.toString().fa(), 18f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
      addView(tv(t, 10f, Color.WHITE).apply { gravity = Gravity.CENTER })
      setOnClickListener { openOrders(kind) }
    }
    val trend: View? = if (sums[1] > 0) {
      val pct = Math.round((sums[0] - sums[1]) / sums[1] * 100).toInt()
      LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; background = pill(0x14FFFFFF, 12); setPadding(dp(8), dp(3), dp(10), dp(3))
        addView(glyph(if (pct >= 0) R.drawable.i_up else R.drawable.i_down, Color.WHITE), LinearLayout.LayoutParams(dp(16), dp(16)))
        addView(tv("${Math.abs(pct)}٪".fa() + " نسبت به دیروز", 10f, Color.WHITE, true).apply { setPadding(dp(4), 0, 0, 0) })
      }
    } else null
    box.addView(LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; elevation = dp(2).toFloat()
      background = pill(p.navy, 26).apply { orientation = GradientDrawable.Orientation.TL_BR; colors = intArrayOf(0xFF22242F.toInt(), 0xFF121318.toInt()) }
      setPadding(dp(18), dp(16), dp(18), dp(16))
      addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(tv("فروش امروز", 12f, Color.WHITE), LinearLayout.LayoutParams(0, -2, 1f)); if (trend != null) addView(trend)
      })
      addView(tv(moneyText(sums[0], cur), 30f, p.accent, true).apply { setPadding(0, dp(4), 0, dp(14)) })
      addView(LinearLayout(context).apply {
        addView(mini(paid, "موفق", "ok"), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        addView(mini(waiting, "در حال پرداخت", "info"), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        addView(mini(unfinished, "ناتمام", "muted"), LinearLayout.LayoutParams(0, -2, 1f))
      })
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
    box.addView(tiles(
      tile(R.drawable.i_list, "همه", p.navy) { openOrders("all") },
      tile(R.drawable.i_x, "ناتمام", 0xFFE5484D.toInt()) { openOrders("muted") },
      tile(R.drawable.i_clock, "در پرداخت", 0xFF2F6FED.toInt()) { openOrders("info") },
      tile(R.drawable.i_search, "جستجو", p.green) { openOrders("all", true) }), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16); marginStart = -dp(4); marginEnd = -dp(4) })
    // latest orders
    box.addView(LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL
      addView(tv("آخرین سفارش‌ها", 15f, p.text, true), LinearLayout.LayoutParams(0, -2, 1f))
      addView(tv("مشاهده همه", 12f, if (p.dark) p.accent else 0xFF8A6A00.toInt(), true).apply { setOnClickListener { openOrders("all") }; setPadding(dp(8), dp(4), 0, dp(4)) })
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(22); bottomMargin = dp(8) })
    if (orders.isEmpty()) box.addView(tv("هنوز سفارشی ثبت نشده", 13f, p.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(24), 0, dp(24)) })
    else box.addView(group(orders.take(5)))
  }

  // ---------- stats ----------
  private fun statsView(): View {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(24)) }
    statsBox = box; fillStats(); return scroller(box)
  }

  private fun fillStats() {
    val box = statsBox ?: return
    box.removeAllViews()
    val cur = orders.firstOrNull()?.cur.orEmpty()
    box.addView(LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL; setPadding(dp(2), dp(4), dp(2), dp(12))
      addView(tv("آمار", 20f, p.text, true), LinearLayout.LayoutParams(0, -2, 1f))
      addView(iconBtn(R.drawable.i_refresh, p.text, p.card) { load(true) }, LinearLayout.LayoutParams(dp(42), dp(42)))
    })
    if (orders.isEmpty()) { box.addView(tv("هنوز سفارشی ثبت نشده", 13f, p.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(40), 0, dp(40)) }); return }

    // ---- 7-day sales chart + the headline numbers behind it ----
    val sums = DoubleArray(7)
    for (o in orders) { val d = daysAgo(o.created); if (d in 0..6 && o.kind == "ok") sums[d] += o.total }
    val labels = (0..6).map { d -> weekLetter(System.currentTimeMillis() - d * 86_400_000L) }
    val bestDay = sums.indices.maxByOrNull { sums[it] } ?: 0
    val avgDaily = sums.sum() / 7.0
    fun stat(value: String, label: String) = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
      addView(tv(value, 14f, p.text, true).apply { gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
      addView(tv(label, 10f, p.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(3), 0, 0) })
    }
    fun divider() = View(this).apply { setBackgroundColor(p.line) }
    box.addView(LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; background = pill(p.card, 22, 1, p.line); setPadding(dp(16), dp(14), dp(16), dp(14))
      addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(tv("فروش ۷ روز اخیر", 13f, p.text, true), LinearLayout.LayoutParams(0, -2, 1f))
        addView(tv("مجموع: " + moneyText(sums.sum(), cur), 11f, p.sub))
      })
      addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(stat(moneyText(sums[0], cur), "امروز"), LinearLayout.LayoutParams(0, -2, 1f))
        addView(divider(), LinearLayout.LayoutParams(dp(1), dp(28)).apply { marginStart = dp(4); marginEnd = dp(4) })
        addView(stat(moneyText(sums[1], cur), "دیروز"), LinearLayout.LayoutParams(0, -2, 1f))
        addView(divider(), LinearLayout.LayoutParams(dp(1), dp(28)).apply { marginStart = dp(4); marginEnd = dp(4) })
        addView(stat(moneyText(avgDaily, cur), "میانگین روزانه"), LinearLayout.LayoutParams(0, -2, 1f))
        addView(divider(), LinearLayout.LayoutParams(dp(1), dp(28)).apply { marginStart = dp(4); marginEnd = dp(4) })
        addView(stat(dayLabel(System.currentTimeMillis() - bestDay * 86_400_000L), "پرفروش‌ترین روز"), LinearLayout.LayoutParams(0, -2, 1f))
      }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
      addView(WeekChart(context, sums, labels, p.accent, if (p.dark) 0xFF3A3A40.toInt() else 0xFFE8E9EC.toInt(), p.sub), LinearLayout.LayoutParams(-1, dp(130)).apply { topMargin = dp(14) })
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

    // everything below looks at all the orders currently loaded (most recent ${orders.size}),
    // not a strict calendar window -- said plainly so the numbers are never misread as "this month"
    val paidOrders = orders.filter { it.kind == "ok" }
    val byKind = orders.groupingBy { it.kind }.eachCount()
    val kindOrder = listOf("ok" to "موفق", "info" to "در حال پرداخت", "muted" to "ناتمام", "bad" to "ناموفق")

    // ---- status breakdown: a stacked bar + legend ----
    box.addView(LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; background = pill(p.card, 22, 1, p.line); setPadding(dp(16), dp(14), dp(16), dp(14))
      addView(tv("وضعیت ${orders.size.toString().fa()} سفارش اخیر", 13f, p.text, true))
      val bar = LinearLayout(context).apply { background = pill(p.field, 6); clipToOutline = true }
      var any = false
      for ((kind, _) in kindOrder) {
        val n = byKind[kind] ?: 0; if (n == 0) continue; any = true
        val (fg, _) = p.chip(kind)
        bar.addView(View(context).apply { setBackgroundColor(fg) }, LinearLayout.LayoutParams(0, -1, n.toFloat()))
      }
      if (!any) bar.addView(View(context), LinearLayout.LayoutParams(-1, -1))
      addView(bar, LinearLayout.LayoutParams(-1, dp(10)).apply { topMargin = dp(12) })
      addView(LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        for ((kind, label) in kindOrder) {
          val n = byKind[kind] ?: 0; if (n == 0) continue
          val pct = Math.round(n * 100.0 / orders.size)
          val (fg, _) = p.chip(kind)
          addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(7), 0, dp(7))
            addView(View(context).apply { background = pill(fg, 100) }, LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(10) })
            addView(tv(label, 12f, p.text), LinearLayout.LayoutParams(0, -2, 1f))
            addView(tv("${n.toString().fa()} سفارش", 11f, p.sub).apply { setPadding(dp(8), 0, dp(8), 0) })
            addView(tv("$pct٪".fa(), 12f, p.text, true))
          })
        }
      }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

    // ---- average order value & conversion rate ----
    val avgOrder = if (paidOrders.isNotEmpty()) paidOrders.sumOf { it.total } / paidOrders.size else 0.0
    val conversion = if (orders.isNotEmpty()) Math.round(paidOrders.size * 100.0 / orders.size) else 0
    box.addView(LinearLayout(this).apply {
      background = pill(p.card, 22, 1, p.line); setPadding(dp(16), dp(14), dp(16), dp(14))
      addView(stat(moneyText(avgOrder, cur), "میانگین ارزش سفارش موفق"), LinearLayout.LayoutParams(0, -2, 1f))
      addView(divider(), LinearLayout.LayoutParams(dp(1), dp(28)).apply { marginStart = dp(4); marginEnd = dp(4) })
      addView(stat("$conversion٪".fa(), "نرخ تکمیل پرداخت"), LinearLayout.LayoutParams(0, -2, 1f))
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

    // ---- best-selling items across paid orders ----
    val counts = LinkedHashMap<String, Int>()
    for (o in paidOrders) for (raw in o.items) {
      val parts = raw.split(" × ")
      val name = parts[0].trim(); val qty = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 1
      if (name.isEmpty()) continue
      counts[name] = (counts[name] ?: 0) + qty
    }
    val top = counts.entries.sortedByDescending { it.value }.take(5)
    if (top.isNotEmpty()) {
      box.addView(tv("پرفروش‌ترین محصولات", 13f, p.text, true).apply { setPadding(dp(2), 0, dp(2), dp(8)) })
      box.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = pill(p.card, 22, 1, p.line); setPadding(dp(16), dp(4), dp(16), dp(4))
        top.forEachIndexed { i, (name, n) ->
          if (i > 0) addView(View(context).apply { setBackgroundColor(p.line) }, LinearLayout.LayoutParams(-1, dp(1)))
          addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(11), 0, dp(11))
            addView(tv("${(i + 1).toString().fa()}.", 12f, p.sub, true), LinearLayout.LayoutParams(dp(20), -2))
            addView(tv(name, 13f, p.text).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
            addView(tv("${n.toString().fa()} عدد", 12f, p.sub, true))
          })
        }
      })
    }
  }

  // ---------- orders ----------
  private val filters = listOf("all" to "همه", "ok" to "موفق", "info" to "در حال پرداخت", "muted" to "ناتمام", "bad" to "ناموفق")

  private fun ordersView(): View {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(4), dp(16), dp(24)) }
    listBox = box
    val edit = EditText(this).apply {
      hint = "جستجو: نام، شماره سفارش، موبایل یا محصول"; textSize = 13f; setTextColor(p.text); setHintTextColor(p.sub); typeface = font(); setSingleLine()
      background = null; setPadding(dp(8), 0, dp(8), 0); setText(query); inputType = InputType.TYPE_CLASS_TEXT
      addTextChangedListener(object : TextWatcher {
        override fun afterTextChanged(e: Editable?) { query = e?.toString().orEmpty(); renderOrders() }
        override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
        override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
      })
    }
    searchBox = edit
    chipBox = LinearLayout(this).apply { setPadding(dp(12), dp(4), dp(12), dp(10)) }
    val top = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(14), dp(16), dp(10))
        addView(tv("سفارش‌ها", 22f, p.text, true), LinearLayout.LayoutParams(0, -2, 1f))
        addView(iconBtn(R.drawable.i_share, p.text, p.card) { shareCsv() }, LinearLayout.LayoutParams(dp(42), dp(42)))
      })
      addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL; background = pill(p.card, 16, 1, p.line); setPadding(dp(14), 0, dp(10), 0)
        addView(glyph(R.drawable.i_search, p.sub), LinearLayout.LayoutParams(dp(20), dp(20)))
        addView(edit, LinearLayout.LayoutParams(0, dp(46), 1f))
        addView(glyph(R.drawable.i_close, p.sub).apply { setOnClickListener { edit.setText("") } }, LinearLayout.LayoutParams(dp(20), dp(20)))
      }, LinearLayout.LayoutParams(-1, -2).apply { marginStart = dp(16); marginEnd = dp(16) })
      addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; setPadding(0, dp(12), 0, 0); addView(chipBox) })
    }
    renderChips(); renderOrders()
    return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(top); addView(scroller(box), LinearLayout.LayoutParams(-1, 0, 1f)) }
  }

  private fun renderChips() {
    val box = chipBox ?: return
    box.removeAllViews()
    for ((key, name) in filters) {
      val n = if (key == "all") orders.size else orders.count { it.kind == key }
      val on = filter == key
      val chip = tv("$name ${n.toString().fa()}", 12f, if (on) p.onAccent else p.text, on).apply {
        background = pill(if (on) p.accent else p.card, 18, 1, if (on) p.accent else p.line); setPadding(dp(14), dp(7), dp(14), dp(7))
        setOnClickListener { filter = key; renderChips(); renderOrders() }
      }
      box.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
    }
  }

  private fun renderOrders() {
    val box = listBox ?: return
    box.removeAllViews()
    val shown = visibleOrders()
    if (shown.isEmpty()) {
      box.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(70), 0, 0)
        addView(circle(72, p.card, glyph(R.drawable.i_bag, p.sub)))
        addView(tv(if (orders.isEmpty()) "هنوز سفارشی نیست" else "سفارشی پیدا نشد", 14f, p.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) })
      })
      return
    }
    var label = ""; var bucket = mutableListOf<Order>()
    fun flush() { if (bucket.isEmpty()) return
      box.addView(tv(label, 12f, p.sub, true).apply { setPadding(dp(6), dp(14), 0, dp(8)) })
      box.addView(group(bucket)); bucket = mutableListOf() }
    for (o in shown) { val d = dayLabel(o.created); if (d != label) { flush(); label = d }; bucket.add(o) }
    flush()
  }

  // ---------- settings ----------
  private fun settingsView(): View {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(28)) }
    box.addView(tv("تنظیمات", 22f, p.text, true).apply { setPadding(dp(4), dp(6), 0, dp(12)) })
    box.addView(LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL; background = pill(p.card, 24, 1, p.line); setPadding(dp(16), dp(16), dp(16), dp(16)); elevation = dp(1).toFloat()
      addView(avatar(), LinearLayout.LayoutParams(dp(58), dp(58)))
      addView(LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0)
        addView(tv(s.user.ifEmpty { "مدیر سایت" }, 15f, p.text, true)); addView(tv(s.base.removePrefix("https://").removePrefix("http://"), 12f, p.sub).apply { setPadding(0, dp(2), 0, 0) })
      }, LinearLayout.LayoutParams(0, -2, 1f))
      addView(glyph(R.drawable.i_edit, p.sub), LinearLayout.LayoutParams(dp(18), dp(18)))
    })
    box.addView(tv("برای تغییر عکس، روی آن ضربه بزنید", 11f, p.sub).apply { setPadding(dp(8), dp(6), 0, 0) })
    box.addView(section("اعلان‌ها"))
    box.addView(card(listOf(
      setRow(R.drawable.i_bell, "بررسی خودکار سفارش‌ها", "هر ${s.every.toString().fa()} دقیقه؛ اعلان سفارش جدید و تغییر وضعیت") {
        val opts = intArrayOf(2, 5, 10, 15)
        AlertDialog.Builder(this).setTitle("هر چند دقیقه بررسی شود؟").setItems(opts.map { "هر ${it.toString().fa()} دقیقه" + if (it == 5) " (پیشنهادی)" else "" }.toTypedArray()) { _, i ->
          s.every = opts[i]; Alarms.schedule(this); toast("ذخیره شد"); selectTab(3)
        }.show().also { fontify(it) }
      },
      setRow(R.drawable.i_lock, "اجازه اجرا در پس‌زمینه", "برای رسیدن به‌موقع اعلان‌ها با صفحه خاموش") { askBattery() })))
    box.addView(section("پیام خودکار برای سفارش ناتمام"))
    box.addView(card(listOf(
      switchRow(R.drawable.i_send, "ارسال خودکار پیام پیگیری", if (s.auto) "روشن · بعد از ${s.autoDelay.toString().fa()} دقیقه" else "خاموش", s.auto) { on ->
        if (!on) { s.auto = false; toast("ارسال خودکار خاموش شد"); selectTab(3) }
        else if (needSms().isNotEmpty()) { requestPermissions(needSms().toTypedArray(), 4); toast("اجازه پیامک را بدهید") }
        else enableAuto()
      },
      setRow(R.drawable.i_edit, "متن پیام پیگیری", s.followMsg.lines().first()) { editMessage("متن پیام پیگیری", s.followMsg, Store.DEFAULT_SMS) { s.followMsg = it } },
      switchRow(R.drawable.i_sms, "پیام تشکر بعد از خرید", if (s.thanks) "روشن · برای هر سفارش تکمیل‌شده" else "خاموش", s.thanks) { on ->
        if (!on) { s.thanks = false; toast("پیام تشکر خاموش شد"); selectTab(3) }
        else if (needSms().isNotEmpty()) { requestPermissions(needSms().toTypedArray(), 5); toast("اجازه پیامک را بدهید") }
        else enableThanks()
      },
      setRow(R.drawable.i_edit, "متن پیام تشکر", s.thanksMsg.lines().first()) { editMessage("متن پیام تشکر", s.thanksMsg, Store.THANKS_SMS) { s.thanksMsg = it } },
      setRow(R.drawable.i_clock, "زمان انتظار", "${s.autoDelay.toString().fa()} دقیقه بعد از ثبت سفارش") {
        val opts = intArrayOf(5, 10, 15, 20, 30)
        AlertDialog.Builder(this).setTitle("چند دقیقه صبر کند؟").setItems(opts.map { "${it.toString().fa()} دقیقه" + if (it == 10) " (پیشنهادی)" else "" }.toTypedArray()) { _, i -> s.autoDelay = opts[i]; toast("ذخیره شد"); selectTab(3) }.show().also { fontify(it) }
      },
      setRow(R.drawable.i_list, "گزارش پیام‌های خودکار", "${s.autoLog().size.toString().fa()} پیام ارسال شده") {
        val log = s.autoLog()
        AlertDialog.Builder(this).setTitle("پیام‌های خودکار").setMessage(if (log.isEmpty()) "هنوز پیامی ارسال نشده است" else log.joinToString("\n\n")).setPositiveButton("باشه", null).show().also { fontify(it) }
      })))
    box.addView(tv("اگر سفارش تکمیل شود، یا همان مشتری بعدش سفارش دیگری را تکمیل کند، پیام ارسال نمی‌شود. به هر شماره حداکثر هر ۶ ساعت یک پیام می‌رود و فقط سفارش‌های بعد از روشن شدن این گزینه پیام می‌گیرند.", 11f, p.sub).apply { setPadding(dp(6), dp(8), dp(6), 0) })
    box.addView(section("پیام‌ها"))
    box.addView(card(listOf(
      setRow(R.drawable.i_sms, "سیم‌کارت ارسال پیامک", "سیم‌کارت ${(s.sim + 1).toString().fa()}") {
        AlertDialog.Builder(this).setTitle("پیامک از کدام سیم‌کارت؟").setItems(arrayOf("سیم‌کارت ۱", "سیم‌کارت ۲")) { _, i -> s.sim = i; toast("ذخیره شد"); selectTab(3) }.show().also { fontify(it) }
      })))
    box.addView(section("شخصی‌سازی"))
    box.addView(card(listOf(
      setRow(R.drawable.i_moon, "حالت نمایش", listOf("خودکار با ساعت گوشی", "روز", "شب", "مثل تنظیم گوشی")[s.theme]) {
        AlertDialog.Builder(this).setTitle("حالت نمایش").setItems(arrayOf("خودکار با ساعت گوشی", "روز", "شب", "مثل تنظیم گوشی")) { _, i -> s.theme = i; recreate() }.show().also { fontify(it) }
      },
      setRow(R.drawable.i_heart, "رنگ تاکید", "رنگ دکمه‌ها و اعداد مهم") { showAccentPicker() },
      switchRow(R.drawable.i_list, "فهرست فشرده", if (s.compact) "فاصله کمتر بین سفارش‌ها" else "حالت عادی", s.compact) { on -> s.compact = on; selectTab(3) })))
    box.addView(section("عیب‌یابی"))
    box.addView(card(listOf(
      setRow(R.drawable.i_info, "گزارش اتصال به سایت", "برای عیب‌یابی") { showReport() })))
    box.addView(card(listOf(setRow(R.drawable.i_logout, "خروج از حساب", "", true) {
      AlertDialog.Builder(this).setTitle("خروج از حساب").setMessage("برای دیدن سفارش‌ها باید دوباره وارد شوید.")
        .setPositiveButton("خروج") { _, _ -> Site.logout(this); shell = false; orders = emptyList(); showLogin() }.setNegativeButton("انصراف", null).show().also { fontify(it) }
    })), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
    return ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(box) }
  }

  private fun enableThanks() { s.thanks = true; Alarms.schedule(this); toast("پیام تشکر روشن شد"); selectTab(3) }

  private fun enableAuto() { s.auto = true; s.autoSince = System.currentTimeMillis(); Alarms.schedule(this); toast("ارسال خودکار روشن شد"); selectTab(3) }

  private fun switchRow(res: Int, title: String, sub: String, on: Boolean, f: (Boolean) -> Unit): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12))
    addView(circle(38, p.field, glyph(res, p.text)))
    addView(LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0)
      addView(tv(title, 14f, p.text, true)); addView(tv(sub, 11f, p.sub).apply { setPadding(0, dp(2), 0, 0) })
    }, LinearLayout.LayoutParams(0, -2, 1f))
    addView(Switch(context).apply { isChecked = on; setOnCheckedChangeListener { _, v -> f(v) } })
  }

  private fun section(t: String) = tv(t, 12f, p.sub, true).apply { setPadding(dp(6), dp(18), 0, dp(8)) }

  private fun card(rows: List<View>): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL; background = pill(p.card, 20, 1, p.line); elevation = dp(3).toFloat()
    rows.forEachIndexed { i, r ->
      if (i > 0) addView(View(context).apply { setBackgroundColor(p.line) }, LinearLayout.LayoutParams(-1, dp(1)).apply { marginStart = dp(62); marginEnd = dp(14) })
      addView(r)
    }
  }

  private fun setRow(res: Int, title: String, sub: String = "", danger: Boolean = false, f: (() -> Unit)? = null): View = LinearLayout(this).apply {
    gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12))
    val fg = if (danger) p.red else p.text
    addView(circle(38, if (danger) p.chip("bad").second else p.field, glyph(res, fg)))
    addView(LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0)
      addView(tv(title, 14f, fg, true))
      if (sub.isNotEmpty()) addView(tv(sub, 11f, p.sub).apply { setPadding(0, dp(2), 0, 0) })
    }, LinearLayout.LayoutParams(0, -2, 1f))
    if (f != null) {
      addView(glyph(R.drawable.i_chevron, p.sub), LinearLayout.LayoutParams(dp(18), dp(18)))
      background = ripple(pill(Color.TRANSPARENT, 0), p.text, 20); setOnClickListener { f() }
    }
  }

  private fun showAccentPicker() {
    val options = listOf(
      "طلایی" to 0xFFE8B84B.toInt(), "آبی" to 0xFF3B82F6.toInt(), "سبز" to 0xFF22C55E.toInt(),
      "قرمز" to 0xFFEF4444.toInt(), "بنفش" to 0xFF8B5CF6.toInt(), "فیروزه‌ای" to 0xFF14B8A6.toInt()
    )
    val grid = LinearLayout(this).apply { setPadding(dp(8), dp(12), dp(8), dp(4)) }
    val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    options.chunked(3).forEach { row ->
      rows.addView(LinearLayout(this@MainActivity).apply {
        gravity = Gravity.CENTER
        row.forEach { (name, color) ->
          addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(10), dp(6), dp(10), dp(6))
            val ring = if (color == s.accentColor) p.text else Color.TRANSPARENT
            addView(View(context).apply { background = pill(color, 100, 2, ring) }, LinearLayout.LayoutParams(dp(44), dp(44)))
            addView(tv(name, 10f, p.sub).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
            setOnClickListener { s.accentColor = color; recreate() }
          }, LinearLayout.LayoutParams(0, -2, 1f))
        }
      }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
    }
    grid.addView(rows, LinearLayout.LayoutParams(-1, -2))
    AlertDialog.Builder(this).setTitle("رنگ تاکید").setView(grid).setPositiveButton("باشه", null).show().also { fontify(it) }
  }

  private fun showReport() {
    val box = EditText(this).apply { setText(Site.report.ifEmpty { "هنوز گزارشی ثبت نشده" }); textSize = 11f; setTextColor(p.text); typeface = font(); setTextIsSelectable(true); background = pill(p.field, 14, 1, p.line); setPadding(dp(12), dp(10), dp(12), dp(10)) }
    AlertDialog.Builder(this).setTitle("گزارش اتصال").setView(FrameLayout(this).apply { setPadding(dp(16), dp(8), dp(16), 0); addView(ScrollView(context).apply { addView(box) }) })
      .setPositiveButton("کپی") { _, _ -> copy(Site.report) }.setNegativeButton("بستن", null).show().also { fontify(it) }
  }

  // ---------- order sheet ----------
  private fun sheet(content: View): Dialog {
    val d = Dialog(this, android.R.style.Theme_Material_Dialog_NoActionBar)
    val box = FrameLayout(this).apply {
      layoutDirection = View.LAYOUT_DIRECTION_RTL
      background = GradientDrawable().apply { setColor(p.bg); cornerRadii = floatArrayOf(dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), 0f, 0f, 0f, 0f) }
      addView(ScrollView(context).apply { addView(content) })
    }
    d.setContentView(box)
    d.window?.apply {
      setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setGravity(Gravity.BOTTOM)
      setWindowAnimations(android.R.style.Animation_InputMethod)
    }
    d.show()
    d.window?.setLayout(-1, -2)
    return d
  }

  private fun line(k: String, v: String): View = LinearLayout(this).apply {
    setPadding(0, dp(6), 0, dp(6))
    addView(tv(k, 12f, p.sub), LinearLayout.LayoutParams(dp(92), -2))
    addView(tv(v, 13f, p.text).apply { setTextIsSelectable(true) }, LinearLayout.LayoutParams(0, -2, 1f))
  }

  private fun showOrder(first: Order) {
    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(24)) }
    val d = sheet(col)
    fun build(o: Order) {
      col.removeAllViews()
      col.addView(LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(tv("سفارش #" + o.number.fa(), 17f, p.text, true), LinearLayout.LayoutParams(0, -2, 1f)); addView(statusChip(o))
      })
      col.addView(View(this).apply { setBackgroundColor(p.line) }, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(12); bottomMargin = dp(6) })
      col.addView(line("مشتری", o.name.ifEmpty { "—" }))
      col.addView(line("ایمیل", o.email.ifEmpty { "—" }))
      val same = orders.count { it.email.isNotEmpty() && it.email == o.email }
      if (same > 1) col.addView(line("سابقه", "${same.toString().fa()} سفارش از این مشتری"))
      col.addView(line("موبایل", if (o.phone.isEmpty()) "ثبت نشده" else o.phone.fa()))
      col.addView(line("مبلغ", o.amount))
      col.addView(line("زمان", o.date.fa()))
      if (o.gateway.isNotEmpty()) col.addView(line("درگاه", o.gateway))
      if (o.transaction.isNotEmpty()) col.addView(line("شناسه پرداخت", o.transaction.fa()))
      o.items.forEach { col.addView(line("محصول", it)) }
      if (o.notes.isNotEmpty()) {
        col.addView(tv("یادداشت‌ها", 12f, p.sub).apply { setPadding(0, dp(10), 0, dp(2)) })
        o.notes.forEach { col.addView(tv("• $it", 12f, p.text).apply { setPadding(0, dp(2), 0, dp(2)) }) }
      }
      if (!o.done) col.addView(btn("تایید سفارش و ارسال لینک دانلود", p.accent, p.onAccent) { approve(o, d) }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(16) })
      val gap = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10); marginStart = -dp(4); marginEnd = -dp(4) }
      if (o.phone.isNotEmpty()) col.addView(tiles(
        tile(R.drawable.i_phone, "تماس", p.green) { Actions.call(this, o.phone) },
        tile(R.drawable.i_sms, "پیامک", p.accent) { sendSmsDialog(o) },
        tile(R.drawable.i_send, "واتساپ", 0xFF25A55F.toInt()) { whatsapp(o) },
        tile(R.drawable.i_copy, "کپی شماره", p.navy) { copy(o.phone) }), gap)
      col.addView(tiles(
        tile(R.drawable.i_mail, "ایمیل", 0xFF2F6FED.toInt()) { if (o.email.isNotEmpty()) mailTo(o) else toast("ایمیل ثبت نشده") },
        tile(R.drawable.i_refresh, "ارسال رسید", 0xFF7C5CDB.toInt()) { resend(o) },
        tile(R.drawable.i_globe, "در سایت", p.navy) { Actions.web(this, o.adminUrl) }), LinearLayout.LayoutParams(gap))
    }
    build(first)
    io.execute { try { val full = Site.detail(this, first); ui.post { if (d.isShowing) { build(full); refreshViews() } } } catch (e: Exception) { } }
  }

  private fun copy(t: String) {
    (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("VP", t)); toast("کپی شد")
  }

  private fun approve(o: Order, d: Dialog? = null) {
    AlertDialog.Builder(this).setTitle("تایید سفارش #" + o.number.fa()).setMessage("سفارش کامل می‌شود و لینک دانلود برای مشتری ایمیل می‌شود.")
      .setPositiveButton("تایید") { _, _ ->
        toast("در حال تایید…")
        io.execute {
          try { Site.approve(this, o); ui.post { toast("سفارش تایید شد"); d?.dismiss(); load(true) } }
          catch (e: Api.Fail) { ui.post { toast(e.message ?: "خطا") } }
        }
      }.setNegativeButton("انصراف", null).show().also { fontify(it) }
  }

  private fun resend(o: Order) {
    io.execute {
      try { Site.resend(this, o); ui.post { toast("رسید دوباره ارسال شد") } }
      catch (e: Api.Fail) { ui.post { toast(e.message ?: "خطا") } }
    }
  }

  private fun fontify(d: AlertDialog) {
    d.window?.setBackgroundDrawable(android.graphics.drawable.InsetDrawable(pill(p.card, 24), dp(16)))
    fun walk(v: View) { if (v is TextView) { v.typeface = font(); v.setTextColor(p.text) }; if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i)) }
    walk(d.window!!.decorView)
    d.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(0xFFB48A00.toInt())
  }

  // ---------- SMS ----------
  private fun inputBox(init: String, lines: Int = 1) = EditText(this).apply {
    setText(init); textSize = 14f; setTextColor(p.text); setHintTextColor(p.sub); typeface = font(); minLines = lines
    gravity = Gravity.TOP or Gravity.START; background = pill(p.field, 14, 1, p.line); setPadding(dp(14), dp(12), dp(14), dp(12))
  }

  // pick a ready-made message (filled with this order's details), edit it, then send by SMS or WhatsApp
  private fun sendSmsDialog(o: Order) {
    val tpls = Templates.load(this)
    var pick = 0
    val edit = inputBox(Templates.forOrder(this, o), 5)
    val chips = LinearLayout(this)
    fun paint() { for (i in 0 until chips.childCount) { val c = chips.getChildAt(i) as TextView; val on = i == pick; c.setTextColor(if (on) p.onAccent else p.text); c.background = pill(if (on) p.accent else p.field, 16) } }
    tpls.forEachIndexed { i, t ->
      chips.addView(tv(t.title, 12f, p.text).apply { setPadding(dp(12), dp(6), dp(12), dp(6)); setOnClickListener { pick = i; edit.setText(Templates.fill(t.text, o)); paint() } }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(6) })
    }
    val body = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0)
      addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(chips) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
      addView(edit)
      addView(tv("ارسال از سیم‌کارت ${(s.sim + 1).toString().fa()} · تغییر در تنظیمات", 11f, p.sub).apply { setPadding(0, dp(8), 0, 0) })
    }
    AlertDialog.Builder(this).setTitle("پیام برای " + o.name.ifEmpty { o.phone.fa() }).setView(body)
      .setPositiveButton("ارسال پیامک") { _, _ -> sendSms(o, edit.text.toString()) }
      .setNeutralButton("واتساپ") { _, _ -> Actions.whatsapp(this, o.phone, edit.text.toString()); s.markContacted(o.id); refreshViews() }
      .setNegativeButton("انصراف", null).show().also { fontify(it); paint() }
  }

  private fun whatsapp(o: Order) {
    Actions.whatsapp(this, o.phone, Templates.forOrder(this, o)); s.markContacted(o.id); refreshViews()
  }

  private fun mailTo(o: Order) {
    val tpl = Templates.load(this)
    Actions.email(this, o.email, "Video-Plugins.ir · سفارش ${o.number}", Templates.forOrder(this, o))
  }

  private fun needSms() = listOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE).filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

  private fun sendSms(o: Order, text: String) {
    val need = needSms()
    if (need.isNotEmpty()) { pendingSms = Triple(o.phone, text, o.id); requestPermissions(need.toTypedArray(), 2); return }
    try { Actions.sendSms(this, o.phone, text, s.sim); s.markContacted(o.id); toast("پیام ارسال شد"); refreshViews() }
    catch (e: Exception) { toast("ارسال مستقیم ممکن نشد؛ برنامه پیام باز می‌شود"); Actions.smsApp(this, o.phone, text) }
  }

  override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
    super.onRequestPermissionsResult(code, perms, res)
    if (code == 5) {
      if (checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) enableThanks() else { toast("بدون اجازه پیامک، ارسال خودکار ممکن نیست"); selectTab(3) }
      return
    }
    if (code == 4) {
      if (checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) enableAuto() else { toast("بدون اجازه پیامک، ارسال خودکار ممکن نیست"); selectTab(3) }
      return
    }
    if (code != 2) return
    val job = pendingSms ?: return; pendingSms = null
    val o = orders.firstOrNull { it.id == job.third }
    if (checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED && o != null) sendSms(o, job.second)
    else Actions.smsApp(this, job.first, job.second)
  }

  private fun visibleOrders(): List<Order> {
    val q = en(query.trim())
    return orders.filter { o ->
      (filter == "all" || o.kind == filter) &&
        (q.isEmpty() || en(o.name + " " + o.number + " " + o.phone + " " + o.email + " " + o.items.joinToString(" ")).contains(q))
    }
  }

  // the list on screen as a CSV text, shared to any app (Telegram, email, notes)
  private fun shareCsv() {
    val rows = visibleOrders()
    if (rows.isEmpty()) { toast("سفارشی برای خروجی نیست"); return }
    fun q(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
    val csv = StringBuilder("order,status,name,email,phone,amount,date,products\n")
    rows.forEach { csv.append(listOf(it.number, it.label, it.name, it.email, it.phone, it.amount, dayLabel(it.created) + " " + timeOf(it.created), it.items.joinToString(" | ")).joinToString(",") { v -> q(v) }).append("\n") }
    startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
      .putExtra(android.content.Intent.EXTRA_SUBJECT, "VP Order").putExtra(android.content.Intent.EXTRA_TEXT, csv.toString()), "اشتراک‌گذاری سفارش‌ها"))
  }

  // ---------- message templates ----------
  private fun showTemplates() {
    val list = Templates.load(this).toMutableList()
    AlertDialog.Builder(this).setTitle("قالب‌های پیام").setItems((list.map { it.title } + "+ قالب جدید").toTypedArray()) { _, i -> editTemplate(list, if (i == list.size) -1 else i) }
      .setNegativeButton("بستن", null).show().also { fontify(it) }
  }

  private fun editTemplate(list: MutableList<Templates.Tpl>, idx: Int) {
    val title = inputBox(if (idx >= 0) list[idx].title else "").apply { hint = "عنوان قالب" }
    val text = inputBox(if (idx >= 0) list[idx].text else "", 6).apply { hint = "متن پیام" }
    val body = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0)
      addView(title, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }); addView(text)
      addView(tv("متغیرها: {name} نام مشتری · {order} شماره سفارش · {product} محصول · {amount} مبلغ", 11f, p.sub).apply { setPadding(0, dp(8), 0, 0) })
    }
    val b = AlertDialog.Builder(this).setTitle(if (idx >= 0) "ویرایش قالب" else "قالب جدید").setView(body)
      .setPositiveButton("ذخیره") { _, _ ->
        val t = Templates.Tpl(title.text.toString().ifBlank { "قالب" }, text.text.toString())
        if (idx >= 0) list[idx] = t else list.add(t); Templates.save(this, list); selectTab(3)
      }.setNegativeButton("انصراف", null)
    if (idx >= 0 && list.size > 1) b.setNeutralButton("حذف") { _, _ -> list.removeAt(idx); Templates.save(this, list); selectTab(3) }
    b.show().also { fontify(it) }
  }

  // edits the text behind the "thank you" or "follow-up" switch; {name} {order} {product} {amount} are filled per order when sent
  private fun editMessage(title: String, current: String, default: String, save: (String) -> Unit) {
    val text = inputBox(current, 6)
    val body = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0)
      addView(text)
      addView(tv("متغیرها: {name} نام مشتری · {order} شماره سفارش · {product} محصول · {amount} مبلغ", 11f, p.sub).apply { setPadding(0, dp(8), 0, 0) })
    }
    AlertDialog.Builder(this).setTitle(title).setView(body)
      .setPositiveButton("ذخیره") { _, _ -> save(text.text.toString().ifBlank { default }); toast("ذخیره شد"); selectTab(3) }
      .setNeutralButton("پیش‌فرض") { _, _ -> save(default); toast("به حالت پیش‌فرض برگشت"); selectTab(3) }
      .setNegativeButton("انصراف", null).show().also { fontify(it) }
  }

  private fun askBattery() {
    try {
      if (!(getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isIgnoringBatteryOptimizations(packageName))
        startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:$packageName")))
      else toast("اجازه قبلا داده شده")
    } catch (e: Exception) { toast("از تنظیمات گوشی، VP Order را از محدودیت باتری معاف کنید") }
  }
}
