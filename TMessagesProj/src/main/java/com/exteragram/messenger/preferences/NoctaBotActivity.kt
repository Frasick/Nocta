/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences

import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.exteragram.messenger.bot.NoctaBot
import com.exteragram.messenger.botAutoStart
import com.exteragram.messenger.botMode
import com.exteragram.messenger.botPrompt
import com.exteragram.messenger.botPython
import com.exteragram.messenger.botRules
import com.exteragram.messenger.botToken
import com.exteragram.messenger.botWebhook
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.formatString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

/**
 * Nocta bot screen: token, answers, own server, log.
 */
class NoctaBotActivity : BasePreferencesActivity() {

    enum class BotItem {
        TOKEN,
        MODE,
        RUN,
        AUTO_START,
        PROMPT,
        RULES,
        WEBHOOK,
        PYTHON_CODE,
        LOG,
        CLEAR_LOG;

        val id: Int = ordinal + 1
    }

    override fun getTitle(): String = getString(R.string.NoctaBot)

    override fun onResume() {
        super.onResume()
        NoctaBot.onChange = { listView.adapter?.update(true) }
        listView.adapter?.update(true)
    }

    override fun onPause() {
        super.onPause()
        NoctaBot.onChange = null
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.NoctaBot)))
        items.add(
            uButton(
                BotItem.TOKEN,
                getString(R.string.NoctaBotToken),
                value = tokenPreview(),
                linkAlias = "noctaBotToken"
            )
        )
        items.add(UItem.asShadow(getString(R.string.NoctaBotTokenInfo)))

        items.add(
            uButton(
                BotItem.MODE,
                getString(R.string.NoctaBotMode),
                value = modeName(),
                linkAlias = "noctaBotMode"
            )
        )
        items.add(UItem.asShadow(getString(R.string.NoctaBotModeInfo)))

        items.add(uCheck(BotItem.RUN, getString(R.string.NoctaBotRun), NoctaBot.isRunning(), linkAlias = "noctaBotRun"))
        items.add(uCheck(BotItem.AUTO_START, getString(R.string.NoctaBotAutoStart), botAutoStart, linkAlias = "noctaBotAutoStart"))
        items.add(UItem.asShadow(statusText()))

        items.add(
            uButton(
                BotItem.PROMPT,
                getString(R.string.NoctaBotPrompt),
                value = shortText(botPrompt, getString(R.string.NoctaBotNotSet)),
                linkAlias = "noctaBotPrompt"
            )
        )
        items.add(
            uButton(
                BotItem.RULES,
                getString(R.string.NoctaBotRules),
                value = rulesCount(),
                linkAlias = "noctaBotRules"
            )
        )
        items.add(
            uButton(
                BotItem.WEBHOOK,
                getString(R.string.NoctaBotWebhook),
                value = shortText(botWebhook, getString(R.string.NoctaBotNotSet)),
                linkAlias = "noctaBotWebhook"
            )
        )
        items.add(UItem.asShadow(getString(R.string.NoctaBotCodeInfo)))

        items.add(
            uButton(
                BotItem.PYTHON_CODE,
                getString(R.string.NoctaBotPythonCode),
                value = if (botPython.trim().isEmpty()) getString(R.string.NoctaBotNotSet) else formatString(R.string.NoctaBotPythonLines, botPython.trim().lines().size),
                linkAlias = "noctaBotPythonCode"
            )
        )
        items.add(UItem.asShadow(getString(R.string.NoctaBotPythonCodeInfo)))

        items.add(uButton(BotItem.LOG, getString(R.string.NoctaBotLog), linkAlias = "noctaBotLog"))
        items.add(uButton(BotItem.CLEAR_LOG, getString(R.string.NoctaBotClearLog), linkAlias = "noctaBotClearLog"))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > BotItem.entries.size) return
        when (BotItem.entries[item.id - 1]) {
            BotItem.TOKEN -> showTextDialog(getString(R.string.NoctaBotToken), botToken, false) {
                botToken = it.trim()
                listView.adapter?.update(true)
            }
            BotItem.MODE -> showModeDialog()
            BotItem.RUN -> {
                toggleBooleanSettingAndRefresh(item) { shouldRun ->
                    if (shouldRun) NoctaBot.start() else NoctaBot.stop()
                }
                listView.adapter?.update(true)
            }
            BotItem.AUTO_START -> toggleBooleanSettingAndRefresh(item) { botAutoStart = it }
            BotItem.PROMPT -> showTextDialog(getString(R.string.NoctaBotPrompt), botPrompt, true) {
                botPrompt = it
                listView.adapter?.update(true)
            }
            BotItem.RULES -> showTextDialog(getString(R.string.NoctaBotRulesHint), botRules, true) {
                botRules = it
                listView.adapter?.update(true)
            }
            BotItem.WEBHOOK -> showTextDialog(getString(R.string.NoctaBotWebhook), botWebhook, false) {
                botWebhook = it.trim()
                listView.adapter?.update(true)
            }
            BotItem.PYTHON_CODE -> showTextDialog(
                getString(R.string.NoctaBotPythonCode),
                if (botPython.trim().isEmpty()) pythonSample() else botPython,
                true
            ) {
                botPython = it
                listView.adapter?.update(true)
            }
            BotItem.LOG -> showLogDialog()
            BotItem.CLEAR_LOG -> {
                NoctaBot.clearLog()
                listView.adapter?.update(true)
            }
        }
    }

    private fun shortText(text: String, fallback: String): String {
        val value = text.trim()
        if (value.isEmpty()) return fallback
        val single = value.replace("\n", " ")
        return if (single.length <= 40) single else single.substring(0, 40) + "..."
    }

    private fun tokenPreview(): String {
        val token = botToken
        if (token.isEmpty()) return getString(R.string.NoctaBotNotSet)
        return if (token.length <= 12) token else token.substring(0, 6) + "..." + token.substring(token.length - 4)
    }

    private fun rulesCount(): String {
        var count = 0
        for (line in botRules.lines()) {
            if (line.trim().indexOf('=') > 0) count++
        }
        return if (count == 0) getString(R.string.NoctaBotRulesEmpty) else count.toString()
    }

    private fun modeName(): String = when (botMode) {
        1 -> getString(R.string.NoctaBotModeAi)
        2 -> getString(R.string.NoctaBotModeWebhook)
        3 -> getString(R.string.NoctaBotModePython)
        else -> getString(R.string.NoctaBotModeCommands)
    }

    private fun pythonSample(): String = """
def handle(text, chat_id):
    text = text.strip()
    if text == "/ping":
        return "pong"
    nocta.log("пришло: " + text)
    return "Ты написал: " + text
""".trim()

    private fun statusText(): String {
        if (!NoctaBot.isRunning()) return getString(R.string.NoctaBotStopped)
        val name = NoctaBot.username()
        return if (name.isEmpty()) getString(R.string.NoctaBotStarting) else formatString(R.string.NoctaBotRunningAs, name)
    }

    private fun showModeDialog() {
        val currentContext = context ?: return
        val modes = arrayOf(
            getString(R.string.NoctaBotModeCommands),
            getString(R.string.NoctaBotModeAi),
            getString(R.string.NoctaBotModeWebhook),
            getString(R.string.NoctaBotModePython)
        )
        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle(getString(R.string.NoctaBotMode))
        builder.setItems(modes) { dialog, which ->
            botMode = which
            listView.adapter?.update(true)
            dialog.dismiss()
        }
        builder.setNegativeButton(getString(R.string.Cancel), null)
        showDialog(builder.create())
    }

    private fun showTextDialog(title: String, initial: String, multiline: Boolean, onDone: (String) -> Unit) {
        val currentContext = context ?: return
        val editText = EditTextBoldCursor(currentContext).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
            setText(initial)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            isSingleLine = !multiline
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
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

    private fun showLogDialog() {
        val currentContext = context ?: return
        val lines = NoctaBot.log()
        val textView = TextView(currentContext).apply {
            text = if (lines.isEmpty()) getString(R.string.NoctaBotLogEmpty) else lines.joinToString("\n")
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(AndroidUtilities.dp(20f), AndroidUtilities.dp(8f), AndroidUtilities.dp(20f), AndroidUtilities.dp(8f))
        }
        val scrollView = ScrollView(currentContext).apply {
            addView(textView)
        }
        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle(getString(R.string.NoctaBotLog))
        builder.setView(scrollView)
        builder.setPositiveButton(getString(R.string.OK), null)
        builder.setNeutralButton(getString(R.string.NoctaBotClearLog)) { _, _ ->
            NoctaBot.clearLog()
            listView.adapter?.update(true)
        }
        showDialog(builder.create())
    }
}
