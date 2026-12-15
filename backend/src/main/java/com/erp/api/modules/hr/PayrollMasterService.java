package com.erp.api.modules.hr;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.gl.CodeCombinationRepository;
import com.erp.api.modules.org.LegalEntityRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.shared.DomainException;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class PayrollMasterService {
    public record PayrollSetupInput(
            long payrollPayableAccountId, long defaultExpenseAccountId,
            long gosiPayableAccountId, long gosiExpenseAccountId,
            long eosbExpenseAccountId, long eosbProvisionAccountId,
            Long payrollBankAccountId, int standardHoursPerDay, boolean overtimeOnBasicOnly,
            BigDecimal workdayOvertimeMultiplier, BigDecimal weekendOvertimeMultiplier,
            BigDecimal holidayOvertimeMultiplier, int monthDaysBasis,
            BigDecimal gosiSaudiEmployeePercent, BigDecimal gosiSaudiEmployerPercent,
            BigDecimal gosiNonSaudiEmployeePercent, BigDecimal gosiNonSaudiEmployerPercent,
            BigDecimal gosiMinBase, BigDecimal gosiMaxBase,
            String molEstablishmentId, String employerBankCode
    ) {}

    public record SalaryComponentInput(
            String code, String name, String nameAr, ComponentKind kind, ComponentCategory category,
            @JsonProperty("isRecurring") boolean isRecurring, boolean gosiApplicable,
            boolean eosbApplicable, boolean prorated, Long expenseAccountId, Long liabilityAccountId,
            int seq, @JsonProperty("isActive") Boolean isActive
    ) {}

    public record SalaryItemInput(long componentId, BigDecimal amount) {}
    public record SalaryChangeInput(LocalDate effectiveFrom, String reason, List<SalaryItemInput> items) {}
    public record PayrollEntryInput(long employeeId, long periodId, long componentId, BigDecimal amount, String note) {}
    public record EmployeeLoanInput(long employeeId, long componentId, BigDecimal amount, BigDecimal installmentAmount, LocalDate startDate) {}

    private static final Set<ComponentCategory> EARNING_CATS = EnumSet.of(
            ComponentCategory.Basic, ComponentCategory.Housing, ComponentCategory.Transport,
            ComponentCategory.OtherAllowance, ComponentCategory.Overtime, ComponentCategory.ShiftDifferential,
            ComponentCategory.LeaveSalary, ComponentCategory.Bonus, ComponentCategory.Commission
    );
    private static final Set<ComponentCategory> DEDUCTION_CATS = EnumSet.of(
            ComponentCategory.Gosi, ComponentCategory.Loan, ComponentCategory.Absence,
            ComponentCategory.UnpaidLeave, ComponentCategory.OtherDeduction
    );

    private final HrSetupRepository setupsRepo;
    private final SalaryComponentRepository compsRepo;
    private final EmployeeRepository employeesRepo;
    private final EmployeeSalaryRepository salariesRepo;
    private final GradeRepository gradesRepo;
    private final PayrollPeriodRepository periodsRepo;
    private final PayrollRunRepository runsRepo;
    private final PayrollEntryRepository entriesRepo;
    private final EmployeeLoanRepository loansRepo;
    private final LegalEntityRepository lesRepo;
    private final CodeCombinationRepository combosRepo;
    private final BankAccountRepository bankAcctsRepo;
    private final PayrollRunService runSvc;
    private final AccessService access;

    public PayrollMasterService(
            HrSetupRepository setupsRepo,
            SalaryComponentRepository compsRepo,
            EmployeeRepository employeesRepo,
            EmployeeSalaryRepository salariesRepo,
            GradeRepository gradesRepo,
            PayrollPeriodRepository periodsRepo,
            PayrollRunRepository runsRepo,
            PayrollEntryRepository entriesRepo,
            EmployeeLoanRepository loansRepo,
            LegalEntityRepository lesRepo,
            CodeCombinationRepository combosRepo,
            BankAccountRepository bankAcctsRepo,
            PayrollRunService runSvc,
            AccessService access
    ) {
        this.setupsRepo = setupsRepo;
        this.compsRepo = compsRepo;
        this.employeesRepo = employeesRepo;
        this.salariesRepo = salariesRepo;
        this.gradesRepo = gradesRepo;
        this.periodsRepo = periodsRepo;
        this.runsRepo = runsRepo;
        this.entriesRepo = entriesRepo;
        this.loansRepo = loansRepo;
        this.lesRepo = lesRepo;
        this.combosRepo = combosRepo;
        this.bankAcctsRepo = bankAcctsRepo;
        this.runSvc = runSvc;
        this.access = access;
    }

    public HrSetup getSetup(long legalEntityId) {
        return setupsRepo.findByLegalEntityId(legalEntityId).orElseGet(() -> {
            HrSetup s = new HrSetup();
            s.setLegalEntityId(legalEntityId);
            return s;
        });
    }

    @Transactional
    public HrSetup saveSetup(long legalEntityId, PayrollSetupInput i) {
        if (!lesRepo.existsById(legalEntityId)) throw new DomainException("Legal entity not found.");
        if (i.gosiMinBase().compareTo(i.gosiMaxBase()) > 0) {
            throw new DomainException("The GOSI minimum base cannot exceed the maximum.");
        }
        Set<Long> accts = Set.of(
                i.payrollPayableAccountId(), i.defaultExpenseAccountId(),
                i.gosiPayableAccountId(), i.gosiExpenseAccountId(),
                i.eosbExpenseAccountId(), i.eosbProvisionAccountId()
        );
        if (combosRepo.findByIdIn(accts).size() != accts.size()) {
            throw new DomainException("One of the GL accounts does not exist.");
        }
        if (i.payrollBankAccountId() != null) {
            BankAccount b = bankAcctsRepo.findById(i.payrollBankAccountId()).orElse(null);
            if (b == null || b.getLegalEntityId() != legalEntityId) {
                throw new DomainException("The payroll bank account does not belong to this legal entity.");
            }
        }
        HrSetup s = setupsRepo.findByLegalEntityId(legalEntityId).orElseGet(() -> {
            HrSetup n = new HrSetup();
            n.setLegalEntityId(legalEntityId);
            return n;
        });
        s.setPayrollPayableAccountId(i.payrollPayableAccountId());
        s.setDefaultExpenseAccountId(i.defaultExpenseAccountId());
        s.setGosiPayableAccountId(i.gosiPayableAccountId());
        s.setGosiExpenseAccountId(i.gosiExpenseAccountId());
        s.setEosbExpenseAccountId(i.eosbExpenseAccountId());
        s.setEosbProvisionAccountId(i.eosbProvisionAccountId());
        s.setPayrollBankAccountId(i.payrollBankAccountId());
        s.setStandardHoursPerDay(i.standardHoursPerDay());
        s.setOvertimeOnBasicOnly(i.overtimeOnBasicOnly());
        s.setWorkdayOvertimeMultiplier(i.workdayOvertimeMultiplier());
        s.setWeekendOvertimeMultiplier(i.weekendOvertimeMultiplier());
        s.setHolidayOvertimeMultiplier(i.holidayOvertimeMultiplier());
        s.setMonthDaysBasis(i.monthDaysBasis());
        s.setGosiSaudiEmployeePercent(i.gosiSaudiEmployeePercent());
        s.setGosiSaudiEmployerPercent(i.gosiSaudiEmployerPercent());
        s.setGosiNonSaudiEmployeePercent(i.gosiNonSaudiEmployeePercent());
        s.setGosiNonSaudiEmployerPercent(i.gosiNonSaudiEmployerPercent());
        s.setGosiMinBase(i.gosiMinBase());
        s.setGosiMaxBase(i.gosiMaxBase());
        s.setMolEstablishmentId(clean(i.molEstablishmentId()));
        s.setEmployerBankCode(clean(i.employerBankCode()));
        return setupsRepo.save(s);
    }

    @Transactional
    public SalaryComponent saveComponent(Long id, SalaryComponentInput i) {
        if (EARNING_CATS.contains(i.category()) && i.kind() != ComponentKind.Earning) {
            throw new DomainException("A " + i.category() + " component must be an earning.");
        }
        if (DEDUCTION_CATS.contains(i.category()) && i.kind() != ComponentKind.Deduction) {
            throw new DomainException("A " + i.category() + " component must be a deduction.");
        }
        if (i.expenseAccountId() != null && !combosRepo.existsById(i.expenseAccountId())) {
            throw new DomainException("GL account not found.");
        }
        if (i.liabilityAccountId() != null && !combosRepo.existsById(i.liabilityAccountId())) {
            throw new DomainException("GL account not found.");
        }
        SalaryComponent c = id == null ? new SalaryComponent()
                : compsRepo.findById(id).orElseThrow(() -> new DomainException("Component not found."));
        c.setCode(i.code().trim().toUpperCase(Locale.ROOT));
        c.setName(i.name());
        c.setNameAr(clean(i.nameAr()));
        c.setKind(i.kind());
        c.setCategory(i.category());
        c.setRecurring(i.isRecurring());
        c.setGosiApplicable(i.gosiApplicable());
        c.setEosbApplicable(i.eosbApplicable());
        c.setProrated(i.prorated());
        c.setExpenseAccountId(i.expenseAccountId());
        c.setLiabilityAccountId(i.liabilityAccountId());
        c.setSeq(i.seq());
        c.setActive(i.isActive() == null || i.isActive());
        return compsRepo.save(c);
    }

    public Employee employee(long id, String perm) {
        Employee e = employeesRepo.findById(id).orElseThrow(() -> new DomainException("Employee not found."));
        HrRules.ensureEmployeePayroll(access, perm, e);
        return e;
    }

    public Map<String, Object> salaries(long employeeId) {
        Employee emp = employee(employeeId, HrPerm.SALARY_VIEW);
        Map<Long, SalaryComponent> comps = new HashMap<>();
        compsRepo.findAll().forEach(c -> comps.put(c.getId(), c));

        List<Map<String, Object>> rows = salariesRepo.findByEmployeeId(employeeId).stream()
                .sorted(Comparator.comparing(EmployeeSalary::getEffectiveFrom).reversed()
                        .thenComparingInt(s -> comps.get(s.getComponentId()).getSeq()))
                .map(s -> {
                    SalaryComponent c = comps.get(s.getComponentId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", s.getId());
                    m.put("componentId", s.getComponentId());
                    m.put("componentCode", c.getCode());
                    m.put("componentName", c.getName());
                    m.put("kind", c.getKind().name());
                    m.put("amount", s.getAmount());
                    m.put("effectiveFrom", s.getEffectiveFrom());
                    m.put("effectiveTo", s.getEffectiveTo());
                    m.put("reason", s.getReason());
                    return m;
                }).toList();

        LocalDate today = HrRules.todayUtc();
        List<Map<String, Object>> current = rows.stream().filter(r -> {
            LocalDate from = (LocalDate) r.get("effectiveFrom");
            LocalDate to = (LocalDate) r.get("effectiveTo");
            return !from.isAfter(today) && (to == null || !to.isBefore(today));
        }).toList();
        BigDecimal gross = current.stream()
                .filter(r -> "Earning".equals(r.get("kind")))
                .map(r -> (BigDecimal) r.get("amount"))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return Map.of(
                "employee", Map.of("id", emp.getId(), "employeeNumber", emp.getEmployeeNumber(),
                        "fullName", emp.getFullName(), "jobTitle", emp.getJobTitle()),
                "history", rows,
                "current", current,
                "gross", gross
        );
    }

    @Transactional
    public Map<String, Object> changeSalary(long employeeId, SalaryChangeInput i) {
        Employee emp = employee(employeeId, HrPerm.SALARY_EDIT);
        if (i.items() == null || i.items().isEmpty()) throw new DomainException("Nothing to change.");
        if (i.items().stream().map(SalaryItemInput::componentId).distinct().count() != i.items().size()) {
            throw new DomainException("A component appears twice.");
        }
        Map<Long, SalaryComponent> comps = new HashMap<>();
        compsRepo.findAll().forEach(c -> comps.put(c.getId(), c));
        List<Long> ids = i.items().stream().map(SalaryItemInput::componentId).toList();
        List<EmployeeSalary> existing = salariesRepo.findByEmployeeIdAndComponentIdIn(employeeId, ids);

        for (SalaryItemInput item : i.items()) {
            SalaryComponent comp = comps.get(item.componentId());
            if (comp == null) throw new DomainException("Salary component not found.");
            if (!comp.isActive() || !comp.isRecurring()) {
                throw new DomainException(comp.getCode() + " is not an active recurring component.");
            }
            List<EmployeeSalary> mine = existing.stream().filter(s -> s.getComponentId() == item.componentId()).toList();
            if (mine.stream().anyMatch(s -> !s.getEffectiveFrom().isBefore(i.effectiveFrom()))) {
                throw new DomainException(comp.getCode() + ": a salary row starting on or after " + i.effectiveFrom() + " already exists.");
            }
            for (EmployeeSalary s : mine) {
                if (s.getEffectiveTo() == null || !s.getEffectiveTo().isBefore(i.effectiveFrom())) {
                    s.setEffectiveTo(i.effectiveFrom().minusDays(1));
                    salariesRepo.save(s);
                }
            }
            EmployeeSalary added = new EmployeeSalary();
            added.setEmployeeId(employeeId);
            added.setComponentId(item.componentId());
            added.setAmount(item.amount());
            added.setEffectiveFrom(i.effectiveFrom());
            added.setReason(clean(i.reason()));
            salariesRepo.save(added);
        }
        salariesRepo.flush();

        List<String> warnings = new ArrayList<>();
        if (emp.getGradeId() != null) {
            Grade grade = gradesRepo.findById(emp.getGradeId()).orElse(null);
            if (grade != null && grade.getMaxSalary().compareTo(BigDecimal.ZERO) > 0) {
                LocalDate asOf = i.effectiveFrom();
                BigDecimal basic = salariesRepo.findByEmployeeId(employeeId).stream()
                        .filter(s -> !s.getEffectiveFrom().isAfter(asOf) && (s.getEffectiveTo() == null || !s.getEffectiveTo().isBefore(asOf)))
                        .filter(s -> comps.get(s.getComponentId()).getCategory() == ComponentCategory.Basic)
                        .map(EmployeeSalary::getAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                if (basic.compareTo(grade.getMinSalary()) < 0 || basic.compareTo(grade.getMaxSalary()) > 0) {
                    warnings.add(String.format(Locale.ROOT,
                            "Basic salary %.2f is outside the grade %s band %.2f - %.2f.",
                            basic, grade.getCode(), grade.getMinSalary(), grade.getMaxSalary()));
                }
            }
        }
        return Map.of("warnings", warnings, "salaries", salaries(employeeId));
    }

    @Transactional
    public List<PayrollPeriod> generateYear(int year) {
        Set<Integer> have = new HashSet<>();
        periodsRepo.findByYearOrderByMonthAsc(year).forEach(p -> have.add(p.getMonth()));
        for (int m = 1; m <= 12; m++) {
            if (have.contains(m)) continue;
            LocalDate start = LocalDate.of(year, m, 1);
            LocalDate end = PayrollCalcService.endOfMonth(start);
            PayrollPeriod p = new PayrollPeriod();
            p.setYear(year);
            p.setMonth(m);
            p.setStartDate(start);
            p.setEndDate(end);
            p.setPayDate(end);
            periodsRepo.save(p);
        }
        return periodsRepo.findByYearOrderByMonthAsc(year);
    }

    @Transactional
    public PayrollPeriod setPeriodStatus(long id, boolean close) {
        PayrollPeriod p = periodsRepo.findById(id)
                .orElseThrow(() -> new DomainException("Payroll period not found."));
        if (close) {
            boolean openRun = runsRepo.findByPeriodIdAndKindAndStatusNot(id, PayrollRunKind.Regular, PayrollRunStatus.Cancelled)
                    .stream().anyMatch(r -> r.getStatus() != PayrollRunStatus.Paid);
            if (openRun) throw new DomainException("The period still has a payroll run that is not paid.");
            p.setStatus(PayrollPeriodStatus.Closed);
        } else {
            p.setStatus(PayrollPeriodStatus.Open);
        }
        return periodsRepo.save(p);
    }

    private void checkEntry(PayrollEntryInput i) {
        employee(i.employeeId(), PayrollPerm.RUN);
        SalaryComponent comp = compsRepo.findById(i.componentId())
                .orElseThrow(() -> new DomainException("Component not found."));
        if (!comp.isActive()) throw new DomainException("The component is inactive.");
        if (comp.getCategory() == ComponentCategory.Gosi || comp.getCategory() == ComponentCategory.Eosb
                || comp.getCategory() == ComponentCategory.Loan) {
            throw new DomainException(comp.getCategory() + " amounts are calculated, not entered.");
        }
        PayrollPeriod period = periodsRepo.findById(i.periodId())
                .orElseThrow(() -> new DomainException("Payroll period not found."));
        if (period.getStatus() != PayrollPeriodStatus.Open) throw new DomainException("The payroll period is closed.");
    }

    private PayrollEntry editableEntry(long id) {
        PayrollEntry e = entriesRepo.findById(id).orElseThrow(() -> new DomainException("Entry not found."));
        if (e.getLoanId() != null) throw new DomainException("Loan installments are generated by the run.");
        if (e.getStatus() == PayrollEntryStatus.Cancelled) throw new DomainException("The entry is cancelled.");
        if (e.getStatus() == PayrollEntryStatus.Processed && e.getPayrollRunId() != null) {
            PayrollRun r = runsRepo.findById(e.getPayrollRunId()).orElse(null);
            if (r == null || (r.getStatus() != PayrollRunStatus.Draft && r.getStatus() != PayrollRunStatus.Calculated)) {
                throw new DomainException("The entry was paid by a run that is already approved or posted.");
            }
        }
        return e;
    }

    @Transactional
    public PayrollEntry createEntry(PayrollEntryInput i) {
        checkEntry(i);
        PayrollEntry e = new PayrollEntry();
        e.setEmployeeId(i.employeeId());
        e.setPeriodId(i.periodId());
        e.setComponentId(i.componentId());
        e.setAmount(i.amount());
        e.setNote(clean(i.note()));
        return entriesRepo.save(e);
    }

    @Transactional
    public PayrollEntry updateEntry(long id, PayrollEntryInput i) {
        PayrollEntry e = editableEntry(id);
        if (e.getEmployeeId() != i.employeeId() || e.getPeriodId() != i.periodId()) {
            throw new DomainException("Employee and period cannot change; delete the entry and add a new one.");
        }
        checkEntry(i);
        e.setComponentId(i.componentId());
        e.setAmount(i.amount());
        e.setNote(clean(i.note()));
        return entriesRepo.save(e);
    }

    @Transactional
    public void deleteEntry(long id) {
        PayrollEntry e = editableEntry(id);
        employee(e.getEmployeeId(), PayrollPerm.RUN);
        entriesRepo.delete(e);
    }

    @Transactional
    public EmployeeLoan createLoan(EmployeeLoanInput i) {
        employee(i.employeeId(), PayrollPerm.RUN);
        SalaryComponent comp = compsRepo.findById(i.componentId())
                .orElseThrow(() -> new DomainException("Component not found."));
        if (comp.getKind() != ComponentKind.Deduction || !comp.isActive()) {
            throw new DomainException("The loan component must be an active deduction.");
        }
        if (i.installmentAmount().compareTo(i.amount()) > 0) {
            throw new DomainException("The installment cannot exceed the loan amount.");
        }
        EmployeeLoan loan = new EmployeeLoan();
        loan.setNumber(runSvc.nextNumber(HrRules.LOAN_DOC, "LN", i.startDate()));
        loan.setEmployeeId(i.employeeId());
        loan.setComponentId(i.componentId());
        loan.setAmount(i.amount());
        loan.setInstallmentAmount(i.installmentAmount());
        loan.setStartDate(i.startDate());
        loan.setOutstanding(i.amount());
        return loansRepo.save(loan);
    }

    @Transactional
    public EmployeeLoan cancelLoan(long id) {
        EmployeeLoan loan = loansRepo.findById(id).orElseThrow(() -> new DomainException("Loan not found."));
        employee(loan.getEmployeeId(), PayrollPerm.RUN);
        if (loan.getStatus() != LoanStatus.Active) throw new DomainException("Only active loans can be cancelled.");
        for (PayrollEntry pe : entriesRepo.findByLoanIdAndPayrollRunIdIsNotNull(id)) {
            PayrollRun r = runsRepo.findById(pe.getPayrollRunId()).orElse(null);
            if (r != null && (r.getStatus() == PayrollRunStatus.Draft
                    || r.getStatus() == PayrollRunStatus.Calculated
                    || r.getStatus() == PayrollRunStatus.Approved)) {
                throw new DomainException("An installment is in a payroll run; cancel that run first.");
            }
        }
        loan.setStatus(LoanStatus.Cancelled);
        return loansRepo.save(loan);
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
