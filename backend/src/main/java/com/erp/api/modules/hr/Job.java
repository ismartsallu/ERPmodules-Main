package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "hr_jobs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_jobs_code", columnNames = "code")
})
public class Job extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "name_ar", length = 100)
    private String nameAr;

    @Column(name = "grade_id")
    private Long gradeId;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameAr() { return nameAr; }
    public void setNameAr(String nameAr) { this.nameAr = nameAr; }
    public Long getGradeId() { return gradeId; }
    public void setGradeId(Long gradeId) { this.gradeId = gradeId; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
