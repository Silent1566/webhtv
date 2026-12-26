package com.fongmi.android.tv.metadata;

import androidx.annotation.Nullable;
import com.fongmi.android.tv.bean.TmdbVideo;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 豆瓣 + TMDB 相关视频（预告片/花絮）合并去重与来源优先级策略（借鉴 WebHTV-PC related_videos.dart）。
 */
public final class RelatedVideoPolicy {

    public static final class VideoItem {
        private final String identity;
        private final String title;
        private final String url;
        private final String source;

        public VideoItem(@Nullable String identity, @Nullable String title, @Nullable String url, @Nullable String source) {
            this.identity = identity == null ? "" : identity.trim();
            this.title = title == null ? "" : title.trim();
            this.url = url == null ? "" : url.trim();
            this.source = source == null ? "" : source.trim();
        }

        public String identity() {
            return identity;
        }

        public String title() {
            return title;
        }

        public String url() {
            return url;
        }

        public String source() {
            return source;
        }
    }

    private RelatedVideoPolicy() {
    }

    public static List<TmdbVideo> forDisplay(List<TmdbVideo> tmdb, @Nullable DetailMetadata overlay) {
        if (!MetadataPreferences.isEnabled()) return tmdb;
        return select(MetadataPreferences.fieldRules().rule(MetadataFieldRules.Field.VIDEOS),
                tmdb, overlay == null ? List.of() : overlay.videos());
    }

    static List<TmdbVideo> select(MetadataFieldRules.Rule rule, List<TmdbVideo> tmdb, List<TmdbVideo> mdb) {
        List<TmdbVideo> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (MetadataFieldRules.Origin source : rule.order()) {
            List<TmdbVideo> videos = switch (source) {
                case TMDB -> tmdb;
                case MDBLIST -> mdb;
                default -> List.of();
            };
            for (TmdbVideo video : videos) if (video != null && seen.add(video.getIdentity())) result.add(video);
            if (!result.isEmpty() && rule.mode() == MetadataFieldRules.Mode.PRIORITY) break;
        }
        return List.copyOf(result);
    }

    public static String normalizeIdentity(@Nullable String identity, @Nullable String url, @Nullable String title) {
        if (identity != null && !identity.trim().isEmpty()) {
            return "id:" + identity.trim().toLowerCase(Locale.ROOT);
        }
        if (url != null && !url.trim().isEmpty()) {
            String u = url.trim();
            int q = u.indexOf('?');
            if (q > 0) u = u.substring(0, q);
            int h = u.indexOf('#');
            if (h > 0) u = u.substring(0, h);
            return "url:" + u.toLowerCase(Locale.ROOT);
        }
        if (title != null && !title.trim().isEmpty()) {
            return "title:" + title.trim().toLowerCase(Locale.ROOT);
        }
        return "";
    }

    public static List<VideoItem> merge(@Nullable List<String> sourceOrder,
                                        @Nullable List<VideoItem> douban,
                                        @Nullable List<VideoItem> tmdb,
                                        boolean priorityMode) {
        List<VideoItem> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        List<String> order = sourceOrder == null || sourceOrder.isEmpty()
                ? java.util.Arrays.asList("douban", "tmdb") : sourceOrder;
        for (String src : order) {
            if (src == null) continue;
            String key = src.trim().toLowerCase(Locale.ROOT);
            List<VideoItem> bucket = "douban".equals(key) ? douban : ("tmdb".equals(key) ? tmdb : null);
            if (bucket == null || bucket.isEmpty()) continue;
            for (VideoItem item : bucket) {
                if (item == null || item.url().isEmpty()) continue;
                String id = normalizeIdentity(item.identity(), item.url(), item.title());
                if (id.isEmpty() || !seen.add(id)) continue;
                result.add(item);
            }
            if (priorityMode && !result.isEmpty()) break;
        }
        return result;
    }
}
