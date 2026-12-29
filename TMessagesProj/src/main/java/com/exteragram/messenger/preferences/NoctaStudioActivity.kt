/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences

import com.exteragram.messenger.nocta.NoctaTheme

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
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
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.SharedConfig
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.io.File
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
        PRESETS,
        FONT,
        FONT_RESET,
        PRESET_MIDNIGHT,
        PRESET_OBSIDIAN,
        PRESET_MOONLIGHT,
        PRESET_AMOLED,
        PRESET_CYBER,
        HEADER_OPACITY,
        HEADER_BLUR,
        COMPOSER_OPACITY,
        COMPOSER_BLUR,
        INCOMING_GRADIENT,
        OUTGOING_GRADIENT,
        FAB_STYLE;

        val id: Int = ordinal + 1
    }

    override fun getTitle(): String = getString(R.string.NoctaStudio)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.NoctaStudioBubbles)))
        items.add(
            uButton(
                StudioItem.RADIUS,
                getString(R.string.NoctaBubbleRadius),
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
        items.add(uButton(StudioItem.SAVE_PRESET, getString(R.string.NoctaPresetSave), linkAlias = "noctaPresetSave"))
        items.add(
            uButton(
                StudioItem.PRESETS,
                getString(R.string.NoctaPresets),
                value = if (presets > 0) presets.toString() else getString(R.string.NoctaPresetEmpty),
                linkAlias = "noctaPresets"
            )
        )
        items.add(UItem.asShadow(getString(R.string.NoctaPresetInfo)))

        items.add(UItem.asHeader(getString(R.string.NoctaFonts)))
        items.add(
            uButton(
                StudioItem.FONT,
                getString(R.string.NoctaFontPick),
                value = customFontName() ?: getString(R.string.NoctaFontBuiltIn),
                linkAlias = "noctaFont"
            )
        )
        items.add(UItem.asShadow(getString(R.string.NoctaFontInfo)))
        if (customFontName() != null) {
            items.add(uButton(StudioItem.FONT_RESET, getString(R.string.NoctaFontReset), linkAlias = "noctaFontReset"))
        }

        items.add(UItem.asHeader("Встроенные темы Nocta"))
        items.add(uButton(StudioItem.PRESET_MIDNIGHT, "Midnight", value = if (NoctaTheme.isBuiltInPresetSelected(0)) "✓" else "", linkAlias = "noctaPresetMidnight"))
        items.add(uButton(StudioItem.PRESET_OBSIDIAN, "Obsidian Neon", value = if (NoctaTheme.isBuiltInPresetSelected(1)) "✓" else "", linkAlias = "noctaPresetObsidian"))
        items.add(uButton(StudioItem.PRESET_MOONLIGHT, "Moonlight Glass", value = if (NoctaTheme.isBuiltInPresetSelected(2)) "✓" else "", linkAlias = "noctaPresetMoonlight"))
        items.add(uButton(StudioItem.PRESET_AMOLED, "AMOLED Pure", value = if (NoctaTheme.isBuiltInPresetSelected(3)) "✓" else "", linkAlias = "noctaPresetAmoled"))
        items.add(uButton(StudioItem.PRESET_CYBER, "Cyber Purple", value = if (NoctaTheme.isBuiltInPresetSelected(4)) "✓" else "", linkAlias = "noctaPresetCyber"))
        items.add(UItem.asShadow("Пресет применяется одним нажатием."))
        items.add(UItem.asHeader("Прозрачность и стекло"))
        items.add(uButton(StudioItem.HEADER_OPACITY, "Прозрачность шапки", value = "${NoctaTheme.headerOpacity()}%", linkAlias = "noctaHeaderOpacity"))
        items.add(uButton(StudioItem.HEADER_BLUR, "Размытие шапки", value = "${NoctaTheme.headerBlur()} dp", linkAlias = "noctaHeaderBlur"))
        items.add(uButton(StudioItem.COMPOSER_OPACITY, "Прозрачность панели ввода", value = "${NoctaTheme.composerOpacity()}%", linkAlias = "noctaComposerOpacity"))
        items.add(uButton(StudioItem.COMPOSER_BLUR, "Размытие панели ввода", value = "${NoctaTheme.composerBlur()} dp", linkAlias = "noctaComposerBlur"))
        items.add(UItem.asHeader("Пузыри сообщений"))
        items.add(uButton(StudioItem.INCOMING_GRADIENT, "Градиент входящих", value = NoctaTheme.INCOMING_GRADIENT_NAMES[NoctaTheme.incomingGradientIndex()], linkAlias = "noctaIncomingGradient"))
        items.add(uButton(StudioItem.OUTGOING_GRADIENT, "Градиент исходящих", value = NoctaTheme.OUTGOING_GRADIENT_NAMES[NoctaTheme.outgoingGradientIndex()], linkAlias = "noctaOutgoingGradient"))
        items.add(uButton(StudioItem.FAB_STYLE, "Стиль плавающей кнопки", value = NoctaTheme.FAB_STYLE_NAMES[NoctaTheme.fabStyle()], linkAlias = "noctaFabStyle"))

        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > StudioItem.entries.size) return
        when (StudioItem.entries[item.id - 1]) {
            StudioItem.PRESET_MIDNIGHT -> applyBuiltInTheme(0)
            StudioItem.PRESET_OBSIDIAN -> applyBuiltInTheme(1)
            StudioItem.PRESET_MOONLIGHT -> applyBuiltInTheme(2)
            StudioItem.PRESET_AMOLED -> applyBuiltInTheme(3)
            StudioItem.PRESET_CYBER -> applyBuiltInTheme(4)
            StudioItem.HEADER_OPACITY -> showStudioPicker("Прозрачность шапки", intArrayOf(100, 90, 80, 70, 60, 50).map { "$it%" }.toTypedArray(), NoctaTheme.headerOpacity()) { NoctaTheme.setHeaderOpacity(intArrayOf(100, 90, 80, 70, 60, 50)[it]); refreshChats() }
            StudioItem.HEADER_BLUR -> showStudioPicker("Размытие шапки", intArrayOf(0, 4, 8, 12, 16, 20, 24, 32).map { "$it dp" }.toTypedArray(), NoctaTheme.headerBlur()) { NoctaTheme.setHeaderBlur(intArrayOf(0, 4, 8, 12, 16, 20, 24, 32)[it]); refreshChats() }
            StudioItem.COMPOSER_OPACITY -> showStudioPicker("Прозрачность панели ввода", intArrayOf(100, 90, 80, 70, 60, 50).map { "$it%" }.toTypedArray(), NoctaTheme.composerOpacity()) { NoctaTheme.setComposerOpacity(intArrayOf(100, 90, 80, 70, 60, 50)[it]); refreshChats() }
            StudioItem.COMPOSER_BLUR -> showStudioPicker("Размытие панели ввода", intArrayOf(0, 4, 8, 12, 16, 20, 24, 32).map { "$it dp" }.toTypedArray(), NoctaTheme.composerBlur()) { NoctaTheme.setComposerBlur(intArrayOf(0, 4, 8, 12, 16, 20, 24, 32)[it]); refreshChats() }
            StudioItem.INCOMING_GRADIENT -> showStudioPicker("Градиент входящих", NoctaTheme.INCOMING_GRADIENT_NAMES, NoctaTheme.incomingGradientIndex()) { NoctaTheme.setIncomingGradient(it); refreshChats() }
            StudioItem.OUTGOING_GRADIENT -> showStudioPicker("Градиент исходящих", NoctaTheme.OUTGOING_GRADIENT_NAMES, NoctaTheme.outgoingGradientIndex()) { NoctaTheme.setOutgoingGradient(it); refreshChats() }
            StudioItem.FAB_STYLE -> showStudioPicker("Стиль FAB", NoctaTheme.FAB_STYLE_NAMES, NoctaTheme.fabStyle()) { NoctaTheme.setFabStyle(it); refreshChats() }
            StudioItem.RADIUS -> showRadiusDialog()
            StudioItem.TAIL -> {
                toggleBooleanSettingAndRefresh(item) { removeMessageTail = !it }
                refreshChats()
            }
            StudioItem.SAVE_PRESET -> showPresetNameDialog()
            StudioItem.PRESETS -> showPresetsDialog()
            StudioItem.FONT -> pickFont()
            StudioItem.FONT_RESET -> resetFont()
        }
    }

    private fun customFontName(): String? = studioPrefs().getString("font_name", null)

    private fun pickFont() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try {
            startActivityForResult(intent, REQUEST_FONT)
        } catch (t: Throwable) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.NoctaFontFailed)).show()
        }
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_FONT && resultCode == Activity.RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                applyFont(uri)
            }
            return
        }
        super.onActivityResultFragment(requestCode, resultCode, data)
    }

    private fun applyFont(uri: Uri) {
        val appContext = ApplicationLoader.applicationContext
        val dir = File(appContext.filesDir, "nocta")
        dir.mkdirs()
        val dest = File(dir, "custom_font")
        val copied = try {
            val input = appContext.contentResolver.openInputStream(uri)
            if (input == null) {
                false
            } else {
                input.use { ins -> dest.outputStream().use { out -> ins.copyTo(out) } }
                true
            }
        } catch (t: Throwable) {
            false
        }
        if (!copied || dest.length() == 0L) {
            dest.delete()
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.NoctaFontFailed)).show()
            return
        }
        studioPrefs().edit()
            .putString("font_path", dest.absolutePath)
            .putString("font_name", fontName(uri))
            .apply()
        refreshTypefaces()
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.NoctaFontApplied)).show()
    }

    private fun resetFont() {
        studioPrefs().edit().remove("font_path").remove("font_name").apply()
        File(ApplicationLoader.applicationContext.filesDir, "nocta/custom_font").delete()
        refreshTypefaces()
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.NoctaFontResetDone)).show()
    }

    private fun refreshTypefaces() {
        AndroidUtilities.clearNoctaTypeface()
        AndroidUtilities.clearTypefaceCache()
        listView.adapter?.update(true)
    }

    private fun fontName(uri: Uri): String {
        var name: String? = null
        try {
            ApplicationLoader.applicationContext.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst() && cursor.columnCount > 0) {
                        name = cursor.getString(0)
                    }
                }
        } catch (t: Throwable) {
        }
        return name ?: uri.lastPathSegment ?: getString(R.string.NoctaFonts)
    }

    private fun setBubbleRadius(value: Int) {
        SharedConfig.bubbleRadius = value
        // Telegram reads this one at start from mainconfig; SharedConfig.getPreferences() is another file
        MessagesController.getGlobalMainSettings().edit().putInt("bubbleRadius", value).apply()
    }

    /** Open chats keep the bubble they drew with, so ask every account to repaint. */
    private fun refreshChats() {
        for (account in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            if (UserConfig.getInstance(account).isClientActivated) {
                NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.reloadInterface)
            }
        }
        listView.adapter?.update(true)
    }

    private fun applyBubbleRadius(value: Int) {
        if (SharedConfig.bubbleRadius == value) {
            return
        }
        setBubbleRadius(value)
        refreshChats()
    }

    private fun applyBuiltInTheme(index: Int) {
        NoctaTheme.applyBuiltInPreset(index)
        refreshChats()
    }

    private fun showStudioPicker(
        title: String,
        labels: Array<String>,
        current: Int,
        onPick: (Int) -> Unit
    ) {
        val currentContext = context ?: return
        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle(title)
        val marked = Array(labels.size) { i ->
            if (i == current) "✓ " + labels[i] else labels[i]
        }
        builder.setItems(marked) { dialog, which ->
            onPick(which)
            dialog.dismiss()
        }
        builder.setNegativeButton(getString(R.string.Cancel), null)
        showDialog(builder.create())
    }

    private fun showRadiusDialog() {
        val currentContext = context ?: return
        val values = intArrayOf(0, 4, 8, 12, 17, 20, 24, 28)
        val labels = Array(values.size) { values[it].toString() + " dp" }
        val preview = BubblePreview(currentContext, resourceProvider)
        val container = FrameLayout(currentContext)
        container.addView(preview, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 118f))

        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle(getString(R.string.NoctaBubbleRadius))
        builder.setView(container)
        builder.setItems(labels) { dialog, which ->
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
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.NoctaPresetEmpty)).show()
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
            listView.adapter?.update(true)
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
        listView.adapter?.update(true)
        BulletinFactory.of(this).createSimpleBulletin(getString(R.string.NoctaPresetSaved), preset.optString("name")).show()
    }

    private fun applyPreset(preset: JSONObject?) {
        if (preset == null) return
        setBubbleRadius(preset.optInt("radius", SharedConfig.bubbleRadius))
        removeMessageTail = preset.optBoolean("tail", removeMessageTail)
        avatarCorners = preset.optDouble("corners", avatarCorners.toDouble()).toFloat()
        refreshChats()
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
    private class BubblePreview(context: Context, private val provider: Theme.ResourcesProvider?) : View(context) {

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val tailPath = Path()

        override fun onDraw(canvas: Canvas) {
            val radius = AndroidUtilities.dpf2(SharedConfig.bubbleRadius.toFloat())
            val bubbleHeight = AndroidUtilities.dpf2(40f)
            val gap = AndroidUtilities.dpf2(10f)
            val side = AndroidUtilities.dpf2(18f)
            val top = AndroidUtilities.dpf2(14f)

            paint.color = Theme.getColor(Theme.key_chat_inBubble, provider)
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

            paint.color = Theme.getColor(Theme.key_chat_outBubble, provider)
            val outTop = top + bubbleHeight + gap
            val outRight = measuredWidth - side
            val outLeft = outRight - (measuredWidth - side * 2) * 0.52f
            rect.set(outLeft, outTop, outRight, outTop + bubbleHeight)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }

    private companion object {
        const val REQUEST_FONT = 4127
    }
}
