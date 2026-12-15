package com.erp.api.modules.hr;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.gl.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.workflow.*;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class PayrollRunService {
    private final PayrollRunRepository runsRepo;
    private final PayrollPeriodRepository periodsRepo;
    private final PayrollResultRepository resultsRepo;
    private final PayrollResultLineRepository resultLinesRepo;
    private final PayrollEntryRepository entriesRepo;
    private final EmployeeRepository employeesRepo;
    private final EmployeeLoanRepository loansRepo;
    private final SalaryComponentRepository compsRepo;
    private final HrSetupRepository setupsRepo;
    private final OperatingUnitRepository ousRepo;
    private final LedgerRepository ledgersRepo;
    private final AccountingPeriodRepository accPeriodsRepo;
    private final CodeCombinationRepository combosRepo;
    private final BankAccountRepository bankAcctsRepo;
    private final WorkflowInstanceRepository wfRepo;
    private final DocumentSequenceRepository seqs;
    private final NumberingService numbering;
    private final PayrollCalcService calc;
    private final WorkflowService wf;
    private final WorkflowPermServiceProxy wfPermCheck;
    private final JournalService journals;
    private final CoaService coa;
    private final PeriodGate gate;
    private final AccessService access;
    private final EntityManager em;

    public PayrollRunService(
            PayrollRunRepository runsRepo,
            PayrollPeriodRepository periodsRepo,
            PayrollResultRepository resultsRepo,
            PayrollResultLineRepository resultLinesRepo,
            PayrollEntryRepository entriesRepo,
            EmployeeRepository employeesRepo,
            EmployeeLoanRepository loansRepo,
            SalaryComponentRepository compsRepo,
            HrSetupRepository setupsRepo,
            OperatingUnitRepository ousRepo,
            LedgerRepository ledgersRepo,
            AccountingPeriodRepository accPeriodsRepo,
            CodeCombinationRepository combosRepo,
            BankAccountRepository bankAcctsRepo,
            WorkflowInstanceRepository wfRepo,
            DocumentSequenceRepository seqs,
            NumberingService numbering,
            PayrollCalcService calc,
            WorkflowService wf,
            JournalService journals,
            CoaService coa,
            PeriodGate gate,
            AccessService access,
            EntityManager em
    ) {
        this.runsRepo = runsRepo;
        this.periodsRepo = periodsRepo;
        this.resultsRepo = resultsRepo;
        this.resultLinesRepo = resultLinesRepo;
        this.entriesRepo = entriesRepo;
        this.employeesRepo = employeesRepo;
        this.loansRepo = loansRepo;
        this.compsRepo = compsRepo;
        this.setupsRepo = setupsRepo;
        this.ousRepo = ousRepo;
        this.ledgersRepo = ledgersRepo;
        this.accPeriodsRepo = accPeriodsRepo;
        this.combosRepo = combosRepo;
        this.bankAcctsRepo = bankAcctsRepo;
        this.wfRepo = wfRepo;
        this.seqs = seqs;
        this.numbering = numbering;
        this.calc = calc;
        this.wf = wf;
        this.wfPermCheck = new WorkflowPermServiceProxy(access);
        this.journals = journals;
        this.coa = coa;
        this.gate = gate;
        this.access = access;
        this.em = em;
    }

    private record WorkflowPermServiceProxy(AccessService access) {
        boolean canEmergency() { return access.can("WF.EMERGENCY"); }
    }

    @Transactional
    public String nextNumber(String docType, String prefix, LocalDate date) {
        if (seqs.findByDocumentType(docType).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(docType);
            seq.setPrefix(prefix);
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(docType, null, date);
    }

    public PayrollRun get(long id, String perm) {
        PayrollRun run = runsRepo.findById(id).orElseThrow(() -> new DomainException("Payroll run not found."));
        HrRules.ensureOuPayroll(access, ousRepo, perm, run.getOperatingUnitId());
        return run;
    }

    @Transactional
    public PayrollRun create(long periodId, Long ouId) {
        HrRules.ensureOuPayroll(access, ousRepo, PayrollPerm.RUN, ouId);
        PayrollPeriod period = periodsRepo.findById(periodId)
                .orElseThrow(() -> new DomainException("Payroll period not found."));
        if (period.getStatus() != PayrollPeriodStatus.Open) throw new DomainException("The payroll period is closed.");
        if (ouId != null && ousRepo.findById(ouId).filter(OperatingUnit::isActive).isEmpty()) {
            throw new DomainException("Operating unit not found or inactive.");
        }
        boolean clash = runsRepo.findByPeriodIdAndKindAndStatusNot(periodId, PayrollRunKind.Regular, PayrollRunStatus.Cancelled)
                .stream()
                .anyMatch(r -> ouId == null || r.getOperatingUnitId() == null || Objects.equals(r.getOperatingUnitId(), ouId));
        if (clash) throw new DomainException("A regular payroll run already exists for this period and operating unit.");

        PayrollRun run = new PayrollRun();
        run.setPeriodId(periodId);
        run.setOperatingUnitId(ouId);
        run.setKind(PayrollRunKind.Regular);
        run.setNumber(nextNumber(HrRules.RUN_DOC, "PR", period.getEndDate()));
        return runsRepo.save(run);
    }

    @Transactional
    public PayrollRun calculate(long id) {
        get(id, PayrollPerm.RUN);
        return calc.calculate(id);
    }

    @Transactional
    public PayrollRun cancel(long id) {
        PayrollRun run = get(id, PayrollPerm.RUN);
        if (run.getStatus() != PayrollRunStatus.Draft && run.getStatus() != PayrollRunStatus.Calculated) {
            throw new DomainException("Only draft or calculated runs can be cancelled.");
        }
        if (run.getWorkflowInstanceId() != null
                && wfRepo.findById(run.getWorkflowInstanceId()).map(w -> w.getStatus() == InstanceStatus.Pending).orElse(false)) {
            throw new DomainException("The run is awaiting approval.");
        }
        calc.release(id);
        run.setStatus(PayrollRunStatus.Cancelled);
        run.setEmployeeCount(0);
        run.setTotalEarnings(BigDecimal.ZERO);
        run.setTotalDeductions(BigDecimal.ZERO);
        run.setTotalNet(BigDecimal.ZERO);
        run.setTotalEmployerGosi(BigDecimal.ZERO);
        run.setTotalEosbAccrual(BigDecimal.ZERO);
        return runsRepo.save(run);
    }

    @Transactional
    public PayrollRun submit(long id, boolean emergency, String reason) {
        PayrollRun run = get(id, PayrollPerm.APPROVE);
        if (run.getStatus() != PayrollRunStatus.Calculated) {
            throw new DomainException("Only calculated runs can be submitted for approval.");
        }
        long errors = resultsRepo.countByRunIdAndStatus(id, PayrollResultStatus.Error);
        if (errors > 0) throw new DomainException(errors + " employee result(s) have errors; fix them and recalculate before approval.");
        if (run.getEmployeeCount() == 0) throw new DomainException("The run has no employees.");

        PayrollPeriod period = periodsRepo.findById(run.getPeriodId()).orElseThrow();
        List<Long> empIds = resultsRepo.findByRunId(id).stream().map(PayrollResult::getEmployeeId).toList();
        List<String> stale = new ArrayList<>();
        if (!empIds.isEmpty()) {
            for (Employee e : employeesRepo.findAllById(empIds)) {
                if ((e.getTerminationDate() != null && e.getTerminationDate().isBefore(period.getStartDate()))
                        || (e.getHireDate() != null && e.getHireDate().isAfter(period.getEndDate()))) {
                    stale.add(e.getEmployeeNumber());
                }
            }
        }
        if (!stale.isEmpty()) {
            throw new DomainException("Employment dates changed after calculation (" + String.join(", ", stale)
                    + "); recalculate the run before approval.");
        }
        if (emergency && !wfPermCheck.canEmergency()) throw new ForbiddenException();

        WorkflowInstance inst = wf.submit(HrRules.RUN_DOC, id, run.getTotalNet(), run.getOperatingUnitId(), emergency, reason);
        em.refresh(run);
        run.setWorkflowInstanceId(inst.getId());
        return runsRepo.save(run);
    }

    private record Ctx(PayrollRun run, PayrollPeriod period, HrSetup setup, Ledger ledger) {}

    private Ctx ctx(PayrollRun run) {
        PayrollPeriod period = periodsRepo.findById(run.getPeriodId()).orElseThrow();
        OperatingUnit ou = run.getOperatingUnitId() == null ? null : ousRepo.findById(run.getOperatingUnitId()).orElseThrow();
        HrSetup setup = setupsRepo.findAllByOrderByIdAsc().stream()
                .filter(s -> ou == null || s.getLegalEntityId() == ou.getLegalEntityId())
                .findFirst()
                .orElseThrow(() -> new DomainException("HR setup is missing for the legal entity."));
        Ledger ledger = ou != null ? ledgersRepo.findById(ou.getLedgerId()).orElseThrow()
                : ledgersRepo.findAll().stream()
                        .filter(l -> l.getLegalEntityId() == setup.getLegalEntityId())
                        .min(Comparator.comparingLong(Ledger::getId))
                        .orElseThrow(() -> new DomainException("The legal entity has no ledger."));
        return new Ctx(run, period, setup, ledger);
    }

    private long glPeriod(Ledger ledger, LocalDate date) {
        AccountingPeriod p = accPeriodsRepo.findByCalendar(ledger.getCalendarId(), null).stream()
                .filter(ap -> !ap.isAdjustment() && !ap.getStartDate().isAfter(date) && !ap.getEndDate().isBefore(date))
                .findFirst()
                .orElseThrow(() -> new DomainException("No accounting period for " + date + "."));
        gate.ensureOpen(ledger.getId(), date);
        return p.getId();
    }

    private long swapCostCentre(long coaId, long accountId, String cc, Map<Long, CodeCombination> cache,
                                Map<String, Long> swapped) {
        if (cc == null || cc.isBlank()) return accountId;
        String key = accountId + "|" + cc;
        if (swapped.containsKey(key)) return swapped.get(key);
        CodeCombination c = cache.get(accountId);
        if (c == null) throw new DomainException("Account " + accountId + " does not exist.");
        List<String> segs = c.getSegments();
        if (segs.size() < 2 || Objects.equals(segs.get(1), cc)) {
            swapped.put(key, accountId);
            return accountId;
        }
        List<String> copy = new ArrayList<>(segs);
        copy.set(1, cc);
        try {
            long id = coa.getOrCreateCombination(coaId, copy).getId();
            swapped.put(key, id);
            return id;
        } catch (DomainException e) {
            throw new DomainException("Cost centre '" + cc + "' cannot be used for payroll account " + c.getCode() + ": " + e.getMessage());
        }
    }

    @Transactional
    public PayrollRun post(long id, LocalDate accountingDate) {
        PayrollRun run = get(id, PayrollPerm.APPROVE);
        Ctx c = ctx(run);
        if (run.getStatus() != PayrollRunStatus.Approved) throw new DomainException("Only approved runs can be posted.");
        LocalDate date = accountingDate != null ? accountingDate : c.period().getEndDate();
        long glPeriod = glPeriod(c.ledger(), date);
        Long coaId = c.ledger().getCoaId();
        if (coaId == null) throw new DomainException("The ledger has no chart of accounts.");

        List<PayrollResult> results = resultsRepo.findByRunId(id);
        List<Long> rids = results.stream().map(PayrollResult::getId).toList();
        Map<Long, List<PayrollResultLine>> byResult = new HashMap<>();
        if (!rids.isEmpty()) {
            resultLinesRepo.findByResultIdInOrderBySeqAsc(rids)
                    .forEach(l -> byResult.computeIfAbsent(l.getResultId(), k -> new ArrayList<>()).add(l));
        }
        Map<Long, SalaryComponent> comps = new HashMap<>();
        compsRepo.findAll().forEach(x -> comps.put(x.getId(), x));
        HrSetup s = c.setup();

        Set<Long> acctIds = new HashSet<>(List.of(
                s.getPayrollPayableAccountId(), s.getDefaultExpenseAccountId(),
                s.getGosiPayableAccountId(), s.getGosiExpenseAccountId(),
                s.getEosbExpenseAccountId(), s.getEosbProvisionAccountId()
        ));
        comps.values().forEach(x -> {
            if (x.getExpenseAccountId() != null) acctIds.add(x.getExpenseAccountId());
            if (x.getLiabilityAccountId() != null) acctIds.add(x.getLiabilityAccountId());
        });
        Map<Long, CodeCombination> comboCache = new HashMap<>();
        combosRepo.findByIdIn(acctIds).forEach(cc -> comboCache.put(cc.getId(), cc));
        Map<String, Long> swapped = new HashMap<>();

        Map<Long, BigDecimal> net = new LinkedHashMap<>();
        for (PayrollResult r : results) {
            for (PayrollResultLine l : byResult.getOrDefault(r.getId(), List.of())) {
                SalaryComponent comp = comps.get(l.getComponentId());
                long expense = comp.getExpenseAccountId() != null ? comp.getExpenseAccountId() : s.getDefaultExpenseAccountId();
                if (l.getKind() == ComponentKind.Earning) {
                    net.merge(swapCostCentre(coaId, expense, r.getCostCentre(), comboCache, swapped), l.getAmount(), BigDecimal::add);
                } else if (comp.getLiabilityAccountId() != null) {
                    net.merge(comp.getLiabilityAccountId(), l.getAmount().negate(), BigDecimal::add);
                } else if (l.getCategory() == ComponentCategory.Gosi) {
                    net.merge(s.getGosiPayableAccountId(), l.getAmount().negate(), BigDecimal::add);
                } else if (l.getCategory() == ComponentCategory.Absence
                        || l.getCategory() == ComponentCategory.UnpaidLeave
                        || l.getCategory() == ComponentCategory.LeaveSalary) {
                    net.merge(swapCostCentre(coaId, expense, r.getCostCentre(), comboCache, swapped), l.getAmount().negate(), BigDecimal::add);
                } else {
                    throw new DomainException("Deduction component " + comp.getCode() + " has no liability account.");
                }
            }
            net.merge(s.getPayrollPayableAccountId(), r.getNet().negate(), BigDecimal::add);
            if (r.getEmployerGosi().compareTo(BigDecimal.ZERO) != 0) {
                net.merge(swapCostCentre(coaId, s.getGosiExpenseAccountId(), r.getCostCentre(), comboCache, swapped), r.getEmployerGosi(), BigDecimal::add);
                net.merge(s.getGosiPayableAccountId(), r.getEmployerGosi().negate(), BigDecimal::add);
            }
            if (r.getEosbAccrual().compareTo(BigDecimal.ZERO) != 0) {
                net.merge(swapCostCentre(coaId, s.getEosbExpenseAccountId(), r.getCostCentre(), comboCache, swapped), r.getEosbAccrual(), BigDecimal::add);
                net.merge(s.getEosbProvisionAccountId(), r.getEosbAccrual().negate(), BigDecimal::add);
            }
        }

        List<JournalService.JournalLineInput> jl = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> e : net.entrySet()) {
            BigDecimal v = e.getValue();
            if (v.compareTo(BigDecimal.ZERO) > 0) {
                jl.add(new JournalService.JournalLineInput(e.getKey(), v, BigDecimal.ZERO, "Payroll " + run.getNumber(), run.getNumber()));
            } else if (v.compareTo(BigDecimal.ZERO) < 0) {
                jl.add(new JournalService.JournalLineInput(e.getKey(), BigDecimal.ZERO, v.negate(), "Payroll " + run.getNumber(), run.getNumber()));
            }
        }
        if (jl.size() < 2) throw new DomainException("The run has nothing to post.");

        String ym = String.format(Locale.ROOT, "%04d-%02d", c.period().getYear(), c.period().getMonth());
        Journal j = journals.createAndPost(new JournalService.JournalInput(
                c.ledger().getId(), "Payroll " + run.getNumber() + " " + ym,
                "Payroll accrual for " + ym, JournalSources.PAYROLL, "PAYROLL",
                glPeriod, date, c.ledger().getCurrency(), null, null, false,
                jl, "HR", run.getNumber()
        ));
        run.setJournalId(j.getId());
        run.setStatus(PayrollRunStatus.Posted);

        Map<Long, BigDecimal> loanPaid = new HashMap<>();
        for (PayrollEntry pe : entriesRepo.findByPayrollRunId(id)) {
            if (pe.getLoanId() != null) loanPaid.merge(pe.getLoanId(), pe.getAmount(), BigDecimal::add);
        }
        for (Map.Entry<Long, BigDecimal> e : loanPaid.entrySet()) {
            EmployeeLoan loan = loansRepo.findById(e.getKey()).orElseThrow();
            loan.setOutstanding(BigDecimal.ZERO.max(loan.getOutstanding().subtract(e.getValue())));
            if (loan.getOutstanding().compareTo(BigDecimal.ZERO) == 0) loan.setStatus(LoanStatus.Settled);
            loansRepo.save(loan);
        }
        return runsRepo.save(run);
    }

    @Transactional
    public PayrollRun pay(long id, LocalDate paidOn) {
        PayrollRun run = get(id, PayrollPerm.APPROVE);
        Ctx c = ctx(run);
        if (run.getStatus() != PayrollRunStatus.Posted) throw new DomainException("Only posted runs can be marked paid.");
        Long bankId = c.setup().getPayrollBankAccountId();
        if (bankId == null) throw new DomainException("Set the payroll bank account in the HR setup first.");
        BankAccount bank = bankAcctsRepo.findById(bankId)
                .orElseThrow(() -> new DomainException("The payroll bank account was not found."));
        LocalDate date = paidOn != null ? paidOn : c.period().getPayDate();
        long glPeriod = glPeriod(c.ledger(), date);
        if (run.getTotalNet().compareTo(BigDecimal.ZERO) <= 0) throw new DomainException("Nothing to pay.");

        String ym = String.format(Locale.ROOT, "%04d-%02d", c.period().getYear(), c.period().getMonth());
        Journal j = journals.createAndPost(new JournalService.JournalInput(
                c.ledger().getId(), "Payroll payment " + run.getNumber(),
                "Salaries paid for " + ym, JournalSources.PAYROLL, "PAYROLL",
                glPeriod, date, c.ledger().getCurrency(), null, null, false,
                List.of(
                        new JournalService.JournalLineInput(c.setup().getPayrollPayableAccountId(), run.getTotalNet(), BigDecimal.ZERO, "Payroll " + run.getNumber(), run.getNumber()),
                        new JournalService.JournalLineInput(bank.getCashAccountId(), BigDecimal.ZERO, run.getTotalNet(), "Payroll " + run.getNumber(), run.getNumber())
                ),
                "HR", run.getNumber()
        ));
        run.setPaymentJournalId(j.getId());
        run.setPaidOn(date);
        run.setStatus(PayrollRunStatus.Paid);
        run = runsRepo.saveAndFlush(run);

        boolean openLeft = runsRepo.findByPeriodIdAndKindAndStatusNot(run.getPeriodId(), PayrollRunKind.Regular, PayrollRunStatus.Cancelled)
                .stream().anyMatch(r -> r.getStatus() != PayrollRunStatus.Paid);
        if (!openLeft) {
            PayrollPeriod period = periodsRepo.findById(run.getPeriodId()).orElseThrow();
            period.setStatus(PayrollPeriodStatus.Closed);
            periodsRepo.save(period);
        }
        return run;
    }
}
