package ru.saaya.votum

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val repo by lazy { Repository(getSharedPreferences("polls", MODE_PRIVATE)) }
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var page: LinearLayout
    private var atHome = true
    private var busy = false
    private val ink = Color.parseColor("#201E39")
    private val purple = Color.parseColor("#5242D7")
    private val muted = Color.parseColor("#696881")
    private val lilac = Color.parseColor("#E9E6FF")
    private val white = Color.WHITE

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        home()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    @Deprecated("System back")
    override fun onBackPressed() {
        if (!busy) {
            if (atHome) finish() else home()
        }
    }

    private fun dp(n: Int) = (resources.displayMetrics.density * n).roundToInt()
    private fun box(color: Int, radius: Int = 16) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun <T : View> add(view: T, top: Int = 12): T {
        page.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) })
        return view
    }

    private fun label(value: String, size: Int = 16, color: Int = ink, bold: Boolean = false) =
        add(TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        })

    private fun button(title: String, primary: Boolean = false, click: () -> Unit) =
        label(title, 16, if (primary) white else purple, true).apply {
            gravity = Gravity.CENTER
            background = box(if (primary) purple else lilac)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setOnClickListener { if (!busy) click() }
        }

    private fun field(title: String, limit: Int) = add(EditText(this).apply {
        hint = title
        textSize = 17f
        setTextColor(ink)
        setHintTextColor(muted)
        background = box(white).apply { setStroke(dp(1), Color.parseColor("#DEDEEC")) }
        setPadding(dp(16), dp(15), dp(16), dp(15))
        filters = arrayOf(InputFilter.LengthFilter(limit))
        setSingleLine()
    })

    private fun screen(title: String, main: Boolean = false) {
        atHome = main
        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(36))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F6F6FC"))
            addView(page)
        })
        if (main) {
            label("Votum", 28, ink, true).apply {
                setCompoundDrawablesWithIntrinsicBounds(R.drawable.logo, 0, 0, 0)
                compoundDrawablePadding = dp(12)
                gravity = Gravity.CENTER_VERTICAL
            }
        } else {
            label("‹   На главную", 16, purple, true).apply {
                minHeight = dp(44)
                gravity = Gravity.CENTER_VERTICAL
                setOnClickListener { if (!busy) home() }
            }
        }
        if (title.isNotEmpty()) label(title, 27, ink, true)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun send(action: String, body: JSONObject, results: Boolean = false) {
        busy = true
        val progress = add(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal))
        progress.isIndeterminate = true
        worker.execute {
            val response = runCatching { repo.request(action, body) }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                busy = false
                page.removeView(progress)
                response.onSuccess { showPoll(it, results) }.onFailure {
                    toast(if (it is IllegalStateException || it is IllegalArgumentException)
                        it.message ?: "Проверьте данные" else "Нет связи с сервером. Проверьте адрес и сеть")
                }
            }
        }
    }

    private fun open(code: String, results: Boolean = false) {
        if (!code.matches(Regex("[0-9]{6}"))) return toast("Введите шесть цифр")
        send("get", JSONObject().put("code", code), results)
    }

    private fun home() {
        screen("", true)
        val local = repo.server.isEmpty()
        label(if (local) "На одном телефоне   ›" else "По сети   ›", 16, purple, true).apply {
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(44)
            setOnClickListener { if (!busy) settings() }
        }
        label(if (local) "Голосуйте по очереди" else "Войти в опрос", 24, ink, true)
        label(if (local) "В этом режиме опросы доступны только на этом устройстве."
            else "Введите код, который прислал автор опроса.", 15, muted)
        val code = field("Код опроса", 6).apply { inputType = InputType.TYPE_CLASS_NUMBER }
        button("Открыть опрос", true) { open(code.text.toString()) }
        button("+   Создать опрос") { create() }
        label("Недавние", 20, ink, true).setPadding(0, dp(14), 0, 0)
        val history = repo.history()
        if (history.length() == 0) label("Здесь появятся ваши опросы", 15, muted)
        history.keys().asSequence().toList().asReversed().forEach { key ->
            label(history.getString(key) + "\n№ " + key, 17, ink, true).apply {
                background = box(white)
                setPadding(dp(18), dp(16), dp(18), dp(16))
                setLineSpacing(dp(5).toFloat(), 1f)
                setOnClickListener { if (!busy) open(key) }
            }
        }
    }

    private fun settings() {
        screen("Режим голосования")
        label("Для голосования с разных телефонов укажите на них один и тот же адрес сервера.", 16, muted)
        val url = field("http://192.168.1.5:8080", 200)
        url.setText(repo.server)
        button("Подключить сервер", true) {
            val address = url.text.toString().trim().trimEnd('/')
            val uri = runCatching { URI(address) }.getOrNull()
            if (uri?.host == null || uri.scheme !in listOf("http", "https") || uri.userInfo != null) {
                toast("Проверьте адрес сервера")
            } else {
                repo.server = address
                home()
            }
        }
        button("На одном телефоне") {
            repo.server = ""
            home()
        }
        label("При смене режима опросы сохраняются. Для каждого сервера свой список.", 15, muted)
    }

    private fun create() {
        screen("Новый опрос")
        val question = field("Ваш вопрос", 160)
        label("Варианты ответа", 17, ink, true)
        val fields = mutableListOf(field("Вариант 1", 70), field("Вариант 2", 70))
        lateinit var more: TextView
        more = button("+   Добавить вариант") {
            val next = field("Вариант ${fields.size + 1}", 70)
            fields.add(next)
            page.removeView(next)
            page.addView(next, page.indexOfChild(more))
            next.requestFocus()
            if (fields.size == 6) more.visibility = View.GONE
        }
        button("Создать опрос", true) {
            val options = fields.map { it.text.toString().trim() }.filter(String::isNotEmpty)
            val body = JSONObject().put("question", question.text.toString().trim())
                .put("options", JSONArray(options))
            send("create", body)
        }
    }

    private fun showPoll(poll: JSONObject, results: Boolean) {
        val code = poll.getString("code")
        val options = poll.getJSONArray("options")
        val counts = poll.getJSONArray("counts")
        val total = (0 until counts.length()).sumOf { counts.getInt(it) }
        val choice = poll.getInt("choice")
        val local = repo.server.isEmpty()
        screen(poll.getString("question"))
        val codeView = label("Код   $code" + if (local) "" else "     Поделиться", 17, purple, true)
        codeView.background = box(lilac)
        codeView.setPadding(dp(16), dp(14), dp(16), dp(14))
        if (!local) codeView.setOnClickListener {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Votum: ${poll.getString("question")}\nКод: $code\nСервер: ${repo.server}")
            }, "Отправить код"))
        }
        val showResults = results || choice >= 0
        label(if (showResults) "Результаты   ·   Голосов: $total" else "Выберите один вариант", 16, muted)
        for (i in 0 until options.length()) {
            val name = options.getString(i)
            if (showResults) {
                val n = counts.getInt(i)
                val percent = if (total == 0) 0 else (n * 100.0 / total).roundToInt()
                label((if (choice == i) "✓  " else "") + "$name   ·   $percent% ($n)", 17, ink, true)
                add(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    progress = percent
                }, 4)
            } else {
                button(name) { send("vote", JSONObject().put("code", code).put("index", i), true) }
            }
        }
        if (!showResults) button("Посмотреть результаты", true) { showPoll(poll, true) }
        else {
            if (local || choice < 0) {
                button(if (local) "Следующий участник" else "Проголосовать", true) { open(code) }
            }
            if (!local) button("Обновить результаты", true) { open(code, true) }
            button("На главную") { home() }
        }
    }
}
