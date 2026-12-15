package com.erp.api.modules.hr;

import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class EosbService {
    public record EosbWageLine(long componentId, String code, String name, BigDecimal amount) {}

    public record EosbPreview(
            long employeeId, String employeeNumber, String employeeName,
            LocalDate hireDate, LocalDate asOf, TerminationReason reason,
            BigDecimal serviceYears, BigDecimal wage, BigDecimal fullAmount,
            BigDecimal factor, BigDecimal amount, List<EosbWageLine> components
    ) {}

    public record EosbProvisionRow(
            long employeeId, String employeeNumber, String employeeName, LocalDate hireDate,
            BigDecimal serviceYears, BigDecimal wage, BigDecimal liability,
            BigDecimal provision, BigDecimal shortfall
    ) {}

    public record EosbProvisionReport(
            LocalDate asOf, List<EosbProvisionRow> rows,
            BigDecimal totalLiability, BigDecimal totalProvision, BigDecimal totalShortfall
    ) {}

    public record WageResult(BigDecimal wage, List<EosbWageLine> lines) {}

    private final EmployeeRepository employeesRepo;
    private final EmployeeSalaryRepository salariesRepo;
    private final SalaryComponentRepository compsRepo;
    private final PayrollResultRepository resultsRepo;
    private final PayrollRunRepository runsRepo;
    private final PayrollPeriodRepository periodsRepo;
    private final OperatingUnitRepository ousRepo;
    private final AccessService access;

    public EosbService(
            EmployeeRepository employeesRepo,
            EmployeeSalaryRepository salariesRepo,
            SalaryComponentRepository compsRepo,
            PayrollResultRepository resultsRepo,
            PayrollRunRepository runsRepo,
            PayrollPeriodRepository periodsRepo,
            OperatingUnitRepository ousRepo,
            AccessService access
    ) {
        this.employeesRepo = employeesRepo;
        this.salariesRepo = salariesRepo;
        this.compsRepo = compsRepo;
        this.resultsRepo = resultsRepo;
        this.runsRepo = runsRepo;
        this.periodsRepo = periodsRepo;
        this.ousRepo = ousRepo;
        this.access = access;
    }

    public WageResult wage(long employeeId, LocalDate asOf) {
        List<EmployeeSalary> sal = salariesRepo.findByEmployeeId(employeeId).stream()
                .filter(s -> !s.getEffectiveFrom().isAfter(asOf) && (s.getEffectiveTo() == null || !s.getEffectiveTo().isBefore(asOf)))
                .toList();
        if (sal.isEmpty()) return new WageResult(BigDecimal.ZERO, List.of());
        Set<Long> ids = new HashSet<>();
        sal.forEach(s -> ids.add(s.getComponentId()));
        Map<Long, SalaryComponent> eosbComps = new HashMap<>();
        compsRepo.findByIdInAndEosbApplicableTrue(ids).forEach(c -> eosbComps.put(c.getId(), c));

        List<EosbWageLine> lines = sal.stream()
                .filter(s -> eosbComps.containsKey(s.getComponentId()))
                .map(s -> {
                    SalaryComponent c = eosbComps.get(s.getComponentId());
                    return new EosbWageLine(s.getComponentId(), c.getCode(), c.getName(), s.getAmount());
                })
                .sorted(Comparator.comparing(EosbWageLine::code))
                .toList();
        BigDecimal total = lines.stream().map(EosbWageLine::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new WageResult(total, lines);
    }

    public EosbPreview preview(long employeeId, LocalDate asOf, TerminationReason reason) {
        Employee e = employeesRepo.findById(employeeId).orElseThrow(() -> new DomainException("Employee not found."));
        HrRules.ensureEmployeePayroll(access, HrPerm.SALARY_VIEW, e);
        if (e.getHireDate() == null) throw new DomainException("The employee has no hire date.");
        WageResult wr = wage(e.getId(), asOf);
        HrRules.EosbCalcResult r = HrRules.calculateEosb(wr.wage(), e.getHireDate(), asOf, reason);
        return new EosbPreview(
                e.getId(), e.getEmployeeNumber(), e.getFullName(), e.getHireDate(), asOf, reason,
                r.serviceYears().setScale(4, RoundingMode.HALF_UP), wr.wage(), r.fullAmount(),
                r.factor().setScale(6, RoundingMode.HALF_UP), r.amount(), wr.lines()
        );
    }

    public EosbProvisionReport provision(LocalDate asOf) {
        HrRules.VisibleScope vis = HrRules.visiblePayroll(ousRepo, access, HrPerm.SALARY_VIEW);
        List<Employee> emps = employeesRepo.findAllByOrderByEmployeeNumberAsc().stream()
                .filter(e -> e.getHireDate() != null && !e.getHireDate().isAfter(asOf)
                        && e.getStatus() != EmployeeStatus.Terminated && vis.canSee(e))
                .toList();

        Set<Long> eosbCompIds = new HashSet<>();
        compsRepo.findAll().forEach(c -> { if (c.isEosbApplicable()) eosbCompIds.add(c.getId()); });

        List<Long> empIds = emps.stream().map(Employee::getId).toList();
        Map<Long, BigDecimal> wages = new HashMap<>();
        if (!empIds.isEmpty()) {
            for (EmployeeSalary s : salariesRepo.findByEmployeeIdIn(empIds)) {
                if (eosbCompIds.contains(s.getComponentId())
                        && !s.getEffectiveFrom().isAfter(asOf)
                        && (s.getEffectiveTo() == null || !s.getEffectiveTo().isBefore(asOf))) {
                    wages.merge(s.getEmployeeId(), s.getAmount(), BigDecimal::add);
                }
            }
        }

        Map<Long, PayrollPeriod> perMap = new HashMap<>();
        periodsRepo.findAll().forEach(p -> perMap.put(p.getId(), p));
        Set<Long> eligibleRuns = new HashSet<>();
        runsRepo.findAll().forEach(r -> {
            if (r.getStatus() == PayrollRunStatus.Posted || r.getStatus() == PayrollRunStatus.Paid) {
                PayrollPeriod p = perMap.get(r.getPeriodId());
                if (p != null && !p.getEndDate().isAfter(asOf)) eligibleRuns.add(r.getId());
            }
        });

        Map<Long, BigDecimal> prov = new HashMap<>();
        if (!eligibleRuns.isEmpty()) {
            for (PayrollResult r : resultsRepo.findByRunIdIn(new ArrayList<>(eligibleRuns))) {
                prov.merge(r.getEmployeeId(), r.getEosbAccrual(), BigDecimal::add);
            }
        }

        List<EosbProvisionRow> rows = new ArrayList<>();
        BigDecimal totLiab = BigDecimal.ZERO, totProv = BigDecimal.ZERO, totShort = BigDecimal.ZERO;
        for (Employee e : emps) {
            BigDecimal w = wages.getOrDefault(e.getId(), BigDecimal.ZERO);
            BigDecimal yrs = HrRules.serviceYears(e.getHireDate(), asOf);
            BigDecimal liab = HrRules.eosbFullAmount(w, yrs);
            BigDecimal p = prov.getOrDefault(e.getId(), BigDecimal.ZERO);
            BigDecimal sh = liab.subtract(p);
            rows.add(new EosbProvisionRow(e.getId(), e.getEmployeeNumber(), e.getFullName(),
                    e.getHireDate(), yrs.setScale(4, RoundingMode.HALF_UP), w, liab, p, sh));
            totLiab = totLiab.add(liab);
            totProv = totProv.add(p);
            totShort = totShort.add(sh);
        }
        return new EosbProvisionReport(asOf, rows, totLiab, totProv, totShort);
    }
}
