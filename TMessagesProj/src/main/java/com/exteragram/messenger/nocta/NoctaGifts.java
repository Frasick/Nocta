/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.util.Base64;

import com.exteragram.messenger.ExteraConfig;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.Stars.StarsController;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Nocta visual features: fake NFT gifts, fake Nocta Stars and fake Telegram Premium.
 * Everything is cosmetic and local; the shared state lives in nocta_gifts.json in
 * the repository and is refreshed through mirrors, just like nocta_badges.json.
 */
public final class NoctaGifts {

    private static final String FILE_NAME = "nocta_gifts.json";
    private static final String REPO = "Frasick/Nocta";
    private static final String[] MIRRORS = {
            "https://cdn.jsdelivr.net/gh/Frasick/Nocta@main/nocta_gifts.json",
            "https://fastly.jsdelivr.net/gh/Frasick/Nocta@main/nocta_gifts.json",
            "https://gcore.jsdelivr.net/gh/Frasick/Nocta@main/nocta_gifts.json",
            "https://raw.githack.com/Frasick/Nocta/main/nocta_gifts.json",
            "https://cdn.statically.io/gh/Frasick/Nocta/main/nocta_gifts.json",
            "https://ghproxy.net/https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_gifts.json",
            "https://gh-proxy.com/https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_gifts.json",
            "https://raw.githubusercontent.com/Frasick/Nocta/main/nocta_gifts.json"
    };
    private static final String[] PURGES = {
            "https://purge.jsdelivr.net/gh/Frasick/Nocta@main/nocta_gifts.json"
    };
    private static final String API_BASE = "https://api.github.com/repos/" + REPO + "/contents/";
    private static final long REFRESH_INTERVAL = 3L * 60L * 1000L;
    private static final int MAX_GIFTS_PER_USER = 60;
    private static final long SYNTHETIC_ID_BASE = -7000000000000000000L;

    public static final class GiftType {
        public final String kind;
        public final String emoji;
        public final int nameRes;
        public final int price;

        GiftType(String kind, String emoji, int nameRes, int price) {
            this.kind = kind;
            this.emoji = emoji;
            this.nameRes = nameRes;
            this.price = price;
        }
    }

    public static final GiftType[] CATALOG = {
            new GiftType("moon", "\uD83C\uDF19", R.string.NoctaGiftMoon, 100),
            new GiftType("star", "\u2B50", R.string.NoctaGiftStar, 250),
            new GiftType("cat", "\uD83D\uDC31", R.string.NoctaGiftCat, 500),
            new GiftType("rocket", "\uD83D\uDE80", R.string.NoctaGiftRocket, 900),
            new GiftType("ufo", "\uD83D\uDEF8", R.string.NoctaGiftUfo, 1500),
            new GiftType("crown", "\uD83D\uDC51", R.string.NoctaGiftCrown, 2500),
            new GiftType("diamond", "\uD83D\uDC8E", R.string.NoctaGiftDiamond, 4000),
            new GiftType("galaxy", "\uD83C\uDF0C", R.string.NoctaGiftGalaxy, 7777)
    };

    public static final class GiftRecord {
        public final String kind;
        public final long from;
        public final long ts;

        GiftRecord(String kind, long from, long ts) {
            this.kind = kind;
            this.from = from;
            this.ts = ts;
        }
    }

    private static final class RemoteData {
        final Set<Long> premium = new HashSet<>();
        final HashMap<Long, List<GiftRecord>> owners = new HashMap<>();
        final HashMap<Long, Long> stars = new HashMap<>();
        long updated;
        int totalGifts;
    }

    private static final class RemoteFile {
        JSONObject root;
        String sha;
    }

    private static String cacheKey;
    private static RemoteData cacheData;

    private NoctaGifts() {
    }

    public static GiftType[] catalog() {
        return CATALOG;
    }

    public static GiftType byKind(String kind) {
        if (kind == null) {
            return null;
        }
        for (int a = 0; a < CATALOG.length; a++) {
            if (CATALOG[a].kind.equals(kind)) {
                return CATALOG[a];
            }
        }
        return null;
    }

    public static String giftName(GiftType type) {
        return type == null ? "" : LocaleController.getString(type.nameRes);
    }

    public static String displayName(GiftType type) {
        return type == null ? "" : type.emoji + " " + giftName(type);
    }

    public static long stars() {
        return ExteraConfig.getNoctaStars();
    }

    public static void addStars(long amount) {
        final long next = ExteraConfig.getNoctaStars() + amount;
        ExteraConfig.setNoctaStars(Math.max(0L, next));
        notifyChanged();
    }

    public static List<String> ownedGifts() {
        final ArrayList<String> list = new ArrayList<>();
        final String raw = ExteraConfig.getNoctaOwnedGifts();
        if (raw == null || raw.trim().isEmpty()) {
            return list;
        }
        try {
            final JSONArray array = new JSONArray(raw);
            for (int a = 0; a < array.length(); a++) {
                final String kind = array.optString(a, "");
                if (byKind(kind) != null) {
                    list.add(kind);
                }
            }
        } catch (Throwable e) {
            FileLog.d("Nocta gifts: bad owned json, " + e);
        }
        return list;
    }

    private static void saveOwned(List<String> list) {
        final JSONArray array = new JSONArray();
        if (list != null) {
            for (int a = 0; a < list.size(); a++) {
                array.put(list.get(a));
            }
        }
        ExteraConfig.setNoctaOwnedGifts(array.toString());
    }

    public static int ownedCount(String kind) {
        if (kind == null) {
            return 0;
        }
        int count = 0;
        final List<String> list = ownedGifts();
        for (int a = 0; a < list.size(); a++) {
            if (kind.equals(list.get(a))) {
                count++;
            }
        }
        return count;
    }

    public static boolean buy(String kind) {
        final GiftType type = byKind(kind);
        if (type == null) {
            return false;
        }
        final long balance = ExteraConfig.getNoctaStars();
        if (balance < type.price) {
            return false;
        }
        ExteraConfig.setNoctaStars(balance - type.price);
        final List<String> list = ownedGifts();
        list.add(type.kind);
        saveOwned(list);
        notifyChanged();
        return true;
    }

    public static boolean consumeOwned(String kind) {
        final List<String> list = ownedGifts();
        for (int a = 0; a < list.size(); a++) {
            if (list.get(a).equals(kind)) {
                list.remove(a);
                saveOwned(list);
                notifyChanged();
                return true;
            }
        }
        return false;
    }

    public static boolean isFakePremium(long userId) {
        return isFakePremium(UserConfig.selectedAccount, userId);
    }

    public static boolean isFakePremium(int account, long userId) {
        if (userId <= 0) {
            return false;
        }
        try {
            final long selfId = UserConfig.getInstance(account).getClientUserId();
            if (userId == selfId) {
                return ExteraConfig.getNoctaFakePremium();
            }
        } catch (Throwable ignore) {
        }
        return remote().premium.contains(userId);
    }

    private static RemoteData remote() {
        final String raw = ExteraConfig.getNoctaRemoteGifts();
        if (cacheData != null && raw.equals(cacheKey)) {
            return cacheData;
        }
        final RemoteData parsed = parseRemote(raw);
        cacheKey = raw;
        cacheData = parsed;
        return parsed;
    }

    private static RemoteData parseRemote(String raw) {
        final RemoteData data = new RemoteData();
        if (raw == null || raw.trim().isEmpty()) {
            return data;
        }
        try {
            final JSONObject root = new JSONObject(raw);
            data.updated = root.optLong("updated", 0);
            final JSONArray premium = root.optJSONArray("premium");
            if (premium != null) {
                for (int a = 0; a < premium.length(); a++) {
                    final long id = premium.optLong(a, 0);
                    if (id > 0) {
                        data.premium.add(id);
                    }
                }
            }
            final JSONObject owners = root.optJSONObject("owners");
            if (owners != null) {
                final Iterator<String> keys = owners.keys();
                while (keys.hasNext()) {
                    final String key = keys.next();
                    long ownerId;
                    try {
                        ownerId = Long.parseLong(key);
                    } catch (Throwable ignore) {
                        continue;
                    }
                    if (ownerId <= 0) {
                        continue;
                    }
                    final JSONArray gifts = owners.optJSONArray(key);
                    if (gifts == null) {
                        continue;
                    }
                    final ArrayList<GiftRecord> list = new ArrayList<>();
                    for (int a = 0; a < gifts.length(); a++) {
                        final JSONObject object = gifts.optJSONObject(a);
                        if (object == null) {
                            continue;
                        }
                        final String kind = object.optString("kind", "");
                        if (byKind(kind) == null) {
                            continue;
                        }
                        list.add(new GiftRecord(kind, object.optLong("from", 0), object.optLong("ts", 0)));
                        data.totalGifts++;
                    }
                    if (!list.isEmpty()) {
                        data.owners.put(ownerId, list);
                    }
                }
            }
            final JSONObject starsObj = root.optJSONObject("stars");
            if (starsObj != null) {
                final Iterator<String> starKeys = starsObj.keys();
                while (starKeys.hasNext()) {
                    final String key = starKeys.next();
                    long id;
                    try {
                        id = Long.parseLong(key);
                    } catch (Throwable ignore) {
                        continue;
                    }
                    if (id <= 0) {
                        continue;
                    }
                    data.stars.put(id, Math.max(0L, starsObj.optLong(key, 0)));
                    data.totalGifts++;
                }
            }
        } catch (Throwable e) {
            FileLog.d("Nocta gifts: bad remote json, " + e);
        }
        return data;
    }

    public static int giftCount(long userId) {
        if (userId <= 0) {
            return 0;
        }
        final List<GiftRecord> list = remote().owners.get(userId);
        return list == null ? 0 : list.size();
    }

    public static String summary(long userId) {
        if (userId <= 0) {
            return "";
        }
        final List<GiftRecord> list = remote().owners.get(userId);
        if (list == null || list.isEmpty()) {
            return "";
        }
        final LinkedHashMap<String, Integer> counts = new LinkedHashMap<>();
        for (int a = 0; a < list.size(); a++) {
            final String kind = list.get(a).kind;
            final Integer old = counts.get(kind);
            counts.put(kind, old == null ? 1 : old + 1);
        }
        final StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            final GiftType type = byKind(entry.getKey());
            if (type == null) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append("  ");
            }
            builder.append(type.emoji);
            if (entry.getValue() > 1) {
                builder.append("x").append(entry.getValue());
            }
        }
        return builder.toString();
    }

    public static String listText(long userId) {
        final List<GiftRecord> list = userId > 0 ? remote().owners.get(userId) : null;
        if (list == null || list.isEmpty()) {
            return LocaleController.getString(R.string.NoctaGiftsOwnedEmpty);
        }
        final StringBuilder builder = new StringBuilder();
        for (int a = 0; a < list.size(); a++) {
            final GiftRecord record = list.get(a);
            final GiftType type = byKind(record.kind);
            if (type == null) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(type.emoji).append(' ').append(giftName(type));
            if (record.from > 0) {
                builder.append(" \u2014 ")
                        .append(LocaleController.formatString(R.string.NoctaGiftsFrom, String.valueOf(record.from)));
            }
        }
        return builder.toString();
    }

    public static List<GiftRecord> recordsFor(long userId) {
        final ArrayList<GiftRecord> result = new ArrayList<>();
        if (userId <= 0) {
            return result;
        }
        final List<GiftRecord> remoteList = remote().owners.get(userId);
        if (remoteList != null) {
            result.addAll(remoteList);
        }
        try {
            final long selfId = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
            if (userId == selfId) {
                final List<String> owned = ownedGifts();
                for (int a = 0; a < owned.size(); a++) {
                    result.add(new GiftRecord(owned.get(a), 0, 0));
                }
            }
        } catch (Throwable ignore) {
        }
        return result;
    }

    public static boolean isSyntheticGift(TL_stars.SavedStarGift saved) {
        return saved != null && saved.gift != null && saved.gift.id <= SYNTHETIC_ID_BASE;
    }

    public static GiftType syntheticKind(TL_stars.SavedStarGift saved) {
        if (!isSyntheticGift(saved)) {
            return null;
        }
        return byKind(saved.gift.slug);
    }

    public static TL_stars.SavedStarGift syntheticGift(int index, GiftRecord record) {
        final GiftType type = record == null ? null : byKind(record.kind);
        if (type == null) {
            return null;
        }
        final TL_stars.TL_starGift gift = new TL_stars.TL_starGift();
        gift.id = SYNTHETIC_ID_BASE - index;
        gift.gift_id = gift.id;
        gift.title = displayName(type);
        gift.slug = type.kind;
        gift.num = index + 1;
        gift.stars = type.price;
        gift.limited = false;
        final TL_stars.TL_savedStarGift saved = new TL_stars.TL_savedStarGift();
        saved.gift = gift;
        saved.saved_id = gift.id;
        saved.date = 0;
        return saved;
    }

    public static int remoteTotalGifts() {
        return remote().totalGifts;
    }

    public static int remotePremiumCount() {
        return remote().premium.size();
    }

    public static String remoteError() {
        return ExteraConfig.getNoctaGiftsRemoteError();
    }

    public static void refreshRemote() {
        refreshRemote(false);
    }

    public static void refreshRemote(boolean force) {
        final long now = System.currentTimeMillis();
        if (!force && now - ExteraConfig.getNoctaGiftsRemoteAt() < REFRESH_INTERVAL) {
            return;
        }
        ExteraConfig.setNoctaGiftsRemoteAt(now);
        Utilities.globalQueue.postRunnable(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<String> bodies = Collections.synchronizedList(new ArrayList<String>());
                    final Thread[] workers = new Thread[MIRRORS.length];
                    for (int a = 0; a < MIRRORS.length; a++) {
                        final String mirror = MIRRORS[a];
                        workers[a] = new Thread(new Runnable() {
                            @Override
                            public void run() {
                                final String text = httpGet(mirror);
                                if (text != null && text.indexOf('{') >= 0) {
                                    bodies.add(text);
                                }
                            }
                        });
                        workers[a].start();
                    }
                    final long deadline = System.currentTimeMillis() + 9000;
                    for (int a = 0; a < workers.length; a++) {
                        final long left = deadline - System.currentTimeMillis();
                        if (left <= 0) {
                            break;
                        }
                        try {
                            workers[a].join(left);
                        } catch (InterruptedException ignore) {
                        }
                    }
                    if (bodies.isEmpty()) {
                        ExteraConfig.setNoctaGiftsRemoteError("all mirrors failed");
                        FileLog.d("Nocta gifts: all mirrors failed");
                        return;
                    }
                    String best = null;
                    long bestUpdated = -1;
                    int bestCount = -1;
                    for (int a = 0; a < bodies.size(); a++) {
                        final String text = bodies.get(a);
                        final RemoteData candidate = parseRemote(text);
                        final int count = candidate.totalGifts + candidate.premium.size();
                        if (best == null || candidate.updated > bestUpdated
                                || (candidate.updated == bestUpdated && count > bestCount)) {
                            best = text;
                            bestUpdated = candidate.updated;
                            bestCount = count;
                        }
                    }
                    ExteraConfig.setNoctaGiftsRemoteError("");
                    ExteraConfig.setNoctaRemoteGifts(best);
                    cacheKey = null;
                    cacheData = null;
                    FileLog.d("Nocta gifts: remote loaded, updated=" + bestUpdated + ", items=" + bestCount);
                    notifyChanged();
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        });
    }

    public static String publishPremium(String token, long userId, boolean enabled) {
        final String clean = token == null ? "" : token.trim();
        if (clean.isEmpty()) {
            return "no token";
        }
        if (userId <= 0) {
            return "bad user";
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            final RemoteFile file = fetchRemoteFile(clean);
            if (file == null) {
                return "network";
            }
            try {
                final JSONObject root = file.root;
                final JSONArray old = root.optJSONArray("premium");
                final JSONArray next = new JSONArray();
                final Set<Long> seen = new HashSet<>();
                if (old != null) {
                    for (int a = 0; a < old.length(); a++) {
                        final long id = old.optLong(a, 0);
                        if (id > 0 && id != userId && seen.add(id)) {
                            next.put(id);
                        }
                    }
                }
                if (enabled && seen.add(userId)) {
                    next.put(userId);
                }
                root.put("premium", next);
                root.put("updated", System.currentTimeMillis());
                if (!root.has("owners")) {
                    root.put("owners", new JSONObject());
                }
                if (!root.has("stars")) {
                    root.put("stars", new JSONObject());
                }
                final String error = putRoot(clean, root, file.sha);
                if (error == null) {
                    return null;
                }
                if (!error.equals("http 409") && !error.equals("http 422")) {
                    return error;
                }
            } catch (Throwable e) {
                FileLog.e(e);
                return "json";
            }
        }
        return "http 409";
    }

    public static String publishStars(String token, long userId, long amount) {
        final String clean = token == null ? "" : token.trim();
        if (clean.isEmpty()) {
            return "no token";
        }
        if (userId <= 0) {
            return "bad user";
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            final RemoteFile file = fetchRemoteFile(clean);
            if (file == null) {
                return "network";
            }
            try {
                final JSONObject root = file.root;
                JSONObject stars = root.optJSONObject("stars");
                if (stars == null) {
                    stars = new JSONObject();
                    root.put("stars", stars);
                }
                stars.put(String.valueOf(userId), Math.max(0L, amount));
                root.put("stars", stars);
                root.put("updated", System.currentTimeMillis());
                if (!root.has("premium")) {
                    root.put("premium", new JSONArray());
                }
                if (!root.has("owners")) {
                    root.put("owners", new JSONObject());
                }
                final String error = putRoot(clean, root, file.sha);
                if (error == null) {
                    return null;
                }
                if (!error.equals("http 409") && !error.equals("http 422")) {
                    return error;
                }
            } catch (Throwable e) {
                FileLog.e(e);
                return "json";
            }
        }
        return "http 409";
    }

    public static String sendGift(String token, String kind, long fromId, long toId) {
        final String clean = token == null ? "" : token.trim();
        if (clean.isEmpty()) {
            return "no token";
        }
        if (byKind(kind) == null) {
            return "bad gift";
        }
        if (toId <= 0) {
            return "bad user";
        }
        for (int attempt = 0; attempt < 2; attempt++) {
            final RemoteFile file = fetchRemoteFile(clean);
            if (file == null) {
                return "network";
            }
            try {
                final JSONObject root = file.root;
                JSONObject owners = root.optJSONObject("owners");
                if (owners == null) {
                    owners = new JSONObject();
                    root.put("owners", owners);
                }
                final String key = String.valueOf(toId);
                JSONArray list = owners.optJSONArray(key);
                if (list == null) {
                    list = new JSONArray();
                    owners.put(key, list);
                }
                final JSONObject gift = new JSONObject();
                gift.put("kind", kind);
                gift.put("from", fromId);
                gift.put("ts", System.currentTimeMillis());
                list.put(gift);
                while (list.length() > MAX_GIFTS_PER_USER) {
                    list.remove(0);
                }
                root.put("owners", owners);
                root.put("updated", System.currentTimeMillis());
                if (!root.has("premium")) {
                    root.put("premium", new JSONArray());
                }
                if (!root.has("stars")) {
                    root.put("stars", new JSONObject());
                }
                final String error = putRoot(clean, root, file.sha);
                if (error == null) {
                    return null;
                }
                if (!error.equals("http 409") && !error.equals("http 422")) {
                    return error;
                }
            } catch (Throwable e) {
                FileLog.e(e);
                return "json";
            }
        }
        return "http 409";
    }

    private static RemoteFile fetchRemoteFile(String token) {
        try {
            final String raw = readConnection(API_BASE + FILE_NAME + "?ref=main&_=" + System.currentTimeMillis(), token, 15000, 20000);
            if (raw == null) {
                return null;
            }
            final JSONObject response = new JSONObject(raw);
            final RemoteFile file = new RemoteFile();
            file.sha = response.optString("sha", null);
            String decoded = "";
            final String content = response.optString("content", "");
            if (content != null && !content.isEmpty()) {
                final byte[] bytes = Base64.decode(content.replace("\n", "").replace("\r", ""), Base64.DEFAULT);
                decoded = new String(bytes, "UTF-8");
            }
            if (decoded.trim().isEmpty()) {
                file.root = new JSONObject();
                file.root.put("updated", 0);
                file.root.put("premium", new JSONArray());
                file.root.put("owners", new JSONObject());
                file.root.put("stars", new JSONObject());
            } else {
                file.root = new JSONObject(decoded);
            }
            return file;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static String putRoot(String token, JSONObject root, String sha) {
        try {
            final String json = root.toString(2);
            final JSONObject body = new JSONObject();
            body.put("message", "nocta: gifts");
            body.put("branch", "main");
            body.put("content", base64(json));
            if (sha != null && !sha.isEmpty()) {
                body.put("sha", sha);
            }
            final int code = httpPut(API_BASE + FILE_NAME, token, body.toString());
            if (code >= 200 && code < 300) {
                for (int a = 0; a < PURGES.length; a++) {
                    httpGet(PURGES[a]);
                }
                ExteraConfig.setNoctaRemoteGifts(json);
                cacheKey = null;
                cacheData = null;
                notifyChanged();
                return null;
            }
            return "http " + code;
        } catch (Throwable e) {
            FileLog.e(e);
            return "json";
        }
    }

    public static void notifyMarksChanged() {
        notifyChanged();
    }

    private static void notifyChanged() {
        AndroidUtilities.runOnUIThread(new Runnable() {
            @Override
            public void run() {
                try {
                    final int account = UserConfig.selectedAccount;
                    NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.dialogsNeedReload);
                    NotificationCenter.getInstance(account)
                            .postNotificationName(NotificationCenter.updateInterfaces, MessagesController.UPDATE_MASK_ALL);
                    MessagesController.getInstance(account).updatePremium(UserConfig.getInstance(account).isPremium());
                    NotificationCenter.getInstance(account)
                            .postNotificationName(NotificationCenter.currentUserPremiumStatusChanged);
                    NotificationCenter.getGlobalInstance()
                            .postNotificationName(NotificationCenter.premiumStatusChangedGlobal);
                    for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                        try {
                            if (UserConfig.getInstance(a).isClientActivated()) {
                                StarsController.getInstance(a).updateBalance(
                                        TL_stars.StarsAmount.ofStars(ExteraConfig.getNoctaStars()));
                            }
                        } catch (Throwable ignore) {
                        }
                    }
                    NotificationCenter.getInstance(account)
                            .postNotificationName(NotificationCenter.starBalanceUpdated);
                } catch (Throwable ignore) {
                }
            }
        });
    }

    private static String httpGet(String url) {
        return readConnection(url, null, 6000, 8000);
    }

    private static String readConnection(String url, String token, int connectTimeout, int readTimeout) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(connectTimeout);
            connection.setReadTimeout(readTimeout);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            if (token != null) {
                connection.setRequestProperty("Authorization", "token " + token);
            }
            final int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                return null;
            }
            final BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"));
            final StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                builder.append(line).append('\n');
            }
            reader.close();
            return builder.toString();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static int httpPut(String url, String token, String body) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestMethod("PUT");
            connection.setDoOutput(true);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("Authorization", "token " + token);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            final OutputStream output = connection.getOutputStream();
            output.write(body.getBytes("UTF-8"));
            output.close();
            return connection.getResponseCode();
        } catch (Throwable e) {
            FileLog.e(e);
            return -1;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String base64(String text) {
        return Base64.encodeToString(text.getBytes(), Base64.NO_WRAP);
    }
}
