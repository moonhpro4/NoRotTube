package com.liskovsoft.smartyoutubetv2.common.norot;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.PlaybackPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.MediaServiceManager;

import java.lang.ref.WeakReference;
import java.security.MessageDigest;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Kids Mode (locked, default) vs Parent / Normal Mode (unrestricted).
 * The parent flag lives only in memory, so every process start boots into Kids Mode.
 */
public final class KidsModeManager {
    public interface Listener {
        void onModeChanged(boolean parentMode);
    }

    public enum PinResult { OK, WRONG, LOCKED }

    private static final String DEFAULT_PIN = "0000";
    private static final long LOCK_DELAY_MS = 800;

    private static KidsModeManager sInstance;

    private final Context mContext;
    private final NoRotStore mStore;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Listener> mListeners = new CopyOnWriteArrayList<>();
    private volatile boolean mParentMode;
    private int mStartedActivities;
    private boolean mInstalled;
    private WeakReference<Activity> mTopActivity;

    private final Runnable mAutoLock = new Runnable() {
        @Override
        public void run() {
            if (mStartedActivities <= 0) exitParentMode();
        }
    };

    private KidsModeManager(Context context) {
        mContext = context.getApplicationContext();
        mStore = NoRotStore.instance(mContext);
    }

    public static synchronized KidsModeManager instance(Context context) {
        if (sInstance == null) sInstance = new KidsModeManager(context);
        return sInstance;
    }

    /** May be null very early in process start. */
    public static KidsModeManager get() {
        return sInstance;
    }

    public boolean isParentMode() { return mParentMode; }
    public boolean isKidsMode() { return !mParentMode; }

    public void addListener(Listener l) { if (l != null && !mListeners.contains(l)) mListeners.add(l); }
    public void removeListener(Listener l) { mListeners.remove(l); }

    /** Auto-lock when every activity of the app is stopped (Home pressed, TV off, input switched). */
    public synchronized void install(Application app) {
        if (mInstalled) return;
        mInstalled = true;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {
                mStartedActivities++;
                mHandler.removeCallbacks(mAutoLock);
            }
            @Override public void onActivityResumed(Activity a) {
                mTopActivity = new WeakReference<>(a);
                if (isAppLocked() && !(a instanceof LockScreenActivity)) {
                    showLockScreen(a);
                }
            }
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {
                if (a.isChangingConfigurations()) return;
                mStartedActivities--;
                if (mStartedActivities <= 0) {
                    mHandler.removeCallbacks(mAutoLock);
                    mHandler.postDelayed(mAutoLock, LOCK_DELAY_MS);
                }
            }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    // ---- PIN ----
    private static String hash(String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(("norot:" + pin).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return pin;
        }
    }

    private boolean pinMatches(String pin) {
        if (pin == null) return false;
        String stored = mStore.getPinHash();
        return stored == null ? DEFAULT_PIN.equals(pin) : stored.equals(hash(pin));
    }

    public long getLockoutRemainingMs() {
        return Math.max(0, mStore.getLockUntil() - System.currentTimeMillis());
    }

    /** Checks the PIN with the anti-spam cooldown (3 wrong guesses -> 30s, then doubling). Does not change the mode. */
    public synchronized PinResult checkPin(String pin) {
        long now = System.currentTimeMillis();
        if (now < mStore.getLockUntil()) return PinResult.LOCKED;
        if (pinMatches(pin)) {
            mStore.resetFails();
            return PinResult.OK;
        }
        int fails = mStore.incFails();
        if (fails % 3 == 0) {
            int step = Math.min(fails / 3 - 1, 6);
            mStore.setLockUntil(now + 30_000L * (1L << step));
            return PinResult.LOCKED;
        }
        return PinResult.WRONG;
    }

    public int getAttemptsLeftBeforeLock() {
        return 3 - (mStore.getFails() % 3);
    }

    public PinResult tryUnlock(String pin) {
        PinResult r = checkPin(pin);
        if (r == PinResult.OK) setParentMode(true);
        return r;
    }

    public boolean changePin(String oldPin, String newPin) {
        if (newPin == null || !newPin.matches("\\d{4}")) return false;
        if (!pinMatches(oldPin)) return false;
        mStore.setPinHash(hash(newPin));
        return true;
    }

    /** Kids Mode never opens a video/channel straight from an outside link; the app just opens its home screen. */
    public static android.content.Intent sanitizeLaunchIntent(android.content.Intent intent) {
        KidsModeManager km = get();
        if (intent == null || km == null || !km.isKidsMode()) return intent;
        boolean hasPayload = intent.getData() != null || intent.getExtras() != null && intent.getStringExtra(android.content.Intent.EXTRA_TEXT) != null;
        if (!hasPayload) return intent;
        android.content.Intent plain = new android.content.Intent(android.content.Intent.ACTION_MAIN);
        plain.addCategory(android.content.Intent.CATEGORY_LAUNCHER);
        return plain;
    }

    // ---- hard app lock ----
    public boolean isAppLocked() {
        return mStore.isAppLocked();
    }

    private void showLockScreen(Activity from) {
        try {
            from.startActivity(new android.content.Intent(from, LockScreenActivity.class));
        } catch (Throwable ignored) {
        }
    }

    /** Parent pressed "Lock" on the dashboard: stop playback now and block the whole app until it is unlocked. */
    public void setAppLocked(boolean locked) {
        mStore.setAppLocked(locked);
        if (locked) {
            mParentMode = false;
            mHandler.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        PlaybackPresenter presenter = PlaybackPresenter.instance(mContext);
                        if (presenter.getView() != null) presenter.getView().setPlayWhenReady(false);
                        presenter.forceFinish();
                    } catch (Throwable ignored) {
                    }
                    Activity top = mTopActivity != null ? mTopActivity.get() : null;
                    if (top != null && !(top instanceof LockScreenActivity)) showLockScreen(top);
                }
            });
        }
        notifyListeners();
    }

    // ---- mode ----
    public void setParentMode(boolean parent) {
        if (parent) {
            if (mParentMode || isAppLocked()) return;
            mParentMode = true;
            notifyListeners();
        } else {
            exitParentMode();
        }
    }

    /** Instantly returns to locked Kids Mode and wipes parent-session traces. */
    public void exitParentMode() {
        if (!mParentMode) return;
        mParentMode = false;

        mHandler.post(new Runnable() {
            @Override
            public void run() {
                try {
                    MediaServiceManager.instance().clearSearchHistory();
                } catch (Throwable ignored) {
                }
                try {
                    PlaybackPresenter presenter = PlaybackPresenter.instance(mContext);
                    Video playing = presenter.getVideo();
                    if (playing != null && !ContentFilterEngine.isAllowed(playing)) {
                        presenter.forceFinish();
                    }
                } catch (Throwable ignored) {
                }
                notifyListeners();
            }
        });
    }

    private void notifyListeners() {
        final boolean parent = mParentMode;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            for (Listener l : mListeners) l.onModeChanged(parent);
        } else {
            mHandler.post(new Runnable() {
                @Override public void run() { for (Listener l : mListeners) l.onModeChanged(parent); }
            });
        }
    }
}
