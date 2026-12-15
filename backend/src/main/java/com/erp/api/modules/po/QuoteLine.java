package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "po_quote_lines", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_quote_lines_quote_rfqline", columnNames = {"quote_id", "rfq_line_id"})
})
public class QuoteLine extends AuditableEntity {
    @Column(name = "quote_id", nullable = false)
    private long quoteId;

    @Column(name = "rfq_line_id", nullable = false)
    private long rfqLineId;

    @Column(name = "unit_price", nullable = false, precision = 18, scale = 4)
    private BigDecimal unitPrice = BigDecimal.ZERO;

    @Column(name = "lead_time_days", nullable = false)
    private int leadTimeDays;

    public long getQuoteId() { return quoteId; }
    public void setQuoteId(long quoteId) { this.quoteId = quoteId; }
    public long getRfqLineId() { return rfqLineId; }
    public void setRfqLineId(long rfqLineId) { this.rfqLineId = rfqLineId; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public int getLeadTimeDays() { return leadTimeDays; }
    public void setLeadTimeDays(int leadTimeDays) { this.leadTimeDays = leadTimeDays; }
}
