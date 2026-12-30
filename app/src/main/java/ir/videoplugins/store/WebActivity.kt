package ir.videoplugins.store
import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.*
import android.widget.Toast

// product pages, login, cart, ZarinPal and downloads all run on the site itself
class WebActivity : Activity() {
  private lateinit var web: WebView
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    web = WebView(this); setContentView(web)
    web.settings.javaScriptEnabled = true; web.settings.domStorageEnabled = true
    CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
    web.webViewClient = object : WebViewClient() {
      override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
        val u = r.url
        if (u.scheme == "http" || u.scheme == "https") return false
        try {   // bank apps, tel:, telegram
          startActivity(if (u.scheme == "intent") Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME).apply { addCategory(Intent.CATEGORY_BROWSABLE); component = null; selector = null } else Intent(Intent.ACTION_VIEW, u))
        } catch (e: Exception) { }
        return true
      }
      override fun onPageFinished(v: WebView, url: String) { CookieManager.getInstance().flush() }
    }
    web.setDownloadListener { url, agent, disposition, mime, _ ->
      try {
        val name = URLUtil.guessFileName(url, disposition, mime)
        val req = DownloadManager.Request(Uri.parse(url)).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        CookieManager.getInstance().getCookie(url)?.let { req.addRequestHeader("Cookie", it) }
        req.addRequestHeader("User-Agent", agent)
        if (android.os.Build.VERSION.SDK_INT >= 29) req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        else req.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name)
        getSystemService(DownloadManager::class.java).enqueue(req)
        Toast.makeText(this, "دانلود شروع شد", Toast.LENGTH_SHORT).show()
      } catch (e: Exception) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    val event = intent.getLongExtra("event", 0)
    if (b == null && event > 0) Track.send(this, "opened", event)
    web.loadUrl(intent.getStringExtra("url") ?: SITE)
  }
  override fun onBackPressed() { if (web.canGoBack()) web.goBack() else super.onBackPressed() }
}
