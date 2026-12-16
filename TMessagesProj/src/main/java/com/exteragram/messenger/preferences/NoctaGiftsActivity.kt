/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.preferences

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.exteragram.messenger.nocta.NoctaGifts
import com.exteragram.messenger.nocta.NoctaProxy
import com.exteragram.messenger.nocta.NoctaRanks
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
 * Visual Nocta features: fake Stars and Telegram-style NFT collectible gifts.
 * Tapping a gift opens the customisation card (backdrop, pattern, model,
 * attribute); receiving/sending is immediate and syncs through the mini proxy
 * without asking ordinary users for any GitHub token.
 */
class NoctaGiftsActivity : BasePreferencesActivity() {

    enum class Action {
        ADD_100,
        ADD_1000,
        REFRESH;

        val id: Int = ordinal + 1
    }

    override fun getTitle(): String = getString(R.string.NoctaGiftsTitle)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        NoctaGifts.refreshRemote(false)
        val stars = NoctaGifts.stars()
        items.add(UItem.asHeader(getString(R.string.NoctaGiftsTitle)))
        items.add(UItem.asShadow(formatString(R.string.NoctaGiftsBalance, stars.toString())))
        items.add(UItem.asShadow(getString(R.string.NoctaGiftsStarsInfo)))
        items.add(uButton(Action.ADD_100, getString(R.string.NoctaGiftsAdd100), linkAlias = "noctaStars100"))
        items.add(uButton(Action.ADD_1000, getString(R.string.NoctaGiftsAdd1000), linkAlias = "noctaStars1000"))

        items.add(UItem.asHeader(getString(R.string.NoctaGiftsShop)))
        items.add(UItem.asShadow(getString(R.string.NoctaGiftsShopInfo)))
        val catalog = NoctaGifts.catalog()
        for (index in catalog.indices) {
            val type = catalog[index]
            items.add(
                uButton(
                    100 + index,
                    type.emoji + " " + type.name,
                    value = type.price.toString() + " â­",
                    linkAlias = "noctaGiftBuy_" + type.kind
                )
            )
        }
        items.add(
            UItem.asShadow(
                "ÐÐ°Ð¶Ð¼Ð¸ÑÐµ Ð½Ð° Ð¿Ð¾Ð´Ð°ÑÐ¾Ðº, Ð²ÑÐ±ÐµÑÐ¸ÑÐµ ÑÐ¾Ð½/backdrop, ÑÐ·Ð¾Ñ/pattern, Ð¼Ð¾Ð´ÐµÐ»Ñ Ð¸ Ð°ÑÑÐ¸Ð±ÑÑ â NFT Ð²ÑÐ´Ð°ÑÑÑÑ ÑÑÐ°Ð·Ñ."
            )
        )

        items.add(UItem.asHeader(getString(R.string.NoctaGiftsOwned)))
        val owned = NoctaGifts.ownedRecords()
        if (owned.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.NoctaGiftsOwnedEmpty)))
        } else {
            for (index in owned.indices) {
                val record = owned[index]
                val type = NoctaGifts.byKind(record.kind) ?: continue
                items.add(
                    uButton(
                        1000 + index,
                        type.emoji + " " + type.name,
                        value = NoctaGifts.shortTraits(record),
                        linkAlias = "noctaGiftOwned_" + index
                    )
                )
            }
        }
        items.add(
            UItem.asShadow(
                "NFT Ð²Ð¸Ð´Ð½Ñ Ð² Ð¿ÑÐ¾ÑÐ¸Ð»Ðµ Ð²ÑÐµÐ¼ Ð¿Ð¾Ð»ÑÐ·Ð¾Ð²Ð°ÑÐµÐ»ÑÐ¼ Nocta. ÐÐ¾Ð»ÑÑÐµÐ½Ð¸Ðµ Ð¸ Ð¾ÑÐ¿ÑÐ°Ð²ÐºÐ° ÑÐ°Ð±Ð¾ÑÐ°ÑÑ ÑÐµÑÐµÐ· Ð¼Ð¸Ð½Ð¸-Ð¿ÑÐ¾ÐºÑÐ¸ Ð±ÐµÐ· GitHub-ÑÐ¾ÐºÐµÐ½Ð°."
            )
        )

        items.add(UItem.asHeader(getString(R.string.NoctaGiftsSync)))
        items.add(uButton(Action.REFRESH, getString(R.string.NoctaGiftsRefresh), linkAlias = "noctaGiftsRefresh"))
        val remoteText = formatString(
            R.string.NoctaGiftsRemote,
            NoctaGifts.remoteTotalGifts().toString(),
            NoctaGifts.remotePremiumCount().toString()
        )
        val remoteError = NoctaGifts.remoteError()
        items.add(UItem.asShadow(if (remoteError.isEmpty()) remoteText else remoteText + " (" + remoteError + ")"))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val catalog = NoctaGifts.catalog()
        if (item.id in 100..199) {
            val type = catalog.getOrNull(item.id - 100) ?: return
            showCreateDialog(type)
            return
        }
        if (item.id >= 1000) {
            val included = NoctaGifts.ownedRecords()
            val record = included.getOrNull(item.id - 1000) ?: return
            showSendDialog(record)
            return
        }
        when (Action.entries.getOrNull(item.id - 1)) {
            Action.ADD_100 -> {
                NoctaGifts.addStars(100L)
                listView.adapter?.update(true)
                publishStarsIfOwner()
            }
            Action.ADD_1000 -> {
                NoctaGifts.addStars(1000L)
                listView.adapter?.update(true)
                publishStarsIfOwner()
            }
            Action.REFRESH -> {
                NoctaGifts.refreshRemote(true)
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, getString(R.string.NoctaBadgeRefreshing))
                    .show()
                AndroidUtilities.runOnUIThread({
                    listView.adapter?.update(true)
                }, 2500)
            }
            null -> {}
        }
    }

    private fun publishStarsIfOwner() {
        val selfId = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
        if (!NoctaRanks.isAdmin(selfId)) {
            return
        }
        val token = vipGithubToken.trim()
        if (token.isEmpty()) {
            return
        }
        val amount = NoctaGifts.stars()
        Thread({
            NoctaGifts.publishStars(token, selfId, amount)
        }, "NoctaStarsPublish").apply {
            isDaemon = true
            start()
        }
    }

    private fun optionRow(context: Context): TextView {
        return TextView(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourceProvider))
            setPadding(
                AndroidUtilities.dp(12f),
                AndroidUtilities.dp(12f),
                AndroidUtilities.dp(12f),
                AndroidUtilities.dp(12f)
            )
        }
    }

    private fun showCreateDialog(type: NoctaGifts.GiftType) {
        val currentContext = context ?: return
        var backdropIndex = 0
        var patternIndex = 0
        var modelIndex = 0
        var attrIndex = 0

        val preview = TextView(currentContext).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17f)
            setTypeface(AndroidUtilities.bold())
            setPadding(
                AndroidUtilities.dp(10f),
                AndroidUtilities.dp(14f),
                AndroidUtilities.dp(10f),
                AndroidUtilities.dp(14f)
            )
        }
        val backdropRow = optionRow(currentContext)
        val patternRow = optionRow(currentContext)
        val modelRow = optionRow(currentContext)
        val attrRow = optionRow(currentContext)

        fun paint() {
            val bd = NoctaGifts.BACKDROPS[backdropIndex]
            val pat = NoctaGifts.PATTERNS[patternIndex]
            val model = NoctaGifts.MODELS[modelIndex]
            val attr = NoctaGifts.ATTRS[attrIndex]
            val drawable = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(bd.center, bd.edge)
            )
            drawable.cornerRadius = AndroidUtilities.dp(16f).toFloat()
            preview.background = drawable
            preview.setTextColor(bd.text)
            val glyph = if (pat.glyph.isEmpty()) "" else pat.glyph + "  "
            preview.text = type.emoji + "\n" + glyph + type.name + "\n" + bd.name + " Â· " + pat.name + "\n" + model.name + " Â· " + attr.name
            backdropRow.text = "Ð¤Ð¾Ð½ / Backdrop: " + bd.name
            patternRow.text = "Ð£Ð·Ð¾Ñ / Pattern: " + pat.name
            modelRow.text = "ÐÐ¾Ð´ÐµÐ»Ñ / Model: " + model.name
            attrRow.text = "ÐÑÑÐ¸Ð±ÑÑ / Attribute: " + attr.name
        }

        backdropRow.setOnClickListener {
            backdropIndex = (backdropIndex + 1) % NoctaGifts.BACKDROPS.size
            paint()
        }
        patternRow.setOnClickListener {
            patternIndex = (patternIndex + 1) % NoctaGifts.PATTERNS.size
            paint()
        }
        modelRow.setOnClickListener {
            modelIndex = (modelIndex + 1) % NoctaGifts.MODELS.size
            paint()
        }
        attrRow.setOnClickListener {
            attrIndex = (attrIndex + 1) % NoctaGifts.ATTRS.size
            paint()
        }
        paint()

        val container = LinearLayout(currentContext).apply {
            orientation = LinearLayout.VERTICAL
            addView(preview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20f, 8f, 20f, 8f))
            addView(backdropRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20f, 2f, 20f, 2f))
            addView(patternRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20f, 2f, 20f, 2f))
            addView(modelRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20f, 2f, 20f, 2f))
            addView(attrRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20f, 2f, 20f, 10f))
        }

        val builder = AlertDialog.Builder(currentContext, resourceProvider).apply {
            setTitle("Ð¡Ð¾Ð·Ð´Ð°ÑÑ NFT: " + type.name)
            makeCustomMaxHeight()
            setView(container)
            setWidth(AndroidUtilities.dp(300f))
            setPositiveButton("ÐÐ¾Ð»ÑÑÐ¸ÑÑ") { _, _ ->
                val bd = NoctaGifts.BACKDROPS[backdropIndex]
                val pat = NoctaGifts.PATTERNS[patternIndex]
                val model = NoctaGifts.MODELS[modelIndex]
                val attr = NoctaGifts.ATTRS[attrIndex]
                claimGift(type, bd.key, pat.key, model.key, attr.key)
            }
            setNegativeButton(getString(R.string.Cancel), null)
        }
        showDialog(builder.create())
    }

    private fun claimGift(
        type: NoctaGifts.GiftType,
        backdrop: String,
        pattern: String,
        model: String,
        attr: String
    ) {
        val selfId = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
        if (selfId <= 0) {
            return
        }
        val record = NoctaGifts.createRecord(type.kind, backdrop, pattern, model, attr, 0L) ?: return
        NoctaGifts.appendOwned(record)
        NoctaGifts.applyRemoteRecord(selfId, record)
        listView.adapter?.update(true)
        BulletinFactory.of(this)
            .createSimpleBulletin(
                R.raw.info,
                "ÐÐ¾Ð»ÑÑÐµÐ½Ð¾: " + NoctaGifts.displayName(type) + " Â· " + NoctaGifts.shortTraits(record)
            )
            .show()
        publishGift(record, selfId, selfId, null, null)
    }

    private fun publishGift(
        record: NoctaGifts.GiftRecord,
        fromId: Long,
        toId: Long,
        successText: String?,
        restore: NoctaGifts.GiftRecord?
    ) {
        Thread({
            var error = NoctaProxy.sendGift(fromId, toId, record.toJson())
            if (error != null) {
                val selfId = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
                val token = vipGithubToken.trim()
                if (NoctaRanks.isAdmin(selfId) && token.isNotEmpty()) {
                    error = NoctaGifts.sendGiftDirect(token, record, fromId, toId)
                }
            }
            val finalError = error
            AndroidUtilities.runOnUIThread {
                if (finalError == null) {
                    listView.adapter?.update(true)
                    if (successText != null) {
                        BulletinFactory.of(this@NoctaGiftsActivity)
                            .createSimpleBulletin(R.raw.info, successText)
                            .show()
                    }
                } else {
                    if (restore != null) {
                        NoctaGifts.appendOwned(restore)
                    }
                    listView.adapter?.update(true)
                    BulletinFactory.of(this@NoctaGiftsActivity)
                        .createSimpleBulletin(
                            R.raw.info,
                            "Ð¡Ð¸Ð½ÑÑÐ¾Ð½Ð¸Ð·Ð°ÑÐ¸Ñ: " + finalError + ". Ð¡Ð¾ÑÑÐ°Ð½ÐµÐ½Ð¾ Ð»Ð¾ÐºÐ°Ð»ÑÐ½Ð¾."
                        )
                        .show()
                }
            }
        }, "NoctaGiftPublish").apply {
            isDaemon = true
            start()
        }
    }

    private fun showSendDialog(record: NoctaGifts.GiftRecord) {
        val currentContext = context ?: return
        val idField = createInput(
            currentContext,
            "",
            getString(R.string.NoctaGiftsSendTo),
            InputType.TYPE_CLASS_NUMBER
        )
        val container = LinearLayout(currentContext).apply {
            orientation = LinearLayout.VERTICAL
            addView(
                idField,
                LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT,
                    LayoutHelper.WRAP_CONTENT,
                    24f, 10f, 24f, 8f
                )
            )
        }
        val builder = AlertDialog.Builder(currentContext, resourceProvider).apply {
            setTitle(formatString(R.string.NoctaGiftsSendTitle, NoctaGifts.describe(record)))
            makeCustomMaxHeight()
            setView(container)
            setWidth(AndroidUtilities.dp(292f))
            setPositiveButton(getString(R.string.NoctaGiftsSend)) { _, _ ->
                AndroidUtilities.hideKeyboard(idField)
                val toId = idField.text?.toString()?.trim()?.toLongOrNull()
                if (toId == null || toId <= 0) {
                    BulletinFactory.of(this@NoctaGiftsActivity)
                        .createSimpleBulletin(R.raw.info, getString(R.string.NoctaGiftsInvalidUser))
                        .show()
                    return@setPositiveButton
                }
                val selfId = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
                if (selfId <= 0) {
                    return@setPositiveButton
                }
                val outgoing = NoctaGifts.createRecord(
                    record.kind,
                    record.backdrop,
                    record.pattern,
                    record.model,
                    record.attr,
                    selfId
                ) ?: return@setPositiveButton
                NoctaGifts.consumeOwnedRecord(record)
                NoctaGifts.applyRemoteRecord(toId, outgoing)
                listView.adapter?.update(true)
                BulletinFactory.of(this@NoctaGiftsActivity)
                    .createSimpleBulletin(R.raw.info, getString(R.string.NoctaGiftsSending))
                    .show()
                publishGift(
                    outgoing,
                    selfId,
                    toId,
                    formatString(R.string.NoctaGiftsSent, toId.toString()),
                    record
                )
            }
            setNegativeButton(getString(R.string.Cancel), null)
        }
        val dialog = builder.create().apply {
            setOnShowListener {
                idField.requestFocus()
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
}
