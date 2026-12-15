package com.erp.api.modules.gl;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "gl_journal_categories", indexes = {
        @Index(name = "ix_gl_jcat_code", columnList = "code", unique = true)
})
public class JournalCategory extends AuditableEntity {
    @Column(nullable = false, length = 30, unique = true)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
}
