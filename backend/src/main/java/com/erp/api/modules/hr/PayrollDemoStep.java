package com.erp.api.modules.hr;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.modules.gl.*;
import com.erp.api.modules.workflow.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Component
public class PayrollDemoStep implements DemoStep {
    private final PayrollMasterService master;
    private final PayrollRunService runs;
    private final SalaryComponentRepository comps;
    private final EmployeeRepository employees;
    private final BankAccountRepository bankAccts;
    private final CoaSegmentRepository segments;
    private final SegmentValueRepository segValues;
    private final ApprovalLimitRepository limits;
    private final WorkflowStepRepository wfSteps;
    private final WorkflowService wfSvc;

    public PayrollDemoStep(
            PayrollMasterService master, PayrollRunService runs,
            SalaryComponentRepository comps, EmployeeRepository employees,
            BankAccountRepository bankAccts, CoaSegmentRepository segments,
            SegmentValueRepository segValues, ApprovalLimitRepository limits,
            WorkflowStepRepository wfSteps, WorkflowService wfSvc
    ) {
        this.master = master;
        this.runs = runs;
        this.comps = comps;
        this.employees = employees;
        this.bankAccts = bankAccts;
        this.segments = segments;
        this.segValues = segValues;
        this.limits = limits;
        this.wfSteps = wfSteps;
        this.wfSvc = wfSvc;
    }

    @Override
    public int order() {
        return 320;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        ensureAccountValues(c.coaId);

        if (limits.findByDocumentType(HrRules.RUN_DOC).isEmpty()) {
            for (String title : List.of("HR Officer", "Finance Manager", "Chief Financial Officer", "Chief Executive Officer")) {
                ApprovalLimit al = new ApprovalLimit();
                al.setDocumentType(HrRules.RUN_DOC);
                al.setJobTitle(title);
                al.setMaxAmount(BigDecimal.valueOf(50_000_000L));
                limits.save(al);
            }
        }

        BankAccount rajhi = bankAccts.findByLegalEntityIdAndIsActiveTrueOrderByNameAsc(c.legalEntityId).stream()
                .filter(b -> b.getName().contains("Rajhi"))
                .findFirst().orElse(null);

        master.saveSetup(c.legalEntityId, new PayrollMasterService.PayrollSetupInput(
                c.acc("22030"), c.acc("52010"), c.acc("22040"), c.acc("52015"),
                c.acc("52016"), c.acc("22050"),
                rajhi == null ? null : rajhi.getId(),
                8, true,
                new BigDecimal("1.5000"), new BigDecimal("1.5000"), new BigDecimal("2.0000"),
                30,
                new BigDecimal("9.7500"), new BigDecimal("11.7500"),
                BigDecimal.ZERO, new BigDecimal("2.0000"),
                new BigDecimal("1500.00"), new BigDecimal("45000.00"),
                "1234567890", "RJHI"
        ));

        SalaryComponent basic = ensureComp("BASIC", "Basic Salary", "الراتب الأساسي", ComponentKind.Earning, ComponentCategory.Basic, true, true, true, true, c.acc("52010"), null, 10);
        SalaryComponent housing = ensureComp("HOUSING", "Housing Allowance", "بدل سكن", ComponentKind.Earning, ComponentCategory.Housing, true, true, true, true, c.acc("52010"), null, 20);
        SalaryComponent transport = ensureComp("TRANSPORT", "Transport Allowance", "بدل نقل", ComponentKind.Earning, ComponentCategory.Transport, true, false, true, true, c.acc("52010"), null, 30);
        ensureComp("OVERTIME", "Overtime", "عمل إضافي", ComponentKind.Earning, ComponentCategory.Overtime, false, false, false, false, c.acc("52010"), null, 40);
        ensureComp("SHIFT_DIFF", "Shift Differential", "بدل وردية", ComponentKind.Earning, ComponentCategory.ShiftDifferential, false, false, false, false, c.acc("52010"), null, 50);
        ensureComp("LEAVE_SALARY", "Leave Advance Pay", "راتب إجازة مقدم", ComponentKind.Earning, ComponentCategory.LeaveSalary, false, false, false, false, c.acc("52010"), null, 60);
        SalaryComponent bonus = ensureComp("BONUS", "Performance Bonus", "مكافأة أداء", ComponentKind.Earning, ComponentCategory.Bonus, false, false, false, false, c.acc("52010"), null, 70);
        SalaryComponent loan = ensureComp("LOAN", "Employee Loan Recovery", "قسط سلفة", ComponentKind.Deduction, ComponentCategory.Loan, false, false, false, false, null, c.acc("12040"), 80);
        ensureComp("GOSI", "GOSI Social Insurance", "التأمينات الاجتماعية", ComponentKind.Deduction, ComponentCategory.Gosi, false, false, false, false, null, c.acc("22040"), 90);
        ensureComp("ABSENCE", "Absence Deduction", "خصم غياب", ComponentKind.Deduction, ComponentCategory.Absence, false, false, false, false, c.acc("52010"), null, 100);
        ensureComp("UNPAID", "Unpaid Leave Deduction", "خصم إجازة بدون راتب", ComponentKind.Deduction, ComponentCategory.UnpaidLeave, false, false, false, false, c.acc("52010"), null, 110);

        Map<String, Integer> basePay = new LinkedHashMap<>();
        basePay.put("EMP-001", 32000); basePay.put("EMP-002", 26000); basePay.put("EMP-003", 19000);
        basePay.put("EMP-004", 12000); basePay.put("EMP-005", 8500);  basePay.put("EMP-006", 18000);
        basePay.put("EMP-007", 7500);  basePay.put("EMP-008", 7500);  basePay.put("EMP-009", 4500);
        basePay.put("EMP-010", 11500); basePay.put("EMP-011", 8000);  basePay.put("EMP-012", 6500);
        basePay.put("EMP-013", 16000);

        LocalDate jan1 = c.d(1, 1);
        for (Employee e : employees.findByIsActiveTrueOrderByEmployeeNumberAsc()) {
            Integer b = basePay.get(e.getEmployeeNumber());
            if (b == null) continue;
            BigDecimal bAmt = BigDecimal.valueOf(b);
            BigDecimal hAmt = bAmt.multiply(new BigDecimal("0.25"));
            BigDecimal tAmt = bAmt.multiply(new BigDecimal("0.10"));
            master.changeSalary(e.getId(), new PayrollMasterService.SalaryChangeInput(
                    jan1, "FY2026 initial compensation package",
                    List.of(
                            new PayrollMasterService.SalaryItemInput(basic.getId(), bAmt),
                            new PayrollMasterService.SalaryItemInput(housing.getId(), hAmt),
                            new PayrollMasterService.SalaryItemInput(transport.getId(), tAmt)
                    )
            ));
        }

        // Mid-year raise for EMP-007 effective July 1
        employees.findByEmployeeNumber("EMP-007").ifPresent(e7 -> master.changeSalary(
                e7.getId(), new PayrollMasterService.SalaryChangeInput(
                        c.d(7, 1), "Annual merit review +10%",
                        List.of(
                                new PayrollMasterService.SalaryItemInput(basic.getId(), BigDecimal.valueOf(8250)),
                                new PayrollMasterService.SalaryItemInput(housing.getId(), new BigDecimal("2062.50")),
                                new PayrollMasterService.SalaryItemInput(transport.getId(), new BigDecimal("825.00"))
                        )
                )
        ));

        List<PayrollPeriod> periods2026 = master.generateYear(2026);
        PayrollPeriod sep = periods2026.stream().filter(p -> p.getMonth() == 9).findFirst().orElseThrow();
        PayrollPeriod oct = periods2026.stream().filter(p -> p.getMonth() == 10).findFirst().orElseThrow();

        employees.findByEmployeeNumber("EMP-011").ifPresent(e11 -> master.createLoan(
                new PayrollMasterService.EmployeeLoanInput(e11.getId(), loan.getId(), BigDecimal.valueOf(6000), BigDecimal.valueOf(1000), c.d(9, 1))
        ));
        employees.findByEmployeeNumber("EMP-004").ifPresent(e4 -> master.createEntry(
                new PayrollMasterService.PayrollEntryInput(e4.getId(), sep.getId(), bonus.getId(), BigDecimal.valueOf(2500), "Q3 audit close excellence bonus")
        ));

        // Calculate, approve, post, and pay September 2026 payroll
        PayrollRun sepRun = runs.create(sep.getId(), null);
        sepRun = runs.calculate(sepRun.getId());
        sepRun = runs.submit(sepRun.getId(), true, "Demo data: approval bypass.");
        if (sepRun.getWorkflowInstanceId() != null) {
            for (WorkflowStep step : wfSteps.findByInstanceIdOrderBySeqAsc(sepRun.getWorkflowInstanceId())) {
                if (step.getStatus() == StepStatus.Pending) {
                    c.actAs(step.getApproverUserId());
                    wfSvc.act(step.getId(), "approve", "Approved", null);
                }
            }
            c.actAs(c.adminUserId);
        }
        sepRun = runs.post(sepRun.getId(), c.d(9, 30));
        runs.pay(sepRun.getId(), c.d(9, 30));

        // Calculate October 2026 payroll (left open in Calculated status)
        PayrollRun octRun = runs.create(oct.getId(), null);
        runs.calculate(octRun.getId());
    }

    private SalaryComponent ensureComp(
            String code, String name, String nameAr, ComponentKind kind, ComponentCategory cat,
            boolean recurring, boolean gosi, boolean eosb, boolean prorated,
            Long expAcct, Long liabAcct, int seq
    ) {
        return comps.findByCode(code).orElseGet(() -> master.saveComponent(null, new PayrollMasterService.SalaryComponentInput(
                code, name, nameAr, kind, cat, recurring, gosi, eosb, prorated, expAcct, liabAcct, seq, true
        )));
    }

    private void ensureAccountValues(long coaId) {
        CoaSegment acctSeg = segments.findByCoaIdOrderBySegmentNumAsc(coaId).stream()
                .filter(s -> s.getQualifier() == SegmentQualifier.NaturalAccount)
                .findFirst().orElse(null);
        if (acctSeg == null) return;
        List<SegmentValue> vals = segValues.findBySegmentIdOrderByValueAsc(acctSeg.getId());
        Map<String, SegmentValue> byVal = new HashMap<>();
        vals.forEach(v -> byVal.put(v.getValue(), v));

        addIfMissing(acctSeg.getId(), byVal, "12040", "Employee Advances & Loans", byVal.get("1000"), AccountType.Asset);
        addIfMissing(acctSeg.getId(), byVal, "22040", "GOSI Social Insurance Payable", byVal.get("2000"), AccountType.Liability);
        addIfMissing(acctSeg.getId(), byVal, "22050", "End of Service Benefits Provision", byVal.get("2000"), AccountType.Liability);
        addIfMissing(acctSeg.getId(), byVal, "52016", "End of Service Benefits Expense", byVal.get("5000"), AccountType.Expense);
    }

    private void addIfMissing(long segId, Map<String, SegmentValue> existing, String code, String desc, SegmentValue parent, AccountType type) {
        if (existing.containsKey(code)) return;
        SegmentValue sv = new SegmentValue();
        sv.setSegmentId(segId);
        sv.setValue(code);
        sv.setDescription(desc);
        sv.setParentId(parent == null ? null : parent.getId());
        sv.setAccountType(type);
        sv.setSummary(false);
        sv = segValues.save(sv);
        existing.put(code, sv);
    }
}
