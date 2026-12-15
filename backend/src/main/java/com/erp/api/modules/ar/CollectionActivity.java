package com.erp.api.modules.ar;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "ar_collection_activities", indexes = {
        @Index(name = "ix_ar_coll_act_cust", columnList = "customer_id"),
        @Index(name = "ix_ar_coll_act_follow", columnList = "follow_up_date, follow_up_done")
})
public class CollectionActivity extends AuditableEntity {
    @Column(name = "customer_id", nullable = false)
    private long customerId;

    @Column(name = "transaction_id")
    private Long transactionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CollectionActivityType type = CollectionActivityType.Note;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String notes = "";

    @Column(name = "contact_name", length = 150)
    private String contactName;

    @Column(length = 300)
    private String outcome;

    @Column(name = "follow_up_date")
    private LocalDate followUpDate;

    @Column(name = "follow_up_done", nullable = false)
    private boolean followUpDone;

    @Column(name = "collector_user_id")
    private Long collectorUserId;

    public long getCustomerId() { return customerId; }
    public void setCustomerId(long customerId) { this.customerId = customerId; }
    public Long getTransactionId() { return transactionId; }
    public void setTransactionId(Long transactionId) { this.transactionId = transactionId; }
    public CollectionActivityType getType() { return type; }
    public void setType(CollectionActivityType type) { this.type = type; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getContactName() { return contactName; }
    public void setContactName(String contactName) { this.contactName = contactName; }
    public String getOutcome() { return outcome; }
    public void setOutcome(String outcome) { this.outcome = outcome; }
    public LocalDate getFollowUpDate() { return followUpDate; }
    public void setFollowUpDate(LocalDate followUpDate) { this.followUpDate = followUpDate; }
    public boolean isFollowUpDone() { return followUpDone; }
    public void setFollowUpDone(boolean followUpDone) { this.followUpDone = followUpDone; }
    public Long getCollectorUserId() { return collectorUserId; }
    public void setCollectorUserId(Long collectorUserId) { this.collectorUserId = collectorUserId; }
}
