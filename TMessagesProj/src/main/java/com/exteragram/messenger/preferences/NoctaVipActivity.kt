/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.preferences

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.exteragram.messenger.nocta.NoctaAvatarShapes
import com.exteragram.messenger.nocta.NoctaGlobal
import com.exteragram.messenger.nocta.NoctaOverlayView
import com.exteragram.messenger.nocta.NoctaProxy
import com.exteragram.messenger.nocta.NoctaRanks
import com.exteragram.messenger.nocta.NoctaTheme
import com.exteragram.messenger.vipGithubToken
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/**
 * The owner's panel: hand out badges with any text and colour. The list is
 * published to the repository, so everyone who runs Nocta sees the same badges.
 */
class NoctaVipActivity : BasePreferencesActivity() {

    enum class Action {
        ADD,
        REFRESH,
        TOKEN,
        PUBLISH,
        GLOBAL_EFFECT,
        AVATAR_SHAPE,
        PING_ALL;

        val id: Int = ordinal + 1
    }

    private val isOwner: Boolean
        get() = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId == NoctaRanks.ADMIN_ID

    override fun getTitle(): String = getString(R.string.NoctaVip)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        NoctaRanks.refreshRemote(false)
        NoctaAvatarShapes.refreshRemote(false)
        NoctaGlobal.refreshRemote(false)
        items.add(UItem.asHeader(getString(R.string.NoctaVip)))
        if (!isOwner) {
            items.add(UItem.asShadow(getString(R.string.NoctaVipOnlyAdmin)))
            return
        }
        items.add(UItem.asShadow(getString(R.string.NoctaBadgeInfo)))

        val badges = NoctaRanks.panelBadges()
        if (badges.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.NoctaBadgeEmpty)))
        } else {
            for (index in badges.indices) {
                val badge = badges[index]
                items.add(
                    uButton(
                        100 + index,
                        badge.label,
                        value = badge.userId.toString(),
                        linkAlias = "noctaBadge_" + badge.userId
                    )
                )
            }
        }

        val remoteError = NoctaRanks.remoteError()
        val remoteCountText = formatString(R.string.NoctaBadgeRemote, NoctaRanks.remoteCount().toString())
        items.add(UItem.asShadow(if (remoteError.isEmpty()) remoteCountText else remoteCountText + " (" + remoteError + ")"))
        items.add(uButton(Action.ADD, getString(R.string.NoctaBadgeAdd), linkAlias = "noctaBadgeAdd"))
        items.add(uButton(Action.REFRESH, getString(R.string.NoctaBadgeRefresh), linkAlias = "noctaBadgeRefresh"))
        items.add(uButton(Action.TOKEN, getString(R.string.NoctaVipToken), value = tokenPreview(), linkAlias = "noctaVipToken"))
        items.add(uButton(Action.PUBLISH, getString(R.string.NoctaVipPublish), linkAlias = "noctaVipPublish"))
        items.add(UItem.asShadow(getString(R.string.NoctaVipTokenInfo)))

        items.add(UItem.asHeader("Общие настройки Nocta"))
        items.add(uButton(Action.GLOBAL_EFFECT, "Эффект для всех пользователей", value = globalEffectLabel(), linkAlias = "noctaGlobalEffect"))
        items.add(uButton(Action.AVATAR_SHAPE, "Форма аватара пользователя", value = "Назначить", linkAlias = "noctaAdminAvatarShape"))
        items.add(uButton(Action.PING_ALL, "Разослать обновление всем", linkAlias = "noctaPingAll"))
        items.add(UItem.asShadow("Форм аватаров в сети: " + NoctaAvatarShapes.remoteCount() +
                " · глобальный эффект: " + globalEffectLabel()))
    }

    private fun globalEffectLabel(): String {
        val index = NoctaGlobal.effectMode()
        return if (index in NoctaTheme.EFFECT_NAMES.indices) {
            NoctaTheme.EFFECT_NAMES[index]
        } else {
            "Не задан"
        }
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (!isOwner) {
            return
        }
        if (item.id >= 100) {
            val badges = NoctaRanks.panelBadges()
            val index = item.id - 100
            if (index in badges.indices) {
                showBadgeDialog(badges[index])
            }
            return
        }
        when (Action.entries.getOrNull(item.id - 1)) {
            Action.ADD -> showBadgeDialog(null)
            Action.REFRESH -> {
                NoctaRanks.refreshRemote(true)
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, getString(R.string.NoctaBadgeRefreshing))
                    .show()
                AndroidUtilities.runOnUIThread({
                    listView.adapter?.update(true)
                }, 2500)
            }
            Action.TOKEN -> showTextDialog(getString(R.string.NoctaVipToken), vipGithubToken, false) { text ->
                vipGithubToken = text.trim()
                listView.adapter?.update(true)
            }
            Action.PUBLISH -> publish()
            Action.GLOBAL_EFFECT -> showGlobalEffectDialog()
            Action.AVATAR_SHAPE -> showAvatarShapeAssignDialog()
            Action.PING_ALL -> pingAll()
            null -> {}
        }
    }

    private fun showGlobalEffectDialog() {
        val currentContext = context ?: return
        val current = NoctaGlobal.effectMode().coerceIn(0, NoctaTheme.EFFECT_NAMES.size - 1)
        val labels = Array(NoctaTheme.EFFECT_NAMES.size) {
            if (it == current) "✓ " + NoctaTheme.EFFECT_NAMES[it] else NoctaTheme.EFFECT_NAMES[it]
        }
        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle("Эффект для всех пользователей")
        builder.setItems(labels) { dialog, which ->
            val density = NoctaTheme.effectDensity()
            val speed = NoctaTheme.effectSpeed()
            val tint = NoctaTheme.effectTintIndex()
            Thread({
                val error = NoctaProxy.sendGlobalEffect(which, density, speed, tint)
                if (error == null) {
                    NoctaProxy.pingUpdated("global")
                    NoctaGlobal.refreshRemote(true)
                }
                AndroidUtilities.runOnUIThread {
                    NoctaOverlayView.notifyChanged()
                    listView.adapter?.update(true)
                    BulletinFactory.of(this)
                        .createSimpleBulletin(R.raw.info, if (error == null) "Общий эффект обновлён" else "Не удалось: $error")
                        .show()
                }
            }, "NoctaGlobalEffectPublish").apply {
                isDaemon = true
                start()
            }
            dialog.dismiss()
        }
        builder.setNegativeButton(getString(R.string.Cancel), null)
        showDialog(builder.create())
    }

    private fun showAvatarShapeAssignDialog() {
        showTextDialog("Форма аватара пользователя", "", false) { raw ->
            val userId = raw.trim().toLongOrNull()
            if (userId == null || userId <= 0) {
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, "Неверный ID пользователя")
                    .show()
                return@showTextDialog
            }
            val currentContext = context ?: return@showTextDialog
            val builder = AlertDialog.Builder(currentContext, resourceProvider)
            builder.setTitle("Форма для пользователя " + userId)
            builder.setItems(NoctaAvatarShapes.SHAPE_NAMES) { dialog, which ->
                Thread({
                    NoctaAvatarShapes.publishShape(userId, which)
                    NoctaProxy.pingUpdated("avatars")
                    AndroidUtilities.runOnUIThread {
                        listView.adapter?.update(true)
                        BulletinFactory.of(this)
                            .createSimpleBulletin(R.raw.info, "Форма отправлена: " + NoctaAvatarShapes.SHAPE_NAMES[which])
                            .show()
                    }
                }, "NoctaAdminAvatarShape").apply {
                    isDaemon = true
                    start()
                }
                dialog.dismiss()
            }
            builder.setNegativeButton(getString(R.string.Cancel), null)
            showDialog(builder.create())
        }
    }

    private fun pingAll() {
        Thread({
            val ok = NoctaProxy.pingUpdated("all")
            AndroidUtilities.runOnUIThread {
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, if (ok) "Обновление разослано" else "Не удалось разослать")
                    .show()
            }
        }, "NoctaPingAll").apply {
            isDaemon = true
            start()
        }
    }

    private fun tokenPreview(): String {
        val token = vipGithubToken.trim()
        if (token.isEmpty()) {
            return getString(R.string.NoctaBotNotSet)
        }
        return if (token.length <= 12) token else token.substring(0, 6) + "..." + token.substring(token.length - 4)
    }

    private fun showBadgeDialog(existing: NoctaRanks.Badge?) {
        val currentContext = context ?: return
        val idField = createInput(
            currentContext,
            existing?.userId?.toString() ?: "",
            getString(R.string.NoctaBadgeId),
            InputType.TYPE_CLASS_NUMBER
        )
        val labelField = createInput(
            currentContext,
            existing?.label ?: "VIP",
            getString(R.string.NoctaBadgeLabel),
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        )
        labelField.filters = arrayOf<InputFilter>(InputFilter.LengthFilter(12))

        var background = existing?.background ?: PRESETS[0][0]
        var foreground = existing?.text ?: PRESETS[0][1]

        val colorTitle = TextView(currentContext).apply {
            text = getString(R.string.NoctaBadgeColor)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourceProvider))
        }

        val colorRow = LinearLayout(currentContext).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val swatches = ArrayList<View>()
        val paintSelection = {
            for (index in swatches.indices) {
                val drawable = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(PRESETS[index][0])
                }
                if (PRESETS[index][0] == background) {
                    drawable.setStroke(
                        AndroidUtilities.dp(2f),
                        Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourceProvider)
                    )
                }
                swatches[index].background = drawable
            }
        }
        for (index in PRESETS.indices) {
            val swatch = View(currentContext)
            val size = AndroidUtilities.dp(30f)
            val params = LinearLayout.LayoutParams(size, size)
            params.rightMargin = AndroidUtilities.dp(6f)
            swatch.layoutParams = params
            swatch.setOnClickListener {
                background = PRESETS[index][0]
                foreground = PRESETS[index][1]
                paintSelection()
            }
            swatches.add(swatch)
            colorRow.addView(swatch)
        }
        paintSelection()

        val container = LinearLayout(currentContext).apply {
            orientation = LinearLayout.VERTICAL
            addView(idField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24f, 8f, 24f, 2f))
            addView(labelField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24f, 6f, 24f, 6f))
            addView(colorTitle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 24f, 8f, 24f, 2f))
            addView(colorRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24f, 2f, 24f, 14f))
        }

        val builder = AlertDialog.Builder(currentContext, resourceProvider).apply {
            setTitle(if (existing == null) getString(R.string.NoctaBadgeAdd) else getString(R.string.NoctaBadgeEdit))
            makeCustomMaxHeight()
            setView(container)
            setWidth(AndroidUtilities.dp(300f))
            setPositiveButton(getString(R.string.Done)) { _, _ ->
                AndroidUtilities.hideKeyboard(idField)
                AndroidUtilities.hideKeyboard(labelField)
                val id = idField.text?.toString()?.trim()?.toLongOrNull()
                val label = labelField.text?.toString()?.trim().orEmpty()
                if (id == null || id <= 0 || label.isEmpty()) {
                    BulletinFactory.of(this@NoctaVipActivity)
                        .createSimpleBulletin(R.raw.info, getString(R.string.NoctaBadgeInvalid))
                        .show()
                    return@setPositiveButton
                }
                NoctaRanks.addOwnBadge(NoctaRanks.Badge(id, label, background, foreground))
                listView.adapter?.update(true)
                BulletinFactory.of(this@NoctaVipActivity)
                    .createSimpleBulletin(R.raw.info, formatString(R.string.NoctaBadgeAdded, label, id.toString()))
                    .show()
                autoPublish()
            }
            setNegativeButton(getString(R.string.Cancel), null)
            if (existing != null) {
                setNeutralButton(getString(R.string.NoctaVipRemove)) { _, _ ->
                    NoctaRanks.removeOwnBadge(existing.userId)
                    listView.adapter?.update(true)
                    autoPublish()
                }
            }
        }
        val dialog = builder.create()
        dialog.setOnShowListener {
            idField.requestFocus()
            if (existing == null) {
                AndroidUtilities.showKeyboard(idField)
            }
        }
        showDialog(dialog)
    }

    private fun createInput(context: Context, initial: String, hint: String, inputType: Int): EditTextBoldCursor {
        return EditTextBoldCursor(context).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            setText(initial)
            this.hint = hint
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            isSingleLine = true
            this.inputType = inputType
            background = null
            setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(6f))
            setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourceProvider),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider),
                Theme.getColor(Theme.key_text_RedRegular, resourceProvider)
            )
            setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider))
        }
    }

    private fun autoPublish() {
        val token = vipGithubToken.trim()
        if (token.isEmpty()) {
            BulletinFactory.of(this)
                .createSimpleBulletin(R.raw.info, getString(R.string.NoctaVipNoToken))
                .show()
            return
        }
        Thread({
            val error = NoctaRanks.publish(token)
            AndroidUtilities.runOnUIThread {
                if (error == null) {
                    listView.adapter?.update(true)
                } else {
                    BulletinFactory.of(this)
                        .createSimpleBulletin(R.raw.info, formatString(R.string.NoctaVipFailed, error))
                        .show()
                }
            }
        }, "NoctaBadgeAutoPublish").apply {
            isDaemon = true
            start()
        }
    }

    private fun publish() {
        if (!isOwner) {
            return
        }
        val token = vipGithubToken.trim()
        if (token.isEmpty()) {
            BulletinFactory.of(this)
                .createSimpleBulletin(R.raw.info, getString(R.string.NoctaVipNoToken))
                .show()
            return
        }
        BulletinFactory.of(this)
            .createSimpleBulletin(R.raw.info, getString(R.string.NoctaVipPublishing))
            .show()
        Thread({
            val error = NoctaRanks.publish(token)
            AndroidUtilities.runOnUIThread {
                val text = if (error == null) {
                    listView.adapter?.update(true)
                    getString(R.string.NoctaVipPublished)
                } else {
                    formatString(R.string.NoctaVipFailed, error)
                }
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, text)
                    .show()
            }
        }, "NoctaBadgePublish").apply {
            isDaemon = true
            start()
        }
    }

    private fun showTextDialog(
        title: String,
        initial: String,
        multiline: Boolean,
        onDone: (String) -> Unit
    ) {
        val currentContext = context ?: return
        val editText = createInput(
            currentContext,
            initial,
            "",
            if (multiline) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        )
        editText.isSingleLine = !multiline

        val container = LinearLayout(currentContext).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                editText,
                LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT,
                    if (multiline) 170 else LayoutHelper.WRAP_CONTENT,
                    24f, 8f, 24f, 4f
                )
            )
        }

        val builder = AlertDialog.Builder(currentContext, resourceProvider).apply {
            setTitle(title)
            makeCustomMaxHeight()
            setView(container)
            setWidth(AndroidUtilities.dp(292f))
            setPositiveButton(getString(R.string.Done)) { dialog, _ ->
                onDone(editText.text?.toString() ?: "")
                AndroidUtilities.hideKeyboard(editText)
                dialog.dismiss()
            }
            setNegativeButton(getString(R.string.Cancel)) { dialog, _ ->
                AndroidUtilities.hideKeyboard(editText)
                dialog.dismiss()
            }
        }

        val dialog = builder.create().apply {
            setOnShowListener {
                editText.requestFocus()
                editText.setSelection(editText.length())
                AndroidUtilities.showKeyboard(editText)
            }
        }
        showDialog(dialog)
    }

    companion object {
        private val PRESETS = arrayOf(
            intArrayOf(0xFFF1C453.toInt(), 0xFF2B1D00.toInt()),
            intArrayOf(0xFFE0483F.toInt(), 0xFFFFFFFF.toInt()),
            intArrayOf(0xFF7A5CFF.toInt(), 0xFFFFFFFF.toInt()),
            intArrayOf(0xFF2E9BFF.toInt(), 0xFFFFFFFF.toInt()),
            intArrayOf(0xFF23C16B.toInt(), 0xFF08331E.toInt()),
            intArrayOf(0xFFFF7AB8.toInt(), 0xFF3A0A22.toInt()),
            intArrayOf(0xFF30343F.toInt(), 0xFFFFFFFF.toInt()),
            intArrayOf(0xFFFF8A3D.toInt(), 0xFF2A0E00.toInt())
        )
    }
}
