package com.erp.api.modules.hr;

import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.reports.*;
import com.erp.api.shared.DomainException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Configuration
public class HrReportsConfig {
    private static BigDecimal pct(int part, int whole) {
        if (whole == 0) return BigDecimal.ZERO;
        return BigDecimal.valueOf(part * 100L).divide(BigDecimal.valueOf(whole), 1, RoundingMode.HALF_UP);
    }

    private static Long parseId(Map<String, String> a, String key) {
        String s = a.get(key);
        if (s == null || s.isBlank()) return null;
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static LocalDate optDate(Map<String, String> a, String key) {
        String s = a.get(key);
        if (s == null || s.isBlank()) return null;
        try { return LocalDate.parse(s.trim()); }
        catch (Exception e) { throw new DomainException(key + " must be a valid YYYY-MM-DD date."); }
    }

    private static LocalDate reqDate(Map<String, String> a, String key, String label) {
        LocalDate d = optDate(a, key);
        if (d == null) throw new DomainException(label + " is required.");
        return d;
    }

    private static List<Map.Entry<String, String>> activeStaff(
            OperatingUnitRepository ousRepo,
            AccessService access,
            EmployeeRepository empRepo,
            DepartmentRepository deptRepo
    ) {
        HrRules.VisibleScope vis = HrRules.visibleCore(ousRepo, access, HrPerm.VIEW);
        Map<Long, Department> depts = new HashMap<>();
        for (Department d : deptRepo.findAll()) depts.put(d.getId(), d);
        List<Map.Entry<String, String>> out = new ArrayList<>();
        for (Employee e : empRepo.findAll()) {
            if (!vis.canSee(e) || e.getStatus() == EmployeeStatus.Terminated) continue;
            Department d = e.getDepartmentId() == null ? null : depts.get(e.getDepartmentId());
            out.add(Map.entry(d == null ? "(No department)" : d.getName(), e.getNationality()));
        }
        return out;
    }

    private record PayRow(PayrollResult r, Employee e, String department, String runNumber) {}

    private static List<PayRow> payrollResults(
            Map<String, String> args,
            AccessService access,
            OperatingUnitRepository ousRepo,
            PayrollRunRepository runsRepo,
            PayrollResultRepository resultsRepo,
            EmployeeRepository empRepo,
            DepartmentRepository deptRepo
    ) {
        Long period = parseId(args, "period");
        if (period == null) throw new DomainException("Period is required.");
        HrRules.VisibleScope v = HrRules.visiblePayroll(ousRepo, access, PayrollPerm.VIEW);
        Map<Long, PayrollRun> runs = new HashMap<>();
        for (PayrollRun run : runsRepo.findByPeriodIdInAndStatusNot(List.of(period), PayrollRunStatus.Cancelled)) {
            runs.put(run.getId(), run);
        }
        if (runs.isEmpty()) return List.of();
        Map<Long, Employee> emps = new HashMap<>();
        for (Employee e : empRepo.findAll()) {
            if (v.canSee(e)) emps.put(e.getId(), e);
        }
        Map<Long, Department> depts = new HashMap<>();
        for (Department d : deptRepo.findAll()) depts.put(d.getId(), d);

        return resultsRepo.findByRunIdIn(new ArrayList<>(runs.keySet())).stream()
                .filter(r -> emps.containsKey(r.getEmployeeId()))
                .map(r -> {
                    Employee e = emps.get(r.getEmployeeId());
                    Department d = r.getDepartmentId() == null ? null : depts.get(r.getDepartmentId());
                    return new PayRow(r, e, d == null ? null : d.getName(), runs.get(r.getRunId()).getNumber());
                })
                .sorted(Comparator.comparing(x -> x.e().getEmployeeNumber()))
                .toList();
    }

    @Bean
    public ErpReport hrHeadcountDeptReport(
            OperatingUnitRepository ousRepo,
            AccessService access,
            EmployeeRepository empRepo,
            DepartmentRepository deptRepo
    ) {
        return new ErpReport() {
            @Override public String code() { return "HR_HEADCOUNT_DEPT"; }
            @Override public String title() { return "Headcount by department"; }
            @Override public String module() { return "HR"; }
            @Override public String permission() { return HrPerm.VIEW; }
            @Override public List<ReportParameter> parameters() { return List.of(); }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<Map.Entry<String, String>> staff = activeStaff(ousRepo, access, empRepo, deptRepo);
                Map<String, int[]> counts = new TreeMap<>();
                for (Map.Entry<String, String> s : staff) {
                    int[] arr = counts.computeIfAbsent(s.getKey(), k -> new int[2]);
                    arr[0]++;
                    if ("SA".equals(s.getValue())) arr[1]++;
                }
                List<Object[]> rows = new ArrayList<>();
                for (Map.Entry<String, int[]> en : counts.entrySet()) {
                    int tot = en.getValue()[0];
                    int sa = en.getValue()[1];
                    rows.add(new Object[]{en.getKey(), tot, sa, tot - sa, pct(sa, tot)});
                }
                int saAll = (int) staff.stream().filter(s -> "SA".equals(s.getValue())).count();
                rows.add(new Object[]{"Total", staff.size(), saAll, staff.size() - saAll, pct(saAll, staff.size())});
                return new ReportResult(List.of(
                        new ReportColumn("department", "Department"),
                        new ReportColumn("total", "Headcount", "number"),
                        new ReportColumn("saudi", "Saudi", "number"),
                        new ReportColumn("nonSaudi", "Non-Saudi", "number"),
                        new ReportColumn("saudisation", "Saudisation %", "number")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport hrHeadcountNationalityReport(
            OperatingUnitRepository ousRepo,
            AccessService access,
            EmployeeRepository empRepo,
            DepartmentRepository deptRepo
    ) {
        return new ErpReport() {
            @Override public String code() { return "HR_HEADCOUNT_NATIONALITY"; }
            @Override public String title() { return "Headcount by nationality"; }
            @Override public String module() { return "HR"; }
            @Override public String permission() { return HrPerm.VIEW; }
            @Override public List<ReportParameter> parameters() { return List.of(); }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<Map.Entry<String, String>> staff = activeStaff(ousRepo, access, empRepo, deptRepo);
                Map<String, Integer> counts = new HashMap<>();
                for (Map.Entry<String, String> s : staff) counts.merge(s.getValue(), 1, Integer::sum);
                List<Object[]> rows = new ArrayList<>();
                counts.entrySet().stream()
                        .sorted(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed()
                                .thenComparing(Map.Entry::getKey))
                        .forEach(en -> rows.add(new Object[]{en.getKey(), en.getValue(), pct(en.getValue(), staff.size())}));
                rows.add(new Object[]{"Total", staff.size(), staff.isEmpty() ? BigDecimal.ZERO : BigDecimal.valueOf(100)});
                int sa = (int) staff.stream().filter(s -> "SA".equals(s.getValue())).count();
                rows.add(new Object[]{"Saudisation %", sa, pct(sa, staff.size())});
                return new ReportResult(List.of(
                        new ReportColumn("nationality", "Nationality"),
                        new ReportColumn("total", "Headcount", "number"),
                        new ReportColumn("share", "Share %", "number")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport hrExpiringDocumentsReport(
            OperatingUnitRepository ousRepo,
            AccessService access,
            HrRecordsService recordsSvc
    ) {
        return new ErpReport() {
            @Override public String code() { return "HR_EXPIRING_DOCUMENTS"; }
            @Override public String title() { return "Expiring employee documents"; }
            @Override public String module() { return "HR"; }
            @Override public String permission() { return HrPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("days", "Expiring within (days, default 60)", ParamType.Number));
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                int days = 60;
                if (args.get("days") != null && !args.get("days").isBlank()) {
                    try { days = Math.clamp(Integer.parseInt(args.get("days").trim()), 0, 3650); } catch (NumberFormatException ignored) {}
                }
                HrRules.VisibleScope vis = HrRules.visibleCore(ousRepo, access, HrPerm.VIEW);
                LocalDate today = HrRules.todayUtc();
                List<HrRecordsService.ExpiringRow> list = recordsSvc.expiringRows(vis, today.plusDays(days));
                List<Object[]> rows = list.stream()
                        .map(r -> new Object[]{
                                r.emp().getEmployeeNumber(),
                                r.emp().getFullName(),
                                r.doc().getDocType().name(),
                                r.doc().getNumber(),
                                r.doc().getExpiryDate(),
                                ChronoUnit.DAYS.between(today, r.doc().getExpiryDate())
                        }).toList();
                return new ReportResult(List.of(
                        new ReportColumn("emp", "Employee no."),
                        new ReportColumn("name", "Employee"),
                        new ReportColumn("type", "Document"),
                        new ReportColumn("number", "Number"),
                        new ReportColumn("expiry", "Expiry date", "date"),
                        new ReportColumn("daysLeft", "Days left", "number")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport hrAttendanceSummaryReport(HrTimeScope scope, AttendanceDayRepository attDaysRepo) {
        return new ErpReport() {
            @Override public String code() { return "hr-attendance-summary"; }
            @Override public String title() { return "Attendance summary"; }
            @Override public String module() { return "HR"; }
            @Override public String permission() { return HrPerm.TIME; }
            @Override public List<ReportParameter> parameters() {
                return List.of(
                        new ReportParameter("from", "From date", ParamType.Date, true),
                        new ReportParameter("to", "To date", ParamType.Date, true)
                );
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                LocalDate from = reqDate(args, "from", "From date");
                LocalDate to = reqDate(args, "to", "To date");
                List<Employee> emps = scope.scoped(HrPerm.TIME);
                if (emps.isEmpty()) {
                    return new ReportResult(attCols(), List.of());
                }
                Map<Long, Employee> empMap = new HashMap<>();
                for (Employee e : emps) empMap.put(e.getId(), e);

                Map<Long, int[]> agg = new HashMap<>();
                for (AttendanceDay d : attDaysRepo.findByEmployeeIdInAndWorkDateBetweenOrderByWorkDateAsc(empMap.keySet(), from, to)) {
                    int[] c = agg.computeIfAbsent(d.getEmployeeId(), k -> new int[9]);
                    if (d.getStatus() == AttendanceStatus.Present) c[0]++;
                    if (d.getStatus() == AttendanceStatus.Absent) c[1]++;
                    if (d.getStatus() == AttendanceStatus.Leave) c[2]++;
                    if (d.getStatus() == AttendanceStatus.Incomplete) c[3]++;
                    if (d.getLateMinutes() > 0) c[4]++;
                    c[5] += d.getLateMinutes();
                    c[6] += d.getEarlyOutMinutes();
                    c[7] += d.getOvertimeMinutes();
                    c[8] += d.getApprovedOvertimeMinutes();
                }
                List<Object[]> rows = agg.entrySet().stream()
                        .sorted(Comparator.comparing(en -> empMap.get(en.getKey()).getEmployeeNumber()))
                        .map(en -> {
                            Employee e = empMap.get(en.getKey());
                            int[] c = en.getValue();
                            return new Object[]{e.getEmployeeNumber(), e.getFullName(), c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7], c[8]};
                        }).toList();
                return new ReportResult(attCols(), rows);
            }

            private static List<ReportColumn> attCols() {
                return List.of(
                        new ReportColumn("no", "Employee no."),
                        new ReportColumn("name", "Employee"),
                        new ReportColumn("present", "Present days", "number"),
                        new ReportColumn("absent", "Absent days", "number"),
                        new ReportColumn("leave", "Leave days", "number"),
                        new ReportColumn("incomplete", "Incomplete days", "number"),
                        new ReportColumn("lateDays", "Late days", "number"),
                        new ReportColumn("late", "Late minutes", "number"),
                        new ReportColumn("early", "Early-out minutes", "number"),
                        new ReportColumn("ot", "Overtime minutes", "number"),
                        new ReportColumn("otApproved", "Approved overtime minutes", "number")
                );
            }
        };
    }

    @Bean
    public ErpReport hrLeaveBalancesReport(
            HrTimeScope scope,
            LeaveEntryRepository leaveEntriesRepo,
            LeaveTypeRepository leaveTypesRepo
    ) {
        return new ErpReport() {
            @Override public String code() { return "hr-leave-balances"; }
            @Override public String title() { return "Leave balances"; }
            @Override public String module() { return "HR"; }
            @Override public String permission() { return HrPerm.LEAVE_ADMIN; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("asOf", "As of date", ParamType.Date));
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                LocalDate asOf = optDate(args, "asOf");
                if (asOf == null) asOf = HrRules.todayRiyadh();
                Map<Long, Employee> empMap = new HashMap<>();
                for (Employee e : scope.scoped(HrPerm.LEAVE_ADMIN)) empMap.put(e.getId(), e);
                Map<Long, LeaveType> typeMap = new HashMap<>();
                for (LeaveType t : leaveTypesRepo.findAll()) typeMap.put(t.getId(), t);

                record Key(long empId, long typeId) {}
                record Sum(BigDecimal bal, BigDecimal taken) {}
                Map<Key, Sum> agg = new HashMap<>();
                for (LeaveEntry x : leaveEntriesRepo.findByDateLessThanEqual(asOf)) {
                    if (!empMap.containsKey(x.getEmployeeId())) continue;
                    Key k = new Key(x.getEmployeeId(), x.getLeaveTypeId());
                    Sum prev = agg.getOrDefault(k, new Sum(BigDecimal.ZERO, BigDecimal.ZERO));
                    BigDecimal t = x.getKind() == LeaveEntryKind.Taken ? x.getDays().negate() : BigDecimal.ZERO;
                    agg.put(k, new Sum(prev.bal().add(x.getDays()), prev.taken().add(t)));
                }
                List<Object[]> rows = agg.entrySet().stream()
                        .sorted(Comparator
                                .comparing((Map.Entry<Key, Sum> en) -> empMap.get(en.getKey().empId()).getEmployeeNumber())
                                .thenComparing(en -> typeMap.get(en.getKey().typeId()).getCode()))
                        .map(en -> {
                            Employee e = empMap.get(en.getKey().empId());
                            LeaveType t = typeMap.get(en.getKey().typeId());
                            return new Object[]{e.getEmployeeNumber(), e.getFullName(), t.getName(), en.getValue().taken(), en.getValue().bal()};
                        }).toList();
                return new ReportResult(List.of(
                        new ReportColumn("no", "Employee no."),
                        new ReportColumn("name", "Employee"),
                        new ReportColumn("type", "Leave type"),
                        new ReportColumn("taken", "Taken to date", "number"),
                        new ReportColumn("balance", "Balance", "number")
                ), rows);
            }
        };
    }

    @Bean
    public ErpReport payRegisterReport(
            AccessService access,
            OperatingUnitRepository ousRepo,
            PayrollRunRepository runsRepo,
            PayrollResultRepository resultsRepo,
            EmployeeRepository empRepo,
            DepartmentRepository deptRepo
    ) {
        return new ErpReport() {
            @Override public String code() { return "PAY_REGISTER"; }
            @Override public String title() { return "Payroll register"; }
            @Override public String module() { return "Payroll"; }
            @Override public String permission() { return PayrollPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("period", "Payroll period", ParamType.Select, true, "/api/payroll/periods/options"));
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<PayRow> rows = payrollResults(args, access, ousRepo, runsRepo, resultsRepo, empRepo, deptRepo);
                BigDecimal totEarn = BigDecimal.ZERO, totDed = BigDecimal.ZERO, totNet = BigDecimal.ZERO;
                List<Object[]> out = new ArrayList<>();
                for (PayRow x : rows) {
                    PayrollResult r = x.r();
                    totEarn = totEarn.add(r.getEarnings());
                    totDed = totDed.add(r.getDeductions());
                    totNet = totNet.add(r.getNet());
                    out.add(new Object[]{
                            x.runNumber(), x.e().getEmployeeNumber(), x.e().getFullName(), x.department(),
                            r.getPayMethod().name(), r.getPaidDays(), r.getEarnings(), r.getDeductions(), r.getNet(), r.getStatus().name()
                    });
                }
                out.add(new Object[]{"Total", null, null, null, null, null, totEarn, totDed, totNet, null});
                return new ReportResult(List.of(
                        new ReportColumn("run", "Run"),
                        new ReportColumn("no", "Employee no."),
                        new ReportColumn("name", "Employee"),
                        new ReportColumn("dept", "Department"),
                        new ReportColumn("method", "Pay method"),
                        new ReportColumn("days", "Paid days", "number"),
                        new ReportColumn("earnings", "Earnings", "number"),
                        new ReportColumn("deductions", "Deductions", "number"),
                        new ReportColumn("net", "Net pay", "number"),
                        new ReportColumn("status", "Status")
                ), out);
            }
        };
    }

    @Bean
    public ErpReport payGosiReport(
            AccessService access,
            OperatingUnitRepository ousRepo,
            PayrollRunRepository runsRepo,
            PayrollResultRepository resultsRepo,
            EmployeeRepository empRepo,
            DepartmentRepository deptRepo
    ) {
        return new ErpReport() {
            @Override public String code() { return "PAY_GOSI"; }
            @Override public String title() { return "GOSI monthly contribution"; }
            @Override public String module() { return "Payroll"; }
            @Override public String permission() { return PayrollPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("period", "Payroll period", ParamType.Select, true, "/api/payroll/periods/options"));
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<PayRow> rows = payrollResults(args, access, ousRepo, runsRepo, resultsRepo, empRepo, deptRepo).stream()
                        .filter(x -> x.r().getGosiBase().compareTo(BigDecimal.ZERO) > 0)
                        .sorted(Comparator.comparing((PayRow x) -> x.e().getGosiType())
                                .thenComparing(x -> x.e().getEmployeeNumber()))
                        .toList();
                BigDecimal tb = BigDecimal.ZERO, te = BigDecimal.ZERO, tr = BigDecimal.ZERO, tt = BigDecimal.ZERO;
                List<Object[]> out = new ArrayList<>();
                for (PayRow x : rows) {
                    PayrollResult r = x.r();
                    BigDecimal sum = r.getEmployeeGosi().add(r.getEmployerGosi());
                    tb = tb.add(r.getGosiBase());
                    te = te.add(r.getEmployeeGosi());
                    tr = tr.add(r.getEmployerGosi());
                    tt = tt.add(sum);
                    out.add(new Object[]{
                            x.e().getGosiType().name(), x.e().getEmployeeNumber(), x.e().getFullName(), x.e().getGosiNumber(),
                            r.getGosiBase(), r.getEmployeeGosi(), r.getEmployerGosi(), sum
                    });
                }
                out.add(new Object[]{"Total", null, null, null, tb, te, tr, tt});
                return new ReportResult(List.of(
                        new ReportColumn("type", "GOSI type"),
                        new ReportColumn("no", "Employee no."),
                        new ReportColumn("name", "Employee"),
                        new ReportColumn("gosi", "GOSI number"),
                        new ReportColumn("base", "Contribution base", "number"),
                        new ReportColumn("employee", "Employee share", "number"),
                        new ReportColumn("employer", "Employer share", "number"),
                        new ReportColumn("total", "Total", "number")
                ), out);
            }
        };
    }

    @Bean
    public ErpReport payCostReport(
            AccessService access,
            OperatingUnitRepository ousRepo,
            PayrollRunRepository runsRepo,
            PayrollResultRepository resultsRepo,
            EmployeeRepository empRepo,
            DepartmentRepository deptRepo
    ) {
        return new ErpReport() {
            @Override public String code() { return "PAY_COST"; }
            @Override public String title() { return "Payroll cost by department and cost centre"; }
            @Override public String module() { return "Payroll"; }
            @Override public String permission() { return PayrollPerm.VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("period", "Payroll period", ParamType.Select, true, "/api/payroll/periods/options"));
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                List<PayRow> rows = payrollResults(args, access, ousRepo, runsRepo, resultsRepo, empRepo, deptRepo);
                record Key(String dept, String cc) {}
                Map<Key, List<PayRow>> groups = new TreeMap<>(
                        Comparator.comparing(Key::dept).thenComparing(Key::cc)
                );
                for (PayRow x : rows) {
                    String d = x.department() == null ? "(none)" : x.department();
                    String cc = x.r().getCostCentre() == null ? "" : x.r().getCostCentre();
                    groups.computeIfAbsent(new Key(d, cc), k -> new ArrayList<>()).add(x);
                }
                List<Object[]> out = new ArrayList<>();
                for (Map.Entry<Key, List<PayRow>> en : groups.entrySet()) {
                    out.add(costLine(en.getKey().dept(), en.getKey().cc(), en.getValue()));
                }
                out.add(costLine("Total", "", rows));
                return new ReportResult(List.of(
                        new ReportColumn("dept", "Department"),
                        new ReportColumn("cc", "Cost centre"),
                        new ReportColumn("count", "Employees", "number"),
                        new ReportColumn("earnings", "Earnings", "number"),
                        new ReportColumn("deductions", "Deductions", "number"),
                        new ReportColumn("net", "Net pay", "number"),
                        new ReportColumn("gosi", "Employer GOSI", "number"),
                        new ReportColumn("eosb", "EOSB accrual", "number"),
                        new ReportColumn("cost", "Total cost", "number")
                ), out);
            }

            private static Object[] costLine(String dept, String cc, List<PayRow> l) {
                BigDecimal earn = BigDecimal.ZERO, ded = BigDecimal.ZERO, net = BigDecimal.ZERO,
                        gosi = BigDecimal.ZERO, eosb = BigDecimal.ZERO;
                for (PayRow x : l) {
                    PayrollResult r = x.r();
                    earn = earn.add(r.getEarnings());
                    ded = ded.add(r.getDeductions());
                    net = net.add(r.getNet());
                    gosi = gosi.add(r.getEmployerGosi());
                    eosb = eosb.add(r.getEosbAccrual());
                }
                return new Object[]{dept, cc, l.size(), earn, ded, net, gosi, eosb, earn.add(gosi).add(eosb)};
            }
        };
    }

    @Bean
    public ErpReport paySalaryHistoryReport(
            AccessService access,
            OperatingUnitRepository ousRepo,
            EmployeeRepository empRepo,
            EmployeeSalaryRepository salRepo,
            SalaryComponentRepository compRepo
    ) {
        return new ErpReport() {
            @Override public String code() { return "PAY_SALARY_HISTORY"; }
            @Override public String title() { return "Salary history"; }
            @Override public String module() { return "Payroll"; }
            @Override public String permission() { return HrPerm.SALARY_VIEW; }
            @Override public List<ReportParameter> parameters() {
                return List.of(new ReportParameter("employee", "Employee", ParamType.Select, false, "/api/payroll/employees"));
            }

            @Override
            public ReportResult run(Map<String, String> args) {
                HrRules.VisibleScope v = HrRules.visiblePayroll(ousRepo, access, HrPerm.SALARY_VIEW);
                Long empId = parseId(args, "employee");
                Map<Long, Employee> empMap = new HashMap<>();
                for (Employee e : empRepo.findAll()) {
                    if (v.canSee(e) && (empId == null || e.getId() == empId)) empMap.put(e.getId(), e);
                }
                Map<Long, SalaryComponent> compMap = new HashMap<>();
                for (SalaryComponent c : compRepo.findAll()) compMap.put(c.getId(), c);

                List<Object[]> rows = salRepo.findAll().stream()
                        .filter(s -> empMap.containsKey(s.getEmployeeId()))
                        .sorted(Comparator
                                .comparing((EmployeeSalary s) -> empMap.get(s.getEmployeeId()).getEmployeeNumber())
                                .thenComparing(EmployeeSalary::getEffectiveFrom)
                                .thenComparingInt(s -> compMap.get(s.getComponentId()).getSeq()))
                        .map(s -> {
                            Employee e = empMap.get(s.getEmployeeId());
                            SalaryComponent c = compMap.get(s.getComponentId());
                            return new Object[]{
                                    e.getEmployeeNumber(), e.getFullName(),
                                    c.getCode(), c.getName(),
                                    s.getAmount(), s.getEffectiveFrom(), s.getEffectiveTo(), s.getReason()
                            };
                        }).toList();
                return new ReportResult(List.of(
                        new ReportColumn("no", "Employee no."),
                        new ReportColumn("name", "Employee"),
                        new ReportColumn("code", "Component"),
                        new ReportColumn("component", "Component name"),
                        new ReportColumn("amount", "Monthly amount", "number"),
                        new ReportColumn("from", "Effective from", "date"),
                        new ReportColumn("to", "Effective to", "date"),
                        new ReportColumn("reason", "Reason")
                ), rows);
            }
        };
    }
}
