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
        return Math.max(0f, Math.min(1f, requested * cap / 100f));
    }
}
