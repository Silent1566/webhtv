package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.bean.TmdbVideo;
import com.fongmi.android.tv.metadata.MetadataFieldRules.*;
import com.google.gson.JsonObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class RelatedVideoPolicyTest {
    private static TmdbVideo video(String key, String id) {
        JsonObject json = new JsonObject();
        json.addProperty("site", "YouTube");
        json.addProperty("key", key);
        json.addProperty("id", id);
        return TmdbVideo.from(json, TmdbVideo.Scope.TITLE, -1, -1);
    }

    @Test public void mergedTrailersHonorPreferenceAndDeduplicateByPlaybackKeyNotSourceId() {
        TmdbVideo trailer = video("sameKey", "mdblist");
        TmdbVideo extra = video("otherKey", "extra");
        List<TmdbVideo> nativeVideos = List.of(video("sameKey", "tmdb"), extra);
        Rule aggregate = new Rule(Mode.AGGREGATE, List.of(Origin.MDBLIST, Origin.TMDB));
        Rule priority = new Rule(Mode.PRIORITY, aggregate.order());
        assertEquals(List.of(trailer, extra), RelatedVideoPolicy.select(aggregate, nativeVideos, List.of(trailer)));
        assertEquals(List.of(trailer), RelatedVideoPolicy.select(priority, nativeVideos, List.of(trailer)));
        assertEquals(nativeVideos, RelatedVideoPolicy.select(priority, nativeVideos, List.of()));
        assertEquals(List.of(), RelatedVideoPolicy.select(new Rule(Mode.AGGREGATE, List.of()), nativeVideos, List.of(trailer)));
    }

    private static RelatedVideoPolicy.VideoItem item(String id, String title, String url, String source) {
        return new RelatedVideoPolicy.VideoItem(id, title, url, source);
    }

    @Test
    public void mergeDeduplicatesByNormalizedIdentityAndSkipsEmptyUrl() {
        List<RelatedVideoPolicy.VideoItem> douban = Arrays.asList(
                item("db-1", "预告1", "https://douban.com/trailer/1", "douban"),
                item("db-1", "预告1重复", "https://douban.com/trailer/1b", "douban"),
                item("db-empty", "无地址", "", "douban"));
        List<RelatedVideoPolicy.VideoItem> tmdb = Arrays.asList(
                item("", "预告2", "https://youtube.com/watch?v=abc", "tmdb"),
                item("", "预告2重复", "https://youtube.com/watch?feature=x#frag", "tmdb"));
        List<RelatedVideoPolicy.VideoItem> merged = RelatedVideoPolicy.merge(
                Arrays.asList("douban", "tmdb"), douban, tmdb, false);
        assertEquals(2, merged.size());
        assertEquals("预告1", merged.get(0).title());
        assertEquals("预告2", merged.get(1).title());
    }

    @Test
    public void mergePriorityModeStopsAfterFirstNonEmptySource() {
        List<RelatedVideoPolicy.VideoItem> douban = Arrays.asList(item("db-1", "豆瓣预告", "https://douban.com/trailer/1", "douban"));
        List<RelatedVideoPolicy.VideoItem> tmdb = Arrays.asList(item("tm-1", "TMDB预告", "https://youtube.com/watch?v=1", "tmdb"));
        List<RelatedVideoPolicy.VideoItem> priority = RelatedVideoPolicy.merge(Arrays.asList("tmdb", "douban"), douban, tmdb, true);
        assertEquals(1, priority.size());
        assertEquals("TMDB预告", priority.get(0).title());
    }
}
