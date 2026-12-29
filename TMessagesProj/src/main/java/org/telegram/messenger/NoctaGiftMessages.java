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
        long timestamp;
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
            object.put("ts", timestamp);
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
            e.timestamp = Math.max(0L, object.optLong("ts", 0L));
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

    private static NoctaGifts.GiftRecord recordOf(Entry e) {
        if (e == null) {
            return null;
        }
        return new NoctaGifts.GiftRecord(
                e.kind,
                e.backdrop,
                e.pattern,
                e.model,
                e.attr,
                e.from,
                timestampOf(e),
                e.fromName,
                e.fromUsername,
                e.level,
                e.traits == null ? "" : e.traits,
                e.upgraded || e.level > 0,
                e.number
        );
    }

    private static boolean sameStr(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    private static long timestampOf(Entry entry) {
        if (entry == null) {
            return 0L;
        }
        if (entry.timestamp > 0L) {
            return entry.timestamp;
        }
        return Math.max(0L, (long) entry.date * 1000L);
    }

    private static boolean matchesRecord(Entry e, NoctaGifts.GiftRecord record) {
        if (e == null || record == null || e.kind == null || !e.kind.equals(record.kind)) {
            return false;
        }
        if (e.number > 0 && record.collectibleNumber > 0 && e.number != record.collectibleNumber) {
            return false;
        }
        if (record.ts > 0L) {
            if (e.timestamp > 0L) {
                if (e.timestamp != record.ts) {
                    return false;
                }
            } else if (e.date > 0) {
                if (e.date != (int) (record.ts / 1000L)) {
                    return false;
                }
            }
        } else if (record.collectibleNumber > 0 && e.number > 0 && e.number != record.collectibleNumber) {
            return false;
        }
        return e.from <= 0 || record.from <= 0 || e.from == record.from;
    }

    private static boolean matchesEntry(Entry e, long dialogId, NoctaGifts.GiftRecord record) {
        return e != null && e.dialog == dialogId && matchesRecord(e, record);
    }

    private static boolean sameLoadedEntry(Entry a, Entry b) {
        if (a == null || b == null || a.dialog != b.dialog || a.kind == null || !a.kind.equals(b.kind)) {
            return false;
        }
        if (a.timestamp > 0L && b.timestamp > 0L) {
            if (a.timestamp != b.timestamp) {
                return false;
            }
        } else if (a.number > 0 && b.number > 0) {
            if (a.number != b.number) {
                return false;
            }
        } else if (a.date > 0 && b.date > 0) {
            if (a.date != b.date) {
                return false;
            }
        }
        return a.from <= 0 || b.from <= 0 || a.from == b.from;
    }

    private static NoctaGifts.GiftRecord mergeForEntry(NoctaGifts.GiftRecord existing, NoctaGifts.GiftRecord incoming, boolean takeIncoming) {
        if (existing == null) {
            return incoming;
        }
        if (incoming == null) {
            return existing;
        }
        if (!takeIncoming) {
            return NoctaGifts.GiftRecord.prefer(existing, incoming);
        }
        NoctaGifts.GiftRecord result = incoming;
        if (result.from <= 0 && existing.from > 0) {
            result = result.withSender(existing.from,
                    result.fromName.isEmpty() ? existing.fromName : result.fromName,
                    result.fromUsername.isEmpty() ? existing.fromUsername : result.fromUsername);
        } else if ((result.fromName.isEmpty() && !existing.fromName.isEmpty())
                || (result.fromUsername.isEmpty() && !existing.fromUsername.isEmpty())) {
            result = result.withSenderInfo(
                    result.fromName.isEmpty() ? existing.fromName : result.fromName,
                    result.fromUsername.isEmpty() ? existing.fromUsername : result.fromUsername);
        }
        return result;
    }

    private static boolean fillEntry(Entry e, long dialogId, NoctaGifts.GiftRecord record, boolean outgoing, boolean existing, boolean takeIncoming) {
        if (e == null || record == null) {
            return false;
        }
        final long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
        NoctaGifts.GiftRecord chosen = record;
        if (existing) {
            chosen = mergeForEntry(recordOf(e), record, takeIncoming);
        }
        final long newFrom = chosen.from > 0 ? chosen.from : (existing && e.from > 0 ? e.from : selfId);
        final long newTo = existing && e.to > 0 ? e.to : (outgoing ? dialogId : selfId);
        final boolean newOut = existing ? e.out : outgoing;
        final long incomingTimestamp = Math.max(0L, record.ts);
        final long newTimestamp = existing && e.timestamp > 0L ? e.timestamp : incomingTimestamp;
        final int newDate;
        if (newTimestamp > 0L) {
            newDate = (int) (newTimestamp / 1000L);
        } else {
            newDate = existing ? e.date : 0;
        }
        final String newKind = chosen.kind == null ? "" : chosen.kind;
        final String newBackdrop = chosen.backdrop;
        final String newPattern = chosen.pattern;
        final String newModel = chosen.model;
        final String newAttr = chosen.attr;
        final String newTraits = chosen.traits == null ? "" : chosen.traits;
        final String newFromName = chosen.fromName == null ? "" : chosen.fromName;
        final String newFromUsername = chosen.fromUsername == null ? "" : chosen.fromUsername;
        final int newLevel = chosen.level;
        final boolean newUpgraded = chosen.isUpgraded || chosen.level > 0;
        final long newNumber = chosen.collectibleNumber;
        boolean changed = false;
        if (e.timestamp != newTimestamp) {
            e.timestamp = newTimestamp;
            changed = true;
        }
        if (e.dialog != dialogId) {
            e.dialog = dialogId;
            changed = true;
        }
        if (e.date != newDate) {
            e.date = newDate;
            changed = true;
        }
        if (!sameStr(e.kind, newKind)) {
            e.kind = newKind;
            changed = true;
        }
        if (!sameStr(e.backdrop, newBackdrop)) {
            e.backdrop = newBackdrop;
            changed = true;
        }
        if (!sameStr(e.pattern, newPattern)) {
            e.pattern = newPattern;
            changed = true;
        }
        if (!sameStr(e.model, newModel)) {
            e.model = newModel;
            changed = true;
        }
        if (!sameStr(e.attr, newAttr)) {
            e.attr = newAttr;
            changed = true;
        }
        if (e.from != newFrom) {
            e.from = newFrom;
            changed = true;
        }
        if (e.to != newTo) {
            e.to = newTo;
            changed = true;
        }
        if (e.out != newOut) {
            e.out = newOut;
            changed = true;
        }
        if (e.level != newLevel) {
            e.level = newLevel;
            changed = true;
        }
        if (!sameStr(e.traits, newTraits)) {
            e.traits = newTraits;
            changed = true;
        }
        if (e.upgraded != newUpgraded) {
            e.upgraded = newUpgraded;
            changed = true;
        }
        if (e.number != newNumber) {
            e.number = newNumber;
            changed = true;
        }
        if (!sameStr(e.fromName, newFromName)) {
            e.fromName = newFromName;
            changed = true;
        }
        if (!sameStr(e.fromUsername, newFromUsername)) {
            e.fromUsername = newFromUsername;
            changed = true;
        }
        return changed;
    }

    private static boolean addInternal(long dialogId, NoctaGifts.GiftRecord record, boolean outgoing) {
        if (dialogId == 0 || record == null) {
            return false;
        }
        int match = -1;
        boolean removedDuplicates = false;
        for (int a = 0; a < entries.size(); ) {
            final Entry old = entries.get(a);
            if (matchesEntry(old, dialogId, record)) {
                if (match < 0) {
                    match = a;
                    a++;
                } else {
                    entries.remove(a);
                    removedDuplicates = true;
                }
            } else {
                a++;
            }
        }
        if (match >= 0) {
            final Entry e = entries.get(match);
            final boolean changed = fillEntry(e, dialogId, record, outgoing, true, false);
            return changed || removedDuplicates;
        }
        int mid = midFor(dialogId, record);
        for (int guard = 0; guard <= entries.size(); guard++) {
            boolean used = false;
            for (int a = 0; a < entries.size(); a++) {
                final Entry old = entries.get(a);
                if (old != null && old.mid == mid) {
                    used = true;
                    break;
                }
            }
            if (!used) {
                break;
            }
            mid--;
        }
        final Entry e = new Entry();
        e.dialog = dialogId;
        e.mid = mid;
        fillEntry(e, dialogId, record, outgoing, false, false);
        entries.add(e);
        return true;
    }

    private static int midFor(long dialogId, NoctaGifts.GiftRecord record) {
        final String identity = record.identityKey();
        int hash = String.valueOf(identity).hashCode() * 31 + Long.valueOf(dialogId).hashCode();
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
            Entry target = null;
            boolean removedDuplicates = false;
            for (int a = 0; a < entries.size(); ) {
                final Entry e = entries.get(a);
                if (!matchesRecord(e, oldRecord) && !matchesRecord(e, newRecord)) {
                    a++;
                    continue;
                }
                if (target == null) {
                    target = e;
                    a++;
                } else {
                    entries.remove(a);
                    removedDuplicates = true;
                }
            }
            boolean changed = removedDuplicates;
            if (target != null) {
                final long dialog = target.dialog;
                final boolean out = target.out;
                changed |= fillEntry(target, dialog, newRecord, out, true, true);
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
                    timestampOf(e),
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
            message.date = e.date > 0 ? e.date : (int) (timestampOf(e) / 1000L);
        if (message.date <= 0) {
            return null;
        }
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
                    if (e == null) {
                        continue;
                    }
                    boolean merged = false;
                    for (int b = 0; b < entries.size(); b++) {
                        final Entry existing = entries.get(b);
                        if (sameLoadedEntry(existing, e)) {
                            final NoctaGifts.GiftRecord best = NoctaGifts.GiftRecord.prefer(recordOf(existing), recordOf(e));
                            fillEntry(existing, existing.dialog, best, existing.out, true, true);
                            merged = true;
                            break;
                        }
                    }
                    if (!merged) {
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
