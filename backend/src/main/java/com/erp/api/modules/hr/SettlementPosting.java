package com.erp.api.modules.hr;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.gl.*;
import com.erp.api.modules.org.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class SettlementPosting {
    public record Ctx(HrSetup setup, OperatingUnit ou) {}

    private final FinalSettlementRepository settlementsRepo;
    private final EmployeeRepository employeesRepo;
    private final DepartmentRepository departmentsRepo;
    private final HrSetupRepository setupsRepo;
    private final EmployeeLoanRepository loansRepo;
    private final SalaryComponentRepository compsRepo;
    private final LeaveTypeRepository leaveTypesRepo;
    private final LeaveEntryRepository leaveEntriesRepo;
    private final PayrollResultRepository resultsRepo;
    private final PayrollRunRepository runsRepo;
    private final OperatingUnitRepository ousRepo;
    private final LedgerRepository ledgersRepo;
    private final AccountingPeriodRepository accPeriodsRepo;
    private final CodeCombinationRepository combosRepo;
    private final BankAccountRepository bankAcctsRepo;
    private final JournalService journals;
    private final CoaService coa;

    public SettlementPosting(
            FinalSettlementRepository settlementsRepo,
            EmployeeRepository employeesRepo,
            DepartmentRepository departmentsRepo,
            HrSetupRepository setupsRepo,
            EmployeeLoanRepository loansRepo,
            SalaryComponentRepository compsRepo,
            LeaveTypeRepository leaveTypesRepo,
            LeaveEntryRepository leaveEntriesRepo,
            PayrollResultRepository resultsRepo,
            PayrollRunRepository runsRepo,
            OperatingUnitRepository ousRepo,
            LedgerRepository ledgersRepo,
            AccountingPeriodRepository accPeriodsRepo,
            CodeCombinationRepository combosRepo,
            BankAccountRepository bankAcctsRepo,
            JournalService journals,
            CoaService coa
    ) {
        this.settlementsRepo = settlementsRepo;
        this.employeesRepo = employeesRepo;
        this.departmentsRepo = departmentsRepo;
        this.setupsRepo = setupsRepo;
        this.loansRepo = loansRepo;
        this.compsRepo = compsRepo;
        this.leaveTypesRepo = leaveTypesRepo;
        this.leaveEntriesRepo = leaveEntriesRepo;
        this.resultsRepo = resultsRepo;
        this.runsRepo = runsRepo;
        this.ousRepo = ousRepo;
        this.ledgersRepo = ledgersRepo;
        this.accPeriodsRepo = accPeriodsRepo;
        this.combosRepo = combosRepo;
        this.bankAcctsRepo = bankAcctsRepo;
        this.journals = journals;
        this.coa = coa;
    }

    public Ctx context(Employee e, boolean required) {
        OperatingUnit ou = e.getOperatingUnitId() == null ? null
                : ousRepo.findById(e.getOperatingUnitId()).orElse(null);
        HrSetup setup = setupsRepo.findAllByOrderByIdAsc().stream()
                .filter(x -> ou == null || x.getLegalEntityId() == ou.getLegalEntityId())
                .findFirst().orElse(null);
        if (setup == null) {
            if (required) throw new DomainException("HR and payroll setup has not been configured for the employee's legal entity.");
            return null;
        }
        OperatingUnit effOu = ou != null ? ou
                : ousRepo.findAll().stream()
                        .filter(o -> o.getLegalEntityId() == setup.getLegalEntityId())
                        .min(Comparator.comparingLong(OperatingUnit::getId))
                        .orElseThrow(() -> new DomainException("The legal entity has no operating unit."));
        return new Ctx(setup, effOu);
    }

    public BigDecimal accruedProvision(long employeeId) {
        Map<Long, PayrollRunStatus> runStatuses = new HashMap<>();
        runsRepo.findAll().forEach(r -> runStatuses.put(r.getId(), r.getStatus()));
        return resultsRepo.findByEmployeeId(employeeId).stream()
                .filter(r -> {
                    PayrollRunStatus st = runStatuses.get(r.getRunId());
                    return st == PayrollRunStatus.Posted || st == PayrollRunStatus.Paid;
                })
                .map(PayrollResult::getEosbAccrual)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional
    public void approve(FinalSettlement s) {
        if (s.getStatus() != SettlementStatus.Draft) throw new DomainException("Only a draft settlement can be approved.");
        s.setStatus(SettlementStatus.Approved);
        settlementsRepo.saveAndFlush(s);
        try {
            post(s);
        } catch (DomainException ignored) {
            // Leaves Approved so posting can be retried once period/setup is ready.
        }
    }

    private long periodId(Ledger ledger, LocalDate date) {
        return accPeriodsRepo.findByCalendar(ledger.getCalendarId(), null).stream()
                .filter(p -> !p.isAdjustment() && !p.getStartDate().isAfter(date) && !p.getEndDate().isBefore(date))
                .findFirst()
                .map(AccountingPeriod::getId)
                .orElseThrow(() -> new DomainException("No accounting period covers " + date + "."));
    }

    private long withCostCentre(long ccid, String cc) {
        if (cc == null || cc.isBlank()) return ccid;
        CodeCombination c = combosRepo.findById(ccid).orElseThrow();
        if (c.getSegments().size() < 2 || Objects.equals(c.getSegments().get(1), cc)) return ccid;
        List<String> seg = new ArrayList<>(c.getSegments());
        seg.set(1, cc);
        return coa.getOrCreateCombination(c.getCoaId(), seg).getId();
    }

    @Transactional
    public void post(FinalSettlement s) {
        if (s.getStatus() != SettlementStatus.Approved) throw new DomainException("Only an approved settlement can be posted.");
        Employee e = employeesRepo.findById(s.getEmployeeId()).orElseThrow();
        Ctx cx = context(e, true);
        HrSetup setup = cx.setup();
        Ledger ledger = ledgersRepo.findById(cx.ou().getLedgerId()).orElseThrow();
        long period = periodId(ledger, s.getTerminationDate());
        String cc = e.getCostCentre() != null ? e.getCostCentre()
                : (e.getDepartmentId() == null ? null : departmentsRepo.findById(e.getDepartmentId()).map(Department::getCostCentre).orElse(null));

        Map<Long, SalaryComponent> comps = new HashMap<>();
        compsRepo.findAll().forEach(c -> comps.put(c.getId(), c));
        List<EmployeeLoan> loans = loansRepo.findByEmployeeIdAndStatus(e.getId(), LoanStatus.Active);
        BigDecimal loanTotal = loans.stream().map(EmployeeLoan::getOutstanding).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (s.getDeductions().compareTo(loanTotal) < 0) {
            throw new DomainException("Deductions no longer cover the outstanding loans: recalculate the settlement.");
        }
        BigDecimal provision = s.getEosbAmount().min(accruedProvision(e.getId()));

        List<JournalService.JournalLineInput> lines = new ArrayList<>();
        if (provision.compareTo(BigDecimal.ZERO) > 0) {
            lines.add(new JournalService.JournalLineInput(setup.getEosbProvisionAccountId(), provision, BigDecimal.ZERO, "EOSB provision utilised", s.getNumber()));
        }
        BigDecimal eosbRest = s.getEosbAmount().subtract(provision);
        if (eosbRest.compareTo(BigDecimal.ZERO) > 0) {
            lines.add(new JournalService.JournalLineInput(withCostCentre(setup.getEosbExpenseAccountId(), cc), eosbRest, BigDecimal.ZERO, "EOSB expense above provision", s.getNumber()));
        }
        long general = withCostCentre(setup.getDefaultExpenseAccountId(), cc);
        if (s.getLeaveAmount().compareTo(BigDecimal.ZERO) > 0) {
            lines.add(new JournalService.JournalLineInput(general, s.getLeaveAmount(), BigDecimal.ZERO, "Unused leave settlement", s.getNumber()));
        }
        if (s.getOtherEarnings().compareTo(BigDecimal.ZERO) > 0) {
            lines.add(new JournalService.JournalLineInput(general, s.getOtherEarnings(), BigDecimal.ZERO, "Final month salary / other dues", s.getNumber()));
        }
        for (EmployeeLoan l : loans) {
            SalaryComponent c = comps.get(l.getComponentId());
            if (c.getLiabilityAccountId() == null) {
                throw new DomainException("Loan component " + c.getCode() + " has no liability account.");
            }
            if (l.getOutstanding().compareTo(BigDecimal.ZERO) > 0) {
                lines.add(new JournalService.JournalLineInput(c.getLiabilityAccountId(), BigDecimal.ZERO, l.getOutstanding(), "Loan " + l.getNumber() + " settled", s.getNumber()));
            }
        }
        BigDecimal otherDed = s.getDeductions().subtract(loanTotal);
        if (otherDed.compareTo(BigDecimal.ZERO) > 0) {
            lines.add(new JournalService.JournalLineInput(general, BigDecimal.ZERO, otherDed, "Other settlement deductions", s.getNumber()));
        }
        if (s.getNetAmount().compareTo(BigDecimal.ZERO) > 0) {
            lines.add(new JournalService.JournalLineInput(setup.getPayrollPayableAccountId(), BigDecimal.ZERO, s.getNetAmount(), "Net settlement payable", s.getNumber()));
        }

        Journal j = journals.createAndPost(new JournalService.JournalInput(
                ledger.getId(), "Final settlement " + s.getNumber(),
                "End of service " + e.getEmployeeNumber() + " " + e.getFullName(),
                JournalSources.PAYROLL, null, period, s.getTerminationDate(),
                ledger.getCurrency(), null, null, false, lines, "HR", s.getNumber()
        ));

        for (LeaveType lt : leaveTypesRepo.findByKind(LeaveKind.Annual)) {
            BigDecimal bal = leaveEntriesRepo.findByEmployeeIdAndLeaveTypeId(e.getId(), lt.getId()).stream()
                    .filter(x -> !x.getDate().isAfter(s.getTerminationDate()))
                    .map(LeaveEntry::getDays).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (bal.compareTo(BigDecimal.ZERO) > 0) {
                LeaveEntry le = new LeaveEntry();
                le.setEmployeeId(e.getId());
                le.setLeaveTypeId(lt.getId());
                le.setDate(s.getTerminationDate());
                le.setKind(LeaveEntryKind.Settlement);
                le.setDays(bal.negate());
                le.setReference(s.getNumber());
                leaveEntriesRepo.save(le);
            }
        }
        for (EmployeeLoan l : loans) {
            l.setOutstanding(BigDecimal.ZERO);
            l.setStatus(LoanStatus.Settled);
            loansRepo.save(l);
        }
        s.setJournalId(j.getId());
        s.setStatus(SettlementStatus.Posted);
        settlementsRepo.save(s);
    }

    @Transactional
    public void pay(FinalSettlement s, LocalDate paidOn) {
        if (s.getStatus() != SettlementStatus.Posted) throw new DomainException("Only a posted settlement can be paid.");
        Employee e = employeesRepo.findById(s.getEmployeeId()).orElseThrow();
        Ctx cx = context(e, true);
        Ledger ledger = ledgersRepo.findById(cx.ou().getLedgerId()).orElseThrow();
        if (s.getNetAmount().compareTo(BigDecimal.ZERO) > 0) {
            Long bankId = cx.setup().getPayrollBankAccountId();
            BankAccount bank = bankId == null ? null : bankAcctsRepo.findById(bankId).orElse(null);
            if (bank == null) throw new DomainException("Set the payroll bank account in the HR setup before paying.");
            journals.createAndPost(new JournalService.JournalInput(
                    ledger.getId(), "Final settlement payment " + s.getNumber(),
                    "Payment " + e.getEmployeeNumber() + " " + e.getFullName(),
                    JournalSources.PAYROLL, null, periodId(ledger, paidOn), paidOn,
                    ledger.getCurrency(), null, null, false,
                    List.of(
                            new JournalService.JournalLineInput(cx.setup().getPayrollPayableAccountId(), s.getNetAmount(), BigDecimal.ZERO, "Settlement paid", s.getNumber()),
                            new JournalService.JournalLineInput(bank.getCashAccountId(), BigDecimal.ZERO, s.getNetAmount(), "Bank", s.getNumber())
                    ),
                    "HR", s.getNumber()
            ));
        }
        s.setPaidOn(paidOn);
        s.setStatus(SettlementStatus.Paid);
        settlementsRepo.save(s);
    }
}
