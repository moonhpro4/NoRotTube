package com.liskovsoft.smartyoutubetv2.common.norot;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.view.Window;

import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.common.R;

/** Kids Mode wallpapers: a different one every time the home screen is shown again. */
public final class KidsWallpaper {
    private static final int[] WALLPAPERS = {R.drawable.kids_bg_1, R.drawable.kids_bg_2, R.drawable.kids_bg_3, R.drawable.kids_bg_4};

    private KidsWallpaper() {}

    private static int nextIndex(Context context, boolean advance) {
        SharedPreferences p = context.getSharedPreferences("norot_wallpaper", Context.MODE_PRIVATE);
        int i = p.getInt("index", 0) % WALLPAPERS.length;
        if (advance) {
            p.edit().putInt("index", (i + 1) % WALLPAPERS.length).apply();
        }
        return i;
    }

    /** Kids Mode -> wallpaper behind the rows. Parent Mode -> the normal theme background. */
    public static void apply(Activity activity, boolean advance) {
        Window window = activity.getWindow();
        if (window == null) return;

        KidsModeManager km = KidsModeManager.instance(activity);
        if (km.isKidsMode()) {
            Drawable d = ContextCompat.getDrawable(activity, WALLPAPERS[nextIndex(activity, advance)]);
            if (d != null) window.setBackgroundDrawable(d);
        } else {
            TypedArray a = activity.getTheme().obtainStyledAttributes(new int[]{android.R.attr.windowBackground});
            Drawable original = a.getDrawable(0);
            a.recycle();
            if (original != null) window.setBackgroundDrawable(original);
        }
    }
}
