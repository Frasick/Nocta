/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.search;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.util.ArrayList;

/**
 * Every query typed into a search field, collected across all chats.
 * Newest first, duplicates collapse to the newest entry, the list is capped.
 */
public class NoctaSearchHistory {

    public static final int LIMIT = 80;

    private static final String PREFS = "nocta_search";
    private static final String KEY = "queries";

    private static ArrayList<String> cache;
    private static String pendingQuery;
    private static final Runnable DELAYED = () -> {
        String value = pendingQuery;
        pendingQuery = null;
        if (value != null) {
            record(value);
        }
    };

    /** Records once the person stops typing, so prefixes are not kept. */
    public static void recordDelayed(String query) {
        pendingQuery = query == null ? "" : query.trim();
        AndroidUtilities.cancelRunOnUIThread(DELAYED);
        if (!pendingQuery.isEmpty()) {
            AndroidUtilities.runOnUIThread(DELAYED, 1500);
        }
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, 0);
    }

    public static synchronized ArrayList<String> list() {
        if (cache == null) {
            ArrayList<String> result = new ArrayList<>();
            try {
                JSONArray array = new JSONArray(prefs().getString(KEY, "[]"));
                for (int i = 0; i < array.length(); i++) {
                    String value = array.optString(i);
                    if (value != null && !value.isEmpty()) {
                        result.add(value);
                    }
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            cache = result;
        }
        return cache;
    }

    public static synchronized void record(String query) {
        if (!com.exteragram.messenger.ExteraConfig.getSearchHistory()) {
            return;
        }
        String value = query == null ? "" : query.trim();
        if (value.length() < 2) {
            return;
        }
        ArrayList<String> items = list();
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).equalsIgnoreCase(value)) {
                items.remove(i);
            }
        }
        items.add(0, value);
        while (items.size() > LIMIT) {
            items.remove(items.size() - 1);
        }
        save();
        org.telegram.messenger.FileLog.d("Nocta search history: saved \"" + value + "\", total " + items.size());
    }

    public static synchronized void remove(String query) {
        ArrayList<String> items = list();
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).equals(query)) {
                items.remove(i);
            }
        }
        save();
    }

    public static synchronized void clear() {
        list().clear();
        save();
    }

    private static void save() {
        try {
            JSONArray array = new JSONArray();
            for (String item : list()) {
                array.put(item);
            }
            prefs().edit().putString(KEY, array.toString()).apply();
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }
}
