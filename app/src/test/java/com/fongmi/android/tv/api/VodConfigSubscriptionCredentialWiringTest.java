package com.fongmi.android.tv.api;

import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VodConfigSubscriptionCredentialWiringTest {

    @Test
    public void subscriptionConfigRootIsTheOnlyCredentialSource() throws Exception {
        String config = Files.readString(Path.of("src/main/java/com/fongmi/android/tv/api/config/VodConfig.java"));
        String site = Files.readString(Path.of("src/main/java/com/fongmi/android/tv/api/SiteApi.java"));
        int fetch = config.indexOf("private RemoteConfig fetchRemoteJsonWithTag(");
        int ingress = config.indexOf("TmdbSourceCredentialIngress.extractRootAndStrip", fetch);
        int normalized = config.indexOf("CatSource.normalize(request.url, JsonParser.parseString(json))", ingress);
        int load = config.indexOf("private void loadWithGeneration(");
        int accepted = config.indexOf("acceptSubscriptionCredential(remote.candidateKey(), config)", load);

        assertTrue(fetch > 0 && ingress > fetch);
        assertTrue(normalized > ingress);
        assertTrue(load > 0 && accepted > load);
        assertTrue(!site.contains("SubscriptionTmdbCredentialStore.accept("));
    }

    @Test
    public void detailRootKeyIsStillStrippedButIgnored() throws Exception {
        String site = Files.readString(Path.of("src/main/java/com/fongmi/android/tv/api/SiteApi.java"));

        assertTrue(site.contains("TmdbSourceCredentialIngress.extractRootAndStrip(detailContent)"));
        assertFalse(site.contains("getCandidateKey()"));
        assertFalse(site.contains("acceptSubscriptionCredential("));
    }
}
