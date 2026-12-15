package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ar_dunning_letter_items", indexes = {
        @Index(name = "ix_ar_dun_item_ltr", columnList = "letter_id")
})
public class DunningLetterItem extends AuditableEntity {
    @Column(name = "letter_id", nullable = false)
    private long letterId;

    @Column(name = "transaction_id", nullable = false)
    private long transactionId;

    @Column(name = "days_overdue", nullable = false)
    private int daysOverdue;

    @Column(name = "amount_due", nullable = false, precision = 18, scale = 2)
    private BigDecimal amountDue = BigDecimal.ZERO;

    public long getLetterId() { return letterId; }
    public void setLetterId(long letterId) { this.letterId = letterId; }
    public long getTransactionId() { return transactionId; }
    public void setTransactionId(long transactionId) { this.transactionId = transactionId; }
    public int getDaysOverdue() { return daysOverdue; }
    public void setDaysOverdue(int daysOverdue) { this.daysOverdue = daysOverdue; }
    public BigDecimal getAmountDue() { return amountDue; }
    public void setAmountDue(BigDecimal amountDue) { this.amountDue = amountDue; }
}
