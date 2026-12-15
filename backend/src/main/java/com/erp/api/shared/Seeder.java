package com.erp.api.shared;

import com.erp.api.modules.org.Currency;
import com.erp.api.modules.org.CurrencyRepository;
import com.erp.api.modules.platform.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@Order(1)
public class Seeder implements ApplicationRunner {
    private final CurrencyRepository currencies;
    private final RoleRepository roles;
    private final AppUserRepository users;
    private final UserRoleAssignmentRepository assignments;
    private final PasswordEncoder passwordEncoder;

    @Value("${erp.database.auto-migrate:true}")
    private boolean autoMigrate;

    @Value("${erp.security.require-mfa-for-admins:true}")
    private boolean requireMfaForAdmins;

    @Value("${erp.seed.admin-email:admin@erp.local}")
    private String adminEmail;

    @Value("${erp.seed.admin-password:Admin@12345}")
    private String adminPassword;

    public Seeder(
            CurrencyRepository currencies,
            RoleRepository roles,
            AppUserRepository users,
            UserRoleAssignmentRepository assignments,
            PasswordEncoder passwordEncoder
    ) {
        this.currencies = currencies;
        this.roles = roles;
        this.users = users;
        this.assignments = assignments;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!autoMigrate) return;

        if (currencies.count() == 0) {
            currencies.saveAll(List.of(
                    currency("SAR", "Saudi Riyal", "SAR"),
                    currency("USD", "US Dollar", "$"),
                    currency("EUR", "Euro", "€")
            ));
        }

        Role superAdmin = roles.findByCode("SUPER_ADMIN").orElseGet(() -> {
            Role r = new Role();
            r.setCode("SUPER_ADMIN");
            r.setName("Super Admin");
            r.setRequiresMfa(requireMfaForAdmins);
            Role saved = roles.save(r);
            saved.getPermissions().add(new RolePermission(saved.getId(), Perm.ALL));
            return roles.save(saved);
        });

        if (adminEmail != null && !adminEmail.isBlank() && adminPassword != null && !adminPassword.isBlank() && users.count() == 0) {
            AppUser admin = new AppUser();
            admin.setUserName(adminEmail);
            admin.setEmail(adminEmail);
            admin.setFullName("System Administrator");
            admin.setEmailConfirmed(true);
            admin.setPasswordHash(passwordEncoder.encode(adminPassword));
            AppUser saved = users.save(admin);

            UserRoleAssignment a = new UserRoleAssignment();
            a.setUserId(saved.getId());
            a.setRoleId(superAdmin.getId());
            a.setScopeType(ScopeType.Global);
            assignments.save(a);
        }
    }

    private static Currency currency(String code, String name, String symbol) {
        Currency c = new Currency();
        c.setCode(code);
        c.setName(name);
        c.setSymbol(symbol);
        return c;
    }
}
