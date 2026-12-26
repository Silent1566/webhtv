package com.fongmi.android.tv.ui.custom;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.fongmi.android.tv.R;

import static android.view.View.MeasureSpec.AT_MOST;
import static android.view.View.MeasureSpec.makeMeasureSpec;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Shared overflow for the compact detail, fusion and playback action rows. */
public final class DetailMoreMenu {

    private DetailMoreMenu() {}

    public record Action(@StringRes int label, @DrawableRes int icon, boolean enabled, Runnable callback) {
        private boolean isTheme() {
            return label == R.string.metadata_switch_light || label == R.string.metadata_switch_dark;
        }
    }

    public static Action match(boolean enabled, Runnable callback) {
        return new Action(R.string.metadata_match_action, R.drawable.ic_search, enabled, callback);
    }

    public static Action season(Runnable callback) {
        return new Action(R.string.metadata_manual_season_action, R.drawable.ic_audio_list, true, callback);
    }

    public static Action theme(boolean light, Runnable callback) {
        return light ? new Action(R.string.metadata_switch_dark, R.drawable.ic_control_night_mode_high, true, callback)
                : new Action(R.string.metadata_switch_light, R.drawable.ic_widget_bright_high, true, callback);
    }

    public static void show(View anchor, boolean light, Action... actions) {
        if (!anchor.isAttachedToWindow()) return;
        PopupWindow popup = create(anchor.getContext(), light, actions);
        if (popup == null) return;
        Rect frame = new Rect();
        anchor.getWindowVisibleDisplayFrame(frame);
        int width = Math.min(frame.width(), anchor.getRootView().getWidth()) - dp(anchor.getContext(), 24);
        int height = popup.getMaxAvailableHeight(anchor);
        if (width <= 0 || height <= 0) return;
        View content = popup.getContentView();
        content.measure(makeMeasureSpec(width, AT_MOST), makeMeasureSpec(height, AT_MOST));
        popup.setWidth(content.getMeasuredWidth());
        popup.setHeight(content.getMeasuredHeight());
        popup.showAsDropDown(anchor, 0, 0, Gravity.END);
    }

    static PopupWindow create(Context context, boolean light, Action... actions) {
        ScrollView scroll = new ScrollView(context);
        // Only individual actions should receive keyboard focus and its highlight.
        scroll.setFocusable(false);
        LinearLayout rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setMinimumWidth(dp(context, 164));
        int inset = dp(context, 6);
        rows.setPadding(inset, inset, inset, inset);
        scroll.addView(rows, MATCH_PARENT, WRAP_CONTENT);
        PopupWindow popup = new PopupWindow(scroll, WRAP_CONTENT, WRAP_CONTENT, true);
        int line = light ? 0x2212202D : 0x2EFFFFFF;
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(light ? 0xF7FFFFFF : 0xF5141B23);
        surface.setCornerRadius(dp(context, 18));
        surface.setStroke(Math.max(1, dp(context, 1) / 2), line);
        popup.setBackgroundDrawable(surface);
        popup.setElevation(dp(context, 10));
        popup.setOutsideTouchable(true);
        for (Action action : actions) {
            if (action == null) continue;
            TextView item = item(context, light, action);
            if (rows.getChildCount() > 0 && action.isTheme()) {
                // Draw the group separator without letting it dictate the popup width.
                GradientDrawable divider = new GradientDrawable();
                divider.setColor(line);
                divider.setSize(-1, 1);
                int side = dp(context, 12);
                item.setForeground(new InsetDrawable(divider, side, 0, side, 0));
                item.setForegroundGravity(Gravity.FILL_HORIZONTAL | Gravity.TOP);
            }
            if (action.enabled) item.setOnClickListener(view -> {
                popup.dismiss();
                action.callback.run();
            });
            rows.addView(item, MATCH_PARENT, WRAP_CONTENT);
        }
        return rows.getChildCount() == 0 ? null : popup;
    }

    private static TextView item(Context context, boolean light, Action action) {
        TextView item = new TextView(context);
        item.setText(action.label);
        item.setTextColor(light ? 0xFF12202D : Color.WHITE);
        item.setTextSize(15);
        item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        item.setMinHeight(dp(context, 48));
        int side = dp(context, 12);
        int vertical = dp(context, 8);
        item.setPaddingRelative(side, vertical, side, vertical);
        Drawable icon = context.getDrawable(action.icon).mutate();
        icon.setBounds(0, 0, dp(context, 20), dp(context, 20));
        icon.setTint(light ? 0xFF485D6E : 0xFFB9C8D8);
        item.setCompoundDrawablesRelative(icon, null, null, null);
        item.setCompoundDrawablePadding(side);
        GradientDrawable mask = new GradientDrawable();
        mask.setCornerRadius(dp(context, 12));
        mask.setColor(Color.WHITE);
        item.setBackground(new RippleDrawable(ColorStateList.valueOf(light ? 0x2812202D : 0x38FFFFFF), null, mask));
        item.setEnabled(action.enabled);
        item.setFocusable(action.enabled);
        if (!action.enabled) item.setAlpha(0.5f);
        return item;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
