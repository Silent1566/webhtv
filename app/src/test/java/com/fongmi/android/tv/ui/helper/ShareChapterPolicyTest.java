package com.fongmi.android.tv.ui.helper;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ShareChapterPolicyTest {

    private static Flag flag(String name, String... episodes) {
        Flag f = new Flag(name);
        List<Episode> list = f.getEpisodes();
        for (String ep : episodes) {
            list.add(Episode.create(ep, "url-" + ep));
        }
        return f;
    }

    @Test
    public void extractChapterNumberParsesPrefixChineseAndSeason() {
        assertEquals(Integer.valueOf(1), ShareChapterPolicy.extractChapterNumber("01.风起天南"));
        assertEquals(Integer.valueOf(2), ShareChapterPolicy.extractChapterNumber("第二篇 魔道争锋"));
        assertEquals(Integer.valueOf(12), ShareChapterPolicy.extractChapterNumber("第十二卷"));
        assertEquals(Integer.valueOf(3), ShareChapterPolicy.extractChapterNumber("S03"));
    }

    @Test
    public void isMultiChapterFlagsRequiresNestedPathsAndMultipleNumbersForDirectSearch() {
        List<Flag> directNested = Arrays.asList(
                flag("凡人/02.魔道争锋", "第1集"),
                flag("凡人/01.风起天南", "第1集")
        );
        assertTrue(ShareChapterPolicy.isMultiChapterFlags(directNested, false));

        List<Flag> flatLines = Arrays.asList(
                flag("夸克原画", "第1集"),
                flag("阿里4K", "第1集")
        );
        assertFalse(ShareChapterPolicy.isMultiChapterFlags(flatLines, false));
        assertTrue(ShareChapterPolicy.isMultiChapterFlags(flatLines, true));
    }

    @Test
    public void sortDisplayChaptersReordersNumberedSlotsWithoutMutatingFlags() {
        Flag f3 = flag("凡人/03.乱星海", "第1集");
        Flag extra = flag("花絮", "预告");
        Flag f1 = flag("凡人/01.风起天南", "第1集");
        Flag f2 = flag("凡人/02.魔道争锋", "第1集");
        List<Flag> sorted = ShareChapterPolicy.sortDisplayChapters(Arrays.asList(f3, extra, f1, f2));
        assertEquals("凡人/01.风起天南", sorted.get(0).getFlag());
        assertEquals("花絮", sorted.get(1).getFlag());
        assertEquals("凡人/02.魔道争锋", sorted.get(2).getFlag());
        assertEquals("凡人/03.乱星海", sorted.get(3).getFlag());
    }

    @Test
    public void chapterDisplayNameUsesLeafUnlessConflicting() {
        Flag a = flag("盘A/01.第一篇");
        Flag b = flag("盘A/02.第二篇");
        assertEquals("01.第一篇", ShareChapterPolicy.chapterDisplayName(a, Arrays.asList(a, b)));

        Flag dup1 = flag("盘A/01.第一篇");
        Flag dup2 = flag("盘B/01.第一篇");
        assertEquals("盘A/01.第一篇", ShareChapterPolicy.chapterDisplayName(dup1, Arrays.asList(dup1, dup2)));
    }
}
