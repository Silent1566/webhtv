package com.fongmi.android.tv.ui.helper;

import static org.junit.Assert.*;

import com.fongmi.android.tv.metadata.DetailMetadata;
import com.fongmi.android.tv.metadata.DetailMetadata.Rating;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.fongmi.android.tv.metadata.MetadataFieldRules;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Field;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Mode;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Origin;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Rule;

import org.junit.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class MetadataRatingPresentationTest {

    @Test public void allTwelvePlatformsHaveLabelsColorsAndBidirectionalOriginMapping() {
        assertEquals(12, RatingSource.values().length);
        for (RatingSource source : RatingSource.values()) {
            Origin origin = MetadataRatingPresentation.originOf(source);
            assertNotNull(source.name(), origin);
            assertEquals(source, MetadataRatingPresentation.ratingSourceOf(origin));
            assertTrue(source.name(), MetadataRatingPresentation.labelRes(source) != 0);
            assertFalse(source.name(), MetadataRatingPresentation.shortLabel(source).isEmpty());
            String hex = MetadataRatingPresentation.colorHex(source);
            assertTrue(source + " hex=" + hex, hex.matches("#[0-9A-Fa-f]{6}"));
            assertNotEquals(0, MetadataRatingPresentation.colorInt(source));
        }
        assertNull(MetadataRatingPresentation.ratingSourceOf(Origin.SOURCE));
    }

    @Test public void formatsNativeScalesAndOptionalVotesAcrossAllTwelvePlatforms() {
        assertEquals("8.2/10", MetadataRatingPresentation.formatValue(new Rating(RatingSource.TMDB, 8.2, 10, 1200, ""), false));
        assertEquals("6.4/10", MetadataRatingPresentation.formatValue(new Rating(RatingSource.DOUBAN, 6.4, 10, 0, ""), true));
        assertEquals("7/10", MetadataRatingPresentation.formatValue(new Rating(RatingSource.BANGUMI, 7.0, 10, 0, ""), false));
        assertEquals("8.6/10", MetadataRatingPresentation.formatValue(new Rating(RatingSource.IMDB, 8.6, 10, 1230000, ""), false));
        assertEquals("8.6/10 (1.2M)", MetadataRatingPresentation.formatValue(new Rating(RatingSource.IMDB, 8.6, 10, 1230000, ""), true));
        assertEquals("94%", MetadataRatingPresentation.formatValue(new Rating(RatingSource.ROTTEN_TOMATOES, 94, 100, 320, ""), false));
        assertEquals("89% (12.5K)", MetadataRatingPresentation.formatValue(new Rating(RatingSource.ROTTEN_TOMATOES_AUDIENCE, 89, 100, 12500, ""), true));
        assertEquals("78/100", MetadataRatingPresentation.formatValue(new Rating(RatingSource.METACRITIC, 78, 100, 0, ""), false));
        assertEquals("84%", MetadataRatingPresentation.formatValue(new Rating(RatingSource.TRAKT, 84, 100, 0, ""), false));
        assertEquals("4.1/5", MetadataRatingPresentation.formatValue(new Rating(RatingSource.LETTERBOXD, 4.1, 5, 0, ""), false));
        assertEquals("8.75/10", MetadataRatingPresentation.formatValue(new Rating(RatingSource.MY_ANIME_LIST, 8.75, 10, 0, ""), false));
        assertEquals("3.5/4", MetadataRatingPresentation.formatValue(new Rating(RatingSource.ROGER_EBERT, 3.5, 4, 0, ""), false));
        assertEquals("8.6/10", MetadataRatingPresentation.formatValue(new Rating(RatingSource.MDBLIST, 8.6, 10, 0, ""), false));
        assertEquals("8.2/10", MetadataRatingPresentation.formatValue(new Rating(RatingSource.MDBLIST, 82, 100, 0, ""), false));
        assertEquals("", MetadataRatingPresentation.formatValue(new Rating(RatingSource.TMDB, 0, 10), false));
    }

    @Test public void formatsCompactVotes() {
        assertEquals("", MetadataRatingPresentation.formatVotes(0));
        assertEquals("850", MetadataRatingPresentation.formatVotes(850));
        assertEquals("1,200", MetadataRatingPresentation.formatVotes(1200));
        assertEquals("12.5K", MetadataRatingPresentation.formatVotes(12500));
        assertEquals("150.0K", MetadataRatingPresentation.formatVotes(150000));
        assertEquals("1.2M", MetadataRatingPresentation.formatVotes(1230000));
    }

    @Test public void filtersUnsafeUrlsAndUntrustedImdbIds() {
        assertEquals("https://example.com/a", MetadataRatingPresentation.safeHttpUrl(" https://example.com/a "));
        assertEquals("http://example.com/a", MetadataRatingPresentation.safeHttpUrl("http://example.com/a"));
        assertEquals("", MetadataRatingPresentation.safeHttpUrl("javascript:alert(1)"));
        assertEquals("", MetadataRatingPresentation.safeHttpUrl("file:///etc/passwd"));
        assertEquals("", MetadataRatingPresentation.safeHttpUrl("intent://open"));
        assertEquals("", MetadataRatingPresentation.safeHttpUrl(""));
        assertTrue(MetadataRatingPresentation.isTrustedImdbId("tt1375666"));
        assertFalse(MetadataRatingPresentation.isTrustedImdbId("tt12345"));
        assertFalse(MetadataRatingPresentation.isTrustedImdbId("../tt1375666"));
    }

    @Test public void overlaySuppressesAllManagedLegacyLabelsButRetainsBoxOffice() {
        for (String managed : List.of("TMDB", "豆瓣", "Douban", "Bangumi", "IMDB", "IMDb",
                "烂番茄", "爆米花", "Metacritic", "Metascore", "Trakt", "Letterboxd", "MyAnimeList", "Roger Ebert", "MDBList")) {
            assertTrue(managed, MetadataRatingPresentation.isManagedLegacyLabel(managed));
            assertFalse(managed, MetadataRatingPresentation.allowLegacyChip(managed, true, true));
            assertFalse(managed, MetadataRatingPresentation.allowLegacyChip(managed, true, false));
        }
        assertFalse(MetadataRatingPresentation.isManagedLegacyLabel("票房"));
        assertTrue(MetadataRatingPresentation.allowLegacyChip("票房", true, true));
        assertFalse(MetadataRatingPresentation.allowLegacyChip("TMDB", false, true));
        assertFalse(MetadataRatingPresentation.allowLegacyChip("豆瓣", false, true));
        assertFalse(MetadataRatingPresentation.allowLegacyChip("Bangumi", false, true));
        MetadataFieldRules defaults = MetadataFieldRules.defaults();
        assertFalse(MetadataRatingPresentation.allowLegacyOmdbSource(RatingSource.ROTTEN_TOMATOES, false, defaults, false));
        assertFalse(MetadataRatingPresentation.allowLegacyOmdbSource(RatingSource.METACRITIC, false, defaults, false));
        assertTrue(MetadataRatingPresentation.allowLegacyOmdbSource(RatingSource.ROTTEN_TOMATOES, false, defaults, true));
    }

    @Test public void mdblistWorkFieldsNeverEnableDisabledRatingsOrLegacyChips() {
        var defaults = MetadataFieldRules.defaults();
        var workOnly = defaults.withRule(Field.RATING, new Rule(Mode.AGGREGATE, List.of()));
        assertTrue(workOnly.rule(Field.TITLE).order().contains(Origin.MDBLIST));
        assertFalse(MetadataRatingPresentation.isRatingEnabled(workOnly, true, RatingSource.MDBLIST));
        assertTrue(MetadataRatingPresentation.applyRule(List.of(new Rating(RatingSource.MDBLIST, 8, 10)), workOnly, true).isEmpty());
        assertFalse(MetadataRatingPresentation.allowLegacyChip("MDBList", false, false, workOnly, true));
        assertFalse(MetadataRatingPresentation.allowLegacyChip("MDBList", false, false, defaults, false));
        assertTrue(MetadataRatingPresentation.allowLegacyChip("MDBList", false, false, defaults, true));
    }

    @Test public void externalLinksIncludeStaticMdblistOverrideWithDirectUrlsMergePopcornAndFollowOrder() {
        Map<RatingSource, String> ratingLinks = new EnumMap<>(RatingSource.class);
        ratingLinks.put(RatingSource.ROTTEN_TOMATOES_AUDIENCE, "https://www.rottentomatoes.com/m/inception");
        ratingLinks.put(RatingSource.LETTERBOXD, "https://letterboxd.com/film/inception/");
        ratingLinks.put(RatingSource.TRAKT, "javascript:alert(1)");
        ratingLinks.put(RatingSource.MY_ANIME_LIST, "https://myanimelist.net/anime/1");
        DetailMetadata metadata = new DetailMetadata(
                "盗梦空间", "", "", "", 2010, "科幻", "US", "", "", null,
                List.of(
                        new Rating(RatingSource.LETTERBOXD, 4.2, 5, 0, "https://letterboxd.com/film/inception/"),
                        new Rating(RatingSource.ROTTEN_TOMATOES, 87, 100, 0, ""),
                        new Rating(RatingSource.ROTTEN_TOMATOES_AUDIENCE, 91, 100, 0, "https://www.rottentomatoes.com/m/inception"),
                        new Rating(RatingSource.IMDB, 8.8, 10, 0, ""),
                        new Rating(RatingSource.MDBLIST, 85, 100, 0, "https://mdblist.com/movie/tt1375666")
                ),
                List.of(),
                ratingLinks
        );
        List<Origin> customOrder = List.of(Origin.LETTERBOXD, Origin.IMDB, Origin.ROTTEN_TOMATOES, Origin.MDBLIST, Origin.TMDB);
        List<MetadataRatingPresentation.ExternalLink> links = MetadataRatingPresentation.buildExternalLinks(
                27205, "movie", "tt1375666", "盗梦空间", "Inception", metadata, customOrder, Map.of());

        assertEquals(RatingSource.LETTERBOXD, links.get(0).source());
        assertEquals("https://letterboxd.com/film/inception/", links.get(0).url());
        assertEquals("4.2/5", links.get(0).ratingText());

        assertEquals(RatingSource.IMDB, links.get(1).source());
        assertEquals("https://www.imdb.com/title/tt1375666", links.get(1).url());
        assertEquals("8.8/10", links.get(1).ratingText());

        assertEquals(RatingSource.ROTTEN_TOMATOES, links.get(2).source());
        assertEquals("https://www.rottentomatoes.com/m/inception", links.get(2).url());
        assertEquals("87%", links.get(2).ratingText());

        assertEquals(RatingSource.MDBLIST, links.get(3).source());
        assertEquals("https://mdblist.com/movie/tt1375666", links.get(3).url());

        assertEquals(RatingSource.TMDB, links.get(4).source());
        assertTrue(links.stream().noneMatch(l -> l.source() == RatingSource.ROTTEN_TOMATOES_AUDIENCE));
        assertTrue(links.stream().noneMatch(l -> l.source() == RatingSource.TRAKT));
        assertTrue(links.stream().anyMatch(l -> l.source() == RatingSource.MY_ANIME_LIST
                && "https://myanimelist.net/anime/1".equals(l.url())));
    }

    @Test public void externalLinksPreserveKeylessFallbackOrder() {
        List<MetadataRatingPresentation.ExternalLink> links = MetadataRatingPresentation.buildExternalLinks(
                0, "movie", "", "无钥匙电影", "无钥匙电影", null,
                MetadataFieldRules.defaults().rule(MetadataFieldRules.Field.RATING).order(), Map.of());
        assertEquals(List.of("豆瓣", "烂番茄", "Metacritic"),
                links.stream().map(MetadataRatingPresentation.ExternalLink::label).toList());
    }
}
