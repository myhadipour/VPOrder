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

fun splash(a: Activity, dark: Boolean) {
  val root = a.window.decorView as ViewGroup
  val cover = FrameLayout(a).apply {
    background = GradientDrawable(GradientDrawable.Orientation.TL_BR, if (dark) intArrayOf(0xFF3A3E48.toInt(), 0xFF17181D.toInt(), 0xFF08090A.toInt()) else intArrayOf(0xFFFFFFFF.toInt(), 0xFFF2F7F5.toInt(), 0xFFDCEFE6.toInt())); isClickable = true
  }
  fun ring(size: Int, color: Int, sweep: Float, speed: Float) {
    val v = object : View(a) {
      val paint = android.graphics.Paint(1).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = dp(3).toFloat(); strokeCap = android.graphics.Paint.Cap.ROUND; this.color = color }
      override fun onDraw(c: android.graphics.Canvas) {
        val m = paint.strokeWidth
        c.drawArc(m, m, width - m, height - m, 0f, sweep, false, paint)
        c.drawArc(m, m, width - m, height - m, 180f, sweep, false, paint)
      }
    }
    cover.addView(v, FrameLayout.LayoutParams(cover.dp(size), cover.dp(size), Gravity.CENTER))
    v.alpha = 0f; v.scaleX = 0.5f; v.scaleY = 0.5f
    v.animate().alpha(1f).scaleX(1f).scaleY(1f).rotation(speed).setDuration(2000).start()
  }
  ring(232, 0xFFFFCC00.toInt(), 70f, 260f)
  ring(264, if (dark) 0x40FFFFFF else 0x401C1C1E, 110f, -200f)
  val logo = ImageView(a).apply { setImageResource(R.drawable.vp_mark); if (!dark) setColorFilter(0xFF1C1C1E.toInt()) }
  cover.addView(logo, FrameLayout.LayoutParams(cover.dp(150), cover.dp(150), Gravity.CENTER))
  val name = TextView(a).apply { text = "VIDEO PLUGINS"; setTextColor(if (dark) Color.WHITE else 0xFF1C1C1E.toInt()); textSize = 22f; letterSpacing = 0.5f; gravity = Gravity.CENTER
    typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.ITALIC) }
  cover.addView(name, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { bottomMargin = cover.dp(110) })
  root.addView(cover, ViewGroup.LayoutParams(-1, -1))
  logo.scaleX = 0.75f; logo.scaleY = 0.75f
  logo.animate().scaleX(1f).scaleY(1f).alpha(1f).rotationY(0f).setDuration(900).setInterpolator(OvershootInterpolator(1.4f)).start()
  name.alpha = 0f
  name.animate().alpha(1f).setStartDelay(500).setDuration(600).start()
  ValueAnimator.ofFloat(0.5f, 0.12f).apply { startDelay = 500; duration = 900; addUpdateListener { name.letterSpacing = it.animatedValue as Float }; start() }
  cover.postDelayed({ cover.animate().alpha(0f).scaleX(1.15f).scaleY(1.15f).setDuration(420).withEndAction { root.removeView(cover) }.start() }, 2000)
}

// the old screen stays on top while a growing circle uncovers the new theme
object Reveal {
  var shot: android.graphics.Bitmap? = null
  var scrollY = 0
  private var x = 0f
  private var y = 0f

  fun take(v: View, cx: Float, cy: Float, position: Int) {
    val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
    v.draw(android.graphics.Canvas(b))
    shot = b; x = cx; y = cy; scrollY = position
  }

  fun play(a: Activity) {
    val old = shot ?: return
    shot = null
    val root = a.window.decorView as ViewGroup
    val path = android.graphics.Path()
    var radius = 0f
    val veil = object : View(a) {
      override fun onDraw(c: android.graphics.Canvas) {
        path.reset(); path.addCircle(x, y, radius, android.graphics.Path.Direction.CW)
        c.save(); c.clipOutPath(path); c.drawBitmap(old, 0f, 0f, null); c.restore()
      }
    }
    root.addView(veil, ViewGroup.LayoutParams(-1, -1))
    val far = Math.hypot(old.width.toDouble(), old.height.toDouble()).toFloat()
    ValueAnimator.ofFloat(0f, far).apply {
      duration = 650
      interpolator = android.view.animation.AccelerateDecelerateInterpolator()
      addUpdateListener { radius = it.animatedValue as Float; veil.invalidate() }
      addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(x: android.animation.Animator) { root.removeView(veil) } })
      start()
    }
  }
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
  override fun onAttachedToWindow() { super.onAttachedToWindow(); removeCallbacks(next); if (delay > 0) postDelayed(next, delay) }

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

// a sideways row: always begins at the first item, and keeps the finger once the move is horizontal
class SideStrip(c: android.content.Context) : android.widget.HorizontalScrollView(c) {
  private var rewind = true
  private var x0 = 0f
  private var y0 = 0f
  override fun onAttachedToWindow() { super.onAttachedToWindow(); rewind = true; requestLayout() }
  override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
    super.onLayout(changed, l, t, r, b)
    if (rewind && childCount > 0 && width > 0) { rewind = false; scrollTo(maxOf(0, getChildAt(0).width - width), 0) }
  }
  override fun dispatchTouchEvent(e: MotionEvent): Boolean {
    if (e.actionMasked == MotionEvent.ACTION_DOWN) { x0 = e.x; y0 = e.y }
    else if (e.actionMasked == MotionEvent.ACTION_MOVE) {
      val dx = Math.abs(e.x - x0)
      if (dx > dp(6) && dx > Math.abs(e.y - y0)) parent.requestDisallowInterceptTouchEvent(true)
    }
    return super.dispatchTouchEvent(e)
  }
}
