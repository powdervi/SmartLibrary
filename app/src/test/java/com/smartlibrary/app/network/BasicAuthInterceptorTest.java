package com.smartlibrary.app.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import okhttp3.HttpUrl;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.OkHttpClient;
import okhttp3.Request;

public class BasicAuthInterceptorTest {

    @Test
    public void credentialsOnlyGoToConfiguredBackendOrigin() {
        BasicAuthInterceptor i = new BasicAuthInterceptor(HttpUrl.get("http://10.0.2.2:8080/"), new CredentialStore());
        assertTrue(i.sameOrigin(HttpUrl.get("http://10.0.2.2:8080/api/v1/students")));
        assertFalse(i.sameOrigin(HttpUrl.get("http://10.0.2.2:9090/api/v1/students")));
        assertFalse(i.sameOrigin(HttpUrl.get("https://10.0.2.2:8080/api/v1/students")));
        assertFalse(i.sameOrigin(HttpUrl.get("http://evil.example.org:8080/api/v1/students")));
    }

    @Test
    public void otherHostNeverReceivesAuthorization() throws Exception {
        MockWebServer backend = new MockWebServer();
        MockWebServer other = new MockWebServer();
        backend.start();
        other.start();
        try {
            CredentialStore store = new CredentialStore();
            store.set(CredentialStore.basic("demo-admin", "pw"));
            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(new BasicAuthInterceptor(backend.url("/"), store)).build();
            backend.enqueue(new MockResponse());
            other.enqueue(new MockResponse());
            client.newCall(new Request.Builder().url(backend.url("/api/v1/auth/me")).build()).execute().close();
            client.newCall(new Request.Builder().url(other.url("/steal")).build()).execute().close();
            assertEquals(store.authorization(), backend.takeRequest().getHeader("Authorization"));
            assertNull(other.takeRequest().getHeader("Authorization"));
        } finally {
            backend.shutdown();
            other.shutdown();
        }
    }

    @Test
    public void credentialStore_toStringNeverRevealsSecret() {
        CredentialStore s = new CredentialStore();
        s.set(CredentialStore.basic("u", "topsecret"));
        assertFalse(s.toString().contains(s.authorization()));
        s.clear();
        assertNull(s.authorization());
    }

    @Test
    public void basicHeader_isUtf8() {
        assertEquals("Basic " + java.util.Base64.getEncoder().encodeToString("sinhvien:mậtkhẩu".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                CredentialStore.basic("sinhvien", "mậtkhẩu"));
    }
}
