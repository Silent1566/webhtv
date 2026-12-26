package com.fongmi.android.tv.player.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;

import androidx.media3.ui.danmaku.Danmaku;
import androidx.media3.ui.danmaku.DanmakuConfig;
import androidx.media3.ui.danmaku.DanmakuView;
import androidx.media3.ui.danmaku.SpecialDanmakuMotion;
import androidx.media3.ui.danmaku.parser.BiliParser;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.util.ReflectionHelpers;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
@LooperMode(LooperMode.Mode.PAUSED)
public final class DanmakuSpecialEffectsTest {

    @Test
    public void parsesCatTvPositionedMotionWithoutChangingStandardBiliMode7() throws Exception {
        String extension = "[0.15,0.40,\"0.25-1.0\",2.0,\"路线提示\",30,15,0.85,0.65,1600,500,\"false\",\"\",\"0\",\"M0.15,0.40L0.60,0.50L0.85,0.65\"]";
        String standard = "[336,219,1,3,25,0,\"标准定位弹幕\"]";
        String xml = "<i>"
                + "<d p=\"1.0,7,25,16711680,0,0,0,0\">" + extension + "</d>"
                + "<d p=\"2.0,7,25,16777215,0,0,0,0\">" + standard + "</d>"
                + "</i>";

        List<Danmaku> items = BiliParser.INSTANCE.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

        assertEquals(2, items.size());
        Danmaku effect = items.get(0);
        assertEquals("路线提示", effect.text);
        assertEquals(Danmaku.TYPE_POSITIONED, effect.type);
        assertEquals(Danmaku.POOL_SPECIAL, effect.pool);
        assertEquals(1000L, effect.timeMs);
        assertEquals(0.15f, effect.x, 0.001f);
        assertEquals(0.40f, effect.y, 0.001f);
        assertNotNull(effect.specialMotion);
        assertEquals(0.25f, effect.specialMotion.startAlpha, 0.001f);
        assertEquals(1f, effect.specialMotion.endAlpha, 0.001f);
        assertEquals(30f, effect.specialMotion.rotationZ, 0f);
        assertEquals(15f, effect.specialMotion.rotationY, 0f);
        assertEquals(500L, effect.specialMotion.translationStartDelayMs);
        assertEquals(1600L, effect.specialMotion.translationDurationMs);
        assertTrue(effect.specialMotion.quadraticEaseOut);
        assertEquals(3, effect.specialMotion.getPathPointCount());
        assertEquals(0.60f, effect.specialMotion.getPathX(1), 0.001f);
        assertEquals(0.50f, effect.specialMotion.getPathY(1), 0.001f);

        Danmaku old = items.get(1);
        assertEquals("标准定位弹幕", old.text);
        assertEquals(0.5f, old.x, 0.001f);
        assertEquals(0.5f, old.y, 0.001f);
        assertEquals(3000L, old.durationMs);
        assertNull(old.specialMotion);
    }

    @Test
    public void preservesQuotedFontSizeAndAllowsNumericEffectText() throws Exception {
        String xml = "<i>"
                + "<d p=\"1,7,25,16777215,0,0,0,0\">[336,219,1,3,\"25\",0,\"定位\"]</d>"
                + "<d p=\"2,7,25,16777215,0,0,0,0\">[0.2,0.4,\"0-1\",2,\"123\",0,0,\"0.8\",0.4,1000,0]</d>"
                + "</i>";
        List<Danmaku> items = BiliParser.INSTANCE.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        assertEquals(2, items.size());
        assertEquals("定位", items.get(0).text);
        assertNull(items.get(0).specialMotion);
        assertEquals("123", items.get(1).text);
        assertNotNull(items.get(1).specialMotion);
    }

    @Test
    public void malformedMotionOnlyDropsItsOwnDanmaku() throws Exception {
        String malformed = "[0.1,0.2,\"0-1\",2.0,\"坏轨迹\",0,0,0.9,0.8,1200,0,\"false\",\"\",\"0\",\"M0.1,0.2LNaN,0.5\"]";
        String valid = "[0.2,0.3,\"1-1\",2.0,\"正常\"]";
        StringBuilder excessivePath = new StringBuilder("M0,0");
        for (int i = 0; i < 64; i++) {
            excessivePath.append("L0.2,0.3");
        }
        String tooManyPoints = "[0.2,0.3,\"1-1\",2.0,\"超长轨迹\",0,0,0.9,0.8,1200,0,\"false\",\"\",\"0\",\""
                + excessivePath + "\"]";
        String xml = "<i>"
                + "<d p=\"1,7,25,16777215,0,0,0,0\">" + malformed + "</d>"
                + "<d p=\"1.5,7,25,16777215,0,0,0,0\">" + tooManyPoints + "</d>"
                + "<d p=\"2,7,25,16777215,0,0,0,0\">" + valid + "</d>"
                + "</i>";

        List<Danmaku> items = BiliParser.INSTANCE.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

        assertEquals(1, items.size());
        assertEquals("正常", items.get(0).text);
        assertNotNull(items.get(0).specialMotion);
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void renderedMotionFollowsPlaybackClockAndRewindsAfterSeek() throws Exception {
        DanmakuView view = new DanmakuView(RuntimeEnvironment.getApplication());
        view.layout(0, 0, 1280, 520);
        view.start(0);
        try {
            SpecialDanmakuMotion motion = new SpecialDanmakuMotion(
                    0.2f, 1f, 25f, 30f, 0.85f, 0.65f, 1000L, 500L, 100L, true, true,
                    new float[]{0.15f, 0.40f, 0.60f, 0.50f, 0.85f, 0.65f});
            Danmaku item = new Danmaku(
                    "Route Motion", 0L, 0.15f, 0.40f, 0xffff8844, 30f, 1500L,
                    Danmaku.POOL_SPECIAL, "", 0L, motion);
            view.addItems(List.of(item));
            drainMeasurements(view);

            Bitmap start = frame(view, 0);
            assertTrue("missing route start", peakAlpha(start, 0, 420) > 0);
            Bitmap middle = frame(view, 500);
            Bitmap end = frame(view, 1000);
            assertTrue("missing route end", peakAlpha(end, 870, 1280) > 0);
            assertFalse(start.sameAs(middle));
            assertFalse("unchanged after alpha/path progress", middle.sameAs(end));

            view.pause();
            view.seekTo(500L);
            ShadowSystemClock.advanceBy(Duration.ofMillis(400));
            assertTrue("paused seek must restore the same frame", middle.sameAs(draw(view)));
            view.setPlaybackSpeed(2f);
            view.resume();
            ShadowSystemClock.advanceBy(Duration.ofMillis(250));
            assertTrue("250 ms at double speed advances 500 ms", end.sameAs(draw(view)));
            view.seekTo(0L);
            assertTrue(start.sameAs(draw(view)));
        } finally {
            view.release();
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void parsedMotionHonorsOffsetDelayOpacityAndExpiry() throws Exception {
        String xml = "<i><d p=\"1,7,25,16777215,0,0,0,0\">"
                + "[0.2,0.5,\"0-1\",2,\"Motion\",0,0,0.8,0.5,1000,500]</d></i>";
        List<Danmaku> items = BiliParser.INSTANCE.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        DanmakuView view = new DanmakuView(RuntimeEnvironment.getApplication());
        try {
            view.setConfig(new DanmakuConfig.Builder().setStyleMode(DanmakuConfig.STYLE_NONE)
                    .setTransparency(0f).setTimeOffsetMs(200L).build());
            view.layout(0, 0, 1280, 520);
            view.start(0);
            view.pause();
            view.addItems(items);
            drainMeasurements(view);
            Bitmap blank = frame(view, 1199);
            assertEquals(0, peakAlpha(blank, 0, 1280));
            assertTrue(blank.sameAs(frame(view, 1200)));
            int early = peakAlpha(frame(view, 1450), 100, 400);
            int delayed = peakAlpha(frame(view, 1700), 100, 400);
            int half = peakAlpha(frame(view, 2200), 500, 780);
            int late = peakAlpha(frame(view, 2700), 880, 1180);
            assertTrue(early > 0 && early < delayed && delayed < half && half < late);
            assertTrue("expired motion must disappear", blank.sameAs(frame(view, 3200)));
        } finally {
            view.release();
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void lateMotionFadesWithProjectionAndShadowWithoutRevivingPositionedRows() throws Exception {
        for (int style : new int[]{DanmakuConfig.STYLE_PROJECTION, DanmakuConfig.STYLE_SHADOW}) {
            DanmakuView view = new DanmakuView(RuntimeEnvironment.getApplication());
            try {
                view.setConfig(new DanmakuConfig.Builder().setStyleMode(style).setTransparency(0f).build());
                view.layout(0, 0, 1280, 520);
                view.start(0);
                view.pause();
                view.seekTo(500L);
                Bitmap blank = draw(view);
                SpecialDanmakuMotion fade = new SpecialDanmakuMotion(
                        1f, 0f, 0f, 0f, 0.2f, 0.5f, 1000L, 1500L, 0L, true, false, null);
                Danmaku effect = new Danmaku("Fade", 0L, 0.2f, 0.5f, 0xffffffff, 30f, 1500L,
                        Danmaku.POOL_SPECIAL, "", 0L, fade);
                Danmaku legacy = new Danmaku("Legacy", 0L, 0.8f, 0.5f, 0xffffffff, 30f, 1500L,
                        Danmaku.POOL_SPECIAL, "", 0L);
                view.addItems(List.of(legacy, effect));
                drainMeasurements(view);
                Bitmap middle = draw(view);
                assertTrue("late effect missing", peakAlpha(middle, 0, 500) > 0);
                assertEquals("legacy row was replayed", 0, peakAlpha(middle, 700, 1280));
                assertTrue("residual effect for style " + style, blank.sameAs(frame(view, 1000)));
            } finally {
                view.release();
            }
        }
    }

    private static Bitmap frame(DanmakuView view, int timeMs) {
        view.syncPosition(timeMs);
        return draw(view);
    }

    private static Bitmap draw(DanmakuView view) {
        Bitmap bitmap = Bitmap.createBitmap(1280, 520, Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        return bitmap;
    }

    private static int peakAlpha(Bitmap bitmap, int left, int right) {
        int width = right - left;
        int[] pixels = new int[width * bitmap.getHeight()];
        bitmap.getPixels(pixels, 0, width, left, 0, width, bitmap.getHeight());
        int peak = 0;
        for (int pixel : pixels) peak = Math.max(peak, pixel >>> 24);
        return peak;
    }

    private static void drainMeasurements(DanmakuView view) throws InterruptedException {
        Handler handler = ReflectionHelpers.getField(view, "backgroundHandler");
        assertNotNull(handler);
        CountDownLatch barrier = new CountDownLatch(1);
        handler.post(barrier::countDown);
        assertTrue(barrier.await(5, TimeUnit.SECONDS));
        ShadowLooper.idleMainLooper();
    }
}
