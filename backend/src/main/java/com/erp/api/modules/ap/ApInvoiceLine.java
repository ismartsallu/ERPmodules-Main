package com.erp.api.modules.ap;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ap_invoice_lines", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ap_inv_line_num", columnNames = {"invoice_id", "line_number"})
}, indexes = {
        @Index(name = "ix_ap_inv_lines_po_line", columnList = "po_line_id"),
        @Index(name = "ix_ap_inv_lines_recv_txn", columnList = "receiving_transaction_id")
})
public class ApInvoiceLine extends AuditableEntity {
    @Column(name = "invoice_id", nullable = false)
    private long invoiceId;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApLineType type = ApLineType.Item;

    @Column(nullable = false, length = 500)
    private String description = "";

    @Column(precision = 18, scale = 4)
    private BigDecimal quantity;

    @Column(name = "unit_price", precision = 18, scale = 4)
    private BigDecimal unitPrice;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal amount = BigDecimal.ZERO;

    @Column(name = "tax_code", length = 30)
    private String taxCode;

    @Column(name = "tax_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "wht_code", length = 30)
    private String whtCode;

    @Column(name = "wht_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal whtAmount = BigDecimal.ZERO;

    @Column(name = "distribution_account_id", nullable = false)
    private long distributionAccountId;

    @Column(name = "po_line_id")
    private Long poLineId;

    @Column(name = "po_distribution_id")
    private Long poDistributionId;

    @Column(name = "receipt_id")
    private Long receiptId;

    @Column(name = "receiving_transaction_id")
    private Long receivingTransactionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_basis", nullable = false, length = 20)
    private MatchBasis matchBasis = MatchBasis.None;

    public long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(long invoiceId) { this.invoiceId = invoiceId; }
    public int getLineNumber() { return lineNumber; }
    public void setLineNumber(int lineNumber) { this.lineNumber = lineNumber; }
    public ApLineType getType() { return type; }
    public void setType(ApLineType type) { this.type = type; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public void setUnitPrice(BigDecimal unitPrice) { this.unitPrice = unitPrice; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getTaxCode() { return taxCode; }
    public void setTaxCode(String taxCode) { this.taxCode = taxCode; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public void setTaxAmount(BigDecimal taxAmount) { this.taxAmount = taxAmount; }
    public String getWhtCode() { return whtCode; }
    public void setWhtCode(String whtCode) { this.whtCode = whtCode; }
    public BigDecimal getWhtAmount() { return whtAmount; }
    public void setWhtAmount(BigDecimal whtAmount) { this.whtAmount = whtAmount; }
    public long getDistributionAccountId() { return distributionAccountId; }
    public void setDistributionAccountId(long distributionAccountId) { this.distributionAccountId = distributionAccountId; }
    public Long getPoLineId() { return poLineId; }
    public void setPoLineId(Long poLineId) { this.poLineId = poLineId; }
    public Long getPoDistributionId() { return poDistributionId; }
    public void setPoDistributionId(Long poDistributionId) { this.poDistributionId = poDistributionId; }
    public Long getReceiptId() { return receiptId; }
    public void setReceiptId(Long receiptId) { this.receiptId = receiptId; }
    public Long getReceivingTransactionId() { return receivingTransactionId; }
    public void setReceivingTransactionId(Long receivingTransactionId) { this.receivingTransactionId = receivingTransactionId; }
    public MatchBasis getMatchBasis() { return matchBasis; }
    public void setMatchBasis(MatchBasis matchBasis) { this.matchBasis = matchBasis; }
}
