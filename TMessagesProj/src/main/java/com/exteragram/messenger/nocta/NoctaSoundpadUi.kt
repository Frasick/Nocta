/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta

import android.annotation.SuppressLint
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.SeekBar
import android.widget.TextView
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.FileLog
import java.io.File
import java.util.Locale

/**
 * Floating panel shown while a voice message is recorded: the sound list on top and a tiny player
 * (play/pause, previous and next sound, seek bar) below it.
 */
object NoctaSoundpadUi {

    private const val BG = 0xF2141A2E.toInt()
    private const val CHIP = 0xFF232B4A.toInt()
    private const val CHIP_ACTIVE = 0xFF7E6BFF.toInt()
    private const val TEXT = 0xFFFFFFFF.toInt()
    private const val TEXT_DIM = 0xB3FFFFFF.toInt()

    private val handler = Handler(Looper.getMainLooper())
    private var popup: PopupWindow? = null
    private var listLayout: LinearLayout? = null
    private var playButton: TextView? = null
    private var seekBar: SeekBar? = null
    private var timeView: TextView? = null
    private var seeking = false

    private val ticker = object : Runnable {
        override fun run() {
            updatePlayer()
            handler.postDelayed(this, 250)
        }
    }

    fun show() {
        AndroidUtilities.runOnUIThread {
            try {
                if (popup != null) {
                    refreshList()
                    return@runOnUIThread
                }
                val activity = AndroidUtilities.getActivity() ?: return@runOnUIThread
                val content = build(activity)
                val window = PopupWindow(content, AndroidUtilities.dp(320f), ViewGroup.LayoutParams.WRAP_CONTENT, false)
                window.isOutsideTouchable = false
                window.setBackgroundDrawable(null)
                window.showAtLocation(activity.window.decorView, Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL, 0, AndroidUtilities.dp(150f))
                popup = window
                refreshList()
                handler.post(ticker)
            } catch (t: Throwable) {
                FileLog.e(t)
            }
        }
    }

    fun hide() {
        AndroidUtilities.runOnUIThread {
            handler.removeCallbacks(ticker)
            try {
                popup?.dismiss()
            } catch (t: Throwable) {
                FileLog.e(t)
            }
            popup = null
            listLayout = null
            playButton = null
            seekBar = null
            timeView = null
        }
    }

    private fun rounded(color: Int, radius: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = AndroidUtilities.dp(radius).toFloat()
            setColor(color)
        }
    }

    @SuppressLint("SetTextI18n")
    private fun build(activity: android.app.Activity): View {
        val root = LinearLayout(activity)
        root.orientation = LinearLayout.VERTICAL
        root.background = rounded(BG, 18f)
        root.setPadding(AndroidUtilities.dp(12f), AndroidUtilities.dp(10f), AndroidUtilities.dp(12f), AndroidUtilities.dp(10f))

        val titleRow = LinearLayout(activity)
        titleRow.orientation = LinearLayout.HORIZONTAL
        titleRow.gravity = Gravity.CENTER_VERTICAL

        val title = TextView(activity)
        title.text = "Саундпад"
        title.setTextColor(TEXT)
        title.textSize = 15f
        title.setTypeface(AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM))
        titleRow.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val close = chip(activity, "✕")
        close.setOnClickListener {
            NoctaSoundpad.stop()
            refreshList()
            updatePlayer()
        }
        titleRow.addView(close)
        root.addView(titleRow)

        val scroll = HorizontalScrollView(activity)
        scroll.isHorizontalScrollBarEnabled = false
        val list = LinearLayout(activity)
        list.orientation = LinearLayout.HORIZONTAL
        scroll.addView(list)
        val scrollParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        scrollParams.topMargin = AndroidUtilities.dp(8f)
        root.addView(scroll, scrollParams)
        listLayout = list

        val playerRow = LinearLayout(activity)
        playerRow.orientation = LinearLayout.HORIZONTAL
        playerRow.gravity = Gravity.CENTER_VERTICAL
        val playerParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        playerParams.topMargin = AndroidUtilities.dp(8f)
        root.addView(playerRow, playerParams)

        val prev = chip(activity, "⏮")
        prev.setOnClickListener {
            if (!NoctaSoundpad.step(false)) showEmpty()
            refreshList()
            updatePlayer()
        }
        playerRow.addView(prev)

        val play = chip(activity, "▶")
        play.setOnClickListener {
            if (NoctaSoundpad.label() == null) {
                val first = NoctaSoundpad.list().firstOrNull()
                if (first != null) NoctaSoundpad.play(first) else showEmpty()
            } else {
                NoctaSoundpad.togglePause()
            }
            updatePlayer()
        }
        val playParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        playParams.leftMargin = AndroidUtilities.dp(6f)
        playerRow.addView(play, playParams)
        playButton = play

        val next = chip(activity, "⏭")
        next.setOnClickListener {
            if (!NoctaSoundpad.step(true)) showEmpty()
            refreshList()
            updatePlayer()
        }
        val nextParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        nextParams.leftMargin = AndroidUtilities.dp(6f)
        playerRow.addView(next, nextParams)

        val seek = SeekBar(activity)
        val seekParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        seekParams.leftMargin = AndroidUtilities.dp(8f)
        seek.max = 1000
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) seeking = true
            }

            override fun onStartTrackingTouch(bar: SeekBar) {
                seeking = true
            }

            override fun onStopTrackingTouch(bar: SeekBar) {
                val duration = NoctaSoundpad.durationMs()
                if (duration > 0) {
                    NoctaSoundpad.seekTo(duration * bar.progress / 1000)
                }
                seeking = false
                updatePlayer()
            }
        })
        playerRow.addView(seek, seekParams)
        seekBar = seek

        val time = TextView(activity)
        time.setTextColor(TEXT_DIM)
        time.textSize = 11f
        time.text = "0:00"
        val timeParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        timeParams.leftMargin = AndroidUtilities.dp(8f)
        playerRow.addView(time, timeParams)
        timeView = time

        return root
    }

    private fun chip(activity: android.app.Activity, text: String): TextView {
        val view = TextView(activity)
        view.text = text
        view.setTextColor(TEXT)
        view.textSize = 13f
        view.setPadding(AndroidUtilities.dp(10f), AndroidUtilities.dp(6f), AndroidUtilities.dp(10f), AndroidUtilities.dp(6f))
        view.background = rounded(CHIP, 10f)
        return view
    }

    private fun showEmpty() {
        val activity = AndroidUtilities.getActivity() ?: return
        try {
            android.widget.Toast.makeText(activity, "Папка Soundpad пуста: " + NoctaSoundpad.folder().absolutePath, android.widget.Toast.LENGTH_LONG).show()
        } catch (t: Throwable) {
            FileLog.e(t)
        }
    }

    private fun refreshList() {
        val list = listLayout ?: return
        list.removeAllViews()
        val files = NoctaSoundpad.list()
        if (files.isEmpty()) {
            val empty = TextView(list.context)
            empty.text = "Нет звуков: " + NoctaSoundpad.folder().absolutePath
            empty.setTextColor(TEXT_DIM)
            empty.textSize = 11f
            list.addView(empty)
            return
        }
        for (file in files) {
            list.addView(soundChip(file))
        }
    }

    private fun soundChip(file: File): TextView {
        val view = TextView(listLayout?.context ?: return TextView(AndroidUtilities.getActivity()))
        view.text = NoctaSoundpad.name(file)
        view.setTextColor(TEXT)
        view.textSize = 12f
        view.setPadding(AndroidUtilities.dp(10f), AndroidUtilities.dp(6f), AndroidUtilities.dp(10f), AndroidUtilities.dp(6f))
        view.background = rounded(if (NoctaSoundpad.label() == NoctaSoundpad.name(file)) CHIP_ACTIVE else CHIP, 10f)
        view.setOnClickListener {
            val name = NoctaSoundpad.name(file)
            if (NoctaSoundpad.label() == name && NoctaSoundpad.isPlaying()) {
                NoctaSoundpad.stop()
            } else {
                NoctaSoundpad.play(file)
            }
            refreshList()
            updatePlayer()
        }
        view.setOnLongClickListener {
            NoctaSoundpad.setLooping(!NoctaSoundpad.isLooping())
            true
        }
        val params = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.rightMargin = AndroidUtilities.dp(6f)
        view.layoutParams = params
        return view
    }

    private fun updatePlayer() {
        val play = playButton ?: return
        play.text = if (NoctaSoundpad.isPlaying()) "⏸" else "▶"
        val duration = NoctaSoundpad.durationMs()
        val position = NoctaSoundpad.positionMs()
        seekBar?.let { bar ->
            if (!seeking) {
                bar.progress = if (duration > 0) (position * 1000 / duration).coerceIn(0, 1000) else 0
            }
        }
        timeView?.text = String.format(Locale.US, "%d:%02d", position / 1000 / 60, position / 1000 % 60)
    }
}
