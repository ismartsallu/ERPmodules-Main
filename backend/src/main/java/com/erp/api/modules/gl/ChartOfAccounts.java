package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;

@Entity
@Table(name = "gl_charts_of_accounts", indexes = {
        @Index(name = "ix_gl_coa_code", columnList = "code", unique = true)
})
public class ChartOfAccounts extends AuditableEntity {
    @Column(nullable = false, length = 30, unique = true)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(nullable = false, length = 1)
    private String delimiter = ".";

    @Column(name = "is_frozen", nullable = false)
    @JsonProperty("isFrozen")
    private boolean isFrozen;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDelimiter() { return delimiter; }
    public void setDelimiter(String delimiter) { this.delimiter = delimiter; }
    @JsonProperty("isFrozen")
    public boolean isFrozen() { return isFrozen; }
    public void setFrozen(boolean frozen) { isFrozen = frozen; }
}
