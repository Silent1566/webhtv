package com.fongmi.android.tv.metadata;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class RelatedVideoPolicyTest {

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
