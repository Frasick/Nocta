/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.preferences

import android.content.Context
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.exteragram.messenger.nocta.NoctaGifts
import com.exteragram.messenger.nocta.NoctaProxy
import com.exteragram.messenger.nocta.NoctaRanks
import com.exteragram.messenger.nocta.NoctaTheme
import com.exteragram.messenger.nocta.NoctaUpgradeDialog
import com.exteragram.messenger.nocta.NoctaUpgrades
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
 * Visual Nocta features: Nocta Stars and Telegram-style NFT collectible gifts.
 * Gifts are bought with Nocta Stars; upgrades (model, pattern, backdrop,
 * attribute) are dropped by the roulette and saved permanently, syncing
 * through the mini proxy so other Nocta users see them too.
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
        items.add(UItem.asCustom(heroView(), 110))
        items.add(UItem.asShadow(formatString(R.string.NoctaGiftsBalance, stars.toString())))
        items.add(UItem.asShadow(getString(R.string.NoctaGiftsStarsInfo)))
        items.add(uButton(Action.ADD_100, getString(R.string.NoctaGiftsAdd100), linkAlias = "noctaStars100"))
        items.add(uButton(Action.ADD_1000, getString(R.string.NoctaGiftsAdd1000), linkAlias = "noctaStars1000"))

        items.add(UItem.asHeader(getString(R.string.NoctaGiftsShop)))
        items.add(UItem.asShadow("Магазин: подарок выдаётся сразу. Улучшения (модель, узор, фон, атрибут) выпадают только в рулетке — вручную фон больше не выбрать."))
        val catalog = NoctaGifts.catalog()
        for (index in catalog.indices) {
            val type = catalog[index]
            items.add(
                uButton(
                    100 + index,
                    type.emoji + " " + type.name,
                    value = type.price.toString() + " ⭐",
                    linkAlias = "noctaGiftBuy_" + type.kind
                )
            )
        }

        items.add(UItem.asHeader(getString(R.string.NoctaGiftsOwned)))
        val owned = NoctaGifts.ownedRecords()
        if (owned.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.NoctaGiftsOwnedEmpty)))
        } else {
            for (index in owned.indices) {
                val record = owned[index]
                val type = NoctaGifts.byKind(record.kind) ?: continue
                val extra = if (record.level > 0) " · lvl " + record.level else ""
                items.add(
                    uButton(
                        1000 + index,
                        type.emoji + " " + type.name + extra,
                        value = NoctaGifts.shortTraits(record),
                        linkAlias = "noctaGiftOwned_" + index
                    )
                )
            }
            items.add(UItem.asShadow("Нажмите на подарок — откроется рулетка улучшений за Nocta Stars. Долгое нажатие — отправить подарок."))
        }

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
            showBuyDialog(type)
            return
        }
        if (item.id >= 1000) {
            val included = NoctaGifts.ownedRecords()
            val record = included.getOrNull(item.id - 1000) ?: return
            openUpgrade(record)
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

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        if (item.id >= 1000) {
            val included = NoctaGifts.ownedRecords()
            val record = included.getOrNull(item.id - 1000) ?: return false
            showSendDialog(record)
            return true
        }
        return super.onLongClick(item, view, position, x, y)
    }

    private fun openUpgrade(record: NoctaGifts.GiftRecord) {
        val selfId = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
        val account = UserConfig.selectedAccount
        val canUpgrade = record.from == 0L || record.from == selfId
        NoctaUpgradeDialog.show(context, account, record, canUpgrade, Runnable {
            listView.adapter?.update(true)
        }, this)
    }

    private fun heroView(): View {
        val ctx = context ?: parentActivity
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = NoctaTheme.heroBackground(AndroidUtilities.dp(22f).toFloat())
            setPadding(AndroidUtilities.dp(18f), AndroidUtilities.dp(14f), AndroidUtilities.dp(18f), AndroidUtilities.dp(14f))
        }
        val title = TextView(ctx).apply {
            text = "🌙 Nocta Gifts"
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20f)
            setTypeface(AndroidUtilities.bold())
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        val sub = TextView(ctx).apply {
            text = "Nocta Stars: " + NoctaGifts.stars() + " ⭐"
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            setTextColor(0xFFE6E1FF.toInt())
            gravity = Gravity.CENTER
        }
        box.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT))
        box.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0f, 4f, 0f, 0f))
        val wrapper = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AndroidUtilities.dp(16f), AndroidUtilities.dp(10f), AndroidUtilities.dp(16f), AndroidUtilities.dp(6f))
            addView(box, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT))
        }
        return wrapper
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

    private fun showBuyDialog(type: NoctaGifts.GiftType) {
        val currentContext = context ?: return
        val bd = NoctaGifts.backdropByKey("midnight")
        val preview = TextView(currentContext).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            setTypeface(AndroidUtilities.bold())
            setPadding(
                AndroidUtilities.dp(10f),
                AndroidUtilities.dp(16f),
                AndroidUtilities.dp(10f),
                AndroidUtilities.dp(16f)
            )
            background = NoctaTheme.gradient(bd.center, bd.edge, AndroidUtilities.dp(18f).toFloat())
            setTextColor(bd.text)
            text = type.emoji + "  " + type.name + "\n" + type.price + " ⭐"
        }
        val container = LinearLayout(currentContext).apply {
            orientation = LinearLayout.VERTICAL
            addView(preview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20f, 8f, 20f, 10f))
        }
        val builder = AlertDialog.Builder(currentContext, resourceProvider).apply {
            setTitle(getString(R.string.NoctaGiftsShop))
            makeCustomMaxHeight()
            setView(container)
            setWidth(AndroidUtilities.dp(300f))
            setPositiveButton("Купить · " + type.price + " ⭐") { _, _ ->
                claimGift(type)
            }
            setNegativeButton(getString(R.string.Cancel), null)
        }
        showDialog(builder.create())
    }

    private fun claimGift(type: NoctaGifts.GiftType) {
        val selfId = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
        if (selfId <= 0) {
            return
        }
        if (NoctaGifts.stars() < type.price) {
            BulletinFactory.of(this)
                .createSimpleBulletin(R.raw.info, "Недостаточно Nocta Stars: нужно " + type.price + " ⭐")
                .show()
            return
        }
        NoctaGifts.addStars(-type.price.toLong())
        val record = NoctaGifts.createRecord(type.kind, null, null, null, null, 0L) ?: return
        NoctaGifts.appendOwned(record)
        NoctaGifts.applyRemoteRecord(selfId, record)
        listView.adapter?.update(true)
        NoctaUpgrades.remember("bought " + type.kind + " for " + type.price + " stars")
        BulletinFactory.of(this)
            .createSimpleBulletin(
                R.raw.info,
                "Получено: " + NoctaGifts.displayName(type) + " · " + NoctaGifts.shortTraits(record)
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
                    NoctaProxy.pingUpdated("gifts")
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
                            "Синхронизация: " + finalError + ". Сохранено локально."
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
