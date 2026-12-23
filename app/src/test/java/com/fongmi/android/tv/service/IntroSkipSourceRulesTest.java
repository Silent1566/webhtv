package com.fongmi.android.tv.service;

import com.fongmi.android.tv.service.IntroSkipService.IntroSkipPlan;
import com.fongmi.android.tv.service.IntroSkipService.RawSegment;
import com.fongmi.android.tv.service.IntroSkipService.Segment.Kind;
import com.fongmi.android.tv.service.IntroSkipSourceRules.Provider;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static com.fongmi.android.tv.service.IntroSkipSourceRules.Provider.*;
import static org.junit.Assert.*;

public class IntroSkipSourceRulesTest {
    private static final IntroSkipSourceRules DEFAULT = IntroSkipSourceRules.defaults();

    private static RawSegment marker(Kind k, Provider p, long start, long end) {
        return new RawSegment(k, p.label(), k.name() + start, start, end, 0, .5, 1);
    }

    @Test public void perKindOverridesPersistAndGlobalOffHasFinalSay() {
        var rules = DEFAULT.withGlobal(List.of(TODB, INTRO_DB, THE_INTRO_DB))
                .withOrder(Kind.INTRO, List.of(THE_INTRO_DB, INTRO_DB))
                .withOrder(Kind.RECAP, List.of());
        rules = IntroSkipSourceRules.fromJson(rules.toJson());
        assertEquals(List.of(THE_INTRO_DB, INTRO_DB), rules.order(Kind.INTRO));
        assertEquals(List.of(TODB, INTRO_DB, THE_INTRO_DB), rules.order(Kind.OUTRO));
        assertEquals(List.of(TODB, THE_INTRO_DB), rules.order(Kind.PREVIEW));
        assertEquals(List.of(TODB), rules.order(Kind.INTERMISSION));
        assertTrue(rules.order(Kind.RECAP).isEmpty());
        var limited = rules.withGlobal(List.of(INTRO_DB));
        assertEquals(List.of(INTRO_DB), limited.order(Kind.INTRO));
        assertFalse(limited.uses(THE_INTRO_DB));
        assertTrue(limited.order(Kind.ADVERTISEMENT).isEmpty());
        assertEquals(rules.order(Kind.INTRO), limited.withGlobal(rules.global()).order(Kind.INTRO));
        assertEquals(rules.global(), rules.withOrder(Kind.INTRO, null).order(Kind.INTRO));
    }

    @Test public void aCorruptRuleDoesNotEraseValidOrExplicitlyEmptyRules() {
        String json = "{\"version\":1,\"rules\":{\"PREVIEW\":[\"INTRO_DB\",\"TODB\",\"TODB\",\"bad\"],\"OUTRO\":[\"bad\"],\"INTRO\":[],\"RECAP\":42}}";
        var rules = IntroSkipSourceRules.fromJson(json);
        assertEquals(List.of(TODB), rules.order(Kind.PREVIEW));
        assertEquals(DEFAULT.global(), rules.order(Kind.OUTRO));
        assertEquals(DEFAULT.global(), rules.order(Kind.RECAP));
        assertTrue(rules.order(Kind.INTRO).isEmpty());
        assertEquals(DEFAULT.global(), IntroSkipSourceRules.fromJson("{").global());
        assertFalse(IntroSkipSourceRules.fromJson(DEFAULT.withGlobal(List.of()).toJson()).anyEnabled());
    }

    @Test public void chooseOneValidSourceForEachKindIndependentOfReturnOrder() {
        var rules = DEFAULT.withOrder(Kind.INTRO, List.of(THE_INTRO_DB, INTRO_DB))
                .withOrder(Kind.OUTRO, List.of(TODB, THE_INTRO_DB)).withOrder(Kind.PREVIEW, List.of());
        var raw = new ArrayList<>(List.of(marker(Kind.INTRO, INTRO_DB, 0, 32_000),
                marker(Kind.INTRO, THE_INTRO_DB, 0, 60_000), marker(Kind.OUTRO, TODB, 205_000, 216_000),
                marker(Kind.OUTRO, THE_INTRO_DB, 224_000, 236_000), marker(Kind.PREVIEW, TODB, 242_000, 251_000)));
        for (int i = 0; i < 2; i++) {
            var plan = IntroSkipPlan.from(raw, 260_000, rules);
            assertEquals(2, plan.getAll().size());
            assertEquals(60_000, plan.getOpenings().get(0).getEndMs());
            assertEquals("TODB", plan.getEndings().get(0).getProvider());
            Collections.reverse(raw);
        }
    }

    @Test public void resolveTimeBeforeFallbackAndKeepDistinctSegmentsFromWinner() {
        var raw = List.of(marker(Kind.INTRO, INTRO_DB, 100_000, 110_000),
                marker(Kind.INTRO, THE_INTRO_DB, 0, 10_000), marker(Kind.INTRO, THE_INTRO_DB, 30_000, 40_000));
        assertEquals(2, IntroSkipPlan.from(raw, 90_000, DEFAULT).getOpenings().size());
        assertTrue(IntroSkipPlan.from(raw, 90_000, DEFAULT.withGlobal(List.of(INTRO_DB))).isEmpty());
    }

    @Test public void lookupEligibilityAndRawCacheRespectSourceSelectionButNotSorting() {
        var q = new IntroSkipService.Query(123, "tt1234567", "tv", 2, 3, 0);
        var reversed = DEFAULT.withGlobal(List.of(TODB, THE_INTRO_DB, INTRO_DB));
        assertEquals(q.rawCacheKey(DEFAULT), q.rawCacheKey(reversed));
        assertNotEquals(q.rawCacheKey(DEFAULT), q.rawCacheKey(DEFAULT.withGlobal(List.of(TODB))));
        assertEquals(List.of(TODB, THE_INTRO_DB, INTRO_DB), q.providers(reversed));
        assertTrue(q.providers(DEFAULT.withGlobal(List.of())).isEmpty());
        assertEquals(List.of(THE_INTRO_DB, TODB), new IntroSkipService.Query(7, "", "movie", 0, 0, 1).providers(DEFAULT));
        assertEquals(List.of(INTRO_DB), new IntroSkipService.Query(0, "tt123", "tv", 1, 1, 1).providers(DEFAULT));
    }
}
