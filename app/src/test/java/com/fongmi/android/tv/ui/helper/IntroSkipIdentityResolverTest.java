package com.fongmi.android.tv.ui.helper;

import com.fongmi.android.tv.bean.TmdbConfig;
import com.fongmi.android.tv.bean.TmdbItem;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.metadata.DetailMetadata.Identity;
import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.Source;
import com.fongmi.android.tv.metadata.MetadataFieldRules;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Field;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Mode;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Origin;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Rule;
import com.fongmi.android.tv.service.IntroSkipSourceRules;
import com.fongmi.android.tv.service.IntroSkipSourceRules.Provider;
import com.google.gson.JsonObject;

import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class IntroSkipIdentityResolverTest {
    private static TmdbItem item(int id, String type) {
        return new TmdbItem(id, type, "title", "2020", "", "", "");
    }

    private static TmdbConfig readyConfig() {
        return TmdbConfig.objectFrom("{\"apiKey\":\"test-key\"}");
    }

    private static TmdbBundle bundle(TmdbItem item, String imdbId) {
        JsonObject detail = new JsonObject();
        if (imdbId != null) {
            JsonObject ext = new JsonObject();
            ext.addProperty("imdb_id", imdbId);
            detail.add("external_ids", ext);
        }
        return new TmdbBundle(item, detail, List.of(), List.of(), List.of(), List.of(),
                List.of(), Map.of(), Map.of(), Map.of(), Map.of());
    }

    @Test public void resolvePrefersManualIdentityThenEmbeddedThenCachedAuto() {
        assertEquals(4, IntroSkipIdentityResolver.choose(null, null, null, item(4, "tv"), item(5, "movie")).getTmdbId());
        assertEquals(3, IntroSkipIdentityResolver.choose(null, null, item(3, "movie"), item(4, "tv"), item(5, "movie")).getTmdbId());
        assertEquals(2, IntroSkipIdentityResolver.choose(null, item(2, "tv"), item(3, "movie"), item(4, "tv"), item(5, "movie")).getTmdbId());
        assertEquals(1, IntroSkipIdentityResolver.choose(item(1, "tv"), item(2, "tv"), item(3, "tv"), item(4, "tv"), item(5, "tv")).getTmdbId());
    }

    @Test public void rejectInvalidIdentityAndUseNextValidSource() {
        TmdbItem result = IntroSkipIdentityResolver.choose(item(0, "tv"), item(17, "book"), null, item(4, "tv"), null);
        assertEquals(4, result.getTmdbId());
        assertEquals("tv", result.getMediaType());
    }

    @Test public void respectProviderAndSiteConfigurationBeforeHeadlessSearch() {
        var onlyIntroDb = IntroSkipSourceRules.defaults().withGlobal(List.of(Provider.INTRO_DB));
        var off = IntroSkipSourceRules.defaults().withGlobal(List.of());
        var tmdb = IntroSkipSourceRules.defaults();
        assertTrue("TMDB identity can supply the IMDb key required by IntroDB", IntroSkipIdentityResolver.maySearchTmdb(onlyIntroDb, true, true));
        assertFalse(IntroSkipIdentityResolver.maySearchTmdb(off, true, true));
        assertFalse(IntroSkipIdentityResolver.maySearchTmdb(tmdb, false, true));
        assertFalse(IntroSkipIdentityResolver.maySearchTmdb(tmdb, true, false));
        assertTrue(IntroSkipIdentityResolver.maySearchTmdb(tmdb, true, true));
        assertTrue(IntroSkipIdentityResolver.needsImdb(onlyIntroDb));
    }

    @Test public void preserveOnlyValidTrustedImdbId() {
        assertEquals("tt1234567", IntroSkipIdentityResolver.imdbId("tt1234567"));
        assertEquals("", IntroSkipIdentityResolver.imdbId("nm1234567"));
        assertEquals("", IntroSkipIdentityResolver.imdbId(null));
    }

    @Test public void convertOnlyPinnedTmdbIdentities() {
        var tmdb = new Identity(Source.TMDB, MediaType.TV, "123");
        assertEquals(123, IntroSkipIdentityResolver.fromPinned(tmdb).getTmdbId());
        assertNull(IntroSkipIdentityResolver.fromPinned(new Identity(Source.DOUBAN, MediaType.TV, "456")));
    }

    @Test public void directModeFollowsMetadataPriorityAndStillFallsBackToConfiguredTmdb() throws Exception {
        MetadataFieldRules sourceFirst = MetadataFieldRules.defaults().withRule(Field.TITLE,
                new Rule(Mode.PRIORITY, List.of(Origin.SOURCE, Origin.TMDB)));
        AtomicInteger matcherCalls = new AtomicInteger();
        var resolver = new IntroSkipIdentityResolver(
                (vod, cfg) -> { matcherCalls.incrementAndGet(); return item(99, "tv"); },
                (it, cfg) -> "tt9999999");
        var fromSource = resolver.resolve(IntroSkipSourceRules.defaults(), sourceFirst, true, false, "zh-CN",
                readyConfig(), true, new Vod(), null, null, null, bundle(item(42, "tv"), "tt0000042"), item(77, "tv"));
        assertEquals(42, fromSource.tmdbId());
        assertEquals("tt0000042", fromSource.imdbId());
        assertEquals(0, matcherCalls.get());

        // Even when TMDB is excluded from metadata title rules, configured TMDB still supports direct mode.
        MetadataFieldRules doubanOnly = MetadataFieldRules.defaults().withRule(Field.TITLE,
                new Rule(Mode.PRIORITY, List.of(Origin.DOUBAN)));
        var fallback = resolver.resolve(IntroSkipSourceRules.defaults(), doubanOnly, true, false, "zh-CN",
                readyConfig(), true, new Vod(), null, null, null, null, null);
        assertEquals(99, fallback.tmdbId());
        assertEquals("tt9999999", fallback.imdbId());
        assertTrue(fallback.matchedInBackground());
        assertEquals(1, matcherCalls.get());
    }

    @Test public void doubanPinCanBridgeImdbIdViaWikidataWithoutFakingTmdbId() throws Exception {
        var onlyIntroDb = IntroSkipSourceRules.defaults().withGlobal(List.of(Provider.INTRO_DB));
        var resolver = new IntroSkipIdentityResolver(null, null, (id, lang) -> id.source() == Source.DOUBAN ? "tt1234567" : "");
        var pinnedDouban = new Identity(Source.DOUBAN, MediaType.TV, "26363254");
        var result = resolver.resolve(onlyIntroDb, MetadataFieldRules.defaults(), true, true, "zh-CN",
                new TmdbConfig(), false, new Vod(), null, null, pinnedDouban, null, null);
        assertEquals(0, result.tmdbId());
        assertEquals("tt1234567", result.imdbId());
        assertEquals("tv", result.mediaType());
        assertTrue(result.hasLookupKey());
    }

    @Test public void playersWireDirectIdentitySeasonFallbackAndSourceRefresh() throws Exception {
        java.nio.file.Path root = java.nio.file.Files.isDirectory(java.nio.file.Path.of("src"))
                ? java.nio.file.Path.of("src") : java.nio.file.Path.of("app/src");
        for (String flavor : new String[]{"mobile", "leanback"}) {
            String source = java.nio.file.Files.readString(root.resolve(flavor + "/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"));
            assertTrue(flavor, source.contains("IntroSkipIdentityResolver.createDefault()"));
            assertTrue(flavor, source.contains("requestDirectIntroSkipIdentityIfNeeded()"));
            assertTrue(flavor, source.contains("int sourceSeason = currentSourceSeasonNumber();"));
            assertTrue(flavor, source.contains("mIntroSkipPlayback.refreshSourceRules()"));
            assertTrue(flavor, source.contains("mIntroSkipIdentity.reset();"));
        }
        String inline = java.nio.file.Files.readString(root.resolve("main/java/com/fongmi/android/tv/ui/activity/TmdbDetailActivity.java"));
        assertTrue(inline.contains("introSkipPlayback.refreshSourceRules()"));
    }
}
