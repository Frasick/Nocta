package org.telegram.messenger;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/*
 * Nocta: keeps the messages other people deleted, on this device only.
 * The raw TL message is stored, so the chat can show it again after a restart
 * and without a connection.
 */
public class NoctaDeletedStore {

    public interface LoadCallback {
        void onLoaded(long dialogId, ArrayList<TLRPC.Message> messages);
    }

    private static final NoctaDeletedStore[] Instance = new NoctaDeletedStore[UserConfig.MAX_ACCOUNT_COUNT];

    public static NoctaDeletedStore getInstance(int account) {
        if (account < 0 || account >= Instance.length) {
            account = 0;
        }
        NoctaDeletedStore instance = Instance[account];
        if (instance == null) {
            synchronized (NoctaDeletedStore.class) {
                instance = Instance[account];
                if (instance == null) {
                    instance = Instance[account] = new NoctaDeletedStore(account);
                }
            }
        }
        return instance;
    }

    private final int currentAccount;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final HashMap<Long, ArrayList<TLRPC.Message>> cache = new HashMap<>();
    private SQLiteDatabase database;

    private NoctaDeletedStore(int account) {
        currentAccount = account;
    }

    private SQLiteDatabase getDatabase() {
        if (database == null) {
            Context context = ApplicationLoader.applicationContext;
            database = context.openOrCreateDatabase("nocta_deleted_" + currentAccount + ".db", Context.MODE_PRIVATE, null);
            database.execSQL("CREATE TABLE IF NOT EXISTS deleted (dialog_id INTEGER NOT NULL, mid INTEGER NOT NULL, date INTEGER NOT NULL DEFAULT 0, deleted_at INTEGER NOT NULL DEFAULT 0, data BLOB NOT NULL, PRIMARY KEY(dialog_id, mid))");
        }
        return database;
    }

    public void saveMessage(long dialogId, MessageObject object) {
        if (object == null || object.messageOwner == null) {
            return;
        }
        saveRawMessage(dialogId != 0 ? dialogId : MessageObject.getDialogId(object.messageOwner), object.messageOwner);
    }

    /**
     * Same as {@link #saveMessage(long, MessageObject)}, but for a bare TL message, e.g. one that
     * was just read from the local database before somebody else's deletion removed it.
     */
    public void saveRawMessage(long dialogId, TLRPC.Message message) {
        if (message == null || message.id <= 0) {
            return;
        }
        final long did = dialogId != 0 ? dialogId : MessageObject.getDialogId(message);
        if (did == 0) {
            return;
        }
        final byte[] bytes;
        try {
            SerializedData data = new SerializedData(message.getObjectSize());
            message.serializeToStream(data);
            bytes = data.toByteArray();
            data.cleanup();
        } catch (Throwable e) {
            FileLog.e(e);
            return;
        }
        final int mid = message.id;
        final int date = message.date;
        executor.execute(() -> {
            try {
                ContentValues values = new ContentValues();
                values.put("dialog_id", did);
                values.put("mid", mid);
                values.put("date", date);
                values.put("deleted_at", System.currentTimeMillis());
                values.put("data", bytes);
                getDatabase().insertWithOnConflict("deleted", null, values, SQLiteDatabase.CONFLICT_REPLACE);
                FileLog.d("Nocta deleted: saved " + mid + " in " + did);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            synchronized (cache) {
                cache.remove(did);
            }
        });
    }

    public void loadDeleted(final long dialogId, final LoadCallback callback) {
        if (dialogId == 0) {
            if (callback != null) {
                callback.onLoaded(dialogId, null);
            }
            return;
        }
        executor.execute(() -> {
            ArrayList<TLRPC.Message> result;
            synchronized (cache) {
                result = cache.get(dialogId);
            }
            if (result == null) {
                final ArrayList<TLRPC.Message> loaded = new ArrayList<>();
                try {
                    Cursor cursor = getDatabase().rawQuery("SELECT data FROM deleted WHERE dialog_id = " + dialogId + " ORDER BY date ASC, mid ASC", null);
                    while (cursor.moveToNext()) {
                        byte[] bytes = cursor.getBlob(0);
                        if (bytes == null) {
                            continue;
                        }
                        try {
                            SerializedData data = new SerializedData(bytes);
                            TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                            data.cleanup();
                            if (message != null) {
                                loaded.add(message);
                            }
                        } catch (Throwable e) {
                            FileLog.e(e);
                        }
                    }
                    cursor.close();
                } catch (Throwable e) {
                    FileLog.e(e);
                }
                synchronized (cache) {
                    cache.put(dialogId, loaded);
                }
                FileLog.d("Nocta deleted: read " + loaded.size() + " rows for " + dialogId);
                result = loaded;
            }
            final ArrayList<TLRPC.Message> finalResult = result;
            if (callback != null) {
                AndroidUtilities.runOnUIThread(() -> callback.onLoaded(dialogId, finalResult));
            }
        });
    }

    public void clearAll(final Runnable onDone) {
        executor.execute(() -> {
            try {
                getDatabase().delete("deleted", null, null);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            synchronized (cache) {
                cache.clear();
            }
            if (onDone != null) {
                AndroidUtilities.runOnUIThread(onDone);
            }
        });
    }
}
