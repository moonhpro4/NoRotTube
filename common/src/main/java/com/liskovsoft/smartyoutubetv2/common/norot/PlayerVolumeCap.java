package com.liskovsoft.smartyoutubetv2.common.norot;

import android.content.Context;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;

/** In-app volume lock: scales ExoPlayer's own gain (NOT the TV / AudioManager volume) in Kids Mode. */
public final class PlayerVolumeCap {
    private PlayerVolumeCap() {}

    public static float apply(float requested) {
        KidsModeManager km = KidsModeManager.get();
        Context c = GlobalPreferences.context();
        if (km == null || c == null || km.isParentMode()) return requested;
        int cap = NoRotStore.instance(c).getVolumeCap();
        // Ears hear loudness on a log scale: a straight 50% gain is barely noticeable.
        // Square the cap so the slider has a clear, audible effect (50% -> -12 dB, 25% -> -24 dB).
        float f = Math.max(0f, Math.min(1f, cap / 100f));
        return Math.max(0f, Math.min(1f, requested * f * f));
    }
}
