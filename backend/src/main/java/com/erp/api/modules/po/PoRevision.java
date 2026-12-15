package com.erp.api.modules.po;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "po_revisions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_po_revisions_po_rev", columnNames = {"po_id", "revision"})
})
public class PoRevision extends AuditableEntity {
    @Column(name = "po_id", nullable = false)
    private long poId;

    @Column(nullable = false)
    private int revision;

    @Column(name = "snapshot_json", nullable = false, columnDefinition = "LONGTEXT")
    private String snapshotJson = "";

    @Column(name = "change_reason", length = 500)
    private String changeReason;

    public long getPoId() { return poId; }
    public void setPoId(long poId) { this.poId = poId; }
    public int getRevision() { return revision; }
    public void setRevision(int revision) { this.revision = revision; }
    public String getSnapshotJson() { return snapshotJson; }
    public void setSnapshotJson(String snapshotJson) { this.snapshotJson = snapshotJson; }
    public String getChangeReason() { return changeReason; }
    public void setChangeReason(String changeReason) { this.changeReason = changeReason; }
}
