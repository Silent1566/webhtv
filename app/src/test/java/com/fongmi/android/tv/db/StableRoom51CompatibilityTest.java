package com.fongmi.android.tv.db;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.sqlite.db.SupportSQLiteDatabase;

import com.fongmi.android.tv.App;
import com.github.catvod.Init;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = StableRoom51CompatibilityTest.TestApp.class)
public class StableRoom51CompatibilityTest {
    public static class TestApp extends App {
        @Override public void onCreate() { Init.set(this); }
    }

    // Robolectric creates a new sandbox directory per test but can reuse the Room singleton.
    @Before @After public void resetRoom() throws Exception {
        Field instance = AppDatabase.class.getDeclaredField("instance");
        instance.setAccessible(true);
        AppDatabase previous = (AppDatabase) instance.get(null);
        if (previous != null) previous.close();
        instance.set(null, null);
    }

    @Test public void publishedStableOpensWithoutRebuildingOrOverwritingProgress() throws Exception {
        openPublishedDatabase(51, 66000);
    }

    @Test public void betaUpgradesWithoutLosingDataAndBackfillsFavoriteProgress() throws Exception {
        openPublishedDatabase(50, 45000);
    }

    private void openPublishedDatabase(int version, long expectedPosition) throws Exception {
        Path path = Path.of("schemas", AppDatabase.class.getName(), version + ".json");
        JSONObject schema = new JSONObject(Files.readString(path)).getJSONObject("database");
        if (version == 51) assertEquals("a874ac4d9413ef973428e9497cb7ade6", schema.getString("identityHash"));
        try (SQLiteDatabase db = App.get().openOrCreateDatabase(AppDatabase.NAME, Context.MODE_PRIVATE, null)) {
            JSONArray tables = schema.getJSONArray("entities");
            for (int i = 0; i < tables.length(); i++) {
                JSONObject table = tables.getJSONObject(i);
                String name = table.getString("tableName");
                db.execSQL(table.getString("createSql").replace("${TABLE_NAME}", name));
                JSONArray indices = table.optJSONArray("indices");
                for (int j = 0; indices != null && j < indices.length(); j++) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("${TABLE_NAME}", name));
                }
            }
            JSONArray setup = schema.getJSONArray("setupQueries");
            for (int i = 0; i < setup.length(); i++) db.execSQL(setup.getString(i));
            db.setVersion(version);
            assertEquals(version, db.getVersion());
            db.execSQL("INSERT INTO Config (id, type, time, name) VALUES (7, 0, 2, 'config')");
            db.execSQL("INSERT INTO Keep (`key`, cid, type, createTime) VALUES ('s@@@1', 7, 0, 3)");
            db.execSQL("INSERT INTO History (`key`, cid, position, duration, createTime, revSort, revPlay, " +
                    "opening, ending, speed, scale, tmdbEpisodeNumber) " +
                    "VALUES (?, 7, 45000, 90000, 8, 0, 0, 0, 0, 1, 0, 5)",
                    new Object[]{"s@@@1" + AppDatabase.SYMBOL + 7});
            if (version == 51) db.execSQL("UPDATE Keep SET position=66000, progressTime=10, episodeNumber=6");
        }

        SupportSQLiteDatabase opened = AppDatabase.get().getOpenHelper().getWritableDatabase();
        assertEquals(App.get().getDatabasePath(AppDatabase.NAME).getAbsolutePath(), opened.getPath());
        assertEquals(AppDatabase.VERSION, opened.getVersion());
        try (Cursor row = opened.query("SELECT k.position, k.episodeNumber, h.position, c.name FROM Keep k " +
                "JOIN History h ON k.cid=h.cid JOIN Config c ON c.id=k.cid")) {
            assertTrue(row.moveToFirst());
            assertEquals(expectedPosition, row.getLong(0));
            assertEquals(version == 51 ? 6 : 5, row.getInt(1));
            assertEquals(45000, row.getLong(2));
            assertEquals("config", row.getString(3));
        }
    }
}
