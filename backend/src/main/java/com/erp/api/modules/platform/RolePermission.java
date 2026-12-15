package com.erp.api.modules.platform;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.io.Serializable;
import java.util.Objects;

@Entity
@Table(name = "platform_role_permissions")
@IdClass(RolePermission.Pk.class)
public class RolePermission {
    @Id
    @Column(name = "role_id")
    private Long roleId;

    @Id
    @Column(name = "permission_code", length = 100)
    private String permissionCode = "";

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "role_id", insertable = false, updatable = false)
    private Role role;

    public RolePermission() {}
    public RolePermission(Long roleId, String permissionCode) {
        this.roleId = roleId;
        this.permissionCode = permissionCode;
    }

    public Long getRoleId() { return roleId; }
    public void setRoleId(Long roleId) { this.roleId = roleId; }
    public String getPermissionCode() { return permissionCode; }
    public void setPermissionCode(String permissionCode) { this.permissionCode = permissionCode; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public static class Pk implements Serializable {
        private Long roleId;
        private String permissionCode;
        public Pk() {}
        public Pk(Long roleId, String permissionCode) { this.roleId = roleId; this.permissionCode = permissionCode; }
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Pk pk)) return false;
            return Objects.equals(roleId, pk.roleId) && Objects.equals(permissionCode, pk.permissionCode);
        }
        @Override public int hashCode() { return Objects.hash(roleId, permissionCode); }
    }
}
