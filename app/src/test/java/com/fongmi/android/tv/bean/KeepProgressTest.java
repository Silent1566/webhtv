package com.fongmi.android.tv.bean;

import androidx.room.Room;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.db.AppDatabase;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.App;
import com.github.catvod.Init;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.junit.After;
import org.junit.Before;
import org.robolectric.util.ReflectionHelpers;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = 28, application = KeepProgressTest.TestApp.class)
public class KeepProgressTest {
    public static class TestApp extends App {
        @Override public void onCreate() { Init.set(this); }
    }

    private static final String SHORT = "site@@@vod";
    private int cid;
    private String key;
    private AppDatabase db;

    @Before public void setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase.class)
                .allowMainThreadQueries().build();
        ReflectionHelpers.setStaticField(AppDatabase.class, "instance", db);
        cid = VodConfig.getCid();
        key = SHORT + AppDatabase.SYMBOL + cid;
        Setting.putIncognito(false);
    }

    @After public void tearDown() {
        Setting.putIncognito(false);
        db.close();
        ReflectionHelpers.setStaticField(AppDatabase.class, "instance", null);
    }

    private Keep favorite(String target) {
        Keep keep = new Keep();
        keep.setCid(cid);
        keep.setKey(target);
        keep.setVodName("show");
        keep.setVodPic("poster");
        keep.setCreateTime(10);
        return keep;
    }

    private History watching() {
        History h = new History().cid(cid);
        h.setKey(key);
        h.setVodName("show");
        h.setVodRemarks("第05集");
        h.setEpisodeUrl("url5");
        h.setVodFlag("line");
        h.setPosition(45000);
        h.setDuration(90000);
        h.setCreateTime(100);
        return h;
    }

    private History lookup(String entry) {
        return History.findPlayback(key, Collections.singletonList("show"), Collections.emptyList(), null, -1, entry);
    }

    @Test public void clearedHistoryOnlyResumesInMemoryFromTheExactFavoriteEntry() {
        favorite(SHORT).save();
        History h = watching();
        h.save();
        assertEquals(45000, Keep.find(cid, key).getPosition());
        h.setPosition(20000);
        db.getHistoryDao().insertOrUpdate(h);
        assertEquals(20000, lookup(key).getPosition());
        History.delete(cid);
        assertNull(lookup(null));
        assertNull(lookup("other"));
        History resume = lookup(key);
        assertNotNull(resume);
        assertEquals(key, resume.getKey());
        assertEquals(cid, resume.getCid());
        assertEquals("第05集", resume.getVodRemarks());
        assertEquals("url5", resume.getEpisodeUrl());
        assertEquals("line", resume.getVodFlag());
        assertEquals(45000, resume.getPosition());
        assertNull(History.find(cid, key));
        assertNull(Keep.find(cid + 1, key));
        assertNull(Keep.find(cid, SHORT + "@@@" + (cid + 1)));
        Keep.find(cid, key).deleteForRekey();
        Keep.mirrorProgress(h);
        assertNull(lookup(key));
    }

    @Test public void seedUsesAcceptedHistoryAndProtectsProgressAgainstStaleMetadata() {
        History h = watching();
        h.setKey(SHORT);
        db.getHistoryDao().insertOrUpdate(h);
        favorite(key).saveWithProgress(null);
        Keep old = Keep.find(cid, SHORT);
        assertEquals(45000, old.getPosition());
        h.setCreateTime(110);
        h.setPosition(11000);
        Keep.mirrorProgress(h);
        Keep updated = Keep.find(cid, key);
        assertFalse(old.isSameContent(updated));
        assertEquals(10, updated.getCreateTime());
        old.setVodPic("changed poster");
        old.save();
        assertEquals(11000, Keep.find(cid, key).getPosition());
        h.setCreateTime(90);
        h.setPosition(30000);
        Keep.mirrorProgress(h);
        assertEquals(11000, Keep.find(cid, key).getPosition());
    }

    @Test public void displayCollapsesLegacyAliasesAndDeletingOneRemovesBoth() {
        favorite(key).save();
        favorite(SHORT).save();
        Keep.mirrorProgress(watching());
        assertEquals(1, Keep.getVodForDisplay().size());
        Keep.getVodForDisplay().get(0).delete();
        assertTrue(Keep.getVod().isEmpty());
    }

    @Test public void shortKeyHistoryWinsEvenWhenItsTitleHasChanged() {
        favorite(key).saveWithProgress(watching());
        History h = watching();
        h.setKey(SHORT);
        h.setVodName("original title");
        h.setPosition(65000);
        db.getHistoryDao().insertOrUpdate(h);
        assertEquals(65000, lookup(key).getPosition());
        assertEquals(key, lookup(key).getKey());
    }

    @Test public void unwatchedDetailDoesNotSeedEpisodeOneOrOverwriteAnExistingPosition() {
        History detail = watching();
        detail.resetPlaybackPosition();
        detail.setCreateTime(0);
        favorite(key).saveWithProgress(detail);
        assertFalse(Keep.find(cid, key).hasProgress());
        Keep.mirrorProgress(watching());
        detail.setEpisodeUrl("abc");
        detail.setVodRemarks("第01集");
        Keep.mirrorProgress(detail);
        assertEquals(45000, Keep.find(cid, key).getPosition());
    }

    @Test public void zeroIsOnlyAcceptedWhenTheEpisodeChangesAndBothAliasesFollow() {
        favorite(SHORT).save();
        favorite(key).save();
        History h = watching();
        Keep.mirrorProgress(h);
        h.setPosition(0);
        h.setCreateTime(120);
        Keep.mirrorProgress(h);
        assertEquals(45000, Keep.find(cid, SHORT).getPosition());
        h.setVodRemarks("第06集");
        h.setEpisodeUrl("url6");
        h.resetPlaybackPosition();
        Keep.mirrorProgress(h);
        for (String alias : new String[]{key, SHORT}) {
            Keep k = db.getKeepDao().find(cid, alias);
            assertEquals(0, k.getPosition());
            assertEquals(6, k.getEpisodeNumber());
        }
    }

    @Test public void previewMetadataAndPassiveSavesCannotRecreateDeletedHistory() {
        favorite(SHORT).saveWithProgress(watching());
        History preview = lookup(key);
        assertTrue(preview.isKeepPreview());
        preview.setVodFlag("other line");
        assertFalse(preview.copy().saveSnapshot(true));
        preview.copy().merge().save();
        assertNull(History.find(cid, key));
        assertEquals("line", Keep.find(cid, key).getVodFlag());
        preview.markPlaybackStarted();
        preview.setVodRemarks("第06集");
        preview.setEpisodeUrl("url6");
        preview.resetPlaybackPosition();
        assertTrue(preview.saveSnapshot(false));
        assertEquals(6, Keep.find(cid, key).getEpisodeNumber());
        assertEquals(0, Keep.find(cid, key).getPosition());
    }

    @Test public void originWritesFollowAcceptedRouteOnlyAndDiffTracksEveryProgressField() {
        favorite(key).save();
        History h = watching();
        db.getHistoryDao().insertOrUpdate(h);
        h.saveOriginProgress(30000, 90000);
        Keep a = Keep.find(cid, key);
        assertEquals(30000, a.getPosition());
        Keep b = Keep.find(cid, key);
        assertTrue(a.isSameContent(b));
        b.setVodFlag("changed");
        assertFalse(a.isSameContent(b));
        b.setVodFlag(a.getVodFlag());
        b.setProgressTime(a.getProgressTime() + 1);
        assertFalse(a.isSameContent(b));
        History.delete(cid);
        h.saveOriginProgress(50000, 90000);
        assertEquals(30000, Keep.find(cid, key).getPosition());
    }

    @Test public void noCrossSeasonOrCrossMediaResumptionAndNoIncognitoWrite() {
        History h = watching();
        h.setTmdbId(13);
        h.setMediaType("tv");
        h.setTmdbEpisodePosition(2, 5);
        favorite(key).saveWithProgress(h);
        assertNull(Keep.resumeProgress(cid, key, null, null, 1));
        assertNull(Keep.resumeProgress(cid, key, null, new TmdbItem(14, "tv", "", "", "", "", ""), 2));
        assertNull(Keep.resumeProgress(cid, key, null, new TmdbItem(13, "movie", "", "", "", "", ""), 2));
        assertEquals(5, Keep.resumeProgress(cid, key, null, null, 2).getTmdbEpisodeNumber());
        Setting.putIncognito(true);
        h.setPosition(70000);
        Keep.mirrorProgress(h);
        assertEquals(45000, Keep.find(cid, key).getPosition());
        Keep.find(cid, key).deleteForRekey();
        favorite(key).saveWithProgress(h);
        assertFalse(Keep.find(cid, key).hasProgress());
    }
}
