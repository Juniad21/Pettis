package com.pettis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pettis.common.config.AppProperties;
import com.pettis.common.security.JwtService;
import com.pettis.petid.service.QrCodeService;
import org.junit.jupiter.api.Test;

/** Fast unit tests - no database or network needed. */
class SmokeUnitTests {

    private final AppProperties props = new AppProperties(
            "http://localhost:3000", "http://localhost:8080", "Asia/Dhaka",
            new AppProperties.Jwt("unit-test-secret-that-is-at-least-32-chars", 60),
            null, null, null, null);

    @Test
    void jwtRoundTrip() {
        JwtService jwt = new JwtService(props);
        String token = jwt.generate("owner@example.com");
        assertEquals("owner@example.com", jwt.validateAndGetEmail(token).orElseThrow());
        assertTrue(jwt.validateAndGetEmail(token + "x").isEmpty());
        assertTrue(jwt.validateAndGetEmail("not-a-token").isEmpty());
    }

    @Test
    void qrCodeIsAPng() {
        byte[] png = new QrCodeService().generatePng("http://localhost:3000/pet/PET-ABC234", 300);
        assertTrue(png.length > 100);
        assertEquals((byte) 0x89, png[0]);
        assertEquals((byte) 'P', png[1]);
    }
}
