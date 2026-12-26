package com.fongmi.android.tv.ui.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;
import static org.junit.Assume.assumeTrue;

import android.app.Activity;
import android.app.Application;
import android.graphics.Rect;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.DisplayCutoutCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.fongmi.android.tv.theme.ThemeController;
import com.fongmi.android.tv.theme.ThemeTokens;
import com.fongmi.android.tv.utils.Util;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 28)
public class FollowingSystemBarsTest {

    @Test
    public void mobileFollowingKeepsNavigationVisibleWhenFocusReturns() {
        assumeFalse("Phone-only system navigation contract", Util.isLeanback());
        assertMobileFocus(Robolectric.buildActivity(FollowingActivity.class).get());
    }

    @Test
    public void mobileCalendarKeepsNavigationVisibleWhenFocusReturns() {
        assumeFalse("Phone-only system navigation contract", Util.isLeanback());
        assertMobileFocus(Robolectric.buildActivity(FollowingCalendarActivity.class).get());
    }

    @Test
    public void leanbackFollowingStillUsesImmersiveMode() {
        assumeTrue("TV-only immersive contract", Util.isLeanback());
        assertTvFocus(Robolectric.buildActivity(FollowingActivity.class).get());
    }

    @Test
    public void leanbackCalendarStillUsesImmersiveMode() {
        assumeTrue("TV-only immersive contract", Util.isLeanback());
        assertTvFocus(Robolectric.buildActivity(FollowingCalendarActivity.class).get());
    }

    @Test
    public void mobileLightSurfaceUsesDarkSystemBarIcons() {
        assumeFalse("Phone-only icon contrast contract", Util.isLeanback());
        AppCompatActivity activity = Robolectric.buildActivity(FollowingActivity.class).get();
        ThemeController.apply(activity, ThemeTokens.light());
        activity.onWindowFocusChanged(true);
        int flags = activity.getWindow().getDecorView().getSystemUiVisibility();
        assertTrue((flags & View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) != 0);
        assertTrue((flags & View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) != 0);
        assertEquals(0x00000000, activity.getWindow().getStatusBarColor());
        assertEquals(0x00000000, activity.getWindow().getNavigationBarColor());
        ThemeController.apply(activity, ThemeTokens.dark());
        activity.onWindowFocusChanged(true);
        assertEquals(0, activity.getWindow().getDecorView().getSystemUiVisibility()
                & (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
    }

    @Test
    public void mobileInsetsPreserveSpacingWithoutDoubleFitting() {
        assumeFalse("Phone-only safe-area contract", Util.isLeanback());
        FrameLayout root = new FrameLayout(RuntimeEnvironment.getApplication());
        root.setFitsSystemWindows(true);
        root.setPadding(11, 13, 17, 19);
        FollowingSystemBars.applyInsets(root);
        assertFalse("The explicit listener must replace XML fitsSystemWindows", root.getFitsSystemWindows());
        WindowInsetsCompat insets = new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 24, 0, 48))
                .build();
        ViewCompat.dispatchApplyWindowInsets(root, insets);
        assertEquals(11, root.getPaddingLeft());
        assertEquals(37, root.getPaddingTop());
        assertEquals(17, root.getPaddingRight());
        assertEquals(67, root.getPaddingBottom());
        ViewCompat.dispatchApplyWindowInsets(root, insets);
        assertEquals(37, root.getPaddingTop());
        assertEquals(67, root.getPaddingBottom());
    }

    @Test
    public void mobileLandscapeInsetsMoveNavigationToTheSide() {
        assumeFalse("Phone-only rotated safe-area contract", Util.isLeanback());
        FrameLayout root = new FrameLayout(RuntimeEnvironment.getApplication());
        root.setPadding(11, 13, 17, 19);
        FollowingSystemBars.applyInsets(root);
        ViewCompat.dispatchApplyWindowInsets(root, new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 24, 48, 0))
                .build());
        assertEquals(11, root.getPaddingLeft());
        assertEquals(37, root.getPaddingTop());
        assertEquals(65, root.getPaddingRight());
        assertEquals(19, root.getPaddingBottom());
    }

    @Test
    public void leanbackInsetsLeaveOriginalLayoutUntouched() {
        assumeTrue("TV-only zero-inset contract", Util.isLeanback());
        FrameLayout root = new FrameLayout(RuntimeEnvironment.getApplication());
        root.setPadding(11, 13, 17, 19);
        FollowingSystemBars.applyInsets(root);
        ViewCompat.dispatchApplyWindowInsets(root, new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 24, 48, 0))
                .build());
        assertEquals(11, root.getPaddingLeft());
        assertEquals(13, root.getPaddingTop());
        assertEquals(17, root.getPaddingRight());
        assertEquals(19, root.getPaddingBottom());
    }

    @Test
    @Config(sdk = 33)
    public void mobileCutoutInsetsUseTheUnionNotTheSumOfSafeAreas() {
        assumeFalse("Phone-only cutout contract", Util.isLeanback());
        FrameLayout root = new FrameLayout(RuntimeEnvironment.getApplication());
        root.setPadding(11, 13, 17, 19);
        FollowingSystemBars.applyInsets(root);
        DisplayCutoutCompat cutout = new DisplayCutoutCompat(new Rect(30, 40, 0, 0),
                Collections.singletonList(new Rect(0, 0, 30, 40)));
        ViewCompat.dispatchApplyWindowInsets(root, new WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, 24, 0, 24))
                .setDisplayCutout(cutout).build());
        assertEquals(41, root.getPaddingLeft());
        assertEquals(53, root.getPaddingTop());
        assertEquals(17, root.getPaddingRight());
        assertEquals(43, root.getPaddingBottom());
        ViewCompat.dispatchApplyWindowInsets(root, new WindowInsetsCompat.Builder().build());
        assertEquals(11, root.getPaddingLeft());
        assertEquals(13, root.getPaddingTop());
        assertEquals(17, root.getPaddingRight());
        assertEquals(19, root.getPaddingBottom());
    }

    @Test
    @Config(sdk = 24)
    public void mobileOldAndroidKeepsItsUnsupportedDarkNavigationIconsReadable() {
        assumeFalse("Phone-only API 24 compatibility contract", Util.isLeanback());
        AppCompatActivity activity = Robolectric.buildActivity(FollowingActivity.class).get();
        ThemeController.apply(activity, ThemeTokens.light());
        activity.onWindowFocusChanged(true);
        assertEquals(0xFF000000, activity.getWindow().getNavigationBarColor());
        assertFalse((activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_FULLSCREEN) != 0);
    }

    @Test
    public void mobileCalendarIconsFollowItsBackdropInsteadOfTheGlobalPalette() {
        assumeFalse("Phone-only calendar contrast contract", Util.isLeanback());
        AppCompatActivity activity = Robolectric.buildActivity(FollowingCalendarActivity.class).get();
        ThemeController.apply(activity, ThemeTokens.dark());
        activity.onWindowFocusChanged(true);
        int flags = activity.getWindow().getDecorView().getSystemUiVisibility();
        assertTrue((flags & View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) != 0);
        assertTrue((flags & View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) != 0);
        RuntimeEnvironment.setQualifiers("+night");
        activity = Robolectric.buildActivity(FollowingCalendarActivity.class).get();
        activity.onWindowFocusChanged(true);
        assertEquals(0, activity.getWindow().getDecorView().getSystemUiVisibility()
                & (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
    }

    @Test
    @Config(sdk = 33)
    public void mobileModernAndroidShowsBarsWithoutAnAutomaticContrastScrim() {
        assumeFalse("Phone-only modern system-bar contract", Util.isLeanback());
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        FollowingSystemBars.show(activity.getWindow(), 0xFFFFFFFF, 0xFF000000);
        assertFalse(activity.getWindow().isStatusBarContrastEnforced());
        assertFalse(activity.getWindow().isNavigationBarContrastEnforced());
        assertTrue(WindowCompat.getInsetsController(activity.getWindow(), activity.getWindow().getDecorView())
                .isAppearanceLightStatusBars());
        assertFalse(WindowCompat.getInsetsController(activity.getWindow(), activity.getWindow().getDecorView())
                .isAppearanceLightNavigationBars());
    }

    @Test
    public void mobilePagesEnableEdgeToEdgeBeforeFirstContentLayout() throws Exception {
        assumeFalse("Phone-only initial layout contract", Util.isLeanback());
        for (String path : new String[] {
                "app/src/main/java/com/fongmi/android/tv/ui/activity/FollowingActivity.java",
                "app/src/main/java/com/fongmi/android/tv/ui/activity/FollowingCalendarActivity.java"
        }) {
            Path direct = Path.of(path);
            String source = Files.readString(Files.exists(direct) ? direct : Path.of("..").resolve(path), StandardCharsets.UTF_8);
            int onCreate = source.indexOf("protected void onCreate(");
            int showIdx = source.indexOf("FollowingSystemBars.show(", onCreate);
            int setContentIdx = source.indexOf("setContentView(binding.getRoot());", onCreate);
            assertTrue(path + " must configure edge-to-edge system bars in onCreate", showIdx > onCreate);
            assertTrue(path + " must configure edge-to-edge before setContentView to avoid API 28 DecorView clipping", showIdx < setContentIdx);
        }
    }

    private static void assertMobileFocus(AppCompatActivity activity) {
        // A returning dialog/player may leave the window in fullscreen mode.
        Util.hideSystemUI(activity);
        activity.onWindowFocusChanged(true);
        assertFalse("A phone browsing page must clear FLAG_FULLSCREEN",
                (activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_FULLSCREEN) != 0);
        int flags = activity.getWindow().getDecorView().getSystemUiVisibility();
        assertEquals("System Back must not need an extra swipe", 0,
                flags & (View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION));
        activity.onWindowFocusChanged(false);
        activity.onWindowFocusChanged(true);
        assertEquals(0, activity.getWindow().getDecorView().getSystemUiVisibility()
                & (View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION));
    }

    private static void assertTvFocus(AppCompatActivity activity) {
        activity.onWindowFocusChanged(true);
        assertTrue((activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_FULLSCREEN) != 0);
        int flags = activity.getWindow().getDecorView().getSystemUiVisibility();
        assertTrue((flags & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) != 0);
        assertTrue((flags & View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY) != 0);
    }
}
