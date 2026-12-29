package com.fongmi.android.tv.service;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.fongmi.android.tv.metadata.DetailMetadata;
import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.Rating;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingResult;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.Clock;
import java.util.EnumSet;

import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.junit.Assert.assertEquals;

@RunWith(AndroidJUnit4.class)
public class MdblistServiceDeviceTest {

    @Test
    public void decodesShowRatingsOnAndroidWithoutNetwork() {
        String json = """
                {"title":"两京十五日","ids":{"tmdb":333920},"ratings":[
                  {"source":"imdb","value":7.3,"score":73,"votes":125.5},
                  {"source":"metacritic","value":null,"score":null},
                  {"source":"tmdb","value":70,"score":70,"votes":9223372036854775808}]}
                """;
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> new Response.Builder()
                .request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(ResponseBody.create(json, okhttp3.MediaType.get("application/json; charset=utf-8")))
                .build()).build();
        MdblistService service = new MdblistService("https://example.invalid", client, Clock.systemUTC());

        RatingResult result = service.fetch(333920, "", MediaType.TV, "fixture");

        assertEquals(2, result.ratings().size());
        Rating imdb = result.filtered(EnumSet.of(RatingSource.IMDB)).ratings().get(0);
        Rating tmdb = result.filtered(EnumSet.of(RatingSource.TMDB)).ratings().get(0);
        assertEquals(7.3, imdb.value(), 0.001);
        assertEquals(126L, imdb.votes());
        assertEquals(7.0, tmdb.value(), 0.001);
        assertEquals(0L, tmdb.votes());
        assertEquals("https://www.themoviedb.org/tv/333920", result.links().get(RatingSource.TMDB));
    }

    @Test
    public void validatesRatingLinksOnAndroid() {
        String url = "https://www.themoviedb.org/tv/333920";
        assertEquals(url, DetailMetadata.safeRatingUrl(url));
        assertEquals("", DetailMetadata.safeRatingUrl(url + "/%252e%252e/other"));
    }
}
