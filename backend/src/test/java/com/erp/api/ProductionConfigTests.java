package com.erp.api;

import com.erp.api.security.JwtTokenService;
import com.erp.api.shared.FieldProtector;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class ProductionConfigTests {

    @Test
    void jwtSecretMustBeStrongOutsideDevAndTest() {
        MockEnvironment prod = new MockEnvironment().withProperty("dummy", "1");
        prod.setActiveProfiles("prod");

        assertThrows(IllegalStateException.class, () -> new JwtTokenService("", 15, 7, prod));
        assertThrows(IllegalStateException.class, () -> new JwtTokenService("too-short-secret", 15, 7, prod));
        assertThrows(IllegalStateException.class,
                () -> new JwtTokenService("erp-dev-only-jwt-secret-key-change-in-production-min-64-bytes-long-0123456789", 15, 7, prod));

        assertDoesNotThrow(() -> new JwtTokenService("prod-secret-key-with-more-than-32-characters-1234567890", 15, 7, prod));
    }

    @Test
    void jwtAllowsDevSecretWhenDevIsTheDefaultProfile() {
        MockEnvironment env = new MockEnvironment();
        env.setDefaultProfiles("dev");

        assertDoesNotThrow(() -> new JwtTokenService(
                "erp-dev-only-jwt-secret-key-change-in-production-min-64-bytes-long-0123456789",
                15,
                7,
                env
        ));
    }

    @Test
    void fieldEncryptionKeyIsRequiredOutsideDevAndTest() {
        MockEnvironment prod = new MockEnvironment();
        prod.setActiveProfiles("prod");

        FieldProtector blank = new FieldProtector(prod);
        ReflectionTestUtils.setField(blank, "configuredKey", "");
        assertThrows(IllegalStateException.class, blank::init);

        FieldProtector shortKey = new FieldProtector(prod);
        ReflectionTestUtils.setField(shortKey, "configuredKey", Base64.getEncoder().encodeToString(new byte[16]));
        assertThrows(IllegalStateException.class, shortKey::init);

        FieldProtector valid = new FieldProtector(prod);
        ReflectionTestUtils.setField(valid, "configuredKey", "wNn/pZmZv8/2OOZjuhGkjvbvFK1LkdSJMVWBN4t09lI=");
        assertDoesNotThrow(valid::init);
        String cipher = FieldProtector.protect("SA0380000000608010167519");
        assertEquals("SA0380000000608010167519", FieldProtector.unprotect(cipher));
    }
}
