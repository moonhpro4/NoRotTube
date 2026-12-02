package com.liskovsoft.smartyoutubetv2.common.norot;

import android.app.Activity;
import android.content.Context;
import android.widget.Toast;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.BrowseSection;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import java.util.ArrayList;
import java.util.List;

/** Sidebar entries for Parent Mode (lock icon in Kids Mode, Exit Parent Mode only in Parent Mode). */
public final class NoRotUi {
    public static final int SECTION_ID = 9001;
    private static final String TAG_UNLOCK = "norot:unlock";
    private static final String TAG_EXIT = "norot:exit";
    private static final String TAG_INFO = "norot:info";

    private NoRotUi() {}

    public static boolean isSentinel(Video v) {
        return v != null && v.channelId != null && v.channelId.startsWith("norot:");
    }

    public static BrowseSection createSection(Context context, boolean kidsMode) {
        String title = kidsMode ? "Parent Mode" : "Exit Parent Mode";
        return new BrowseSection(SECTION_ID, title, BrowseSection.TYPE_GRID, R.drawable.icon_parent_lock, false);
    }

    private static Video item(String tag, String title, String second) {
        Video v = new Video();
        v.channelId = tag;
        v.title = title;
        v.secondTitle = second;
        v.id = tag.hashCode();
        return v;
    }

    public static List<Video> buildItems(Context context) {
        List<Video> list = new ArrayList<>();
        KidsModeManager km = KidsModeManager.instance(context);
        if (km.isKidsMode()) {
            list.add(item(TAG_UNLOCK, "Unlock Parent Mode", "Enter the 4-digit PIN"));
        } else {
            list.add(item(TAG_EXIT, "Exit Parent Mode", "Lock back to Kids Mode"));
            list.add(item(TAG_INFO, "Parent dashboard", NetUtils.getDashboardUrl()));
        }
        return list;
    }

    public static void handleClick(Context context, Video v) {
        if (v == null || v.channelId == null) return;
        KidsModeManager km = KidsModeManager.instance(context);
        if (TAG_UNLOCK.equals(v.channelId)) {
            if (context instanceof Activity) {
                PinPadDialog.show((Activity) context);
            } else {
                Toast.makeText(context, "Cannot open PIN pad here", Toast.LENGTH_SHORT).show();
            }
        } else if (TAG_EXIT.equals(v.channelId)) {
            km.exitParentMode();
        } else if (TAG_INFO.equals(v.channelId)) {
            Toast.makeText(context, "Open on your phone: " + NetUtils.getDashboardUrl(), Toast.LENGTH_LONG).show();
        }
    }
}
