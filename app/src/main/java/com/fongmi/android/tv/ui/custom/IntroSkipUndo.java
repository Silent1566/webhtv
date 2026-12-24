package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.Util;

/** A single transient action, independent of the auto-hiding playback controls. */
public final class IntroSkipUndo {
    private static final long WINDOW_MS = 5_000;
    private final Activity activity;
    private final Runnable expire = this::dismiss;
    private TextView prompt;
    private Runnable action;
    private long deadline;
    private int claimedKey = KeyEvent.KEYCODE_UNKNOWN;

    public IntroSkipUndo(Activity activity) {
        this.activity = activity;
    }

    public boolean show(String name, Runnable undo) {
        dismiss();
        if (activity.isFinishing() || activity.isDestroyed()) return false;
        ViewGroup parent = activity.findViewById(android.R.id.content);
        if (!(parent instanceof FrameLayout)) return false;
        float dp = parent.getResources().getDisplayMetrics().density;
        TextView button = new TextView(activity);
        button.setText(activity.getString(Util.isLeanback() ? R.string.intro_skip_undo_remote
                : R.string.intro_skip_undo_action, name));
        button.setTextColor(Color.WHITE);
        button.setTextSize(Util.isLeanback() ? 18 : 16);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(Math.round(48 * dp));
        int pad = Math.round(16 * dp);
        button.setPadding(pad, pad / 2, pad, pad / 2);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xE6202124);
        background.setCornerRadius(12 * dp);
        button.setBackground(background);
        button.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        button.setOnClickListener(v -> { if (prompt == v) performUndo(); });
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        params.setMarginEnd(pad);
        params.topMargin = 3 * pad;
        parent.addView(button, params);
        prompt = button;
        action = undo;
        deadline = SystemClock.elapsedRealtime() + WINDOW_MS;
        button.postDelayed(expire, WINDOW_MS);
        return true;
    }

    public void dismiss() {
        if (prompt != null) {
            prompt.removeCallbacks(expire);
            if (prompt.getParent() instanceof ViewGroup group) group.removeView(prompt);
        }
        prompt = null;
        action = null;
    }

    private void performUndo() {
        Runnable current = action;
        dismiss();
        if (current != null && SystemClock.elapsedRealtime() < deadline) current.run();
    }

    public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (claimedKey != KeyEvent.KEYCODE_UNKNOWN && key == claimedKey) {
            if (event.getAction() == KeyEvent.ACTION_UP) claimedKey = KeyEvent.KEYCODE_UNKNOWN;
            return true;
        }
        if (action == null || event.getAction() != KeyEvent.ACTION_DOWN) return false;
        if (SystemClock.elapsedRealtime() >= deadline || (key != KeyEvent.KEYCODE_DPAD_CENTER
                && key != KeyEvent.KEYCODE_ENTER && key != KeyEvent.KEYCODE_NUMPAD_ENTER)) {
            dismiss();
            return false;
        }
        if (event.getRepeatCount() != 0 || event.isCanceled()) return false;
        claimedKey = key;
        performUndo();
        return true;
    }
}
