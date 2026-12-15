package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "ar_customer_contacts", indexes = {
        @Index(name = "ix_ar_contacts_cust", columnList = "customer_id")
})
public class CustomerContact extends AuditableEntity {
    @Column(name = "customer_id", nullable = false)
    private long customerId;

    @Column(name = "site_id")
    private Long siteId;

    @Column(nullable = false, length = 150)
    private String name = "";

    @Column(length = 100)
    private String title;

    @Column(length = 200)
    private String email;

    @Column(length = 30)
    private String phone;

    @Column(name = "is_primary", nullable = false)
    @JsonProperty("isPrimary")
    private boolean isPrimary;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public long getCustomerId() { return customerId; }
    public void setCustomerId(long customerId) { this.customerId = customerId; }
    public Long getSiteId() { return siteId; }
    public void setSiteId(Long siteId) { this.siteId = siteId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    @JsonProperty("isPrimary")
    public boolean isPrimary() { return isPrimary; }
    public void setPrimary(boolean primary) { isPrimary = primary; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
