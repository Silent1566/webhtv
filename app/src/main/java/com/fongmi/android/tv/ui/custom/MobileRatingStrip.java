package com.fongmi.android.tv.ui.custom;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.ReplacementSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.widget.TooltipCompat;
import androidx.core.graphics.PathParser;

import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.fongmi.android.tv.ui.helper.MetadataRatingPresentation;
import com.google.android.flexbox.FlexboxLayout;
import com.google.android.flexbox.JustifyContent;

import java.util.List;

import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Mobile-only presentation of the detail page’s existing, policy-filtered rating views. */
public final class MobileRatingStrip {
    private static final int COLUMNS = 3;
    private final FlexboxLayout row;
    private List<TextView> scores = List.of();
    private int textColor;

    public MobileRatingStrip(FlexboxLayout row) {
        this.row = row;
        row.setBackground(null);
        row.setJustifyContent(JustifyContent.CENTER);
    }

    public void setLightTheme(boolean light) {
        textColor = light ? 0xFF12202D : 0xFFF3F6F9;
        for (TextView score : scores) styleScore(score);
    }

    private void styleScore(TextView score) {
        score.setTextColor(textColor);
        score.setBackground(null);
    }

    public static void setScore(TextView view, String label, String value, int accentColor) {
        // Replace only the visible label; the underlying text still identifies the source.
        SpannableString text = new SpannableString(label + " " + value);
        RatingSource source = MetadataRatingPresentation.parseLegacyPlatform(label);
        if (source != null) text.setSpan(new PlatformMark(source, accentColor), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int start = label.length() + 1;
        int slash = value.indexOf('/');
        int end = slash > 0 ? start + slash : text.length();
        text.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (end < text.length()) text.setSpan(new RelativeSizeSpan(0.74f), end, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setTextSize(15);
        view.setGravity(Gravity.CENTER);
        view.setIncludeFontPadding(false);
        view.setText(text);
        view.setContentDescription(text.toString());
        TooltipCompat.setTooltipText(view, label);
    }

    // Narrow screens reserve space for playback as soon as a second row is needed.
    public boolean hasMultipleRows() {
        return scores.size() > COLUMNS;
    }

    public void bind(List<TextView> eligible) {
        scores = eligible;
        row.setVisibility(scores.isEmpty() ? View.GONE : View.VISIBLE);
        for (TextView score : scores) {
            score.setVisibility(View.VISIBLE);
            styleScore(score);
            // Measure at natural width first: widening a wrapped cell later retains its two-line height.
            score.setMinWidth(dp(86));
            score.setMinHeight(dp(24));
            score.setPadding(dp(6), dp(2), dp(6), dp(2));
            FlexboxLayout.LayoutParams cell = new FlexboxLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
            cell.setMargins(dp(3), dp(2), dp(3), dp(2));
            score.setLayoutParams(cell);
        }
    }

    private int dp(int value) {
        return Math.round(value * row.getResources().getDisplayMetrics().density);
    }

    /** Small vector and letter marks in a 16-unit viewport, scaled with the score. */
    private static final class PlatformMark extends ReplacementSpan {
        private static final Path LEAVES = PathParser.createPathFromPathData("M8,0 L9,3 14,2 11,5 13,7 8,5 4,7 5,4 2,2 7,3 Z");
        private static final Path TUB = PathParser.createPathFromPathData("M2,5 H14 L12,16 H4 Z");
        private static final Path STRIPES = PathParser.createPathFromPathData("M4,5 H6 L7,16 H5.5 Z M10,5 H12 L10.5,16 H9 Z");
        private static final Path CHECK = PathParser.createPathFromPathData("M3,8 L4.5,6.5 7,9 12,4 13.5,5.5 7,12 Z");
        private static final Path STAR = PathParser.createPathFromPathData("M8,0 L10.4,5.2 16,6 12,10 13,16 8,13 3,16 4,10 0,6 5.6,5.2 Z");
        private final RatingSource source;
        private final int accent;
        private final int width;
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);

        PlatformMark(RatingSource source, int accent) {
            this.source = source;
            this.accent = accent;
            width = switch (source) {
                case IMDB, TMDB -> 27;
                case MY_ANIME_LIST, MDBLIST, LETTERBOXD -> 24;
                default -> 16;
            };
            ink.setTypeface(Typeface.DEFAULT_BOLD);
            ink.setTextAlign(Paint.Align.CENTER);
        }

        @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            return Math.round(width * paint.getTextSize() / 15f);
        }

        @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
            float scale = paint.getTextSize() / 15f;
            canvas.save();
            canvas.translate(x, y + (paint.ascent() + paint.descent()) / 2f - 8 * scale);
            canvas.scale(scale, scale);
            ink.setColor(accent);
            switch (source) {
                case IMDB -> badge(canvas, "IMDb", accent, Color.BLACK);
                case TMDB -> badge(canvas, "TMDB", 0xFF09283E, 0xFF68DDCE);
                case DOUBAN -> badge(canvas, "豆", 0xFF07853A, Color.WHITE);
                case BANGUMI -> badge(canvas, "bgm", 0xFFD04E7A, Color.WHITE);
                case METACRITIC -> badge(canvas, "M", 0xFF4A982B, Color.WHITE);
                case MY_ANIME_LIST -> badge(canvas, "MAL", accent, Color.WHITE);
                case MDBLIST -> badge(canvas, "MDB", accent, 0xFF072639);
                case ROTTEN_TOMATOES -> {
                    canvas.drawOval(0, 3, 16, 16, ink);
                    ink.setColor(0xFF239346);
                    canvas.drawPath(LEAVES, ink);
                }
                case ROTTEN_TOMATOES_AUDIENCE -> {
                    ink.setColor(0xFFDD342A);
                    canvas.drawPath(TUB, ink);
                    ink.setColor(Color.WHITE);
                    canvas.drawPath(STRIPES, ink);
                    ink.setColor(0xFFFFC641);
                    canvas.drawCircle(4, 4, 3, ink);
                    canvas.drawCircle(8, 3, 3, ink);
                    canvas.drawCircle(12, 4, 3, ink);
                }
                case TRAKT -> {
                    canvas.drawCircle(8, 8, 8, ink);
                    ink.setColor(Color.WHITE);
                    canvas.drawPath(CHECK, ink);
                }
                case LETTERBOXD -> {
                    canvas.drawCircle(12, 8, 5, ink);
                    ink.setColor(0xFFFF8000);
                    canvas.drawCircle(5, 8, 5, ink);
                    ink.setColor(0xFF40BCF4);
                    canvas.drawCircle(19, 8, 5, ink);
                }
                case ROGER_EBERT -> canvas.drawPath(STAR, ink);
            }
            canvas.restore();
        }

        private void badge(Canvas canvas, String name, int fill, int foreground) {
            ink.setColor(fill);
            canvas.drawRoundRect(0, 0, width, 16, 3, 3, ink);
            ink.setColor(foreground);
            ink.setTextSize(name.length() == 1 ? 12 : 10);
            ink.setTextScaleX(1f);
            ink.setTextScaleX(Math.min(1f, (width - 3) / ink.measureText(name)));
            canvas.drawText(name, width / 2f, 8 - (ink.ascent() + ink.descent()) / 2f, ink);
        }
    }
}
