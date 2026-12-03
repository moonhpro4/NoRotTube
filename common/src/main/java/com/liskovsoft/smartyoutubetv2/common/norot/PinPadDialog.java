package com.liskovsoft.smartyoutubetv2.common.norot;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** D-pad friendly 4 digit PIN pad (no keyboard, no math question). */
public final class PinPadDialog {
    private final Activity mActivity;
    private final Dialog mDialog;
    private final TextView mDots;
    private final TextView mMessage;
    private final StringBuilder mPin = new StringBuilder();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Button[] mKeys = new Button[12];
    private final Runnable mCountdown = new Runnable() {
        @Override
        public void run() {
            long left = KidsModeManager.instance(mActivity).getLockoutRemainingMs();
            if (left > 0) {
                mMessage.setText("Too many tries. Wait " + ((left + 999) / 1000) + " s");
                setKeysEnabled(false);
                mHandler.postDelayed(this, 500);
            } else {
                mMessage.setText("Enter 4-digit Parent PIN");
                setKeysEnabled(true);
            }
        }
    };

    private boolean mUnlockOnly;

    public static void show(Activity activity) {
        new PinPadDialog(activity).mDialog.show();
    }

    /** From the lock screen: a correct PIN lifts the parent's app lock (back to Kids Mode, not Parent Mode). */
    public static void showUnlockApp(Activity activity) {
        PinPadDialog d = new PinPadDialog(activity);
        d.mUnlockOnly = true;
        d.mDialog.show();
    }

    private int dp(int v) {
        return (int) (v * mActivity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private PinPadDialog(Activity activity) {
        mActivity = activity;
        mDialog = new Dialog(activity, android.R.style.Theme_Material_Dialog_NoActionBar);
        if (mDialog.getWindow() != null) {
            mDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(36), dp(28), dp(36), dp(28));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#E6141414"));
        bg.setCornerRadius(dp(18));
        root.setBackground(bg);

        TextView title = new TextView(activity);
        title.setText("Parent Mode");
        title.setTextColor(Color.WHITE);
        title.setTextSize(26);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        mMessage = new TextView(activity);
        mMessage.setText("Enter 4-digit Parent PIN");
        mMessage.setTextColor(Color.parseColor("#BBBBBB"));
        mMessage.setTextSize(16);
        mMessage.setGravity(Gravity.CENTER);
        mMessage.setPadding(0, dp(6), 0, dp(10));
        root.addView(mMessage);

        mDots = new TextView(activity);
        mDots.setTextColor(Color.WHITE);
        mDots.setTextSize(34);
        mDots.setGravity(Gravity.CENTER);
        mDots.setPadding(0, 0, 0, dp(12));
        root.addView(mDots);

        String[][] layout = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"<", "0", "X"}};
        int idx = 0;
        for (String[] row : layout) {
            LinearLayout r = new LinearLayout(activity);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER);
            for (String label : row) {
                Button b = makeKey(label);
                mKeys[idx++] = b;
                r.addView(b);
            }
            root.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        mDialog.setContentView(root);
        mDialog.setOnKeyListener(new Dialog.OnKeyListener() {
            @Override
            public boolean onKey(android.content.DialogInterface d, int keyCode, KeyEvent event) {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
                    press(String.valueOf(keyCode - KeyEvent.KEYCODE_0));
                    return true;
                }
                if (keyCode >= KeyEvent.KEYCODE_NUMPAD_0 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9) {
                    press(String.valueOf(keyCode - KeyEvent.KEYCODE_NUMPAD_0));
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DEL) {
                    press("<");
                    return true;
                }
                return false;
            }
        });
        mDialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface d) {
                mHandler.removeCallbacksAndMessages(null);
            }
        });

        updateDots();
        mKeys[4].requestFocus(); // "5"
        mHandler.post(mCountdown);
    }

    private Button makeKey(final String label) {
        Button b = new Button(mActivity);
        String shown = "<".equals(label) ? "\u232B" : "X".equals(label) ? "\u2715" : label;
        b.setText(shown);
        b.setTextSize(24);
        b.setTextColor(Color.WHITE);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setAllCaps(false);

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.parseColor("#333333"));
        normal.setCornerRadius(dp(12));
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.parseColor("#CC0000"));
        focused.setCornerRadius(dp(12));
        focused.setStroke(dp(3), Color.WHITE);
        StateListDrawable sl = new StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_focused}, focused);
        sl.addState(new int[]{android.R.attr.state_pressed}, focused);
        sl.addState(new int[]{}, normal);
        b.setBackground(sl);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(84), dp(64));
        lp.setMargins(dp(5), dp(5), dp(5), dp(5));
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { press(label); }
        });
        return b;
    }

    private void setKeysEnabled(boolean enabled) {
        for (Button b : mKeys) if (b != null) b.setEnabled(enabled);
    }

    private void updateDots() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            sb.append(i < mPin.length() ? "\u25CF" : "\u25CB");
            if (i < 3) sb.append("  ");
        }
        mDots.setText(sb.toString());
    }

    private void press(String label) {
        KidsModeManager km = KidsModeManager.instance(mActivity);
        if (km.getLockoutRemainingMs() > 0) {
            mHandler.removeCallbacks(mCountdown);
            mHandler.post(mCountdown);
            return;
        }
        if ("X".equals(label)) {
            mDialog.dismiss();
            return;
        }
        if ("<".equals(label)) {
            if (mPin.length() > 0) mPin.deleteCharAt(mPin.length() - 1);
            updateDots();
            return;
        }
        if (mPin.length() >= 4) return;
        mPin.append(label);
        updateDots();

        if (mPin.length() == 4) {
            KidsModeManager.PinResult r = mUnlockOnly ? km.checkPin(mPin.toString()) : km.tryUnlock(mPin.toString());
            mPin.setLength(0);
            updateDots();
            if (r == KidsModeManager.PinResult.OK) {
                if (mUnlockOnly) km.setAppLocked(false);
                mDialog.dismiss();
            } else if (r == KidsModeManager.PinResult.LOCKED) {
                mHandler.removeCallbacks(mCountdown);
                mHandler.post(mCountdown);
            } else {
                mMessage.setText("Wrong PIN. " + km.getAttemptsLeftBeforeLock() + " tries left");
            }
        }
    }
}
