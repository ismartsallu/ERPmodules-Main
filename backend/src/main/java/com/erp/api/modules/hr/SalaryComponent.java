package com.erp.api.modules.hr;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "hr_salary_components", uniqueConstraints = {
        @UniqueConstraint(name = "uk_hr_sal_comp_code", columnNames = "code")
})
public class SalaryComponent extends AuditableEntity {
    @Column(nullable = false, length = 30)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(name = "name_ar", length = 100)
    private String nameAr;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ComponentKind kind = ComponentKind.Earning;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ComponentCategory category = ComponentCategory.Basic;

    @Column(name = "is_recurring", nullable = false)
    @JsonProperty("isRecurring")
    private boolean isRecurring = true;

    @Column(name = "gosi_applicable", nullable = false)
    private boolean gosiApplicable;

    @Column(name = "eosb_applicable", nullable = false)
    private boolean eosbApplicable;

    @Column(nullable = false)
    private boolean prorated = true;

    @Column(name = "expense_account_id")
    private Long expenseAccountId;

    @Column(name = "liability_account_id")
    private Long liabilityAccountId;

    @Column(nullable = false)
    private int seq;

    @Column(name = "is_active", nullable = false)
    @JsonProperty("isActive")
    private boolean isActive = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNameAr() { return nameAr; }
    public void setNameAr(String nameAr) { this.nameAr = nameAr; }
    public ComponentKind getKind() { return kind; }
    public void setKind(ComponentKind kind) { this.kind = kind; }
    public ComponentCategory getCategory() { return category; }
    public void setCategory(ComponentCategory category) { this.category = category; }
    @JsonProperty("isRecurring")
    public boolean isRecurring() { return isRecurring; }
    public void setRecurring(boolean recurring) { isRecurring = recurring; }
    public boolean isGosiApplicable() { return gosiApplicable; }
    public void setGosiApplicable(boolean gosiApplicable) { this.gosiApplicable = gosiApplicable; }
    public boolean isEosbApplicable() { return eosbApplicable; }
    public void setEosbApplicable(boolean eosbApplicable) { this.eosbApplicable = eosbApplicable; }
    public boolean isProrated() { return prorated; }
    public void setProrated(boolean prorated) { this.prorated = prorated; }
    public Long getExpenseAccountId() { return expenseAccountId; }
    public void setExpenseAccountId(Long expenseAccountId) { this.expenseAccountId = expenseAccountId; }
    public Long getLiabilityAccountId() { return liabilityAccountId; }
    public void setLiabilityAccountId(Long liabilityAccountId) { this.liabilityAccountId = liabilityAccountId; }
    public int getSeq() { return seq; }
    public void setSeq(int seq) { this.seq = seq; }
    @JsonProperty("isActive")
    public boolean isActive() { return isActive; }
    public void setActive(boolean active) { isActive = active; }
}
