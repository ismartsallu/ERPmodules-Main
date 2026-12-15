package com.erp.api.modules.demo;

import com.erp.api.modules.platform.Perm;
import com.erp.api.security.RequirePermission;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/demo")
public class DemoController {
    private final DemoSeeder seeder;
    private final boolean showLogins;
    private final String userPassword;

    public DemoController(
            DemoSeeder seeder,
            @Value("${erp.demo.show-logins:false}") boolean showLogins,
            @Value("${erp.demo.user-password:Demo@12345}") String userPassword
    ) {
        this.seeder = seeder;
        this.showLogins = showLogins;
        this.userPassword = userPassword;
    }

    @GetMapping("/logins")
    public ResponseEntity<Map<String, Object>> logins() {
        if (!showLogins) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(Map.of(
                "password", userPassword,
                "users", UsersDemoStep.distinctRoleLogins()
        ));
    }

    @PostMapping("/seed")
    @RequirePermission(Perm.ALL)
    public Map<String, Object> seed() {
        boolean seeded = seeder.run();
        return Map.of(
                "seeded", seeded,
                "message", seeded ? "Demo data created." : "Demo data already present; nothing changed."
        );
    }
}
