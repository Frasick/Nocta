/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.exteragram.messenger.*
import org.json.JSONArray
import org.json.JSONObject
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/**
 * Nocta Studio: the look of the app in one place. Right now it edits message bubbles and keeps
 * named presets of that look; fonts and effects are the next step.
 */
class NoctaStudioActivity : BasePreferencesActivity() {

    enum class StudioItem {
        RADIUS,
        TAIL,
        SAVE_PRESET,
        PRESETS;

        val id: Int = ordinal + 1
    }

    override fun getTitle(): String = getString(R.string.NoctaStudio)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.NoctaStudioBubbles)))
        items.add(
            uButton(
                StudioItem.RADIUS,
                getString(R.string.NoctaBubbleRadius),
                R.drawable.msg_theme,
                value = SharedConfig.bubbleRadius.toString() + " dp",
                linkAlias = "noctaBubbleRadius"
            )
        )
        items.add(UItem.asShadow(getString(R.string.NoctaBubbleRadiusInfo)))

        items.add(
            uCheck(
                StudioItem.TAIL,
                getString(R.string.NoctaBubbleTail),
                !removeMessageTail,
                linkAlias = "noctaBubbleTail"
            )
        )
        items.add(UItem.asShadow(getString(R.string.NoctaBubbleTailInfo)))

        val presets = readPresets()
        items.add(UItem.asHeader(getString(R.string.NoctaPresets)))
        items.add(uButton(StudioItem.SAVE_PRESET, getString(R.string.NoctaPresetSave), R.drawable.msg_save, linkAlias = "noctaPresetSave"))
        items.add(
            uButton(
                StudioItem.PRESETS,
                getString(R.string.NoctaPresets),
                R.drawable.menu_feature_effect,
                value = if (presets > 0) presets.toString() else getString(R.string.NoctaPresetEmpty),
                linkAlias = "noctaPresets"
            )
        )
        items.add(UItem.asShadow(getString(R.string.NoctaPresetInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > StudioItem.entries.size) return
        when (StudioItem.entries[item.id - 1]) {
            StudioItem.RADIUS -> showRadiusDialog()
            StudioItem.TAIL -> toggleBooleanSettingAndRefresh(item) { removeMessageTail = !it }
            StudioItem.SAVE_PRESET -> showPresetNameDialog()
            StudioItem.PRESETS -> showPresetsDialog()
        }
    }

    private fun applyBubbleRadius(value: Int) {
        if (SharedConfig.bubbleRadius == value) {
            return
        }
        SharedConfig.bubbleRadius = value
        SharedConfig.saveConfig()
        listView?.adapter?.update(true)
    }

    private fun showRadiusDialog() {
        val currentContext = context ?: return
        val values = intArrayOf(0, 4, 8, 12, 17, 20, 24, 28)
        val labels = Array(values.size) { values[it].toString() + " dp" }
        val preview = BubblePreview(currentContext)
        val container = FrameLayout(currentContext)
        container.addView(preview, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 118))

        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle(getString(R.string.NoctaBubbleRadius))
        builder.setView(container)
        builder.setSingleChoiceItems(labels, values.indexOf(SharedConfig.bubbleRadius).coerceAtLeast(0)) { dialog, which ->
            applyBubbleRadius(values[which])
            dialog.dismiss()
        }
        builder.setNegativeButton(getString(R.string.Cancel), null)
        showDialog(builder.create())
    }

    private fun showPresetNameDialog() {
        val currentContext = context ?: return
        val editText = EditTextBoldCursor(currentContext).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            setHintText(getString(R.string.NoctaPresetName))
            isFocusable = true
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT
            background = null
            setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourceProvider),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider),
                Theme.getColor(Theme.key_text_RedRegular, resourceProvider)
            )
            setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider))
            setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(6f))
        }
        val container = LinearLayout(currentContext).apply {
            orientation = LinearLayout.VERTICAL
            addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24f, 8f, 24f, 4f))
        }
        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle(getString(R.string.NoctaPresetSave))
        builder.makeCustomMaxHeight()
        builder.setView(container)
        builder.setWidth(AndroidUtilities.dp(292f))
        builder.setPositiveButton(getString(R.string.Done)) { dialog, _ ->
            savePreset(editText.text?.toString()?.trim().orEmpty())
            dialog.dismiss()
        }
        builder.setNegativeButton(getString(R.string.Cancel)) { dialog, _ -> dialog.dismiss() }
        val dialog = builder.create()
        dialog.setOnShowListener {
            editText.requestFocus()
            AndroidUtilities.showKeyboard(editText)
        }
        showDialog(dialog)
        editText.requestFocus()
    }

    private fun showPresetsDialog() {
        val currentContext = context ?: return
        val array = presetsArray()
        if (array.length() == 0) {
            BulletinFactory.of(this).createSimpleBulletin(getString(R.string.NoctaPresetEmpty)).show()
            return
        }
        val names = Array(array.length()) { i ->
            val preset = array.optJSONObject(i)
            val title = preset?.optString("name").orEmpty().ifEmpty { getString(R.string.NoctaPresets) }
            title + " · " + (preset?.optInt("radius", SharedConfig.bubbleRadius) ?: SharedConfig.bubbleRadius) + " dp"
        }
        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle(getString(R.string.NoctaPresets))
        builder.setItems(names) { dialog, which ->
            applyPreset(array.optJSONObject(which))
            dialog.dismiss()
        }
        builder.setNegativeButton(getString(R.string.NoctaPresetClearAll)) { dialog, _ ->
            writePresets(JSONArray())
            listView?.adapter?.update(true)
            dialog.dismiss()
        }
        builder.setPositiveButton(getString(R.string.Cancel), null)
        showDialog(builder.create())
    }

    private fun savePreset(name: String) {
        val array = presetsArray()
        val preset = JSONObject()
        preset.put("name", name.ifEmpty { getString(R.string.NoctaPresets) + " " + (array.length() + 1) })
        preset.put("radius", SharedConfig.bubbleRadius)
        preset.put("tail", removeMessageTail)
        preset.put("corners", avatarCorners.toDouble())
        array.put(preset)
        writePresets(array)
        listView?.adapter?.update(true)
        BulletinFactory.of(this).createSimpleBulletin(getString(R.string.NoctaPresetSaved), preset.optString("name")).show()
    }

    private fun applyPreset(preset: JSONObject?) {
        if (preset == null) return
        SharedConfig.bubbleRadius = preset.optInt("radius", SharedConfig.bubbleRadius)
        SharedConfig.saveConfig()
        removeMessageTail = preset.optBoolean("tail", removeMessageTail)
        avatarCorners = preset.optDouble("corners", avatarCorners.toDouble()).toFloat()
        listView?.adapter?.update(true)
        BulletinFactory.of(this).createSimpleBulletin(getString(R.string.NoctaPresetApplied), preset.optString("name")).show()
    }

    private fun studioPrefs() =
        ApplicationLoader.applicationContext.getSharedPreferences("nocta_studio", 0)

    private fun presetsArray(): JSONArray {
        val raw = studioPrefs().getString("presets", null) ?: return JSONArray()
        return try {
            JSONArray(raw)
        } catch (t: Throwable) {
            JSONArray()
        }
    }

    private fun readPresets(): Int = presetsArray().length()

    private fun writePresets(array: JSONArray) {
        studioPrefs().edit().putString("presets", array.toString()).apply()
    }

    /** Two sample bubbles, so the number in the dialog means something. */
    private class BubblePreview(context: Context) : View(context) {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val tailPath = Path()

        override fun onDraw(canvas: Canvas) {
            val radius = AndroidUtilities.dpf2(SharedConfig.bubbleRadius.toFloat())
            val bubbleHeight = AndroidUtilities.dpf2(40f)
            val gap = AndroidUtilities.dpf2(10f)
            val side = AndroidUtilities.dpf2(18f)
            val top = AndroidUtilities.dpf2(14f)

            paint.color = Theme.getColor(Theme.key_chat_inBubble, resourceProvider)
            val inLeft = side
            val inRight = side + (measuredWidth - side * 2) * 0.62f
            rect.set(inLeft, top, inRight, top + bubbleHeight)
            canvas.drawRoundRect(rect, radius, radius, paint)
            if (!removeMessageTail) {
                tailPath.reset()
                tailPath.moveTo(inLeft + radius * 0.2f + AndroidUtilities.dpf2(2f), top + bubbleHeight - AndroidUtilities.dpf2(9f))
                tailPath.lineTo(inLeft - AndroidUtilities.dpf2(5f), top + bubbleHeight + AndroidUtilities.dpf2(5f))
                tailPath.lineTo(inLeft + radius * 0.2f + AndroidUtilities.dpf2(13f), top + bubbleHeight - AndroidUtilities.dpf2(1f))
                tailPath.close()
                canvas.drawPath(tailPath, paint)
            }

            paint.color = Theme.getColor(Theme.key_chat_outBubble, resourceProvider)
            val outTop = top + bubbleHeight + gap
            val outRight = measuredWidth - side
            val outLeft = outRight - (measuredWidth - side * 2) * 0.52f
            rect.set(outLeft, outTop, outRight, outTop + bubbleHeight)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }
}
