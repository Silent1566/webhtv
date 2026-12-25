package com.fongmi.android.tv.ui.custom;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.fongmi.android.tv.R;
import com.google.android.flexbox.FlexboxLayout;

import java.util.List;
import java.util.Objects;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Mobile-only presentation of the detail page’s existing, policy-filtered rating views. */
public final class MobileRatingStrip {
    private static final int PREVIEW = 3;
    private final FlexboxLayout row;
    private final Button toggle;
    private List<TextView> scores = List.of();
    private String displayKey;
    private boolean expanded;
    private int textColor;

    public MobileRatingStrip(FlexboxLayout row) {
        this.row = row;
        toggle = new Button(row.getContext(), null, android.R.attr.borderlessButtonStyle);
        toggle.setTextSize(14);
        toggle.setAllCaps(false);
        toggle.setMinHeight(dp(48));
        toggle.setLayoutParams(new FlexboxLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        toggle.setOnClickListener(view -> {
            expanded = !expanded;
            showScores();
        });
    }

    public void setLightTheme(boolean light) {
        GradientDrawable surface = new GradientDrawable();
        surface.setColor(light ? 0xFFEAF0F5 : 0xFF202C37);
        surface.setCornerRadius(dp(14));
        row.setBackground(surface);
        textColor = light ? 0xFF12202D : 0xFFF3F6F9;
        for (TextView score : scores) score.setTextColor(textColor);
        toggle.setTextColor(light ? 0xFF106543 : 0xFF86E3B0);
    }

    public static void setScore(TextView view, String label, String value) {
        SpannableString text = new SpannableString(label + "\n" + value);
        int start = label.length() + 1;
        int slash = value.indexOf('/');
        int end = slash > 0 ? start + slash : text.length();
        text.setSpan(new RelativeSizeSpan(1.38f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setTextSize(13);
        view.setGravity(Gravity.CENTER);
        view.setIncludeFontPadding(false);
        view.setText(text);
    }

    public boolean hasOverflow() {
        return scores.size() > PREVIEW;
    }

    public void bind(String key, List<TextView> eligible) {
        if (!Objects.equals(displayKey, key)) expanded = false;
        displayKey = key;
        scores = eligible;
        row.removeView(toggle);
        row.setVisibility(scores.isEmpty() ? View.GONE : View.VISIBLE);
        for (TextView score : scores) {
            score.setTextColor(textColor);
            score.setPadding(0, dp(10), 0, dp(8));
            FlexboxLayout.LayoutParams cell = new FlexboxLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
            // Leave rounding slack, then share leftover pixels. Wide text wraps whole cells.
            cell.setFlexBasisPercent(0.33f);
            cell.setFlexGrow(1f);
            cell.setMinWidth((int) Math.ceil(Layout.getDesiredWidth(score.getText(), score.getPaint())) + dp(8));
            score.setLayoutParams(cell);
        }
        if (hasOverflow()) {
            // Keep the control at the same position when the remaining rows appear.
            row.addView(toggle, row.indexOfChild(scores.get(PREVIEW - 1)) + 1);
        }
        showScores();
    }

    private void showScores() {
        for (int i = 0; i < scores.size(); i++)
            scores.get(i).setVisibility(expanded || i < PREVIEW ? View.VISIBLE : View.GONE);
        toggle.setText(expanded ? row.getContext().getString(R.string.detail_collapse_ratings)
                : row.getContext().getString(R.string.detail_all_ratings, scores.size()));
    }

    private int dp(int value) {
        return Math.round(value * row.getResources().getDisplayMetrics().density);
    }
}
