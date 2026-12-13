/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.preferences

import android.view.View
import com.exteragram.messenger.*
import com.exteragram.messenger.proxy.NoctaProxyController
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.ui.Components.UItem
import org.telegram.ui.Components.UniversalAdapter
import java.util.ArrayList

class NoctaPreferencesActivity : BasePreferencesActivity() {

    enum class NoctaItem {
        GHOST_MODE,
        RU_MODE,
        SOUND_ONCE,
        LOGS;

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
        }
    }
}
