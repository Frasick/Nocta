/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences

import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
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
 * The owner's panel: hand out the gold VIP marks. The list is published to the
 * repository so that everyone who runs Nocta sees the same marks.
 */
class NoctaVipActivity : BasePreferencesActivity() {

    enum class VipItem {
        ADD,
        TOKEN,
        PUBLISH;

        val id: Int = ordinal + 1
    }

    private val isOwner: Boolean
        get() = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId == NoctaRanks.ADMIN_ID

    override fun getTitle(): String = getString(R.string.NoctaVip)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.NoctaVip)))
        if (!isOwner) {
            items.add(UItem.asShadow(getString(R.string.NoctaVipOnlyAdmin)))
            return
        }
        items.add(UItem.asShadow(getString(R.string.NoctaVipInfo)))

        val ids = NoctaRanks.ownIds()
        if (ids.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.NoctaVipEmpty)))
        } else {
            for (index in ids.indices) {
                val id = ids[index]
                items.add(
                    uButton(
                        100 + index,
                        id.toString(),
                        value = getString(R.string.NoctaVipRemove),
                        linkAlias = "noctaVip_" + id
                    )
                )
            }
        }

        items.add(uButton(VipItem.ADD, getString(R.string.NoctaVipAdd), linkAlias = "noctaVipAdd"))
        items.add(uButton(VipItem.TOKEN, getString(R.string.NoctaVipToken), value = tokenPreview(), linkAlias = "noctaVipToken"))
        items.add(uButton(VipItem.PUBLISH, getString(R.string.NoctaVipPublish), linkAlias = "noctaVipPublish"))
        items.add(UItem.asShadow(getString(R.string.NoctaVipTokenInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (!isOwner) {
            return
        }
        if (item.id >= 100) {
            val ids = NoctaRanks.ownIds()
            val index = item.id - 100
            if (index in ids.indices) {
                NoctaRanks.removeOwnId(ids[index])
                listView.adapter?.update(true)
            }
            return
        }
        when (VipItem.entries.getOrNull(item.id - 1)) {
            VipItem.ADD -> showTextDialog(getString(R.string.NoctaVipAdd), "", false, true) { text ->
                val id = text.trim().toLongOrNull()
                if (id != null && id > 0) {
                    NoctaRanks.addOwnId(id)
                    listView.adapter?.update(true)
                    BulletinFactory.of(this)
                        .createSimpleBulletin(R.raw.info, formatString(R.string.NoctaVipAdded, id.toString()))
                        .show()
                }
            }
            VipItem.TOKEN -> showTextDialog(getString(R.string.NoctaVipToken), vipGithubToken, false) { text ->
                vipGithubToken = text.trim()
                listView.adapter?.update(true)
            }
            VipItem.PUBLISH -> publish()
            null -> {}
        }
    }

    private fun tokenPreview(): String {
        val token = vipGithubToken.trim()
        if (token.isEmpty()) {
            return getString(R.string.NoctaBotNotSet)
        }
        return if (token.length <= 12) token else token.substring(0, 6) + "..." + token.substring(token.length - 4)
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
                    getString(R.string.NoctaVipPublished)
                } else {
                    formatString(R.string.NoctaVipFailed, error)
                }
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, text)
                    .show()
            }
        }, "NoctaVipPublish").apply {
            isDaemon = true
            start()
        }
    }

    private fun showTextDialog(
        title: String,
        initial: String,
        multiline: Boolean,
        numeric: Boolean = false,
        onDone: (String) -> Unit
    ) {
        val currentContext = context ?: return
        val editText = EditTextBoldCursor(currentContext).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            setText(initial)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            isSingleLine = !multiline
            inputType = when {
                multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                numeric -> InputType.TYPE_CLASS_NUMBER
                else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            }
            background = null
            setPadding(0, AndroidUtilities.dp(6f), 0, AndroidUtilities.dp(6f))
            setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourceProvider),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider),
                Theme.getColor(Theme.key_text_RedRegular, resourceProvider)
            )
            setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, resourceProvider))
        }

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
