/*

 This is the source code of exteraGram for Android.

 We do not and cannot prevent the use of our code,
 but be respectful and credit the original author.

 Copyright @exteraGram, 2022-2026

 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences

import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import com.exteragram.messenger.plugins.PluginsController
import com.exteragram.messenger.plugins.ui.PluginsActivity
import com.exteragram.messenger.preferences.appearance.AppearancePreferencesActivity
import com.exteragram.messenger.preferences.chats.ChatsPreferencesActivity
import com.exteragram.messenger.preferences.components.CommunityCardCell
import com.exteragram.messenger.preferences.components.HeaderSettingsCell
import com.exteragram.messenger.nocta.NoctaBackdropView
import com.exteragram.messenger.nocta.NoctaUi
import com.exteragram.messenger.useSystemIconShape
import com.exteragram.messenger.utils.addIf
import com.exteragram.messenger.utils.system.VibratorUtils
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.BuildVars
import org.telegram.messenger.LocaleController.formatPluralString
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.R
import org.telegram.messenger.browser.Browser
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ActionBar.ActionBar
import org.telegram.ui.Components.ItemOptions
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import org.telegram.ui.LaunchActivity
import org.telegram.ui.community.CommunitySheet
import java.util.ArrayList

class MainPreferencesActivity : BasePreferencesActivity(), NotificationCenter.NotificationCenterDelegate {

    enum class PreferenceItem {
        HEADER_CELL,
        GENERAL_CATEGORY,
        APPEARANCE_CATEGORY,
        CHATS_CATEGORY,
        PLUGINS_CATEGORY,
        NOCTA_CATEGORY,
        OTHER_CATEGORY,
        CHANNEL,
        FORUM,
        CROWDIN,
        COMMUNITY,
        SOURCE_CODE,
        NOCTA_TELEGRAM;

        val id: Int = ordinal + 1
    }

    private lateinit var headerSettingsCell: HeaderSettingsCell
    private var communityRequested = false
    private var customContent: LinearLayout? = null
    private var customBack: View? = null

    override fun getTitle(): String = getString(R.string.Preferences)
    override fun needHideTitle(): Boolean = true

    override fun useCustomLayout(): Boolean = true

    override fun isLightStatusBar(): Boolean = false

    override fun onInsets(left: Int, top: Int, right: Int, bottom: Int) {
        if (customContent != null) {
            applyCustomInsets(top, bottom)
        } else {
            super.onInsets(left, top, right, bottom)
        }
    }

    private fun applyCustomInsets(top: Int, bottom: Int) {
        val content = customContent ?: return
        content.setPadding(NoctaUi.dp(14f), top + NoctaUi.dp(70f), NoctaUi.dp(14f), NoctaUi.dp(120f) + bottom)
        val backLp = customBack?.layoutParams as? FrameLayout.LayoutParams
        if (backLp != null) {
            backLp.topMargin = top + NoctaUi.dp(10f)
            customBack?.layoutParams = backLp
        }
    }

    override fun createCustomView(context: Context): View {
        val root = FrameLayout(context)
        root.addView(NoctaBackdropView(context), FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val scroll = ScrollView(context)
        scroll.isFillViewport = true
        scroll.overScrollMode = View.OVER_SCROLL_NEVER
        scroll.isVerticalScrollBarEnabled = false
        scroll.clipToPadding = false

        val content = LinearLayout(context)
        content.orientation = LinearLayout.VERTICAL
        content.gravity = Gravity.CENTER_HORIZONTAL
        customContent = content
        scroll.addView(content, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))

        val icon = ImageView(context)
        try {
            icon.setImageDrawable(context.packageManager.getApplicationIcon(context.packageName))
        } catch (t: Throwable) {
            icon.setImageResource(R.drawable.ic_nocta_foreground)
            icon.setBackgroundColor(ContextCompat.getColor(context, R.color.ic_nocta_background))
        }
        icon.scaleType = ImageView.ScaleType.CENTER_CROP
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            icon.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, NoctaUi.dp(24f).toFloat())
                }
            }
            icon.clipToOutline = true
        }
        content.addView(icon, LinearLayout.LayoutParams(NoctaUi.dp(92f), NoctaUi.dp(92f)))

        val title = TextView(context)
        title.text = getString(R.string.exteraAppName)
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 32f)
        title.typeface = AndroidUtilities.bold()
        title.setTextColor(0xFFFFFFFF.toInt())
        title.gravity = Gravity.CENTER
        title.includeFontPadding = false
        val titleLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        titleLp.topMargin = NoctaUi.dp(16f)
        content.addView(title, titleLp)

        val versionText = try {
            val appContext = ApplicationLoader.applicationContext
            val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            BuildVars.BUILD_VERSION_STRING + " (" + PackageInfoCompat.getLongVersionCode(info) + ")"
        } catch (t: Throwable) {
            BuildVars.BUILD_VERSION_STRING
        }
        val version = TextView(context)
        version.text = versionText
        version.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
        version.setTextColor(0xFF9FB4FF.toInt())
        version.gravity = Gravity.CENTER
        version.includeFontPadding = false
        val versionLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        versionLp.topMargin = NoctaUi.dp(6f)
        content.addView(version, versionLp)

        val section = NoctaUi.makeSectionLabel(context, getString(R.string.Categories))
        val sectionLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        sectionLp.topMargin = NoctaUi.dp(30f)
        sectionLp.bottomMargin = NoctaUi.dp(12f)
        sectionLp.leftMargin = NoctaUi.dp(10f)
        content.addView(section, sectionLp)

        val card = NoctaUi.makeCard(context)
        fun addRow(text: CharSequence, iconRes: Int, highlighted: Boolean, click: () -> Unit) {
            val row = NoctaUi.makeRow(context, text, iconRes, highlighted) { click() }
            card.addView(row, NoctaUi.rowParams())
        }
        addRow(getString(R.string.Nocta), R.drawable.ic_nocta_row, true) {
            presentFragment(NoctaPreferencesActivity())
        }
        addRow(getString(R.string.General), R.drawable.msg_media, false) {
            presentFragment(GeneralPreferencesActivity())
        }
        addRow(getString(R.string.Appearance), R.drawable.msg_theme, false) {
            presentFragment(AppearancePreferencesActivity())
        }
        addRow(getString(R.string.SearchAllChatsShort), R.drawable.msg_discussion, false) {
            presentFragment(ChatsPreferencesActivity())
        }
        if (PluginsController.isPluginEngineSupported()) {
            addRow(getString(R.string.Plugins), R.drawable.msg_plugins, false) {
                presentFragment(PluginsActivity())
            }
        }
        addRow(getString(R.string.LocalOther), R.drawable.msg_fave, false) {
            presentFragment(OtherPreferencesActivity())
        }
        content.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val linksSection = NoctaUi.makeSectionLabel(context, getString(R.string.Links))
        val linksSectionLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        linksSectionLp.topMargin = NoctaUi.dp(22f)
        linksSectionLp.bottomMargin = NoctaUi.dp(12f)
        linksSectionLp.leftMargin = NoctaUi.dp(10f)
        content.addView(linksSection, linksSectionLp)

        val linksCard = NoctaUi.makeCard(context)
        fun addLink(text: CharSequence, iconRes: Int, click: () -> Unit) {
            val row = NoctaUi.makeRow(context, text, iconRes, false) { click() }
            linksCard.addView(row, NoctaUi.rowParams())
        }
        addLink("GitHub", R.drawable.ic_nocta_github) {
            Browser.openUrl(parentActivity, "https://github.com/" + GITHUB_USERNAME)
        }
        addLink("Telegram", R.drawable.ic_nocta_telegram) {
            Browser.openUrl(parentActivity, "https://t.me/NoctaTelegram")
        }
        addLink(getString(R.string.Crowdin), R.drawable.msg_translate) {
            Browser.openUrl(parentActivity, "https://crowdin.com/project/exteralocales")
        }
        addLink(getString(R.string.SourceCode), R.drawable.msg_delete) {
            Browser.openUrl(parentActivity, "https://github.com/exteraSquad/exteraGram")
        }
        content.addView(linksCard, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val back = FrameLayout(context)
        back.background = NoctaUi.circle(0x99101830.toInt(), 0x26FFFFFF)
        val backIcon = ImageView(context)
        backIcon.setImageResource(R.drawable.ic_ab_back)
        backIcon.setColorFilter(0xFFFFFFFF.toInt())
        backIcon.scaleType = ImageView.ScaleType.CENTER_INSIDE
        backIcon.setPadding(NoctaUi.dp(11f), NoctaUi.dp(11f), NoctaUi.dp(11f), NoctaUi.dp(11f))
        back.addView(backIcon, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        back.setOnClickListener { finishFragment() }
        customBack = back
        val backLp = FrameLayout.LayoutParams(NoctaUi.dp(44f), NoctaUi.dp(44f), Gravity.TOP or Gravity.START)
        backLp.leftMargin = NoctaUi.dp(16f)
        backLp.topMargin = NoctaUi.dp(10f)
        root.addView(back, backLp)

        root.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        back.bringToFront()
        applyCustomInsets(AndroidUtilities.statusBarHeight, AndroidUtilities.navigationBarHeight)
        return root
    }

    override fun onFragmentCreate(): Boolean {
        notificationCenter.addWeakObserver(this, NotificationCenter.chatInfoDidLoad)
        return super.onFragmentCreate()
    }

    override fun onFragmentDestroy() {
        notificationCenter.removeObserver(this, NotificationCenter.chatInfoDidLoad)
        super.onFragmentDestroy()
    }

    override fun createView(context: Context): View {
        headerSettingsCell = HeaderSettingsCell(context)
        fragmentView = super.createView(context)
        actionBar.visibility = View.GONE
        actionBar.setAddToContainer(false)
        if (parentLayout?.isRightLayout == true) actionBar.setBackButtonImage(R.drawable.ic_ab_close)
        requestCommunity()
        return fragmentView
    }

    override fun fillItems(items: ArrayList<UItem>, adapter: UniversalAdapter) {
        items.add(UItem.asCustomShadow(headerSettingsCell, 198).setId(PreferenceItem.HEADER_CELL.id))

        items.add(uButton(PreferenceItem.NOCTA_CATEGORY, getString(R.string.Nocta), R.drawable.ic_nocta_row, linkAlias = "nocta"))
        items.add(UItem.asShadow())
        items.add(UItem.asHeader(getString(R.string.Categories)))
        items.add(uButton(PreferenceItem.GENERAL_CATEGORY, getString(R.string.General), R.drawable.msg_media, linkAlias = "general"))
        items.add(uButton(PreferenceItem.APPEARANCE_CATEGORY, getString(R.string.Appearance), R.drawable.msg_theme, linkAlias = "appearance"))
        items.add(uButton(PreferenceItem.CHATS_CATEGORY, getString(R.string.SearchAllChatsShort), R.drawable.msg_discussion, linkAlias = "chats"))
        items.addIf(PluginsController.isPluginEngineSupported(), uButton(PreferenceItem.PLUGINS_CATEGORY, getString(R.string.Plugins), R.drawable.msg_plugins, linkAlias = "plugins"))
        items.add(uButton(PreferenceItem.OTHER_CATEGORY, getString(R.string.LocalOther), R.drawable.msg_fave, linkAlias = "other"))
        items.add(UItem.asShadow())

        items.add(UItem.asHeader(getString(R.string.Links)))
        items.add(
            CommunityCardCell.Factory.of(
                PreferenceItem.COMMUNITY.id,
                context?.getDrawable(R.drawable.ic_nocta_github),
                "GitHub",
                "@$GITHUB_USERNAME · github.com/$GITHUB_USERNAME"
            ).setLinkAlias("community", this)
        )
        items.add(
            CommunityCardCell.Factory.of(
                PreferenceItem.NOCTA_TELEGRAM.id,
                context?.getDrawable(R.drawable.ic_nocta_telegram),
                "Telegram",
                "t.me/NoctaTelegram"
            ).setLinkAlias("noctaTelegram", this)
        )
        items.add(uButton(PreferenceItem.CROWDIN, getString(R.string.Crowdin), R.drawable.msg_translate, "Crowdin", linkAlias = "crowdin"))
        items.add(uButton(PreferenceItem.SOURCE_CODE, getString(R.string.SourceCode), R.drawable.msg_delete, "GitHub", showDivider = false, linkAlias = "sourceCode"))
        items.add(UItem.asShadow())
    }

    override fun onClick(item: UItem, view: View, position: Int, x: Float, y: Float) {
        if (item.id <= 0 || item.id > PreferenceItem.entries.size) return
        val clickedItem = PreferenceItem.entries[item.id - 1]
        when (clickedItem) {
            PreferenceItem.HEADER_CELL -> if (!BuildVars.PM_BUILD) (parentActivity as? LaunchActivity)?.checkAppUpdate(true)
            PreferenceItem.GENERAL_CATEGORY -> presentFragment(GeneralPreferencesActivity())
            PreferenceItem.APPEARANCE_CATEGORY -> presentFragment(AppearancePreferencesActivity())
            PreferenceItem.CHATS_CATEGORY -> presentFragment(ChatsPreferencesActivity())
            PreferenceItem.PLUGINS_CATEGORY -> presentFragment(PluginsActivity())
            PreferenceItem.NOCTA_CATEGORY -> presentFragment(NoctaPreferencesActivity())
            PreferenceItem.OTHER_CATEGORY -> presentFragment(OtherPreferencesActivity())
            PreferenceItem.CHANNEL -> messagesController.openByUserName(CHANNEL_USERNAME, this, 1)
            PreferenceItem.FORUM -> messagesController.openByUserName(FORUM_USERNAME, this, 1)
            PreferenceItem.COMMUNITY -> Browser.openUrl(parentActivity, "https://github.com/$GITHUB_USERNAME")
            PreferenceItem.CROWDIN -> Browser.openUrl(parentActivity, "https://crowdin.com/project/exteralocales")
            PreferenceItem.SOURCE_CODE -> Browser.openUrl(parentActivity, "https://github.com/exteraSquad/exteraGram")
            PreferenceItem.NOCTA_TELEGRAM -> Browser.openUrl(parentActivity, "https://t.me/NoctaTelegram")
        }
    }

    override fun onLongClick(item: UItem, view: View, position: Int, x: Float, y: Float): Boolean {
        if (item.id <= 0 || item.id > PreferenceItem.entries.size) return false
        val clickedItem = PreferenceItem.entries[item.id - 1]
        if (clickedItem == PreferenceItem.HEADER_CELL) {
            useSystemIconShape = !useSystemIconShape
            view.performHapticFeedback(VibratorUtils.getType(HapticFeedbackConstants.KEYBOARD_TAP), HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING)
            view.invalidate()
            return true
        }
        return super.onLongClick(item, view, position, x, y)
    }

    override fun didReceivedNotification(id: Int, account: Int, vararg args: Any?) {
        if (id != NotificationCenter.chatInfoDidLoad) return
        val chatFull = args.getOrNull(0) as? TLRPC.ChatFull ?: return
        val source = findChat(COMMUNITY_SOURCE_USERNAME) ?: return
        if (chatFull.id == source.id || chatFull.id == source.linked_community_id) {
            findCommunity()?.let { if (chatFull.id == source.id) loadCommunityInfo(it) }
            refreshList()
        }
    }

    private fun showCommunityOptions(view: View) {
        ItemOptions.makeOptions(this, view).apply {
            add(R.drawable.msg_channel, getString(R.string.ProfileChannel)) {
                messagesController.openByUserName(CHANNEL_USERNAME, this@MainPreferencesActivity, 1)
            }
            add(R.drawable.msg_groups, getString(R.string.SearchAllChatsShort)) {
                messagesController.openByUserName(FORUM_USERNAME, this@MainPreferencesActivity, 1)
            }
            setScrimViewBackground(listView.getClipBackground(view))
            setDismissOnMoveOutside(true)
            show()
        }
    }

    private fun findChat(username: String): TLRPC.Chat? = messagesController.getUserOrChat(username) as? TLRPC.Chat

    private fun findChannel(): TLRPC.Chat? = findChat(CHANNEL_USERNAME)

    private fun findCommunity(): TLRPC.Chat? =
        findChat(COMMUNITY_SOURCE_USERNAME)?.linked_community_id?.takeIf { it != 0L }?.let(messagesController::getChat)

    private fun requestCommunity() {
        if (communityRequested) return
        communityRequested = true
        if (findChannel() == null) {
            messagesController.userNameResolver.resolve(CHANNEL_USERNAME) { _ ->
                if (listView == null || listView.adapter == null) return@resolve
                if (findChannel() != null) refreshList()
            }
        }
        val source = findChat(COMMUNITY_SOURCE_USERNAME)
        if (source != null) {
            requestCommunity(source)
            return
        }
        messagesController.userNameResolver.resolve(COMMUNITY_SOURCE_USERNAME) { _ ->
            if (listView == null || listView.adapter == null) return@resolve
            val resolved = findChat(COMMUNITY_SOURCE_USERNAME) ?: return@resolve
            requestCommunity(resolved)
            refreshList()
        }
    }

    private fun requestCommunity(source: TLRPC.Chat) {
        if (source.linked_community_id == 0L) return
        val community = messagesController.getChat(source.linked_community_id)
        if (community == null) {
            messagesController.loadFullChat(source.id, classGuid, false)
        } else {
            loadCommunityInfo(community)
        }
    }

    private fun loadCommunityInfo(community: TLRPC.Chat) {
        if (messagesController.getChatFull(community.id) == null) {
            messagesController.loadFullChat(community.id, classGuid, false)
        }
    }

    override fun getListTopPadding(topInset: Int): Int =
        topInset + ActionBar.getCurrentActionBarHeight() - AndroidUtilities.dp(20f)

    private companion object {
        const val GITHUB_USERNAME = "Frasick"
        const val CHANNEL_USERNAME = "exteraGram"
        const val FORUM_USERNAME = "exteraForum"
        const val COMMUNITY_SOURCE_USERNAME = "exteraDevLog"
    }
}
