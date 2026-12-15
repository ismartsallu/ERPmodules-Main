package com.erp.api.modules.platform;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/platform")
public class PlatformController {
    private final AppUserRepository users;
    private final RoleRepository roles;
    private final UserRoleAssignmentRepository assignments;
    private final AuditLogRepository auditLogs;
    private final CurrentUser currentUser;
    private final PasswordEncoder passwordEncoder;
    private final Optional<UserEmployeeLookup> employeeLookup;

    public PlatformController(
            AppUserRepository users,
            RoleRepository roles,
            UserRoleAssignmentRepository assignments,
            AuditLogRepository auditLogs,
            CurrentUser currentUser,
            PasswordEncoder passwordEncoder,
            Optional<UserEmployeeLookup> employeeLookup
    ) {
        this.users = users;
        this.roles = roles;
        this.assignments = assignments;
        this.auditLogs = auditLogs;
        this.currentUser = currentUser;
        this.passwordEncoder = passwordEncoder;
        this.employeeLookup = employeeLookup;
    }

    public record RoleInput(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 100) String name,
            String description,
            String[] permissions,
            boolean requiresMfa
    ) {}

    public record UserInput(
            @NotBlank @Email String email,
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Size(min = 10, message = "Password must be at least 10 characters.") String password
    ) {}

    public record SetPasswordInput(
            @NotBlank @Size(min = 10, message = "Password must be at least 10 characters.") String password
    ) {}

    public record AssignmentInput(@NotNull Long roleId, @NotNull ScopeType scopeType, Long scopeId) {}
    public record UserEmployeeInput(Long employeeId) {}

    @GetMapping("/me")
    public Map<String, Object> me() {
        Long uid = currentUser.getId();
        AppUser user = users.findById(uid).orElseThrow(NotFoundException::new);
        List<UserRoleAssignment> list = assignments.findByUserId(uid);
        List<Map<String, Object>> grants = new ArrayList<>();
        for (UserRoleAssignment a : list) {
            if (a.getRole() == null) continue;
            for (RolePermission p : a.getRole().getPermissions()) {
                Map<String, Object> g = new LinkedHashMap<>();
                g.put("permissionCode", p.getPermissionCode());
                g.put("scopeType", a.getScopeType());
                g.put("scopeId", a.getScopeId());
                grants.add(g);
            }
        }
        boolean mfaRequired = assignments.existsByUserIdAndRole_RequiresMfaTrue(uid);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", user.getId());
        out.put("email", user.getEmail());
        out.put("fullName", user.getFullName());
        out.put("grants", grants);
        out.put("mfaRequired", mfaRequired);
        out.put("mfaEnabled", user.isTwoFactorEnabled());
        return out;
    }

    @GetMapping("/permissions")
    @RequirePermission(Perm.MANAGE_USERS)
    public List<String> permissions() {
        return Perm.CATALOG;
    }

    @GetMapping("/roles")
    @RequirePermission(Perm.MANAGE_USERS)
    public List<Role> listRoles() {
        return roles.findAll();
    }

    @PostMapping("/roles")
    @RequirePermission(Perm.MANAGE_USERS)
    @Transactional
    public ResponseEntity<Role> createRole(@Valid @RequestBody RoleInput i) {
        Role r = new Role();
        r.setCode(i.code());
        r.setName(i.name());
        r.setDescription(i.description());
        r.setRequiresMfa(i.requiresMfa());
        Role saved = roles.save(r);
        applyPermissions(saved, i.permissions());
        saved = roles.save(saved);
        return ResponseEntity.created(URI.create("/api/platform/roles/" + saved.getId())).body(saved);
    }

    @PutMapping("/roles/{id}")
    @RequirePermission(Perm.MANAGE_USERS)
    @Transactional
    public Role updateRole(@PathVariable long id, @Valid @RequestBody RoleInput i) {
        Role r = roles.findById(id).orElseThrow(NotFoundException::new);
        r.setCode(i.code());
        r.setName(i.name());
        r.setDescription(i.description());
        r.setRequiresMfa(i.requiresMfa());
        applyPermissions(r, i.permissions());
        return roles.save(r);
    }

    @GetMapping("/users")
    @RequirePermission(Perm.MANAGE_USERS)
    public List<Map<String, Object>> listUsers() {
        Map<Long, UserEmployeeLookup.EmployeeSummary> empByUser = employeeLookup.map(UserEmployeeLookup::byUserIds).orElse(Map.of());
        return users.findAll().stream().map(u -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("email", u.getEmail());
            m.put("fullName", u.getFullName());
            m.put("lockoutEnd", u.getLockoutEnd());
            UserEmployeeLookup.EmployeeSummary e = empByUser.get(u.getId());
            if (e != null) {
                Map<String, Object> emp = new LinkedHashMap<>();
                emp.put("id", e.id());
                emp.put("employeeNumber", e.employeeNumber());
                emp.put("fullName", e.fullName());
                m.put("employee", emp);
            } else {
                m.put("employee", null);
            }
            return m;
        }).toList();
    }

    @GetMapping("/employees")
    @RequirePermission(Perm.MANAGE_USERS)
    public List<UserEmployeeLookup.EmployeeSummary> listEmployees() {
        return employeeLookup.map(UserEmployeeLookup::activeEmployees).orElse(List.of());
    }

    @PutMapping("/users/{id}/employee")
    @RequirePermission(Perm.MANAGE_USERS)
    @Transactional
    public ResponseEntity<Void> linkEmployee(@PathVariable long id, @RequestBody UserEmployeeInput i) {
        if (!users.existsById(id)) return ResponseEntity.notFound().build();
        employeeLookup.ifPresent(l -> l.linkUserToEmployee(id, i.employeeId()));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/lookup")
    public List<Map<String, Object>> lookupUsers() {
        return users.findActiveLookup(Instant.now()).stream().map(u -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("fullName", u.getFullName());
            return m;
        }).toList();
    }

    @PostMapping("/users")
    @RequirePermission(Perm.MANAGE_USERS)
    @Transactional
    public ResponseEntity<Map<String, Object>> createUser(@Valid @RequestBody UserInput i) {
        if (users.existsByEmailIgnoreCase(i.email())) {
            throw new DomainException("Email '" + i.email() + "' is already taken.");
        }
        AppUser u = new AppUser();
        u.setEmail(i.email());
        u.setUserName(i.email());
        u.setFullName(i.fullName());
        u.setEmailConfirmed(true);
        u.setPasswordHash(passwordEncoder.encode(i.password()));
        AppUser saved = users.save(u);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", saved.getId());
        body.put("email", saved.getEmail());
        body.put("fullName", saved.getFullName());
        return ResponseEntity.created(URI.create("/api/platform/users/" + saved.getId())).body(body);
    }

    @PutMapping("/users/{id}/password")
    @RequirePermission(Perm.MANAGE_USERS)
    @Transactional
    public ResponseEntity<Void> setPassword(@PathVariable long id, @Valid @RequestBody SetPasswordInput i) {
        AppUser u = users.findById(id).orElseThrow(NotFoundException::new);
        u.setPasswordHash(passwordEncoder.encode(i.password()));
        u.setSecurityStamp(UUID.randomUUID().toString());
        users.save(u);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/users/{id}/unlock")
    @RequirePermission(Perm.MANAGE_USERS)
    @Transactional
    public ResponseEntity<Void> unlock(@PathVariable long id) {
        AppUser u = users.findById(id).orElseThrow(NotFoundException::new);
        u.setLockoutEnd(null);
        u.setAccessFailedCount(0);
        users.save(u);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/{id}/assignments")
    @RequirePermission(Perm.MANAGE_USERS)
    public List<UserRoleAssignment> listAssignments(@PathVariable long id) {
        return assignments.findByUserId(id);
    }

    @PostMapping("/users/{id}/assignments")
    @RequirePermission(Perm.MANAGE_USERS)
    @Transactional
    public ResponseEntity<UserRoleAssignment> createAssignment(@PathVariable long id, @Valid @RequestBody AssignmentInput i) {
        if ((i.scopeType() == ScopeType.Global) != (i.scopeId() == null)) {
            throw new DomainException("ScopeId is required for scoped assignments and must be empty for Global.");
        }
        if (assignments.existsByUserIdAndRoleIdAndScopeTypeAndScopeId(id, i.roleId(), i.scopeType(), i.scopeId())) {
            throw new DomainException("Duplicate role assignment.");
        }
        UserRoleAssignment a = new UserRoleAssignment();
        a.setUserId(id);
        a.setRoleId(i.roleId());
        a.setScopeType(i.scopeType());
        a.setScopeId(i.scopeId());
        UserRoleAssignment saved = assignments.save(a);
        return ResponseEntity.created(URI.create("/api/platform/assignments/" + saved.getId())).body(saved);
    }

    @DeleteMapping("/assignments/{id}")
    @RequirePermission(Perm.MANAGE_USERS)
    @Transactional
    public ResponseEntity<Void> deleteAssignment(@PathVariable long id) {
        UserRoleAssignment a = assignments.findById(id).orElse(null);
        if (a == null) return ResponseEntity.notFound().build();
        assignments.delete(a);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/audit")
    @RequirePermission(Perm.VIEW_AUDIT)
    public List<AuditLog> audit(@RequestParam String table, @RequestParam(required = false) String recordId) {
        return auditLogs.search(table, recordId, PageRequest.of(0, 500));
    }

    private static void applyPermissions(Role role, String[] rawPerms) {
        List<String> perms = rawPerms == null ? List.of() : Arrays.asList(rawPerms);
        List<String> unknown = perms.stream().filter(p -> !Perm.CATALOG.contains(p)).toList();
        if (!unknown.isEmpty()) {
            throw new DomainException("Unknown permissions: " + String.join(", ", unknown));
        }
        Set<String> want = new LinkedHashSet<>(perms);
        role.getPermissions().removeIf(p -> !want.contains(p.getPermissionCode()));
        Set<String> existing = new HashSet<>();
        for (RolePermission rp : role.getPermissions()) existing.add(rp.getPermissionCode());
        for (String code : want) {
            if (!existing.contains(code)) {
                role.getPermissions().add(new RolePermission(role.getId(), code));
            }
        }
    }
}
