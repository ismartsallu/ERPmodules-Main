package com.erp.api.modules.hr;

import com.erp.api.modules.cm.BankAccount;
import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.org.OperatingUnit;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.po.SupplierRules;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class WpsService {
    public record WpsHeader(String molId, String employerBankCode, String employerIban, LocalDate payDate,
                            int count, BigDecimal total, String description) {}
    public record WpsRecord(String nationalId, String name, String bankCode, String iban,
                            BigDecimal basic, BigDecimal housing, BigDecimal otherEarnings,
                            BigDecimal deductions, BigDecimal net, String description) {}
    public record WpsProblem(String employeeNumber, String message) {}
    public record WpsCheck(long runId, String runNumber, int recordCount, BigDecimal total, List<WpsProblem> problems) {}
    public record WpsFileInfo(long id, long runId, String fileName, String format,
                              int recordCount, BigDecimal totalAmount, Instant createdAt) {}
    public record WpsDownload(byte[] bytes, String name) {}

    private static final DateTimeFormatter YYYYMMDD = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT);

    private final PayrollRunRepository runsRepo;
    private final PayrollPeriodRepository periodsRepo;
    private final PayrollResultRepository resultsRepo;
    private final PayrollResultLineRepository resultLinesRepo;
    private final EmployeeRepository employeesRepo;
    private final EmployeeBankAccountRepository empBanksRepo;
    private final HrSetupRepository setupsRepo;
    private final OperatingUnitRepository ousRepo;
    private final BankAccountRepository bankAcctsRepo;
    private final WpsFileRepository filesRepo;
    private final AccessService access;

    public WpsService(
            PayrollRunRepository runsRepo,
            PayrollPeriodRepository periodsRepo,
            PayrollResultRepository resultsRepo,
            PayrollResultLineRepository resultLinesRepo,
            EmployeeRepository employeesRepo,
            EmployeeBankAccountRepository empBanksRepo,
            HrSetupRepository setupsRepo,
            OperatingUnitRepository ousRepo,
            BankAccountRepository bankAcctsRepo,
            WpsFileRepository filesRepo,
            AccessService access
    ) {
        this.runsRepo = runsRepo;
        this.periodsRepo = periodsRepo;
        this.resultsRepo = resultsRepo;
        this.resultLinesRepo = resultLinesRepo;
        this.employeesRepo = employeesRepo;
        this.empBanksRepo = empBanksRepo;
        this.setupsRepo = setupsRepo;
        this.ousRepo = ousRepo;
        this.bankAcctsRepo = bankAcctsRepo;
        this.filesRepo = filesRepo;
        this.access = access;
    }

    private PayrollRun findRun(long runId) {
        PayrollRun run = runsRepo.findById(runId).orElseThrow(() -> new DomainException("Payroll run not found."));
        HrRules.ensureOuPayroll(access, ousRepo, PayrollPerm.APPROVE, run.getOperatingUnitId());
        return run;
    }

    public List<Map<String, Object>> runs() {
        HrRules.VisibleScope vis = HrRules.visiblePayroll(ousRepo, access, PayrollPerm.APPROVE);
        Map<Long, PayrollPeriod> perMap = new HashMap<>();
        periodsRepo.findAll().forEach(p -> perMap.put(p.getId(), p));

        return runsRepo.findAllByOrderByIdDesc().stream()
                .filter(r -> r.getKind() == PayrollRunKind.Regular
                        && (r.getStatus() == PayrollRunStatus.Posted || r.getStatus() == PayrollRunStatus.Paid))
                .filter(r -> r.getOperatingUnitId() == null ? vis.includeNone() : vis.ous().contains(r.getOperatingUnitId()))
                .sorted(Comparator.comparingInt((PayrollRun r) -> perMap.get(r.getPeriodId()).getYear())
                        .thenComparingInt(r -> perMap.get(r.getPeriodId()).getMonth())
                        .thenComparingLong(PayrollRun::getId).reversed())
                .map(r -> {
                    PayrollPeriod p = perMap.get(r.getPeriodId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", r.getId());
                    m.put("number", r.getNumber());
                    m.put("status", r.getStatus().name());
                    m.put("year", p.getYear());
                    m.put("month", p.getMonth());
                    m.put("totalNet", r.getTotalNet());
                    m.put("employeeCount", r.getEmployeeCount());
                    return m;
                }).toList();
    }

    private record BuildResult(PayrollRun run, WpsHeader header, List<WpsRecord> rows, List<WpsProblem> problems) {}

    private BuildResult build(long runId) {
        PayrollRun run = findRun(runId);
        List<WpsProblem> problems = new ArrayList<>();
        if (run.getStatus() != PayrollRunStatus.Posted && run.getStatus() != PayrollRunStatus.Paid) {
            throw new DomainException("A WPS file needs a posted or paid payroll run.");
        }
        PayrollPeriod period = periodsRepo.findById(run.getPeriodId()).orElseThrow();
        OperatingUnit ou = run.getOperatingUnitId() == null ? null : ousRepo.findById(run.getOperatingUnitId()).orElse(null);
        HrSetup setup = setupsRepo.findAllByOrderByIdAsc().stream()
                .filter(s -> ou == null || s.getLegalEntityId() == ou.getLegalEntityId())
                .findFirst().orElse(null);

        String mol = setup == null || setup.getMolEstablishmentId() == null ? null : setup.getMolEstablishmentId().trim();
        String bankCode = setup == null || setup.getEmployerBankCode() == null ? null : setup.getEmployerBankCode().trim();
        String iban = null;
        if (setup == null) problems.add(new WpsProblem(null, "HR and payroll setup is missing."));
        if (mol == null || mol.isEmpty()) problems.add(new WpsProblem(null, "Employer MOL establishment id is missing in the HR setup."));
        if (bankCode == null || bankCode.isEmpty()) problems.add(new WpsProblem(null, "Employer bank code is missing in the HR setup."));
        if (setup != null && setup.getPayrollBankAccountId() != null) {
            iban = cleanIban(bankAcctsRepo.findById(setup.getPayrollBankAccountId()).map(BankAccount::getIban).orElse(null));
            if (iban == null || !SupplierRules.isValidIban(iban)) {
                problems.add(new WpsProblem(null, "The payroll bank account has no valid IBAN."));
            }
        } else {
            problems.add(new WpsProblem(null, "The payroll bank account is not set in the HR setup."));
        }

        Map<Long, Employee> emps = new HashMap<>();
        employeesRepo.findAll().forEach(e -> emps.put(e.getId(), e));
        List<PayrollResult> results = resultsRepo.findByRunId(runId).stream()
                .filter(r -> r.getPayMethod() == PayMethod.Bank && r.getNet().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Comparator.comparing(r -> emps.get(r.getEmployeeId()).getEmployeeNumber()))
                .toList();

        List<Long> empIds = results.stream().map(PayrollResult::getEmployeeId).toList();
        Map<Long, EmployeeBankAccount> accounts = new HashMap<>();
        if (!empIds.isEmpty()) {
            empBanksRepo.findByEmployeeIdInAndIsActiveTrue(empIds).stream()
                    .sorted(Comparator.comparing(EmployeeBankAccount::isPrimary).reversed().thenComparingLong(EmployeeBankAccount::getId))
                    .forEach(a -> accounts.putIfAbsent(a.getEmployeeId(), a));
        }

        List<Long> resIds = results.stream().map(PayrollResult::getId).toList();
        Map<Long, List<PayrollResultLine>> lines = new HashMap<>();
        if (!resIds.isEmpty()) {
            for (PayrollResultLine l : resultLinesRepo.findByResultIdInOrderBySeqAsc(resIds)) {
                if (l.getKind() == ComponentKind.Earning) {
                    lines.computeIfAbsent(l.getResultId(), k -> new ArrayList<>()).add(l);
                }
            }
        }

        String desc = String.format(Locale.ROOT, "Salary %04d-%02d", period.getYear(), period.getMonth());
        List<WpsRecord> rows = new ArrayList<>();
        for (PayrollResult r : results) {
            Employee e = emps.get(r.getEmployeeId());
            int before = problems.size();
            if (e.getNationalId() == null || e.getNationalId().isBlank()) {
                problems.add(new WpsProblem(e.getEmployeeNumber(), e.getFullName() + ": national id / iqama number is missing."));
            }
            EmployeeBankAccount acc = accounts.get(e.getId());
            if (acc == null) {
                problems.add(new WpsProblem(e.getEmployeeNumber(), e.getFullName() + ": no active bank account (IBAN missing)."));
                continue;
            }
            String empIban = cleanIban(acc.getIban());
            if (empIban == null) problems.add(new WpsProblem(e.getEmployeeNumber(), e.getFullName() + ": IBAN is missing."));
            else if (!SupplierRules.isValidIban(empIban)) problems.add(new WpsProblem(e.getEmployeeNumber(), e.getFullName() + ": IBAN is invalid."));
            if (acc.getBankCode() == null || acc.getBankCode().isBlank()) {
                problems.add(new WpsProblem(e.getEmployeeNumber(), e.getFullName() + ": bank code is missing."));
            }
            if (problems.size() > before) continue;

            List<PayrollResultLine> ls = lines.getOrDefault(r.getId(), List.of());
            BigDecimal basic = ls.stream().filter(l -> l.getCategory() == ComponentCategory.Basic)
                    .map(PayrollResultLine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal housing = ls.stream().filter(l -> l.getCategory() == ComponentCategory.Housing)
                    .map(PayrollResultLine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            rows.add(new WpsRecord(
                    e.getNationalId().trim(), e.getFullName(), acc.getBankCode().trim().toUpperCase(Locale.ROOT),
                    empIban, basic, housing, r.getEarnings().subtract(basic).subtract(housing),
                    r.getDeductions(), r.getNet(), desc
            ));
        }

        if (rows.isEmpty() && problems.isEmpty()) {
            problems.add(new WpsProblem(null, "The run has no bank-transfer employees with a net amount."));
        }
        BigDecimal total = rows.stream().map(WpsRecord::net).reduce(BigDecimal.ZERO, BigDecimal::add);
        WpsHeader header = !problems.isEmpty() ? null : new WpsHeader(
                mol, bankCode.toUpperCase(Locale.ROOT), iban,
                run.getPaidOn() != null ? run.getPaidOn() : period.getPayDate(),
                rows.size(), total, desc
        );
        return new BuildResult(run, header, rows, problems);
    }

    public WpsCheck validate(long runId) {
        BuildResult br = build(runId);
        BigDecimal tot = br.rows().stream().map(WpsRecord::net).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new WpsCheck(br.run().getId(), br.run().getNumber(), br.rows().size(), tot, br.problems());
    }

    @Transactional
    public WpsFileInfo generate(long runId, String format) {
        String code = (format == null || format.isBlank() ? "SIF" : format.trim()).toUpperCase(Locale.ROOT);
        if (!"SIF".equals(code)) throw new DomainException("Unknown WPS format '" + code + "'.");
        BuildResult br = build(runId);
        if (br.header() == null) {
            String summary = String.join(" ", br.problems().stream().limit(5).map(WpsProblem::message).toList());
            throw new DomainException(br.problems().size() + " problem(s) must be fixed before the file can be generated: "
                    + summary + (br.problems().size() > 5 ? " ..." : ""));
        }
        PayrollPeriod period = periodsRepo.findById(br.run().getPeriodId()).orElseThrow();
        String content = buildSif(br.header(), br.rows());

        WpsFile file = new WpsFile();
        file.setRunId(br.run().getId());
        file.setFormat(code);
        file.setRecordCount(br.rows().size());
        file.setTotalAmount(br.header().total());
        file.setContent(content);
        file.setFileName(String.format(Locale.ROOT, "%s_%s_%04d%02d_%s.csv",
                code, br.header().molId(), period.getYear(), period.getMonth(), br.run().getNumber()));
        file = filesRepo.save(file);
        return info(file);
    }

    public List<WpsFileInfo> files(long runId) {
        findRun(runId);
        return filesRepo.findByRunIdOrderByIdDesc(runId).stream().map(WpsService::info).toList();
    }

    public WpsDownload download(long fileId) {
        WpsFile f = filesRepo.findById(fileId).orElseThrow(() -> new DomainException("WPS file not found."));
        findRun(f.getRunId());
        return new WpsDownload(f.getContent().getBytes(StandardCharsets.UTF_8), f.getFileName());
    }

    private static WpsFileInfo info(WpsFile f) {
        return new WpsFileInfo(f.getId(), f.getRunId(), f.getFileName(), f.getFormat(),
                f.getRecordCount(), f.getTotalAmount(), f.getCreatedAt());
    }

    private static String buildSif(WpsHeader h, List<WpsRecord> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("HDR,").append(joinCsv(
                h.molId(), h.employerBankCode(), h.employerIban(),
                h.payDate().format(YYYYMMDD), String.valueOf(h.count()), fmt(h.total())
        )).append("\r\n");
        for (WpsRecord r : rows) {
            sb.append("EDR,").append(joinCsv(
                    r.nationalId(), r.name(), r.bankCode(), r.iban(),
                    fmt(r.basic()), fmt(r.housing()), fmt(r.otherEarnings()),
                    fmt(r.deductions()), fmt(r.net()), r.description()
            )).append("\r\n");
        }
        return sb.toString();
    }

    private static String fmt(BigDecimal v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static String joinCsv(String... cols) {
        List<String> escaped = new ArrayList<>(cols.length);
        for (String v : cols) {
            String s = v == null ? "" : v;
            if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0) {
                escaped.add("\"" + s.replace("\"", "\"\"") + "\"");
            } else {
                escaped.add(s);
            }
        }
        return String.join(",", escaped);
    }

    private static String cleanIban(String s) {
        if (s == null) return null;
        String clean = s.replace(" ", "").toUpperCase(Locale.ROOT);
        return clean.isEmpty() ? null : clean;
    }
}
