package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "hr_payroll_result_lines", indexes = {
        @Index(name = "ix_hr_pay_res_lines_res", columnList = "result_id, seq")
})
public class PayrollResultLine extends AuditableEntity {
    @Column(name = "result_id", nullable = false)
    private long resultId;

    @Column(name = "component_id", nullable = false)
    private long componentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ComponentKind kind = ComponentKind.Earning;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ComponentCategory category = ComponentCategory.Basic;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal quantity = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal rate = BigDecimal.ZERO;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(length = 200)
    private String note;

    @Column(nullable = false)
    private int seq;

    public long getResultId() { return resultId; }
    public void setResultId(long resultId) { this.resultId = resultId; }
    public long getComponentId() { return componentId; }
    public void setComponentId(long componentId) { this.componentId = componentId; }
    public ComponentKind getKind() { return kind; }
    public void setKind(ComponentKind kind) { this.kind = kind; }
    public ComponentCategory getCategory() { return category; }
    public void setCategory(ComponentCategory category) { this.category = category; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getRate() { return rate; }
    public void setRate(BigDecimal rate) { this.rate = rate; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public int getSeq() { return seq; }
    public void setSeq(int seq) { this.seq = seq; }
}
