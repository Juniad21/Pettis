// Lists the websites that may call this API.
// Feature: Shared code.
package com.pettis.common.config;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Websites that may call this API, shared by the REST CORS settings and the WebSocket endpoint: the configured public
 * address, localhost, and computers or phones on the same home or office network (so a phone can test a QR code).
 * The API uses a token header and no cookies, so another site can never act as a logged-in user.
 */
final class AllowedOrigins {

    private AllowedOrigins() {}

    static List<String> patterns(AppProperties props) {
        Set<String> origins = new LinkedHashSet<>();
        add(origins, props.publicBaseUrl());
        add(origins, props.frontendUrl());
        origins.add("http://localhost:3000");
        origins.add("http://127.0.0.1:3000");
        // The test tunnel of start-tunnel.ps1: it has another name every time it starts
        origins.add("https://*.trycloudflare.com");
        // Same Wi-Fi or office network, any port
        origins.add("http://localhost:[*]");
        origins.add("http://192.168.*.*:[*]");
        origins.add("http://10.*.*.*:[*]");
        for (int block = 16; block <= 31; block++) {
            origins.add("http://172." + block + ".*.*:[*]");
        }
        return new ArrayList<>(origins);
    }

    private static void add(Set<String> origins, String url) {
        if (url != null && !url.isBlank()) {
            origins.add(url.trim().replaceAll("/+$", ""));
        }
    }
}
