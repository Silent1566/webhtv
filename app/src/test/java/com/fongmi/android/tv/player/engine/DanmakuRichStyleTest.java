package com.fongmi.android.tv.player.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;

import androidx.media3.ui.danmaku.Danmaku;
import androidx.media3.ui.danmaku.DanmakuConfig;
import androidx.media3.ui.danmaku.DanmakuController;
import androidx.media3.ui.danmaku.DanmakuView;
import androidx.media3.ui.danmaku.RichDanmakuStyle;
import androidx.media3.ui.danmaku.parser.BiliParser;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
@LooperMode(LooperMode.Mode.PAUSED)
public final class DanmakuRichStyleTest {

    private static Danmaku comment(String text, int color, long timeMs) {
        return new Danmaku(text, timeMs, Danmaku.TYPE_SCROLL, color, 0f, Danmaku.POOL_NORMAL, "", timeMs);
    }

    @Test
    public void defaultsToOffAndUsesLocalMotionWith35PercentRatio() {
        DanmakuConfig config = DanmakuConfig.DEFAULT;
        assertFalse(config.richStyleEnabled);
        assertEquals(DanmakuConfig.RICH_STRENGTH_LOCAL_MOTION, config.richStyleStrength);
        assertEquals(35, config.richStyleRatio);
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void prismAnimatesWhiteTextWithoutChangingSourceOrTrack() throws Exception {
        DanmakuView view = view();
        try {
            DanmakuConfig.Builder config = new DanmakuConfig.Builder().setTextSizeSp(30).setDurationMs(5000)
                    .setScrollAreaRatio(1f).setRichStyleRatio(0).setRichStyleEnabled(true);
            view.setConfig(config.setRichStyleStrength(2).build());
            Danmaku item = comment("哈哈哈哈哈", 0xffffffff, 0);
            view.sendNow(item);
            float plain = width(item);
            Bitmap before = frame(view, 1200);
            capture("prism-before", before);
            view.setConfig(config.setRichStyleStrength(3).build());
            Bitmap after = frame(view, 1200);
            capture("prism-after", after);
            assertFalse("fourth tier must animate ordinary white comments without frames", before.sameAs(after));
            assertEquals(plain, width(item), 0.01f);
            RichDanmakuStyle style = ReflectionHelpers.getField(item, "richStyle");
            assertNotNull(style);
            assertFalse(style.hasFrame());
            assertNull(style.getCount());
            assertEquals("哈哈哈哈哈", item.text);
            assertEquals(item.text, style.getText());
            long start = Math.round(5000f * plain / (1280f + plain));
            Bitmap moving = richFrame(view, item, start + 400, 0);
            assertFalse(moving.sameAs(richFrame(view, item, start + 650, 0)));
            assertTrue(moving.sameAs(richFrame(view, item, start + 400, 0)));
            Bitmap still = richFrame(view, item, start + 400, 2);
            ReflectionHelpers.setField(view, "recoverRichFrames", 45);
            assertTrue(still.sameAs(richFrame(view, item, start + 400, 0)));
            view.setConfig(config.setRichStyleStrength(2).build());
            assertNull(ReflectionHelpers.getField(item, "richStyle"));
            assertTrue(before.sameAs(frame(view, 1200)));
        } finally {
            view.release();
        }
    }

    private static String effectOf(RichDanmakuStyle style) {
        Object value = ReflectionHelpers.getField(style, "effect");
        return value == null ? null : value.toString();
    }

    private static DanmakuConfig.Builder mixConfig() {
        return new DanmakuConfig.Builder().setTextSizeSp(36).setDurationMs(6000)
                .setRichStyleEnabled(true).setRichStyleRatio(0).setScrollAreaRatio(1f)
                .setRichStyleStrength(DanmakuConfig.RICH_STRENGTH_PRISM).setPrismRandom(true);
    }

    @Test
    public void mixMasksAreBoundedAndSurviveCopy() {
        int all = DanmakuConfig.PRISM_ALL_EFFECTS;
        assertEquals(0xfff, all);
        assertFalse(DanmakuConfig.DEFAULT.prismRandom);
        assertEquals(all, DanmakuConfig.DEFAULT.prismEffectMask);
        for (int mask : new int[] {0, 1 << 24, -1}) {
            assertEquals(all, mixConfig().setPrismEffectMask(mask).build().prismEffectMask);
        }
        DanmakuConfig copy = mixConfig().setPrismEffectMask(0x40000402).build().buildUpon().build();
        assertTrue(copy.prismRandom);
        assertEquals(0x402, copy.prismEffectMask);
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void mixSingleChoiceOverridesKeywordsAndMarkersOnActiveItems() {
        String[] expected = {"AURORA", "STARS", "ARC", "EMBERS", "WAVE", "METEOR",
                "CRYSTAL", "IMPACT", "FAN", "BEAT", "BUBBLES", "ORBIT"};
        DanmakuView view = view();
        try {
            DanmakuConfig.Builder config = mixConfig();
            view.setConfig(config.setPrismEffectMask(1).build());
            Danmaku heart = comment("前方高能\u200A♡23", -1, 0);
            Danmaku hot = comment("哈哈哈\u200A🔥8", -1, 0);
            view.sendNow(heart);
            view.sendNow(hot);
            float width = width(heart);
            for (int bit = 0; bit < expected.length; bit++) {
                view.setConfig(config.setPrismEffectMask(1 << bit).build());
                RichDanmakuStyle liked = ReflectionHelpers.getField(heart, "richStyle");
                RichDanmakuStyle flame = ReflectionHelpers.getField(hot, "richStyle");
                assertEquals(expected[bit], effectOf(liked));
                assertEquals(expected[bit], effectOf(flame));
                assertEquals("23", liked.getCount());
                assertEquals("8", flame.getCount());
                assertEquals(RichDanmakuStyle.STYLE_HOT, flame.getStyleType());
                assertFalse(liked.hasFrame());
                assertEquals(width, width(heart), 0.01f);
            }
            view.setConfig(config.setPrismRandom(false).build());
            assertEquals("STARS", effectOf(ReflectionHelpers.getField(heart, "richStyle")));
            assertEquals("EMBERS", effectOf(ReflectionHelpers.getField(hot, "richStyle")));
            view.setConfig(config.setPrismRandom(true).setRichStyleStrength(2).build());
            assertNull(effectOf(ReflectionHelpers.getField(hot, "richStyle")));
        } finally {
            view.release();
        }
    }

    @Test
    public void mixRepeatsUseOnlyTheSelectedSubsetAndRespectShaping() {
        DanmakuConfig config = mixConfig().setPrismEffectMask((1 << 8) | (1 << 11)).build();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 32; i++) {
            Danmaku d = new Danmaku("哈哈哈", 850, Danmaku.TYPE_SCROLL, -1, 0f, Danmaku.POOL_NORMAL, "", i);
            RichDanmakuStyle style = mixedStyle(d, config);
            String selected = effectOf(style);
            assertTrue("FAN".equals(selected) || "ORBIT".equals(selected));
            assertEquals(selected, effectOf(mixedStyle(d, config)));
            seen.add(selected);
        }
        assertEquals(2, seen.size());
        assertNull(mixedStyle(new Danmaku("固定", 0, Danmaku.TYPE_TOP, -1), config));
        assertNull(mixedStyle(comment("123456789012345678901234567890123", -1, 0), config));
        DanmakuView view = view();
        try {
            view.setConfig(config.buildUpon().setPrismEffectMask(1 << 8).build());
            Danmaku d = comment("哈哈👩‍🚀e\u0301", -1, 0);
            view.sendNow(d);
            RichDanmakuStyle shaped = ReflectionHelpers.getField(d, "richStyle");
            assertEquals("FAN", effectOf(shaped));
            assertEquals(d.text, shaped.getText());
            assertNull(ReflectionHelpers.getField(shaped, "advances"));
        } finally {
            view.release();
        }
    }

    private static RichDanmakuStyle mixedStyle(Danmaku d, DanmakuConfig config) {
        return ReflectionHelpers.callStaticMethod(RichDanmakuStyle.class, "parse",
                ReflectionHelpers.ClassParameter.from(Danmaku.class, d),
                ReflectionHelpers.ClassParameter.from(int.class, config.richStyleRatio),
                ReflectionHelpers.ClassParameter.from(boolean.class, true),
                ReflectionHelpers.ClassParameter.from(int.class, config.prismEffectMask));
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void mixPreviewReactsToMaskChangesWithoutLeakingDisabledEffects() throws Exception {
        androidx.media3.ui.danmaku.RichDanmakuPreview preview = new androidx.media3.ui.danmaku.RichDanmakuPreview(
                RuntimeEnvironment.getApplication(), null);
        preview.layout(0, 0, 640, 160);
        DanmakuConfig.Builder config = mixConfig();
        preview.setSamples(config.setPrismEffectMask(1 << 10).build(), "前方高能", "哈哈哈哈哈");
        RichDanmakuStyle[] rows = ReflectionHelpers.getField(preview, "rows");
        for (RichDanmakuStyle row : rows) assertEquals("BUBBLES", effectOf(row));
        preview.setSamples(config.setPrismEffectMask((1 << 8) | (1 << 9)).build(), "前方高能", "哈哈哈哈哈");
        rows = ReflectionHelpers.getField(preview, "rows");
        assertEquals("FAN", effectOf(rows[0]));
        assertEquals("BEAT", effectOf(rows[1]));
        capture("mix-preview", drawPreview(preview));
        preview.setSamples(config.setPrismRandom(false).build(), "前方高能", "哈哈哈哈哈");
        rows = ReflectionHelpers.getField(preview, "rows");
        assertEquals("ARC", effectOf(rows[0]));
        assertEquals("WAVE", effectOf(rows[1]));
    }

    private static Bitmap drawPreview(android.view.View preview) {
        Bitmap bitmap = Bitmap.createBitmap(640, 160, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(0xff193247);
        preview.draw(canvas);
        return bitmap;
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void mixNewEffectsHaveDistinctMotionWithoutLeavingTheTrack() throws Exception {
        String[] samples = {"折扇开合", "节拍来了", "泡泡上浮", "星环绕字"};
        String[] effects = {"FAN", "BEAT", "BUBBLES", "ORBIT"};
        for (int i = 0; i < samples.length; i++) {
            DanmakuView view = view();
            try {
                view.setConfig(new DanmakuConfig.Builder().setTextSizeSp(50).setDurationMs(6000)
                        .setRichStyleEnabled(true).setRichStyleRatio(0).setScrollAreaRatio(1f)
                        .setRichStyleStrength(DanmakuConfig.RICH_STRENGTH_PRISM).build());
                Danmaku d = comment(samples[i], -1, 0);
                view.sendNow(d);
                RichDanmakuStyle style = ReflectionHelpers.getField(d, "richStyle");
                Object effect = ReflectionHelpers.getField(style, "effect");
                assertEquals(samples[i], effects[i], effect.toString());
                long start = Math.round(6000f * width(d) / (1280f + width(d)));
                Bitmap a = richFrame(view, d, start + 245, 0);
                Bitmap b = richFrame(view, d, start + 625, 0);
                assertFalse(effects[i], a.sameAs(b));
                assertTrue(effects[i], a.sameAs(richFrame(view, d, start + 245, 0)));
                capture("mix-" + effects[i] + "-a", a);
                capture("mix-" + effects[i] + "-b", b);
            } finally {
                view.release();
            }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void prismEffectsStayDeterministicAndKeepShapedTextIntact() throws Exception {
        String[] messages = {"前方高能", "成都前来围观\u200A♡9", "好燃\u200A🔥12", "太帅了",
                "哈哈哈哈", "彩色弹幕", "水晶", "哈哈👩‍🚀e\u0301", "普通白字"};
        int[] colors = {0xff55eef9, 0xffff498a, 0xffff7700, -1, -1, 0xffff9955, 0xffff77bb, -1, -1};
        String[] expected = {"ARC", "STARS", "EMBERS", "IMPACT", "WAVE", "AURORA", "CRYSTAL", "WAVE", "METEOR"};
        for (int i = 0; i < messages.length; i++) {
            DanmakuView view = view();
            try {
                int ratio = i < 3 || i == 6 ? 100 : 0;
                DanmakuConfig config = new DanmakuConfig.Builder().setTextSizeSp(50).setDurationMs(6000)
                        .setRichStyleEnabled(true).setRichStyleRatio(ratio).setScrollAreaRatio(1f)
                        .setRichStyleStrength(DanmakuConfig.RICH_STRENGTH_PRISM).build();
                view.setConfig(config);
                Danmaku item = comment(messages[i], colors[i], 0);
                view.sendNow(item);
                RichDanmakuStyle style = ReflectionHelpers.getField(item, "richStyle");
                assertNotNull(messages[i], style);
                Object effect = ReflectionHelpers.getField(style, "effect");
                assertEquals(messages[i], expected[i], effect.toString());
                assertEquals(i == 1 ? "9" : i == 2 ? "12" : null, style.getCount());
                if (i == 7) assertNull(ReflectionHelpers.getField(style, "advances"));
                if (i == 4) assertNotNull(ReflectionHelpers.getField(style, "advances"));
                long t = Math.round(config.durationMs * width(item) / (1280f + width(item)));
                Bitmap first = richFrame(view, item, t + 310, 0);
                Bitmap second = richFrame(view, item, t + 620, 0);
                assertFalse(messages[i], first.sameAs(second));
                assertTrue(messages[i], first.sameAs(richFrame(view, item, t + 310, 0)));
                capture("prism-" + i + "-a", first);
                capture("prism-" + i + "-b", second);
            } finally {
                view.release();
            }
        }
    }

    @Test
    public void configClampsStrengthAndRatioToSupportedRange() {
        DanmakuConfig config = new DanmakuConfig.Builder()
                .setRichStyleEnabled(true)
                .setRichStyleStrength(99)
                .setRichStyleRatio(120)
                .build();
        assertTrue(config.richStyleEnabled);
        assertEquals(DanmakuConfig.RICH_STRENGTH_PRISM, config.richStyleStrength);
        assertEquals(100, config.richStyleRatio);
        DanmakuConfig copy = config.buildUpon().setRichStyleStrength(0).build();
        assertTrue(copy.richStyleEnabled);
        assertEquals(100, copy.richStyleRatio);
        assertEquals(0, copy.richStyleStrength);

        DanmakuConfig zero = new DanmakuConfig.Builder().setRichStyleStrength(-1).setRichStyleRatio(-9).build();
        assertEquals(DanmakuConfig.RICH_STRENGTH_STATIC, zero.richStyleStrength);
        assertEquals(0, zero.richStyleRatio);
    }

    @Test
    public void highHeatMarkerKeepsItsExactExistingCountAtZeroFrameRatio() {
        String raw = "猪肉西施\u200A🔥3.9k";
        Danmaku item = comment(raw, 0xFFFFFFFF, 9100);
        RichDanmakuStyle style = RichDanmakuStyle.parse(item, 0);

        assertNotNull(style);
        assertEquals(RichDanmakuStyle.STYLE_HOT, style.getStyleType());
        assertEquals("猪肉西施", style.getText());
        assertEquals("3.9k", style.getCount());
        assertEquals(raw, item.text);
    }

    @Test
    public void heartSuffixAcceptsOptionalVariationSelectorAndReadsOnlyFinalCount() {
        RichDanmakuStyle style = RichDanmakuStyle.parse(comment("这段配乐太绝了\u200A\uFE0F♡190", 0xFFFF55AA, 5500), 100);

        assertNotNull(style);
        assertEquals(RichDanmakuStyle.STYLE_HEART_PILL, style.getStyleType());
        assertEquals("这段配乐太绝了", style.getText());
        assertEquals("190", style.getCount());
    }

    @Test
    public void onlyConvertsCompleteSourceMarkersAndOrdinaryScroll() throws Exception {
        String xml = "<i><d p='1.5,1,25,16777215,0,0,0,0'>原文♡5\u200A♡1.2w</d></i>";
        Danmaku original = BiliParser.INSTANCE.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).get(0);
        RichDanmakuStyle style = RichDanmakuStyle.parse(original, 0);
        assertEquals("原文♡5", style.getText());
        assertEquals("1.2w", style.getCount());
        assertFalse(style.hasFrame());
        assertEquals("原文♡5\u200A♡1.2w", original.text);
        for (String text : List.of("正文🔥9", "日期 2026", "爱 ♡19", "内容\u200A🔥0.1.2k",
                "正文\u200A♡5x", "正文\u200A♡123456789123456789", "\u200A🔥1k", "正文\u200A🔥2\n")) {
            assertNull(text, RichDanmakuStyle.parse(comment(text, -1, 0), 0));
        }
        String hot = "人间烟火\u200A🔥12k";
        for (int type : new int[]{Danmaku.TYPE_REVERSE, Danmaku.TYPE_TOP, Danmaku.TYPE_BOTTOM, Danmaku.TYPE_POSITIONED}) {
            assertNull(RichDanmakuStyle.parse(new Danmaku(hot, 1, type, 0xFFFF5599), 100));
        }
        for (int pool : new int[]{Danmaku.POOL_SPECIAL, Danmaku.POOL_SUBTITLE}) {
            assertNull(RichDanmakuStyle.parse(new Danmaku(hot, 1, 1, -1, 0, pool, "", 0), 100));
        }
    }

    @Test
    public void sourceGradientAndHeartCanShareAPolygon() {
        Danmaku item = comment("山河入梦\u200A♡19", -1, 7);
        item.sourceGradientColors = new int[]{-1, 0xFF00CCDD};
        RichDanmakuStyle style = RichDanmakuStyle.parse(item, 100);
        assertEquals(RichDanmakuStyle.STYLE_HEX_FRAME, style.getStyleType());
        assertEquals("19", style.getCount());
        assertEquals("山河入梦", style.getText());
    }

    private static void drain(Object owner, String worker) throws Exception {
        Handler handler = ReflectionHelpers.getField(owner, worker);
        CountDownLatch measured = new CountDownLatch(1);
        handler.post(measured::countDown);
        assertTrue(measured.await(5, TimeUnit.SECONDS));
        ShadowLooper.idleMainLooper();
    }

    private static List<Integer> frames(List<Danmaku> comments, int ratio) throws Exception {
        DanmakuController controller = new DanmakuController();
        try {
            controller.setItems(comments);
            drain(controller, "loaderHandler");
            List<Integer> result = new ArrayList<>();
            for (Danmaku d : controller.getItems()) {
                RichDanmakuStyle style = RichDanmakuStyle.parse(d, ratio);
                if (style != null && style.hasFrame()) {
                    if (d.color == -1) assertNull(style.getCount());
                    result.add((int) d.timeMs);
                }
            }
            return result;
        } finally {
            controller.release();
        }
    }

    @Test
    public void stableQuotasPrioritizeLikesAndCapUnmarkedWhiteEvenAtFullRatio() throws Exception {
        List<Danmaku> mixed = new ArrayList<>();
        List<Danmaku> plain = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            mixed.add(comment("彩色" + i + (i == 12 ? "\u200A♡190" : ""), 0xFF00CACA, i));
            plain.add(comment("白色" + i, -1, i));
        }
        List<Integer> at35 = frames(mixed, 35);
        assertEquals(7, at35.size());
        assertTrue(at35.contains(12));
        assertEquals(0, frames(mixed, 0).size());
        assertEquals(13, frames(mixed, 65).size());
        assertTrue(frames(mixed, 65).containsAll(at35));
        assertEquals(2, frames(plain, 100).size());
        assertEquals(frames(plain, 35), frames(plain, 100));
        java.util.Collections.reverse(mixed);
        assertEquals(at35, frames(mixed, 35));
    }

    private static float width(Danmaku d) {
        return ReflectionHelpers.getField(d, "measuredWidth");
    }

    private static DanmakuView view() {
        return view(1280);
    }

    private static DanmakuView view(int width) {
        DanmakuView view = new DanmakuView(RuntimeEnvironment.getApplication());
        view.layout(0, 0, width, 520);
        view.start(0);
        view.pause();
        view.syncPosition(0);
        return view;
    }

    private static Bitmap frame(DanmakuView view, int timeMs) {
        return frame(view, timeMs, 1280);
    }

    private static Bitmap frame(DanmakuView view, int timeMs, int width) {
        Bitmap bitmap = Bitmap.createBitmap(width, 520, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(0xff193247);
        view.syncPosition(timeMs);
        view.draw(canvas);
        return bitmap;
    }

    private static Bitmap richFrame(DanmakuView view, Danmaku item, long elapsed, int occupiedMotionSlots) {
        Bitmap bitmap = Bitmap.createBitmap(1280, 520, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(0xff193247);
        // Occupied slots suppress only the sweep, not the enhanced border geometry.
        ReflectionHelpers.setField(view, "activeRichMotionsThisFrame", occupiedMotionSlots);
        ReflectionHelpers.callInstanceMethod(view, "drawRichDanmaku",
                ReflectionHelpers.ClassParameter.from(Canvas.class, canvas),
                ReflectionHelpers.ClassParameter.from(Danmaku.class, item),
                ReflectionHelpers.ClassParameter.from(RichDanmakuStyle.class, ReflectionHelpers.getField(item, "richStyle")),
                ReflectionHelpers.ClassParameter.from(float.class, 100f),
                ReflectionHelpers.ClassParameter.from(float.class, 50f),
                ReflectionHelpers.ClassParameter.from(long.class, elapsed));
        return bitmap;
    }

    private static void capture(String name, Bitmap bitmap) throws Exception {
        File file = new File("build/reports/danmaku-ui/rich-" + name + ".png");
        file.getParentFile().mkdirs();
        try (FileOutputStream stream = new FileOutputStream(file)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void sameTrackMeasuresAllDecorationsAndRestoresRawRendering() throws Exception {
        DanmakuView view = view();
        try {
            DanmakuConfig config = new DanmakuConfig.Builder().setDurationMs(5000).setTextSizeSp(30)
                    .setMaxScrollLines(8).setScrollAreaRatio(1f).setRichStyleRatio(100).build();
            view.setConfig(config);
            Danmaku rose = comment("First light\u200A\uFE0F♡528", 0xffff4499, 0);
            Danmaku blue = comment("Wait for the tide", 0xff00ddee, 0);
            Danmaku hot = comment("The music!\u200A🔥3.9k", -1, 0);
            Danmaku purple = comment("Welcome back", 0xffaa55ff, 0);
            for (Danmaku d : List.of(rose, blue, hot, purple)) view.sendNow(d);
            float raw = width(blue);
            Bitmap before = frame(view, 2300);
            capture("off", before);
            float box = 0;
            for (int strength = 0; strength <= 2; strength++) {
                view.setConfig(config.buildUpon().setRichStyleEnabled(true).setRichStyleStrength(strength).build());
                Bitmap rich = frame(view, 2300);
                capture("tier" + strength, rich);
                assertFalse(before.sameAs(rich));
                assertTrue(width(blue) > raw + 30);
                if (strength == 0) box = width(blue);
                assertEquals(box, width(blue), 0.01f);
                assertTrue(rich.sameAs(frame(view, 2300)));
            }
            view.setConfig(config);
            assertEquals(raw, width(blue), 0.01f);
            assertTrue(before.sameAs(frame(view, 2300)));
        } finally {
            view.release();
        }
    }

    @Test
    @Config(sdk = {24, 25})
    public void systemScaleDisablesMotionOnPreOWithoutDisablingFrames() {
        var resolver = RuntimeEnvironment.getApplication().getContentResolver();
        android.provider.Settings.Global.putFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f);
        DanmakuView view = view();
        try {
            view.setConfig(view.getConfig().buildUpon().setRichStyleEnabled(true).setRichStyleRatio(100).build());
            Danmaku d = comment("Keep the frame", 0xff55eef9, 0);
            view.sendNow(d);
            assertNotNull(ReflectionHelpers.getField(d, "richStyle"));
            assertEquals(Boolean.FALSE, ReflectionHelpers.getField(view, "richMotionAllowed"));
        } finally {
            view.release();
            android.provider.Settings.Global.putFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void motionIsBoundedAndPlaybackClockDriven() throws Exception {
        DanmakuView view = view();
        try {
            DanmakuConfig.Builder config = new DanmakuConfig.Builder().setDurationMs(5000).setTextSizeSp(30)
                    .setRichStyleRatio(100).setRichStyleEnabled(true).setScrollAreaRatio(1f);
            view.setConfig(config.build());
            Danmaku first = comment("精彩片段0", 0xff55eef9, 0);
            view.sendNow(first);
            for (int i = 1; i < 5; i++) view.sendNow(comment("精彩片段" + i, 0xff55eef9, 0));
            long visibleAt = Math.round(config.build().durationMs * width(first) / (1280f + width(first)));
            for (int strength = 0; strength <= 2; strength++) {
                view.setConfig(config.setRichStyleStrength(strength).build());
                int firstSweepTime = (int) (visibleAt + 200);
                Bitmap bitmap = frame(view, firstSweepTime);
                assertEquals(Integer.valueOf(strength), ReflectionHelpers.getField(view, "activeRichMotionsThisFrame"));
                capture("motion" + strength, bitmap);
                view.setPlaybackSpeed(1.5f);
                assertTrue(bitmap.sameAs(frame(view, firstSweepTime)));
                if (strength > DanmakuConfig.RICH_STRENGTH_STATIC) {
                    long sweepWindow = strength == DanmakuConfig.RICH_STRENGTH_ENHANCED ? 1000L : 1200L;
                    long sweepPeriod = strength == DanmakuConfig.RICH_STRENGTH_ENHANCED ? 2100L : 2300L;
                    int secondSweepTime = (int) (visibleAt + sweepPeriod + 150);
                    frame(view, secondSweepTime);
                    assertEquals("motion repeats while the full frame remains visible for strength " + strength,
                            Integer.valueOf(strength), ReflectionHelpers.getField(view, "activeRichMotionsThisFrame"));
                    Bitmap still = richFrame(view, first, secondSweepTime, strength);
                    Bitmap repeated = richFrame(view, first, secondSweepTime, 0);
                    assertFalse("repeated sweep is visible without a border difference for strength " + strength,
                            still.sameAs(repeated));
                    frame(view, (int) (visibleAt + sweepWindow + 100));
                    assertEquals("sweep leaves a visible quiet interval for strength " + strength,
                            Integer.valueOf(0), ReflectionHelpers.getField(view, "activeRichMotionsThisFrame"));
                }
            }
            view.seekTo(0);
            frame(view, (int) (visibleAt + 200));
            assertEquals(0, view.getLiveStats().active);
        } finally {
            view.release();
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void finalSweepDoesNotStartUnlessItCanFinishBeforeExit() {
        int[] strengths = {DanmakuConfig.RICH_STRENGTH_LOCAL_MOTION, DanmakuConfig.RICH_STRENGTH_ENHANCED};
        float[] widths = {360f, 160f};
        int[] finalCycleStarts = {4600, 6300};
        for (int i = 0; i < strengths.length; i++) {
            DanmakuView view = view(1920);
            try {
                DanmakuConfig.Builder config = new DanmakuConfig.Builder().setDurationMs(8000).setTextSizeSp(30)
                        .setRichStyleRatio(100).setRichStyleEnabled(true).setScrollAreaRatio(1f)
                        .setRichStyleStrength(strengths[i]);
                view.setConfig(config.build());
                Danmaku item = comment("Final sweep", 0xff55eef9, 0);
                view.sendNow(item);
                ReflectionHelpers.setField(item, "measuredWidth", widths[i]);

                float visibleAt = 8000f * widths[i] / (1920f + widths[i]);
                int partialSweepTime = Math.round(visibleAt + finalCycleStarts[i] + 100);
                frame(view, partialSweepTime, 1920);
                assertEquals("skip a sweep that cannot finish before the item leaves, strength " + strengths[i],
                        Integer.valueOf(0), ReflectionHelpers.getField(view, "activeRichMotionsThisFrame"));
            } finally {
                view.release();
            }
        }
    }

    @Test
    public void overlongTextAndTooShortViewportRevertToUnmodifiedSource() throws Exception {
        DanmakuView view = view();
        try {
            Danmaku d = comment("不裁剪".repeat(70) + "\u200A♡190", 0xff5599ee, 500);
            view.addItems(List.of(d));
            drain(view, "backgroundHandler");
            float raw = width(d);
            view.setConfig(view.getConfig().buildUpon().setRichStyleEnabled(true).setRichStyleRatio(100).build());
            drain(view, "backgroundHandler");
            assertNotNull(ReflectionHelpers.getField(d, "richStyle"));
            view.layout(0, 0, 200, 520);
            drain(view, "backgroundHandler");
            assertEquals(raw, width(d), 0.01f);
            assertNull(ReflectionHelpers.getField(d, "richStyle"));
            view.layout(0, 0, 1280, 20);
            drain(view, "backgroundHandler");
            assertNull(ReflectionHelpers.getField(d, "richStyle"));
        } finally {
            view.release();
        }
    }

    @Test
    public void shortSegmentsAccumulateQuota() {
        for (int color : new int[]{-1, 0xff0088ff}) {
            int cursor = 0;
            int boxes = 0;
            for (int i = 0; i < 20; i++) {
                Danmaku d = comment("稀疏片段" + i, color, i * 10000L);
                cursor = ReflectionHelpers.callStaticMethod(RichDanmakuStyle.class, "rank",
                        ReflectionHelpers.ClassParameter.from(Danmaku[].class, new Danmaku[]{d}),
                        ReflectionHelpers.ClassParameter.from(int.class, cursor));
                RichDanmakuStyle style = RichDanmakuStyle.parse(d, 35);
                if (style != null && style.hasFrame()) boxes++;
            }
            assertEquals(color == -1 ? 2 : 7, boxes);
        }
    }

    @Test
    public void sustainedFrameDelaysPauseOnlyEffectsUntilCadenceRecovers() {
        DanmakuView view = view();
        try {
            view.setConfig(view.getConfig().buildUpon().setRichStyleEnabled(true).setRichStyleRatio(100).setRichStyleStrength(2).build());
            Danmaku d = comment("稳态", 0xff0088ff, 0);
            view.sendNow(d);
            frame(view, 700);
            float box = width(d);
            for (long time : new long[]{100, 180, 260, 340}) {
                ReflectionHelpers.callInstanceMethod(view, "recordRichFrame", ReflectionHelpers.ClassParameter.from(long.class, time));
            }
            frame(view, 700);
            assertEquals(Integer.valueOf(0), ReflectionHelpers.getField(view, "activeRichMotionsThisFrame"));
            assertEquals(box, width(d), 0f);
            assertNotNull(ReflectionHelpers.getField(d, "richStyle"));
            for (int i = 1; i <= 46; i++) {
                ReflectionHelpers.callInstanceMethod(view, "recordRichFrame", ReflectionHelpers.ClassParameter.from(long.class, 340L + i * 16));
            }
            frame(view, 700);
            assertEquals(Integer.valueOf(1), ReflectionHelpers.getField(view, "activeRichMotionsThisFrame"));
        } finally {
            view.release();
        }
    }

    @Test
    public void intermittentMissedFramesReduceMotionButOneSpikeDoesNot() {
        DanmakuView view = view();
        try {
            view.setConfig(view.getConfig().buildUpon().setRichStyleEnabled(true).setRichStyleRatio(100).setRichStyleStrength(2).build());
            Danmaku d = comment("稳态", 0xff0088ff, 0);
            view.sendNow(d);
            for (long time : new long[]{100, 133, 150, 166, 183, 216, 233, 249, 266}) {
                ReflectionHelpers.callInstanceMethod(view, "recordRichFrame", ReflectionHelpers.ClassParameter.from(long.class, time));
            }
            assertEquals(Integer.valueOf(0), ReflectionHelpers.getField(view, "recoverRichFrames"));
            ReflectionHelpers.callInstanceMethod(view, "recordRichFrame", ReflectionHelpers.ClassParameter.from(long.class, 299L));
            ReflectionHelpers.callInstanceMethod(view, "recordRichFrame", ReflectionHelpers.ClassParameter.from(long.class, 332L));
            frame(view, 700);
            assertEquals(Integer.valueOf(0), ReflectionHelpers.getField(view, "activeRichMotionsThisFrame"));
            assertNotNull(ReflectionHelpers.getField(d, "richStyle"));
        } finally {
            view.release();
        }
    }

    @Test
    public void liveQuotaAccumulatesWithoutWaitingForAFullBatch() throws Exception {
        try (var activity = Robolectric.buildActivity(Activity.class).setup()) {
            DanmakuView view = new DanmakuView(activity.get());
            activity.get().setContentView(view);
            ShadowLooper.idleMainLooper();
            view.setConfig(view.getConfig().buildUpon().setRichStyleEnabled(true).setRichStyleRatio(100).build());
            try {
                List<Danmaku> batch = new ArrayList<>();
                for (int i = 0; i < 20; i++) {
                    Danmaku d = comment("同文直播", -1, 0);
                    batch.add(d);
                    view.offerLiveBatch(List.of(d));
                    if (i == 0) {
                        drain(view, "backgroundHandler");
                        assertEquals(1, view.getLiveStats().pending);
                    }
                }
                drain(view, "backgroundHandler");
                assertEquals(20, view.getLiveStats().pending);
                assertEquals(2, batch.stream().filter(d -> RichDanmakuStyle.parse(d, 100) != null).count());
                view.clearLiveItems();
                batch.clear();
                for (int i = 0; i < 20; i++) batch.add(comment("同色直播", 0xff7733ff, 0));
                view.offerLiveBatch(batch);
                drain(view, "backgroundHandler");
                assertEquals(7, batch.stream().filter(d -> RichDanmakuStyle.parse(d, 35) != null).count());
            } finally {
                view.release();
            }
        }
    }

    @Test
    public void whiteFireMarkersDoNotStealQuotaAndSparseSegmentStillFramesTopSignal() throws Exception {
        List<Danmaku> mixed = new ArrayList<>();
        for (int i = 0; i < 7; i++) mixed.add(comment("白热评" + i + "\u200A🔥3.9k", -1, i));
        for (int i = 7; i < 20; i++) mixed.add(comment("彩色" + i, 0xFF00CACA, i));
        assertEquals(7, frames(mixed, 35).size());
        List<Danmaku> sparse = List.of(comment("稀疏彩评", 0xFF00CACA, 1), comment("稀疏白评", -1, 2));
        assertEquals(1, frames(sparse, 35).size());
        assertEquals(0, frames(sparse, 0).size());
    }

    @Test
    public void activatingItemImmediatelyAfterConfigChangeRemeasuresSynchronously() throws Exception {
        DanmakuView view = view();
        try {
            Danmaku d = comment("即时激活\u200A♡88", 0xff5599ee, 500);
            view.addItems(List.of(d));
            drain(view, "backgroundHandler");
            float raw = width(d);
            view.setConfig(view.getConfig().buildUpon().setRichStyleEnabled(true).setRichStyleRatio(100).build());
            frame(view, 600);
            assertNotNull(ReflectionHelpers.getField(d, "richStyle"));
            assertTrue(width(d) > raw + 20);
            drain(view, "backgroundHandler");
            assertNotNull(ReflectionHelpers.getField(d, "richStyle"));
        } finally {
            view.release();
        }
    }

    @Test
    public void pendingAndActiveWidthsTrackConfigChanges() throws Exception {
        try (var activity = Robolectric.buildActivity(Activity.class).setup()) {
            DanmakuView view = new DanmakuView(activity.get());
            activity.get().setContentView(view);
            ShadowLooper.idleMainLooper();
            assertTrue(view.isAttachedToWindow());
            Danmaku pooled = comment("arrival", 0xff5599ee, 500);
            Danmaku live = comment("arrival", 0xff5599ee, 0);
            view.addItems(List.of(pooled));
            view.offerLiveBatch(List.of(live));
            drain(view, "backgroundHandler");
            float initial = width(pooled);
            view.setConfig(view.getConfig().buildUpon().setRichStyleEnabled(true).setRichStyleRatio(100).build());
            drain(view, "backgroundHandler");
            assertTrue(width(pooled) > initial);
            assertEquals(width(pooled), width(live), 0.01f);
            view.setConfig(view.getConfig().buildUpon().setRichStyleEnabled(false).build());
            drain(view, "backgroundHandler");
            assertEquals(initial, width(pooled), 0.01f);
            assertEquals(initial, width(live), 0.01f);
            Danmaku inFlight = comment("arrival", 0xff5599ee, 1);
            view.offerLiveBatch(List.of(inFlight));
            view.setConfig(view.getConfig().buildUpon().setRichStyleEnabled(true).setRichStyleRatio(100).build());
            drain(view, "backgroundHandler");
            drain(view, "backgroundHandler");
            assertEquals(width(pooled), width(inFlight), 0.01f);
            assertEquals(2, view.getLiveStats().pending);
            assertEquals(2L, view.getLiveStats().offered);
            view.offerLiveBatch(List.of(comment("expired source", -1, 2)));
            view.clearLiveItems();
            drain(view, "backgroundHandler");
            assertEquals(0, view.getLiveStats().pending);
            view.release();
        }
    }
}
