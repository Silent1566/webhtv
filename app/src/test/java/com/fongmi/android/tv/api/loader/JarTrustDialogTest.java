package com.fongmi.android.tv.api.loader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.os.Looper;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.github.catvod.Init;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = 28, application = JarTrustDialogTest.TestApp.class)
public class JarTrustDialogTest {

    public static class TestApp extends App {
        @Override public void onCreate() {
            Init.set(this);
        }
    }

    private ActivityController<FragmentActivity> controller;
    private FragmentActivity activity;
    private AlertDialog dialog;
    private Activity previous;
    private boolean destroyed;

    @Before public void setUp() {
        controller = Robolectric.buildActivity(FragmentActivity.class).setup();
        activity = controller.get();
        previous = App.activity();
        App.get().onActivityResumed(activity);
    }

    @After public void tearDown() {
        if (dialog != null) dialog.dismiss();
        if (previous != null) App.get().onActivityResumed(previous);
        else App.get().onActivityPaused(activity);
        if (destroyed) return;
        controller.pause().stop().destroy();
    }

    @Test
    public void buildShowsExpectedAndActualDigestsAndButtons() {
        dialog = JarTrustDialog.build(activity, "expected-digest", "actual-digest", ignored -> {});
        dialog.show();
        TextView message = dialog.findViewById(android.R.id.message);
        assertNotNull(message);
        assertTrue(message.getText().toString().contains("expected-digest"));
        assertTrue(message.getText().toString().contains("actual-digest"));
        assertEquals(activity.getString(R.string.jar_md5_mismatch_load),
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
        assertEquals(activity.getString(R.string.dialog_cancel),
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).getText().toString());
    }

    @Test
    public void positiveApproveRunsOnlyForLoadAnyway() {
        AtomicBoolean choice = new AtomicBoolean();
        dialog = JarTrustDialog.build(activity, "expected", "actual", choice::set);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(choice.get());
    }

    @Test
    public void negativeButtonDeniesLoad() {
        AtomicBoolean choice = new AtomicBoolean(true);
        dialog = JarTrustDialog.build(activity, "expected", "actual", choice::set);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(choice.get());
    }

    @Test
    public void confirmWaitsForUserAndDeniesWhenCancelled() throws Exception {
        CountDownLatch result = new CountDownLatch(1);
        AtomicBoolean value = new AtomicBoolean(true);
        Thread waiter = new Thread(() -> {
            value.set(JarTrustDialog.confirm("expected", "actual"));
            result.countDown();
        });
        waiter.start();
        AlertDialog shown = null;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            ShadowLooper.idleMainLooper();
            if (ShadowDialog.getLatestDialog() instanceof AlertDialog alert && alert.isShowing()) {
                shown = alert;
                break;
            }
            Thread.sleep(10);
        }
        assertNotNull("Dialog should be visible while background loader waits", shown);
        shown.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue("Waiting loader must resume after user cancels", result.await(3, TimeUnit.SECONDS));
        waiter.join(3000);
        assertFalse("Cancelled confirmation must reject", value.get());
        assertFalse(shown.isShowing());
    }

    @Test
    public void confirmReturnsFalseWhenNoForegroundActivity() throws Exception {
        App.get().onActivityPaused(activity);
        controller.pause().stop().destroy();
        destroyed = true;
        long start = System.nanoTime();
        boolean accepted = JarTrustDialog.confirm("expected", "actual", 150L);
        assertFalse(accepted);
        assertTrue("Missing foreground UI should fail closed without waiting for timeout",
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 1000);
    }
}
