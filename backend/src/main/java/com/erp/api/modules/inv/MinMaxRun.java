package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "inv_minmax_runs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_inv_minmax_number", columnNames = "number")
})
public class MinMaxRun extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "org_id", nullable = false)
    private long orgId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MinMaxLevel level = MinMaxLevel.Organization;

    @Column(name = "sub_inventory_id")
    private Long subInventoryId;

    @Column(name = "run_date", nullable = false)
    private LocalDate runDate;

    @Column(name = "net_demand", nullable = false)
    private boolean netDemand;

    @Column(name = "create_supply", nullable = false)
    private boolean createSupply;

    @Column(name = "line_count", nullable = false)
    private int lineCount;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public long getOrgId() { return orgId; }
    public void setOrgId(long orgId) { this.orgId = orgId; }
    public MinMaxLevel getLevel() { return level; }
    public void setLevel(MinMaxLevel level) { this.level = level; }
    public Long getSubInventoryId() { return subInventoryId; }
    public void setSubInventoryId(Long subInventoryId) { this.subInventoryId = subInventoryId; }
    public LocalDate getRunDate() { return runDate; }
    public void setRunDate(LocalDate runDate) { this.runDate = runDate; }
    public boolean isNetDemand() { return netDemand; }
    public void setNetDemand(boolean netDemand) { this.netDemand = netDemand; }
    public boolean isCreateSupply() { return createSupply; }
    public void setCreateSupply(boolean createSupply) { this.createSupply = createSupply; }
    public int getLineCount() { return lineCount; }
    public void setLineCount(int lineCount) { this.lineCount = lineCount; }
}
