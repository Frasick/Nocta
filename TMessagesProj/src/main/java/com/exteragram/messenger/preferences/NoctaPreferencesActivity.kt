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
import com.exteragram.messenger.*
import com.exteragram.messenger.github.GithubContributions
import com.exteragram.messenger.proxy.NoctaProxyController
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class NoctaPreferencesActivity : BasePreferencesActivity() {

    enum class NoctaItem {
        GHOST_MODE,
        RU_MODE,
        SOUND_ONCE,
        LOGS,
        GITHUB_USERNAME,
        GITHUB_SHOW;

        val id: Int = ordinal + 1
    }

    override fun getTitle(): String = getString(R.string.Nocta)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.Nocta)))

        items.add(uCheck(NoctaItem.GHOST_MODE, getString(R.string.GhostMode), ghostMode, linkAlias = "ghostMode"))
        items.add(UItem.asShadow(getString(R.string.GhostModeInfo)))

        items.add(uCheck(NoctaItem.RU_MODE, getString(R.string.RuMode), ruMode, linkAlias = "ruMode"))
        items.add(UItem.asShadow(getString(R.string.RuModeInfo)))

        items.add(uCheck(NoctaItem.SOUND_ONCE, getString(R.string.NoctaSoundOnce), alertsOnce, linkAlias = "noctaSoundOnce"))
        items.add(UItem.asShadow(getString(R.string.NoctaSoundOnceInfo)))

        items.add(UItem.asHeader(getString(R.string.NoctaGithubUsername)))
        items.add(
            uButton(
                NoctaItem.GITHUB_USERNAME,
                getString(R.string.NoctaGithubUsername),
                value = githubUsername.ifEmpty { getString(R.string.NoctaGithubNotSet) },
                linkAlias = "noctaGithubUsername"
            )
        )
        items.add(uCheck(NoctaItem.GITHUB_SHOW, getString(R.string.NoctaGithub), showGithubContributions, linkAlias = "noctaGithub"))
        items.add(UItem.asShadow(getString(R.string.NoctaGithubInfo)))

        items.add(UItem.asHeader(getString(R.string.NoctaDeveloper)))
        items.add(uCheck(NoctaItem.LOGS, getString(R.string.NoctaLogs), getLogging(), linkAlias = "noctaLogs"))
        items.add(UItem.asShadow(getString(R.string.NoctaLogsInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > NoctaItem.entries.size) return
        when (NoctaItem.entries[item.id - 1]) {
            NoctaItem.GHOST_MODE -> toggleBooleanSettingAndRefresh(item) {
                ghostMode = it
                if (it) NoctaGhost.pushOffline()
            }
            NoctaItem.RU_MODE -> toggleBooleanSettingAndRefresh(item) {
                ruMode = it
                if (it) NoctaProxyController.autoSetup()
            }
            NoctaItem.SOUND_ONCE -> toggleBooleanSettingAndRefresh(item) { alertsOnce = it }
            NoctaItem.LOGS -> toggleBooleanSettingAndRefresh(item) { setLogging(it) }
            NoctaItem.GITHUB_USERNAME -> showGithubUsernameDialog()
            NoctaItem.GITHUB_SHOW -> toggleBooleanSettingAndRefresh(item) {
                showGithubContributions = it
                if (it && githubUsername.isNotEmpty()) {
                    GithubContributions.refresh(githubUsername, true) { }
                }
            }
        }
    }

    private fun showGithubUsernameDialog() {
        val currentContext = context ?: return
        val editText = EditTextBoldCursor(currentContext).apply {
            lineYFix = true
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
            setText(githubUsername)
            setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourceProvider))
            setHintColor(Theme.getColor(Theme.key_groupcreate_hintText, resourceProvider))
            setHintText("octocat")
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
            addView(editText, LayoutHelper.createLinear(
                LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                24f, 0f, 24f, 10f
            ))
        }

        val builder = AlertDialog.Builder(currentContext, resourceProvider).apply {
            setTitle(getString(R.string.NoctaGithubUsername))
            makeCustomMaxHeight()
            setView(container)
            setWidth(AndroidUtilities.dp(292f))
            setPositiveButton(getString(R.string.Done)) { dialogInterface, _ ->
                val value = editText.text?.toString()?.trim()?.removePrefix("@") ?: ""
                githubUsername = value
                if (value.isNotEmpty() && showGithubContributions) {
                    GithubContributions.refresh(value, true) { }
                }
                listView.adapter.update(true)
                dialogInterface.dismiss()
            }
            setNegativeButton(getString(R.string.Cancel)) { dialogInterface, _ -> dialogInterface.dismiss() }
        }

        val dialog = builder.create().apply {
            setOnDismissListener { AndroidUtilities.hideKeyboard(editText) }
            setOnShowListener {
                editText.requestFocus()
                editText.setSelection(editText.length())
                AndroidUtilities.showKeyboard(editText)
            }
        }
        showDialog(dialog)
        editText.requestFocus()
    }
}
