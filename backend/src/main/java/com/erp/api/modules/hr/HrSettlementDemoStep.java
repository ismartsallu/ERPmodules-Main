package com.erp.api.modules.hr;

import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Component
public class HrSettlementDemoStep implements DemoStep {
    private final EmployeeRepository employees;
    private final HrChecklistService checklistSvc;
    private final SettlementService settlements;
    private final SettlementPosting posting;
    private final PayrollRunRepository runs;
    private final PayrollRunService runSvc;
    private final WpsService wps;

    public HrSettlementDemoStep(
            EmployeeRepository employees, HrChecklistService checklistSvc,
            SettlementService settlements, SettlementPosting posting,
            PayrollRunRepository runs, PayrollRunService runSvc,
            WpsService wps
    ) {
        this.employees = employees;
        this.checklistSvc = checklistSvc;
        this.settlements = settlements;
        this.posting = posting;
        this.runs = runs;
        this.runSvc = runSvc;
        this.wps = wps;
    }

    @Override
    public int order() {
        return 330;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        LocalDate termDate = c.d(9, 30);

        Employee target = employees.findByIsActiveTrueOrderByEmployeeNumberAsc().stream()
                .filter(e -> !"SA".equals(e.getNationality()) && e.getHireDate() != null)
                .filter(e -> {
                    long days = ChronoUnit.DAYS.between(e.getHireDate(), termDate);
                    return days >= 730 && days <= 1825;
                })
                .sorted(Comparator.comparing(Employee::getEmployeeNumber).reversed())
                .findFirst().orElse(null);

        if (target != null) {
            target.setStatus(EmployeeStatus.Terminated);
            target.setActive(false);
            target.setTerminationDate(termDate);
            target.setTerminationReason(TerminationReason.Resignation);
            target = employees.saveAndFlush(target);
            checklistSvc.open(target, ChecklistKind.Offboarding, null, termDate);

            try {
                FinalSettlement s = settlements.create(new SettlementService.SettlementInput(
                        target.getId(), "End of service resignation settlement as of Sept 30, 2026"
                ));
                posting.approve(s);
            } catch (DomainException ignored) {
            }
        }

        // Recalculate any open Calculated payroll runs (e.g. Oct 2026) so terminated employee is updated cleanly
        for (PayrollRun r : runs.findByStatus(PayrollRunStatus.Calculated)) {
            try {
                runSvc.calculate(r.getId());
            } catch (DomainException ignored) {
            }
        }

        // Generate WPS SIF file for the Paid September payroll run
        runs.findByStatus(PayrollRunStatus.Paid).stream()
                .max(Comparator.comparingLong(PayrollRun::getId))
                .ifPresent(paidRun -> {
                    try {
                        wps.generate(paidRun.getId(), "SIF");
                    } catch (DomainException ignored) {
                    }
                });
    }
}
