package com.fongmi.android.tv.ui.activity;

import static org.junit.Assert.assertEquals;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.media3.common.Player;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.service.PlaybackService;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.utils.Task;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = PlaybackLifecycleOwnershipTest.TestApp.class)
public class TmdbInlineErrorRecoveryTest {
    private TestDetail detail;
    private PlayerManager manager;
    private TextView error;
    private String timeout;

    @Before
    public void showTimeout() {
        PlayerSetting.putPlayer(PlayerSetting.EXO);
        var controller = Robolectric.buildActivity(TestDetail.class);
        detail = controller.get();
        detail.setTheme(com.google.android.material.R.style.Theme_MaterialComponents_DayNight_NoActionBar);
        detail.getIntent().putExtra("fusion", true);
        controller.create();
        manager = new PlayerManager(null);
        PlaybackService service = new PlaybackService();
        ReflectionHelpers.setField(service, "player", manager);
        ReflectionHelpers.setField(detail, "mService", service);
        ReflectionHelpers.setField(detail, "inlineStarted", true);
        ReflectionHelpers.setField(detail, "inlinePlayHealthRecorded", true);
        error = detail.findViewById(R.id.playerError);
        timeout = detail.getString(R.string.error_play_timeout);
        detail.onError(timeout);
        assertErrorShown(timeout);
    }

    @After
    public void tearDown() {
        if (manager != null) manager.release();
    }

    @Test
    public void retryPreparationClearsTimeoutAndNewFailureStillShows() {
        detail.onPrepare();
        assertErrorCleared();
        detail.onError("HTTP 503");
        assertErrorShown("HTTP 503");
    }

    @Test
    public void readyAfterKernelSwitchClearsTimeout() {
        detail.onStateChanged(Player.STATE_READY);
        assertErrorCleared();
    }

    @Test
    public void playingWithoutAnotherStateChangeClearsTimeout() {
        detail.onPlayingChanged(true);
        assertErrorCleared();
    }

    @Test
    public void idlePauseAndForeignPlaybackPreserveFailure() {
        detail.onStateChanged(Player.STATE_IDLE);
        detail.onPlayingChanged(false);
        detail.owner = false;
        detail.onPrepare();
        detail.onPlayingChanged(true);
        assertErrorShown(timeout);
    }

    @Test
    public void refreshClearsTimeoutBeforeUrlIsResolved() {
        holdRequest();
        ReflectionHelpers.callInstanceMethod(TmdbDetailActivity.class, detail, "refreshInlinePlayback");
        assertErrorCleared();
    }

    @Test
    public void switchingKernelClearsTimeoutBeforeUrlIsResolved() {
        holdRequest();
        ReflectionHelpers.callInstanceMethod(TmdbDetailActivity.class, detail, "refreshAndSwitchInlinePlayer",
                ReflectionHelpers.ClassParameter.from(int.class, PlayerSetting.MPV));
        assertErrorCleared();
    }

    private void holdRequest() {
        ReflectionHelpers.setField(detail, "selectedFlag", new Flag("local"));
        ReflectionHelpers.setField(detail, "selectedEpisode", Episode.create("1", "test.mkv"));
        // 不发起网络请求，直接断言取址结果返回前的界面。
        Task.Scope tasks = ReflectionHelpers.getField(detail, "detailTasks");
        tasks.close();
    }

    private void assertErrorShown(String text) {
        assertEquals(View.VISIBLE, error.getVisibility());
        assertEquals(text, error.getText().toString());
    }

    private void assertErrorCleared() {
        assertEquals(View.GONE, error.getVisibility());
        assertEquals("", error.getText().toString());
    }

    public static class TestDetail extends TmdbDetailActivity {
        boolean owner = true;

        @Override protected void initView(Bundle state) {
            ReflectionHelpers.callInstanceMethod(TmdbDetailActivity.class, this, "initModeController");
        }

        @Override protected void initEvent() { }
        @Override protected boolean isOwner() { return owner; }
    }
}
