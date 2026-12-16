/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/
package com.exteragram.messenger.nocta;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;

/**
 * Launches the system image picker in its own activity so the result always
 * comes back here instead of depending on the Telegram fragment stack.
 */
public class NoctaBannerPickActivity extends Activity {
    public static final String EXTRA_USER_ID = "nocta_banner_user_id";
    public static final String EXTRA_ERROR = "nocta_banner_error";
    public static final int DONE_REQUEST_CODE = 5194;
    private static final int PICK_REQUEST_CODE = 5193;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FileLog.d("Nocta banner: picker activity created user=" + getIntent().getLongExtra(EXTRA_USER_ID, 0));
        if (savedInstanceState == null) {
            try {
                final Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("image/*");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivityForResult(intent, PICK_REQUEST_CODE);
                FileLog.d("Nocta banner: picker activity started picker");
            } catch (Throwable e) {
                FileLog.e(e);
                FileLog.d("Nocta banner: picker activity failed " + e);
                finishWithError("picker");
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        FileLog.d("Nocta banner: picker activity result req=" + requestCode + " code=" + resultCode
                + " data=" + (data != null) + " uri=" + (data != null ? data.getData() : null));
        if (requestCode != PICK_REQUEST_CODE) {
            return;
        }
        final long userId = getIntent().getLongExtra(EXTRA_USER_ID, 0);
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            NoctaBanners.setFromUri(userId, data.getData(), error -> {
                FileLog.d("Nocta banner: picker activity saved error=" + error);
                finishWithError(error);
            });
            finish();
        } else {
            finish();
        }
    }

    private void finishWithError(final String error) {
        if (error != null && !"cancel".equals(error)) {
            final Intent result = new Intent();
            result.putExtra(EXTRA_ERROR, error);
            NotificationCenter.getGlobalInstance().postNotificationName(
                    NotificationCenter.onActivityResultReceived,
                    DONE_REQUEST_CODE,
                    RESULT_OK,
                    result);
        }
        finish();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }
}