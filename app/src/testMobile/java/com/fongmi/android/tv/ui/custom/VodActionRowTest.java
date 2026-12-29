package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.app.Application;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.TextView;

import com.fongmi.android.tv.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.shadows.ShadowLooper.idleMainLooper;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = 28, application = Application.class, qualifiers = "land-mdpi")
public class VodActionRowTest {
    private ActivityController<Activity> controller;
    private HorizontalScrollView bar;
    private TextView button;
    private int clicks;

    @Before
    public void setUp() {
        controller = Robolectric.buildActivity(Activity.class);
        Activity activity = controller.get();
        activity.setTheme(R.style.Theme_App);
        controller.setup();
        bar = (HorizontalScrollView) activity.getLayoutInflater().inflate(R.layout.view_control_vod_action, null);
        activity.setContentView(bar);
        bar.setFocusableInTouchMode(true);
        bar.requestFocus();
        ViewGroup row = bar.findViewById(R.id.container);
        button = new TextView(activity);
        button.setFocusableInTouchMode(true);
        button.setOnClickListener(v -> clicks++);
        row.addView(button, 0, new ViewGroup.LayoutParams(120, 60));
        idleMainLooper();
        assertTrue(button.getWidth() > 0);
        assertFalse(button.isFocused());
    }

    @After
    public void tearDown() {
        controller.pause().stop().destroy();
    }

    @Test
    public void firstTapInvokesInjectedActionOnceAndKeepsKeyFocusAvailable() {
        touch(MotionEvent.ACTION_DOWN);
        touch(MotionEvent.ACTION_UP);
        idleMainLooper();
        assertEquals(1, clicks);
        assertTrue(button.isFocusable());
    }

    @Test
    public void firstTapStillWorksWhenPluginReappliesFocusAfterInsertion() {
        button.setFocusableInTouchMode(true);
        touch(MotionEvent.ACTION_DOWN);
        touch(MotionEvent.ACTION_UP);
        idleMainLooper();
        assertEquals(1, clicks);
        assertTrue(button.isFocusable());
    }

    @Test
    public void keepsTouchFocusForEditorsAndIdentifiedControls() {
        ViewGroup row = bar.findViewById(R.id.container);
        EditText editor = new EditText(bar.getContext());
        editor.setOnClickListener(v -> clicks++);
        editor.setFocusableInTouchMode(true);
        row.addView(editor);
        TextView action = new TextView(bar.getContext());
        action.setId(android.R.id.button1);
        action.setOnClickListener(v -> clicks++);
        action.setFocusableInTouchMode(true);
        row.addView(action);
        touch(MotionEvent.ACTION_DOWN);
        touch(MotionEvent.ACTION_UP);
        idleMainLooper();
        assertEquals(1, clicks);
        assertTrue(editor.isFocusableInTouchMode());
        assertTrue(action.isFocusableInTouchMode());
    }

    @Test
    public void cancelledTouchDoesNotInvokeAction() {
        touch(MotionEvent.ACTION_DOWN);
        touch(MotionEvent.ACTION_CANCEL);
        idleMainLooper();
        assertEquals(0, clicks);
    }

    private void touch(int action) {
        long now = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(now, now, action, bar.getPaddingLeft() + 60, 30, 0);
        try {
            bar.dispatchTouchEvent(event);
        } finally {
            event.recycle();
        }
    }
}
