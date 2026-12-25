package com.fongmi.android.tv.ui.dialog;

import android.text.method.PasswordTransformationMethod;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.TmdbConfig;
import com.fongmi.android.tv.setting.Setting;
import com.github.catvod.Init;
import com.github.catvod.utils.Prefers;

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

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = 28, application = RatingApiKeyDialogTest.TestApp.class)
public class RatingApiKeyDialogTest {
    public static class TestApp extends App {
        @Override public void onCreate() { Init.set(this); }
    }

    private ActivityController<FragmentActivity> controller;
    private AlertDialog dialog;
    private int saves;

    @Before public void setUp() {
        controller = Robolectric.buildActivity(FragmentActivity.class).setup();
        Prefers.getPrefers().edit().clear().commit();
        Setting.putTmdbConfig("{\"apiKey\":\"tmdb\",\"omdbKey\":\"old-omdb\",\"mdblistKey\":\"old-mdb\","
                + "\"apiRouteMode\":\"direct\",\"imageRouteMode\":\"direct\",\"disabledSites\":[\"blocked\"]}");
    }

    @After public void tearDown() {
        if (dialog != null) dialog.dismiss();
        controller.pause().stop().destroy();
    }

    private EditText open(RatingApiKeyDialog provider) {
        dialog = provider.show(controller.get(), () -> saves++);
        EditText input = dialog.findViewById(R.id.ratingKeyInput);
        assertTrue(input.getTransformationMethod() instanceof PasswordTransformationMethod);
        assertFalse(input.isSaveEnabled());
        return input;
    }

    private void click(int button) {
        dialog.getButton(button).performClick();
        ShadowLooper.idleMainLooper();
    }

    @Test public void savesAndReopensWithoutRequiringTmdb() {
        Setting.putTmdbConfig("");
        open(RatingApiKeyDialog.MDBLIST).setText("  first  ");
        click(AlertDialog.BUTTON_POSITIVE);
        assertEquals("first", open(RatingApiKeyDialog.MDBLIST).getText().toString());
        click(AlertDialog.BUTTON_NEGATIVE);
        assertFalse(TmdbConfig.objectFrom(Setting.getTmdbConfig()).isReady());
        assertEquals(1, saves);
    }

    @Test public void readsLegacyKeysAndChangesOnlyTheChosenProvider() {
        String before = Setting.getTmdbConfig();
        EditText input = open(RatingApiKeyDialog.OMDB);
        assertEquals("old-omdb", input.getText().toString());
        input.setText("discard");
        click(AlertDialog.BUTTON_NEGATIVE);
        assertEquals(before, Setting.getTmdbConfig());
        open(RatingApiKeyDialog.OMDB).setText("  new-omdb  ");
        click(AlertDialog.BUTTON_POSITIVE);
        input = open(RatingApiKeyDialog.MDBLIST);
        assertEquals("old-mdb", input.getText().toString());
        input.setText("");
        click(AlertDialog.BUTTON_POSITIVE);
        TmdbConfig config = TmdbConfig.objectFrom(Setting.getTmdbConfig());
        assertEquals("tmdb", config.getApiKey());
        assertTrue(config.getDisabledSites().contains("blocked"));
        assertEquals("new-omdb", config.getOmdbApiKey());
        assertEquals("", config.getMdblistApiKey());
        assertEquals(2, saves);
    }

    @Test public void savingTmdbDoesNotEraseRatingKeys() {
        TmdbSourceDialog.create(controller.get()).show();
        dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        ((EditText) dialog.findViewById(R.id.apiKeyInput)).setText("new-tmdb");
        click(AlertDialog.BUTTON_POSITIVE);
        TmdbConfig config = TmdbConfig.objectFrom(Setting.getTmdbConfig());
        assertEquals("new-tmdb", config.getApiKey());
        assertEquals("old-omdb", config.getOmdbApiKey());
        assertEquals("old-mdb", config.getMdblistApiKey());
    }
}
