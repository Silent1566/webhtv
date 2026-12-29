package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.bean.TmdbVideo;
import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class MdblistMetadataParserTest {

    @Test
    public void parsesLocalizedWorkAndRatingsWithoutBindingOtherFields() {
        JsonObject json = JsonParser.parseString("""
                {"title":" 大白鲨 ", "title_en":"Jaws", "description":" 海边故事 ",
                 "poster":"https://image.tmdb.org/p.jpg", "backdrop":"http://image.tmdb.org/b.jpg",
                 "released":"1975-06-20", "year":1976, "ids":{"imdb":"tt0073195"}, "score":86,
                 "genres":["惊悚", {"name":" 冒险 "}, "惊悚", null, 123, {"name":false}],
                 "countries":["us", {"name":"US"}, "日本"], "actors":"ignored", "directors":"ignored"}
                """).getAsJsonObject();

        DetailMetadata data = MdblistMetadataParser.parse(json, MediaType.MOVIE);

        assertEquals("大白鲨", data.title());
        assertEquals("海边故事", data.overview());
        assertEquals("https://image.tmdb.org/p.jpg", data.poster());
        assertEquals("http://image.tmdb.org/b.jpg", data.backdrop());
        assertEquals(1975, data.year());
        assertEquals("惊悚 / 冒险", data.genre());
        assertEquals("US / 日本", data.region());
        assertEquals("", data.actors());
        assertEquals("", data.directors());
        assertTrue(data.photos().isEmpty());
        assertEquals(RatingSource.MDBLIST, data.rating().source());
        assertEquals(8.6, data.rating().value(), 0.001);
        assertEquals("https://www.imdb.com/title/tt0073195", data.ratingLinks().get(RatingSource.IMDB));
    }

    @Test
    public void usesEnglishAndSingularFallbacksAndDropsInvalidValues() {
        JsonObject json = JsonParser.parseString("""
                {"title":"N/A", "title_en":" Series ", "description":{}, "description_en":"Story",
                 "poster":"file:///tmp/a", "poster_en":"https://img.example/a.jpg",
                 "backdrop":"https://name:pass@img.example/b.jpg", "year":"2024",
                 "genres":null, "genre":" Drama, Action | Drama / Horror ", "country":"us, ca / US"}
                """).getAsJsonObject();
        DetailMetadata data = MdblistMetadataParser.parse(json, MediaType.TV);
        assertEquals("Series", data.title());
        assertEquals("Story", data.overview());
        assertEquals("https://img.example/a.jpg", data.poster());
        assertEquals("", data.backdrop());
        assertEquals(2024, data.year());
        assertEquals("Drama / Action / Horror", data.genre());
        assertEquals("US / CA", data.region());
        assertTrue(data.ratings().isEmpty());

        JsonObject invalid = JsonParser.parseString("""
                {"title":42, "description":" null ", "poster":"//example.com/p.jpg",
                 "backdrop":"https://img.example/%0a", "released":"unknown", "year":2024.5,
                 "genre":"N/A", "countries":[null, "", {}, "N/A"]}
                """).getAsJsonObject();
        assertEquals(DetailMetadata.EMPTY, MdblistMetadataParser.parse(invalid, MediaType.UNKNOWN));
        assertEquals(DetailMetadata.EMPTY, MdblistMetadataParser.parse(null, null));
    }

    @Test
    public void acceptsOnlySupportedYoutubeRoutesAndSafeAndroidKeys() {
        JsonObject json = new JsonObject();
        for (String url : List.of("https://youtube.com/watch?v=ab_C-9", "http://www.youtube.com/watch?x=2&v=ab_C-9",
                "https://m.youtube.com/watch?v=ab_C-9&t=12", "https://youtu.be/ab_C-9?si=token")) {
            json.addProperty("trailer", url);
            List<TmdbVideo> videos = MdblistMetadataParser.parse(json, MediaType.TV).videos();
            assertEquals(url, 1, videos.size());
            TmdbVideo video = videos.get(0);
            assertEquals("https://www.youtube.com/watch?v=ab_C-9", video.getWatchUrl());
            assertEquals(TmdbVideo.Scope.TITLE, video.getScope());
            assertEquals("Trailer", video.getType());
            assertEquals("预告片", video.getName());
        }
        for (String url : List.of("https://notyoutube.com/watch?v=a", "https://youtube.com.bad/watch?v=a",
                "https://evil@youtube.com/watch?v=a", "ftp://youtu.be/a", "https://youtu.be/a/b",
                "https://youtube.com/embed/a", "https://youtube.com/watch?x=a", "https://youtu.be/a%2Fb",
                "https://youtube.com/watch?v=a%26b", "https://youtu.be/" + "a".repeat(129))) {
            json.addProperty("trailer", url);
            assertTrue(url, MdblistMetadataParser.parse(json, MediaType.MOVIE).videos().isEmpty());
        }
    }
}
