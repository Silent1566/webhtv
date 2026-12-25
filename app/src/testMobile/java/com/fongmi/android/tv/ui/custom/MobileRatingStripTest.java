package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import com.fongmi.android.tv.R;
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
        MobileRatingStrip.setScore(text, name, value);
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
        assertVisible(3);
        assertEquals(scores.get(0).getTop(), scores.get(2).getTop());
        assertEquals("IMDb\n8.9/10", scores.get(0).getText().toString());
        assertEquals("烂番茄\n92%", scores.get(1).getText().toString());
        assertEquals("TMDB\n8.416/10", scores.get(2).getText().toString());
        Button toggle = (Button) row.getChildAt(3);
        assertEquals("全部评分 · 12", toggle.getText().toString());
        assertTrue(toggle.getHeight() >= 48);
        int top = toggle.getTop();
        int height = row.getHeight();
        capture("twelve-collapsed.png");
        assertTrue(toggle.performClick());
        layout(296);
        assertEquals(top, toggle.getTop());
        assertTrue(strip.hasOverflow());
        assertEquals("收起评分", toggle.getText().toString());
        assertVisible(12);
        assertTrue(scores.get(3).getTop() >= toggle.getBottom());
        assertEquals("Metacritic\n92/100", scores.get(4).getText().toString());
        assertEquals("Letterboxd\n4.5/5", scores.get(5).getText().toString());
        assertEquals("RogerEbert\n4.0/4", scores.get(8).getText().toString());
        capture("twelve-expanded.png");
        toggle.performClick();
        layout(296);
        assertVisible(3);
        assertEquals(height, row.getHeight());
    }

    @Test public void sameTitleRefreshKeepsDisclosureButNewSourceOrTitleResetsIt() {
        addTwelve();
        strip.bind("site1/movie", scores);
        row.getChildAt(3).performClick();
        strip.bind("site1/movie", scores);
        assertVisible(12);
        strip.bind("site2/movie", scores);
        assertVisible(3);
        row.getChildAt(3).performClick();
        strip.bind("site2/other", scores);
        assertVisible(3);
    }

    @Test public void noEmptyGapOrRedundantControlAndLateScoresAreCountedOnce() {
        strip.bind("a", scores);
        assertEquals(View.GONE, row.getVisibility());
        for (String name : List.of("IMDb", "豆瓣", "TMDB")) {
            add(name, "8.0/10");
            strip.bind("a", scores);
            assertEquals(View.VISIBLE, row.getVisibility());
            assertEquals(scores.size(), row.getChildCount());
            assertFalse(strip.hasOverflow());
        }
        add("Trakt", "85%");
        strip.bind("a", scores);
        assertVisible(3);
        assertEquals("全部评分 · 4", ((Button) row.getChildAt(3)).getText().toString());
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
        row.getChildAt(3).performClick();
        layout(256);
        assertVisible(12);
        for (TextView score : scores) {
            assertTrue(score.getLeft() >= 0 && score.getRight() <= row.getWidth());
            assertTrue(score.getLineCount() >= 2);
            for (int i = 0; i < score.getLineCount(); i++) {
                assertEquals(0, score.getLayout().getEllipsisCount(i));
                assertTrue(score.getLayout().getLineWidth(i) <= score.getWidth() + 1);
            }
        }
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

    private void capture(String name) throws IOException {
        String dir = System.getenv("WEBHTV_RATINGS_CAPTURE_DIR");
        if (dir == null) return;
        Bitmap bitmap = Bitmap.createBitmap(row.getWidth(), row.getHeight(), Bitmap.Config.ARGB_8888);
        row.draw(new Canvas(bitmap));
        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
        } finally {
            bitmap.recycle();
        }
    }
}
