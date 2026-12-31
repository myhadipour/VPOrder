package ir.videoplugins.app
import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.View
import android.webkit.*
import android.widget.*

// the site itself, inside the app
class WebActivity : Activity() {
  private lateinit var web: WebView
  private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val start = intent.getStringExtra("url") ?: SITE
    val event = intent.getLongExtra("event", 0)
    if (b == null && event > 0) Track.send(this, "opened", event)
    window.statusBarColor = 0xFF0E0F13.toInt()
    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF0E0F13.toInt()); fitsSystemWindows = true; layoutDirection = View.LAYOUT_DIRECTION_RTL }
    val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { progressTintList = android.content.res.ColorStateList.valueOf(0xFFFFCC00.toInt()) }
    web = WebView(this)
    fun button(res: Int, run: () -> Unit) = ImageView(this).apply { setImageResource(res); setColorFilter(Color.WHITE); setPadding(dp(14), dp(11), dp(14), dp(11)); layoutParams = LinearLayout.LayoutParams(dp(52), dp(46)); setOnClickListener { run() } }
    root.addView(LinearLayout(this).apply {
      gravity = Gravity.CENTER_VERTICAL
      addView(button(R.drawable.ic_back) { finish() })
      addView(TextView(context).apply { text = "Video Plugins"; textSize = 15f; setTextColor(0xFFFFCC00.toInt()); gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
      addView(button(R.drawable.ic_ver) { web.reload() })
      addView(button(R.drawable.ic_share) { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, web.url ?: start), "اشتراک گذاری")) })
    })
    root.addView(progress, LinearLayout.LayoutParams(-1, dp(3)))
    root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
    setContentView(root)
    web.settings.javaScriptEnabled = true; web.settings.domStorageEnabled = true
    CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
    web.webChromeClient = object : WebChromeClient() {
      override fun onProgressChanged(v: WebView, p: Int) { progress.progress = p; progress.visibility = if (p < 100) View.VISIBLE else View.INVISIBLE }
    }
    web.webViewClient = object : WebViewClient() {
      override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
        val u = r.url
        if (u.scheme == "http" || u.scheme == "https") return false
        try {
          startActivity(if (u.scheme == "intent") Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME).apply { addCategory(Intent.CATEGORY_BROWSABLE); component = null; selector = null } else Intent(Intent.ACTION_VIEW, u))
        } catch (e: Exception) { }
        return true
      }
      override fun onPageFinished(v: WebView, url: String) {
        CookieManager.getInstance().flush()
        val success = intent.getStringExtra("success").orEmpty(); val failed = intent.getStringExtra("failed").orEmpty()
        val ok = success.isNotEmpty() && url.startsWith(success)
        if (ok || (failed.isNotEmpty() && url.startsWith(failed))) {
          setResult(if (ok) RESULT_OK else RESULT_CANCELED)
          Toast.makeText(this@WebActivity, if (ok) "بازگشت از پرداخت" else "پرداخت ناموفق بود", Toast.LENGTH_LONG).show()
          finish()
        }
      }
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
    web.loadUrl(start)
  }

  override fun onBackPressed() { if (web.canGoBack()) web.goBack() else super.onBackPressed() }
}
