package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "gl_coa_segments", indexes = {
        @Index(name = "ix_gl_seg_coa_num", columnList = "coa_id, segment_num", unique = true),
        @Index(name = "ix_gl_seg_coa_code", columnList = "coa_id, code", unique = true)
})
public class CoaSegment extends AuditableEntity {
    @Column(name = "coa_id", nullable = false)
    private long coaId;

    @Column(name = "segment_num", nullable = false)
    private int segmentNum;

    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SegmentQualifier qualifier = SegmentQualifier.None;

    @Column(name = "max_length", nullable = false)
    private int maxLength = 10;

    public long getCoaId() { return coaId; }
    public void setCoaId(long coaId) { this.coaId = coaId; }
    public int getSegmentNum() { return segmentNum; }
    public void setSegmentNum(int segmentNum) { this.segmentNum = segmentNum; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public SegmentQualifier getQualifier() { return qualifier; }
    public void setQualifier(SegmentQualifier qualifier) { this.qualifier = qualifier; }
    public int getMaxLength() { return maxLength; }
    public void setMaxLength(int maxLength) { this.maxLength = maxLength; }
}
