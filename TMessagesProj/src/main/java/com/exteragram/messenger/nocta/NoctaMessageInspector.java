package com.exteragram.messenger.nocta;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.TreeSet;

public final class NoctaMessageInspector {

    private NoctaMessageInspector() {
    }

    public static String toJson(Object messageObject, long dialogId) {
        JSONObject result = new JSONObject();
        if (messageObject == null) {
            put(result, "error", "MessageObject is null");
            return result.toString();
        }
        Object message = readField(messageObject, "messageOwner");
        if (message == null) {
            message = messageObject;
        }
        int messageId = readInt(message, "id", 0);
        int date = readInt(message, "date", 0);
        int editDate = readInt(message, "edit_date", 0);
        long resolvedDialogId = dialogId;
        if (resolvedDialogId == 0L) {
            resolvedDialogId = invokeLong(messageObject, "getDialogId", 0L);
        }
        put(result, "message_id", messageId);
        put(result, "dialog_id", resolvedDialogId);
        put(result, "date_unix_seconds", date);
        put(result, "edit_date_unix_seconds", editDate);
        put(result, "timestamp_utc", formatTimestamp(date));
        put(result, "outgoing", readBoolean(message, "out", false));
        put(result, "post", readBoolean(message, "post", false));
        put(result, "text", readString(message, "message", ""));
        put(result, "from_peer", peerToJson(readField(message, "from_id")));
        put(result, "peer_id", peerToJson(readField(message, "peer_id")));
        Object media = readField(message, "media");
        put(result, "media_type", media != null ? media.getClass().getSimpleName() : JSONObject.NULL);

        JSONArray dcIds = new JSONArray();
        Set<Integer> collectedDcIds = new TreeSet<>();
        collectDcIds(media, collectedDcIds, new IdentityHashMap<>(), new int[]{0}, 0);
        for (Integer dcId : collectedDcIds) {
            dcIds.put(dcId);
        }
        put(result, "dc_ids", dcIds);

        Object replyTo = readField(message, "reply_to");
        if (replyTo != null) {
            put(result, "reply_to_message_id", readInt(replyTo, "reply_to_msg_id", 0));
            put(result, "reply_to_top_id", readInt(replyTo, "reply_to_top_id", 0));
        }
        Object groupedId = readField(message, "grouped_id");
        if (groupedId instanceof Number) {
            put(result, "grouped_id", ((Number) groupedId).longValue());
        }
        put(result, "message_class", message.getClass().getName());
        try {
            return result.toString(2);
        } catch (Throwable ignore) {
            return result.toString();
        }
    }

    public static void show(Context context, Object messageObject, long dialogId) {
        if (context == null || messageObject == null) return;
        final String json = toJson(messageObject, dialogId);
        TextView textView = new TextView(context);
        textView.setText(json);
        textView.setTextSize(12f);
        textView.setTypeface(Typeface.MONOSPACE);
        textView.setTextIsSelectable(true);
        int padding = (int) (16f * context.getResources().getDisplayMetrics().density);
        textView.setPadding(padding, padding, padding, padding);
        ScrollView scrollView = new ScrollView(context);
        scrollView.addView(textView, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(context)
                .setTitle("Инспектор сообщений")
                .setView(scrollView)
                .setPositiveButton("Копировать JSON", (d, w) -> {
                    Object service = context.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (service instanceof ClipboardManager) {
                        ((ClipboardManager) service).setPrimaryClip(ClipData.newPlainText("Nocta message JSON", json));
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private static JSONObject peerToJson(Object peer) {
        if (peer == null) return null;
        JSONObject result = new JSONObject();
        put(result, "type", peer.getClass().getSimpleName());
        putIfPresent(result, peer, "user_id");
        putIfPresent(result, peer, "chat_id");
        putIfPresent(result, peer, "channel_id");
        return result;
    }

    private static void putIfPresent(JSONObject target, Object source, String fieldName) {
        Object value = readField(source, fieldName);
        if (value instanceof Number) put(target, fieldName, ((Number) value).longValue());
    }

    private static String formatTimestamp(int seconds) {
        if (seconds <= 0) return null;
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(seconds * 1000L));
    }

    private static void collectDcIds(Object value, Set<Integer> result, IdentityHashMap<Object, Boolean> visited, int[] visitedCount, int depth) {
        if (value == null || depth > 8 || visitedCount[0] >= 512) return;
        if (value instanceof Number || value instanceof String || value instanceof Boolean || value instanceof Character) return;
        if (visited.containsKey(value)) return;
        visited.put(value, Boolean.TRUE);
        visitedCount[0]++;
        if (value instanceof Iterable<?>) {
            for (Object item : (Iterable<?>) value) collectDcIds(item, result, visited, visitedCount, depth + 1);
            return;
        }
        Class<?> valueClass = value.getClass();
        if (valueClass.isArray()) {
            int length = Array.getLength(value);
            for (int i = 0; i < length; i++) collectDcIds(Array.get(value, i), result, visited, visitedCount, depth + 1);
            return;
        }
        if (!valueClass.getName().startsWith("org.telegram.tgnet.TLRPC$")) return;
        Class<?> currentClass = valueClass;
        while (currentClass != null && currentClass != Object.class) {
            for (Field field : currentClass.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                try {
                    field.setAccessible(true);
                    Object fieldValue = field.get(value);
                    if (field.getName().equals("dc_id") && fieldValue instanceof Number) {
                        int dcId = ((Number) fieldValue).intValue();
                        if (dcId > 0) result.add(dcId);
                        continue;
                    }
                    if (fieldValue != null && !(fieldValue instanceof Number) && !(fieldValue instanceof String) && !(fieldValue instanceof Boolean) && !(fieldValue instanceof Character)) {
                        collectDcIds(fieldValue, result, visited, visitedCount, depth + 1);
                    }
                } catch (Throwable ignore) {
                }
            }
            currentClass = currentClass.getSuperclass();
        }
    }

    private static Object readField(Object object, String fieldName) {
        if (object == null || fieldName == null) return null;
        Class<?> currentClass = object.getClass();
        while (currentClass != null && currentClass != Object.class) {
            try {
                Field field = currentClass.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field.get(object);
            } catch (NoSuchFieldException ignored) {
                currentClass = currentClass.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static int readInt(Object object, String fieldName, int defaultValue) {
        Object value = readField(object, fieldName);
        return value instanceof Number ? ((Number) value).intValue() : defaultValue;
    }

    private static boolean readBoolean(Object object, String fieldName, boolean defaultValue) {
        Object value = readField(object, fieldName);
        return value instanceof Boolean ? (Boolean) value : defaultValue;
    }

    private static String readString(Object object, String fieldName, String defaultValue) {
        Object value = readField(object, fieldName);
        return value instanceof String ? (String) value : defaultValue;
    }

    private static long invokeLong(Object object, String methodName, long defaultValue) {
        if (object == null) return defaultValue;
        try {
            Method method = object.getClass().getMethod(methodName);
            Object result = method.invoke(object);
            if (result instanceof Number) return ((Number) result).longValue();
        } catch (Throwable ignored) {
        }
        return defaultValue;
    }

    private static void put(JSONObject target, String key, Object value) {
        try {
            target.put(key, value == null ? JSONObject.NULL : value);
        } catch (Throwable ignored) {
        }
    }
}
