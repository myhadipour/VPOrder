package ir.videoplugins.app
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.text.Html
import android.text.InputType
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

val MainActivity.account get() = getSharedPreferences("account", 0)
private fun MainActivity.toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

// runs a request in the background; an expired login leads back to the sign-in page
fun MainActivity.call(path: String, post: JSONObject? = null, done: (String) -> Unit) {
  val mine = request
  io.execute {
    try {
      val out = Net.api(path, account.getString("token", null), post)
      runOnUiThread { if (mine == request) done(out) }
    } catch (e: ApiError) {
      runOnUiThread { toast(e.message ?: "خطا"); if (e.code == 401) { account.edit().clear().apply(); login() } }
    } catch (e: Exception) { runOnUiThread { toast("اتصال برقرار نشد") } }
  }
}

private fun MainActivity.blank(title: String) { ++request; inList = true; body.removeAllViews(); scroll.scrollTo(0, 0); if (title.isNotEmpty()) header(title) }

private fun MainActivity.field(hintText: String, type: Int) = EditText(this).apply {
  hint = hintText; inputType = type; textSize = 14f; background = round(-1, 16); setPadding(dp(18), dp(15), dp(18), dp(15))
  body.addView(this, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(16), dp(5), dp(16), dp(5)) })
}
private const val SECRET = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

fun MainActivity.login(register: Boolean = false) {
  blank(if (register) "ساخت حساب" else "ورود به حساب")
  val user = field(if (register) "ایمیل" else "ایمیل، موبایل یا نام کاربری", InputType.TYPE_CLASS_TEXT)
  val phone = if (register) field("شماره موبایل", InputType.TYPE_CLASS_PHONE) else null
  val pass = field("رمز عبور", SECRET)
  fun data() = JSONObject().put("user", user.text.toString()).put("pass", pass.text.toString()).put("phone", phone?.text?.toString() ?: "")
  menu(if (register) "ثبت‌نام" else "ورود", true) {
    call(if (register) "register" else "login", data()) {
      val o = JSONObject(it); account.edit().putString("token", o.getString("token")).putString("name", o.getString("name")).apply(); account()
    }
  }
  if (!register) {
    menu("حساب ندارم؛ ثبت‌نام", false) { login(true) }
    menu("فراموشی رمز (ایمیل، موبایل یا نام کاربری را بالا بنویس)", false) { call("forgot", data()) { toast(JSONObject(it).getString("message")) } }
  }
}

fun MainActivity.purchases() {
  if (account.getString("token", null) == null) return login()
  blank("خریدها و دانلودها")
  call("purchases") { json ->
    val a = JSONArray(json)
    if (a.length() == 0) body.addView(text("هنوز خریدی ثبت نشده", 13f).apply { gravity = Gravity.CENTER; setPadding(0, dp(40), 0, 0) })
    for (i in 0 until a.length()) {
      val o = a.getJSONObject(i); val files = o.getJSONArray("files")
      body.addView(text(o.getString("title") + "\n" + o.getString("date"), 13.5f, ink).apply { setPadding(dp(20), dp(14), dp(20), dp(2)) })
      for (f in 0 until files.length()) { val file = files.getJSONObject(f); menu("⬇  " + file.getString("name"), false) { download(file.getString("url"), file.getString("name")) } }
    }
  }
}

private fun MainActivity.download(url: String, name: String) {
  try {
    val last = Uri.parse(url).lastPathSegment.orEmpty()
    val file = (if (name.contains('.')) name else "$name." + last.substringAfterLast('.', "zip")).replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val r = DownloadManager.Request(Uri.parse(url)).setTitle(name).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
    if (android.os.Build.VERSION.SDK_INT >= 29) r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, file) else r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, file)
    getSystemService(DownloadManager::class.java).enqueue(r); toast("دانلود شروع شد؛ پوشه Download")
  } catch (e: Exception) { toast("دانلود شروع نشد") }
}

private fun MainActivity.open(url: String) = try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) { toast("باز نشد") }

// the whole post, drawn with the app's own views
fun MainActivity.product(id: Int) {
  blank("")
  call("post&id=$id") { json ->
    val o = JSONObject(json); val w = width - dp(28)
    body.removeAllViews()
    body.addView(cover(o, w), LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(14), dp(14), dp(14), 0) })
    body.addView(text(o.getString("title"), 17f, ink).apply { paint.isFakeBoldText = true; setPadding(dp(18), dp(14), dp(18), dp(4)) })
    val date = o.optString("updated").ifEmpty { o.getString("date") }
    body.addView(text("آخرین بروزرسانی: $date", 11f, 0xFF8A8D96.toInt()).apply { setPadding(dp(18), 0, dp(18), dp(6)) })
    val options = o.getJSONArray("options")
    if (o.optBoolean("owned")) menu("خریده‌ای؛ رفتن به دانلود", true) { purchases() }
    else for (i in 0 until options.length()) {
      val x = options.getJSONObject(i); val amount = x.getDouble("price")
      val label = x.getString("name").ifEmpty { "خرید" } + "  ·  " + if (amount <= 0) "رایگان" else String.format("%,.0f تومان", amount)
      menu(label, true) { buy(o.getInt("download"), x.getInt("id"), o.getInt("id"), label) }
    }
    like(o)
    if (o.optString("demo").isNotEmpty()) menu("▶  دیدن ویدیوی معرفی", false) { open(o.getString("demo")) }
    content(o.getString("html"), w)
    val g = o.getJSONArray("gallery")
    if (g.length() > 0) header("تصاویر")
    for (i in 0 until g.length()) picture(g.getString(i), w)
  }
}

private fun MainActivity.picture(url: String, w: Int) = ImageView(this).apply {
  adjustViewBounds = true; background = round(0xFFE6E8EC.toInt(), 14); clipToOutline = true; minimumHeight = dp(60)
  body.addView(this, LinearLayout.LayoutParams(w, -2).apply { setMargins(dp(14), dp(6), dp(14), dp(6)) })
  image(this, url)
}

// text, pictures and videos of the post in their original order
private fun MainActivity.content(html: String, w: Int) {
  val clean = html.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), "")
  val media = Regex("(?is)<(img|iframe|video|source)\\b[^>]*?\\ssrc=[\"']([^\"']+)[\"'][^>]*>")
  var from = 0
  fun words(part: String) {
    val t = Html.fromHtml(part, Html.FROM_HTML_MODE_COMPACT).toString().replace("\uFFFC", "").trim()
    if (t.isEmpty()) return
    body.addView(TextView(this).apply {
      setText(Html.fromHtml(part, Html.FROM_HTML_MODE_COMPACT)); textSize = 14f; setTextColor(0xFF33353D.toInt()); typeface = text("", 1f).typeface
      setLineSpacing(0f, 1.4f); movementMethod = android.text.method.LinkMovementMethod.getInstance()
    }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(18), dp(8), dp(18), dp(8)) })
  }
  media.findAll(clean).forEach { m ->
    words(clean.substring(from, m.range.first)); from = m.range.last + 1
    val src = m.groupValues[2].let { if (it.startsWith("//")) "https:$it" else it }
    if (m.groupValues[1].lowercase() == "img") picture(src, w) else menu("▶  پخش ویدیو", false) { open(src) }
  }
  words(clean.substring(from))
}

private fun MainActivity.buy(download: Int, price: Int, post: Int, label: String) {
  if (account.getString("token", null) == null) { toast("اول وارد حساب شو"); return login() }
  AlertDialog.Builder(this).setTitle("تأیید خرید").setMessage(label).setNegativeButton("انصراف", null).setPositiveButton("پرداخت") { _, _ ->
    Track.send(this, "buy", post.toLong())
    call("pay", JSONObject().put("download", download).put("price", price)) {
      val o = JSONObject(it)
      startActivityForResult(Intent(this, WebActivity::class.java).putExtra("url", o.getString("url")).putExtra("success", o.getString("success")).putExtra("failed", o.getString("failed")), 7)
    }
  }.show()
}
