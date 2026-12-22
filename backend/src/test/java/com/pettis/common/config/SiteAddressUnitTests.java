package com.pettis.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Which address goes into a QR code. */
class SiteAddressUnitTests {

    @Test
    void localhostAndTunnelsAreTemporary() {
        assertTrue(SiteAddress.isTemporary("http://localhost:3000"));
        assertTrue(SiteAddress.isTemporary("https://old-words.trycloudflare.com"));
        assertTrue(SiteAddress.isTemporary(null));
    }

    @Test
    void aRealWebsiteIsNot() {
        assertFalse(SiteAddress.isTemporary("https://pettis.example.com"));
        assertFalse(SiteAddress.isTemporary("https://localhost.example.com"));
    }

    @Test
    void readsTheTunnelName() {
        assertEquals("https://a-b-1.trycloudflare.com", SiteAddress.tunnelIn("{\"hostname\":\"a-b-1.trycloudflare.com\"}"));
        assertNull(SiteAddress.tunnelIn("{\"hostname\":\"\"}"));
        assertNull(SiteAddress.tunnelIn("404 page not found"));
        assertNull(SiteAddress.tunnelIn(null));
    }
}
