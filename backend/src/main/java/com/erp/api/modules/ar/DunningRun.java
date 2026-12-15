package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "ar_dunning_runs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ar_dun_run_num", columnNames = "number")
})
public class DunningRun extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String number = "";

    @Column(name = "operating_unit_id")
    private Long operatingUnitId;

    @Column(name = "as_of_date", nullable = false)
    private LocalDate asOfDate;

    @Column(name = "minimum_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal minimumAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DunningRunStatus status = DunningRunStatus.Draft;

    @Column(name = "letter_count", nullable = false)
    private int letterCount;

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public Long getOperatingUnitId() { return operatingUnitId; }
    public void setOperatingUnitId(Long operatingUnitId) { this.operatingUnitId = operatingUnitId; }
    public LocalDate getAsOfDate() { return asOfDate; }
    public void setAsOfDate(LocalDate asOfDate) { this.asOfDate = asOfDate; }
    public BigDecimal getMinimumAmount() { return minimumAmount; }
    public void setMinimumAmount(BigDecimal minimumAmount) { this.minimumAmount = minimumAmount; }
    public DunningRunStatus getStatus() { return status; }
    public void setStatus(DunningRunStatus status) { this.status = status; }
    public int getLetterCount() { return letterCount; }
    public void setLetterCount(int letterCount) { this.letterCount = letterCount; }
}
