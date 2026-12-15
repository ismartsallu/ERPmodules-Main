package com.erp.api.modules.notifications;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "notify_notifications", indexes = {
        @Index(name = "ix_notify_user_read", columnList = "user_id, is_read")
})
public class Notification extends AuditableEntity {
    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(nullable = false, length = 200)
    private String subject = "";

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body = "";

    @Column(length = 300)
    private String link;

    @Column(name = "is_read", nullable = false)
    @JsonProperty("isRead")
    private boolean isRead;

    @Column(name = "emailed_at")
    private Instant emailedAt;

    @Column(name = "email_error", length = 500)
    private String emailError;

    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getLink() { return link; }
    public void setLink(String link) { this.link = link; }
    @JsonProperty("isRead")
    public boolean isRead() { return isRead; }
    public void setRead(boolean read) { isRead = read; }
    public Instant getEmailedAt() { return emailedAt; }
    public void setEmailedAt(Instant emailedAt) { this.emailedAt = emailedAt; }
    public String getEmailError() { return emailError; }
    public void setEmailError(String emailError) { this.emailError = emailError; }
}
