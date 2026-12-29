package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.Rating;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingResult;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.Assert.*;

public class MetadataRatingParserTest {

    private static Map<RatingSource, Rating> bySource(RatingResult result) {
        Map<RatingSource, Rating> map = new EnumMap<>(RatingSource.class);
        for (Rating r : result.ratings()) map.put(r.source(), r);
        return map;
    }

    @Test
    public void parseMdblistAllTwelvePlatformsScalesVotesAndLinks() {
        String raw = "{"
                + "\"title\":\"Jaws\","
                + "\"score\":86,"
                + "\"ids\":{\"imdb\":\"tt0073195\",\"tmdb\":578,\"trakt\":457,\"mal\":5114,\"mdblist\":\"om\"},"
                + "\"urls\":{\"douban\":\"https://movie.douban.com/subject/1291546/\",\"bangumi\":\"https://bgm.tv/subject/100\"},"
                + "\"ratings\":["
                + "{\"source\":\"tmdb\",\"value\":7.7,\"score\":77,\"votes\":10240},"
                + "{\"source\":\"douban\",\"value\":8.9,\"votes\":\"12,345\"},"
                + "{\"source\":\"bangumi\",\"value\":8.4,\"votes\":980},"
                + "{\"source\":\"imdb\",\"value\":8.1,\"score\":81,\"votes\":673852},"
                + "{\"source\":\"tomatoes\",\"value\":97,\"score\":97,\"votes\":102,\"url\":\"/m/jaws\"},"
                + "{\"source\":\"popcorn\",\"value\":90,\"score\":90,\"votes\":\"250,000\"},"
                + "{\"source\":\"metacritic\",\"value\":87,\"score\":87,\"votes\":21,\"url\":\"/jaws\"},"
                + "{\"source\":\"trakt\",\"value\":78,\"score\":78,\"votes\":14033,\"url\":null},"
                + "{\"source\":\"letterboxd\",\"value\":4.1,\"score\":82,\"votes\":876082,\"url\":\"/film/jaws/\"},"
                + "{\"source\":\"myanimelist\",\"value\":8.75,\"score\":88,\"votes\":123456},"
                + "{\"source\":\"rogerebert\",\"value\":3.5,\"score\":null,\"votes\":null,\"url\":\"great-movie-jaws-1975\"}"
                + "]}";
        JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
        RatingResult result = MetadataRatingParser.parseMdblist(json, MediaType.MOVIE);
        Map<RatingSource, Rating> map = bySource(result);

        assertEquals(12, map.size());

        assertRating(map.get(RatingSource.TMDB), 7.7, 10, 10240L, "https://www.themoviedb.org/movie/578");
        assertRating(map.get(RatingSource.DOUBAN), 8.9, 10, 12345L, "https://movie.douban.com/subject/1291546/");
        assertRating(map.get(RatingSource.BANGUMI), 8.4, 10, 980L, "https://bgm.tv/subject/100");
        assertRating(map.get(RatingSource.IMDB), 8.1, 10, 673852L, "https://www.imdb.com/title/tt0073195");
        assertRating(map.get(RatingSource.ROTTEN_TOMATOES), 97.0, 100, 102L, "https://www.rottentomatoes.com/m/jaws");
        assertRating(map.get(RatingSource.ROTTEN_TOMATOES_AUDIENCE), 90.0, 100, 250000L, "https://www.rottentomatoes.com/m/jaws");
        assertRating(map.get(RatingSource.METACRITIC), 87.0, 100, 21L, "https://www.metacritic.com/movie/jaws/");
        assertRating(map.get(RatingSource.TRAKT), 78.0, 100, 14033L, "https://trakt.tv/movies/457");
        assertRating(map.get(RatingSource.LETTERBOXD), 4.1, 5, 876082L, "https://letterboxd.com/film/jaws/");
        assertRating(map.get(RatingSource.MY_ANIME_LIST), 8.75, 10, 123456L, "https://myanimelist.net/anime/5114");
        assertRating(map.get(RatingSource.ROGER_EBERT), 3.5, 4, 0L, "https://www.rogerebert.com/reviews/great-movie-jaws-1975");
        assertRating(map.get(RatingSource.MDBLIST), 8.6, 10, 0L, "https://mdblist.com/movie/tt0073195");
    }

    @Test
    public void parseMdblistAliasesScoreFallbacksLegacyLetterboxdAndTvLinks() {
        String raw = "{"
                + "\"type\":\"show\","
                + "\"score_average\":8.4,"
                + "\"ids\":{\"trakt\":1390,\"mdblist\":\"tv-slug\"},"
                + "\"ratings\":["
                + "{\"source\":\"tmdb\",\"value\":82,\"score\":82},"
                + "{\"source\":\"imdb\",\"value\":null,\"score\":83},"
                + "{\"source\":\"rottentomatoes\",\"value\":null,\"score\":95},"
                + "{\"source\":\"rotten_tomatoes_audience\",\"value\":92},"
                + "{\"source\":\"metacritic\",\"value\":null,\"score\":85,\"url\":\"/game-of-thrones\"},"
                + "{\"source\":\"trakt\",\"value\":null,\"score\":80},"
                + "{\"source\":\"letterboxd\",\"value\":8,\"score\":80},"
                + "{\"source\":\"mal\",\"value\":9.1},"
                + "{\"source\":\"roger_ebert\",\"value\":null,\"score\":87.5}"
                + "]}";
        JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
        RatingResult result = MetadataRatingParser.parseMdblist(json, MediaType.UNKNOWN);
        Map<RatingSource, Rating> map = bySource(result);

        assertEquals(8.2, map.get(RatingSource.TMDB).value(), 0.001);
        assertEquals(8.3, map.get(RatingSource.IMDB).value(), 0.001);
        assertEquals(95.0, map.get(RatingSource.ROTTEN_TOMATOES).value(), 0.001);
        assertEquals(100, map.get(RatingSource.ROTTEN_TOMATOES).scale());
        assertEquals(92.0, map.get(RatingSource.ROTTEN_TOMATOES_AUDIENCE).value(), 0.001);
        assertEquals(85.0, map.get(RatingSource.METACRITIC).value(), 0.001);
        assertEquals(80.0, map.get(RatingSource.TRAKT).value(), 0.001);
        assertEquals(4.0, map.get(RatingSource.LETTERBOXD).value(), 0.001);
        assertEquals(5, map.get(RatingSource.LETTERBOXD).scale());
        assertEquals(9.1, map.get(RatingSource.MY_ANIME_LIST).value(), 0.001);
        assertEquals(3.5, map.get(RatingSource.ROGER_EBERT).value(), 0.001);
        assertEquals(4, map.get(RatingSource.ROGER_EBERT).scale());
        assertEquals(8.4, map.get(RatingSource.MDBLIST).value(), 0.001);
        assertEquals("https://www.metacritic.com/tv/game-of-thrones/", result.links().get(RatingSource.METACRITIC));
        assertEquals("https://trakt.tv/shows/1390", result.links().get(RatingSource.TRAKT));
        assertEquals("https://mdblist.com/show/tv-slug", result.links().get(RatingSource.MDBLIST));
    }

    @Test
    public void parseMdblistItemMdblistOverridesTopLevelAndLetterboxdScoreFallback() {
        String raw = "{"
                + "\"score\":70,"
                + "\"ratings\":["
                + "{\"source\":\"mdblist\",\"value\":91},"
                + "{\"source\":\"letterboxd\",\"value\":null,\"score\":84}"
                + "]}";
        RatingResult result = MetadataRatingParser.parseMdblist(JsonParser.parseString(raw).getAsJsonObject(), MediaType.MOVIE);
        Map<RatingSource, Rating> map = bySource(result);
        assertEquals(9.1, map.get(RatingSource.MDBLIST).value(), 0.001);
        assertEquals(4.2, map.get(RatingSource.LETTERBOXD).value(), 0.001);
        assertEquals(5, map.get(RatingSource.LETTERBOXD).scale());
    }

    @Test
    public void parseMdblistRejectsBadValuesVotesUnsafeLinksAndPreservesLinkOnlyEntries() {
        String raw = "{"
                + "\"score\":0,"
                + "\"ids\":{\"trakt\":457,\"mal\":5114},"
                + "\"ratings\":["
                + "{\"source\":\"imdb\",\"value\":12.5,\"score\":125,\"votes\":true,\"url\":\"https://user:pass@www.imdb.com/title/tt0073195\"},"
                + "{\"source\":\"tomatoes\",\"value\":-5,\"votes\":{\"n\":10},\"url\":\"//evil.example/x\"},"
                + "{\"source\":\"popcorn\",\"value\":\"NaN\",\"votes\":\"Infinity\",\"url\":\"https://evil.example/m/jaws\"},"
                + "{\"source\":\"metacritic\",\"value\":null,\"votes\":-100,\"url\":\"../etc/passwd\"},"
                + "{\"source\":\"letterboxd\",\"value\":0,\"votes\":\"9999999999999999999999999\",\"url\":\"javascript:alert(1)\"},"
                + "{\"source\":\"rogerebert\",\"value\":5,\"url\":\"https://www.rogerebert.com/reviews/..%2fsecret\"},"
                + "{\"source\":\"mdblist\",\"value\":150,\"url\":\"https://mdblist.com/movie/tt0073195%0d%0a\"},"
                + "{\"source\":\"trakt\",\"value\":\"Infinity\",\"votes\":1e30}"
                + "]}";
        RatingResult result = MetadataRatingParser.parseMdblist(JsonParser.parseString(raw).getAsJsonObject(), MediaType.MOVIE);
        assertTrue("All invalid scores must be hidden", result.ratings().isEmpty());
        assertEquals(Map.of(
                RatingSource.TRAKT, "https://trakt.tv/movies/457",
                RatingSource.MY_ANIME_LIST, "https://myanimelist.net/anime/5114"
        ), result.links());

        String httpAndPort = "{\"ratings\":["
                + "{\"source\":\"tomatoes\",\"value\":90,\"url\":\"http://www.rottentomatoes.com/m/jaws\"},"
                + "{\"source\":\"imdb\",\"value\":8.0,\"url\":\"https://www.imdb.com:8443/title/tt0073195\"}"
                + "]}";
        RatingResult httpResult = MetadataRatingParser.parseMdblist(JsonParser.parseString(httpAndPort).getAsJsonObject(), MediaType.MOVIE);
        assertEquals("https://www.rottentomatoes.com/m/jaws", httpResult.links().get(RatingSource.ROTTEN_TOMATOES));
        assertFalse(httpResult.links().containsKey(RatingSource.IMDB));
    }

    @Test
    public void parseMdblistDoesNotGuessMediaSpecificLinksWhenTypeUnknownAndMissingFromPayload() {
        String raw = "{"
                + "\"ids\":{\"tmdb\":578,\"trakt\":457,\"mdblist\":\"some-slug\",\"imdb\":\"tt0073195\",\"mal\":5114},"
                + "\"ratings\":[{\"source\":\"metacritic\",\"value\":80,\"url\":\"jaws\"}]"
                + "}";
        RatingResult result = MetadataRatingParser.parseMdblist(JsonParser.parseString(raw).getAsJsonObject(), MediaType.UNKNOWN);
        assertEquals(1, result.ratings().size());
        assertFalse(result.links().containsKey(RatingSource.TMDB));
        assertFalse(result.links().containsKey(RatingSource.TRAKT));
        assertFalse(result.links().containsKey(RatingSource.MDBLIST));
        assertFalse(result.links().containsKey(RatingSource.METACRITIC));
        assertEquals("https://www.imdb.com/title/tt0073195", result.links().get(RatingSource.IMDB));
        assertEquals("https://myanimelist.net/anime/5114", result.links().get(RatingSource.MY_ANIME_LIST));
    }

    @Test
    public void parseMdblistHandlesNullEmptyAndBadVotesOnValidScore() {
        assertEquals(RatingResult.EMPTY, MetadataRatingParser.parseMdblist(null, MediaType.MOVIE));
        assertEquals(RatingResult.EMPTY, MetadataRatingParser.parseMdblist(new JsonObject(), MediaType.MOVIE));
        String raw = "{\"ratings\":[{\"source\":\"imdb\",\"value\":8.0,\"votes\":true},"
                + "{\"source\":\"tomatoes\",\"value\":90,\"votes\":{\"v\":1}},"
                + "{\"source\":\"metacritic\",\"value\":80,\"votes\":-5},"
                + "{\"source\":\"trakt\",\"value\":75,\"votes\":\"999999999999999999999999\"}]}";
        RatingResult result = MetadataRatingParser.parseMdblist(JsonParser.parseString(raw).getAsJsonObject(), MediaType.MOVIE);
        assertEquals(4, result.ratings().size());
        for (Rating r : result.ratings()) assertEquals(0L, r.votes());
    }

    @Test
    public void parseOmdbExtractsImdbRottenTomatoesMetacriticVotesAndLink() {
        String raw = "{"
                + "\"Response\":\"True\","
                + "\"imdbID\":\"tt1375666\","
                + "\"imdbRating\":\"8.8\","
                + "\"imdbVotes\":\"2,500,000\","
                + "\"Metascore\":\"74\","
                + "\"Ratings\":["
                + "{\"Source\":\"Internet Movie Database\",\"Value\":\"8.8/10\"},"
                + "{\"Source\":\"Rotten Tomatoes\",\"Value\":\"87%\"},"
                + "{\"Source\":\"Metacritic\",\"Value\":\"75/100\"}"
                + "]}";
        RatingResult result = MetadataRatingParser.parseOmdb(JsonParser.parseString(raw).getAsJsonObject());
        Map<RatingSource, Rating> map = bySource(result);
        assertEquals(3, map.size());
        assertRating(map.get(RatingSource.IMDB), 8.8, 10, 2500000L, "https://www.imdb.com/title/tt1375666");
        assertRating(map.get(RatingSource.ROTTEN_TOMATOES), 87.0, 100, 0L, "");
        assertRating(map.get(RatingSource.METACRITIC), 75.0, 100, 0L, "");
    }

    @Test
    public void parseOmdbHandlesFallbacksAndRejectsFalseOrInvalidValues() {
        assertEquals(RatingResult.EMPTY, MetadataRatingParser.parseOmdb(null));
        assertEquals(RatingResult.EMPTY, MetadataRatingParser.parseOmdb(
                JsonParser.parseString("{\"Response\":\"False\",\"imdbRating\":\"8.5\"}").getAsJsonObject()));

        String fallbackJson = "{"
                + "\"Response\":\"True\","
                + "\"imdbID\":\"tt0111161\","
                + "\"imdbRating\":\"N/A\","
                + "\"imdbVotes\":\"N/A\","
                + "\"Metascore\":\"82\","
                + "\"Ratings\":[{\"Source\":\"Internet Movie Database\",\"Value\":\"9.3/10\"}]"
                + "}";
        RatingResult fallback = MetadataRatingParser.parseOmdb(JsonParser.parseString(fallbackJson).getAsJsonObject());
        Map<RatingSource, Rating> map = bySource(fallback);
        assertEquals(9.3, map.get(RatingSource.IMDB).value(), 0.001);
        assertEquals(0L, map.get(RatingSource.IMDB).votes());
        assertEquals(82.0, map.get(RatingSource.METACRITIC).value(), 0.001);
        assertEquals(100, map.get(RatingSource.METACRITIC).scale());

        String badJson = "{"
                + "\"Response\":\"True\","
                + "\"imdbID\":\"tt0111161\","
                + "\"imdbRating\":\"0\","
                + "\"imdbVotes\":true,"
                + "\"Metascore\":\"150\","
                + "\"Ratings\":[{\"Source\":\"Rotten Tomatoes\",\"Value\":\"120%\"},{\"Source\":\"Metacritic\",\"Value\":\"NaN/100\"}]"
                + "}";
        RatingResult bad = MetadataRatingParser.parseOmdb(JsonParser.parseString(badJson).getAsJsonObject());
        assertTrue(bad.ratings().isEmpty());
        assertEquals(Map.of(RatingSource.IMDB, "https://www.imdb.com/title/tt0111161"), bad.links());
    }

    private static void assertRating(Rating actual, double value, int scale, long votes, String url) {
        assertNotNull(actual);
        assertEquals(value, actual.value(), 0.001);
        assertEquals(scale, actual.scale());
        assertEquals(votes, actual.votes());
        assertEquals(url, actual.url());
    }
}
