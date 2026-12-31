package ir.videoplugins.app
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

fun View.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

// a light press-down on every touchable card
fun View.pressable() = setOnTouchListener { v, e ->
  when (e.action) {
    MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
  }
  false
}

fun View.rise(delay: Long = 0) { alpha = 0f; translationY = dp(18).toFloat(); animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(320).start() }

fun pulse(v: View) = ObjectAnimator.ofFloat(v, "alpha", 1f, 0.4f).apply { duration = 700; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE; start() }

fun splash(a: Activity) {
  val root = a.window.decorView as ViewGroup
  val cover = FrameLayout(a).apply {
    background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF2A2C38.toInt(), 0xFF0D0E12.toInt())); isClickable = true
  }
  val glow = View(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; gradientType = GradientDrawable.RADIAL_GRADIENT; gradientRadius = cover.dp(130).toFloat(); colors = intArrayOf(0x66FFCC00, 0x00FFCC00) } }
  val logo = ImageView(a).apply { setImageResource(R.drawable.vp_mark) }
  val name = TextView(a).apply { text = "Video Plugins\nدنیای پلاگین و ابزار تدوین"; setTextColor(Color.WHITE); textSize = 17f; gravity = Gravity.CENTER; setLineSpacing(0f, 1.4f); typeface = resources.getFont(R.font.vazir) }
  cover.addView(glow, FrameLayout.LayoutParams(cover.dp(280), cover.dp(280), Gravity.CENTER))
  cover.addView(logo, FrameLayout.LayoutParams(cover.dp(120), cover.dp(120), Gravity.CENTER))
  cover.addView(name, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { bottomMargin = cover.dp(90) })
  root.addView(cover, ViewGroup.LayoutParams(-1, -1))
  logo.scaleX = 0.3f; logo.scaleY = 0.3f; logo.alpha = 0f
  logo.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(750).setInterpolator(OvershootInterpolator(1.8f)).start()
  glow.alpha = 0f; glow.animate().alpha(1f).setStartDelay(300).setDuration(700).start()
  name.rise(450)
  cover.postDelayed({ cover.animate().alpha(0f).setDuration(350).withEndAction { root.removeView(cover) }.start() }, 1700)
}

// large rotating banner for the newest products; swipe or wait
class Slider(a: Activity, private val pages: List<View>, private val delay: Long) : LinearLayout(a) {
  private var index = 0
  private var downX = 0f
  private val stage = FrameLayout(a)
  private val dots = LinearLayout(a).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) }
  private val next = Runnable { show(index + 1) }

  init {
    orientation = VERTICAL
    addView(stage, LayoutParams(-1, -2)); addView(dots, LayoutParams(-1, -2))
    stage.clipChildren = false; stage.clipToPadding = false; clipChildren = false; 
    pages.forEach { stage.addView(it, FrameLayout.LayoutParams(-1, -2)); it.visibility = View.INVISIBLE; dots.addView(View(a), LayoutParams(dp(7), dp(7)).apply { marginStart = dp(3); marginEnd = dp(3) }) }
    show(0)
  }

  private fun show(to: Int) {
    removeCallbacks(next)
    val old = pages[index]
    val step = if (to >= index) 1 else -1
    index = (to + pages.size) % pages.size
    val now = pages[index]
    pages.forEach { it.animate().cancel(); it.translationX = 0f; it.alpha = 1f; if (it !== old && it !== now) it.visibility = View.INVISIBLE }
    now.visibility = View.VISIBLE
    if (old !== now && stage.width > 0) {
      val w = stage.width.toFloat() + dp(12)
      val ease = android.view.animation.DecelerateInterpolator(2f)
      now.translationX = -step * w
      now.animate().translationX(0f).setDuration(520).setInterpolator(ease).start()
      old.animate().translationX(step * w).setDuration(520).setInterpolator(ease).withEndAction { old.visibility = View.INVISIBLE; old.translationX = 0f }.start()
    }
    for (i in pages.indices) dots.getChildAt(i).apply {
      layoutParams = (layoutParams as LayoutParams).apply { width = dp(if (i == index) 20 else 7) }
      background = GradientDrawable().apply { cornerRadius = dp(4).toFloat(); setColor(if (i == index) 0xFFFFCC00.toInt() else 0xFFD3D5DB.toInt()) }
    }
    if (delay > 0) postDelayed(next, delay)
  }

  override fun onDetachedFromWindow() { removeCallbacks(next); super.onDetachedFromWindow() }

  override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
    if (e.action == MotionEvent.ACTION_DOWN) downX = e.x
    if (e.action == MotionEvent.ACTION_MOVE && Math.abs(e.x - downX) > dp(24)) { parent.requestDisallowInterceptTouchEvent(true); return true }
    return false
  }
  override fun onTouchEvent(e: MotionEvent): Boolean {
    if (e.action == MotionEvent.ACTION_UP && Math.abs(e.x - downX) > dp(24)) show(index + if (e.x > downX) 1 else -1)
    return true
  }
}
