package com.liskovsoft.smartyoutubetv2.tv.ui.search.tags;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

/**
 * D-pad navigable on-screen keyboard (English A-Z / Arabic alphabet, digits, space, backspace, clear).
 * Replaces the system IME on the search screen.
 */
public class CustomAlphabetKeyboardView extends LinearLayout {
    public interface Listener {
        void onChar(String text);
        void onBackspace();
        void onClear();
        void onSubmit();
    }

    private static final String[] EN = {"A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z"};
    // \u0647\u0640 is shown for the heh key (as in the spec) but plain \u0647 is typed.
    private static final String[] AR = {"\u0623", "\u0628", "\u062A", "\u062B", "\u062C", "\u062D", "\u062E", "\u062F", "\u0630", "\u0631", "\u0632", "\u0633", "\u0634", "\u0635", "\u0636", "\u0637", "\u0638", "\u0639", "\u063A", "\u0641", "\u0642", "\u0643", "\u0644", "\u0645", "\u0646", "\u0647\u0640", "\u0648", "\u064A", "\u0629", "\u0649", "\u0621"};
    private static final String[] NUM = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
    private static final int COLS = 7;

    private final Listener mListener;
    private boolean mArabic;
    private Button mFirstKey;

    public CustomAlphabetKeyboardView(Context context, Listener listener) {
        super(context);
        mListener = listener;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setPadding(dp(10), dp(10), dp(10), dp(10));
        setBackgroundColor(Color.parseColor("#B3000000"));
        build();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    public void focusFirstKey() {
        if (mFirstKey != null) mFirstKey.requestFocus();
    }

    private void build() {
        removeAllViews();
        mFirstKey = null;

        addGrid(mArabic ? AR : EN);
        addGrid(NUM);

        LinearLayout controls = newRow();
        controls.addView(key("SPACE", 2, new OnClickListener() { @Override public void onClick(View v) { mListener.onChar(" "); } }));
        controls.addView(key("\u232B", 1, new OnClickListener() { @Override public void onClick(View v) { mListener.onBackspace(); } }));
        controls.addView(key("CLEAR", 2, new OnClickListener() { @Override public void onClick(View v) { mListener.onClear(); } }));
        controls.addView(key(mArabic ? "EN" : "\u0639\u0631\u0628\u064A", 1, new OnClickListener() {
            @Override public void onClick(View v) {
                mArabic = !mArabic;
                build();
                focusFirstKey();
            }
        }));
        addView(controls);

        LinearLayout go = newRow();
        go.addView(key("SEARCH", 7, new OnClickListener() { @Override public void onClick(View v) { mListener.onSubmit(); } }));
        addView(go);
    }

    private void addGrid(String[] keys) {
        LinearLayout row = null;
        for (int i = 0; i < keys.length; i++) {
            if (i % COLS == 0) {
                row = newRow();
                addView(row);
            }
            final String shown = keys[i];
            final String typed = shown.length() > 1 && shown.charAt(shown.length() - 1) == '\u0640' ? shown.substring(0, shown.length() - 1) : shown;
            row.addView(key(shown, 1, new OnClickListener() { @Override public void onClick(View v) { mListener.onChar(typed); } }));
        }
    }

    private LinearLayout newRow() {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setLayoutDirection(LAYOUT_DIRECTION_LTR); // keep the grid order stable when switching language
        addRowParams(row);
        return row;
    }

    private void addRowParams(LinearLayout row) {
        row.setLayoutParams(new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    private Button key(String label, float weight, OnClickListener click) {
        Button b = new Button(getContext());
        b.setText(label);
        b.setTextSize(label.length() > 2 ? 12 : 18);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setFocusable(true);
        b.setPadding(0, 0, 0, 0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);

        GradientDrawable normal = new GradientDrawable();
        normal.setColor(Color.parseColor("#3A3A3A"));
        normal.setCornerRadius(dp(6));
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(Color.parseColor("#E60000"));
        focused.setCornerRadius(dp(6));
        focused.setStroke(dp(2), Color.WHITE);
        StateListDrawable sl = new StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_focused}, focused);
        sl.addState(new int[]{android.R.attr.state_pressed}, focused);
        sl.addState(new int[]{}, normal);
        b.setBackground(sl);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), weight);
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        b.setLayoutParams(lp);
        b.setOnClickListener(click);
        if (mFirstKey == null) mFirstKey = b;
        return b;
    }
}
