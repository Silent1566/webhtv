package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.metadata.MetadataFieldRules.Field;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Mode;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Origin;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Rule;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class MetadataFieldRulesTest {
    @Test public void peopleAreSourceOnlyPriorityAndRoundTripOff() {
        Field people = java.util.Arrays.stream(Field.values()).filter(f -> f.name().equals("PEOPLE")).findFirst().orElse(null);
        assertNotNull("People field must be configurable", people);
        var defaults = MetadataFieldRules.defaults();
        assertEquals(List.of(Origin.TMDB, Origin.DOUBAN, Origin.BANGUMI), defaults.rule(people).order());
        assertFalse(MetadataFieldRules.supports(people, Origin.SOURCE));
        var rules = defaults.withRule(people, new Rule(Mode.AGGREGATE, List.of(Origin.SOURCE, Origin.BANGUMI, Origin.BANGUMI)));
        assertEquals(new Rule(Mode.PRIORITY, List.of(Origin.BANGUMI)), rules.rule(people));
        rules = rules.withRule(people, new Rule(Mode.AGGREGATE, List.of()));
        assertEquals(rules, MetadataFieldRules.fromJson(rules.toJson()));
        assertTrue(rules.rule(people).order().isEmpty());
    }

    @Test public void defaultsUseMdblistBeforeSiteOnlyForSupportedWorkFields() {
        var rules = MetadataFieldRules.defaults();
        var work = new Rule(Mode.PRIORITY, List.of(Origin.TMDB, Origin.DOUBAN, Origin.BANGUMI, Origin.MDBLIST, Origin.SOURCE));
        for (Field field : List.of(Field.TITLE, Field.OVERVIEW, Field.POSTER, Field.BACKDROP, Field.YEAR, Field.GENRE, Field.REGION)) {
            assertEquals(field.name(), work, rules.rule(field));
            assertTrue(field.name(), MetadataFieldRules.supports(field, Origin.MDBLIST));
        }
        var credits = new Rule(Mode.PRIORITY, List.of(Origin.TMDB, Origin.DOUBAN, Origin.BANGUMI, Origin.SOURCE));
        assertEquals(credits, rules.rule(Field.ACTORS));
        assertEquals(credits, rules.rule(Field.DIRECTORS));
        for (Field field : List.of(Field.ACTORS, Field.DIRECTORS, Field.PHOTOS, Field.PEOPLE, Field.COMMENTS)) {
            assertFalse(field.name(), MetadataFieldRules.supports(field, Origin.MDBLIST));
            assertFalse(field.name(), rules.rule(field).order().contains(Origin.MDBLIST));
        }
    }
    @Test public void defaultsKeepAggregateRatings() {
        var rules = MetadataFieldRules.defaults();
        assertEquals(Mode.AGGREGATE, rules.rule(Field.RATING).mode());
        assertEquals(List.of(Origin.TMDB, Origin.DOUBAN, Origin.BANGUMI, Origin.IMDB, Origin.ROTTEN_TOMATOES,
                Origin.ROTTEN_TOMATOES_AUDIENCE, Origin.METACRITIC, Origin.TRAKT, Origin.LETTERBOXD,
                Origin.MY_ANIME_LIST, Origin.ROGER_EBERT, Origin.MDBLIST), rules.rule(Field.RATING).order());
        assertFalse(MetadataFieldRules.supports(Field.RATING, Origin.SOURCE));
    }
    @Test public void legacyWorkRulesKeepExplicitOldDefaultsCustomOrderAndDisabledFields() {
        String json = """
                {"version":1,"rules":{
                  "TITLE":{"mode":"PRIORITY","order":["TMDB","DOUBAN","BANGUMI","SOURCE"]},
                  "POSTER":{"mode":"PRIORITY","order":["SOURCE","TMDB"]},
                  "YEAR":{"mode":"PRIORITY","order":[]}}}
                """;
        var rules = MetadataFieldRules.fromJson(json);
        assertEquals(List.of(Origin.TMDB, Origin.DOUBAN, Origin.BANGUMI, Origin.SOURCE), rules.rule(Field.TITLE).order());
        assertEquals(List.of(Origin.SOURCE, Origin.TMDB), rules.rule(Field.POSTER).order());
        assertTrue(rules.rule(Field.YEAR).order().isEmpty());
        assertTrue(rules.rule(Field.OVERVIEW).order().contains(Origin.MDBLIST));
        assertEquals(rules, MetadataFieldRules.fromJson(rules.toJson()));
    }
    @Test public void fieldOrdersAreIndependentAndImmutable() {
        var order = new ArrayList<>(List.of(Origin.BANGUMI, Origin.SOURCE));
        var original = MetadataFieldRules.defaults();
        var changed = original.withRule(Field.OVERVIEW, new Rule(Mode.PRIORITY, order));
        order.clear();
        assertEquals(List.of(Origin.BANGUMI, Origin.SOURCE), changed.rule(Field.OVERVIEW).order());
        assertEquals(original.rule(Field.TITLE), changed.rule(Field.TITLE));
        assertNotEquals(original.rule(Field.OVERVIEW), changed.rule(Field.OVERVIEW));
        assertThrows(UnsupportedOperationException.class, () -> changed.rule(Field.OVERVIEW).order().clear());
    }
    @Test public void malformedUnknownAndDuplicateRulesAreHandledWithoutWipingValidEmpty() {
        String json = "{\"version\":1,\"rules\":{\"TITLE\":{\"mode\":\"PRIORITY\",\"order\":[]},"
                + "\"OVERVIEW\":{\"mode\":\"AGGREGATE\",\"order\":[\"BANGUMI\",\"BANGUMI\",\"bad\",\"SOURCE\"]},"
                + "\"RATING\":{\"mode\":\"PRIORITY\",\"order\":[\"SOURCE\",\"DOUBAN\"]},\"unknown\":42}}";
        var rules = MetadataFieldRules.fromJson(json);
        assertTrue(rules.rule(Field.TITLE).order().isEmpty());
        assertEquals(Mode.PRIORITY, rules.rule(Field.OVERVIEW).mode());
        assertEquals(List.of(Origin.BANGUMI, Origin.SOURCE), rules.rule(Field.OVERVIEW).order());
        assertEquals(List.of(Origin.DOUBAN), rules.rule(Field.RATING).order());
        assertEquals(MetadataFieldRules.defaults(), MetadataFieldRules.fromJson("not json"));
        assertEquals(MetadataFieldRules.defaults(), MetadataFieldRules.fromJson("{\"version\":99}"));
    }
    @Test public void videosDefaultToTmdbAndPersistOnlySupportedSelectionsInEitherMode() {
        Field videos = Field.VIDEOS;
        var defaults = MetadataFieldRules.defaults();
        assertEquals(new Rule(Mode.AGGREGATE, List.of(Origin.TMDB)), defaults.rule(videos));
        assertTrue(MetadataFieldRules.supportsAggregate(videos));
        for (Origin origin : Origin.values()) {
            assertEquals(origin.name(), origin == Origin.TMDB || origin == Origin.MDBLIST, MetadataFieldRules.supports(videos, origin));
        }
        for (Mode mode : Mode.values()) {
            var selection = new Rule(mode, List.of(Origin.MDBLIST, Origin.DOUBAN, Origin.MDBLIST, Origin.TMDB, Origin.SOURCE));
            var rules = defaults.withRule(videos, selection);
            var restored = MetadataFieldRules.fromJson(rules.toJson());
            assertEquals(new Rule(mode, List.of(Origin.MDBLIST, Origin.TMDB)), restored.rule(videos));
            assertEquals(defaults.rule(Field.RATING), restored.rule(Field.RATING));
            var off = restored.withRule(videos, new Rule(mode, List.of()));
            assertEquals(new Rule(mode, List.of()), MetadataFieldRules.fromJson(off.toJson()).rule(videos));
        }
    }
    @Test public void storedRoundTripKeepsSelectionAndExplicitEmptyRule() {
        var rules = MetadataFieldRules.defaults().withRule(Field.POSTER, new Rule(Mode.PRIORITY, List.of(Origin.SOURCE)))
                .withRule(Field.RATING, new Rule(Mode.AGGREGATE, List.of()));
        assertEquals(rules, MetadataFieldRules.fromJson(rules.toJson()));
        assertEquals(Mode.PRIORITY, MetadataFieldRules.defaults().withRule(Field.TITLE,
                new Rule(Mode.AGGREGATE, List.of(Origin.SOURCE))).rule(Field.TITLE).mode());
    }
}
