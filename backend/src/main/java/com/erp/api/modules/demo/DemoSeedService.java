package com.erp.api.modules.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(10)
public class DemoSeedService implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoSeedService.class);

    private final DemoSeeder seeder;

    @Value("${erp.demo.seed:false}")
    private boolean seed;

    public DemoSeedService(DemoSeeder seeder) {
        this.seeder = seeder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!seed) return;
        try {
            seeder.run();
        } catch (Exception ex) {
            log.error("Demo data seeding failed; the database may hold partial demo data.", ex);
        }
    }
}
