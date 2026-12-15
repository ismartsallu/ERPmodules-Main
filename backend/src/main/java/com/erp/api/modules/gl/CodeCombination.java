package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import com.erp.api.shared.StringListConverter;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "gl_code_combinations", indexes = {
        @Index(name = "ix_gl_cc_coa_code", columnList = "coa_id, code", unique = true)
})
public class CodeCombination extends AuditableEntity {
    @Column(name = "coa_id", nullable = false)
    private long coaId;

    @Column(nullable = false, length = 200)
    private String code = "";

    @Convert(converter = StringListConverter.class)
    @Column(name = "segments_json", nullable = false, columnDefinition = "LONGTEXT")
    private List<String> segments = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 20)
    private AccountType accountType = AccountType.Expense;

    @Column(name = "allow_posting", nullable = false)
    private boolean allowPosting = true;

    @Column(name = "allow_budgeting", nullable = false)
    private boolean allowBudgeting = true;

    @Column(name = "is_enabled", nullable = false)
    @JsonProperty("isEnabled")
    private boolean isEnabled = true;

    public long getCoaId() { return coaId; }
    public void setCoaId(long coaId) { this.coaId = coaId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public List<String> getSegments() { return segments; }
    public void setSegments(List<String> segments) { this.segments = segments == null ? new ArrayList<>() : segments; }
    public AccountType getAccountType() { return accountType; }
    public void setAccountType(AccountType accountType) { this.accountType = accountType; }
    public boolean isAllowPosting() { return allowPosting; }
    public void setAllowPosting(boolean allowPosting) { this.allowPosting = allowPosting; }
    public boolean isAllowBudgeting() { return allowBudgeting; }
    public void setAllowBudgeting(boolean allowBudgeting) { this.allowBudgeting = allowBudgeting; }
    @JsonProperty("isEnabled")
    public boolean isEnabled() { return isEnabled; }
    public void setEnabled(boolean enabled) { isEnabled = enabled; }
}
