package com.erp.api.modules.demo;

import com.erp.api.modules.platform.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Component
public class UsersDemoStep implements DemoStep {
    public record DemoUser(String email, String name, String role, String scope) {}

    public static final List<DemoUser> PEOPLE = List.of(
            new DemoUser("admin@demo.local", "Demo Administrator", "SUPER_ADMIN", "Global"),
            new DemoUser("ceo@demo.local", "Abdullah Al-Rashid", "FIN_MANAGER", "LE"),
            new DemoUser("cfo@demo.local", "Faisal Al-Otaibi", "FIN_MANAGER", "LE"),
            new DemoUser("finmgr@demo.local", "Mohammed Qureshi", "FIN_MANAGER", "LE"),
            new DemoUser("accountant@demo.local", "Noura Al-Harbi", "ACCOUNTANT", "LE"),
            new DemoUser("accountant2@demo.local", "Omar Siddiqui", "ACCOUNTANT", "LE"),
            new DemoUser("procurement@demo.local", "Khalid Al-Dossari", "BUYER", "RUH+JED"),
            new DemoUser("buyer@demo.local", "Sanjay Kumar", "BUYER", "RUH"),
            new DemoUser("buyer2@demo.local", "Yousef Al-Mutairi", "BUYER", "JED"),
            new DemoUser("store@demo.local", "Tariq Mahmood", "STOREKEEPER", "RUH"),
            new DemoUser("hr@demo.local", "Huda Al-Ghamdi", "HR_OFFICER", "LE")
    );

    public static List<Map<String, String>> distinctRoleLogins() {
        Set<String> seenRoles = new LinkedHashSet<>();
        List<Map<String, String>> out = new ArrayList<>();
        for (DemoUser p : PEOPLE) {
            if (seenRoles.add(p.role())) {
                out.add(Map.of("email", p.email(), "role", p.role()));
            }
        }
        return out;
    }

    private final RoleRepository roles;
    private final AppUserRepository users;
    private final UserRoleAssignmentRepository assignments;
    private final PasswordEncoder passwordEncoder;

    public UsersDemoStep(
            RoleRepository roles,
            AppUserRepository users,
            UserRoleAssignmentRepository assignments,
            PasswordEncoder passwordEncoder
    ) {
        this.roles = roles;
        this.users = users;
        this.assignments = assignments;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public int order() {
        return 30;
    }

    @Override
    @Transactional
    public void run(DemoContext c) {
        List<String> common = List.of(Perm.ORG_VIEW, "WF.USE", "HR.SELF_SERVICE");
        List<String> invBuyer = Perm.CATALOG.stream().filter(p -> p.startsWith("INV.") && !p.equals("INV.SETUP")).toList();
        List<String> invStore = Perm.CATALOG.stream().filter(p -> p.startsWith("INV.") && !p.equals("INV.SETUP") && !p.equals("INV.ITEM_MANAGE")).toList();

        record RoleDef(String code, String name, List<String> perms) {}
        List<RoleDef> defs = List.of(
                new RoleDef("FIN_MANAGER", "Finance Manager", concat(common, List.of(
                        "GL.VIEW", "GL.JOURNAL_ENTER", "GL.JOURNAL_POST", "GL.BUDGET_MANAGE", "GL.OPEN_PERIOD", "GL.CLOSE_PERIOD",
                        "TAX.VIEW", "TAX.MANAGE", "WF.ADMIN", "HR.VIEW", "VIEW_AUDIT", "PO.VIEW",
                        "AP.VIEW", "AP.INVOICE_ENTER", "AP.HOLD_RELEASE", "AP.PAY", "AP.PERIOD_CLOSE", "AP.SETUP",
                        "CM.VIEW", "CM.MANAGE", "CM.RECONCILE",
                        "AR.VIEW", "AR.CUSTOMER", "AR.TXN_ENTER", "AR.RECEIPT", "AR.ADJUST", "AR.PERIOD_CLOSE", "AR.SETUP", "AR.COLLECTIONS",
                        "OM.VIEW", "OM.HOLD_RELEASE", "ZATCA.VIEW", "ZATCA.MANAGE", "ZATCA.SUBMIT",
                        "HR.SALARY_VIEW", "PAY.VIEW", "PAY.APPROVE"
                ))),
                new RoleDef("ACCOUNTANT", "Accountant", concat(common, List.of(
                        "GL.VIEW", "GL.JOURNAL_ENTER", "TAX.VIEW", "PO.VIEW",
                        "AP.VIEW", "AP.INVOICE_ENTER", "CM.VIEW", "CM.RECONCILE",
                        "AR.VIEW", "AR.TXN_ENTER", "AR.RECEIPT", "AR.COLLECTIONS", "ZATCA.VIEW"
                ))),
                new RoleDef("BUYER", "Buyer", concat(common, invBuyer, List.of(
                        "PO.VIEW", "PO.SUPPLIER_MANAGE", "PO.REQ_ENTER", "PO.PO_ENTER", "PO.RECEIVE"
                ))),
                new RoleDef("STOREKEEPER", "Storekeeper", concat(common, invStore, List.of(
                        "PO.VIEW", "PO.REQ_ENTER", "PO.RECEIVE", "OM.VIEW", "OM.SHIP", "OM.RETURN"
                ))),
                new RoleDef("HR_OFFICER", "HR Officer", concat(common, List.of(
                        "HR.VIEW", "HR.MANAGE", "HR.TERMINATE", "HR.SALARY_VIEW", "HR.SALARY_EDIT", "HR.TIME", "HR.LEAVE_ADMIN",
                        "HR.SETUP", "PAY.VIEW", "PAY.RUN", "PAY.PAYSLIP", "PAY.SETUP", "CM.VIEW"
                )))
        );

        for (RoleDef d : defs) {
            Role role = roles.findByCode(d.code()).orElseGet(() -> {
                Role r = new Role();
                r.setCode(d.code());
                r.setName(d.name());
                r.setDescription("Demo role: " + d.name());
                return roles.save(r);
            });
            Set<String> existingPerms = new HashSet<>();
            role.getPermissions().forEach(rp -> existingPerms.add(rp.getPermissionCode()));
            for (String p : d.perms()) {
                if (Perm.CATALOG.contains(p) && existingPerms.add(p)) {
                    role.getPermissions().add(new RolePermission(role.getId(), p));
                }
            }
            role = roles.save(role);
            c.roles.put(d.code(), role.getId());
        }
        roles.findByCode("SUPER_ADMIN").ifPresent(r -> c.roles.put("SUPER_ADMIN", r.getId()));

        for (DemoUser p : PEOPLE) {
            AppUser u = users.findByEmailIgnoreCase(p.email()).orElseGet(() -> {
                AppUser nu = new AppUser();
                nu.setUserName(p.email());
                nu.setEmail(p.email());
                nu.setFullName(p.name());
                nu.setEmailConfirmed(true);
                nu.setPasswordHash(passwordEncoder.encode(c.getUserPassword()));
                return users.save(nu);
            });
            c.users.put(p.email(), u.getId());
            long roleId = c.roles.get(p.role());
            if ("Global".equals(p.scope())) {
                addAssignment(u.getId(), roleId, ScopeType.Global, null);
            } else if ("LE".equals(p.scope())) {
                addAssignment(u.getId(), roleId, ScopeType.LegalEntity, c.legalEntityId);
            } else {
                for (String ou : p.scope().split("\\+")) {
                    addAssignment(u.getId(), roleId, ScopeType.OperatingUnit, c.operatingUnits.get("ANT-" + ou));
                }
            }
        }
    }

    private void addAssignment(long userId, long roleId, ScopeType scope, Long scopeId) {
        UserRoleAssignment a = new UserRoleAssignment();
        a.setUserId(userId);
        a.setRoleId(roleId);
        a.setScopeType(scope);
        a.setScopeId(scopeId);
        assignments.save(a);
    }

    @SafeVarargs
    private static List<String> concat(List<String>... lists) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        for (List<String> l : lists) set.addAll(l);
        return new ArrayList<>(set);
    }
}
