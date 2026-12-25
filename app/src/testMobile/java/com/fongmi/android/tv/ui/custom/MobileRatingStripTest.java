package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.fongmi.android.tv.ui.helper.MetadataRatingPresentation;
import com.google.android.flexbox.FlexWrap;
import com.google.android.flexbox.FlexboxLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 28, application = Application.class, qualifiers = "zh-rCN-w360dp-h640dp-port-mdpi")
public class MobileRatingStripTest {
    private ActivityController<Activity> controller;
    private FlexboxLayout row;
    private MobileRatingStrip strip;
    private final List<TextView> scores = new ArrayList<>();

    @Before public void setUp() {
        controller = Robolectric.buildActivity(Activity.class);
        Activity activity = controller.get();
        activity.setTheme(R.style.Theme_App);
        controller.setup();
        row = new FlexboxLayout(activity);
        row.setFlexWrap(FlexWrap.WRAP);
        strip = new MobileRatingStrip(row);
        strip.setLightTheme(true);
    }

    @After public void tearDown() {
        controller.pause().stop().destroy();
    }

    private void add(String name, String value) {
        TextView text = new TextView(row.getContext());
        RatingSource source = MetadataRatingPresentation.defaultOrder().stream()
                .filter(s -> name.equals(MetadataRatingPresentation.shortLabel(s))).findFirst().orElseThrow();
        MobileRatingStrip.setScore(text, name, value, MetadataRatingPresentation.colorInt(source));
        scores.add(text);
        row.addView(text);
    }

    private void addTwelve() {
        add("IMDb", "8.9/10");
        add("烂番茄", "92%");
        add("TMDB", "8.416/10");
        add("豆瓣", "9.1/10");
        add("Metacritic", "92/100");
        add("Letterboxd", "4.5/5");
        add("爆米花", "95%");
        add("Trakt", "89%");
        add("RogerEbert", "4.0/4");
        add("Bangumi", "8.6/10");
        add("MAL", "8.8/10");
        add("MDBList", "8.7/10");
    }

    @Test public void twelveKeepNativeUnitsAndExpandInPlace() throws IOException {
        addTwelve();
        strip.bind("movie", scores);
        assertTrue(strip.hasOverflow());
        layout(296);
        assertVisible(6);
        assertEquals(scores.get(0).getTop(), scores.get(2).getTop());
        assertEquals("IMDb 8.9/10", scores.get(0).getText().toString());
        assertEquals("烂番茄 92%", scores.get(1).getText().toString());
        assertEquals("TMDB 8.416/10", scores.get(2).getText().toString());
        assertEquals(scores.get(3).getTop(), scores.get(5).getTop());
        Button toggle = (Button) row.getChildAt(6);
        assertTrue(toggle.getTop() >= scores.get(5).getBottom());
        assertEquals("全部评分 · 12", toggle.getText().toString());
        assertTrue(toggle.getHeight() >= 48);
        int top = toggle.getTop();
        int height = row.getHeight();
        capture("twelve-collapsed.png", 0xFFF2F4F6);
        assertTrue(toggle.performClick());
        layout(296);
        assertEquals(top, toggle.getTop());
        assertTrue(strip.hasOverflow());
        assertEquals("收起评分", toggle.getText().toString());
        assertVisible(12);
        assertTrue(scores.get(6).getTop() >= toggle.getBottom());
        assertEquals("Metacritic 92/100", scores.get(4).getText().toString());
        assertEquals("Letterboxd 4.5/5", scores.get(5).getText().toString());
        assertEquals("RogerEbert 4.0/4", scores.get(8).getText().toString());
        capture("twelve-expanded.png", 0xFFF2F4F6);
        toggle.performClick();
        layout(296);
        assertVisible(6);
        assertEquals(height, row.getHeight());
    }

    @Test public void elevenScoresKeepTheLastPairCenteredAndTheToggleInPlace() throws IOException {
        add("TMDB", "8.5/10");
        add("豆瓣", "9.1/10");
        add("Bangumi", "8.2/10");
        add("IMDb", "8.9/10");
        add("烂番茄", "91%");
        add("爆米花", "95%");
        add("Metacritic", "92/100");
        add("Trakt", "88%");
        add("Letterboxd", "4.4/5");
        add("RogerEbert", "3.0/4");
        add("MDBList", "8.7/10");
        strip.setLightTheme(false);
        strip.bind("movie", scores);
        layout(296);
        assertVisible(6);
        Button toggle = (Button) row.getChildAt(6);
        assertEquals("全部评分 · 11", toggle.getText().toString());
        int top = toggle.getTop();
        capture("eleven-collapsed.png", 0xFF202934);
        assertTrue(toggle.performClick());
        layout(296);
        assertVisible(11);
        assertEquals(top, toggle.getTop());
        assertEquals(scores.get(9).getTop(), scores.get(10).getTop());
        assertTrue(scores.get(9).getTop() >= scores.get(8).getBottom());
        assertEquals(scores.get(9).getLeft(), row.getWidth() - scores.get(10).getRight(), 1);
        capture("eleven-expanded.png", 0xFF202934);
    }

    @Test public void sameTitleRefreshKeepsDisclosureButNewSourceOrTitleResetsIt() {
        addTwelve();
        strip.bind("site1/movie", scores);
        row.getChildAt(6).performClick();
        strip.bind("site1/movie", scores);
        assertVisible(12);
        strip.bind("site2/movie", scores);
        assertVisible(6);
        row.getChildAt(6).performClick();
        strip.bind("site2/other", scores);
        assertVisible(6);
    }

    @Test public void noEmptyGapOrRedundantControlAndLateScoresAreCountedOnce() {
        strip.bind("a", scores);
        assertEquals(View.GONE, row.getVisibility());
        for (String name : List.of("IMDb", "豆瓣", "TMDB", "Trakt", "MAL", "MDBList")) {
            add(name, "8.0/10");
            strip.bind("a", scores);
            assertEquals(View.VISIBLE, row.getVisibility());
            assertEquals(scores.size(), row.getChildCount());
            assertFalse(strip.hasOverflow());
            assertEquals(scores.size() > 3, strip.hasMultipleRows());
        }
        add("Letterboxd", "4.5/5");
        strip.bind("a", scores);
        assertVisible(6);
        assertEquals("全部评分 · 7", ((Button) row.getChildAt(6)).getText().toString());
        assertTrue(strip.hasOverflow());
        row.removeAllViews();
        scores.clear();
        strip.bind("a", scores);
        assertFalse(strip.hasOverflow());
        assertEquals(View.GONE, row.getVisibility());
    }

    @Test public void narrowLargeTypeWrapsWithoutClippingOrChangingOrder() {
        addTwelve();
        for (TextView score : scores) score.setTextSize(24);
        strip.bind("a", scores);
        strip.setLightTheme(false);
        row.getChildAt(6).performClick();
        layout(256);
        assertVisible(12);
        for (TextView score : scores) {
            assertTrue(score.getLeft() >= 0 && score.getRight() <= row.getWidth());
            assertEquals(1, score.getLineCount());
            for (int i = 0; i < score.getLineCount(); i++) {
                assertEquals(0, score.getLayout().getEllipsisCount(i));
                assertTrue(score.getLayout().getLineWidth(i) <= score.getWidth() - score.getPaddingLeft() - score.getPaddingRight() + 1);
            }
        }
    }

    @Test public void inlineMarksKeepPlatformNamesAccessibleAndThemeSwitchesInPlace() throws IOException {
        addTwelve();
        strip.bind("movie", scores);
        row.getChildAt(6).performClick();
        layout(296);
        assertNull(row.getBackground());
        for (TextView score : scores) {
            assertNotNull(score.getBackground());
            assertEquals(1, score.getLineCount());
            Spanned text = (Spanned) score.getText();
            assertEquals(text.toString(), score.getContentDescription());
            assertEquals(1, text.getSpans(0, text.length(), ReplacementSpan.class).length);
            assertEquals(text.toString().split(" ")[0], score.getTooltipText());
        }
        int lightText = scores.get(0).getCurrentTextColor();
        strip.setLightTheme(false);
        layout(296);
        assertNull(row.getBackground());
        assertNotEquals(lightText, scores.get(0).getCurrentTextColor());
        assertVisible(12);
        capture("twelve-dark.png", 0xFF202934);
    }

    @Test public void fiveScoresNeedNoButtonAndKeepTheCompactOverview() throws IOException {
        add("TMDB", "7.167/10");
        add("豆瓣", "6.5/10");
        add("IMDb", "5.9/10");
        add("Trakt", "77%");
        add("MDBList", "3.9/10");
        strip.bind("tv", scores);
        layout(296);
        assertEquals(5, row.getChildCount());
        assertVisible(5);
        for (TextView score : scores) {
            assertEquals(1, score.getLineCount());
            assertEquals(scores.get(0).getHeight(), score.getHeight());
        }
        assertEquals(scores.get(0).getTop(), scores.get(2).getTop());
        assertEquals(scores.get(3).getTop(), scores.get(4).getTop());
        assertTrue(scores.get(3).getTop() >= scores.get(2).getBottom());
        assertEquals("TMDB 7.167/10", scores.get(0).getContentDescription());
        assertTrue(strip.hasMultipleRows());
        assertFalse(strip.hasOverflow());
        assertTrue(row.getHeight() <= 72);
        strip.setLightTheme(false);
        capture("five-dark.png", 0xFF202934);
    }

    private void assertVisible(int count) {
        for (int i = 0; i < scores.size(); i++)
            assertEquals("index " + i, i < count ? View.VISIBLE : View.GONE, scores.get(i).getVisibility());
    }

    private void layout(int width) {
        row.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        row.layout(0, 0, width, row.getMeasuredHeight());
    }

    private void capture(String name, int backdrop) throws IOException {
        String dir = System.getenv("WEBHTV_RATINGS_CAPTURE_DIR");
        if (dir == null) return;
        Bitmap bitmap = Bitmap.createBitmap(row.getWidth(), row.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(backdrop);
        row.draw(canvas);
        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
        } finally {
            bitmap.recycle();
        }
    }
}
