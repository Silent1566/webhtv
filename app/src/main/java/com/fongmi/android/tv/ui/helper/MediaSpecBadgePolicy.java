package com.fongmi.android.tv.ui.helper;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 详情页来源媒体规格标注与播放实测覆盖策略（借鉴 WebHTV-PC media_spec.dart）。
 * 仅扫描描述性文本前 8 条（每条截断 1024 字符），不扫描域名或 URL 查询参数。
 */
public final class MediaSpecBadgePolicy {

    public enum Kind {
        RESOLUTION, VIDEO_CODEC, DYNAMIC_RANGE, AUDIO_CODEC, CHANNELS, AUDIO_FEATURE
    }

    public static final class Badge {
        public final Kind kind;
        public final String label;

        public Badge(Kind kind, String label) {
            this.kind = kind;
            this.label = label;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Badge)) return false;
            Badge other = (Badge) o;
            return kind == other.kind && label.equals(other.label);
        }

        @Override
        public int hashCode() {
            return kind.hashCode() * 31 + label.hashCode();
        }

        @Override
        public String toString() {
            return kind + ":" + label;
        }
    }

    private static final Map<Kind, Map<String, Pattern>> SOURCE_RULES;

    static {
        Map<Kind, Map<String, Pattern>> rules = new LinkedHashMap<>();
        rules.put(Kind.RESOLUTION, orderedPatterns(
                "8K", "8k|4320p",
                "4K", "4k|2160p",
                "1440p", "1440p|qhd",
                "2K", "2k",
                "1080p", "1080p|fhd",
                "1080i", "1080i",
                "720p", "720p",
                "480p", "480p"));
        rules.put(Kind.VIDEO_CODEC, orderedPatterns(
                "AV1", "av1|av01",
                "HEVC", "hevc|h[. _-]?265|x265|hvc1|hev1",
                "H.264", "avc|avc1|h[. _-]?264|x264",
                "VP9", "vp9|vp09"));
        rules.put(Kind.DYNAMIC_RANGE, orderedPatterns(
                "Dolby Vision", "dolby[. _-]?vision|dovi|dv|杜比视界",
                "HDR10+", "hdr10\\+",
                "HDR10", "hdr10",
                "HDR", "hdr",
                "HLG", "hlg"));
        rules.put(Kind.AUDIO_CODEC, orderedPatterns(
                "TrueHD", "true[. _-]?hd",
                "DTS-HD", "dts[. _-]?hd",
                "DTS", "dts",
                "E-AC-3", "e[. _-]?ac[. _-]?3|ddp|dd\\+",
                "AC-3", "ac[. _-]?3",
                "AAC", "aac",
                "FLAC", "flac",
                "Opus", "opus",
                "MP3", "mp3"));
        rules.put(Kind.CHANNELS, orderedPatterns(
                "7.1", "7\\.1",
                "5.1", "5\\.1",
                "双声道", "stereo|2\\.0|双声道",
                "单声道", "mono|1\\.0|单声道"));
        rules.put(Kind.AUDIO_FEATURE, orderedPatterns(
                "Atmos", "atmos|杜比全景声"));
        SOURCE_RULES = Collections.unmodifiableMap(rules);
    }

    private MediaSpecBadgePolicy() {
    }

    private static Map<String, Pattern> orderedPatterns(String... pairs) {
        Map<String, Pattern> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            String label = pairs[i];
            String regex = "(?:^|[^a-z0-9])(?:" + pairs[i + 1] + ")(?![a-z0-9])";
            map.put(label, Pattern.compile(regex, Pattern.CASE_INSENSITIVE));
        }
        return Collections.unmodifiableMap(map);
    }

    public static List<Badge> parseSourceMediaSpecs(@Nullable List<String> sources) {
        List<String> texts = new ArrayList<>();
        if (sources != null) {
            int count = 0;
            for (String s : sources) {
                if (count++ >= 8) break;
                if (s == null) {
                    texts.add("");
                } else {
                    texts.add(s.length() > 1024 ? s.substring(0, 1024) : s);
                }
            }
        }
        List<Badge> badges = new ArrayList<>();
        for (Map.Entry<Kind, Map<String, Pattern>> group : SOURCE_RULES.entrySet()) {
            String label = null;
            for (String text : texts) {
                for (Map.Entry<String, Pattern> rule : group.getValue().entrySet()) {
                    if (rule.getValue().matcher(text).find()) {
                        label = rule.getKey();
                        break;
                    }
                }
                if (label != null) break;
            }
            if (label != null) badges.add(new Badge(group.getKey(), label));
        }
        return badges;
    }

    /**
     * 从播放 URL 提取文件名用于局部扫描；域名、查询参数、片段不参与规格声明。
     */
    public static String mediaSpecFilename(@Nullable String url) {
        if (url == null || url.length() > 8192) return "";
        String raw = url;
        int cut = raw.length();
        int q = raw.indexOf('?');
        if (q >= 0 && q < cut) cut = q;
        int h = raw.indexOf('#');
        if (h >= 0 && h < cut) cut = h;
        String withoutQuery = raw.substring(0, cut);
        for (int i = 0; i < withoutQuery.length(); i++) {
            if (withoutQuery.charAt(i) == '%') {
                if (i + 2 >= withoutQuery.length() || !isHex(withoutQuery.charAt(i + 1)) || !isHex(withoutQuery.charAt(i + 2))) {
                    return "";
                }
            }
        }
        int schemeIdx = withoutQuery.indexOf("://");
        if (schemeIdx <= 0) return "";
        String scheme = withoutQuery.substring(0, schemeIdx).toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme) && !"file".equals(scheme)) return "";
        int slash = withoutQuery.indexOf('/', schemeIdx + 3);
        if (slash < 0 || slash == withoutQuery.length() - 1) return "";
        String path = withoutQuery.substring(slash + 1);
        int lastSlash = path.lastIndexOf('/');
        return lastSlash >= 0 ? path.substring(lastSlash + 1) : path;
    }

    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    public static List<Badge> measuredMediaSpecs(int width, int height, @Nullable String videoCodec, @Nullable String audioCodec, @Nullable String channels) {
        List<Badge> list = new ArrayList<>();
        if (width > 0 && height > 0) {
            list.add(new Badge(Kind.RESOLUTION, width + "×" + height));
        }
        String v = resolveVideoCodec(videoCodec);
        if (v != null) list.add(new Badge(Kind.VIDEO_CODEC, v));
        String a = resolveAudioCodec(audioCodec);
        if (a != null) list.add(new Badge(Kind.AUDIO_CODEC, a));
        String ch = resolveChannelLabel(channels);
        if (ch != null) list.add(new Badge(Kind.CHANNELS, ch));
        if (list.isEmpty()) return Collections.emptyList();
        return list;
    }

    /**
     * 实测到达后按相同维度抑制冲突的来源标注，不删除来源独有维度（如源码 HDR）。
     */
    public static List<Badge> applyMeasuredOverride(@Nullable List<Badge> sourceBadges, @Nullable List<Badge> measuredBadges) {
        if (sourceBadges == null || sourceBadges.isEmpty()) return Collections.emptyList();
        if (measuredBadges == null || measuredBadges.isEmpty()) return new ArrayList<>(sourceBadges);
        Map<Kind, Badge> measuredByKind = new LinkedHashMap<>();
        for (Badge b : measuredBadges) {
            if (b != null) measuredByKind.put(b.kind, b);
        }
        List<Badge> merged = new ArrayList<>();
        for (Badge b : sourceBadges) {
            if (b == null) continue;
            if (!measuredByKind.containsKey(b.kind)) merged.add(b);
        }
        merged.addAll(measuredByKind.values());
        return merged;
    }

    @Nullable
    private static String resolveVideoCodec(@Nullable String raw) {
        if (raw == null) return null;
        String key = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[. _-]", "");
        switch (key) {
            case "h264": case "avc": case "avc1": return "H.264";
            case "h265": case "hevc": case "hvc1": case "hev1": return "HEVC";
            case "av1": case "av01": return "AV1";
            case "vp9": case "vp09": return "VP9";
            case "vp8": return "VP8";
            case "mpeg2video": return "MPEG-2";
            case "mpeg4": return "MPEG-4";
            default: return null;
        }
    }

    @Nullable
    private static String resolveAudioCodec(@Nullable String raw) {
        if (raw == null) return null;
        String key = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[. _-]", "");
        switch (key) {
            case "aac": return "AAC";
            case "ac3": return "AC-3";
            case "eac3": return "E-AC-3";
            case "dts": return "DTS";
            case "truehd": return "TrueHD";
            case "flac": return "FLAC";
            case "opus": return "Opus";
            case "mp3": return "MP3";
            case "vorbis": return "Vorbis";
            case "alac": return "ALAC";
            default: return null;
        }
    }

    @Nullable
    private static String resolveChannelLabel(@Nullable String raw) {
        if (raw == null) return null;
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        if (norm.matches("^7\\.1(?:\\([^)]*\\))?$")) return "7.1";
        if (norm.matches("^5\\.1(?:\\([^)]*\\))?$")) return "5.1";
        if (norm.equals("stereo") || norm.equals("2.0") || norm.equals("2 channels") || norm.equals("双声道")) return "双声道";
        if (norm.equals("mono") || norm.equals("1.0") || norm.equals("1 channel") || norm.equals("单声道")) return "单声道";
        return null;
    }
}
