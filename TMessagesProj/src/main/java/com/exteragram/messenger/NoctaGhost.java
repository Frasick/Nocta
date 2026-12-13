/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Licensed under the GNU GPL v. 3 or later.

*/

package com.exteragram.messenger;

import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;

/**
 * Ghost mode, done the way AyuGram does it.
 *
 * Instead of dropping packets (which makes the client retry or leaves it half-broken),
 * we intercept them in ConnectionsManager.sendRequestInternal:
 *  - typing packets are dropped entirely;
 *  - account.updateStatus is rewritten to offline = true, so the server never sees us online;
 *  - read receipts are answered with a fake affectedMessages reply, so the UI keeps working
 *    and nothing reaches Telegram.
 */
public final class NoctaGhost {

    private NoctaGhost() {
    }

    public static boolean enabled() {
        return ExteraConfig.getGhostMode();
    }

    public static boolean blockTyping(String requestName) {
        if (requestName == null || !enabled()) {
            return false;
        }
        return requestName.endsWith("setTyping") || requestName.endsWith("setEncryptedTyping");
    }

    /** Read receipts that expect messages.affectedMessages as the reply. */
    public static boolean readNeedsAffected(String requestName) {
        if (requestName == null || !enabled() || requestName.contains("channels_")) {
            return false;
        }
        return requestName.endsWith("readHistory") || requestName.endsWith("readMessageContents");
    }

    /** Read receipts whose callers ignore the answer: drop them silently, no wrong type can leak. */
    public static boolean readSilent(String requestName) {
        if (requestName == null || !enabled()) {
            return false;
        }
        return requestName.endsWith("readHistory")
                || requestName.endsWith("readEncryptedHistory")
                || requestName.endsWith("readDiscussion")
                || requestName.endsWith("readMessageContents")
                || requestName.endsWith("readMentions");
    }

    /** Turn every "I am online" packet into "I am offline". */
    public static void rewriteOffline(TLObject object) {
        if (!enabled() || object == null) {
            return;
        }
        if (object instanceof TL_account.updateStatus) {
            ((TL_account.updateStatus) object).offline = true;
        }
    }

    /** Stand-in answer for a swallowed read receipt. */
    public static TLRPC.TL_messages_affectedMessages fakeAffected() {
        TLRPC.TL_messages_affectedMessages result = new TLRPC.TL_messages_affectedMessages();
        result.pts = -1;
        result.pts_count = 0;
        return result;
    }

    /** Tell the server we are offline right now. */
    public static void pushOffline() {
        if (!enabled()) {
            return;
        }
        int account = UserConfig.selectedAccount;
        TL_account.updateStatus req = new TL_account.updateStatus();
        req.offline = true;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
        });
    }
}
