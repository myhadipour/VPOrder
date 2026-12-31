package ir.videoplugins.app
import android.app.AlertDialog
import android.content.Intent
import android.text.InputType
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

fun MainActivity.cart() = JSONArray(getSharedPreferences("shop", 0).getString("cart", "[]"))
fun MainActivity.saveCart(a: JSONArray) = getSharedPreferences("shop", 0).edit().putString("cart", a.toString()).apply()
fun money(v: Double) = if (v <= 0) "رایگان" else String.format("%,.0f تومان", v)
private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

fun MainActivity.addToCart(download: Int, price: Int, title: String, option: String, amount: Double) {
  val rest = cart().objects().filter { it.getInt("download") != download || it.getInt("price") != price }
  saveCart(JSONArray(rest + JSONObject().put("download", download).put("price", price).put("title", title).put("option", option).put("amount", amount)))
  AlertDialog.Builder(this).setMessage("به سبد خرید اضافه شد").setPositiveButton("دیدن سبد") { _, _ -> cartScreen() }.setNegativeButton("ادامه", null).show()
}

fun MainActivity.accountScreen() {
  ++request; inList = false; select(4); body.removeAllViews(); scroll.scrollTo(0, 0)
  val signed = account.getString("token", null) != null
  header(if (signed) account.getString("name", "")!! else "حساب کاربری")
  val count = cart().length()
  menu("سبد خرید" + if (count > 0) " ($count)" else "", true) { cartScreen() }
  menu("خریدها و دانلودهای من", false) { purchases() }
  menu("علاقه مندی ها", false) { favourites() }
  if (signed) menu("خروج از حساب", false) { account.edit().clear().apply(); accountScreen() }
  else menu("ورود یا ثبت نام", false) { login() }
}

fun MainActivity.cartScreen() {
  ++request; inList = true; body.removeAllViews(); scroll.scrollTo(0, 0)
  header("سبد خرید")
  val items = cart().objects()
  if (items.isEmpty()) { body.addView(text("سبد خرید خالی است", 13f, ink).apply { gravity = Gravity.CENTER; setPadding(0, dp(40), 0, 0) }); return }
  items.forEachIndexed { i, x ->
    body.addView(LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL; background = round(if (ink == -1) 0 else 0x22888888, 18); setPadding(dp(16), dp(12), dp(16), dp(12))
      addView(text(x.getString("title") + "\n" + x.getString("option") + "  " + money(x.getDouble("amount")), 12f, ink), LinearLayout.LayoutParams(0, -2, 1f))
      addView(text("حذف", 12f, 0xFFFF453A.toInt()).apply { setPadding(dp(12), dp(8), dp(4), dp(8)); setOnClickListener { saveCart(JSONArray(items.filterIndexed { n, _ -> n != i })); cartScreen() } })
    }, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(5), dp(14), dp(5)) })
  }
  menu("پرداخت  ·  " + money(items.sumOf { it.getDouble("amount") }), true) { checkout() }
}

fun MainActivity.checkout() {
  val signed = account.getString("token", null) != null
  val buyer = getSharedPreferences("buyer", 0)
  val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
  fun input(hintText: String, key: String, type: Int) = EditText(this).apply { hint = hintText; inputType = type; setText(buyer.getString(key, "")); box.addView(this) }
  val email = if (signed) null else input("ایمیل", "email", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
  val phone = if (signed) null else input("شماره موبایل", "phone", InputType.TYPE_CLASS_PHONE)
  AlertDialog.Builder(this).setTitle("تأیید و پرداخت").setMessage("اگر VPN روشن است، آن را خاموش کنید.").setView(box)
    .setNegativeButton("انصراف", null).setPositiveButton("رفتن به درگاه") { _, _ ->
      val data = JSONObject().put("items", cart())
      if (!signed) {
        val mail = email!!.text.toString().trim(); val mobile = phone!!.text.toString().trim()
        buyer.edit().putString("email", mail).putString("phone", mobile).apply()
        val claim = java.util.UUID.randomUUID().toString() + java.util.UUID.randomUUID().toString()
        getSharedPreferences("claims", 0).edit().putStringSet("list", (claims.toList().takeLast(19) + claim).toSet()).apply()
        data.put("email", mail).put("phone", mobile).put("claim", claim)
      }
      call("pay", data) {
        val o = JSONObject(it)
        startActivityForResult(Intent(this, WebActivity::class.java).putExtra("url", o.getString("url")).putExtra("success", o.getString("success")).putExtra("failed", o.getString("failed")), 7)
      }
    }.show()
}

fun MainActivity.like(o: JSONObject) {
  val fav = getSharedPreferences("fav", 0); val key = o.getInt("id").toString()
  val item = JSONObject().put("id", o.getInt("id")).put("title", o.getString("title"))
  menu(if (fav.contains(key)) "حذف از علاقه مندی ها" else "افزودن به علاقه مندی ها", false) {
    val had = fav.contains(key)
    if (had) fav.edit().remove(key).apply() else fav.edit().putString(key, item.toString()).apply()
    Toast.makeText(this, if (had) "حذف شد" else "اضافه شد", Toast.LENGTH_SHORT).show()
  }
}

fun MainActivity.favourites() {
  ++request; inList = true; body.removeAllViews(); scroll.scrollTo(0, 0)
  header("علاقه مندی ها")
  val all = getSharedPreferences("fav", 0).all.values.map { JSONObject(it as String) }
  if (all.isEmpty()) body.addView(text("هنوز چیزی اضافه نکرده ای", 13f, ink).apply { gravity = Gravity.CENTER })
  all.forEach { menu(it.getString("title"), false) { product(it.getInt("id")) } }
}
