package com.fongmi.android.tv.ui.custom;

import static org.junit.Assert.assertEquals;

import android.app.Activity;
import android.app.Application;
import android.view.View;
import android.widget.FrameLayout;

import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.TmdbVideo;
import com.fongmi.android.tv.metadata.DetailMetadata;
import com.fongmi.android.tv.metadata.MetadataFieldRules;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Origin;
import com.fongmi.android.tv.metadata.MetadataPreferences;
import com.fongmi.android.tv.ui.adapter.TmdbVideoAdapter;
import com.fongmi.android.tv.ui.helper.TmdbUIAdapter;
import com.google.gson.JsonObject;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.util.ReflectionHelpers;

import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = 28, application = Application.class)
public class MdblistVideoHeaderTest {
    @Test public void lateTrailersCanBeReplacedAndRemovedWithoutLosingNativeEpisodeVideos() {
        var controller = Robolectric.buildActivity(Activity.class);
        Activity activity = controller.get();
        activity.setTheme(R.style.Theme_App);
        controller.setup();
        ReflectionHelpers.setField(new com.fongmi.android.tv.App(), "mBase", activity.getApplicationContext());
        com.github.catvod.Init.set(activity.getApplicationContext());
        FrameLayout host = new FrameLayout(activity);
        TmdbHeaderView header = new TmdbHeaderView(activity, host);
        TmdbUIAdapter nativeVideos = new TmdbUIAdapter(activity);
        try {
            MetadataPreferences.setEnabled(true);
            MetadataPreferences.setFieldRules(MetadataFieldRules.defaults().withRule(MetadataFieldRules.Field.VIDEOS,
                    new MetadataFieldRules.Rule(MetadataFieldRules.Mode.AGGREGATE, List.of(Origin.MDBLIST, Origin.TMDB))));
            header.inflateContentOnly(new View(activity));
            RecyclerView row = header.getHeaderRoot().findViewById(R.id.tmdbRelatedVideos);
            TmdbVideoAdapter cards = (TmdbVideoAdapter) row.getAdapter();
            TmdbVideo first = video("first", TmdbVideo.Scope.TITLE);
            TmdbVideo second = video("second", TmdbVideo.Scope.TITLE);
            TmdbVideo season = video("season", TmdbVideo.Scope.SEASON);
            TmdbVideo episode = video("episode", TmdbVideo.Scope.EPISODE);

            header.refreshRelatedVideos(overlay(first));
            header.refreshTheme();
            assertEquals(View.VISIBLE, row.getVisibility());
            assertEquals(List.of(first), cards.getItems());
            header.refreshRelatedVideos(null);
            assertEquals(View.GONE, row.getVisibility());
            assertEquals(List.of(), cards.getItems());

            ReflectionHelpers.setField(header, "boundAdapter", nativeVideos);
            ReflectionHelpers.setField(nativeVideos, "loaded", true);
            ReflectionHelpers.setField(nativeVideos, "relatedVideos", List.of(season));
            header.refreshRelatedVideos(null);
            assertEquals(List.of(season), cards.getItems());
            header.refreshRelatedVideos(overlay(first));
            assertEquals(List.of(first, season), cards.getItems());
            header.refreshRelatedVideos(overlay(second));
            assertEquals(List.of(second, season), cards.getItems());
            ReflectionHelpers.setField(nativeVideos, "relatedVideos", List.of(episode, season));
            header.refreshRelatedVideos(overlay(second));
            assertEquals(List.of(second, episode, season), cards.getItems());
            assertEquals(List.of(episode, season), nativeVideos.getRelatedVideos());
            header.refreshRelatedVideos(DetailMetadata.EMPTY);
            assertEquals(List.of(episode, season), cards.getItems());
            TmdbVideo nativeTrailer = video("first", TmdbVideo.Scope.TITLE);
            ReflectionHelpers.setField(nativeVideos, "relatedVideos", List.of(nativeTrailer, episode, season));
            header.refreshRelatedVideos(overlay(first));
            assertEquals(List.of(first, episode, season), cards.getItems());
            MetadataPreferences.setEnabled(false);
            header.refreshRelatedVideos(overlay(first));
            assertEquals(List.of(nativeTrailer, episode, season), cards.getItems());
        } finally {
            MetadataPreferences.setEnabled(true);
            MetadataPreferences.resetFieldRules();
            nativeVideos.release();
            header.onDestroy();
            controller.pause().stop().destroy();
        }
    }

    private static DetailMetadata overlay(TmdbVideo video) {
        return new DetailMetadata("", "", "", "", 0, "", "", "", "", null, List.of(), List.of(), Map.of(), List.of(video));
    }

    private static TmdbVideo video(String key, TmdbVideo.Scope scope) {
        JsonObject data = new JsonObject();
        data.addProperty("site", "YouTube");
        data.addProperty("key", key);
        return TmdbVideo.from(data, scope, 1, 2);
    }
}
