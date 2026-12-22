// Finds the address of this site that a phone can open right now.
// Feature: Shared code.
package com.pettis.common.config;

import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * QR codes need an address that works on a phone. "localhost" never does, and a Cloudflare test tunnel gets a new
 * address every time it starts. So, in this order:
 *   1. a real website address in FRONTEND_URL is always used as it is;
 *   2. the tunnel that is running now (start-tunnel.ps1): works everywhere;
 *   3. the Wi-Fi address of this computer: works for phones on the same Wi-Fi.
 * Nothing has to be changed or restarted when the tunnel or the Wi-Fi changes.
 */
@Component
public class SiteAddress {

    /** cloudflared tells programs on this computer which address its tunnel has. */
    private static final URI TUNNEL_INFO = URI.create("http://127.0.0.1:20241/quicktunnel");
    private static final Pattern TUNNEL_HOST = Pattern.compile("\"hostname\"\\s*:\\s*\"([a-z0-9-]+\\.trycloudflare\\.com)\"");
    private static final Pattern TEMPORARY =
            Pattern.compile("^https?://(localhost|127\\.0\\.0\\.1|[^/]+\\.trycloudflare\\.com)(:\\d+)?$");
    private static final long KEEP_MILLIS = 10_000;

    private static volatile SiteAddress running; // null in unit tests: links then follow the settings

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(400)).build();
    private String found;
    private long foundAt;

    public SiteAddress() {
        running = this;
    }

    /** The address to put in links: the configured one when it is permanent, else the best one that works now. */
    static String of(String configured) {
        SiteAddress site = running;
        return site == null || !isTemporary(configured) ? configured : site.current();
    }

    /** True for addresses that only work on this computer, or only until the tunnel stops. */
    static boolean isTemporary(String url) {
        return url == null || url.isBlank() || TEMPORARY.matcher(url).matches();
    }

    private synchronized String current() {
        long now = System.currentTimeMillis();
        if (found == null || now - foundAt > KEEP_MILLIS) {
            String tunnel = tunnelAddress();
            found = tunnel != null ? tunnel : wifiAddress();
            foundAt = now;
        }
        return found;
    }

    private String tunnelAddress() {
        try {
            HttpRequest ask = HttpRequest.newBuilder(TUNNEL_INFO).timeout(Duration.ofSeconds(1)).build();
            return tunnelIn(http.send(ask, HttpResponse.BodyHandlers.ofString()).body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null; // no tunnel is running
        }
    }

    /** {"hostname":"some-words.trycloudflare.com"} becomes https://some-words.trycloudflare.com, anything else null. */
    static String tunnelIn(String answer) {
        Matcher m = TUNNEL_HOST.matcher(answer == null ? "" : answer);
        return m.find() ? "https://" + m.group(1) : null;
    }

    /** The address of this computer on its network. "Connecting" a UDP socket sends nothing: it only picks the network. */
    private static String wifiAddress() {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(InetAddress.getByName("8.8.8.8"), 53);
            InetAddress mine = socket.getLocalAddress();
            return "http://" + (mine.isAnyLocalAddress() ? "localhost" : mine.getHostAddress()) + ":3000";
        } catch (Exception e) {
            return "http://localhost:3000"; // no network at all
        }
    }
}
