package com.anime.kb

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.io.File

class SettingsActivity : Activity() {
    lateinit var p: SharedPreferences
    lateinit var col: LinearLayout

    fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        p = getSharedPreferences("kb", 0)
        val sv = ScrollView(this)
        col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(16), dp(16), dp(40))
        sv.addView(col)
        setContentView(sv)

        sec("Подключение")
        btn("1. Включить клавиатуру в настройках") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        btn("2. Выбрать эту клавиатуру") { (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() }
        val et = EditText(this)
        et.hint = "Нажми сюда, чтобы проверить клавиатуру"
        col.addView(et)

        sec("Тема и цвета")
        choice("Тема", "theme", listOf("Светлая", "Тёмная", "Как в системе"), 2)
        sw("Свои цвета (включи, потом выбирай ниже)", "cust", 0)
        color("Клавиши", "kc", -1)
        color("Служебные клавиши", "sc", 0xFFADB3BC.toInt())
        color("Текст", "tc", 0xFF000000.toInt())
        color("Акцент (кнопка ввода)", "ac", 0xFF007AFF.toInt())
        color("Фон клавиатуры", "bgc", 0xFFD1D4D9.toInt())

        sec("Фон клавиатуры")
        choice("Что показывать", "bgm", listOf("Просто цвет", "Картинка", "Видео"), 0)
        pick("Выбрать картинку из галереи", "image/*", 1)
        pick("Выбрать видео (лучше короткое, до 10 МБ)", "video/*", 2)
        seek("Затемнение фона", "dim", 0, 85, 25, "%")

        sec("Размеры и вид клавиш")
        seek("Высота клавиш", "kh", 38, 70, 50, " dp")
        seek("Расстояние между клавишами", "gap", 2, 10, 5, " dp")
        seek("Скругление", "rad", 0, 22, 7, " dp")
        seek("Размер букв", "fs", 70, 140, 100, "%")
        seek("Прозрачность клавиш", "ka", 25, 100, 100, "%")
        sw("Тень под клавишами", "shd", 1)

        sec("Анимации")
        seek("Скорость анимаций", "spd", 50, 200, 100, "%")
        seek("Пружинистость", "bnc", 0, 100, 55, "%")
        sw("Волна от касания", "rip", 1)
        sw("Всплывающая буква над клавишей", "prv", 1)

        sec("Звук и вибрация")
        choice("Звук нажатия", "sm", listOf("Без звука", "Системный", "Свой звук"), 1)
        pick("Выбрать свой звук (короткий mp3, wav, ogg)", "audio/*", 3)
        seek("Громкость", "sv", 0, 100, 60, "%")
        seek("Вибрация", "vib", 0, 40, 8, " мс")

        sec("Ввод")
        sw("Русский", "lru", 1)
        sw("English", "len", 1)
        sw("Заглавная буква в начале предложения", "acap", 1)
    }

    fun sec(t: String) {
        val v = TextView(this)
        v.text = t; v.textSize = 18f; v.setTypeface(null, Typeface.BOLD)
        v.setPadding(0, dp(24), 0, dp(6))
        col.addView(v)
    }

    fun btn(t: String, f: () -> Unit) {
        val b = Button(this)
        b.text = t; b.isAllCaps = false
        b.setOnClickListener { f() }
        col.addView(b)
    }

    fun sw(t: String, k: String, d: Int) {
        val s = Switch(this)
        s.text = t; s.isChecked = p.getInt(k, d) == 1
        s.setOnCheckedChangeListener { _, c -> p.edit().putInt(k, if (c) 1 else 0).apply() }
        s.setPadding(0, dp(8), 0, dp(8))
        col.addView(s)
    }

    fun seek(t: String, k: String, mn: Int, mx: Int, d: Int, u: String) {
        val tv = TextView(this)
        fun lab(v: Int) { tv.text = "$t: $v$u" }
        val cur = p.getInt(k, d)
        lab(cur)
        val sb = SeekBar(this)
        sb.max = mx - mn
        sb.progress = cur - mn
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, v: Int, f: Boolean) { lab(v + mn); p.edit().putInt(k, v + mn).apply() }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        tv.setPadding(0, dp(10), 0, 0)
        col.addView(tv); col.addView(sb)
    }

    fun choice(t: String, k: String, o: List<String>, d: Int) {
        val tv = TextView(this)
        tv.text = t
        col.addView(tv)
        val rg = RadioGroup(this)
        o.forEachIndexed { i, n ->
            val r = RadioButton(this)
            r.text = n; r.id = 1000 + i
            rg.addView(r)
        }
        rg.check(1000 + p.getInt(k, d))
        rg.setOnCheckedChangeListener { _, id -> p.edit().putInt(k, id - 1000).apply() }
        col.addView(rg)
    }

    fun color(t: String, k: String, d: Int) {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(0, dp(8), 0, dp(8))
        val tv = TextView(this)
        tv.text = t
        r.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
        val s = View(this)
        s.setBackgroundColor(p.getInt(k, d))
        r.addView(s, LinearLayout.LayoutParams(dp(56), dp(32)))
        r.setOnClickListener { pickColor(k, d) { s.setBackgroundColor(p.getInt(k, d)) } }
        col.addView(r)
    }

    fun pickColor(k: String, d: Int, after: () -> Unit) {
        val hsv = FloatArray(3)
        Color.colorToHSV(p.getInt(k, d), hsv)
        val lay = LinearLayout(this)
        lay.orientation = LinearLayout.VERTICAL
        lay.setPadding(dp(20), dp(10), dp(20), 0)
        val prev = View(this)
        prev.layoutParams = LinearLayout.LayoutParams(-1, dp(48))
        fun upd() { prev.setBackgroundColor(Color.HSVToColor(hsv)) }
        fun bar(mx: Int, v: Int, f: (Int) -> Unit): SeekBar {
            val s = SeekBar(this)
            s.max = mx; s.progress = v
            s.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, pr: Int, u: Boolean) { f(pr); upd() }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
            return s
        }
        lay.addView(prev)
        lay.addView(bar(360, hsv[0].toInt()) { hsv[0] = it.toFloat() })
        lay.addView(bar(100, (hsv[1] * 100).toInt()) { hsv[1] = it / 100f })
        lay.addView(bar(100, (hsv[2] * 100).toInt()) { hsv[2] = it / 100f })
        upd()
        AlertDialog.Builder(this).setTitle("Цвет: оттенок, насыщенность, яркость").setView(lay)
            .setPositiveButton("OK") { _, _ -> p.edit().putInt(k, Color.HSVToColor(hsv)).putInt("cust", 1).apply(); after() }
            .setNegativeButton("Отмена", null).show()
    }

    fun pick(t: String, type: String, req: Int) {
        btn(t) {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = type
            startActivityForResult(Intent.createChooser(i, t), req)
        }
    }

    fun copy(u: Uri, n: String) {
        contentResolver.openInputStream(u)!!.use { i -> File(filesDir, n).outputStream().use { o -> i.copyTo(o) } }
    }

    override fun onActivityResult(rc: Int, res: Int, d: Intent?) {
        super.onActivityResult(rc, res, d)
        val u = d?.data
        if (res != RESULT_OK || u == null) return
        try {
            when (rc) {
                1 -> { copy(u, "bg.img"); p.edit().putInt("bgm", 1).apply() }
                2 -> { copy(u, "bg.vid"); p.edit().putInt("bgm", 2).apply() }
                3 -> { copy(u, "click.snd"); p.edit().putInt("sm", 2).apply() }
            }
            Toast.makeText(this, "Готово. Открой клавиатуру заново, чтобы увидеть.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Не удалось: " + e.message, Toast.LENGTH_LONG).show()
        }
    }
}
