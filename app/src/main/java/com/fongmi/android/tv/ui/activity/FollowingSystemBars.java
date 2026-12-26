package com.fongmi.android.tv.ui.activity;

import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.fongmi.android.tv.utils.Util;
import com.google.android.material.color.MaterialColors;

/** System navigation and safe areas for the two following browsing pages. */
final class FollowingSystemBars {

    private FollowingSystemBars() {
    }

    static void applyInsets(View root) {
        if (Util.isLeanback()) return;
        // Replace XML fitting, rather than applying the same system insets twice.
        root.setFitsSystemWindows(false);
        int left = root.getPaddingLeft();
        int top = root.getPaddingTop();
        int right = root.getPaddingRight();
        int bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(left + safe.left, top + safe.top, right + safe.right, bottom + safe.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    static void show(Window window, int statusBarSurface, int navigationBarSurface) {
        if (window == null) return;
        WindowCompat.setDecorFitsSystemWindows(window, false);
        window.setStatusBarColor(Color.TRANSPARENT);
        // API 24/25 cannot draw dark navigation icons, so retain a readable dark bar.
        window.setNavigationBarColor(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O ? Color.TRANSPARENT : Color.BLACK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_DEFAULT);
        controller.setAppearanceLightStatusBars(MaterialColors.isColorLight(statusBarSurface));
        controller.setAppearanceLightNavigationBars(MaterialColors.isColorLight(navigationBarSurface));
        // Explicitly clear any fullscreen state left by a dialog or playback window.
        Util.showSystemUI(window);
    }
}
