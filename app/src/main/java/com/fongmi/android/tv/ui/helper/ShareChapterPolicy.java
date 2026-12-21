package com.fongmi.android.tv.ui.helper;

import androidx.annotation.Nullable;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 网盘多篇章子目录识别、稳定排序与显示名去冲突策略（借鉴 WebHTV-PC source_swap.dart）。
 * <p>
 * 只重排同类编号的显示顺序，绝不修改原始 Flag 对象的 flag 标识与 episodes 播放路由。
 */
public final class ShareChapterPolicy {

    private static final Pattern CHAPTER_PREFIX = Pattern.compile("^(\\d{1,3})(?=$|[.．、:_：\\s-])");
    private static final Pattern CHAPTER_LABEL = Pattern.compile("第\\s*([零〇一二三四五六七八九十两0-9]+)\\s*[篇章卷季部]");
    private static final Pattern SEASON_S = Pattern.compile("(?i)(?:^|[^a-z0-9])s0*(\\d{1,2})(?:$|[^a-z0-9])");
    private static final Pattern EPISODE_NUMBER = Pattern.compile("(?i)(?:第\\s*0*(\\d{1,4})\\s*[集话話回期]|(?:ep?|episode)\\s*0*(\\d{1,4})|^0*(\\d{1,4})(?=$|[.．、:_：\\s-]))");

    private ShareChapterPolicy() {
    }

    public static String leafName(@Nullable String path) {
        if (path == null) return "";
        String normalized = path.replace('\\', '/').trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1).trim();
        }
        int idx = normalized.lastIndexOf('/');
        return idx >= 0 ? normalized.substring(idx + 1).trim() : normalized;
    }

    @Nullable
    public static Integer extractChapterNumber(@Nullable String name) {
        if (name == null || name.trim().isEmpty()) return null;
        String trimmed = name.trim();
        Matcher prefix = CHAPTER_PREFIX.matcher(trimmed);
        if (prefix.find()) return parsePositiveInt(prefix.group(1));
        Matcher label = CHAPTER_LABEL.matcher(trimmed);
        if (label.find()) return parseChineseOrArabicNumber(label.group(1));
        Matcher season = SEASON_S.matcher(trimmed);
        if (season.find()) return parsePositiveInt(season.group(1));
        return null;
    }

    /**
     * 判断当前线路列表是否属于多篇章网盘资源。
     * 来自目录时只要 >= 2 条线路即成立；直搜进入时要求存在嵌套路径且至少 2 个不同篇章编号。
     */
    public static boolean isMultiChapterFlags(@Nullable List<Flag> flags, boolean fromFolder) {
        if (flags == null || flags.size() < 2) return false;
        if (fromFolder) return true;
        Set<Integer> numbers = new HashSet<>();
        boolean nested = false;
        for (Flag flag : flags) {
            if (flag == null) continue;
            String raw = flag.getFlag() == null ? "" : flag.getFlag().trim();
            String leaf = leafName(raw);
            Integer number = extractChapterNumber(leaf);
            if (number == null) continue;
            if (!raw.equals(leaf)) nested = true;
            numbers.add(number);
        }
        return nested && numbers.size() >= 2;
    }

    /**
     * 只对同类可编号（篇章编号或首集号）的线路重排显示位置，未编号项保持原位。
     * 返回新列表，不修改原列表与各 Flag 内部字段。
     */
    public static List<Flag> sortDisplayChapters(@Nullable List<Flag> flags) {
        if (flags == null || flags.size() < 2) {
            return flags == null ? new ArrayList<>() : new ArrayList<>(flags);
        }
        List<Flag> result = new ArrayList<>(flags);
        List<int[]> numbered = new ArrayList<>();
        List<int[]> byEpisode = new ArrayList<>();
        for (int i = 0; i < flags.size(); i++) {
            Flag flag = flags.get(i);
            if (flag == null) continue;
            Integer chapterNum = extractChapterNumber(leafName(flag.getFlag()));
            if (chapterNum != null) {
                numbered.add(new int[]{i, chapterNum});
                continue;
            }
            Integer firstEp = firstEpisodeNumber(flag);
            if (firstEp != null) {
                byEpisode.add(new int[]{i, firstEp});
            }
        }
        reorderSlots(flags, result, numbered);
        reorderSlots(flags, result, byEpisode);
        return result;
    }

    /**
     * 提取篇章展示名：优先取路径叶子名，若同组内存在同名叶子则回退完整路径避免歧义。
     */
    public static String chapterDisplayName(@Nullable Flag target, @Nullable List<Flag> allFlags) {
        if (target == null) return "";
        String path = target.getFlag() == null ? "" : target.getFlag().trim();
        String leaf = leafName(path);
        if (leaf.isEmpty()) return path;
        if (allFlags != null) {
            for (Flag other : allFlags) {
                if (other == null || other == target) continue;
                String otherPath = other.getFlag() == null ? "" : other.getFlag().trim();
                if (!otherPath.equals(path) && leaf.equals(leafName(otherPath))) {
                    return path;
                }
            }
        }
        return leaf;
    }

    private static void reorderSlots(List<Flag> source, List<Flag> target, List<int[]> entries) {
        if (entries.size() < 2) return;
        List<Integer> slots = new ArrayList<>(entries.size());
        for (int[] entry : entries) slots.add(entry[0]);
        entries.sort(Comparator.comparingInt((int[] a) -> a[1]).thenComparingInt(a -> a[0]));
        for (int i = 0; i < slots.size(); i++) {
            target.set(slots.get(i), source.get(entries.get(i)[0]));
        }
    }

    @Nullable
    private static Integer firstEpisodeNumber(Flag flag) {
        List<Episode> episodes = flag.getEpisodes();
        if (episodes == null || episodes.isEmpty()) return null;
        Integer min = null;
        for (Episode ep : episodes) {
            if (ep == null || ep.getName() == null) continue;
            Integer n = extractEpisodeNumber(ep.getName());
            if (n != null && n > 0 && (min == null || n < min)) {
                min = n;
                if (min == 1) break;
            }
        }
        return min;
    }

    @Nullable
    static Integer extractEpisodeNumber(@Nullable String name) {
        if (name == null || name.trim().isEmpty()) return null;
        Matcher m = EPISODE_NUMBER.matcher(name.trim());
        if (!m.find()) return null;
        for (int g = 1; g <= m.groupCount(); g++) {
            if (m.group(g) != null) return parsePositiveInt(m.group(g));
        }
        return null;
    }

    @Nullable
    private static Integer parsePositiveInt(@Nullable String digits) {
        if (digits == null || digits.isEmpty()) return null;
        try {
            int v = Integer.parseInt(digits);
            return v > 0 ? v : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    @Nullable
    static Integer parseChineseOrArabicNumber(@Nullable String text) {
        if (text == null || text.trim().isEmpty()) return null;
        String s = text.trim();
        Integer arabic = parsePositiveInt(s);
        if (arabic != null) return arabic;
        int total = 0;
        int current = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int digit = chineseDigit(c);
            if (digit >= 0) {
                current = digit;
            } else if (c == '十') {
                total += (current == 0 ? 1 : current) * 10;
                current = 0;
            } else {
                return null;
            }
        }
        total += current;
        return total > 0 ? total : null;
    }

    private static int chineseDigit(char c) {
        switch (c) {
            case '零': case '〇': return 0;
            case '一': return 1;
            case '二': case '两': return 2;
            case '三': return 3;
            case '四': return 4;
            case '五': return 5;
            case '六': return 6;
            case '七': return 7;
            case '八': return 8;
            case '九': return 9;
            default: return -1;
        }
    }
}
