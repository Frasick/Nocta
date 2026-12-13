/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.reactions;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;

/**
 * Walks the history of one dialog, finds messages that carry a reaction chosen by us and removes
 * that reaction one by one. The scan is a plain messages.getHistory paging, the removal is a
 * messages.sendReaction without a reaction, which means "clear" on the server.
 */
public class NoctaReactionsCleaner {

    public interface Listener {
        void onProgress(int scanned, int cleared, boolean clearing);
        void onDone(int scanned, int cleared, boolean cancelled);
    }

    private static final int PAGE = 100;

    private final int account;
    private final long dialogId;
    /** How many messages to scan, 0 means the whole history. */
    private final int target;
    private final int delay;
    private final Listener listener;
    private final ArrayList<Integer> ids = new ArrayList<>();

    private boolean cancelled;
    private boolean finished;
    private int cursor;
    private int scanned;
    private int cleared;

    public NoctaReactionsCleaner(int account, long dialogId, int target, int delay, Listener listener) {
        this.account = account;
        this.dialogId = dialogId;
        this.target = target;
        this.delay = Math.max(50, delay);
        this.listener = listener;
    }

    public void start() {
        FileLog.d("Nocta reactions: start dialog=" + dialogId + " target=" + target + " delay=" + delay);
        requestPage();
    }

    public void cancel() {
        cancelled = true;
    }

    private void requestPage() {
        if (cancelled) {
            finish(true);
            return;
        }
        TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
        req.peer = MessagesController.getInstance(account).getInputPeer(dialogId);
        req.limit = PAGE;
        req.offset_id = cursor;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
            if (cancelled) {
                finish(true);
                return;
            }
            if (error != null || !(response instanceof TLRPC.messages_Messages)) {
                FileLog.d("Nocta reactions: history failed error=" + (error == null ? "none" : error.text));
                finish(false);
                return;
            }
            TLRPC.messages_Messages res = (TLRPC.messages_Messages) response;
            int size = res.messages == null ? 0 : res.messages.size();
            for (int i = 0; i < size; i++) {
                TLRPC.Message message = res.messages.get(i);
                if (message == null) {
                    continue;
                }
                cursor = message.id;
                scanned++;
                if (hasOurReaction(message)) {
                    ids.add(message.id);
                }
                if (target > 0 && scanned >= target) {
                    break;
                }
            }
            FileLog.d("Nocta reactions: page size=" + size + " scanned=" + scanned + " found=" + ids.size());
            report(false);
            boolean more = size >= PAGE && (target <= 0 || scanned < target);
            if (more) {
                AndroidUtilities.runOnUIThread(this::requestPage, 80);
            } else {
                startClearing();
            }
        });
    }

    private void startClearing() {
        if (ids.isEmpty()) {
            finish(false);
            return;
        }
        clearAt(0);
    }

    private void clearAt(int index) {
        if (cancelled) {
            finish(true);
            return;
        }
        if (index >= ids.size()) {
            finish(false);
            return;
        }
        TLRPC.TL_messages_sendReaction req = new TLRPC.TL_messages_sendReaction();
        req.peer = MessagesController.getInstance(account).getInputPeer(dialogId);
        req.msg_id = ids.get(index);
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
            if (error == null) {
                cleared++;
            } else {
                FileLog.d("Nocta reactions: clear failed msg=" + req.msg_id + " error=" + error.text);
            }
            if (response instanceof TLRPC.Updates) {
                MessagesController.getInstance(account).processUpdates((TLRPC.Updates) response, false);
            }
            report(true);
            AndroidUtilities.runOnUIThread(() -> clearAt(index + 1), delay);
        });
    }

    private boolean hasOurReaction(TLRPC.Message message) {
        if (message.reactions == null || message.reactions.results == null) {
            return false;
        }
        for (int i = 0; i < message.reactions.results.size(); i++) {
            TLRPC.ReactionCount count = message.reactions.results.get(i);
            if (count.chosen || count instanceof TLRPC.TL_reactionCount && ((TLRPC.TL_reactionCount) count).chosen_order != 0) {
                return true;
            }
        }
        return false;
    }

    private void report(boolean clearing) {
        if (listener != null && !finished) {
            listener.onProgress(scanned, cleared, clearing);
        }
    }

    private void finish(boolean wasCancelled) {
        if (finished) {
            return;
        }
        finished = true;
        if (listener != null) {
            listener.onDone(scanned, cleared, wasCancelled);
        }
    }
}
