package com.erp.api.modules.om;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "erp.jobs.enabled", havingValue = "true")
public class FulfilBackorderJob {
    private final FulfilService svc;

    public FulfilBackorderJob(FulfilService svc) {
        this.svc = svc;
    }

    @Scheduled(cron = "0 */15 * * * *", zone = "UTC")
    public void run() {
        svc.allocateBackorders(null, null, true);
    }
}
