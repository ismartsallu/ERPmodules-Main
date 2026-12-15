package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "inv_transaction_types", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_transaction_types_code", columnNames = "code")
})
public class TransactionType extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TxnAction action = TxnAction.Receipt;

    @Column(name = "source_type", nullable = false, length = 20)
    private String sourceType = "INVENTORY";

    @Column(name = "is_system", nullable = false)
    @JsonProperty("isSystem")
    private boolean isSystem;

    @Column(name = "distribution_account_id")
    private Long distributionAccountId;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public TxnAction getAction() { return action; }
    public void setAction(TxnAction action) { this.action = action; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    @JsonProperty("isSystem")
    public boolean isSystem() { return isSystem; }
    public void setSystem(boolean system) { isSystem = system; }
    public Long getDistributionAccountId() { return distributionAccountId; }
    public void setDistributionAccountId(Long distributionAccountId) { this.distributionAccountId = distributionAccountId; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
