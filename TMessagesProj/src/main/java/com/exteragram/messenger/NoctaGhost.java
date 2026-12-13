/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.tl.TL_account;

/**
 * Ghost mode, request level.
 *
 * Every outgoing request goes through ConnectionsManager.sendRequestInternal, so blocking it there
 * catches all the paths an app can take to tell Telegram that someone is alive: status updates,
 * typing, and read receipts. The old per-call checks in MessagesController missed a few of them.
 */
public final class NoctaGhost {

    private static volatile boolean offlineAllowed;

    private NoctaGhost() {
    }

    public static boolean shouldBlock(String requestName) {
        if (requestName == null || !ExteraConfig.getGhostMode()) {
            return false;
        }
        if (requestName.endsWith("updateStatus")) {
            if (offlineAllowed) {
                offlineAllowed = false;
                return false;
            }
            return true;
        }
        return requestName.endsWith("setTyping")
                || requestName.endsWith("setEncryptedTyping")
                || requestName.endsWith("readHistory")
                || requestName.endsWith("readMessageContents")
                || requestName.endsWith("readDiscussion")
                || requestName.endsWith("readMentions");
    }

    /** Tell the server we are offline right now, then block status updates again. */
    public static void pushOffline() {
        if (!ExteraConfig.getGhostMode()) {
            return;
        }
        final int account = UserConfig.selectedAccount;
        offlineAllowed = true;
        TL_account.updateStatus req = new TL_account.updateStatus();
        req.offline = true;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
        });
        AndroidUtilities.runOnUIThread(() -> offlineAllowed = false, 3000);
    }
}
