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
import android.view.View
import android.widget.LinearLayout
import com.exteragram.messenger.nocta.NoctaGifts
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
 * Visual-only Nocta features: fake Stars, fake NFT gifts and sending gifts to
 * other Nocta users through nocta_gifts.json in the repository.
 */
class NoctaGiftsActivity : BasePreferencesActivity() {

    enum class Action {
        ADD_100,
        ADD_1000,
        REFRESH,
        TOKEN;

        val id: Int = ordinal + 1
    }

    override fun getTitle(): String = getString(R.string.NoctaGiftsTitle)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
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
                    type.emoji + " " + NoctaGifts.giftName(type),
                    value = type.price.toString() + " ⭐",
                    linkAlias = "noctaGiftBuy_" + type.kind
                )
            )
        }

        items.add(UItem.asHeader(getString(R.string.NoctaGiftsOwned)))
        var hasOwned = false
        for (index in catalog.indices) {
            val type = catalog[index]
            val count = NoctaGifts.ownedCount(type.kind)
            if (count > 0) {
                hasOwned = true
                items.add(
                    uButton(
                        200 + index,
                        type.emoji + " " + NoctaGifts.giftName(type),
                        value = "x" + count,
                        linkAlias = "noctaGiftOwned_" + type.kind
                    )
                )
            }
        }
        if (!hasOwned) {
            items.add(UItem.asShadow(getString(R.string.NoctaGiftsOwnedEmpty)))
        }

        items.add(UItem.asHeader(getString(R.string.NoctaGiftsSync)))
        items.add(
            uButton(
                Action.TOKEN,
                getString(R.string.NoctaGiftsToken),
                value = tokenPreview(),
                linkAlias = "noctaGiftsToken"
            )
        )
        items.add(uButton(Action.REFRESH, getString(R.string.NoctaGiftsRefresh), linkAlias = "noctaGiftsRefresh"))
        val remoteText = formatString(
            R.string.NoctaGiftsRemote,
            NoctaGifts.remoteTotalGifts().toString(),
            NoctaGifts.remotePremiumCount().toString()
        )
        val remoteError = NoctaGifts.remoteError()
        items.add(UItem.asShadow(if (remoteError.isEmpty()) remoteText else remoteText + " (" + remoteError + ")"))
        items.add(UItem.asShadow(getString(R.string.NoctaGiftsTokenInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        val catalog = NoctaGifts.catalog()
        if (item.id in 100..199) {
            val type = catalog.getOrNull(item.id - 100) ?: return
            if (NoctaGifts.buy(type.kind)) {
                listView.adapter?.update(true)
                publishStarsAsync()
                BulletinFactory.of(this)
                    .createSimpleBulletin(
                        R.raw.info,
                        formatString(R.string.NoctaGiftsBuyDone, type.emoji + " " + NoctaGifts.giftName(type))
                    )
                    .show()
            } else {
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, getString(R.string.NoctaGiftsNoStars))
                    .show()
            }
            return
        }
        if (item.id in 200..299) {
            val type = catalog.getOrNull(item.id - 200) ?: return
            showSendDialog(type)
            return
        }
        when (Action.entries.getOrNull(item.id - 1)) {
            Action.ADD_100 -> {
                NoctaGifts.addStars(100L)
                listView.adapter?.update(true)
                publishStarsAsync()
            }
            Action.ADD_1000 -> {
                NoctaGifts.addStars(1000L)
                listView.adapter?.update(true)
                publishStarsAsync()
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
            Action.TOKEN -> showTextDialog(getString(R.string.NoctaGiftsToken), vipGithubToken, false) { text ->
                vipGithubToken = text.trim()
                listView.adapter?.update(true)
                publishStarsAsync()
            }
            null -> {}
        }
    }

    private fun publishStarsAsync() {
        val token = vipGithubToken.trim()
        if (token.isEmpty()) return
        val selfId = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
        if (selfId <= 0) return
        val amount = NoctaGifts.stars()
        Thread({
            NoctaGifts.publishStars(token, selfId, amount)
        }, "NoctaStarsPublish").apply {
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

    private fun showSendDialog(type: NoctaGifts.GiftType) {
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
            setTitle(formatString(R.string.NoctaGiftsSendTitle, type.emoji + " " + NoctaGifts.giftName(type)))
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
                val token = vipGithubToken.trim()
                if (token.isEmpty()) {
                    BulletinFactory.of(this@NoctaGiftsActivity)
                        .createSimpleBulletin(R.raw.info, getString(R.string.NoctaGiftsNeedToken))
                        .show()
                    return@setPositiveButton
                }
                val selfId = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
                BulletinFactory.of(this@NoctaGiftsActivity)
                    .createSimpleBulletin(R.raw.info, getString(R.string.NoctaGiftsSending))
                    .show()
                Thread({
                    val error = NoctaGifts.sendGift(token, type.kind, selfId, toId)
                    AndroidUtilities.runOnUIThread {
                        if (error == null) {
                            NoctaGifts.consumeOwned(type.kind)
                            listView.adapter?.update(true)
                            BulletinFactory.of(this@NoctaGiftsActivity)
                                .createSimpleBulletin(
                                    R.raw.info,
                                    formatString(R.string.NoctaGiftsSent, toId.toString())
                                )
                                .show()
                        } else {
                            BulletinFactory.of(this@NoctaGiftsActivity)
                                .createSimpleBulletin(
                                    R.raw.info,
                                    formatString(R.string.NoctaGiftsSendFailed, error)
                                )
                                .show()
                        }
                    }
                }, "NoctaGiftSend").apply {
                    isDaemon = true
                    start()
                }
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
}
