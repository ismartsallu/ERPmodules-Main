package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "ar_dunning_levels", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_dun_lvl_code", columnNames = "code")
})
public class DunningLevel extends AuditableEntity {
    @Column(name = "seq_num", nullable = false)
    @JsonProperty("sequence")
    private int sequence;

    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 150)
    private String name = "";

    @Column(name = "days_overdue", nullable = false)
    private int daysOverdue;

    @Column(nullable = false, length = 300)
    private String subject = "";

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String body = "";

    @Column(name = "body_ar", columnDefinition = "LONGTEXT")
    private String bodyAr;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    @JsonProperty("sequence")
    public int getSequence() { return sequence; }
    public void setSequence(int sequence) { this.sequence = sequence; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getDaysOverdue() { return daysOverdue; }
    public void setDaysOverdue(int daysOverdue) { this.daysOverdue = daysOverdue; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getBodyAr() { return bodyAr; }
    public void setBodyAr(String bodyAr) { this.bodyAr = bodyAr; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
