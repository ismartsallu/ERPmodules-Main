package com.erp.api.modules.platform;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "platform_users", indexes = {
        @Index(name = "ix_platform_users_email", columnList = "email", unique = true)
})
public class AppUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 256, unique = true)
    private String email = "";

    @Column(name = "user_name", nullable = false, length = 256)
    private String userName = "";

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName = "";

    @JsonIgnore
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash = "";

    @JsonIgnore
    @Column(name = "security_stamp", nullable = false, length = 64)
    private String securityStamp = UUID.randomUUID().toString();

    @Column(name = "email_confirmed", nullable = false)
    private boolean emailConfirmed = true;

    @Column(name = "two_factor_enabled", nullable = false)
    private boolean twoFactorEnabled = false;

    @JsonIgnore
    @Column(name = "totp_secret", length = 128)
    private String totpSecret;

    @JsonIgnore
    @Column(name = "recovery_codes_json", columnDefinition = "TEXT")
    private String recoveryCodesJson;

    @Column(name = "access_failed_count", nullable = false)
    private int accessFailedCount = 0;

    @Column(name = "lockout_end")
    private Instant lockoutEnd;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getSecurityStamp() { return securityStamp; }
    public void setSecurityStamp(String securityStamp) { this.securityStamp = securityStamp; }
    public boolean isEmailConfirmed() { return emailConfirmed; }
    public void setEmailConfirmed(boolean emailConfirmed) { this.emailConfirmed = emailConfirmed; }
    public boolean isTwoFactorEnabled() { return twoFactorEnabled; }
    public void setTwoFactorEnabled(boolean twoFactorEnabled) { this.twoFactorEnabled = twoFactorEnabled; }
    public String getTotpSecret() { return totpSecret; }
    public void setTotpSecret(String totpSecret) { this.totpSecret = totpSecret; }
    public String getRecoveryCodesJson() { return recoveryCodesJson; }
    public void setRecoveryCodesJson(String recoveryCodesJson) { this.recoveryCodesJson = recoveryCodesJson; }
    public int getAccessFailedCount() { return accessFailedCount; }
    public void setAccessFailedCount(int accessFailedCount) { this.accessFailedCount = accessFailedCount; }
    public Instant getLockoutEnd() { return lockoutEnd; }
    public void setLockoutEnd(Instant lockoutEnd) { this.lockoutEnd = lockoutEnd; }
}
