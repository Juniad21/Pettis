package com.pettis.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Old local upload links (for example from an expired tunnel) are served with the current BACKEND_URL. */
class UploadUrlsUnitTests {

    @AfterEach
    void reset() {
        UploadUrls.setBackendUrl(null);
    }

    @Test
    void localUploadFromAnOldHostUsesTheCurrentBackend() {
        UploadUrls.setBackendUrl("http://localhost:8080/");
        assertEquals("http://localhost:8080/uploads/1cb883a6-283f-49ca-aed3-46df1d12b622.jpg",
                UploadUrls.current("https://old-tunnel.trycloudflare.com/uploads/1cb883a6-283f-49ca-aed3-46df1d12b622.jpg"));
    }

    @Test
    void otherLinksAreUnchanged() {
        UploadUrls.setBackendUrl("http://localhost:8080");
        String cloud = "https://res.cloudinary.com/demo/image/upload/v1/pettis/abc.jpg";
        assertEquals(cloud, UploadUrls.current(cloud));
        assertEquals("https://example.com/photo.jpg", UploadUrls.current("https://example.com/photo.jpg"));
        assertEquals("https://x.test/uploads/a/b.jpg", UploadUrls.current("https://x.test/uploads/a/b.jpg"));
        assertNull(UploadUrls.current(null));
    }

    @Test
    void withoutABackendUrlNothingChanges() {
        assertEquals("https://old.test/uploads/a.jpg", UploadUrls.current("https://old.test/uploads/a.jpg"));
    }
}
