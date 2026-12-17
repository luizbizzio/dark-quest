package com.luizbizzio.darkquest

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private object Palette {
        const val BACKGROUND = "#0B0D12"
        const val SURFACE = "#151922"
        const val SURFACE_HIGH = "#1D2230"
        const val TEXT = "#EEF1F6"
        const val MUTED = "#9AA3B2"
        const val FAINT = "#5F6878"
        const val ACCENT = "#F4B860"
        const val ON_ACCENT = "#1A1206"
    }

    private lateinit var status: TextView
    private val statusDot = GradientDrawable().apply { shape = GradientDrawable.OVAL }
    private var shown = ""
    private lateinit var progress: ProgressBar
    private lateinit var message: TextView
    private lateinit var setup: LinearLayout
    private lateinit var code: EditText
    private lateinit var primary: Button
    private lateinit var timer: Button
    private val handler = Handler(Looper.getMainLooper())
    private var busy = false
    private var ready = false
    private var resumed = false
    private var connectionError = ""
    private var retryAt = 0L
    private val prefs get() = LocalAdb.connectionPrefs(this)
    private val authorized get() = prefs.getBoolean("authorized", false)
    private val update = object : Runnable {
        override fun run() {
            refresh()
            if (resumed && !busy && !ready && !AudioSessionService.running && authorized &&
                code.text.isEmpty() && SystemClock.elapsedRealtime() >= retryAt) connect()
            handler.postDelayed(this, 500L)
        }
    }

    private fun dp(n: Int) = (n * resources.displayMetrics.density + 0.5f).toInt()
    private fun color(s: String) = Color.parseColor(s)
    private fun rounded(fill: String, radius: Int) = GradientDrawable().apply {
        setColor(color(fill)); cornerRadius = dp(radius).toFloat()
    }
    private fun text(s: String, size: Float, tint: String = Palette.TEXT, bold: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(color(tint)); gravity = Gravity.CENTER
            if (bold) setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            setPadding(0, dp(4), 0, dp(4))
        }
    private fun add(parent: LinearLayout, view: View, top: Int = 0, bottom: Int = 0) {
        parent.addView(view, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(top); bottomMargin = dp(bottom)
        })
    }
    private fun button(parent: LinearLayout, label: Int, main: Boolean = false, click: () -> Unit): Button =
        Button(this).apply {
            setText(label); isAllCaps = false; textSize = if (main) 19f else 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            minHeight = dp(if (main) 64 else 50); stateListAnimator = null
            setTextColor(color(if (main) Palette.ON_ACCENT else Palette.TEXT))
            background = rounded(if (main) Palette.ACCENT else Palette.SURFACE_HIGH, if (main) 20 else 14)
            setOnClickListener { click() }
            add(parent, this, 8, 2)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Quest panels are wide and short: two columns when there is room, content width capped otherwise.
        val widthDp = resources.configuration.screenWidthDp
        val wide = widthDp >= 760
        val columnWidth = if (wide) 440 else minOf(widthDp - 48, 520)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            // Top padding keeps content clear of the corner pills when the page scrolls.
            setPadding(dp(24), dp(64), dp(24), dp(24)); setBackgroundColor(color(Palette.BACKGROUND))
        }
        val frame = FrameLayout(this).apply { setBackgroundColor(color(Palette.BACKGROUND)) }
        frame.addView(ScrollView(this).apply { isFillViewport = true; addView(page) }, FrameLayout.LayoutParams(-1, -1))
        frame.addView(pill(R.drawable.ic_globe, Language.label(this), getString(R.string.language_title)) { chooseLanguage() },
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply { topMargin = dp(16); leftMargin = dp(16) })
        frame.addView(pill(R.drawable.ic_github, getString(R.string.github), getString(R.string.github)) {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REPOSITORY))) }.onFailure { show(REPOSITORY) }
        }, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { topMargin = dp(16); rightMargin = dp(16) })
        setContentView(frame)
        val columns = LinearLayout(this).apply {
            orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        page.addView(columns, LinearLayout.LayoutParams(-2, -2))
        val main = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        columns.addView(main, LinearLayout.LayoutParams(dp(columnWidth), -2))

        // Brand: eclipse mark, wordmark, tagline.
        main.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_mark); contentDescription = getString(R.string.app_name)
        }, LinearLayout.LayoutParams(dp(72), dp(72)).apply { bottomMargin = dp(10) })
        add(main, text(getString(R.string.app_name), 34f, bold = true).apply { letterSpacing = -0.01f })
        add(main, text(getString(R.string.tagline), 16f, Palette.MUTED), 0, 20)

        // Status chip: dot + label.
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = rounded(Palette.SURFACE, 999); setPadding(dp(14), dp(7), dp(16), dp(7))
        }
        chip.addView(View(this).apply { background = statusDot }, LinearLayout.LayoutParams(dp(8), dp(8)).apply { rightMargin = dp(8) })
        status = TextView(this).apply {
            textSize = 13f; setTextColor(color(Palette.TEXT)); letterSpacing = 0.04f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        chip.addView(status)
        main.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(10) })
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true; indeterminateTintList = ColorStateList.valueOf(color(Palette.ACCENT))
            visibility = View.INVISIBLE
        }
        main.addView(progress, LinearLayout.LayoutParams(-1, dp(6)).apply { bottomMargin = dp(2) })

        primary = button(main, R.string.action_off, true) {
            if (AudioSessionService.running) {
                startService(Intent(this, AudioSessionService::class.java).setAction(AudioSessionService.ACTION_STOP))
            } else if (ready && !busy) {
                try {
                    startForegroundService(Intent(this, AudioSessionService::class.java).setAction(AudioSessionService.ACTION_START))
                    primary.isEnabled = false
                } catch (e: Exception) { show(getString(R.string.start_failed)) }
            }
        }
        timer = button(main, R.string.timer_title) { chooseTimer() }
        timer.text = getString(R.string.timer_label, DisplayDelay.label(this))
        message = text("", 14f, Palette.MUTED).apply { setLineSpacing(0f, 1.15f) }
        add(main, message, 12, 8)

        // Footer: version, author, diagnostics (only needed when something goes wrong).
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()
        add(main, text(getString(R.string.version_fmt, version) + "  ·  " + getString(R.string.by_author), 12f, Palette.FAINT), 14)
        add(main, text(getString(R.string.copy_diagnostics), 12f, Palette.MUTED).apply {
            paintFlags = paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
            setPadding(0, dp(6), 0, dp(6))
            setOnClickListener {
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("DarkQuest diagnostics", SessionLog.report(this@MainActivity)))
                show(getString(R.string.diagnostics_copied))
            }
        })

        setup = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = rounded(Palette.SURFACE, 22)
            setPadding(dp(20), dp(16), dp(20), dp(20))
        }
        if (wide) {
            columns.addView(setup, LinearLayout.LayoutParams(dp(440), -2).apply { leftMargin = dp(28) })
        } else {
            // Narrow layout: pairing steps sit above the main button, where the first-time user needs them.
            main.addView(setup, main.indexOfChild(primary), LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(8); bottomMargin = dp(8)
            })
        }
        add(setup, text(getString(R.string.setup_title), 20f, bold = true).apply { gravity = Gravity.START })
        add(setup, text(getString(R.string.setup_body), 14f, Palette.MUTED).apply {
            gravity = Gravity.START; setLineSpacing(0f, 1.2f)
        }, 2, 4)
        button(setup, R.string.open_dev) {
            if (!SystemSettings.wifiConnected(this)) {
                show(getString(R.string.msg_no_wifi))
                SystemSettings.openWifi(this)
            } else if (!SystemSettings.developerOptionsOn(this)) {
                // Developer options stay hidden until Build number is tapped 7 times in Android Settings > About.
                SessionLog.add(this, "Developer options are off.")
                SystemSettings.openAndroidSettings(this)
                show(getString(R.string.dev_about))
            } else if (!SystemSettings.openWirelessDebugging(this)) {
                show(getString(R.string.dev_unavailable))
            }
        }
        code = EditText(this).apply {
            setHint(R.string.pair_hint); setHintTextColor(color(Palette.FAINT)); setTextColor(color(Palette.TEXT))
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setSingleLine(true); isSaveEnabled = false; gravity = Gravity.CENTER; textSize = 22f
            letterSpacing = 0.2f; backgroundTintList = ColorStateList.valueOf(color(Palette.ACCENT))
        }
        // Pairing starts by itself on the sixth digit: no extra button.
        code.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (s?.length == 6 && !busy && !AudioSessionService.running) pairDevice()
            }
        })
        add(setup, code, 8)
        refresh()
    }

    /** Corner pill: icon + label (language on the left, GitHub on the right). */
    private fun pill(icon: Int, label: String, description: String, click: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        background = rounded(Palette.SURFACE, 999); setPadding(dp(12), dp(8), dp(14), dp(8))
        isClickable = true; isFocusable = true; contentDescription = description
        addView(ImageView(this@MainActivity).apply {
            setImageResource(icon); setColorFilter(color(Palette.TEXT))
        }, LinearLayout.LayoutParams(dp(18), dp(18)).apply { rightMargin = dp(8) })
        addView(TextView(this@MainActivity).apply {
            text = label; textSize = 13f; setTextColor(color(Palette.TEXT))
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        setOnClickListener { click() }
    }

    /** Automatic (headset language) first, then every Quest language in its own name. */
    private fun chooseLanguage() {
        if (busy || AudioSessionService.running) return  // recreating mid-operation would drop its progress
        val tags = listOf("") + Language.supported.map { it.first }
        val names = listOf(getString(R.string.language_auto)) + Language.supported.map { it.second }
        AlertDialog.Builder(this).setTitle(R.string.language_title)
            .setSingleChoiceItems(names.toTypedArray(), tags.indexOf(Language.current(this)).coerceAtLeast(0)) { dialog, which ->
                dialog.dismiss()
                if (tags[which] != Language.current(this)) { Language.set(this, tags[which]); recreate() }
            }.show()
    }

    /** Off or a fixed duration; applies to the next audio-only session. */
    private fun chooseTimer() {
        if (busy || AudioSessionService.running) return
        val options = DisplayDelay.options
        AlertDialog.Builder(this).setTitle(R.string.timer_title)
            .setSingleChoiceItems(options.map { DisplayDelay.label(this, it) }.toTypedArray(),
                options.indexOf(DisplayDelay.minutes(this)).coerceAtLeast(0)) { dialog, which ->
                dialog.dismiss()
                DisplayDelay.set(this, options[which])
                timer.text = getString(R.string.timer_label, DisplayDelay.label(this))
            }.show()
    }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Language.wrap(base))

    private fun connect() {
        if (busy || AudioSessionService.running) return
        if (authorized && LocalAdb.hasRestorePermission(this)) {
            // DarkQuest can turn wireless debugging on when needed; nothing to verify now.
            ready = true; connectionError = ""; refresh(); return
        }
        ready = false
        work {
            val adb = LocalAdb.get(this)
            try { adb.connectAuto(this) } finally { runCatching { adb.disconnect() } }
        }
    }

    private fun pairDevice() {
        val pin = code.text.toString()
        if (!pin.matches(Regex("[0-9]{6}"))) { show(getString(R.string.enter_code)); return }
        ready = false
        work {
            val adb = LocalAdb.get(this)
            try {
                adb.pairAuto(this, pin)
                handler.post { code.setText("") }
                adb.connectAuto(this)
            } finally { runCatching { adb.disconnect() } }
        }
    }

    private fun work(block: () -> Unit) {
        if (busy || AudioSessionService.running) return
        busy = true; connectionError = ""; refresh()
        LocalAdb.worker.execute {
            val error = try { block(); null } catch (e: Exception) {
                SessionLog.add(this, "Connection failed: ${e.javaClass.simpleName}: ${e.message.orEmpty().take(160)}")
                e.message ?: getString(R.string.err_connection)
            } finally { Progress.phase = 0 }
            handler.post {
                if (error == null) AudioSessionService.clearError()
                ready = error == null; connectionError = error.orEmpty().take(200); busy = false
                retryAt = SystemClock.elapsedRealtime() + 20_000L
                if (!isDestroyed) refresh()
            }
        }
    }

    /** Called every 500 ms: compute the state, and touch the views only when it changed. */
    private fun refresh() {
        val active = AudioSessionService.running
        // A revoked pairing (detected by any operation) sends the user back to setup.
        if (ready && !authorized) ready = false
        val idle = !busy && !active
        val waiting = active && AudioSessionService.waiting
        val changing = active && AudioSessionService.activeSince == 0L && !waiting
        val phase = Progress.phase
        val wifi = SystemSettings.wifiConnected(this)
        val statusText = getString(when {
            waiting -> R.string.status_scheduled
            active && !changing -> R.string.status_audio_only
            active -> R.string.status_changing
            busy -> R.string.status_connecting
            ready && !wifi -> R.string.status_no_wifi
            ready -> R.string.status_ready
            else -> R.string.status_setup
        })
        val dot = when {
            active || busy -> Palette.ACCENT
            ready && wifi -> "#7FD69A"
            else -> Palette.FAINT
        }
        progress.visibility = if (busy || changing || phase != 0) View.VISIBLE else View.INVISIBLE
        primary.setText(if (waiting) R.string.action_cancel else if (active) R.string.action_on else R.string.action_off)
        primary.isEnabled = active || (idle && ready && wifi)
        primary.alpha = if (primary.isEnabled) 1f else .35f
        setup.visibility = if (!ready && !active && !busy) View.VISIBLE else View.GONE
        code.isEnabled = idle
        timer.isEnabled = idle
        timer.alpha = if (idle) 1f else .35f
        val messageText = when {
            (busy || changing) && phase != 0 -> getString(phase)
            waiting -> AudioSessionService.timerText(this)
            active && !changing -> getString(R.string.msg_active)
            AudioSessionService.lastError != null && !changing -> AudioSessionService.lastError.orEmpty()
            busy -> getString(R.string.msg_busy)
            changing -> getString(R.string.phase_connecting)
            ready && !wifi -> getString(R.string.msg_no_wifi)
            ready -> getString(R.string.msg_ready) +
                if (LocalAdb.hasRestorePermission(this)) "" else "\n\n" + getString(R.string.reconnect_denied)
            connectionError.isNotBlank() -> connectionError
            !wifi -> getString(R.string.msg_no_wifi)
            !SystemSettings.developerOptionsOn(this) -> getString(R.string.dev_about)
            else -> getString(R.string.msg_need_setup)
        }
        val key = "$statusText|$dot|$messageText|$active|$busy|$ready|$wifi|$changing|$phase"
        if (key == shown) return
        shown = key
        status.text = statusText; statusDot.setColor(color(dot)); message.text = messageText
    }

    private fun show(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    override fun onResume() {
        super.onResume(); resumed = true
        if (!AudioSessionService.running && authorized && code.text.isEmpty()) connect()
        handler.removeCallbacks(update); handler.post(update)
    }
    override fun onPause() { resumed = false; handler.removeCallbacks(update); super.onPause() }
    override fun onDestroy() { handler.removeCallbacks(update); super.onDestroy() }

    private companion object {
        const val REPOSITORY = "https://github.com/luizbizzio/dark-quest"
    }
}
