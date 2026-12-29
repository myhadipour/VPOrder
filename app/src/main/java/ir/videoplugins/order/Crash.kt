package ir.videoplugins.order
import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

// writes every crash to a file, so the next start can show what happened
class VpApp : Application() {
  override fun onCreate() {
    super.onCreate()
    val next = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e ->
      try { Crash.file(this).writeText("v1.4 · Android ${Build.VERSION.SDK_INT} · ${Build.MODEL}\n" + e.stackTraceToString().take(8000)) } catch (x: Exception) { }
      next?.uncaughtException(t, e)
    }
  }
}

object Crash { fun file(c: Context) = File(c.filesDir, "crash.txt") }

// the launcher: plain widgets only, so it opens even when the app itself cannot
class StartActivity : Activity() {
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val f = Crash.file(this)
    if (!f.exists()) { open(); return }
    val report = f.readText()
    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 120, 40, 40) }
    fun button(t: String, run: () -> Unit) = col.addView(Button(this).apply { text = t; setOnClickListener { run() } })
    button("کپی گزارش خطا") {
      (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("crash", report))
      Toast.makeText(this, "کپی شد", Toast.LENGTH_SHORT).show()
    }
    button("ادامه و باز کردن برنامه") { f.delete(); open() }
    col.addView(TextView(this).apply { text = report; textSize = 11f; setTextIsSelectable(true); textDirection = android.view.View.TEXT_DIRECTION_LTR })
    setContentView(ScrollView(this).apply { addView(col) })
  }

  private fun open() { startActivity(Intent(this, MainActivity::class.java)); finish() }
}
