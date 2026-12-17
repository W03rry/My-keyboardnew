package com.anime.kb

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.*
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

const val CH = 0
const val SHIFT = 1
const val BKSP = 2
const val LAYER = 3
const val GLOBE = 4
const val SPACE = 5
const val ENTER = 6

val ALT = mapOf("е" to "ё", "ь" to "ъ")

class Sp(var x: Float, var t: Float) {
    var v = 0f
    fun step(dt: Float, w: Float, z: Float) {
        val n = max(1, ceil(dt / 0.004f).toInt())
        val s = dt / n
        repeat(n) {
            val a = -w * w * (x - t) - 2f * z * w * v
            v += a * s
            x += v * s
        }
    }
    fun on() = abs(x - t) > 0.002f || abs(v) > 0.02f
}

class Key(val kind: Int, var label: String, val w: Float, val out: String = "") {
    val pr = Sp(0f, 0f)
    val ap = Sp(1f, 1f)
    var dl = 0f
    var rt = -1f
    var rx = 0f
    var ry = 0f
    var fired = false
    var run: Runnable? = null
    var l = 0f; var t = 0f; var r = 0f; var b = 0f
    var hl = 0f; var hr = 0f
}

interface KeyCb {
    fun char(s: String)
    fun back()
    fun enter()
    fun space()
    fun after()
    fun picker()
}

fun isDark(p: SharedPreferences, c: Context): Boolean {
    val t = p.getInt("theme", 2)
    return t == 1 || (t == 2 && (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES)
}

fun pal(p: SharedPreferences, dk: Boolean): IntArray {
    val d = if (dk) intArrayOf(0xFF636366.toInt(), 0xFF47474A.toInt(), -1, 0xFF0A84FF.toInt(), 0xFF1C1C1E.toInt())
    else intArrayOf(-1, 0xFFADB3BC.toInt(), 0xFF000000.toInt(), 0xFF007AFF.toInt(), 0xFFD1D4D9.toInt())
    if (p.getInt("cust", 0) == 1) {
        val k = arrayOf("kc", "sc", "tc", "ac", "bgc")
        for (i in 0..4) d[i] = p.getInt(k[i], d[i])
    }
    return d
}

fun mix(a: Int, b: Int, t: Float): Int {
    val u = t.coerceIn(0f, 1f)
    fun c(s: Int) = ((((a shr s) and 255) * (1 - u)) + (((b shr s) and 255) * u)).toInt()
    return (c(24) shl 24) or (c(16) shl 16) or (c(8) shl 8) or c(0)
}

class Fx(val c: Context) {
    val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val vb = c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    var sp: SoundPool? = null
    var sid = 0
    fun load(mode: Int) {
        sp?.release(); sp = null; sid = 0
        if (mode == 2) {
            val f = File(c.filesDir, "click.snd")
            if (f.exists()) {
                val s = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
                sid = s.load(f.path, 1)
                sp = s
            }
        }
    }
    fun play(mode: Int, vol: Float, rate: Float) {
        if (mode == 1) am.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, vol)
        else if (mode == 2 && sid != 0) sp?.play(sid, vol, vol, 1, 0, rate)
    }
    fun vib(ms: Int) {
        if (ms > 0) vb.vibrate(VibrationEffect.createOneShot(ms.toLong(), VibrationEffect.DEFAULT_AMPLITUDE))
    }
}

class Keys(c: Context) : View(c) {
    var cb: KeyCb? = null
    val p: SharedPreferences = c.getSharedPreferences("kb", 0)
    val fx = Fx(c)
    val dens = c.resources.displayMetrics.density
    fun dp(v: Float) = v * dens
    var shift = 0
    var layer = 0
    var lang = 0
    var langs: List<String> = listOf("ru", "en")
    var enterLabel = "ввод"
    var rows: List<List<Key>> = emptyList()
    var dark = false
    var kc = -1; var sc = 0; var tc = 0; var ac = 0
    var kAlpha = 1f; var rad = 7f; var gap = 5f; var kh = 50f; var fs = 1f; var spd = 1f; var bounce = .55f
    var rip = true; var prv = true; var shd = true; var sm = 1; var sv = .6f; var vib = 8
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    val rf = RectF()
    val path = Path()
    val ptr = HashMap<Int, Key>()
    val hd = Handler(Looper.getMainLooper())
    var lastT = 0L
    var lastShift = 0L
    var topPad = 0f

    fun reload() {
        dark = isDark(p, context)
        val pl = pal(p, dark)
        kc = pl[0]; sc = pl[1]; tc = pl[2]; ac = pl[3]
        kAlpha = p.getInt("ka", 100) / 100f
        rad = p.getInt("rad", 7).toFloat(); gap = p.getInt("gap", 5).toFloat()
        kh = p.getInt("kh", 50).toFloat(); fs = p.getInt("fs", 100) / 100f
        spd = p.getInt("spd", 100) / 100f; bounce = p.getInt("bnc", 55) / 100f
        rip = p.getInt("rip", 1) == 1; prv = p.getInt("prv", 1) == 1; shd = p.getInt("shd", 1) == 1
        sm = p.getInt("sm", 1); sv = p.getInt("sv", 60) / 100f; vib = p.getInt("vib", 8)
        fx.load(sm)
        val l = ArrayList<String>()
        if (p.getInt("lru", 1) == 1) l.add("ru")
        if (p.getInt("len", 1) == 1) l.add("en")
        if (l.isEmpty()) l.add("en")
        langs = l
        if (lang >= l.size) lang = 0
        topPad = if (prv) dp(kh) * 0.85f else 0f
        rows = build()
        requestLayout(); layoutKeys(); startAppear()
    }

    fun row(s: String, w: Float = 1f) = s.map { Key(CH, it.toString(), w) }

    fun build(): List<List<Key>> {
        val ru = langs[lang] == "ru"
        val r = ArrayList<List<Key>>()
        var bl = "123"; var bto = "L1"
        when (layer) {
            0 -> if (ru) {
                r.add(row("йцукенгшщзх")); r.add(row("фывапролджэ"))
                r.add(listOf(Key(SHIFT, "⇧", 1.1f)) + row("ячсмитьбю") + Key(BKSP, "⌫", 1.1f))
            } else {
                r.add(row("qwertyuiop")); r.add(row("asdfghjkl"))
                r.add(listOf(Key(SHIFT, "⇧", 1.4f)) + row("zxcvbnm") + Key(BKSP, "⌫", 1.4f))
            }
            1 -> {
                r.add(row("1234567890")); r.add(row(if (ru) "-/:;()₽&@\"" else "-/:;()\$&@\""))
                r.add(listOf(Key(LAYER, "#+=", 1.5f, "L2")) + row(".,?!'", 1.4f) + Key(BKSP, "⌫", 1.5f))
                bl = "ABC"; bto = "L0"
            }
            else -> {
                r.add(row("[]{}#%^*+=")); r.add(row("_\\|~<>€£¥•"))
                r.add(listOf(Key(LAYER, "123", 1.5f, "L1")) + row(".,?!'", 1.4f) + Key(BKSP, "⌫", 1.5f))
                bl = "ABC"; bto = "L0"
            }
        }
        val mx = r.maxOf { it.sumOf { k -> k.w.toDouble() } }.toFloat()
        r.add(listOf(Key(LAYER, bl, 1.4f, bto), Key(GLOBE, "🌐", 1.1f), Key(SPACE, "", mx - 5.0f), Key(ENTER, enterLabel, 2.5f)))
        return r
    }

    fun relabelEnter(s: String) {
        enterLabel = s
        rows.flatten().firstOrNull { it.kind == ENTER }?.label = s
        invalidate()
    }

    fun layoutKeys() {
        if (width == 0 || rows.isEmpty()) return
        val m = dp(3f); val aw = width - 2 * m; val g = dp(gap); val gv = g * 1.9f; val kH = dp(kh)
        val mx = rows.maxOf { r -> r.sumOf { k -> k.w.toDouble() } }.toFloat()
        val u = aw / mx
        rows.forEachIndexed { i, r ->
            val rw = r.sumOf { k -> k.w.toDouble() }.toFloat() * u
            var x = m + (aw - rw) / 2f
            val top = topPad + gv + i * (kH + gv)
            r.forEach { k ->
                k.hl = x; k.hr = x + k.w * u
                k.l = x + g / 2f; k.r = x + k.w * u - g / 2f
                k.t = top; k.b = top + kH
                x += k.w * u
            }
        }
    }

    fun startAppear() {
        rows.forEachIndexed { i, r ->
            r.forEachIndexed { j, k ->
                k.ap.x = 0f; k.ap.v = 0f; k.ap.t = 1f
                k.dl = i * 0.025f + j * 0.006f
            }
        }
        invalidate()
    }

    fun setShift(s: Int) { if (s != shift) { shift = s; invalidate() } }
    fun setLayer(l: Int) { layer = l; rows = build(); layoutKeys(); startAppear() }
    fun nextLang() { lang = (lang + 1) % langs.size; rows = build(); layoutKeys(); startAppear() }

    override fun onMeasure(w: Int, h: Int) {
        topPad = if (prv) dp(kh) * 0.85f else 0f
        val gv = dp(gap) * 1.9f
        setMeasuredDimension(MeasureSpec.getSize(w), (topPad + gv + 4 * (dp(kh) + gv)).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { layoutKeys() }

    fun drawKey(cv: Canvas, k: Key) {
        val special = k.kind != CH && k.kind != SPACE
        val pk = k.pr.x
        val pc = pk.coerceIn(0f, 1f)
        val scl = 1f - 0.07f * pk
        val a = k.ap.x.coerceIn(0f, 1f)
        val cx = (k.l + k.r) / 2f
        val cy = (k.t + k.b) / 2f
        val shOn = k.kind == SHIFT && shift > 0
        var fill = kc
        var txt = tc
        if (k.kind == ENTER) { fill = ac; txt = -1 }
        else if (shOn) { fill = if (dark) -1 else kc; txt = if (dark) 0xFF000000.toInt() else tc }
        else if (special) fill = sc
        val prs = if (k.kind == ENTER) mix(ac, 0xFF000000.toInt(), 0.25f) else if (shOn) sc else if (special) kc else sc
        fill = mix(fill, prs, pc)
        val r = dp(rad)
        cv.save()
        cv.translate(0f, (1f - k.ap.x) * dp(12f))
        cv.scale(scl, scl, cx, cy)
        rf.set(k.l, k.t, k.r, k.b)
        if (shd) {
            paint.color = Color.argb((a * kAlpha * 90).toInt(), 0, 0, 0)
            rf.offset(0f, dp(1.1f)); cv.drawRoundRect(rf, r, r, paint); rf.offset(0f, -dp(1.1f))
        }
        paint.color = fill
        paint.alpha = (a * kAlpha * (fill ushr 24)).toInt()
        cv.drawRoundRect(rf, r, r, paint)
        if (rip && k.rt >= 0f) {
            cv.save()
            path.reset(); path.addRoundRect(rf, r, r, Path.Direction.CW); cv.clipPath(path)
            val e = 1f - (1f - k.rt) * (1f - k.rt)
            paint.color = if (dark) -1 else ac
            paint.alpha = ((1f - k.rt) * 90 * a).toInt()
            cv.drawCircle(k.rx, k.ry, e * (k.r - k.l) * 0.9f + dp(8f), paint)
            cv.restore()
        }
        val lbl = when {
            k.kind == SPACE -> if (langs[lang] == "ru") "Русский" else "English"
            k.kind == CH && layer == 0 && shift > 0 -> k.label.uppercase()
            else -> k.label
        }
        val kH = dp(kh)
        tp.textSize = when (k.kind) {
            CH -> kH * 0.46f * fs
            ENTER, SPACE, LAYER -> kH * 0.30f * fs
            GLOBE -> kH * 0.42f
            else -> kH * 0.44f * fs
        }
        tp.color = txt
        tp.alpha = (a * (if (k.kind == SPACE) 0.6f else 1f) * (txt ushr 24)).toInt()
        cv.drawText(lbl, cx, cy - (tp.descent() + tp.ascent()) / 2f, tp)
        if (k.kind == SHIFT && shift == 2) cv.drawRect(cx - dp(6f), k.b - dp(9f), cx + dp(6f), k.b - dp(7.5f), tp)
        cv.restore()
    }

    fun drawBubbles(cv: Canvas) {
        if (!prv) return
        for (r in rows) for (k in r) {
            if (k.kind != CH || k.dl > 0f) continue
            val s = k.pr.x
            if (s < 0.04f) continue
            val e = min(s, 1f)
            val bw = (k.r - k.l) * 1.45f
            val bh = dp(kh) * 1.25f
            val l = ((k.l + k.r) / 2f - bw / 2f).coerceIn(dp(2f), width - bw - dp(2f))
            val bt = max(dp(2f), k.t - bh - dp(2f))
            cv.save()
            val z = 0.7f + 0.3f * e
            cv.scale(z, z, (k.l + k.r) / 2f, k.t)
            rf.set(l, bt, l + bw, bt + bh)
            paint.color = if (dark) 0xFF7A7A7D.toInt() else -1
            paint.alpha = (e * 255).toInt()
            cv.drawRoundRect(rf, dp(rad + 4f), dp(rad + 4f), paint)
            tp.color = tc; tp.alpha = (e * 255).toInt(); tp.textSize = dp(kh) * 0.95f * fs
            val lb = if (layer == 0 && shift > 0) k.label.uppercase() else k.label
            cv.drawText(lb, rf.centerX(), rf.centerY() - (tp.descent() + tp.ascent()) / 2f, tp)
            cv.restore()
        }
    }

    override fun onDraw(cv: Canvas) {
        val now = SystemClock.uptimeMillis()
        var dt = if (lastT == 0L) 0.016f else (now - lastT) / 1000f
        lastT = now
        dt = min(dt, 0.033f)
        val w = 18f * spd
        val z = 1f - 0.62f * bounce
        var act = false
        for (r in rows) for (k in r) {
            if (k.dl > 0f) { k.dl -= dt; act = true; continue }
            k.pr.step(dt, w, z)
            k.ap.step(dt, w * 0.8f, 0.8f)
            if (k.rt >= 0f) { k.rt += dt / 0.55f; if (k.rt >= 1f) k.rt = -1f }
            if (k.pr.on() || k.ap.on() || k.rt >= 0f) act = true
            drawKey(cv, k)
        }
        drawBubbles(cv)
        if (act) postInvalidateOnAnimation() else lastT = 0L
    }

    fun keyAt(x: Float, y: Float): Key? {
        if (rows.isEmpty() || y < topPad) return null
        val gv = dp(gap) * 1.9f
        val i = ((y - topPad - gv / 2f) / (dp(kh) + gv)).toInt().coerceIn(0, rows.size - 1)
        val r = rows[i]
        for (k in r) if (x >= k.hl && x < k.hr) return k
        return if (x < r[0].hl) r[0] else r.last()
    }

    fun feedback(k: Key) {
        fx.vib(vib)
        val rate = when (k.kind) { SPACE -> 0.82f; BKSP -> 0.9f; ENTER -> 0.9f; else -> 1f }
        fx.play(sm, sv, rate)
    }

    fun press(k: Key, x: Float, y: Float) {
        k.fired = false; k.pr.t = 1f; k.rt = 0f; k.rx = x; k.ry = y
        feedback(k)
        if (k.kind == BKSP) {
            k.fired = true
            cb?.back()
            val rr = object : Runnable {
                var dly = 380L
                override fun run() {
                    cb?.back()
                    dly = max(45L, (dly * 0.85f).toLong())
                    hd.postDelayed(this, dly)
                }
            }
            k.run = rr
            hd.postDelayed(rr, 380L)
        } else if (k.kind == GLOBE || (k.kind == CH && layer == 0 && ALT.containsKey(k.label))) {
            val lp = Runnable {
                k.fired = true
                if (k.kind == GLOBE) cb?.picker()
                else {
                    val s = ALT[k.label] ?: ""
                    cb?.char(if (shift > 0) s.uppercase() else s)
                    fx.vib(vib * 2)
                }
            }
            k.run = lp
            hd.postDelayed(lp, 420L)
        }
        invalidate()
    }

    fun release(k: Key) {
        k.pr.t = 0f
        k.run?.let { hd.removeCallbacks(it) }
        k.run = null
    }

    fun tap(k: Key) {
        when (k.kind) {
            CH -> {
                val s = if (shift > 0 && layer == 0) k.label.uppercase() else k.label
                cb?.char(s)
                if (shift == 1) shift = 0
                cb?.after()
            }
            SPACE -> { cb?.space(); cb?.after() }
            ENTER -> { cb?.enter(); cb?.after() }
            SHIFT -> {
                val n = SystemClock.uptimeMillis()
                shift = if (shift == 2) 0 else if (shift == 1 && n - lastShift < 350) 2 else if (shift == 1) 0 else 1
                lastShift = n
            }
            LAYER -> setLayer(k.out.substring(1).toInt())
            GLOBE -> if (langs.size > 1) nextLang()
        }
        invalidate()
    }

    fun down(id: Int, x: Float, y: Float) {
        val k = keyAt(x, y) ?: return
        ptr[id] = k
        press(k, x, y)
    }

    fun move(id: Int, x: Float, y: Float) {
        val old = ptr[id] ?: return
        val nk = keyAt(x, y)
        if (nk == null && y < topPad) return
        if (nk !== old) {
            release(old)
            if (nk != null) { ptr[id] = nk; press(nk, x, y) } else ptr.remove(id)
            invalidate()
        }
    }

    fun up(id: Int, commit: Boolean) {
        val k = ptr.remove(id) ?: return
        release(k)
        if (commit && !k.fired) tap(k)
        invalidate()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                down(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> for (i in 0 until e.pointerCount) move(e.getPointerId(i), e.getX(i), e.getY(i))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> up(e.getPointerId(e.actionIndex), true)
            MotionEvent.ACTION_CANCEL -> for (id in ptr.keys.toList()) up(id, false)
        }
        return true
    }
}

class Root(c: Context) : FrameLayout(c) {
    val p: SharedPreferences = c.getSharedPreferences("kb", 0)
    val img = ImageView(c)
    val tv = TextureView(c)
    val dim = View(c)
    val keys = Keys(c)
    var mp: MediaPlayer? = null
    var vw = 0
    var vh = 0

    init {
        img.scaleType = ImageView.ScaleType.CENTER_CROP
        addView(img, LayoutParams(-1, -1))
        addView(tv, LayoutParams(-1, -1))
        addView(dim, LayoutParams(-1, -1))
        addView(keys, LayoutParams(-1, -2))
        tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                if (p.getInt("bgm", 0) == 2) startVideo(st)
            }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { fit() }
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { stopVideo(); return true }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
    }

    fun reload() {
        keys.reload()
        val pl = pal(p, isDark(p, context))
        val m = p.getInt("bgm", 0)
        setBackgroundColor(pl[4])
        stopVideo()
        img.setImageDrawable(null); img.visibility = View.GONE; tv.visibility = View.GONE
        if (m == 1) {
            val f = File(context.filesDir, "bg.img")
            if (f.exists()) { img.setImageBitmap(BitmapFactory.decodeFile(f.path)); img.visibility = View.VISIBLE }
        }
        if (m == 2 && File(context.filesDir, "bg.vid").exists()) {
            tv.visibility = View.VISIBLE
            if (tv.isAvailable) tv.surfaceTexture?.let { startVideo(it) }
        }
        dim.setBackgroundColor(Color.argb(p.getInt("dim", 25) * 255 / 100, 0, 0, 0))
        dim.visibility = if (m == 0) View.GONE else View.VISIBLE
    }

    fun pause() { stopVideo() }

    fun startVideo(st: SurfaceTexture) {
        try {
            stopVideo()
            val f = File(context.filesDir, "bg.vid")
            if (!f.exists()) return
            val m = MediaPlayer()
            m.setDataSource(f.path)
            m.setSurface(Surface(st))
            m.isLooping = true
            m.setVolume(0f, 0f)
            m.setOnVideoSizeChangedListener { _, w, h -> vw = w; vh = h; fit() }
            m.setOnPreparedListener { it.start() }
            m.prepareAsync()
            mp = m
        } catch (e: Exception) { }
    }

    fun stopVideo() {
        try { mp?.release() } catch (e: Exception) { }
        mp = null
    }

    fun fit() {
        if (vw == 0 || vh == 0 || tv.width == 0) return
        val w = tv.width.toFloat(); val h = tv.height.toFloat()
        val s = max(w / vw, h / vh)
        val m = Matrix()
        m.setScale(vw * s / w, vh * s / h, w / 2f, h / 2f)
        tv.setTransform(m)
    }

    override fun onDetachedFromWindow() { stopVideo(); super.onDetachedFromWindow() }
}
