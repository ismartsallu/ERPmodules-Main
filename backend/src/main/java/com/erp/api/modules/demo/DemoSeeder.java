package com.erp.api.modules.demo;

import com.erp.api.modules.gl.CoaService;
import com.erp.api.modules.org.LegalEntityRepository;
import com.erp.api.modules.platform.UserRoleAssignment;
import com.erp.api.modules.platform.UserRoleAssignmentRepository;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class DemoSeeder {
    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    private final LegalEntityRepository legalEntities;
    private final UserRoleAssignmentRepository assignments;
    private final CoaService coaService;
    private final List<DemoStep> steps;
    private final String userPassword;
    private final ReentrantLock gate = new ReentrantLock();

    public DemoSeeder(
            LegalEntityRepository legalEntities,
            UserRoleAssignmentRepository assignments,
            CoaService coaService,
            List<DemoStep> steps,
            @Value("${erp.demo.user-password:Demo@12345}") String userPassword
    ) {
        this.legalEntities = legalEntities;
        this.assignments = assignments;
        this.coaService = coaService;
        this.steps = steps;
        this.userPassword = userPassword;
    }

    public boolean run() {
        gate.lock();
        try {
            if (legalEntities.findByCode("ANT").isPresent()) {
                log.info("Demo data already present (legal entity ANT exists); skipping.");
                return false;
            }
            long adminUserId = assignments.findAll().stream()
                    .filter(a -> a.getRole() != null && "SUPER_ADMIN".equals(a.getRole().getCode()))
                    .map(UserRoleAssignment::getUserId)
                    .min(Long::compareTo)
                    .orElseThrow(() -> new DomainException("Demo seeding needs the Super Admin user (erp.seed.admin-email) to exist."));

            DemoContext ctx = new DemoContext(coaService, userPassword);
            ctx.adminUserId = adminUserId;

            List<DemoStep> ordered = steps.stream()
                    .sorted(Comparator.comparingInt(DemoStep::order))
                    .toList();

            try {
                for (DemoStep step : ordered) {
                    ctx.actAs(ctx.adminUserId);
                    log.info("Demo step {}: {}", step.order(), step.getClass().getSimpleName());
                    step.run(ctx);
                }
            } finally {
                CurrentUser.clearActAs();
            }

            log.info("Demo data created for Al Noor Trading Co. (ANT).");
            return true;
        } finally {
            gate.unlock();
        }
    }
}
