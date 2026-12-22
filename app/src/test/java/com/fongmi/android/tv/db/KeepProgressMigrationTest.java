package com.fongmi.android.tv.db;

import android.database.Cursor;

import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;

import com.fongmi.android.tv.App;
import com.github.catvod.Init;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = 28, application = KeepProgressMigrationTest.TestApp.class)
public class KeepProgressMigrationTest {
    public static class TestApp extends App {
        @Override public void onCreate() { Init.set(this); }
    }

    @Test public void upgradesBothKeyFormatsWithinOneConfigWithoutTouchingLiveOrNewerProgress() {
        SupportSQLiteOpenHelper.Configuration config = SupportSQLiteOpenHelper.Configuration
                .builder(RuntimeEnvironment.getApplication())
                .callback(new SupportSQLiteOpenHelper.Callback(50) {
                    @Override public void onCreate(SupportSQLiteDatabase db) {
                        db.execSQL("CREATE TABLE Keep (`key` TEXT NOT NULL PRIMARY KEY, cid INTEGER NOT NULL, type INTEGER NOT NULL, createTime INTEGER NOT NULL)");
                        db.execSQL("CREATE TABLE History (`key` TEXT NOT NULL PRIMARY KEY, cid INTEGER, vodRemarks TEXT, episodeUrl TEXT, position INTEGER, duration INTEGER, vodFlag TEXT, mediaType TEXT, tmdbId INTEGER, tmdbSeasonNumber INTEGER, tmdbEpisodeNumber INTEGER, createTime INTEGER)");
                    }
                    @Override public void onUpgrade(SupportSQLiteDatabase db, int oldVersion, int newVersion) {}
                }).build();
        try (SupportSQLiteOpenHelper helper = new FrameworkSQLiteOpenHelperFactory().create(config)) {
            SupportSQLiteDatabase db = helper.getWritableDatabase();
            db.execSQL("INSERT INTO Keep VALUES ('s@@@1',7,0,3), ('s@@@2@@@7',7,0,3), ('s@@@3',7,0,3), ('s@@@4',7,1,3), ('s@@@5',7,0,3), ('s@@@6',7,0,3)");
            for (String key : new String[]{"s@@@1@@@7", "s@@@2", "s@@@3", "s@@@4", "s@@@5@@@8", "s@@@6@@@8"}) {
                db.execSQL("INSERT INTO History VALUES (?, ?, '第05集', 'url', 45000, 90000, 'flag', 'tv', 42, 1, 0, 8)",
                        new Object[]{key, key.equals("s@@@5@@@8") ? 8 : 7});
            }
            db.execSQL("INSERT INTO History VALUES ('s@@@3@@@7',7,'第06集','url6',0,0,'f','tv',42,1,6,9)");
            Migrations.MIGRATION_50_51.migrate(db);
            try (Cursor c = db.query("SELECT episodeRemarks, position, episodeNumber, progressTime, createTime FROM Keep ORDER BY `key`")) {
                assertEquals(6, c.getCount());
                for (int i = 0; i < 2; i++) {
                    assertTrue(c.moveToNext());
                    assertEquals("第05集", c.getString(0));
                    assertEquals(45000, c.getLong(1));
                    assertEquals(5, c.getInt(2));
                    assertEquals(8, c.getLong(3));
                    assertEquals(3, c.getLong(4));
                }
                assertTrue(c.moveToNext());
                assertEquals(6, c.getInt(2));
                while (c.moveToNext()) assertEquals(0, c.getLong(3));
            }
            db.execSQL("UPDATE Keep SET position=66000, progressTime=10 WHERE `key`='s@@@1'");
            Migrations.MIGRATION_50_51.migrate(db);
            try (Cursor c = db.query("SELECT position FROM Keep WHERE `key`='s@@@1'")) {
                assertTrue(c.moveToFirst());
                assertEquals(66000, c.getLong(0));
            }
        }
    }
}
