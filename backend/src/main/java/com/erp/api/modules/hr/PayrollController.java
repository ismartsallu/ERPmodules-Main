package com.erp.api.modules.hr;

import com.erp.api.modules.org.OperatingUnit;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.ForbiddenException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/payroll")
public class PayrollController {
    public record PeriodYearInput(int year) {}
    public record PayrollRunInput(long periodId, Long operatingUnitId) {}
    public record RunSubmitInput(boolean emergency, String reason) {}
    public record RunPostInput(LocalDate accountingDate) {}
    public record RunPayInput(LocalDate paidOn) {}
    public record WpsGenerateInput(long runId, String format) {}

    private final PayrollMasterService masterSvc;
    private final PayrollRunService runSvc;
    private final PayrollPayslipService payslipSvc;
    private final WpsService wpsSvc;
    private final SalaryComponentRepository compsRepo;
    private final EmployeeRepository employeesRepo;
    private final EmployeeSalaryRepository salariesRepo;
    private final PayrollPeriodRepository periodsRepo;
    private final PayrollEntryRepository entriesRepo;
    private final EmployeeLoanRepository loansRepo;
    private final PayrollRunRepository runsRepo;
    private final PayrollResultRepository resultsRepo;
    private final PayrollResultLineRepository resultLinesRepo;
    private final DepartmentRepository deptsRepo;
    private final OperatingUnitRepository ousRepo;
    private final AccessService access;

    public PayrollController(
            PayrollMasterService masterSvc,
            PayrollRunService runSvc,
            PayrollPayslipService payslipSvc,
            WpsService wpsSvc,
            SalaryComponentRepository compsRepo,
            EmployeeRepository employeesRepo,
            EmployeeSalaryRepository salariesRepo,
            PayrollPeriodRepository periodsRepo,
            PayrollEntryRepository entriesRepo,
            EmployeeLoanRepository loansRepo,
            PayrollRunRepository runsRepo,
            PayrollResultRepository resultsRepo,
            PayrollResultLineRepository resultLinesRepo,
            DepartmentRepository deptsRepo,
            OperatingUnitRepository ousRepo,
            AccessService access
    ) {
        this.masterSvc = masterSvc;
        this.runSvc = runSvc;
        this.payslipSvc = payslipSvc;
        this.wpsSvc = wpsSvc;
        this.compsRepo = compsRepo;
        this.employeesRepo = employeesRepo;
        this.salariesRepo = salariesRepo;
        this.periodsRepo = periodsRepo;
        this.entriesRepo = entriesRepo;
        this.loansRepo = loansRepo;
        this.runsRepo = runsRepo;
        this.resultsRepo = resultsRepo;
        this.resultLinesRepo = resultLinesRepo;
        this.deptsRepo = deptsRepo;
        this.ousRepo = ousRepo;
        this.access = access;
    }

    // ---- setup
    @GetMapping("/setup")
    @RequirePermission(PayrollPerm.VIEW)
    public HrSetup getSetup(@RequestParam long legalEntityId) {
        return masterSvc.getSetup(legalEntityId);
    }

    @PutMapping("/setup")
    @RequirePermission(PayrollPerm.SETUP)
    public HrSetup saveSetup(
            @RequestParam long legalEntityId,
            @RequestBody PayrollMasterService.PayrollSetupInput i
    ) {
        return masterSvc.saveSetup(legalEntityId, i);
    }

    // ---- salary components
    @GetMapping("/components")
    @RequirePermission(PayrollPerm.VIEW)
    public List<SalaryComponent> listComponents() {
        return compsRepo.findAllByOrderBySeqAscCodeAsc();
    }

    @PostMapping("/components")
    @RequirePermission(PayrollPerm.SETUP)
    public ResponseEntity<SalaryComponent> createComponent(@RequestBody PayrollMasterService.SalaryComponentInput i) {
        SalaryComponent c = masterSvc.saveComponent(null, i);
        return ResponseEntity.created(URI.create("/api/payroll/components/" + c.getId())).body(c);
    }

    @PutMapping("/components/{id}")
    @RequirePermission(PayrollPerm.SETUP)
    public SalaryComponent updateComponent(
            @PathVariable long id,
            @RequestBody PayrollMasterService.SalaryComponentInput i
    ) {
        return masterSvc.saveComponent(id, i);
    }

    // ---- employees & salaries
    @GetMapping("/employees")
    public List<Map<String, Object>> listEmployees(@RequestParam(required = false) String q) {
        String perm = access.can(PayrollPerm.VIEW) ? PayrollPerm.VIEW : HrPerm.SALARY_VIEW;
        HrRules.VisibleScope v = HrRules.visiblePayroll(ousRepo, access, perm);
        String ql = (q == null || q.isBlank()) ? null : q.toLowerCase(Locale.ROOT);
        return employeesRepo.findAllByOrderByEmployeeNumberAsc().stream()
                .filter(v::canSee)
                .filter(e -> ql == null
                        || e.getEmployeeNumber().contains(q)
                        || e.getFullName().toLowerCase(Locale.ROOT).contains(ql))
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", e.getId());
                    m.put("name", e.getEmployeeNumber() + " - " + e.getFullName());
                    m.put("employeeNumber", e.getEmployeeNumber());
                    m.put("fullName", e.getFullName());
                    m.put("jobTitle", e.getJobTitle());
                    m.put("operatingUnitId", e.getOperatingUnitId());
                    m.put("isActive", e.isActive());
                    return m;
                }).toList();
    }

    @GetMapping("/salaries/summary")
    @RequirePermission(HrPerm.SALARY_VIEW)
    public List<Map<String, Object>> salarySummary(@RequestParam(required = false) String q) {
        HrRules.VisibleScope v = HrRules.visiblePayroll(ousRepo, access, HrPerm.SALARY_VIEW);
        LocalDate today = HrRules.todayUtc();
        String ql = (q == null || q.isBlank()) ? null : q.toLowerCase(Locale.ROOT);
        Map<Long, SalaryComponent> compMap = new HashMap<>();
        for (SalaryComponent c : compsRepo.findAll()) compMap.put(c.getId(), c);

        Map<Long, BigDecimal> basicMap = new HashMap<>();
        Map<Long, BigDecimal> grossMap = new HashMap<>();
        for (EmployeeSalary s : salariesRepo.findAll()) {
            if (s.getEffectiveFrom().isAfter(today)) continue;
            if (s.getEffectiveTo() != null && s.getEffectiveTo().isBefore(today)) continue;
            SalaryComponent c = compMap.get(s.getComponentId());
            if (c == null) continue;
            if (c.getCategory() == ComponentCategory.Basic) {
                basicMap.merge(s.getEmployeeId(), s.getAmount(), BigDecimal::add);
            }
            if (c.getKind() == ComponentKind.Earning) {
                grossMap.merge(s.getEmployeeId(), s.getAmount(), BigDecimal::add);
            }
        }

        return employeesRepo.findAllByOrderByEmployeeNumberAsc().stream()
                .filter(v::canSee)
                .filter(e -> ql == null
                        || e.getEmployeeNumber().contains(q)
                        || e.getFullName().toLowerCase(Locale.ROOT).contains(ql))
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", e.getId());
                    m.put("employeeNumber", e.getEmployeeNumber());
                    m.put("fullName", e.getFullName());
                    m.put("jobTitle", e.getJobTitle());
                    m.put("hireDate", e.getHireDate());
                    m.put("gosiType", e.getGosiType().name());
                    m.put("basic", basicMap.getOrDefault(e.getId(), BigDecimal.ZERO));
                    m.put("gross", grossMap.getOrDefault(e.getId(), BigDecimal.ZERO));
                    return m;
                }).toList();
    }

    @GetMapping("/employees/{id}/salaries")
    @RequirePermission(HrPerm.SALARY_VIEW)
    public Map<String, Object> employeeSalaries(@PathVariable long id) {
        return masterSvc.salaries(id);
    }

    @PostMapping("/employees/{id}/salaries")
    @RequirePermission(HrPerm.SALARY_EDIT)
    public Map<String, Object> changeSalary(
            @PathVariable long id,
            @RequestBody PayrollMasterService.SalaryChangeInput i
    ) {
        return masterSvc.changeSalary(id, i);
    }

    // ---- periods
    @GetMapping("/periods")
    @RequirePermission(PayrollPerm.VIEW)
    public List<Map<String, Object>> listPeriods(@RequestParam(required = false) Integer year) {
        List<PayrollPeriod> rows = year == null
                ? periodsRepo.findAllByOrderByYearDescMonthDesc()
                : periodsRepo.findByYearOrderByMonthAsc(year).stream()
                        .sorted(Comparator.comparingInt(PayrollPeriod::getMonth).reversed())
                        .toList();
        List<Long> ids = rows.stream().map(PayrollPeriod::getId).toList();
        Map<Long, List<String>> runsByPeriod = new HashMap<>();
        if (!ids.isEmpty()) {
            for (PayrollRun r : runsRepo.findByPeriodIdInAndStatusNot(ids, PayrollRunStatus.Cancelled)) {
                runsByPeriod.computeIfAbsent(r.getPeriodId(), k -> new ArrayList<>()).add(r.getStatus().name());
            }
        }
        return rows.stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("year", p.getYear());
            m.put("month", p.getMonth());
            m.put("name", String.format("%d-%02d", p.getYear(), p.getMonth()));
            m.put("startDate", p.getStartDate());
            m.put("endDate", p.getEndDate());
            m.put("payDate", p.getPayDate());
            m.put("status", p.getStatus().name());
            m.put("runStatuses", runsByPeriod.getOrDefault(p.getId(), List.of()));
            return m;
        }).toList();
    }

    @GetMapping("/periods/options")
    @RequirePermission(PayrollPerm.VIEW)
    public List<Map<String, Object>> periodOptions() {
        return periodsRepo.findAllByOrderByYearDescMonthDesc().stream()
                .map(p -> Map.<String, Object>of(
                        "id", p.getId(),
                        "name", String.format("%d-%02d", p.getYear(), p.getMonth())
                )).toList();
    }

    @PostMapping("/periods/generate")
    @RequirePermission(PayrollPerm.SETUP)
    public List<PayrollPeriod> generatePeriods(@RequestBody PeriodYearInput i) {
        return masterSvc.generateYear(i.year());
    }

    @PostMapping("/periods/{id}/close")
    @RequirePermission(PayrollPerm.APPROVE)
    public PayrollPeriod closePeriod(@PathVariable long id) {
        return masterSvc.setPeriodStatus(id, true);
    }

    @PostMapping("/periods/{id}/reopen")
    @RequirePermission(PayrollPerm.APPROVE)
    public PayrollPeriod reopenPeriod(@PathVariable long id) {
        return masterSvc.setPeriodStatus(id, false);
    }

    // ---- one-off entries
    @GetMapping("/entries")
    @RequirePermission(PayrollPerm.VIEW)
    public List<Map<String, Object>> listEntries(
            @RequestParam(required = false) Long periodId,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String status
    ) {
        HrRules.VisibleScope v = HrRules.visiblePayroll(ousRepo, access, PayrollPerm.VIEW);
        Map<Long, Employee> empMap = new HashMap<>();
        for (Employee e : employeesRepo.findAll()) {
            if (v.canSee(e)) empMap.put(e.getId(), e);
        }
        Map<Long, SalaryComponent> compMap = new HashMap<>();
        for (SalaryComponent c : compsRepo.findAll()) compMap.put(c.getId(), c);

        return entriesRepo.findAllByOrderByIdDesc().stream()
                .filter(e -> e.getLoanId() == null
                        && (periodId == null || e.getPeriodId() == periodId)
                        && (employeeId == null || e.getEmployeeId() == employeeId)
                        && empMap.containsKey(e.getEmployeeId())
                        && (status == null || status.isEmpty() || e.getStatus().name().equals(status)))
                .map(e -> {
                    Employee emp = empMap.get(e.getEmployeeId());
                    SalaryComponent c = compMap.get(e.getComponentId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", e.getId());
                    m.put("employeeId", e.getEmployeeId());
                    m.put("employeeNumber", emp.getEmployeeNumber());
                    m.put("employeeName", emp.getFullName());
                    m.put("periodId", e.getPeriodId());
                    m.put("componentId", e.getComponentId());
                    m.put("componentCode", c == null ? "" : c.getCode());
                    m.put("componentName", c == null ? "" : c.getName());
                    m.put("kind", c == null ? "" : c.getKind().name());
                    m.put("amount", e.getAmount());
                    m.put("note", e.getNote());
                    m.put("status", e.getStatus().name());
                    m.put("payrollRunId", e.getPayrollRunId());
                    return m;
                }).toList();
    }

    @PostMapping("/entries")
    @RequirePermission(PayrollPerm.RUN)
    public ResponseEntity<PayrollEntry> createEntry(@RequestBody PayrollMasterService.PayrollEntryInput i) {
        PayrollEntry e = masterSvc.createEntry(i);
        return ResponseEntity.created(URI.create("/api/payroll/entries/" + e.getId())).body(e);
    }

    @PutMapping("/entries/{id}")
    @RequirePermission(PayrollPerm.RUN)
    public PayrollEntry updateEntry(
            @PathVariable long id,
            @RequestBody PayrollMasterService.PayrollEntryInput i
    ) {
        return masterSvc.updateEntry(id, i);
    }

    @DeleteMapping("/entries/{id}")
    @RequirePermission(PayrollPerm.RUN)
    public ResponseEntity<Void> deleteEntry(@PathVariable long id) {
        masterSvc.deleteEntry(id);
        return ResponseEntity.noContent().build();
    }

    // ---- loans
    @GetMapping("/loans")
    @RequirePermission(PayrollPerm.VIEW)
    public List<Map<String, Object>> listLoans(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) String status
    ) {
        HrRules.VisibleScope v = HrRules.visiblePayroll(ousRepo, access, PayrollPerm.VIEW);
        Map<Long, Employee> empMap = new HashMap<>();
        for (Employee e : employeesRepo.findAll()) {
            if (v.canSee(e)) empMap.put(e.getId(), e);
        }
        Map<Long, SalaryComponent> compMap = new HashMap<>();
        for (SalaryComponent c : compsRepo.findAll()) compMap.put(c.getId(), c);

        return loansRepo.findAllByOrderByIdDesc().stream()
                .filter(l -> (employeeId == null || l.getEmployeeId() == employeeId)
                        && empMap.containsKey(l.getEmployeeId())
                        && (status == null || status.isEmpty() || l.getStatus().name().equals(status)))
                .map(l -> {
                    Employee emp = empMap.get(l.getEmployeeId());
                    SalaryComponent c = compMap.get(l.getComponentId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", l.getId());
                    m.put("number", l.getNumber());
                    m.put("employeeId", l.getEmployeeId());
                    m.put("employeeNumber", emp.getEmployeeNumber());
                    m.put("employeeName", emp.getFullName());
                    m.put("componentId", l.getComponentId());
                    m.put("componentName", c == null ? "" : c.getName());
                    m.put("amount", l.getAmount());
                    m.put("installmentAmount", l.getInstallmentAmount());
                    m.put("startDate", l.getStartDate());
                    m.put("outstanding", l.getOutstanding());
                    m.put("status", l.getStatus().name());
                    return m;
                }).toList();
    }

    @PostMapping("/loans")
    @RequirePermission(PayrollPerm.RUN)
    public ResponseEntity<EmployeeLoan> createLoan(@RequestBody PayrollMasterService.EmployeeLoanInput i) {
        EmployeeLoan l = masterSvc.createLoan(i);
        return ResponseEntity.created(URI.create("/api/payroll/loans/" + l.getId())).body(l);
    }

    @PostMapping("/loans/{id}/cancel")
    @RequirePermission(PayrollPerm.RUN)
    public EmployeeLoan cancelLoan(@PathVariable long id) {
        return masterSvc.cancelLoan(id);
    }

    // ---- runs
    @GetMapping("/runs")
    @RequirePermission(PayrollPerm.VIEW)
    public List<Map<String, Object>> listRuns(
            @RequestParam(required = false) Long periodId,
            @RequestParam(required = false) String status
    ) {
        HrRules.VisibleScope v = HrRules.visiblePayroll(ousRepo, access, PayrollPerm.VIEW);
        Map<Long, PayrollPeriod> periodMap = new HashMap<>();
        for (PayrollPeriod p : periodsRepo.findAll()) periodMap.put(p.getId(), p);
        Map<Long, OperatingUnit> ouMap = new HashMap<>();
        for (OperatingUnit ou : ousRepo.findAll()) ouMap.put(ou.getId(), ou);

        return runsRepo.findAllByOrderByIdDesc().stream()
                .filter(r -> (periodId == null || r.getPeriodId() == periodId)
                        && ((r.getOperatingUnitId() != null && v.ous().contains(r.getOperatingUnitId()))
                            || (v.includeNone() && r.getOperatingUnitId() == null))
                        && (status == null || status.isEmpty() || r.getStatus().name().equals(status)))
                .sorted(Comparator
                        .comparingInt((PayrollRun r) -> periodMap.get(r.getPeriodId()).getYear()).reversed()
                        .thenComparing(Comparator.comparingInt((PayrollRun r) -> periodMap.get(r.getPeriodId()).getMonth()).reversed())
                        .thenComparing(Comparator.comparingLong(PayrollRun::getId).reversed()))
                .map(r -> {
                    PayrollPeriod p = periodMap.get(r.getPeriodId());
                    OperatingUnit ou = r.getOperatingUnitId() == null ? null : ouMap.get(r.getOperatingUnitId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", r.getId());
                    m.put("number", r.getNumber());
                    m.put("periodId", r.getPeriodId());
                    m.put("year", p.getYear());
                    m.put("month", p.getMonth());
                    m.put("operatingUnitId", r.getOperatingUnitId());
                    m.put("operatingUnit", ou == null ? "All" : ou.getName());
                    m.put("kind", r.getKind().name());
                    m.put("status", r.getStatus().name());
                    m.put("employeeCount", r.getEmployeeCount());
                    m.put("totalEarnings", r.getTotalEarnings());
                    m.put("totalDeductions", r.getTotalDeductions());
                    m.put("totalNet", r.getTotalNet());
                    m.put("totalEmployerGosi", r.getTotalEmployerGosi());
                    m.put("totalEosbAccrual", r.getTotalEosbAccrual());
                    m.put("calculatedAt", r.getCalculatedAt());
                    m.put("paidOn", r.getPaidOn());
                    return m;
                }).toList();
    }

    @PostMapping("/runs")
    @RequirePermission(PayrollPerm.RUN)
    public ResponseEntity<PayrollRun> createRun(@RequestBody PayrollRunInput i) {
        PayrollRun r = runSvc.create(i.periodId(), i.operatingUnitId());
        return ResponseEntity.created(URI.create("/api/payroll/runs/" + r.getId())).body(r);
    }

    @GetMapping("/runs/{id}")
    @RequirePermission(PayrollPerm.VIEW)
    public Map<String, Object> getRun(@PathVariable long id) {
        PayrollRun r = runSvc.get(id, PayrollPerm.VIEW);
        PayrollPeriod p = periodsRepo.findById(r.getPeriodId()).orElseThrow();
        String ouName = r.getOperatingUnitId() == null ? "All"
                : ousRepo.findById(r.getOperatingUnitId()).map(OperatingUnit::getName).orElse("All");

        Map<Long, Employee> empMap = new HashMap<>();
        for (Employee e : employeesRepo.findAll()) empMap.put(e.getId(), e);
        Map<Long, Department> deptMap = new HashMap<>();
        for (Department d : deptsRepo.findAll()) deptMap.put(d.getId(), d);

        List<Map<String, Object>> results = resultsRepo.findByRunId(id).stream()
                .sorted(Comparator.comparing(x -> empMap.get(x.getEmployeeId()).getEmployeeNumber()))
                .map(x -> {
                    Employee e = empMap.get(x.getEmployeeId());
                    Department d = x.getDepartmentId() == null ? null : deptMap.get(x.getDepartmentId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", x.getId());
                    m.put("employeeId", x.getEmployeeId());
                    m.put("employeeNumber", e.getEmployeeNumber());
                    m.put("employeeName", e.getFullName());
                    m.put("department", d == null ? null : d.getName());
                    m.put("costCentre", x.getCostCentre());
                    m.put("payMethod", x.getPayMethod().name());
                    m.put("calendarDays", x.getCalendarDays());
                    m.put("paidDays", x.getPaidDays());
                    m.put("unpaidDays", x.getUnpaidDays());
                    m.put("earnings", x.getEarnings());
                    m.put("deductions", x.getDeductions());
                    m.put("net", x.getNet());
                    m.put("gosiBase", x.getGosiBase());
                    m.put("employeeGosi", x.getEmployeeGosi());
                    m.put("employerGosi", x.getEmployerGosi());
                    m.put("eosbAccrual", x.getEosbAccrual());
                    m.put("status", x.getStatus().name());
                    m.put("message", x.getMessage());
                    return m;
                }).toList();

        long errors = results.stream().filter(m -> "Error".equals(m.get("status"))).count();
        long warnings = results.stream().filter(m -> "Warning".equals(m.get("status"))).count();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", r.getId());
        out.put("number", r.getNumber());
        out.put("periodId", r.getPeriodId());
        out.put("year", p.getYear());
        out.put("month", p.getMonth());
        out.put("startDate", p.getStartDate());
        out.put("endDate", p.getEndDate());
        out.put("operatingUnitId", r.getOperatingUnitId());
        out.put("operatingUnit", ouName);
        out.put("kind", r.getKind().name());
        out.put("status", r.getStatus().name());
        out.put("workflowInstanceId", r.getWorkflowInstanceId());
        out.put("calculatedAt", r.getCalculatedAt());
        out.put("approvedAt", r.getApprovedAt());
        out.put("journalId", r.getJournalId());
        out.put("paymentJournalId", r.getPaymentJournalId());
        out.put("paidOn", r.getPaidOn());
        out.put("employeeCount", r.getEmployeeCount());
        out.put("totalEarnings", r.getTotalEarnings());
        out.put("totalDeductions", r.getTotalDeductions());
        out.put("totalNet", r.getTotalNet());
        out.put("totalEmployerGosi", r.getTotalEmployerGosi());
        out.put("totalEosbAccrual", r.getTotalEosbAccrual());
        out.put("errors", errors);
        out.put("warnings", warnings);
        out.put("results", results);
        return out;
    }

    @GetMapping("/runs/{id}/results/{resultId}")
    @RequirePermission(PayrollPerm.VIEW)
    public ResponseEntity<Map<String, Object>> getRunResult(@PathVariable long id, @PathVariable long resultId) {
        runSvc.get(id, PayrollPerm.VIEW);
        PayrollResult r = resultsRepo.findById(resultId).orElse(null);
        if (r == null || r.getRunId() != id) return ResponseEntity.notFound().build();
        Employee e = employeesRepo.findById(r.getEmployeeId()).orElseThrow();
        Map<String, Object> resMap = new LinkedHashMap<>();
        resMap.put("id", r.getId());
        resMap.put("employeeId", r.getEmployeeId());
        resMap.put("employeeNumber", e.getEmployeeNumber());
        resMap.put("employeeName", e.getFullName());
        resMap.put("payMethod", r.getPayMethod().name());
        resMap.put("calendarDays", r.getCalendarDays());
        resMap.put("paidDays", r.getPaidDays());
        resMap.put("unpaidDays", r.getUnpaidDays());
        resMap.put("earnings", r.getEarnings());
        resMap.put("deductions", r.getDeductions());
        resMap.put("net", r.getNet());
        resMap.put("gosiBase", r.getGosiBase());
        resMap.put("employeeGosi", r.getEmployeeGosi());
        resMap.put("employerGosi", r.getEmployerGosi());
        resMap.put("eosbAccrual", r.getEosbAccrual());
        resMap.put("costCentre", r.getCostCentre());
        resMap.put("status", r.getStatus().name());
        resMap.put("message", r.getMessage());

        Map<Long, SalaryComponent> compMap = new HashMap<>();
        for (SalaryComponent c : compsRepo.findAll()) compMap.put(c.getId(), c);
        List<Map<String, Object>> lines = resultLinesRepo.findByResultIdOrderBySeqAsc(resultId).stream()
                .map(l -> {
                    SalaryComponent c = compMap.get(l.getComponentId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", l.getId());
                    m.put("componentId", l.getComponentId());
                    m.put("componentCode", c == null ? "" : c.getCode());
                    m.put("componentName", c == null ? "" : c.getName());
                    m.put("nameAr", c == null ? null : c.getNameAr());
                    m.put("kind", l.getKind().name());
                    m.put("category", l.getCategory().name());
                    m.put("quantity", l.getQuantity());
                    m.put("rate", l.getRate());
                    m.put("amount", l.getAmount());
                    m.put("note", l.getNote());
                    return m;
                }).toList();
        return ResponseEntity.ok(Map.of("result", resMap, "lines", lines));
    }

    @PostMapping("/runs/{id}/calculate")
    @RequirePermission(PayrollPerm.RUN)
    public PayrollRun calculateRun(@PathVariable long id) {
        return runSvc.calculate(id);
    }

    @PostMapping("/runs/{id}/cancel")
    @RequirePermission(PayrollPerm.RUN)
    public PayrollRun cancelRun(@PathVariable long id) {
        return runSvc.cancel(id);
    }

    @PostMapping("/runs/{id}/submit")
    @RequirePermission(PayrollPerm.APPROVE)
    public PayrollRun submitRun(
            @PathVariable long id,
            @RequestBody(required = false) RunSubmitInput i
    ) {
        return runSvc.submit(id, i != null && i.emergency(), i == null ? null : i.reason());
    }

    @PostMapping("/runs/{id}/post")
    @RequirePermission(PayrollPerm.APPROVE)
    public PayrollRun postRun(
            @PathVariable long id,
            @RequestBody(required = false) RunPostInput i
    ) {
        return runSvc.post(id, i == null ? null : i.accountingDate());
    }

    @PostMapping("/runs/{id}/pay")
    @RequirePermission(PayrollPerm.APPROVE)
    public PayrollRun payRun(
            @PathVariable long id,
            @RequestBody(required = false) RunPayInput i
    ) {
        return runSvc.pay(id, i == null ? null : i.paidOn());
    }

    @PostMapping("/runs/{id}/email-payslips")
    @RequirePermission(PayrollPerm.PAYSLIP)
    public Map<String, Object> emailPayslips(@PathVariable long id) {
        return payslipSvc.emailRun(runSvc.get(id, PayrollPerm.PAYSLIP));
    }

    // ---- self-service & payslip pdf
    @GetMapping("/self/payslips")
    public List<Map<String, Object>> myPayslips() {
        return payslipSvc.myPayslips();
    }

    @GetMapping("/payslips/{resultId}/pdf")
    public ResponseEntity<byte[]> payslipPdf(@PathVariable long resultId) {
        PayrollPayslipService.PdfFile file = payslipSvc.pdf(resultId);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment().filename(file.fileName()).build());
        return ResponseEntity.ok().headers(headers).body(file.bytes());
    }

    // ---- WPS
    @GetMapping("/wps/runs")
    @RequirePermission(PayrollPerm.APPROVE)
    public List<Map<String, Object>> wpsRuns() {
        return wpsSvc.runs();
    }

    @GetMapping("/wps/validate")
    @RequirePermission(PayrollPerm.APPROVE)
    public WpsService.WpsCheck wpsValidate(@RequestParam long runId) {
        return wpsSvc.validate(runId);
    }

    @PostMapping("/wps/generate")
    @RequirePermission(PayrollPerm.APPROVE)
    public WpsService.WpsFileInfo wpsGenerate(@RequestBody WpsGenerateInput i) {
        return wpsSvc.generate(i.runId(), i.format());
    }

    @GetMapping("/wps/files")
    @RequirePermission(PayrollPerm.APPROVE)
    public List<WpsService.WpsFileInfo> wpsFiles(@RequestParam long runId) {
        return wpsSvc.files(runId);
    }

    @GetMapping("/wps/files/{id}/download")
    @RequirePermission(PayrollPerm.APPROVE)
    public ResponseEntity<byte[]> wpsDownload(@PathVariable long id) {
        WpsService.WpsDownload dl = wpsSvc.download(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("text/csv"));
        headers.setContentDisposition(ContentDisposition.attachment().filename(dl.name()).build());
        return ResponseEntity.ok().headers(headers).body(dl.bytes());
    }
}
