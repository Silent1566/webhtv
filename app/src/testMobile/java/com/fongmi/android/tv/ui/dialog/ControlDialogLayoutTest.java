package com.fongmi.android.tv.ui.dialog;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import static android.view.View.MeasureSpec.EXACTLY;
import static android.view.View.MeasureSpec.makeMeasureSpec;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = ControlDialogLayoutTest.TestApp.class, qualifiers = "w400dp-h850dp-port-mdpi")
public class ControlDialogLayoutTest {

    public static class TestApp extends App {
        @Override
        public void onCreate() {
        }
    }

    @Test
    public void shortDramaShowsSpeedPresetsBeforePlaybackOptions() {
        try (var host = Robolectric.buildActivity(FragmentActivity.class)) {
            FragmentActivity activity = host.get();
            activity.setTheme(R.style.Theme_App);
            host.create();
            View shortDrama = ControlDialog.create().shortDrama(true).getBinding(activity.getLayoutInflater(), null).getRoot();
            View normal = ControlDialog.create().getBinding(activity.getLayoutInflater(), null).getRoot();
            View shortSpeed = shortDrama.findViewById(R.id.speedPresets);
            View normalSpeed = normal.findViewById(R.id.speedPresets);
            ViewGroup shortColumn = (ViewGroup) shortSpeed.getParent();
            ViewGroup normalColumn = (ViewGroup) normalSpeed.getParent();
            assertEquals(1, shortColumn.indexOfChild(shortSpeed));
            assertTrue(normalColumn.indexOfChild(normalSpeed) > 1);
        }
    }

    public static class LayoutOnlyDialog extends ControlDialog {
        @Override
        protected void initView() {
            // Exercise the real window lifecycle without starting a playback session.
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void settingsAreExpandedBeforeTheWindowFirstDraws() {
        try (var host = Robolectric.buildActivity(FragmentActivity.class)) {
            FragmentActivity activity = host.get();
            activity.setTheme(R.style.Theme_App);
            host.setup();
            ControlDialog settings = new LayoutOnlyDialog().shortDrama(true);
            settings.showNow(activity.getSupportFragmentManager(), "settings");
            try {
                BottomSheetDialog dialog = (BottomSheetDialog) settings.requireDialog();
                FrameLayout sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                // OnShow posts a message. The first layout must be correct even before it runs.
                assertExpandedAtBottom(sheet, 400, 850);

                // Single-line labels are centered by the attached window during pre-draw.
                ShadowLooper.idleMainLooper();
                assertTrue(sheet.isAttachedToWindow());
                View parent = (View) sheet.getParent();
                assertEquals(parent.getHeight(), sheet.getBottom());
                TextView preset = sheet.findViewById(R.id.speed_10);
                assertEquals("1.0", preset.getText().toString());
                assertTrue(preset.getLayout().getLineLeft(0) >= preset.getScrollX());
                assertTrue(preset.getLayout().getLineRight(0) <= preset.getScrollX() + preset.getWidth());
                capture("short-drama-settings-portrait", parent);
            } finally {
                settings.dismissNow();
            }
        }
    }

    @Test
    public void expandedSettingsStayVisibleWhenWindowRotatesBeforeDisplayMetricsUpdate() {
        try (var host = Robolectric.buildActivity(FragmentActivity.class)) {
            FragmentActivity activity = host.get();
            activity.setTheme(R.style.Theme_App);
            host.create();
            ControlDialog settings = ControlDialog.create();
            activity.getSupportFragmentManager().beginTransaction().add(settings, "settings").commitNow();
            BottomSheetDialog dialog = new BottomSheetDialog(activity);
            dialog.setContentView(settings.getBinding(activity.getLayoutInflater(), null).getRoot());
            settings.setBehavior(dialog);
            FrameLayout sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);

            assertExpandedAtBottom(sheet, 400, 850);
            assertExpandedAtBottom(sheet, 850, 400);
            assertExpandedAtBottom(sheet, 400, 850);
        }
    }

    private static void assertExpandedAtBottom(FrameLayout sheet, int width, int height) {
        View parent = (View) sheet.getParent();
        parent.measure(makeMeasureSpec(width, EXACTLY), makeMeasureSpec(height, EXACTLY));
        parent.layout(0, 0, width, height);
        assertEquals(BottomSheetBehavior.STATE_EXPANDED, BottomSheetBehavior.from(sheet).getState());
        assertTrue("Settings must be visible inside the window", sheet.getHeight() > 0 && sheet.getTop() >= 0 && sheet.getTop() < height);
        assertEquals(height, sheet.getBottom());
    }

    static void capture(String name, View root) {
        String directory = System.getenv("WEBHTV_DRAMA_PANELS_CAPTURE_DIR");
        if (directory == null) return;
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        try (FileOutputStream out = new FileOutputStream(new File(directory, name + ".png"))) {
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.rgb(22, 22, 26));
            root.draw(canvas);
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            bitmap.recycle();
        }
    }
}
