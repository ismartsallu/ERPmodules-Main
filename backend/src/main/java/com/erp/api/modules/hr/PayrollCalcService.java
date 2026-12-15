package com.erp.api.modules.hr;

import com.erp.api.modules.org.OperatingUnit;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.workflow.InstanceStatus;
import com.erp.api.modules.workflow.WorkflowInstanceRepository;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class PayrollCalcService {
    private final PayrollRunRepository runsRepo;
    private final PayrollPeriodRepository periodsRepo;
    private final HrSetupRepository setupsRepo;
    private final EmployeeRepository employeesRepo;
    private final DepartmentRepository departmentsRepo;
    private final SalaryComponentRepository compsRepo;
    private final EmployeeSalaryRepository salariesRepo;
    private final PayrollEntryRepository entriesRepo;
    private final EmployeeLoanRepository loansRepo;
    private final ShiftRepository shiftsRepo;
    private final EmployeeBankAccountRepository bankAcctsRepo;
    private final AttendanceDayRepository attDaysRepo;
    private final LeaveTypeRepository leaveTypesRepo;
    private final LeaveRequestRepository leavesRepo;
    private final PayrollResultRepository resultsRepo;
    private final PayrollResultLineRepository resultLinesRepo;
    private final OperatingUnitRepository ousRepo;
    private final WorkflowInstanceRepository wfRepo;

    public PayrollCalcService(
            PayrollRunRepository runsRepo,
            PayrollPeriodRepository periodsRepo,
            HrSetupRepository setupsRepo,
            EmployeeRepository employeesRepo,
            DepartmentRepository departmentsRepo,
            SalaryComponentRepository compsRepo,
            EmployeeSalaryRepository salariesRepo,
            PayrollEntryRepository entriesRepo,
            EmployeeLoanRepository loansRepo,
            ShiftRepository shiftsRepo,
            EmployeeBankAccountRepository bankAcctsRepo,
            AttendanceDayRepository attDaysRepo,
            LeaveTypeRepository leaveTypesRepo,
            LeaveRequestRepository leavesRepo,
            PayrollResultRepository resultsRepo,
            PayrollResultLineRepository resultLinesRepo,
            OperatingUnitRepository ousRepo,
            WorkflowInstanceRepository wfRepo
    ) {
        this.runsRepo = runsRepo;
        this.periodsRepo = periodsRepo;
        this.setupsRepo = setupsRepo;
        this.employeesRepo = employeesRepo;
        this.departmentsRepo = departmentsRepo;
        this.compsRepo = compsRepo;
        this.salariesRepo = salariesRepo;
        this.entriesRepo = entriesRepo;
        this.loansRepo = loansRepo;
        this.shiftsRepo = shiftsRepo;
        this.bankAcctsRepo = bankAcctsRepo;
        this.attDaysRepo = attDaysRepo;
        this.leaveTypesRepo = leaveTypesRepo;
        this.leavesRepo = leavesRepo;
        this.resultsRepo = resultsRepo;
        this.resultLinesRepo = resultLinesRepo;
        this.ousRepo = ousRepo;
        this.wfRepo = wfRepo;
    }

    public static LocalDate endOfMonth(LocalDate d) {
        return LocalDate.of(d.getYear(), d.getMonthValue(), d.lengthOfMonth());
    }

    @Transactional
    public void release(long runId) {
        List<PayrollResult> oldResults = resultsRepo.findByRunId(runId);
        if (!oldResults.isEmpty()) {
            List<Long> rids = oldResults.stream().map(PayrollResult::getId).toList();
            resultLinesRepo.deleteByResultIdIn(rids);
            resultLinesRepo.flush();
            resultsRepo.deleteByRunId(runId);
            resultsRepo.flush();
        }
        List<PayrollEntry> consumed = entriesRepo.findByPayrollRunId(runId);
        List<PayrollEntry> loanEntries = consumed.stream().filter(e -> e.getLoanId() != null).toList();
        if (!loanEntries.isEmpty()) entriesRepo.deleteAll(loanEntries);
        for (PayrollEntry e : consumed) {
            if (e.getLoanId() == null) {
                e.setStatus(PayrollEntryStatus.Open);
                e.setPayrollRunId(null);
                entriesRepo.save(e);
            }
        }
        for (AttendanceDay a : attDaysRepo.findByPayrollRunId(runId)) {
            a.setPayrollRunId(null);
            attDaysRepo.save(a);
        }
        for (LeaveRequest lr : leavesRepo.findByAdvancePaidRunId(runId)) {
            lr.setAdvancePaidRunId(null);
            leavesRepo.save(lr);
        }
    }

    @Transactional
    public PayrollRun calculate(long runId) {
        PayrollRun run = runsRepo.findById(runId).orElseThrow(() -> new DomainException("Payroll run not found."));
        if (run.getKind() != PayrollRunKind.Regular) throw new DomainException("Only regular runs are calculated here.");
        if (run.getStatus() != PayrollRunStatus.Draft && run.getStatus() != PayrollRunStatus.Calculated) {
            throw new DomainException("Only draft or calculated runs can be calculated.");
        }
        if (run.getWorkflowInstanceId() != null
                && wfRepo.findById(run.getWorkflowInstanceId()).map(w -> w.getStatus() == InstanceStatus.Pending).orElse(false)) {
            throw new DomainException("The run is awaiting approval; wait for the decision before recalculating.");
        }
        PayrollPeriod period = periodsRepo.findById(run.getPeriodId()).orElseThrow();
        if (period.getStatus() != PayrollPeriodStatus.Open) throw new DomainException("The payroll period is closed.");

        Long ouId = run.getOperatingUnitId();
        Long leId = ouId == null ? null
                : ousRepo.findById(ouId).map(OperatingUnit::getLegalEntityId).orElse(null);
        HrSetup setup = setupsRepo.findAllByOrderByIdAsc().stream()
                .filter(s -> leId == null || s.getLegalEntityId() == leId)
                .findFirst()
                .orElseThrow(() -> new DomainException("HR setup is missing for the legal entity."));

        release(run.getId());

        LocalDate pStart = period.getStartDate();
        LocalDate pEnd = period.getEndDate();
        LocalDate nextStart = pEnd.plusDays(1);
        LocalDate nextEnd = endOfMonth(nextStart);
        int periodDays = (int) ChronoUnit.DAYS.between(pStart, pEnd) + 1;
        int basis = Math.max(1, setup.getMonthDaysBasis());

        List<Employee> emps = employeesRepo.findAllByOrderByEmployeeNumberAsc().stream()
                .filter(e -> ouId == null || Objects.equals(e.getOperatingUnitId(), ouId))
                .filter(e -> e.getHireDate() == null || !e.getHireDate().isAfter(pEnd))
                .filter(e -> e.getTerminationDate() == null || !e.getTerminationDate().isBefore(pStart))
                .filter(e -> e.isActive() || e.getTerminationDate() != null)
                .toList();
        List<Long> ids = emps.stream().map(Employee::getId).toList();

        Map<Long, SalaryComponent> comps = new HashMap<>();
        compsRepo.findAll().forEach(c -> comps.put(c.getId(), c));

        Map<Long, List<EmployeeSalary>> salByEmp = new HashMap<>();
        if (!ids.isEmpty()) {
            for (EmployeeSalary s : salariesRepo.findByEmployeeIdIn(ids)) {
                if (!s.getEffectiveFrom().isAfter(pEnd) && (s.getEffectiveTo() == null || !s.getEffectiveTo().isBefore(pStart))) {
                    salByEmp.computeIfAbsent(s.getEmployeeId(), k -> new ArrayList<>()).add(s);
                }
            }
        }
        Map<Long, List<PayrollEntry>> entriesByEmp = new HashMap<>();
        if (!ids.isEmpty()) {
            for (PayrollEntry e : entriesRepo.findByPeriodIdAndStatusAndPayrollRunIdIsNullAndEmployeeIdIn(
                    period.getId(), PayrollEntryStatus.Open, ids)) {
                entriesByEmp.computeIfAbsent(e.getEmployeeId(), k -> new ArrayList<>()).add(e);
            }
        }
        Map<Long, List<EmployeeLoan>> loansByEmp = new HashMap<>();
        if (!ids.isEmpty()) {
            for (EmployeeLoan l : loansRepo.findByEmployeeIdInAndStatus(ids, LoanStatus.Active)) {
                if (l.getOutstanding().compareTo(BigDecimal.ZERO) > 0 && !l.getStartDate().isAfter(pEnd)) {
                    loansByEmp.computeIfAbsent(l.getEmployeeId(), k -> new ArrayList<>()).add(l);
                }
            }
        }
        Map<Long, String> deptCc = new HashMap<>();
        departmentsRepo.findAll().forEach(d -> deptCc.put(d.getId(), d.getCostCentre()));
        Map<Long, BigDecimal> shiftDiffPct = new HashMap<>();
        shiftsRepo.findAll().forEach(s -> shiftDiffPct.put(s.getId(), s.getDifferentialPercent()));
        Set<Long> banked = new HashSet<>();
        if (!ids.isEmpty()) bankAcctsRepo.findByEmployeeIdInAndIsActiveTrue(ids).forEach(b -> banked.add(b.getEmployeeId()));

        List<AttendanceDay> attDays = ids.isEmpty() ? List.of()
                : attDaysRepo.findByEmployeeIdInAndWorkDateBetweenOrderByWorkDateAsc(ids, pStart, pEnd).stream()
                        .filter(a -> a.getPayrollRunId() == null).toList();
        Map<Long, Map<AttendanceDayType, Integer>> otByEmp = new HashMap<>();
        Map<Long, Map<Long, Integer>> diffByEmp = new HashMap<>();
        Map<Long, Integer> absentByEmp = new HashMap<>();
        for (AttendanceDay a : attDays) {
            if (a.getOvertimeApproval() == OvertimeApproval.Approved && a.getApprovedOvertimeMinutes() > 0) {
                otByEmp.computeIfAbsent(a.getEmployeeId(), k -> new EnumMap<>(AttendanceDayType.class))
                        .merge(a.getDayType(), a.getApprovedOvertimeMinutes(), Integer::sum);
            }
            if (a.getShiftDifferentialMinutes() > 0 && a.getShiftId() != null) {
                diffByEmp.computeIfAbsent(a.getEmployeeId(), k -> new HashMap<>())
                        .merge(a.getShiftId(), a.getShiftDifferentialMinutes(), Integer::sum);
            }
            if (a.getStatus() == AttendanceStatus.Absent) {
                absentByEmp.merge(a.getEmployeeId(), 1, Integer::sum);
            }
        }

        Map<Long, LeaveType> ltMap = new HashMap<>();
        leaveTypesRepo.findAll().forEach(t -> ltMap.put(t.getId(), t));
        Map<Long, List<LeaveRequest>> leavesByEmp = new HashMap<>();
        if (!ids.isEmpty()) {
            for (LeaveRequest lr : leavesRepo.findByEmployeeIdIn(ids)) {
                if (lr.getStatus() == LeaveRequestStatus.Approved
                        && !lr.getStartDate().isAfter(nextEnd) && !lr.getEndDate().isBefore(pStart)) {
                    leavesByEmp.computeIfAbsent(lr.getEmployeeId(), k -> new ArrayList<>()).add(lr);
                }
            }
        }

        SalaryComponent cOt = pickComponent(comps.values(), ComponentCategory.Overtime);
        SalaryComponent cSd = pickComponent(comps.values(), ComponentCategory.ShiftDifferential);
        SalaryComponent cLs = pickComponent(comps.values(), ComponentCategory.LeaveSalary);
        SalaryComponent cGosi = pickComponent(comps.values(), ComponentCategory.Gosi);
        SalaryComponent cAbs = pickComponent(comps.values(), ComponentCategory.Absence);
        SalaryComponent cUnp = pickComponent(comps.values(), ComponentCategory.UnpaidLeave);

        List<PayrollResult> savedResults = new ArrayList<>();
        List<Long> lockEntries = new ArrayList<>();
        List<Long> lockLeaves = new ArrayList<>();
        BigDecimal bdBasis = BigDecimal.valueOf(basis);
        BigDecimal bdStdHrs = BigDecimal.valueOf(Math.max(1, setup.getStandardHoursPerDay()));
        BigDecimal bdSixty = BigDecimal.valueOf(60);
        BigDecimal bdHundred = BigDecimal.valueOf(100);

        for (Employee emp : emps) {
            HrRules.EmploymentSpan span = HrRules.employment(pStart, pEnd, emp.getHireDate(), emp.getTerminationDate());
            LocalDate to = span.to();
            int empDays = span.days();
            BigDecimal f = HrRules.prorationFactor(empDays, periodDays, basis);

            PayrollResult res = new PayrollResult();
            res.setRunId(run.getId());
            res.setEmployeeId(emp.getId());
            res.setDepartmentId(emp.getDepartmentId());
            res.setPayMethod(emp.getPayMethod());
            res.setCalendarDays(BigDecimal.valueOf(empDays));
            res.setCostCentre(emp.getCostCentre() != null ? emp.getCostCentre()
                    : (emp.getDepartmentId() == null ? null : deptCc.get(emp.getDepartmentId())));

            List<PayrollResultLine> empLines = new ArrayList<>();
            List<String> warns = new ArrayList<>();
            List<String> errors = new ArrayList<>();

            List<EmployeeSalary> empSals = salByEmp.getOrDefault(emp.getId(), List.of()).stream()
                    .filter(s -> !s.getEffectiveFrom().isAfter(to) && (s.getEffectiveTo() == null || !s.getEffectiveTo().isBefore(to)))
                    .sorted(Comparator.comparingInt((EmployeeSalary s) -> comps.get(s.getComponentId()).getSeq())
                            .thenComparingLong(EmployeeSalary::getComponentId))
                    .toList();
            if (empSals.isEmpty()) warns.add("No salary defined.");
            if (emp.getHireDate() == null) warns.add("Hire date is missing.");

            BigDecimal monthlyGross = BigDecimal.ZERO, basic = BigDecimal.ZERO, dailyBase = BigDecimal.ZERO,
                    gosiRaw = BigDecimal.ZERO, eosbWage = BigDecimal.ZERO;
            int seq = 0;
            for (EmployeeSalary row : empSals) {
                SalaryComponent c = comps.get(row.getComponentId());
                BigDecimal amt = c.isProrated() ? HrRules.round2(row.getAmount().multiply(f)) : row.getAmount();
                String note = c.isProrated() && f.compareTo(BigDecimal.ONE) < 0 ? "Prorated " + empDays + "/" + basis + " days" : null;
                seq = addLine(empLines, c, c.getKind(), BigDecimal.ZERO, row.getAmount(), amt, note, seq);
                if (c.getKind() != ComponentKind.Earning) continue;
                monthlyGross = monthlyGross.add(row.getAmount());
                if (c.getCategory() == ComponentCategory.Basic) basic = basic.add(row.getAmount());
                if (c.isProrated()) dailyBase = dailyBase.add(row.getAmount());
                if (c.isGosiApplicable()) gosiRaw = gosiRaw.add(row.getAmount());
                if (c.isEosbApplicable()) eosbWage = eosbWage.add(row.getAmount());
            }

            BigDecimal daily = dailyBase.divide(bdBasis, 8, RoundingMode.HALF_UP);
            BigDecimal otBase = setup.isOvertimeOnBasicOnly() ? basic : monthlyGross;
            BigDecimal otHourly = otBase.divide(bdBasis, 8, RoundingMode.HALF_UP).divide(bdStdHrs, 8, RoundingMode.HALF_UP);
            BigDecimal basicHourly = basic.divide(bdBasis, 8, RoundingMode.HALF_UP).divide(bdStdHrs, 8, RoundingMode.HALF_UP);

            Map<AttendanceDayType, Integer> empOt = otByEmp.getOrDefault(emp.getId(), Map.of());
            for (AttendanceDayType dt : AttendanceDayType.values()) {
                Integer mins = empOt.get(dt);
                if (mins == null || mins <= 0) continue;
                BigDecimal mult = HrRules.overtimeMultiplier(dt, setup);
                BigDecimal hours = BigDecimal.valueOf(mins).divide(bdSixty, 4, RoundingMode.HALF_UP);
                BigDecimal rate = otHourly.multiply(mult).setScale(6, RoundingMode.HALF_UP);
                if (need(cOt, "Overtime", errors) != null) {
                    seq = addLine(empLines, cOt, ComponentKind.Earning, hours, rate,
                            HrRules.round2(hours.multiply(rate)),
                            dt.name() + " x" + mult.stripTrailingZeros().toPlainString(), seq);
                }
            }

            Map<Long, Integer> empDiff = diffByEmp.getOrDefault(emp.getId(), Map.of());
            for (Map.Entry<Long, Integer> sd : empDiff.entrySet()) {
                BigDecimal pct = shiftDiffPct.getOrDefault(sd.getKey(), BigDecimal.ZERO);
                BigDecimal hours = BigDecimal.valueOf(sd.getValue()).divide(bdSixty, 4, RoundingMode.HALF_UP);
                BigDecimal rate = basicHourly.multiply(pct).divide(bdHundred, 6, RoundingMode.HALF_UP);
                if (need(cSd, "ShiftDifferential", errors) != null) {
                    seq = addLine(empLines, cSd, ComponentKind.Earning, hours, rate,
                            HrRules.round2(hours.multiply(rate)),
                            "Shift differential " + pct.stripTrailingZeros().toPlainString() + "%", seq);
                }
            }

            BigDecimal unpaidLeave = BigDecimal.ZERO;
            for (LeaveRequest lr : leavesByEmp.getOrDefault(emp.getId(), List.of())) {
                LeaveType t = ltMap.get(lr.getLeaveTypeId());
                if (t == null) continue;
                if (t.getPayPercent().compareTo(BigDecimal.ZERO) == 0) {
                    unpaidLeave = unpaidLeave.add(HrRules.leaveDaysIn(lr, pStart, pEnd));
                }
                if (t.getKind() != LeaveKind.Annual) continue;
                if (lr.getAdvancePaidRunId() != null) {
                    BigDecimal prepaid = HrRules.leaveDaysIn(lr, pStart, pEnd);
                    if (prepaid.compareTo(BigDecimal.ZERO) > 0 && need(cLs, "LeaveSalary", errors) != null) {
                        seq = addLine(empLines, cLs, ComponentKind.Deduction, prepaid,
                                daily.setScale(6, RoundingMode.HALF_UP), HrRules.round2(prepaid.multiply(daily)),
                                "Leave " + lr.getNumber() + " paid in advance", seq);
                    }
                } else if (lr.isPayInAdvance() && !lr.getStartDate().isBefore(nextStart) && !lr.getStartDate().isAfter(nextEnd)
                        && need(cLs, "LeaveSalary", errors) != null) {
                    BigDecimal perDay = monthlyGross.divide(bdBasis, 8, RoundingMode.HALF_UP);
                    seq = addLine(empLines, cLs, ComponentKind.Earning, lr.getDays(),
                            perDay.setScale(6, RoundingMode.HALF_UP), HrRules.round2(lr.getDays().multiply(perDay)),
                            "Leave " + lr.getNumber() + " salary in advance (" + lr.getStartDate() + ")", seq);
                    lockLeaves.add(lr.getId());
                }
            }

            BigDecimal absentDays = BigDecimal.valueOf(absentByEmp.getOrDefault(emp.getId(), 0));
            BigDecimal unpaidTotal = BigDecimal.valueOf(empDays).min(unpaidLeave.add(absentDays));
            res.setUnpaidDays(unpaidTotal);
            if (unpaidLeave.compareTo(BigDecimal.ZERO) > 0 && need(cUnp, "UnpaidLeave", errors) != null) {
                seq = addLine(empLines, cUnp, ComponentKind.Deduction, unpaidLeave,
                        daily.setScale(6, RoundingMode.HALF_UP), HrRules.round2(unpaidLeave.multiply(daily)), "Unpaid leave", seq);
            }
            if (absentDays.compareTo(BigDecimal.ZERO) > 0 && need(cAbs, "Absence", errors) != null) {
                seq = addLine(empLines, cAbs, ComponentKind.Deduction, absentDays,
                        daily.setScale(6, RoundingMode.HALF_UP), HrRules.round2(absentDays.multiply(daily)), "Absence", seq);
            }

            for (PayrollEntry en : entriesByEmp.getOrDefault(emp.getId(), List.of())) {
                SalaryComponent c = comps.get(en.getComponentId());
                seq = addLine(empLines, c, c.getKind(), BigDecimal.ZERO, en.getAmount(), en.getAmount(), en.getNote(), seq);
                lockEntries.add(en.getId());
            }

            for (EmployeeLoan loan : loansByEmp.getOrDefault(emp.getId(), List.of())) {
                BigDecimal amt = loan.getInstallmentAmount().min(loan.getOutstanding());
                SalaryComponent c = comps.get(loan.getComponentId());
                PayrollEntry pe = new PayrollEntry();
                pe.setEmployeeId(emp.getId());
                pe.setPeriodId(period.getId());
                pe.setComponentId(c.getId());
                pe.setAmount(amt);
                pe.setLoanId(loan.getId());
                pe.setNote("Loan " + loan.getNumber());
                pe.setStatus(PayrollEntryStatus.Processed);
                pe.setPayrollRunId(run.getId());
                entriesRepo.save(pe);
                seq = addLine(empLines, c, ComponentKind.Deduction, BigDecimal.ZERO, amt, amt,
                        String.format(Locale.ROOT, "Loan %s (outstanding %.2f)", loan.getNumber(), loan.getOutstanding()), seq);
            }

            res.setGosiBase(HrRules.gosiBase(gosiRaw, setup));
            BigDecimal[] gosiAmts = HrRules.gosi(emp.getGosiType(), res.getGosiBase(), setup);
            if (gosiAmts[0].compareTo(BigDecimal.ZERO) > 0 && need(cGosi, "Gosi", errors) != null) {
                res.setEmployeeGosi(gosiAmts[0]);
                seq = addLine(empLines, cGosi, ComponentKind.Deduction, BigDecimal.ZERO,
                        setup.getGosiSaudiEmployeePercent(), gosiAmts[0], "GOSI " + emp.getGosiType(), seq);
            }
            res.setEmployerGosi(gosiAmts[1]);
            if (emp.getHireDate() != null) {
                res.setEosbAccrual(HrRules.eosbMonthlyAccrual(eosbWage, HrRules.serviceYears(emp.getHireDate(), to), f));
            }

            BigDecimal earn = empLines.stream().filter(l -> l.getKind() == ComponentKind.Earning)
                    .map(PayrollResultLine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal ded = empLines.stream().filter(l -> l.getKind() == ComponentKind.Deduction)
                    .map(PayrollResultLine::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            res.setEarnings(earn);
            res.setDeductions(ded);
            res.setNet(earn.subtract(ded));
            res.setPaidDays(BigDecimal.ZERO.max(BigDecimal.valueOf(empDays).subtract(res.getUnpaidDays())));
            if (res.getNet().compareTo(BigDecimal.ZERO) < 0) errors.add("Net pay is negative.");
            if (emp.getPayMethod() == PayMethod.Bank && res.getNet().compareTo(BigDecimal.ZERO) > 0 && !banked.contains(emp.getId())) {
                errors.add("No active bank account for bank transfer.");
            }
            List<String> msgs = new ArrayList<>(errors);
            msgs.addAll(warns);
            String msg = String.join(" ", msgs);
            res.setStatus(!errors.isEmpty() ? PayrollResultStatus.Error
                    : (!warns.isEmpty() ? PayrollResultStatus.Warning : PayrollResultStatus.Ok));
            res.setMessage(msg.isEmpty() ? null : (msg.length() > 500 ? msg.substring(0, 500) : msg));

            res = resultsRepo.saveAndFlush(res);
            for (PayrollResultLine line : empLines) line.setResultId(res.getId());
            if (!empLines.isEmpty()) resultLinesRepo.saveAll(empLines);
            savedResults.add(res);
        }

        if (!lockEntries.isEmpty()) {
            for (PayrollEntry pe : entriesRepo.findAllById(lockEntries)) {
                pe.setStatus(PayrollEntryStatus.Processed);
                pe.setPayrollRunId(run.getId());
                entriesRepo.save(pe);
            }
        }
        if (!lockLeaves.isEmpty()) {
            for (LeaveRequest lr : leavesRepo.findAllById(lockLeaves)) {
                lr.setAdvancePaidRunId(run.getId());
                leavesRepo.save(lr);
            }
        }
        for (AttendanceDay a : attDays) {
            a.setPayrollRunId(run.getId());
            attDaysRepo.save(a);
        }

        run.setStatus(PayrollRunStatus.Calculated);
        run.setCalculatedAt(Instant.now());
        run.setWorkflowInstanceId(null);
        run.setEmployeeCount(savedResults.size());
        run.setTotalEarnings(savedResults.stream().map(PayrollResult::getEarnings).reduce(BigDecimal.ZERO, BigDecimal::add));
        run.setTotalDeductions(savedResults.stream().map(PayrollResult::getDeductions).reduce(BigDecimal.ZERO, BigDecimal::add));
        run.setTotalNet(savedResults.stream().map(PayrollResult::getNet).reduce(BigDecimal.ZERO, BigDecimal::add));
        run.setTotalEmployerGosi(savedResults.stream().map(PayrollResult::getEmployerGosi).reduce(BigDecimal.ZERO, BigDecimal::add));
        run.setTotalEosbAccrual(savedResults.stream().map(PayrollResult::getEosbAccrual).reduce(BigDecimal.ZERO, BigDecimal::add));
        return runsRepo.save(run);
    }

    private static SalaryComponent pickComponent(Collection<SalaryComponent> all, ComponentCategory cat) {
        return all.stream().filter(c -> c.isActive() && c.getCategory() == cat)
                .min(Comparator.comparingInt(SalaryComponent::getSeq).thenComparingLong(SalaryComponent::getId))
                .orElse(null);
    }

    private static SalaryComponent need(SalaryComponent c, String what, List<String> errors) {
        if (c == null) errors.add("No active " + what + " component is defined.");
        return c;
    }

    private static int addLine(List<PayrollResultLine> lines, SalaryComponent c, ComponentKind kind,
                               BigDecimal qty, BigDecimal rate, BigDecimal amt, String note, int seq) {
        if (amt == null || amt.compareTo(BigDecimal.ZERO) == 0) return seq;
        PayrollResultLine l = new PayrollResultLine();
        l.setComponentId(c.getId());
        l.setKind(kind);
        l.setCategory(c.getCategory());
        l.setQuantity(qty == null ? BigDecimal.ZERO : qty);
        l.setRate(rate == null ? BigDecimal.ZERO : rate);
        l.setAmount(amt);
        l.setNote(note != null && note.length() > 200 ? note.substring(0, 200) : note);
        l.setSeq(++seq);
        lines.add(l);
        return seq;
    }
}
