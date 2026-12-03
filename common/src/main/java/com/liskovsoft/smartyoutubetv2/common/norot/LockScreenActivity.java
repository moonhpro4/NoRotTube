package com.liskovsoft.smartyoutubetv2.common.norot;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.common.R;

/** Shown over everything while the parent has locked the app from the dashboard. */
public class LockScreenActivity extends Activity {
    private final KidsModeManager.Listener mListener = new KidsModeManager.Listener() {
        @Override
        public void onModeChanged(boolean parentMode) {
            if (!KidsModeManager.instance(LockScreenActivity.this).isAppLocked()) finish();
        }
    };

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#0F0F0F"));
        root.setPadding(dp(48), dp(32), dp(48), dp(32));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.icon_parent_lock);
        root.addView(icon, new LinearLayout.LayoutParams(dp(110), dp(110)));

        TextView title = new TextView(this);
        title.setText("Your parent has locked the YouTube app");
        title.setTextColor(Color.WHITE);
        title.setTextSize(32);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(18), 0, dp(8));
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Please ask them to unlock it.");
        sub.setTextColor(Color.parseColor("#BBBBBB"));
        sub.setTextSize(22);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, 0, 0, dp(28));
        root.addView(sub);

        Button unlock = new Button(this);
        unlock.setText("Parent unlock");
        unlock.setTextColor(Color.WHITE);
        unlock.setAllCaps(false);
        unlock.setTextSize(18);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#E60000"));
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(3), Color.WHITE);
        unlock.setBackground(bg);
        unlock.setFocusable(true);
        unlock.setPadding(dp(28), dp(10), dp(28), dp(10));
        unlock.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { PinPadDialog.showUnlockApp(LockScreenActivity.this); }
        });
        root.addView(unlock, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(52)));

        setContentView(root);
        unlock.requestFocus();
    }

    @Override
    protected void onStart() {
        super.onStart();
        KidsModeManager km = KidsModeManager.instance(this);
        km.addListener(mListener);
        if (!km.isAppLocked()) finish();
    }

    @Override
    protected void onStop() {
        super.onStop();
        KidsModeManager.instance(this).removeListener(mListener);
    }

    @Override
    public void onBackPressed() {
        moveTaskToBack(true); // can leave the app, but can't get past the lock
    }
}
