package com.fongmi.android.tv.ui.helper;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.TmdbConfig;
import com.fongmi.android.tv.bean.TmdbItem;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.service.TmdbService;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CancellationException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class TmdbMatcherTest {

    @Test
    public void cleanVideoName_removesPushObfuscationTokens() {
        TmdbMatcher matcher = new TmdbMatcher(null, new TmdbConfig());

        assertEquals("凡人修仙传", matcher.cleanVideoName("F 凡人#修仙传 动漫 A"));
        assertEquals("凡人修仙传", matcher.cleanVideoName("F 凡人#修仙传 动漫 B"));
    }

    @Test
    public void cleanVideoName_removesTrueColorSourceTag() {
        TmdbMatcher matcher = new TmdbMatcher(null, new TmdbConfig());

        assertEquals("云秀行", matcher.cleanVideoName("云秀行（真彩） 4K HDR"));
    }

    @Test
    public void searchAndMatch_acceptsContainedFranchiseTitleWhenYearMatches() {
        List<TmdbItem> results = List.of(
                item(1, "movie", "纳尼亚传奇：狮子、女巫和魔衣橱", "2005")
        );
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher matcher = new TmdbMatcher(new FakeTmdbService(results), config, () -> false);

        TmdbItem match = matcher.searchAndMatch("纳尼亚传奇", "movie", 2005);

        assertNotNull(match);
        assertEquals(1, match.getTmdbId());
    }

    @Test
    public void searchAndMatch_rejectsContainedFranchiseTitleWhenYearDiffers() {
        List<TmdbItem> results = List.of(
                item(1, "movie", "纳尼亚传奇：凯斯宾王子", "2008")
        );
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher matcher = new TmdbMatcher(new FakeTmdbService(results), config, () -> false);

        assertNull(matcher.searchAndMatch("纳尼亚传奇", "movie", 2005));
    }

    @Test
    public void searchAndMatch_respectsExplicitMediaType() {
        List<TmdbItem> results = List.of(
                item(1, "movie", "同名作品", "2024"),
                item(2, "tv", "同名作品", "2024")
        );
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher matcher = new TmdbMatcher(new FakeTmdbService(results), config, () -> false);

        TmdbItem tv = matcher.searchAndMatch("同名作品", "tv", 2024);
        TmdbItem movie = matcher.searchAndMatch("同名作品", "movie", 2024);

        assertNotNull(tv);
        assertNotNull(movie);
        assertEquals("tv", tv.getMediaType());
        assertEquals("movie", movie.getMediaType());
    }

    @Test
    public void searchAndMatchRethrowsAuthenticationFailures() {
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"invalid\"}");
        TmdbMatcher matcher = new TmdbMatcher(new AuthFailureTmdbService(), config, () -> false);

        assertThrows(TmdbService.AuthException.class, () -> matcher.searchAndMatch("test title"));
    }

    @Test
    public void sortSearchResults_ordersExactTitleMatchFirst() {
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher matcher = new TmdbMatcher(null, config, () -> false);
        List<TmdbItem> results = new ArrayList<>(List.of(
                item(1, "tv", "后宫露营!", "2022"),
                item(2, "tv", "甄嬛传", "2011"),
                item(3, "tv", "宫", "2011")
        ));

        matcher.sortSearchResults(results, "宫");

        assertEquals(3, results.get(0).getTmdbId());
        assertEquals(1, results.get(1).getTmdbId());
        assertEquals(2, results.get(2).getTmdbId());
    }

    @Test
    public void smartMatch_prefersLongRunningAnimeOverNewerLiveActionByEpisodeCount() {
        TmdbItem liveAction = item(101, "tv", "凡人修仙传", "2025", List.of(18, 10765));
        TmdbItem anime = item(202, "tv", "凡人修仙传", "2020", List.of(16, 10759));
        Map<Integer, JsonObject> details = Map.of(
                101, tvDetail("凡人修仙传", 30, "Ended", false, List.of(18, 10765), 30),
                202, tvDetail("凡人修仙传", 145, "Returning Series", true, List.of(16, 10759), 21, 55, 48, 21)
        );
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher matcher = new TmdbMatcher(new FakeTmdbService(List.of(liveAction, anime), details), config, () -> true);
        Vod vod = new FakeVod("凡人修仙传", "", "更新至第140集", "", 140);

        TmdbItem match = matcher.searchAndMatch("凡人修仙传", vod);

        assertNotNull("clear episode overflow on live-action should select the anime", match);
        assertEquals(202, match.getTmdbId());
    }

    @Test
    public void smartMatch_prefersAnimeWhenSourceTypeIndicatesAnimationEvenWithFewEpisodes() {
        TmdbItem liveAction = item(101, "tv", "凡人修仙传", "2025", List.of(18));
        TmdbItem anime = item(202, "tv", "凡人修仙传", "2020", List.of(16));
        Map<Integer, JsonObject> details = Map.of(
                101, tvDetail("凡人修仙传", 30, "Ended", false, List.of(18), 30),
                202, tvDetail("凡人修仙传", 145, "Returning Series", true, List.of(16), 145)
        );
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher matcher = new TmdbMatcher(new FakeTmdbService(List.of(liveAction, anime), details), config, () -> true);
        Vod vod = new FakeVod("凡人修仙传", "国产动漫", "更新至第3集", "", 3);

        TmdbItem match = matcher.searchAndMatch("凡人修仙传", vod);

        assertNotNull("explicit anime category should select animation entry", match);
        assertEquals(202, match.getTmdbId());
    }

    @Test
    public void smartMatch_returnsNullWhenLiveActionAndAnimeHaveAmbiguousEarlyOrCloseCounts() {
        TmdbItem liveAction = item(101, "tv", "同名作品", "2025", List.of(18));
        TmdbItem anime = item(202, "tv", "同名作品", "2024", List.of(16));
        Map<Integer, JsonObject> details = Map.of(
                101, tvDetail("同名作品", 24, "Ended", false, List.of(18), 24),
                202, tvDetail("同名作品", 26, "Ended", false, List.of(16), 26)
        );
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher matcher = new TmdbMatcher(new FakeTmdbService(List.of(liveAction, anime), details), config, () -> true);

        Vod earlyOngoing = new FakeVod("同名作品", "剧集", "更新至第6集", "", 6);
        assertNull("insufficient early ongoing count must discard rather than guess live-action",
                matcher.searchAndMatch("同名作品", earlyOngoing));

        Vod closeCount = new FakeVod("同名作品", "剧集", "", "", 25);
        assertNull("similar 24 vs 26 counts must discard rather than guess",
                matcher.searchAndMatch("同名作品", closeCount));
    }

    @Test
    public void smartMatch_recoversOngoing2020AnimeWhenSourceCarries2025Or2026UpdateYear() {
        TmdbItem liveAction = item(243224, "tv", "凡人修仙传", "2025", List.of(18, 10765));
        TmdbItem anime = item(106449, "tv", "凡人修仙传", "2020", List.of(16, 10759));
        JsonObject liveDetail = tvDetail("凡人修仙传", 30, "Ended", false, List.of(18, 10765), 30);
        liveDetail.addProperty("first_air_date", "2025-07-27");
        liveDetail.addProperty("last_air_date", "2025-08-15");
        JsonObject animeDetail = tvDetail("凡人修仙传", 204, "Returning Series", true, List.of(16, 10759), 21, 55, 48, 80);
        animeDetail.addProperty("first_air_date", "2020-07-25");
        animeDetail.addProperty("last_air_date", "2026-12-01");
        Map<Integer, JsonObject> details = Map.of(243224, liveDetail, 106449, animeDetail);
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher matcher = new TmdbMatcher(new FakeTmdbService(List.of(liveAction, anime), details), config, () -> true);

        Vod animeTagged2025 = new FakeVod("凡人修仙传", "国产动漫", "更新至第204集", "2025", 204);
        TmdbItem match2025 = matcher.searchAndMatch("凡人修仙传", animeTagged2025);
        assertNotNull(match2025);
        assertEquals(106449, match2025.getTmdbId());

        Vod animeUntagged2026 = new FakeVod("凡人修仙传", "", "更新至第204集", "2026", 204);
        TmdbItem match2026 = matcher.searchAndMatch("凡人修仙传", animeUntagged2026);
        assertNotNull(match2026);
        assertEquals(106449, match2026.getTmdbId());

        Vod liveDrama2025 = new FakeVod("凡人修仙传", "电视剧", "30集全", "2025", 30);
        TmdbItem matchLive = matcher.searchAndMatch("凡人修仙传", liveDrama2025);
        assertNotNull(matchLive);
        assertEquals(243224, matchLive.getTmdbId());
    }

    @Test
    public void strictModeDoesNotTreatUpdateYearAsPremiere() {
        TmdbItem anime = item(106449, "tv", "凡人修仙传", "2020", List.of(16));
        TmdbItem drama = item(243224, "tv", "凡人修仙传", "2025", List.of(18));
        Map<Integer, JsonObject> details = Map.of(
                106449, tvDetail("凡人修仙传", 211, "Returning Series", true, List.of(16), 211),
                243224, tvDetail("凡人修仙传", 30, "Ended", false, List.of(18), 30));
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher strict = new TmdbMatcher(new FakeTmdbService(List.of(anime, drama), details), config, () -> false);
        assertNull(strict.searchAndMatch("凡人修仙传", new FakeVod("凡人修仙传", "动漫", "更新至204话", "2025", 204)));
        assertNull(strict.searchAndMatch("凡人修仙传", new FakeVod("凡人修仙传", "动漫", "更新至204话", "2026", 204)));
    }

    @Test
    public void annualAnimationMarkerIsNotASeasonOrPartOfTheSearchTitle() {
        TmdbMatcher matcher = new TmdbMatcher(null, new TmdbConfig());
        assertEquals("凡人修仙传", matcher.cleanVideoName("凡人修仙传 年番4"));
        assertEquals("凡人修仙传", matcher.cleanVideoName("凡人修仙传年番"));
        assertEquals("年番", matcher.cleanVideoName("年番"));
        assertEquals("年番之外", matcher.cleanVideoName("年番之外"));
        Vod vod = new FakeVod("凡人修仙传 年番4", "动漫", "", "2026", 204);
        assertEquals(-1, TmdbMatchPolicy.extractSourceEpisodeEvidence("凡人修仙传", vod).getExplicitSeason());
    }

    @Test
    public void oldEndedSeriesCannotWinByGenreAloneAgainstAnIncompatibleNewerShow() {
        TmdbItem old = item(1, "tv", "同名作品", "2002", List.of(16));
        TmdbItem recent = item(2, "tv", "同名作品", "2025", List.of(18));
        Map<Integer, JsonObject> details = Map.of(
                1, tvDetail("同名作品", 30, "Ended", false, List.of(16), 30),
                2, tvDetail("同名作品", 30, "Ended", false, List.of(18), 30));
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher matcher = new TmdbMatcher(new FakeTmdbService(List.of(recent, old), details), config, () -> true);
        assertNull(matcher.searchAndMatch("同名作品", new FakeVod("同名作品", "动漫", "全30集", "2025", 30)));
    }

    @Test
    public void sameYearTieWithMissingCandidateDetailDoesNotAutoSelectSearchOrder() {
        TmdbItem first = item(51, "tv", "同名作品", "2022");
        TmdbItem second = item(52, "tv", "同名作品", "2022");
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        TmdbMatcher matcher = new TmdbMatcher(new FakeTmdbService(List.of(first, second)), config, () -> true);
        Vod vod = new FakeVod("同名作品", "剧集", "", "2022", 0);

        assertNull("missing candidate details must not promote search order", matcher.searchAndMatch("同名作品", vod));
    }

    @Test
    public void completeDetailTiesStayAmbiguousInBothModesAndSearchOrders() {
        TmdbItem first = item(51, "tv", "同名作品", "2024");
        TmdbItem second = item(52, "tv", "同名作品", "2024");
        Map<Integer, JsonObject> details = Map.of(
                51, tvDetail("同名作品", 24, "Ended", false, List.of(18), 24),
                52, tvDetail("同名作品", 24, "Ended", false, List.of(18), 24));
        for (boolean smart : List.of(false, true)) {
            for (List<TmdbItem> order : List.of(List.of(first, second), List.of(second, first))) {
                TmdbMatcher matcher = matcher(new FakeTmdbService(order, details), smart);
                assertNull(matcher.searchAndMatch("同名作品", new FakeVod("同名作品", "剧集", "全24集", "2024", 24)));
            }
        }
    }

    @Test
    public void partialDetailsCannotAwardRootOrEpisodeBonusesOverMissingCompetitor() {
        List<TmdbItem> results = List.of(item(51, "tv", "同名作品", "2024"), item(52, "tv", "同名作品", "2024"));
        for (boolean smart : List.of(false, true)) {
            for (int available : List.of(51, 52)) {
                FakeTmdbService service = new FakeTmdbService(results, Map.of(
                        available, tvDetail("同名作品", 24, "Ended", false, List.of(18), 24)));
                assertNull(matcher(service, smart).searchAndMatch("同名作品",
                        new FakeVod("同名作品", "剧集", "全24集", "2024", 24)));
            }
        }
    }

    @Test
    public void partialDetailsCannotAwardDetailOnlyAnimationBonus() {
        List<TmdbItem> results = List.of(item(51, "tv", "同名作品", "2024"), item(52, "tv", "同名作品", "2024"));
        for (boolean smart : List.of(false, true)) {
            for (int available : List.of(51, 52)) {
                FakeTmdbService service = new FakeTmdbService(results, Map.of(
                        available, tvDetail("同名作品", 24, "Ended", false, List.of(16), 24)));
                assertNull(matcher(service, smart).searchAndMatch("同名作品",
                        new FakeVod("同名作品", "动漫", "", "2024", 0)));
            }
        }
    }

    @Test
    public void allMissingDetailsStayAmbiguousWithOrWithoutYearInBothModes() {
        List<TmdbItem> results = List.of(item(51, "tv", "同名作品", "2024"), item(52, "tv", "同名作品", "2024"));
        for (boolean smart : List.of(false, true)) {
            for (String year : List.of("", "2024")) {
                FakeTmdbService service = new FakeTmdbService(results);
                service.detailFailures.put("tv:51", new IOException("unavailable"));
                service.detailFailures.put("tv:52", new IOException("unavailable"));
                assertNull(matcher(service, smart).searchAndMatch("同名作品",
                        new FakeVod("同名作品", "剧集", "全24集", year, 24)));
                assertEquals(List.of("tv:51", "tv:52"), service.detailRequests);
            }
        }
    }

    @Test
    public void partialDetailsStillRejectExplicitAnimationAndEpisodeConflicts() {
        List<TmdbItem> results = List.of(item(51, "tv", "同名作品", "2024"), item(52, "tv", "同名作品", "2024"));
        for (boolean smart : List.of(false, true)) {
            for (String type : List.of("动漫", "剧集")) {
                FakeTmdbService service = new FakeTmdbService(results, Map.of(
                        51, tvDetail("同名作品", 12, "Ended", false, List.of(18), 12)));
                TmdbItem match = matcher(service, smart).searchAndMatch("同名作品",
                        new FakeVod("同名作品", type, "全140集", "2024", 140));
                assertNotNull(match);
                assertEquals(52, match.getTmdbId());
            }
        }
    }

    @Test
    public void searchGenresCanConfirmTheOnlyCompatibleCandidateDespiteMissingDetails() {
        List<TmdbItem> results = List.of(
                item(51, "tv", "同名作品", "2024", List.of(18)),
                item(52, "tv", "同名作品", "2024", List.of(16)));
        for (boolean smart : List.of(false, true)) {
            TmdbItem match = matcher(new FakeTmdbService(results), smart).searchAndMatch("同名作品",
                    new FakeVod("同名作品", "动漫", "", "2024", 0));
            assertNotNull(match);
            assertEquals(52, match.getTmdbId());
        }
    }

    @Test
    public void knownSplitVariantIsStillRejectedWhenOtherCandidateDetailIsMissing() {
        List<TmdbItem> results = List.of(item(51, "tv", "同名作品", "2024"), item(52, "tv", "同名作品", "2024"));
        JsonObject split = tvDetail("同名作品（分季）", 24, "Ended", false, List.of(18), 24);
        for (boolean smart : List.of(false, true)) {
            TmdbItem match = matcher(new FakeTmdbService(results, Map.of(51, split)), smart).searchAndMatch("同名作品",
                    new FakeVod("同名作品", "剧集", "", "2024", 0));
            assertNotNull(match);
            assertEquals(52, match.getTmdbId());
        }
    }

    @Test
    public void explicitGenreAndEpisodeConflictsNeverWinEvenWhenEveryCandidateConflicts() {
        List<TmdbItem> results = List.of(
                item(51, "tv", "同名作品", "2024", List.of(18)),
                item(52, "tv", "同名作品", "2024", List.of(18)));
        Map<Integer, JsonObject> details = Map.of(
                51, tvDetail("同名作品", 12, "Ended", false, List.of(18), 12),
                52, tvDetail("同名作品", 12, "Canceled", false, List.of(18), 12));
        for (boolean smart : List.of(false, true)) {
            TmdbMatcher matcher = matcher(new FakeTmdbService(results, details), smart);
            assertNull(matcher.searchAndMatch("同名作品", new FakeVod("同名作品", "动漫", "", "2024", 0)));
            assertNull(matcher.searchAndMatch("同名作品", new FakeVod("同名作品", "剧集", "全140集", "2024", 140)));
        }
    }

    @Test
    public void singleNearYearAndContainedYearCandidatesMustStillPassCompatibility() {
        for (TmdbItem candidate : List.of(
                item(51, "tv", "同名作品", "2025", List.of(18)),
                item(51, "tv", "同名作品：续篇", "2024", List.of(18)))) {
            FakeTmdbService service = new FakeTmdbService(List.of(candidate), Map.of(
                    51, tvDetail(candidate.getTitle(), 12, "Ended", false, List.of(18), 12)));
            TmdbMatcher matcher = matcher(service, true);
            assertNull(matcher.searchAndMatch("同名作品", new FakeVod("同名作品", "动漫", "", "2024", 0)));
            assertNull(matcher.searchAndMatch("同名作品", new FakeVod("同名作品", "剧集", "全140集", "2024", 140)));
        }
    }

    @Test
    public void uniqueExactAndNearYearMatchesSurviveOrdinaryDetailFailure() {
        for (String year : List.of("2024", "2025")) {
            FakeTmdbService service = new FakeTmdbService(List.of(item(51, "tv", "同名作品", year)));
            service.detailFailures.put("tv:51", new IOException("detail unavailable"));
            TmdbItem match = matcher(service, true).searchAndMatch("同名作品",
                    new FakeVod("同名作品", "剧集", "", "2024", 0));
            assertNotNull(match);
            assertEquals(51, match.getTmdbId());
            assertEquals(List.of("tv:51"), service.detailRequests);
        }
    }

    @Test
    public void unknownSeasonYearMustNotPromoteAUniqueKnownCandidate() {
        for (boolean smart : List.of(false, true)) {
            for (int count : List.of(2, 7)) {
                List<TmdbItem> items = new ArrayList<>();
                Map<Integer, JsonObject> details = new HashMap<>();
                for (int id = 1; id <= count; id++) {
                    items.add(item(id, "tv", "同名作品", "2020"));
                    JsonObject detail = tvDetail("同名作品", 48, "Ended", false, List.of(18), 24, 24);
                    detail.getAsJsonArray("seasons").get(1).getAsJsonObject()
                            .addProperty("air_date", id == 1 || id == count ? "2024-01-01" : "2022-01-01");
                    details.put(id, detail);
                }
                FakeTmdbService service = new FakeTmdbService(items, details);
                if (count == 2) service.detailFailures.put("tv:2", new IOException("unavailable"));
                assertNull(matcher(service, smart).searchAndMatch("同名作品 第二季",
                        new FakeVod("同名作品 第二季", "剧集", "全24集", "2024", 24)));
                assertEquals(Math.min(6, count), service.detailRequests.size());
            }
        }
    }

    @Test
    public void explicitSeasonYearUsesOnlyOneLightweightDetailRequest() {
        JsonObject detail = tvDetail("同名作品", 48, "Ended", false, List.of(18), 24, 24);
        detail.getAsJsonArray("seasons").get(1).getAsJsonObject().addProperty("air_date", "2024-01-01");
        FakeTmdbService service = new FakeTmdbService(List.of(item(51, "tv", "同名作品", "2020")), Map.of(51, detail));
        TmdbItem match = matcher(service, false).searchAndMatch("同名作品 第二季",
                new FakeVod("同名作品 第二季", "剧集", "全24集", "2024", 24));
        assertNotNull(match);
        assertEquals(51, match.getTmdbId());
        assertEquals(List.of("tv:51"), service.detailRequests);
    }

    @Test
    public void exactAndOlderSeriesFallbackReuseTheSameLightweightDetails() {
        JsonObject ongoing = tvDetail("同名作品", 140, "Returning Series", true, List.of(16), 140);
        ongoing.addProperty("last_air_date", "2025-12-01");
        FakeTmdbService service = new FakeTmdbService(List.of(
                item(51, "tv", "同名作品", "2025", List.of(18)),
                item(52, "tv", "同名作品", "2020", List.of(16))), Map.of(
                51, tvDetail("同名作品", 24, "Ended", false, List.of(18), 24), 52, ongoing));
        TmdbItem match = matcher(service, true).searchAndMatch("同名作品",
                new FakeVod("同名作品", "动漫", "更新至140集", "2025", 140));
        assertNotNull(match);
        assertEquals(52, match.getTmdbId());
        assertEquals(List.of("tv:51", "tv:52"), service.detailRequests);
    }

    @Test
    public void olderOngoingSeriesIsStillRecalledAfterMultipleNewerConflicts() {
        JsonObject ongoing = tvDetail("同名作品", 140, "Returning Series", true, List.of(16), 140);
        ongoing.addProperty("last_air_date", "2025-12-01");
        FakeTmdbService service = new FakeTmdbService(List.of(
                item(51, "tv", "同名作品", "2025", List.of(18)),
                item(52, "tv", "同名作品", "2025", List.of(18)),
                item(53, "tv", "同名作品", "2020", List.of(16))), Map.of(
                51, tvDetail("同名作品", 24, "Ended", false, List.of(18), 24),
                52, tvDetail("同名作品", 24, "Ended", false, List.of(18), 24), 53, ongoing));
        TmdbItem match = matcher(service, true).searchAndMatch("同名作品",
                new FakeVod("同名作品", "动漫", "更新至140集", "2025", 140));
        assertNotNull(match);
        assertEquals(53, match.getTmdbId());
        assertEquals(List.of("tv:51", "tv:52", "tv:53"), service.detailRequests);
    }

    @Test
    public void currentYearTieDoesNotPromoteAnOlderOngoingSeries() {
        JsonObject ongoing = tvDetail("同名作品", 140, "Returning Series", true, List.of(16), 140);
        ongoing.addProperty("last_air_date", "2025-12-01");
        FakeTmdbService service = new FakeTmdbService(List.of(
                item(51, "tv", "同名作品", "2025", List.of(16)),
                item(52, "tv", "同名作品", "2025", List.of(16)),
                item(53, "tv", "同名作品", "2020", List.of(16))), Map.of(
                51, ongoing, 52, ongoing, 53, ongoing));
        assertNull(matcher(service, true).searchAndMatch("同名作品",
                new FakeVod("同名作品", "动漫", "更新至140集", "2025", 140)));
        assertEquals(List.of("tv:51", "tv:52"), service.detailRequests);
    }

    @Test
    public void containedYearTiesNeverSelectTheFirstSearchResult() {
        TmdbItem first = item(51, "tv", "同名作品：续篇", "2024");
        TmdbItem second = item(52, "tv", "同名作品：续篇", "2024");
        Map<Integer, JsonObject> details = Map.of(
                51, tvDetail("同名作品：续篇", 24, "Ended", false, List.of(18), 24),
                52, tvDetail("同名作品：续篇", 24, "Ended", false, List.of(18), 24));
        for (boolean smart : List.of(false, true)) {
            for (Map<Integer, JsonObject> available : List.of(Map.<Integer, JsonObject>of(), details)) {
                for (List<TmdbItem> order : List.of(List.of(first, second), List.of(second, first))) {
                    FakeTmdbService service = new FakeTmdbService(order, available);
                    assertNull(matcher(service, smart).searchAndMatch("同名作品",
                            new FakeVod("同名作品", "剧集", "全24集", "2024", 24)));
                }
            }
        }
    }

    @Test
    public void seasonYearAndSplitYearShareSixIdentityBudgetIncludingFailures() {
        List<TmdbItem> original = new ArrayList<>();
        List<TmdbItem> split = new ArrayList<>();
        Map<Integer, JsonObject> details = new HashMap<>();
        for (int id = 1; id <= 7; id++) {
            original.add(item(id, "tv", "同名作品 2024", "2020"));
            split.add(item(id, "tv", "同名作品", "2024"));
            details.put(id, tvDetail("同名作品", 48, "Ended", false, List.of(18), 24, 24));
        }
        FakeTmdbService service = new FakeTmdbService(original, details);
        service.resultsByQuery.put("同名作品", split);
        service.detailFailures.put("tv:1", new IOException("first detail failed"));
        assertNull(matcher(service, true).searchAndMatch("同名作品 2024",
                new FakeVod("同名作品 第二季", "剧集", "", "2024", 0)));
        assertEquals(List.of("同名作品 2024", "同名作品"), service.searchQueries);
        assertEquals(List.of("tv:1", "tv:2", "tv:3", "tv:4", "tv:5", "tv:6"), service.detailRequests);
    }

    @Test
    public void detailIdentityIncludesMediaTypeAndCacheDoesNotOutliveOneMatchRequest() {
        FakeTmdbService service = new FakeTmdbService(List.of(
                item(51, "tv", "同名作品", "2024"),
                item(51, "TV", "同名作品", "2024"),
                item(51, "movie", "同名作品", "2024")));
        TmdbMatcher matcher = matcher(service, false);
        assertNull(matcher.searchAndMatch("同名作品", "", 2024));
        assertEquals(List.of("tv:51", "movie:51"), service.detailRequests);
        assertNull(matcher.searchAndMatch("同名作品", "", 2024));
        assertEquals(List.of("tv:51", "movie:51", "tv:51", "movie:51"), service.detailRequests);
    }

    @Test
    public void detailAuthCancellationAndInterruptionEscapeEveryMatchingPath() {
        List<List<TmdbItem>> paths = List.of(
                List.of(item(51, "tv", "同名作品", "2024")),
                List.of(item(51, "tv", "同名作品", "2020")),
                List.of(item(51, "tv", "同名作品", "2024"), item(52, "tv", "同名作品", "2024")),
                List.of(item(51, "tv", "同名作品", "2025")),
                List.of(item(51, "tv", "同名作品：续篇", "2024")));
        for (int path = 0; path < paths.size(); path++) {
            for (Exception failure : List.of(new TmdbService.AuthException(401, "auth"),
                    new CancellationException("cancel"), new InterruptedException("interrupt"))) {
                FakeTmdbService service = new FakeTmdbService(paths.get(path));
                service.detailFailures.put("tv:51", failure);
                Vod vod = new FakeVod(path == 1 ? "同名作品 第二季" : "同名作品", "剧集", "", "2024", 0);
                assertAbortPreserved(failure, () -> matcher(service, true).searchAndMatch("同名作品", vod));
                assertEquals(List.of("tv:51"), service.detailRequests);
            }
        }
    }

    @Test
    public void searchAuthCancellationAndInterruptionRemainAbortSignals() {
        for (Exception failure : List.of(new TmdbService.AuthException(401, "auth"),
                new CancellationException("cancel"), new InterruptedException("interrupt"))) {
            FakeTmdbService service = new FakeTmdbService(List.of());
            service.searchFailure = failure;
            assertAbortPreserved(failure, () -> matcher(service, true).searchAndMatch("同名作品"));
        }
    }

    @Test
    public void interruptedThreadCannotContinueAfterSuccessfulOrFailedDetail() {
        for (boolean failed : List.of(false, true)) {
            FakeTmdbService service = new FakeTmdbService(List.of(item(51, "tv", "同名作品", "2024")));
            service.interruptDuringDetail = true;
            if (failed) service.detailFailures.put("tv:51", new IOException("interrupted transport"));
            try {
                assertThrows(CancellationException.class, () -> matcher(service, true).searchAndMatch("同名作品"));
                assertTrue(Thread.currentThread().isInterrupted());
                assertEquals(List.of("tv:51"), service.detailRequests);
            } finally {
                Thread.interrupted();
            }
        }
    }

    @Test
    public void preInterruptedRequestDoesNotStartAnySearch() {
        FakeTmdbService service = new FakeTmdbService(List.of(item(51, "tv", "同名作品", "2024")));
        try {
            Thread.currentThread().interrupt();
            assertThrows(CancellationException.class, () -> matcher(service, true).searchAndMatch("同名作品"));
            assertTrue(Thread.currentThread().isInterrupted());
            assertTrue(service.searchQueries.isEmpty());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    public void packageMatchOverloadSharesSuccessfulDetailsAcrossTitles() {
        FakeTmdbService service = new FakeTmdbService(List.of(), Map.of(
                51, tvDetail("作品甲", 24, "Ended", false, List.of(18), 24)));
        service.resultsByQuery.put("作品甲", List.of(item(51, "tv", "作品甲", "2024")));
        service.resultsByQuery.put("作品乙", List.of(item(51, "tv", "作品乙", "2024")));
        TmdbMatcher matcher = matcher(service, false);
        Map<String, JsonObject> cache = new HashMap<>();

        TmdbItem first = matcher.searchAndMatch("作品甲", new FakeVod("作品甲", "剧集", "", "2024", 0), cache);
        TmdbItem second = matcher.searchAndMatch("作品乙", new FakeVod("作品乙", "剧集", "", "2024", 0), cache);

        assertNotNull(first);
        assertNotNull(second);
        assertEquals(51, first.getTmdbId());
        assertEquals(51, second.getTmdbId());
        assertEquals(List.of("tv:51"), service.detailRequests);
        assertEquals(1, cache.size());
    }

    @Test
    public void packageMatchOverloadSharesFailedDetailsAcrossTitles() {
        FakeTmdbService service = new FakeTmdbService(List.of());
        service.resultsByQuery.put("作品甲", List.of(item(52, "tv", "作品甲", "2024")));
        service.resultsByQuery.put("作品乙", List.of(item(52, "tv", "作品乙", "2024")));
        service.detailFailures.put("tv:52", new IOException("detail unavailable"));
        TmdbMatcher matcher = matcher(service, false);
        Map<String, JsonObject> cache = new HashMap<>();

        assertNotNull(matcher.searchAndMatch("作品甲", new FakeVod("作品甲", "剧集", "", "2024", 0), cache));
        assertNotNull(matcher.searchAndMatch("作品乙", new FakeVod("作品乙", "剧集", "", "2024", 0), cache));
        assertEquals(List.of("tv:52"), service.detailRequests);
        assertEquals(1, cache.size());
        assertTrue(cache.containsKey("tv:52"));
    }

    @Test
    public void packageMatchOverloadSharesSixIdentityBudgetAcrossTitles() {
        FakeTmdbService service = new FakeTmdbService(List.of());
        service.detailFailures.put("tv:2", new IOException("failed details still consume the shared budget"));
        Map<String, JsonObject> cache = new HashMap<>();
        TmdbMatcher matcher = matcher(service, false);
        for (int id = 1; id <= 7; id++) {
            String title = "作品" + id;
            service.resultsByQuery.put(title, List.of(item(id, "tv", title, "2024")));
            service.details.put(id, tvDetail(title, 24, "Ended", false, List.of(18), 24));
            assertNotNull(matcher.searchAndMatch(title, new FakeVod(title, "剧集", "", "2024", 0), cache));
        }

        assertEquals(List.of("tv:1", "tv:2", "tv:3", "tv:4", "tv:5", "tv:6"), service.detailRequests);
        assertEquals(6, cache.size());
        assertFalse(cache.containsKey("tv:7"));
    }

    private static TmdbMatcher matcher(FakeTmdbService service, boolean smart) {
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"test\"}");
        return new TmdbMatcher(service, config, () -> smart);
    }

    private static void assertAbortPreserved(Exception failure, org.junit.function.ThrowingRunnable action) {
        try {
            if (failure instanceof InterruptedException) {
                CancellationException thrown = assertThrows(CancellationException.class, action);
                assertSame(failure, thrown.getCause());
                assertTrue(Thread.currentThread().isInterrupted());
            } else {
                assertSame(failure, assertThrows(failure.getClass(), action));
            }
        } finally {
            Thread.interrupted();
        }
    }

    private static TmdbItem item(int id, String mediaType, String title, String subtitle) {
        return item(id, mediaType, title, subtitle, new ArrayList<>());
    }

    private static TmdbItem item(int id, String mediaType, String title, String subtitle, List<Integer> genreIds) {
        return new TmdbItem(id, mediaType, title, subtitle, "", "", "", "", 8.0, "zh", "CN", genreIds);
    }

    private static JsonObject tvDetail(String name, int totalEpisodes, String status, boolean inProduction, List<Integer> genreIds, int... seasonCounts) {
        JsonObject object = new JsonObject();
        object.addProperty("name", name);
        object.addProperty("original_name", name);
        object.addProperty("number_of_episodes", totalEpisodes);
        object.addProperty("status", status);
        object.addProperty("in_production", inProduction);
        JsonArray genres = new JsonArray();
        for (int id : genreIds) {
            JsonObject g = new JsonObject();
            g.addProperty("id", id);
            g.addProperty("name", id == 16 ? "动画" : "剧情");
            genres.add(g);
        }
        object.add("genres", genres);
        JsonArray seasons = new JsonArray();
        for (int i = 0; i < seasonCounts.length; i++) {
            JsonObject s = new JsonObject();
            s.addProperty("season_number", i + 1);
            s.addProperty("episode_count", seasonCounts[i]);
            seasons.add(s);
        }
        object.add("seasons", seasons);
        return object;
    }

    private static final class FakeVod extends Vod {
        private final String name;
        private final String typeName;
        private final String remarks;
        private final String year;
        private final List<Flag> flags;

        private FakeVod(String name, String typeName, String remarks, String year, int episodeCount) {
            this.name = name;
            this.typeName = typeName;
            this.remarks = remarks;
            this.year = year;
            Flag flag = new Flag("线路1");
            for (int i = 1; i <= episodeCount; i++) {
                Episode ep = new Episode();
                ep.setName("第" + i + "集");
                flag.getEpisodes().add(ep);
            }
            this.flags = episodeCount > 0 ? List.of(flag) : List.of();
        }

        @Override public String getName() { return name; }
        @Override public String getTypeName() { return typeName; }
        @Override public String getRemarks() { return remarks; }
        @Override public String getYear() { return year; }
        @Override public List<Flag> getFlags() { return flags; }
    }

    private static final class AuthFailureTmdbService extends TmdbService {

        @Override
        public List<TmdbItem> search(String keyword, TmdbConfig config) {
            throw new TmdbService.AuthException(401, "TMDB search failed: HTTP 401");
        }
    }

    private static final class FakeTmdbService extends TmdbService {

        private final List<TmdbItem> results;
        private final Map<Integer, JsonObject> details;
        private final Map<String, List<TmdbItem>> resultsByQuery = new HashMap<>();
        private final Map<String, Exception> detailFailures = new HashMap<>();
        private final List<String> detailRequests = new ArrayList<>();
        private final List<String> searchQueries = new ArrayList<>();
        private Exception searchFailure;
        private boolean interruptDuringDetail;

        private FakeTmdbService(List<TmdbItem> results) {
            this(results, new HashMap<>());
        }

        private FakeTmdbService(List<TmdbItem> results, Map<Integer, JsonObject> details) {
            this.results = results;
            this.details = details;
        }

        @Override
        public List<TmdbItem> search(String keyword, TmdbConfig config) throws Exception {
            searchQueries.add(keyword);
            if (searchFailure != null) throw searchFailure;
            return new ArrayList<>(resultsByQuery.getOrDefault(keyword, results));
        }

        @Override
        public JsonObject detailForDisambiguation(TmdbItem item, TmdbConfig config) throws Exception {
            String key = item.getMediaType().toLowerCase(Locale.ROOT) + ":" + item.getTmdbId();
            detailRequests.add(key);
            if (interruptDuringDetail) Thread.currentThread().interrupt();
            if (detailFailures.containsKey(key)) throw detailFailures.get(key);
            return details.get(item.getTmdbId());
        }

        @Override
        public JsonObject detail(TmdbItem item, TmdbConfig config, boolean includeRelated) {
            throw new AssertionError("matching must use lightweight details");
        }
    }
}
