package com.erp.api.modules.demo;

import com.erp.api.modules.ap.ApPeriod;
import com.erp.api.modules.ap.ApPeriodRepository;
import com.erp.api.modules.ap.ApPeriodStatus;
import org.springframework.stereotype.Component;

@Component
public class ApPeriodDemoStep implements DemoStep {
    private final ApPeriodRepository periods;

    public ApPeriodDemoStep(ApPeriodRepository periods) {
        this.periods = periods;
    }

    @Override
    public int order() {
        return 165;
    }

    @Override
    public void run(DemoContext c) {
        for (int month = 1; month <= 10; month++) {
            ApPeriod p = new ApPeriod();
            p.setLedgerId(c.ledgerId);
            p.setPeriodId(c.periodByMonth.get(month));
            p.setStatus(ApPeriodStatus.Open);
            periods.save(p);
        }
    }
}
