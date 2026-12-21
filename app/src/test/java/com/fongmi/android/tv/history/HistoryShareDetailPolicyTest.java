package com.fongmi.android.tv.history;

import com.fongmi.android.tv.bean.TmdbItem;
import com.fongmi.android.tv.bean.Vod;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class HistoryShareDetailPolicyTest {

    private static Vod vod(String id, String name, String year, boolean folder) {
        Vod v = new Vod() {
            @Override
            public boolean isFolder() {
                return folder;
            }
        };
        v.setId(id);
        v.setName(name);
        v.setYear(year);
        return v;
    }

    private static TmdbItem tmdb(String title, String year) {
        return new TmdbItem(100, "tv", title, year, "", "", "", "", 8.0, "zh", "CN");
    }

    @Test
    public void matchesWorkAcceptsNormalizedTitleAndMatchingYear() {
        Vod response = vod("id-1", "凡人修仙传 (2020)", "2020", false);
        assertTrue(HistoryShareDetailPolicy.matchesWork(response, "凡人修仙传", "2020", tmdb("凡人修仙传", "2020")));
        assertEquals(2, HistoryShareDetailPolicy.workRank(response, "凡人修仙传", "2020", tmdb("凡人修仙传", "2020")));
    }

    @Test
    public void matchesWorkRejectsRedirectedDifferentTitleOrConflictingYear() {
        Vod wrongWork = vod("id-2", "斗破苍穹", "2020", false);
        assertFalse(HistoryShareDetailPolicy.matchesWork(wrongWork, "凡人修仙传", "2020", tmdb("凡人修仙传", "2020")));

        Vod wrongYear = vod("id-3", "凡人修仙传", "2025", false);
        assertFalse(HistoryShareDetailPolicy.matchesWork(wrongYear, "凡人修仙传", "2020", tmdb("凡人修仙传", "2020")));
    }

    @Test
    public void findUniqueDirectoryReturnsSingleHighestRankFolderOnly() {
        Vod folder1 = vod("dir-1", "凡人修仙传", "2020", true);
        Vod folder2 = vod("dir-2", "凡人修仙传", "", true);
        Vod nonFolder = vod("vod-1", "凡人修仙传", "2020", false);
        Vod found = HistoryShareDetailPolicy.findUniqueDirectory(Arrays.asList(folder2, nonFolder, folder1), "凡人修仙传", "2020", tmdb("凡人修仙传", "2020"));
        assertNotNull(found);
        assertEquals("dir-1", found.getId());
    }

    @Test
    public void findUniqueDirectoryReturnsNullWhenAmbiguous() {
        Vod folder1 = vod("dir-1", "凡人修仙传", "2020", true);
        Vod folder2 = vod("dir-2", "凡人修仙传", "2020", true);
        assertNull(HistoryShareDetailPolicy.findUniqueDirectory(Arrays.asList(folder1, folder2), "凡人修仙传", "2020", tmdb("凡人修仙传", "2020")));
    }

    @Test
    public void filterRecoveredItemsDropsMismatchedEntries() {
        List<Vod> filtered = HistoryShareDetailPolicy.filterRecoveredItems(
                Arrays.asList(vod("1", "凡人修仙传", "2020", false), vod("2", "错片", "2020", false)),
                "凡人修仙传", "2020", tmdb("凡人修仙传", "2020"));
        assertEquals(1, filtered.size());
        assertEquals("1", filtered.get(0).getId());
    }
}
