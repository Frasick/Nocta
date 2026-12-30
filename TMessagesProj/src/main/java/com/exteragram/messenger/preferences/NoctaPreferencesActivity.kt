/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences

import android.content.Intent
import android.os.Build
import android.net.Uri
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.exteragram.messenger.*
import com.exteragram.messenger.github.GithubContributions
import com.exteragram.messenger.nocta.NoctaGifts
import com.exteragram.messenger.nocta.NoctaLogExport
import com.exteragram.messenger.nocta.NoctaSoundpad
import com.exteragram.messenger.nocta.NoctaRanks
import com.exteragram.messenger.nocta.NoctaTheme
import com.exteragram.messenger.proxy.NoctaProxyController
import com.exteragram.messenger.search.NoctaSearchHistory
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.NoctaDeletedStore
import org.telegram.messenger.UserConfig
import org.telegram.messenger.R
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class NoctaPreferencesActivity : BasePreferencesActivity() {

    enum class NoctaItem {
        LITE_MODE,
        THEME_ACCENT,
        THEME_CARD,
        THEME_BACKGROUND,
        GIFTS,
        GHOST_MODE,
        RU_MODE,
        SOUND_ONCE,
        GITHUB_USERNAME,
        GITHUB_SHOW,
        SEARCH_HISTORY,
        SEARCH_HISTORY_REMEMBER,
        SOUNDPAD,
        SOUNDPAD_FOLDER,
        SCREAMER,
        LOGS,
        LOGS_EXPORT,
        STUDIO,
        SHOW_DELETED_MESSAGES,
        CLEAR_DELETED_MESSAGES,
        BOT,
        VIP,
        DONATE_50,
        DONATE_100,
        DONATE_500,
        DONATE_1000,
        FAKE_PREMIUM;

        val id: Int = ordinal + 1
    }

    override fun getTitle(): String = getString(R.string.Nocta)

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asHeader(getString(R.string.Nocta)))
        items.add(UItem.asCustom(heroView(), 118))
        items.add(uCheck(
            NoctaItem.LITE_MODE,
            "Лёгкий режим (слабые телефоны)",
            NoctaTheme.isLite(),
            subtext = "Меньше анимаций, реже обновление подарков, дешевле отрисовка. Включайте на слабых устройствах.",
            icon = R.drawable.msg_theme,
            linkAlias = "noctaLiteMode"
        ))
        items.add(UItem.asShadow(getString(R.string.NoctaRestartNotice)))
        items.add(UItem.asHeader("Оформление Nocta"))
        items.add(uButton(NoctaItem.THEME_ACCENT, "Акцентный цвет", R.drawable.msg_theme, value = NoctaTheme.accentName(), linkAlias = "noctaThemeAccent"))
        items.add(uButton(NoctaItem.THEME_CARD, "Цвет карточек", R.drawable.msg_theme, value = NoctaTheme.cardName(), linkAlias = "noctaThemeCard"))
        items.add(uButton(NoctaItem.THEME_BACKGROUND, "Фон меню", R.drawable.msg_theme, value = NoctaTheme.background().name, linkAlias = "noctaThemeBackground"))
        items.add(UItem.asShadow("Цвета применяются к карточкам Nocta, рулетке и заголовкам. Фон меняется градиентом."))
        items.add(uButton(NoctaItem.GIFTS, "NFT подарки и рулетка", R.drawable.menu_gift, linkAlias = "noctaGifts"))
        items.add(UItem.asShadow("Подарки покупаются за Nocta Stars, улучшения выпадают в рулетке. Нажмите на NFT в профиле, чтобы улучшить."))
        items.add(uButton(NoctaItem.STUDIO, getString(R.string.NoctaStudio), R.drawable.msg_theme, linkAlias = "noctaStudio"))
        items.add(UItem.asShadow(getString(R.string.NoctaStudioInfo)))

        items.add(uCheck(NoctaItem.GHOST_MODE, getString(R.string.GhostMode), ghostMode, icon = R.drawable.msg_contacts, linkAlias = "ghostMode"))
        items.add(UItem.asShadow(getString(R.string.GhostModeInfo)))

        items.add(uCheck(NoctaItem.RU_MODE, getString(R.string.RuMode), ruMode, icon = R.drawable.msg_fave, linkAlias = "ruMode"))
        items.add(UItem.asShadow(getString(R.string.RuModeInfo)))

        items.add(uCheck(NoctaItem.SOUND_ONCE, getString(R.string.NoctaSoundOnce), alertsOnce, linkAlias = "noctaSoundOnce"))
        items.add(UItem.asShadow(getString(R.string.NoctaSoundOnceInfo)))

        items.add(uCheck(NoctaItem.SHOW_DELETED_MESSAGES, getString(R.string.NoctaDeletedMessages), showDeletedMessages, linkAlias = "noctaDeletedMessages"))
        items.add(uButton(NoctaItem.CLEAR_DELETED_MESSAGES, getString(R.string.NoctaDeletedClear), R.drawable.msg_delete, linkAlias = "noctaDeletedClear"))
        items.add(UItem.asShadow(getString(R.string.NoctaDeletedMessagesInfo)))

        items.add(uButton(NoctaItem.BOT, getString(R.string.NoctaBot), R.drawable.msg_bot, linkAlias = "noctaBot"))
        items.add(UItem.asShadow(getString(R.string.NoctaBotInfo)))

        if (NoctaRanks.isAdmin(UserConfig.getInstance(UserConfig.selectedAccount).clientUserId)) {
            items.add(uButton(NoctaItem.VIP, getString(R.string.NoctaVip), R.drawable.msg_contacts, linkAlias = "noctaVipPanel"))
            items.add(UItem.asShadow(getString(R.string.NoctaVipInfo)))
        }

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

        val queries = NoctaSearchHistory.list().size
        items.add(UItem.asHeader(getString(R.string.NoctaSearchHistory)))
        items.add(
            uButton(
                NoctaItem.SEARCH_HISTORY,
                getString(R.string.NoctaSearchHistory),
                value = if (queries > 0) queries.toString() else getString(R.string.NoctaSearchHistoryEmpty),
                linkAlias = "noctaSearchHistory"
            )
        )
        items.add(
            uCheck(
                NoctaItem.SEARCH_HISTORY_REMEMBER,
                getString(R.string.NoctaSearchHistoryRemember),
                searchHistory,
                linkAlias = "noctaSearchHistoryRemember"
            )
        )
        items.add(UItem.asShadow(getString(R.string.NoctaSearchHistoryInfo)))


        items.add(UItem.asHeader(getString(R.string.NoctaSoundpad)))
        items.add(uCheck(NoctaItem.SOUNDPAD, getString(R.string.NoctaSoundpadEnable), soundpad, linkAlias = "noctaSoundpad"))
        items.add(uButton(NoctaItem.SOUNDPAD_FOLDER, getString(R.string.NoctaSoundpadFolder), linkAlias = "noctaSoundpadFolder"))
        items.add(UItem.asShadow(getString(R.string.NoctaSoundpadInfo)))

        items.add(UItem.asHeader("Кружки"))
        items.add(uCheck(NoctaItem.SCREAMER, "Скримеры в кружках", NoctaTheme.screamerButtons(), linkAlias = "noctaScreamer"))
        items.add(UItem.asShadow("Включает кнопку «😱» на экране записи кружка. Там же выбирается скример, который проигрывается прямо внутри кружка вместе со звуком."))

        items.add(UItem.asHeader(getString(R.string.NoctaDeveloper)))
        items.add(uCheck(NoctaItem.LOGS, getString(R.string.NoctaLogs), getLogging(), icon = R.drawable.msg_bot, linkAlias = "noctaLogs"))
        items.add(uButton(NoctaItem.LOGS_EXPORT, getString(R.string.NoctaLogsExport), linkAlias = "noctaLogsExport"))
        items.add(UItem.asShadow(getString(R.string.NoctaLogsInfo)))

        items.add(UItem.asHeader(getString(R.string.NoctaDonateAuthor)))
        items.add(uButton(NoctaItem.DONATE_50, String.format(getString(R.string.NoctaDonateRow), "50"), linkAlias = "noctaDonate50"))
        items.add(uButton(NoctaItem.DONATE_100, String.format(getString(R.string.NoctaDonateRow), "100"), linkAlias = "noctaDonate100"))
        items.add(uButton(NoctaItem.DONATE_500, String.format(getString(R.string.NoctaDonateRow), "500"), linkAlias = "noctaDonate500"))
        items.add(uButton(NoctaItem.DONATE_1000, String.format(getString(R.string.NoctaDonateRow), "1000"), linkAlias = "noctaDonate1000"))
        items.add(UItem.asShadow(getString(R.string.NoctaDonateInfo)))

        items.add(UItem.asHeader(getString(R.string.NoctaVisual)))
        items.add(uCheck(NoctaItem.FAKE_PREMIUM, getString(R.string.NoctaFakePremium), noctaFakePremium, linkAlias = "noctaFakePremium"))
        items.add(UItem.asShadow(getString(R.string.NoctaVisualInfo)))
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > NoctaItem.entries.size) return
        when (NoctaItem.entries[item.id - 1]) {
            NoctaItem.LITE_MODE -> toggleBooleanSettingAndRefresh(item) {
                NoctaTheme.setLite(it)
                listView.adapter?.update(true)
            }
            NoctaItem.THEME_ACCENT -> showPicker("Акцентный цвет", NoctaTheme.ACCENT_NAMES, NoctaTheme.accentIndex()) { index ->
                NoctaTheme.setAccent(index)
                listView.adapter?.update(true)
            }
            NoctaItem.THEME_CARD -> showPicker("Цвет карточек", NoctaTheme.CARD_NAMES, NoctaTheme.cardIndex()) { index ->
                NoctaTheme.setCard(index)
                listView.adapter?.update(true)
            }
            NoctaItem.THEME_BACKGROUND -> showPicker(
                "Фон меню",
                NoctaTheme.BACKGROUNDS.map { it.name }.toTypedArray(),
                NoctaTheme.backgroundIndex()
            ) { index ->
                NoctaTheme.setBackground(index)
                listView.adapter?.update(true)
            }
            NoctaItem.GIFTS -> presentFragment(NoctaGiftsActivity())
            NoctaItem.GHOST_MODE -> toggleBooleanSettingAndRefresh(item) {
                ghostMode = it
                if (it) NoctaGhost.pushOffline()
            }
            NoctaItem.RU_MODE -> toggleBooleanSettingAndRefresh(item) {
                ruMode = it
                if (it) NoctaProxyController.autoSetup()
            }
            NoctaItem.SOUND_ONCE -> toggleBooleanSettingAndRefresh(item) { alertsOnce = it }
            NoctaItem.SHOW_DELETED_MESSAGES -> toggleBooleanSettingAndRefresh(item) { showDeletedMessages = it }
            NoctaItem.CLEAR_DELETED_MESSAGES -> showClearDeletedDialog()
            NoctaItem.BOT -> presentFragment(NoctaBotActivity())
            NoctaItem.VIP -> presentFragment(NoctaVipActivity())
            NoctaItem.GITHUB_USERNAME -> showGithubUsernameDialog()
            NoctaItem.GITHUB_SHOW -> toggleBooleanSettingAndRefresh(item) {
                showGithubContributions = it
                if (it && githubUsername.isNotEmpty()) {
                    GithubContributions.refresh(githubUsername, true) { }
                }
            }
            NoctaItem.SEARCH_HISTORY -> showSearchHistoryDialog()
            NoctaItem.SEARCH_HISTORY_REMEMBER -> toggleBooleanSettingAndRefresh(item) { searchHistory = it }
            NoctaItem.SOUNDPAD -> toggleBooleanSettingAndRefresh(item) {
                soundpad = it
                if (it) {
                    NoctaSoundpad.ensureFolder()
                    requestSoundpadPermission()
                } else {
                    NoctaSoundpad.stop()
                }
            }
            NoctaItem.SOUNDPAD_FOLDER -> openSoundpadFolder()
            NoctaItem.SCREAMER -> toggleBooleanSettingAndRefresh(item) { NoctaTheme.setScreamerButtons(it) }
            NoctaItem.LOGS -> toggleBooleanSettingAndRefresh(item) { setLogging(it) }
            NoctaItem.LOGS_EXPORT -> exportLogs()
            NoctaItem.STUDIO -> presentFragment(NoctaStudioActivity())
            NoctaItem.DONATE_50 -> openDonateLink(DONATE_50)
            NoctaItem.DONATE_100 -> openDonateLink(DONATE_100)
            NoctaItem.DONATE_500 -> openDonateLink(DONATE_500)
            NoctaItem.DONATE_1000 -> openDonateLink(DONATE_1000)
            NoctaItem.FAKE_PREMIUM -> toggleBooleanSettingAndRefresh(item) {
                noctaFakePremium = it
                syncFakePremium(it)
            }
        }
    }

    private fun syncFakePremium(enabled: Boolean) {
        NoctaGifts.notifyMarksChanged()
        val selfId = UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
        if (!NoctaRanks.isAdmin(selfId)) {
            BulletinFactory.of(this)
                .createSimpleBulletin(
                    R.raw.info,
                    if (enabled) "Fake Premium включён (локально)" else "Fake Premium выключен"
                )
                .show()
            return
        }
        val token = vipGithubToken.trim()
        if (token.isEmpty()) {
            BulletinFactory.of(this)
                .createSimpleBulletin(R.raw.info, "Fake Premium сохранён локально (owner token не задан)")
                .show()
            return
        }
        BulletinFactory.of(this)
            .createSimpleBulletin(R.raw.info, getString(R.string.NoctaGiftsPremiumSync))
            .show()
        Thread({
            val error = NoctaGifts.publishPremium(token, selfId, enabled)
            AndroidUtilities.runOnUIThread {
                val text = if (error == null) {
                    getString(R.string.NoctaGiftsPremiumSynced)
                } else {
                    String.format(getString(R.string.NoctaGiftsPremiumFailed), error)
                }
                BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.info, text)
                    .show()
            }
        }, "NoctaPremiumPublish").apply {
            isDaemon = true
            start()
        }
    }

    private fun requestSoundpadPermission() {
        val activity = parentActivity ?: return
        val permission = if (Build.VERSION.SDK_INT >= 33) {
            android.Manifest.permission.READ_MEDIA_AUDIO
        } else {
            android.Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (activity.checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(arrayOf(permission), 1102)
        }
    }

    private fun openSoundpadFolder() {
        val currentContext = context ?: return
        val dir = NoctaSoundpad.ensureFolder()
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(dir.absolutePath), "resource/folder")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            currentContext.startActivity(intent)
        } catch (t: Throwable) {
            BulletinFactory.of(this)
                .createSimpleBulletin(R.raw.info, "Папка: " + dir.absolutePath)
                .show()
        }
    }

    private fun exportLogs() {
        val currentContext = context ?: return
        if (!getLogging()) {
            setLogging(true)
        }
        val path = NoctaLogExport.export(currentContext)
        if (path != null) {
            BulletinFactory.of(this)
                .createSimpleBulletin(R.raw.info, String.format(getString(R.string.NoctaLogsExportDone), path))
                .show()
        } else {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.NoctaLogsExportFail)).show()
        }
    }

    private fun openDonateLink(url: String) {
        val currentContext = context ?: return
        try {
            currentContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Throwable) {
        }
    }

    private fun showClearDeletedDialog() {
        val currentContext = context ?: return
        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle(getString(R.string.NoctaDeletedClear))
        builder.setMessage(getString(R.string.NoctaDeletedClearConfirm))
        builder.setPositiveButton(getString(R.string.Delete)) { dialog, _ ->
            for (account in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                NoctaDeletedStore.getInstance(account).clearAll(null)
            }
            BulletinFactory.of(this)
                .createSimpleBulletin(R.raw.info, getString(R.string.NoctaDeletedCleared))
                .show()
            dialog.dismiss()
        }
        builder.setNegativeButton(getString(R.string.Cancel), null)
        showDialog(builder.create())
    }

    private fun showSearchHistoryDialog() {
        val currentContext = context ?: return
        val queries = ArrayList(NoctaSearchHistory.list())
        if (queries.isEmpty()) {
            BulletinFactory.of(this)
                .createSimpleBulletin(getString(R.string.NoctaSearchHistoryEmpty), getString(R.string.NoctaSearchHistoryInfo))
                .show()
            return
        }
        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle(getString(R.string.NoctaSearchHistory))
        builder.setItems(queries.toTypedArray()) { dialog, which ->
            val query = queries[which]
            AndroidUtilities.addToClipboard(query)
            BulletinFactory.of(this)
                .createSimpleBulletin(getString(R.string.NoctaSearchHistoryCopied), query)
                .show()
            dialog.dismiss()
        }
        builder.setPositiveButton(getString(R.string.NoctaSearchHistoryClear)) { dialog, _ ->
            NoctaSearchHistory.clear()
            listView.adapter?.update(true)
            dialog.dismiss()
        }
        builder.setNegativeButton(getString(R.string.Cancel), null)
        showDialog(builder.create())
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
                24f, 8f, 24f, 4f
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
                listView.adapter?.update(true)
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
    private fun heroView(): View {
        val ctx = context ?: parentActivity
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = NoctaTheme.heroBackground(AndroidUtilities.dp(22f).toFloat())
            setPadding(AndroidUtilities.dp(18f), AndroidUtilities.dp(14f), AndroidUtilities.dp(18f), AndroidUtilities.dp(14f))
        }
        val title = TextView(ctx).apply {
            text = "🌙 Nocta"
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 22f)
            setTypeface(AndroidUtilities.bold())
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        val sub = TextView(ctx).apply {
            text = "Lite: " + (if (NoctaTheme.isLite()) "ON" else "OFF") + " · Stars: " + NoctaGifts.stars() + " ⭐"
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
            setTextColor(NoctaTheme.accent())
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

    private fun showPicker(title: String, names: Array<String>, selected: Int, onPick: (Int) -> Unit) {
        val currentContext = context ?: return
        val items: Array<CharSequence> = names.map { it as CharSequence }.toTypedArray()
        val builder = AlertDialog.Builder(currentContext, resourceProvider)
        builder.setTitle(title)
        builder.setItems(items) { dialog, which ->
            onPick(which)
            dialog.dismiss()
        }
        builder.setNegativeButton(getString(R.string.Cancel), null)
        showDialog(builder.create())
    }

    private companion object {
        private val DONATE_50 = "https://t.me/\$" + "tgQ5viRf-UhZGAAAbFNeS4t0Pq8"
        private val DONATE_100 = "https://t.me/\$" + "KpNN_SRf-UhaGAAAYwAk9G3MWjM"
        private val DONATE_500 = "https://t.me/\$" + "MSMkMyRf-UhcGAAAES_4cqOr8d4"
        private val DONATE_1000 = "https://t.me/\$" + "0Jcr-iRf-UhdGAAAHzM3fDsnvgM"
    }

}
