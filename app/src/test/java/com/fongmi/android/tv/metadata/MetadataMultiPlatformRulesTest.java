package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.metadata.DetailMetadata.Rating;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Field;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Origin;
import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class MetadataMultiPlatformRulesTest {
    private static final List<String> ADDED = List.of("ROTTEN_TOMATOES", "ROTTEN_TOMATOES_AUDIENCE",
            "METACRITIC", "TRAKT", "LETTERBOXD", "MY_ANIME_LIST", "ROGER_EBERT", "MDBLIST");

    @Test public void defaultsPreserveMultiPlatformRatingOrderAndIdentitySources() {
        assertEquals(List.of("TMDB", "DOUBAN", "BANGUMI", "IMDB", "ROTTEN_TOMATOES",
                "ROTTEN_TOMATOES_AUDIENCE", "METACRITIC", "TRAKT", "LETTERBOXD", "MY_ANIME_LIST",
                "ROGER_EBERT", "MDBLIST"), MetadataFieldRules.defaults().rule(Field.RATING).order()
                .stream().map(Enum::name).toList());
        assertEquals(ADDED, MetadataFieldRules.MULTI_PLATFORM_RATING_SOURCES.stream().map(Enum::name).toList());
        assertEquals(3, DetailMetadata.Source.values().length);
    }

    @Test public void onlyMdblistCanSupplyWorkFieldsAmongAdditionalRatingPlatforms() {
        assertFalse(Origin.MDBLIST.isRatingOnly());
        assertTrue(MetadataFieldRules.supports(Field.RATING, Origin.MDBLIST));
        for (Origin origin : Origin.values()) {
            if (origin != Origin.IMDB && (!ADDED.contains(origin.name()) || origin == Origin.MDBLIST)) continue;
            assertTrue(origin.name(), origin.isRatingOnly());
            for (Field field : Field.values())
                assertEquals(origin + " in " + field, field == Field.RATING, MetadataFieldRules.supports(field, origin));
        }
    }

    @Test public void jsonRulesKeepUserOrderAndDropDuplicateUnsupportedPlatforms() {
        String json = "{'version':1,'rules':{'RATING':{'mode':'PRIORITY','order':['LETTERBOXD','SOURCE','TRAKT','LETTERBOXD']}}}".replace((char) 39, (char) 34);
        var rules = MetadataFieldRules.fromJson(json);
        assertEquals(List.of("LETTERBOXD", "TRAKT"), rules.rule(Field.RATING).order().stream().map(Enum::name).toList());
        assertEquals(MetadataFieldRules.Mode.PRIORITY, rules.rule(Field.RATING).mode());
        assertEquals(rules, MetadataFieldRules.fromJson(rules.toJson()));
    }

    @Test public void extendedRatingsNormalizeVotesAndRejectUnsafeExternalLinks() throws Exception {
        assertEquals("Rating must carry votes and its safe external link", 5, Rating.class.getRecordComponents().length);
        var constructor = Rating.class.getConstructor(RatingSource.class, double.class, int.class, long.class, String.class);
        var rating = constructor.newInstance(RatingSource.IMDB, 8.5, 10, -3L, "javascript:alert(1)");
        assertEquals(0L, Rating.class.getMethod("votes").invoke(rating));
        assertEquals("", Rating.class.getMethod("url").invoke(rating));
        var safe = constructor.newInstance(RatingSource.IMDB, 8.5, 10, 123L, "https://www.imdb.com/title/tt0111161/");
        assertEquals(123L, Rating.class.getMethod("votes").invoke(safe));
        assertEquals("https://www.imdb.com/title/tt0111161/", Rating.class.getMethod("url").invoke(safe));
        assertEquals(new Rating(RatingSource.IMDB, 8.5, 10),
                constructor.newInstance(RatingSource.IMDB, 8.5, 10, 0L, ""));
    }

    @Test public void metadataCarriesImmutableLinkOverridesWithoutRequiringScores() throws Exception {
        assertTrue("Link-only platforms must survive metadata delivery", Arrays.stream(DetailMetadata.class.getRecordComponents())
                .anyMatch(component -> component.getName().equals("ratingLinks")));
        var constructor = DetailMetadata.class.getConstructor(String.class, String.class, String.class, String.class, int.class,
                String.class, String.class, String.class, String.class, Rating.class, List.class, List.class, Map.class);
        var metadata = constructor.newInstance("Movie", "", "", "", 2023, "", "", "", "", null, List.of(), List.of(),
                Map.of(RatingSource.IMDB, "https://www.imdb.com/title/tt0111161/", RatingSource.TMDB, "file:///private"));
        @SuppressWarnings("unchecked") Map<RatingSource, String> links = (Map<RatingSource, String>)
                DetailMetadata.class.getMethod("ratingLinks").invoke(metadata);
        assertEquals(Map.of(RatingSource.IMDB, "https://www.imdb.com/title/tt0111161/"), links);
        assertThrows(UnsupportedOperationException.class, () -> links.clear());
    }
}
