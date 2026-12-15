package com.erp.api.modules.ar;

import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.modules.org.AccountingPeriodRepository;
import com.erp.api.modules.org.Ledger;
import com.erp.api.modules.org.LedgerRepository;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class ArExtrasDemoStep implements DemoStep {
    private final ArRecurringService recurring;
    private final ArRevaluationService reval;
    private final CustomerRepository customers;
    private final CustomerSiteRepository sites;
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;

    public ArExtrasDemoStep(
            ArRecurringService recurring,
            ArRevaluationService reval,
            CustomerRepository customers,
            CustomerSiteRepository sites,
            LedgerRepository ledgers,
            AccountingPeriodRepository periods
    ) {
        this.recurring = recurring;
        this.reval = reval;
        this.customers = customers;
        this.sites = sites;
        this.ledgers = ledgers;
        this.periods = periods;
    }

    @Override
    public int order() {
        return 285;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        List<Customer> allCust = customers.findAllByOrderByNumberAsc();
        if (!allCust.isEmpty()) {
            Customer target = allCust.stream()
                    .filter(cu -> cu.getName().contains("Faisaliah"))
                    .findFirst().orElse(allCust.get(0));
            long ruh = c.operatingUnits.get("ANT-RUH");
            Long siteId = sites.findByCustomerIdAndIsActiveTrueOrderByCodeAsc(target.getId()).stream()
                    .filter(s -> s.isBillTo() && s.getOperatingUnitId() == ruh)
                    .findFirst().map(CustomerSite::getId).orElse(null);
            if (siteId != null) {
                ArRecurringService.RecurringLineInput line = new ArRecurringService.RecurringLineInput(
                        ArLineType.Misc, null, "Monthly managed facility maintenance retainer",
                        BigDecimal.ONE, new BigDecimal("6500.00"), "VAT15", c.acc("41020")
                );
                recurring.save(new ArRecurringService.RecurringInput(
                        "Facility Maintenance Retainer - Al Faisaliah",
                        "MSA-2026-AFH", ruh, target.getId(), siteId, "SAR", target.getPaymentTermId(),
                        RecurringFrequency.Monthly, c.d(8, 1), c.d(12, 31), 5,
                        "Monthly recurring billing contract", List.of(line)
                ), null);
                recurring.generate(c.d(10, 15), null);
            }
        }

        Ledger ledger = ledgers.findById(c.ledgerId).orElse(null);
        long octPeriodId = c.periodByMonth.get(10);
        if (ledger != null) {
            periods.findById(octPeriodId).ifPresent(period -> {
                if (reval.activeRun(ledger.getId(), period.getId()) == null) {
                    try {
                        reval.run(ledger, period, "CORPORATE");
                    } catch (DomainException ignored) {
                    }
                }
            });
        }
    }
}
