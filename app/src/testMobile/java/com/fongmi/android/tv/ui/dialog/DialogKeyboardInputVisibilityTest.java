package com.fongmi.android.tv.ui.dialog;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogLinkBinding;
import com.fongmi.android.tv.theme.ThemeColorPickerDialog;
import com.fongmi.android.tv.theme.ThemeTokens;
import com.fongmi.android.tv.theme.WebHtvAlertDialogBuilder;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import static android.view.View.MeasureSpec.AT_MOST;
import static android.view.View.MeasureSpec.makeMeasureSpec;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Regression coverage for issue #687: on tall phones (2376x1080, density=3.0, fontScale=1.28)
 * with a half-screen IME leaving ~350dp vertical space, Material3's values-h480dp-v13
 * 80dp top+bottom background inset plus non-scrolling dialog bodies crushed LinkDialog's
 * TextInputLayout to ~41dp and clipped ThemeColorPickerDialog's hex EditText out of view.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = DialogKeyboardInputVisibilityTest.TestApp.class, qualifiers = "w360dp-h792dp-port-xxhdpi")
public class DialogKeyboardInputVisibilityTest {

    public static class TestApp extends App {
        @Override
        public void onCreate() {
        }
    }

    @Test
    public void alertDialogVerticalBackgroundInsetIsCompactOnTallScreen() {
        try (var controller = Robolectric.buildActivity(AppCompatActivity.class)) {
            AppCompatActivity activity = createHost(controller);
            AlertDialog dialog = new WebHtvAlertDialogBuilder(activity, R.style.ThemeOverlay_WebHTV_Dialog)
                    .setTitle(R.string.play)
                    .setPositiveButton(R.string.dialog_positive, null)
                    .setNegativeButton(R.string.dialog_negative, null)
                    .create();
            dialog.show();
            ShadowLooper.idleMainLooper();

            View decor = dialog.getWindow().getDecorView();
            int expected16dp = dp(activity, 16);
            assertEquals("Top background inset must be 16dp, not Material3 h480dp 80dp", expected16dp, decor.getPaddingTop());
            assertEquals("Bottom background inset must be 16dp, not Material3 h480dp 80dp", expected16dp, decor.getPaddingBottom());
            dialog.dismiss();
        }
    }

    @Test
    public void linkDialogInputKeepsFullUnclippedHeightUnderHalfScreenKeyboard() {
        try (var controller = Robolectric.buildActivity(AppCompatActivity.class)) {
            AppCompatActivity activity = createHost(controller);
            DialogLinkBinding binding = DialogLinkBinding.inflate(activity.getLayoutInflater());
            assertTrue("dialog_link root must scroll under tight IME bounds", binding.getRoot() instanceof NestedScrollView);

            AlertDialog dialog = new WebHtvAlertDialogBuilder(activity, R.style.ThemeOverlay_WebHTV_Dialog)
                    .setTitle(R.string.play)
                    .setView(binding.getRoot())
                    .setPositiveButton(R.string.dialog_positive, null)
                    .setNegativeButton(R.string.dialog_negative, null)
                    .create();
            dialog.show();
            ShadowLooper.idleMainLooper();

            // Measure the dialog window inside 360dp x 350dp (half-screen keyboard remaining area).
            int availW = dp(activity, 360);
            int availH = dp(activity, 350);
            View decor = dialog.getWindow().getDecorView();
            decor.measure(makeMeasureSpec(availW, AT_MOST), makeMeasureSpec(availH, AT_MOST));
            decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());

            int textHeight = binding.text.getHeight();
            int contentHeight = textHeight - binding.text.getCompoundPaddingTop() - binding.text.getCompoundPaddingBottom();
            int lineHeight = binding.text.getLineHeight();
            assertTrue("LinkDialog input must keep full height (>= 48dp), was " + textHeight, textHeight >= dp(activity, 48));
            assertTrue("LinkDialog input text slot (" + contentHeight + ") must fit a full line (" + lineHeight + ")", contentHeight >= lineHeight);

            // Even under an extreme 240dp viewport (e.g. landscape + IME), NestedScrollView prevents crushing.
            decor.measure(makeMeasureSpec(availW, AT_MOST), makeMeasureSpec(dp(activity, 240), AT_MOST));
            decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
            assertTrue("LinkDialog input must not be crushed in extreme 240dp viewport", binding.text.getHeight() >= dp(activity, 48));
            dialog.dismiss();
        }
    }

    @Test
    public void themeColorPickerDialogScrollsAndRevealsHexInputUnderHalfScreenKeyboard() {
        try (var controller = Robolectric.buildActivity(AppCompatActivity.class)) {
            AppCompatActivity activity = createHost(controller);
            AlertDialog dialog = ThemeColorPickerDialog.create(activity, "表面色", "#1F1F23", ThemeTokens.dark(), hex -> {});
            dialog.show();
            ShadowLooper.idleMainLooper();

            View decor = dialog.getWindow().getDecorView();
            int expected16dp = dp(activity, 16);
            assertEquals("DecorView must not retain stale 80dp top padding", expected16dp, decor.getPaddingTop());
            assertEquals("DecorView must not retain stale 80dp bottom padding", expected16dp, decor.getPaddingBottom());
            int adjustMode = dialog.getWindow().getAttributes().softInputMode & WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST;
            assertEquals(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE, adjustMode);

            ScrollView scroll = findFirst(decor, ScrollView.class);
            EditText hexInput = findFirst(decor, EditText.class);
            Button applyButton = findButton(decor, activity.getString(R.string.theme_editor_hex_apply));
            assertNotNull("ThemeColorPickerDialog must wrap its body in a ScrollView", scroll);
            assertNotNull(hexInput);
            assertNotNull(applyButton);

            int availW = dp(activity, 360);
            int availH = dp(activity, 350);
            decor.measure(makeMeasureSpec(availW, AT_MOST), makeMeasureSpec(availH, AT_MOST));
            decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());

            assertTrue("ScrollView must stay visible above half-screen IME", scroll.getHeight() >= dp(activity, 120));
            assertTrue("Hex EditText must keep unclipped height (>= 44dp)", hexInput.getHeight() >= dp(activity, 44));

            // Focusing hexInput must scroll it into the ScrollView's visible viewport.
            hexInput.requestFocus();
            ShadowLooper.idleMainLooper();

            Rect visible = new Rect();
            boolean shown = hexInput.getLocalVisibleRect(visible);
            assertTrue("Hex EditText must be scrolled into view when focused", shown);
            assertTrue("Hex EditText must be completely visible vertically (visible=" + visible.height() + ", full=" + hexInput.getHeight() + ")",
                    visible.height() >= hexInput.getHeight());

            // Invalid hex makes error visible without crashing or dismissing.
            hexInput.setText("not-a-color");
            applyButton.performClick();
            ShadowLooper.idleMainLooper();
            assertTrue(dialog.isShowing());
            TextView errorView = findText(decor, activity.getString(R.string.theme_editor_hex_invalid));
            assertNotNull(errorView);
            assertEquals(View.VISIBLE, errorView.getVisibility());
            dialog.dismiss();
        }
    }

    private static AppCompatActivity createHost(org.robolectric.android.controller.ActivityController<AppCompatActivity> controller) {
        AppCompatActivity activity = controller.get();
        activity.getResources().getConfiguration().fontScale = 1.28f;
        activity.getResources().getDisplayMetrics().scaledDensity = activity.getResources().getDisplayMetrics().density * 1.28f;
        activity.setTheme(R.style.Theme_App);
        controller.setup();
        return activity;
    }

    private static int dp(AppCompatActivity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static <T extends View> T findFirst(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = findFirst(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Button findButton(View view, String label) {
        if (view instanceof Button button && label.contentEquals(button.getText())) return button;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                Button found = findButton(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findText(View view, String label) {
        if (view instanceof TextView text && label.contentEquals(text.getText())) return text;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }
}