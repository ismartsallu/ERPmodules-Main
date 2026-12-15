package com.erp.api.security;

import com.erp.api.modules.platform.AppUser;
import com.erp.api.modules.platform.AppUserRepository;
import com.erp.api.shared.CurrentUser;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwt;
    private final TotpService totp;
    private final CurrentUser currentUser;
    private final ObjectMapper mapper;

    public AuthController(
            AppUserRepository users,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwt,
            TotpService totp,
            CurrentUser currentUser,
            ObjectMapper mapper
    ) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwt = jwt;
        this.totp = totp;
        this.currentUser = currentUser;
        this.mapper = mapper;
    }

    public record LoginInput(String email, String password, String twoFactorCode, String twoFactorRecoveryCode) {}
    public record RefreshInput(String refreshToken) {}
    public record TwoFactorInput(Boolean enable, String twoFactorCode, Boolean resetSharedKey, Boolean resetRecoveryCodes, Boolean forgetMachine) {}

    @RequestMapping(value = "/register", method = {RequestMethod.GET, RequestMethod.POST})
    public ResponseEntity<Void> registerDisabled() {
        return ResponseEntity.notFound().build();
    }

    @PostMapping("/login")
    @Transactional
    public ResponseEntity<Map<String, Object>> login(@RequestBody LoginInput i) {
        if (i.email() == null || i.password() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("status", 401, "title", "Unauthorized"));
        }
        AppUser u = users.findByEmailIgnoreCase(i.email().trim()).orElse(null);
        if (u == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("status", 401, "title", "Unauthorized"));
        }
        if (u.getLockoutEnd() != null && u.getLockoutEnd().isAfter(Instant.now())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("status", 401, "title", "LockedOut", "detail", "LockedOut"));
        }
        if (!passwordEncoder.matches(i.password(), u.getPasswordHash())) {
            int fails = u.getAccessFailedCount() + 1;
            u.setAccessFailedCount(fails);
            if (fails >= 5) {
                u.setLockoutEnd(Instant.now().plus(15, ChronoUnit.MINUTES));
            }
            users.save(u);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("status", 401, "title", "Unauthorized"));
        }

        if (u.isTwoFactorEnabled()) {
            boolean ok = false;
            if (i.twoFactorCode() != null && !i.twoFactorCode().isBlank()) {
                ok = totp.verify(u.getTotpSecret(), i.twoFactorCode()) || consumeRecoveryCode(u, i.twoFactorCode());
            } else if (i.twoFactorRecoveryCode() != null && !i.twoFactorRecoveryCode().isBlank()) {
                ok = consumeRecoveryCode(u, i.twoFactorRecoveryCode());
            } else {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("status", 401, "title", "Unauthorized", "detail", "RequiresTwoFactor"));
            }
            if (!ok) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("status", 401, "title", "Unauthorized", "detail", "RequiresTwoFactor"));
            }
        }

        u.setAccessFailedCount(0);
        u.setLockoutEnd(null);
        users.save(u);

        return ResponseEntity.ok(tokenResponse(u));
    }

    @PostMapping("/refresh")
    public ResponseEntity<Map<String, Object>> refresh(@RequestBody RefreshInput i) {
        if (i.refreshToken() == null || i.refreshToken().isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            Claims c = jwt.parse(i.refreshToken());
            if (!"refresh".equals(c.get("type", String.class))) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
            }
            long uid = Long.parseLong(c.getSubject());
            AppUser u = users.findById(uid).orElse(null);
            if (u == null || !Objects.equals(u.getSecurityStamp(), c.get("stamp", String.class))) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
            }
            if (u.getLockoutEnd() != null && u.getLockoutEnd().isAfter(Instant.now())) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
            }
            return ResponseEntity.ok(tokenResponse(u));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
    }

    @PostMapping("/manage/2fa")
    @Transactional
    public ResponseEntity<Map<String, Object>> manage2fa(@RequestBody(required = false) TwoFactorInput i) {
        Long uid = currentUser.getId();
        AppUser u = users.findById(uid).orElse(null);
        if (u == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();

        if (u.getTotpSecret() == null || u.getTotpSecret().isBlank() || Boolean.TRUE.equals(i != null ? i.resetSharedKey() : null)) {
            u.setTotpSecret(totp.generateSecret());
            if (Boolean.TRUE.equals(i != null ? i.resetSharedKey() : null)) {
                u.setTwoFactorEnabled(false);
            }
            users.save(u);
        }

        List<String> newRecovery = null;
        if (i != null && Boolean.TRUE.equals(i.enable())) {
            if (!totp.verify(u.getTotpSecret(), i.twoFactorCode())) {
                return ResponseEntity.badRequest().body(Map.of("status", 400, "title", "Invalid two-factor code."));
            }
            u.setTwoFactorEnabled(true);
            newRecovery = totp.generateRecoveryCodes(10);
            try {
                u.setRecoveryCodesJson(mapper.writeValueAsString(newRecovery));
            } catch (Exception ignored) {}
            users.save(u);
        } else if (i != null && Boolean.FALSE.equals(i.enable())) {
            u.setTwoFactorEnabled(false);
            u.setRecoveryCodesJson(null);
            users.save(u);
        } else if (i != null && Boolean.TRUE.equals(i.resetRecoveryCodes()) && u.isTwoFactorEnabled()) {
            newRecovery = totp.generateRecoveryCodes(10);
            try {
                u.setRecoveryCodesJson(mapper.writeValueAsString(newRecovery));
            } catch (Exception ignored) {}
            users.save(u);
        }

        int left = readRecoveryCodes(u).size();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sharedKey", u.getTotpSecret());
        out.put("recoveryCodesLeft", left);
        out.put("recoveryCodes", newRecovery);
        out.put("isTwoFactorEnabled", u.isTwoFactorEnabled());
        out.put("isMachineRemembered", false);
        return ResponseEntity.ok(out);
    }

    @GetMapping("/manage/info")
    public ResponseEntity<Map<String, Object>> info() {
        Long uid = currentUser.getId();
        AppUser u = users.findById(uid).orElse(null);
        if (u == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok(Map.of("email", u.getEmail(), "isEmailConfirmed", u.isEmailConfirmed()));
    }

    private Map<String, Object> tokenResponse(AppUser u) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tokenType", "Bearer");
        out.put("accessToken", jwt.createAccessToken(u));
        out.put("expiresIn", jwt.getAccessExpiresInSeconds());
        out.put("refreshToken", jwt.createRefreshToken(u));
        return out;
    }

    private List<String> readRecoveryCodes(AppUser u) {
        if (u.getRecoveryCodesJson() == null || u.getRecoveryCodesJson().isBlank()) return List.of();
        try {
            return mapper.readValue(u.getRecoveryCodesJson(), new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private boolean consumeRecoveryCode(AppUser u, String code) {
        List<String> codes = new ArrayList<>(readRecoveryCodes(u));
        String clean = code.trim();
        if (codes.remove(clean)) {
            try {
                u.setRecoveryCodesJson(mapper.writeValueAsString(codes));
                users.save(u);
            } catch (Exception ignored) {}
            return true;
        }
        return false;
    }
}
