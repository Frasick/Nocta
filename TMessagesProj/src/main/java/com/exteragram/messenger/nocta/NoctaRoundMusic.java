/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.nocta;

import android.app.Activity;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;

import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

import java.io.File;
import java.util.ArrayList;

/**
 * The soundtrack of the round video: music from Saved Messages that plays
 * through the speaker while you record. The mic picks it up, so it lands in the
 * video without any extra mixing.
 */
public final class NoctaRoundMusic {

    private static MediaPlayer player;
    private static String playingTitle;

    private NoctaRoundMusic() {
    }

    public static synchronized boolean isPlaying() {
        return player != null;
    }

    public static synchronized String getPlayingTitle() {
        return playingTitle;
    }

    public static synchronized void stop() {
        if (player != null) {
            try {
                player.stop();
            } catch (Throwable ignore) {
            }
            try {
                player.release();
            } catch (Throwable ignore) {
            }
            player = null;
        }
        playingTitle = null;
    }

    public static void pick(final Activity activity, final Theme.ResourcesProvider resourcesProvider) {
        if (activity == null) {
            return;
        }
        final int account = UserConfig.selectedAccount;
        final long dialogId = UserConfig.getInstance(account).getClientUserId();
        final int guid = Math.abs(Utilities.random.nextInt());
        final boolean[] askedServer = new boolean[]{false};
        final NotificationCenter center = NotificationCenter.getInstance(account);
        final NotificationCenter.NotificationCenterDelegate delegate = new NotificationCenter.NotificationCenterDelegate() {
            @Override
            public void didReceivedNotification(int id, int account, Object... args) {
                if (id != NotificationCenter.mediaDidLoad || args.length < 5) {
                    return;
                }
                if (!(args[3] instanceof Integer) || (Integer) args[3] != guid) {
                    return;
                }
                final ArrayList<MessageObject> objects = new ArrayList<>();
                if (args[2] instanceof ArrayList) {
                    for (Object entry : (ArrayList<?>) args[2]) {
                        if (entry instanceof MessageObject && ((MessageObject) entry).getDocument() != null) {
                            objects.add((MessageObject) entry);
                        }
                    }
                }
                if (objects.isEmpty() && !askedServer[0]) {
                    askedServer[0] = true;
                    MediaDataController.getInstance(account).loadMedia(dialogId, 30, 0, 0, MediaDataController.MEDIA_MUSIC, 0, 0, guid, 0, null, null);
                    return;
                }
                center.removeObserver(this, NotificationCenter.mediaDidLoad);
                showList(activity, resourcesProvider, objects);
            }
        };
        center.addObserver(delegate, NotificationCenter.mediaDidLoad);
        MediaDataController.getInstance(account).loadMedia(dialogId, 30, 0, 0, MediaDataController.MEDIA_MUSIC, 0, 1, guid, 0, null, null);
    }

    private static void showList(Activity activity, Theme.ResourcesProvider resourcesProvider, ArrayList<MessageObject> objects) {
        try {
            final AlertDialog.Builder builder = new AlertDialog.Builder(activity, resourcesProvider);
            builder.setTitle(LocaleController.getString(R.string.NoctaMusicTitle));
            if (objects.isEmpty()) {
                builder.setMessage(LocaleController.getString(R.string.NoctaMusicEmpty));
                builder.setPositiveButton(LocaleController.getString(R.string.OK), null);
                builder.show();
                return;
            }
            final boolean busy = isPlaying();
            final CharSequence[] items = new CharSequence[objects.size() + (busy ? 1 : 0)];
            int offset = 0;
            if (busy) {
                items[0] = LocaleController.getString(R.string.NoctaMusicStop);
                offset = 1;
            }
            for (int a = 0; a < objects.size(); a++) {
                final MessageObject object = objects.get(a);
                final String title = object.getMusicTitle();
                final String author = object.getMusicAuthor();
                items[a + offset] = author == null || author.length() == 0 ? title : title + " — " + author;
            }
            final int startOffset = offset;
            builder.setItems(items, (dialog, which) -> {
                if (busy && which == 0) {
                    stop();
                    return;
                }
                final int index = which - startOffset;
                if (index >= 0 && index < objects.size()) {
                    play(activity, resourcesProvider, objects.get(index));
                }
            });
            builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
            builder.show();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static void play(final Activity activity, final Theme.ResourcesProvider resourcesProvider, final MessageObject object) {
        final int account = UserConfig.selectedAccount;
        final TLRPC.Document document = object.getDocument();
        if (document == null) {
            return;
        }
        final File path = FileLoader.getInstance(account).getPathToAttach(document, true);
        if (path == null || !path.exists()) {
            try {
                FileLoader.getInstance(account).loadFile(document, object, FileLoader.PRIORITY_NORMAL, 1);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            try {
                new AlertDialog.Builder(activity, resourcesProvider)
                        .setTitle(LocaleController.getString(R.string.NoctaMusicTitle))
                        .setMessage(LocaleController.getString(R.string.NoctaMusicDownloading))
                        .setPositiveButton(LocaleController.getString(R.string.OK), null)
                        .show();
            } catch (Throwable e) {
                FileLog.e(e);
            }
            return;
        }
        stop();
        try {
            final MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            mp.setDataSource(path.getAbsolutePath());
            mp.setLooping(true);
            mp.setOnPreparedListener(MediaPlayer::start);
            mp.setOnErrorListener((mediaPlayer, what, extra) -> {
                stop();
                return true;
            });
            mp.prepareAsync();
            player = mp;
            playingTitle = object.getMusicTitle();
        } catch (Throwable e) {
            FileLog.e(e);
            stop();
        }
    }
}
