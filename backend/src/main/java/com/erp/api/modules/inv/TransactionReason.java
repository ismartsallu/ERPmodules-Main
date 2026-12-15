package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_transaction_reasons", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_transaction_reasons_code", columnNames = "code")
})
public class TransactionReason extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
