/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package org.telegram.messenger;

import com.exteragram.messenger.nocta.NoctaGifts;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;

/*
 * Nocta: synthetic gift service messages, stored on this device only.
 * They never reach Telegram servers, so users without Nocta see nothing.
 */
public class NoctaGiftMessages {

    public interface LoadCallback {
        void onLoaded(long dialogId, ArrayList<TLRPC.Message> messages);
    }

    private static final Object LOCK = new Object();
    private static final String FILE_NAME = "nocta_gift_messages.json";
    private static ArrayList<Entry> entries;
    private static int version;

    private static final class Entry {
        long dialog;
        int mid;
        int date;
        String kind;
        String backdrop;
        String pattern;
        String model;
        String attr;
        long from;
        long to;
        boolean out;
        int level;
        String traits;
        boolean upgraded;
        long number;
        String fromName;
        String fromUsername;

        JSONObject toJson() {
            final JSONObject object = new JSONObject();
            try {
                object.put("dialog", dialog);
                object.put("mid", mid);
                object.put("date", date);
                object.put("kind", kind);
                object.put("backdrop", backdrop);
                object.put("pattern", pattern);
                object.put("model", model);
                object.put("attr", attr);
                object.put("from", from);
                object.put("to", to);
                object.put("out", out);
                object.put("level", level);
                object.put("traits", traits == null ? "" : traits);
                object.put("upgraded", upgraded);
                object.put("number", number);
                object.put("fromName", fromName == null ? "" : fromName);
                object.put("fromUsername", fromUsername == null ? "" : fromUsername);
            } catch (Throwable ignore) {
            }
            return object;
        }

        static Entry fromJson(JSONObject object) {
            if (object == null) {
                return null;
            }
            final Entry e = new Entry();
            e.dialog = object.optLong("dialog", 0);
            e.mid = object.optInt("mid", 0);
            e.date = object.optInt("date", 0);
            e.kind = object.optString("kind", "");
            e.backdrop = object.optString("backdrop", "midnight");
            e.pattern = object.optString("pattern", "plain");
            e.model = object.optString("model", "classic");
            e.attr = object.optString("attr", "original");
            e.from = object.optLong("from", 0);
            e.to = object.optLong("to", 0);
            e.out = object.optBoolean("out", false);
            e.level = object.optInt("level", 0);
            e.traits = object.optString("traits", "");
            e.upgraded = object.optBoolean("upgraded", false);
            e.number = object.optLong("number", 0);
            e.fromName = object.optString("fromName", "");
            e.fromUsername = object.optString("fromUsername", "");
            if (e.dialog == 0 || e.mid == 0 || e.kind == null || e.kind.isEmpty()) {
                return null;
            }
            return e;
        }
    }

    private NoctaGiftMessages() {
    }

    public static int version() {
        synchronized (LOCK) {
            ensureLoaded();
            return version;
        }
    }

    public static boolean add(long dialogId, NoctaGifts.GiftRecord record, boolean outgoing) {
        if (dialogId == 0 || record == null) {
            return false;
        }
        synchronized (LOCK) {
            ensureLoaded();
            if (!addInternal(dialogId, record, outgoing)) {
                return false;
            }
            version++;
            save();
            FileLog.d("Nocta gift message: saved " + record.kind + " in " + dialogId);
            return true;
        }
    }

    public static int syncRemote() {
        final int account = UserConfig.selectedAccount;
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        if (selfId <= 0) {
            return 0;
        }
        final HashMap<Long, List<NoctaGifts.GiftRecord>> owners = NoctaGifts.remoteOwners();
        int added = 0;
        synchronized (LOCK) {
            ensureLoaded();
            final Iterator<Long> keys = owners.keySet().iterator();
            while (keys.hasNext()) {
                final long owner = keys.next();
                if (owner <= 0) {
                    continue;
                }
                final List<NoctaGifts.GiftRecord> list = owners.get(owner);
                if (list == null) {
                    continue;
                }
                for (int a = 0; a < list.size(); a++) {
                    final NoctaGifts.GiftRecord record = list.get(a);
                    if (record == null || record.from <= 0) {
                        continue;
                    }
                    if (owner == selfId && record.from != selfId) {
                        if (addInternal(record.from, record, false)) {
                            added++;
                        }
                    } else if (record.from == selfId && owner != selfId) {
                        if (addInternal(owner, record, true)) {
                            added++;
                        }
                    }
                }
            }
            if (added > 0) {
                version++;
                save();
                FileLog.d("Nocta gift messages: synced " + added + " from shared state");
            }
        }
        return added;
    }

    public static void load(long dialogId, LoadCallback callback) {
        final ArrayList<TLRPC.Message> messages = new ArrayList<>();
        if (dialogId != 0) {
            synchronized (LOCK) {
                ensureLoaded();
                for (int a = 0; a < entries.size(); a++) {
                    final Entry entry = entries.get(a);
                    if (entry != null && entry.dialog == dialogId) {
                        final TLRPC.Message message = build(entry);
                        if (message != null) {
                            messages.add(message);
                        }
                    }
                }
            }
        }
        if (callback != null) {
            callback.onLoaded(dialogId, messages);
        }
    }

    private static boolean addInternal(long dialogId, NoctaGifts.GiftRecord record, boolean outgoing) {
        final int mid = midFor(dialogId, record);
        for (int a = 0; a < entries.size(); a++) {
            final Entry old = entries.get(a);
            if (old != null && old.mid == mid) {
                return false;
            }
        }
        final Entry e = new Entry();
        e.dialog = dialogId;
        e.mid = mid;
        e.date = (int) Math.max(0L, (record.ts > 0 ? record.ts : System.currentTimeMillis()) / 1000L);
        e.kind = record.kind;
        e.backdrop = record.backdrop;
        e.pattern = record.pattern;
        e.model = record.model;
        e.attr = record.attr;
        e.from = record.from > 0 ? record.from : UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        e.to = outgoing ? dialogId : UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        e.out = outgoing;
        e.level = record.level;
        e.traits = record.traits;
        e.upgraded = record.isUpgraded;
        e.number = record.collectibleNumber;
        e.fromName = record.fromName;
        e.fromUsername = record.fromUsername;
        entries.add(e);
        return true;
    }

    private static int midFor(long dialogId, NoctaGifts.GiftRecord record) {
        int hash = record.key().hashCode() * 31 + Long.valueOf(dialogId).hashCode();
        int id = hash & 0x7fffffff;
        if (id < 1000000) {
            id += 1000000;
        }
        return -id;
    }

    /** Keeps locally stored gift messages in sync with a completed upgrade. */
    public static void updateUpgraded(NoctaGifts.GiftRecord oldRecord, NoctaGifts.GiftRecord newRecord) {
        if (oldRecord == null || newRecord == null) {
            return;
        }
        synchronized (LOCK) {
            ensureLoaded();
            boolean changed = false;
            for (int a = 0; a < entries.size(); a++) {
                final Entry e = entries.get(a);
                if (e == null || !e.kind.equals(oldRecord.kind) || e.from != oldRecord.from) {
                    continue;
                }
                if (Math.abs(e.date * 1000L - oldRecord.ts) > 2000L && oldRecord.ts > 0) {
                    continue;
                }
                e.backdrop = newRecord.backdrop;
                e.pattern = newRecord.pattern;
                e.model = newRecord.model;
                e.attr = newRecord.attr;
                e.level = newRecord.level;
                e.traits = newRecord.traits;
                e.upgraded = newRecord.isUpgraded || newRecord.level > 0;
                e.number = newRecord.collectibleNumber;
                e.fromName = newRecord.fromName;
                e.fromUsername = newRecord.fromUsername;
                changed = true;
            }
            if (changed) {
                version++;
                save();
                FileLog.d("Nocta gift messages: upgraded records updated");
            }
        }
    }

    private static TLRPC.Message build(Entry e) {
        try {
            final NoctaGifts.GiftRecord record = new NoctaGifts.GiftRecord(
                    e.kind,
                    e.backdrop,
                    e.pattern,
                    e.model,
                    e.attr,
                    e.from,
                    (long) e.date * 1000L,
                    e.fromName,
                    e.fromUsername,
                    e.level,
                    e.traits == null ? "" : e.traits,
                    e.upgraded || e.level > 0,
                    e.number
            );
            final TL_stars.SavedStarGift saved = NoctaGifts.syntheticGift(0, record);
            final TLRPC.TL_messageService message = new TLRPC.TL_messageService();
            message.id = e.mid;
            message.date = e.date;
            message.dialog_id = e.dialog;
            message.out = e.out;
            message.from_id = peer(e.from);
            message.peer_id = peer(e.dialog);
            final TLRPC.TL_messageActionStarGift action = new TLRPC.TL_messageActionStarGift();
            action.gift = saved == null ? null : saved.gift;
            action.gift_num = 1;
            action.convert_stars = 0;
            action.saved = true;
            action.forceIn = !e.out;
            action.from_id = peer(e.from);
            action.to_id = peer(e.to);
            action.message = new TLRPC.TL_textWithEntities();
            action.message.text = "";
            message.action = action;
            return message;
        } catch (Throwable e2) {
            FileLog.e(e2);
            return null;
        }
    }

    private static TLRPC.Peer peer(long id) {
        if (id < 0) {
            final TLRPC.TL_peerChannel peer = new TLRPC.TL_peerChannel();
            peer.channel_id = -id;
            return peer;
        }
        final TLRPC.TL_peerUser peer = new TLRPC.TL_peerUser();
        peer.user_id = id;
        return peer;
    }

    private static void ensureLoaded() {
        if (entries != null) {
            return;
        }
        entries = new ArrayList<>();
        version = 0;
        FileInputStream input = null;
        try {
            final File file = file();
            if (!file.exists()) {
                return;
            }
            input = new FileInputStream(file);
            final BufferedReader reader = new BufferedReader(new InputStreamReader(input, "UTF-8"));
            final StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line);
            }
            final JSONObject root = new JSONObject(builder.toString());
            version = root.optInt("version", 0);
            final JSONArray items = root.optJSONArray("items");
            if (items != null) {
                for (int a = 0; a < items.length(); a++) {
                    final Entry e = Entry.fromJson(items.optJSONObject(a));
                    if (e != null) {
                        entries.add(e);
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            try {
                if (input != null) input.close();
            } catch (Throwable ignore) {
            }
        }
    }

    private static void save() {
        FileOutputStream output = null;
        try {
            final JSONObject root = new JSONObject();
            root.put("version", version);
            final JSONArray items = new JSONArray();
            for (int a = 0; a < entries.size(); a++) {
                final Entry e = entries.get(a);
                if (e != null) {
                    items.put(e.toJson());
                }
            }
            root.put("items", items);
            output = new FileOutputStream(file());
            final OutputStreamWriter writer = new OutputStreamWriter(output, "UTF-8");
            writer.write(root.toString());
            writer.close();
            output = null;
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            try {
                if (output != null) output.close();
            } catch (Throwable ignore) {
            }
        }
    }

    private static File file() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), FILE_NAME);
    }
}
