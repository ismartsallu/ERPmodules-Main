package com.erp.api.security;

import com.erp.api.modules.platform.AppUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

@Service
public class JwtTokenService {
    private final SecretKey key;
    private final long accessMinutes;
    private final long refreshDays;

    public JwtTokenService(
            @Value("${erp.security.jwt-secret:}") String secret,
            @Value("${erp.security.access-token-minutes:15}") long accessMinutes,
            @Value("${erp.security.refresh-token-days:7}") long refreshDays,
            Environment env
    ) {
        boolean devOrTest = env.acceptsProfiles(Profiles.of("dev", "test"));
        byte[] bytes = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
        if (!devOrTest && (bytes.length < 32 || secret.startsWith("erp-dev-only-"))) {
            throw new IllegalStateException("JWT_SECRET (erp.security.jwt-secret) must be set to at least 32 bytes outside dev/test.");
        }
        if (bytes.length < 32) {
            byte[] padded = new byte[32];
            System.arraycopy(bytes, 0, padded, 0, bytes.length);
            bytes = padded;
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.accessMinutes = accessMinutes;
        this.refreshDays = refreshDays;
    }

    public String createAccessToken(AppUser user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("email", user.getEmail())
                .claim("type", "access")
                .claim("stamp", user.getSecurityStamp())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessMinutes, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    public String createRefreshToken(AppUser user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("type", "refresh")
                .claim("stamp", user.getSecurityStamp())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(refreshDays, ChronoUnit.DAYS)))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    public long getAccessExpiresInSeconds() {
        return accessMinutes * 60;
    }
}
