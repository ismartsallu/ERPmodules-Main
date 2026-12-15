package com.erp.api.modules.platform;

import com.erp.api.shared.AuditableEntity;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "platform_roles", indexes = {
        @Index(name = "ix_platform_roles_code", columnList = "code", unique = true)
})
public class Role extends AuditableEntity {
    @Column(nullable = false, length = 50, unique = true)
    private String code = "";

    @Column(nullable = false, length = 100)
    private String name = "";

    @Column(length = 500)
    private String description;

    @Column(name = "requires_mfa", nullable = false)
    private boolean requiresMfa = false;

    @OneToMany(mappedBy = "role", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<RolePermission> permissions = new ArrayList<>();

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isRequiresMfa() { return requiresMfa; }
    public void setRequiresMfa(boolean requiresMfa) { this.requiresMfa = requiresMfa; }
    public List<RolePermission> getPermissions() { return permissions; }
    public void setPermissions(List<RolePermission> permissions) { this.permissions = permissions; }
}
