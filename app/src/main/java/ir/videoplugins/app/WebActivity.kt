package ir.videoplugins.app
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.webkit.*
import android.widget.Toast

// only the bank page: opens inside the app and closes itself when the payment ends
class WebActivity : Activity() {
  private lateinit var web: WebView
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    web = WebView(this); setContentView(web)
    web.settings.javaScriptEnabled = true; web.settings.domStorageEnabled = true
    CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
    val success = intent.getStringExtra("success").orEmpty(); val failed = intent.getStringExtra("failed").orEmpty()
    web.webViewClient = object : WebViewClient() {
      override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
        val u = r.url
        if (u.scheme == "http" || u.scheme == "https") return false
        try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (e: Exception) { }
        return true
      }
      override fun onPageFinished(v: WebView, url: String) {
        val ok = success.isNotEmpty() && url.startsWith(success)
        if (ok || (failed.isNotEmpty() && url.startsWith(failed))) {
          setResult(if (ok) RESULT_OK else RESULT_CANCELED)
          Toast.makeText(this@WebActivity, if (ok) "بازگشت از پرداخت" else "پرداخت ناموفق بود", Toast.LENGTH_LONG).show()
          finish()
        }
      }
    }
    web.loadUrl(intent.getStringExtra("url") ?: SITE)
  }
}
