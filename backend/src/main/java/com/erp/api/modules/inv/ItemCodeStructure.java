package com.erp.api.modules.inv;

import com.erp.api.shared.AuditableEntity;
import com.erp.api.shared.IntListConverter;
import com.erp.api.shared.StringListConverter;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "inv_item_code_structure")
public class ItemCodeStructure extends AuditableEntity {
    @Column(nullable = false, length = 1)
    private String delimiter = "-";

    @Column(name = "segment_count", nullable = false)
    private int segmentCount = 1;

    @Convert(converter = StringListConverter.class)
    @Column(name = "segment_names", nullable = false, columnDefinition = "TEXT")
    private List<String> segmentNames = new ArrayList<>(List.of("Item"));

    @Convert(converter = IntListConverter.class)
    @Column(name = "segment_lengths", nullable = false, columnDefinition = "TEXT")
    private List<Integer> segmentLengths = new ArrayList<>(List.of(40));

    public String getDelimiter() { return delimiter; }
    public void setDelimiter(String delimiter) { this.delimiter = delimiter; }
    public int getSegmentCount() { return segmentCount; }
    public void setSegmentCount(int segmentCount) { this.segmentCount = segmentCount; }
    public List<String> getSegmentNames() { return segmentNames; }
    public void setSegmentNames(List<String> segmentNames) { this.segmentNames = segmentNames; }
    public List<Integer> getSegmentLengths() { return segmentLengths; }
    public void setSegmentLengths(List<Integer> segmentLengths) { this.segmentLengths = segmentLengths; }
}
