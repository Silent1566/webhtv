package com.fongmi.android.tv.history;

import androidx.annotation.Nullable;

import com.fongmi.android.tv.bean.TmdbItem;
import com.fongmi.android.tv.bean.Vod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 历史详情错配重验与网盘分享改链找回策略（借鉴 WebHTV-PC history_share_detail.dart）。
 * <p>
 * 核心不变量：
 * 1. 按去尾年归一化片名与年份校验站源返回作品是否与历史记录一致；
 * 2. 历史网盘分享改链时，仅在原站找到唯一最高置信度的作品目录或直达条目时允许自动重绑；
 * 3. 找回目录展开后的条目逐条过滤错片，且重绑后由调用方严格清除旧播放进度，不跨作品迁移。
 */
public final class HistoryShareDetailPolicy {

    private static final Pattern YEAR_PATTERN = Pattern.compile("(?:19|20)\\d{2}");
    private static final Pattern TRAILING_YEAR_PATTERN = Pattern.compile("\\s*[(\\（\\[【]?((?:19|20)\\d{2})[)\\）\\]】]?\\s*$");
    private static final Pattern NON_ALNUM_CJK = Pattern.compile("[^\\p{L}\\p{N}]+");

    private HistoryShareDetailPolicy() {
    }

    public static int firstYear(@Nullable String text) {
        if (text == null || text.isEmpty()) return 0;
        Matcher m = YEAR_PATTERN.matcher(text);
        if (!m.find()) return 0;
        try {
            return Integer.parseInt(m.group());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    public static int workYear(@Nullable Vod vod) {
        if (vod == null) return 0;
        int year = firstYear(vod.getYear());
        return year > 0 ? year : firstYear(vod.getName());
    }

    public static String titleKey(@Nullable String title) {
        if (title == null) return "";
        String trimmed = title.trim();
        if (trimmed.isEmpty()) return "";
        String cleaned = TRAILING_YEAR_PATTERN.matcher(trimmed).replaceFirst("").trim();
        String base = cleaned.isEmpty() ? trimmed : cleaned;
        return NON_ALNUM_CJK.matcher(base.toLowerCase(Locale.ROOT)).replaceAll("");
    }

    public static int workRank(@Nullable Vod candidate, @Nullable String savedTitle, @Nullable String savedYear, @Nullable TmdbItem expected) {
        if (candidate == null) return 0;
        String candidateKey = titleKey(candidate.getName());
        if (candidateKey.isEmpty()) return 0;
        String expectedKey = expected == null ? "" : titleKey(expected.getTitle());
        String savedKey = titleKey(savedTitle);
        boolean titleMatch = (!expectedKey.isEmpty() && candidateKey.equals(expectedKey))
                || (!savedKey.isEmpty() && candidateKey.equals(savedKey));
        if (!titleMatch) return 0;

        int expectedYear = firstYear(savedYear);
        if (expectedYear == 0 && expected != null) expectedYear = firstYear(expected.getTitle());
        if (expectedYear == 0) expectedYear = firstYear(savedTitle);
        int actualYear = workYear(candidate);
        if (expectedYear == 0 || actualYear == 0) return 1;
        return expectedYear == actualYear ? 2 : 0;
    }

    public static boolean matchesWork(@Nullable Vod response, @Nullable String savedTitle, @Nullable String savedYear, @Nullable TmdbItem expected) {
        return workRank(response, savedTitle, savedYear, expected) > 0;
    }

    /**
     * 在原站搜索结果中寻找唯一可信的作品目录（vod_tag=folder）。
     * 存在多个同分候选目录时返回 null，避免误绑。
     */
    @Nullable
    public static Vod findUniqueDirectory(@Nullable List<Vod> results, @Nullable String savedTitle, @Nullable String savedYear, @Nullable TmdbItem expected) {
        return findUniqueCandidate(results, savedTitle, savedYear, expected, true);
    }

    /**
     * 在原站搜索结果中寻找唯一可信的直达作品条目（非文件夹）。
     * 存在多个同分候选条目时返回 null，避免误绑。
     */
    @Nullable
    public static Vod findUniqueVod(@Nullable List<Vod> results, @Nullable String savedTitle, @Nullable String savedYear, @Nullable TmdbItem expected) {
        return findUniqueCandidate(results, savedTitle, savedYear, expected, false);
    }

    @Nullable
    private static Vod findUniqueCandidate(@Nullable List<Vod> results, @Nullable String savedTitle, @Nullable String savedYear, @Nullable TmdbItem expected, boolean folderOnly) {
        if (results == null || results.isEmpty()) return null;
        Map<String, Vod> best = new LinkedHashMap<>();
        int bestRank = 0;
        for (Vod entry : results) {
            if (entry == null) continue;
            if (folderOnly != entry.isFolder()) continue;
            String id = entry.getId();
            if (id == null || id.trim().isEmpty()) continue;
            int rank = workRank(entry, savedTitle, savedYear, expected);
            if (rank == 0 || rank < bestRank) continue;
            if (rank > bestRank) {
                best.clear();
                bestRank = rank;
            }
            best.put(id, entry);
        }
        return best.size() == 1 ? best.values().iterator().next() : null;
    }

    /**
     * 过滤找回目录展开后的条目，排除混入的错配作品。
     */
    public static List<Vod> filterRecoveredItems(@Nullable List<Vod> items, @Nullable String savedTitle, @Nullable String savedYear, @Nullable TmdbItem expected) {
        List<Vod> filtered = new ArrayList<>();
        if (items == null || items.isEmpty()) return filtered;
        for (Vod item : items) {
            if (matchesWork(item, savedTitle, savedYear, expected)) {
                filtered.add(item);
            }
        }
        return filtered;
    }
}
