package com.fongmi.android.tv.bean;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TmdbConfigMdblistTest {

    @Test
    public void mdblistApiKeyRoundTripsAndSanitizes() {
        TmdbConfig config = TmdbConfig.objectFrom("{\"mdblistApiKey\":\"  mdb-secret-123  \",\"omdbApiKey\":\" omdb-456 \"}");
        assertEquals("mdb-secret-123", config.getMdblistApiKey());
        assertEquals("omdb-456", config.getOmdbApiKey());
        assertFalse(config.isReady());

        TmdbConfig reparsed = TmdbConfig.objectFrom(config.toJson());
        assertEquals("mdb-secret-123", reparsed.getMdblistApiKey());
        assertEquals("omdb-456", reparsed.getOmdbApiKey());
        assertFalse(reparsed.isReady());
    }

    @Test
    public void acceptsLegacyMdblistKeyAliasAndSerializesCanonicalName() {
        TmdbConfig config = TmdbConfig.objectFrom("{\"mdblistKey\":\"  alias-key-789  \"}");
        assertEquals("alias-key-789", config.getMdblistApiKey());
        String json = config.toJson();
        assertTrue(json.contains("\"mdblistApiKey\":\"alias-key-789\""));
        assertEquals("alias-key-789", TmdbConfig.objectFrom(json).getMdblistApiKey());
    }

    @Test
    public void emptyOrMissingMdblistApiKeyNormalizesToEmptyString() {
        assertEquals("", TmdbConfig.objectFrom("").getMdblistApiKey());
        assertEquals("", TmdbConfig.objectFrom("{\"mdblistApiKey\":\"   \"}").getMdblistApiKey());
    }

    @Test
    public void copyPreservesMdblistApiKeyAlongsideTmdbCredentials() {
        TmdbConfig config = TmdbConfig.objectFrom("{\"apiKey\":\"tmdb-key\",\"omdbApiKey\":\"omdb-key\",\"mdblistApiKey\":\"mdb-key\"}");
        assertTrue(config.isReady());
        TmdbConfig copied = TmdbConfig.objectFrom(config.toJson());
        assertEquals("tmdb-key", copied.getApiKey());
        assertEquals("omdb-key", copied.getOmdbApiKey());
        assertEquals("mdb-key", copied.getMdblistApiKey());
    }
}
