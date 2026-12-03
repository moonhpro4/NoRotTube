package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.norot.KidsModeManager;
import com.liskovsoft.smartyoutubetv2.common.norot.WatchHistoryDb;

/** Logs every video watched in Kids Mode (title, channel, thumbnail, time, exact watch duration). */
public class WatchLogController extends BasePlayerController {
    private static final long TICK_MS = 5_000;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private String mCurrentId;
    private long mRowId = -1;
    private long mWatchedMs;
    private long mLastTick;
    private boolean mRunning;

    private final Runnable mTick = new Runnable() {
        @Override
        public void run() {
            tick();
            if (mRunning) mHandler.postDelayed(this, TICK_MS);
        }
    };

    private void startTicking() {
        if (mRunning) return;
        mRunning = true;
        mLastTick = SystemClock.elapsedRealtime();
        mHandler.postDelayed(mTick, 1_000);
    }

    private void stopTicking() {
        tick();
        mRunning = false;
        mHandler.removeCallbacks(mTick);
        mCurrentId = null;
        mRowId = -1;
    }

    private void tick() {
        long now = SystemClock.elapsedRealtime();
        long dt = now - mLastTick;
        mLastTick = now;

        try {
            PlaybackView player = getPlayer();
            Video video = getVideo();
            Context ctx = GlobalPreferences.context();
            KidsModeManager km = KidsModeManager.get();
            if (player == null || video == null || video.videoId == null || ctx == null) return;
            if (km == null || !km.isKidsMode()) { // only Kids Mode is logged
                mCurrentId = null;
                return;
            }

            WatchHistoryDb db = WatchHistoryDb.instance(ctx);
            if (!video.videoId.equals(mCurrentId)) {
                mCurrentId = video.videoId;
                mWatchedMs = 0;
                mRowId = db.insert(video.videoId, video.title, video.getAuthor(),
                        "https://i.ytimg.com/vi/" + video.videoId + "/mqdefault.jpg", System.currentTimeMillis());
            }

            if (player.isPlaying()) {
                mWatchedMs += Math.min(dt, TICK_MS * 2);
                db.updateDuration(mRowId, mWatchedMs);
            }
        } catch (Throwable ignored) {
            // logging must never break playback
        }
    }

    @Override
    public void onVideoLoaded(Video item) {
        startTicking();
    }

    @Override
    public void onEngineReleased() {
        stopTicking();
    }

    @Override
    public void onViewDestroyed() {
        stopTicking();
    }

    @Override
    public void onFinish() {
        stopTicking();
    }
}
