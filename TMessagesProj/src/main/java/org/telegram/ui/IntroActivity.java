package org.telegram.ui;

import android.animation.AnimatorSet;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.view.View;

import com.exteragram.messenger.nocta.NoctaWelcomeView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.ui.ActionBar.BaseFragment;

/**
 * First-launch welcome screen. Shows the full-screen animated Nocta intro
 * (see NoctaWelcomeView) instead of the stock Telegram onboarding pager.
 */
public class IntroActivity extends BaseFragment implements NoctaWelcomeView.Listener {

    private static final int BG_COLOR = 0xFF08120F;

    private NoctaWelcomeView welcomeView;
    private boolean startPressed;
    private boolean isOnLogout;

    public IntroActivity setOnLogout() {
        isOnLogout = true;
        return this;
    }

    @Override
    public boolean onFragmentCreate() {
        MessagesController.getGlobalMainSettings().edit().putLong("intro_crashed_time", System.currentTimeMillis()).apply();
        return true;
    }

    @Override
    public View createView(Context context) {
        actionBar.setAddToContainer(false);
        welcomeView = new NoctaWelcomeView(context, this);
        fragmentView = welcomeView;
        applySystemBars();
        return fragmentView;
    }

    private void applySystemBars() {
        Activity activity = getParentActivity();
        if (activity != null) {
            activity.getWindow().setStatusBarColor(BG_COLOR);
            activity.getWindow().setNavigationBarColor(BG_COLOR);
            AndroidUtilities.setLightStatusBar(activity, false);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        applySystemBars();
        if (getParentActivity() != null) {
            AndroidUtilities.lockOrientation(getParentActivity(), ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (getParentActivity() != null) {
            AndroidUtilities.unlockOrientation(getParentActivity());
        }
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (welcomeView != null) {
            welcomeView.stop();
        }
        MessagesController.getGlobalMainSettings().edit().putLong("intro_crashed_time", 0).apply();
    }

    @Override
    public void onContinue() {
        openLogin();
    }

    @Override
    public void onSkip() {
        openLogin();
    }

    private void openLogin() {
        if (startPressed) {
            return;
        }
        startPressed = true;
        presentFragment(new LoginActivity(), true);
    }

    @Override
    public AnimatorSet onCustomTransitionAnimation(boolean isOpen, Runnable callback) {
        if (isOnLogout) {
            AnimatorSet set = new AnimatorSet().setDuration(50);
            set.playTogether(ValueAnimator.ofFloat());
            return set;
        }
        return null;
    }

    @Override
    public boolean hasForceLightStatusBar() {
        return false;
    }

    @Override
    public boolean isLightStatusBar() {
        return false;
    }

    @Override
    public int getNavigationBarColor() {
        return BG_COLOR;
    }
}
