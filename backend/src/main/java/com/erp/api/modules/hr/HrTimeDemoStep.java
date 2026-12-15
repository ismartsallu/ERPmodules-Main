package com.erp.api.modules.hr;

import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.modules.workflow.*;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Component
public class HrTimeDemoStep implements DemoStep {
    private final ShiftRepository shifts;
    private final EmployeeShiftRepository empShifts;
    private final PublicHolidayRepository holidays;
    private final LeaveTypeRepository leaveTypes;
    private final LeaveEntryRepository leaveEntries;
    private final EmployeeRepository employees;
    private final ApprovalLimitRepository limits;
    private final AttendancePunchRepository punches;
    private final AttendanceDayRepository attDays;
    private final HrTimeLeaveService leaveSvc;
    private final HrTimeProcessor processor;
    private final WorkflowStepRepository wfSteps;
    private final WorkflowService wfSvc;

    public HrTimeDemoStep(
            ShiftRepository shifts, EmployeeShiftRepository empShifts,
            PublicHolidayRepository holidays, LeaveTypeRepository leaveTypes,
            LeaveEntryRepository leaveEntries, EmployeeRepository employees,
            ApprovalLimitRepository limits, AttendancePunchRepository punches,
            AttendanceDayRepository attDays, HrTimeLeaveService leaveSvc,
            HrTimeProcessor processor, WorkflowStepRepository wfSteps,
            WorkflowService wfSvc
    ) {
        this.shifts = shifts;
        this.empShifts = empShifts;
        this.holidays = holidays;
        this.leaveTypes = leaveTypes;
        this.leaveEntries = leaveEntries;
        this.employees = employees;
        this.limits = limits;
        this.punches = punches;
        this.attDays = attDays;
        this.leaveSvc = leaveSvc;
        this.processor = processor;
        this.wfSteps = wfSteps;
        this.wfSvc = wfSvc;
    }

    @Override
    public int order() {
        return 310;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);

        Shift dayShift = shifts.findByCode("DAY").orElseGet(() -> {
            Shift s = new Shift();
            s.setCode("DAY");
            s.setName("Standard Day Shift (08:00-17:00)");
            s.setStartTime(LocalTime.of(8, 0));
            s.setEndTime(LocalTime.of(17, 0));
            s.setBreakMinutes(60);
            s.setGraceMinutes(15);
            s.setWeeklyOffDays(List.of(5, 6));
            s.setDifferentialPercent(BigDecimal.ZERO);
            s.setActive(true);
            return shifts.save(s);
        });
        Shift nightShift = shifts.findByCode("WH-NIGHT").orElseGet(() -> {
            Shift s = new Shift();
            s.setCode("WH-NIGHT");
            s.setName("Warehouse Evening Shift (14:00-23:00)");
            s.setStartTime(LocalTime.of(14, 0));
            s.setEndTime(LocalTime.of(23, 0));
            s.setBreakMinutes(60);
            s.setGraceMinutes(15);
            s.setWeeklyOffDays(List.of(5, 6));
            s.setDifferentialPercent(new BigDecimal("15.00"));
            s.setActive(true);
            return shifts.save(s);
        });

        List<Employee> allEmp = employees.findByIsActiveTrueOrderByEmployeeNumberAsc();
        for (Employee e : allEmp) {
            if (empShifts.findByEmployeeId(e.getId()).isEmpty()) {
                EmployeeShift es = new EmployeeShift();
                es.setEmployeeId(e.getId());
                es.setShiftId("EMP-012".equals(e.getEmployeeNumber()) ? nightShift.getId() : dayShift.getId());
                es.setEffectiveFrom(c.d(1, 1));
                empShifts.save(es);
            }
        }

        ensureHoliday(c.d(3, 30), "Eid Al-Fitr Holiday", "إجازة عيد الفطر");
        ensureHoliday(c.d(6, 6), "Eid Al-Adha Holiday", "إجازة عيد الأضحى");
        ensureHoliday(c.d(9, 23), "Saudi National Day", "اليوم الوطني السعودي");

        LeaveType annual = ensureLeaveType("ANNUAL", "Annual Leave", "إجازة سنوية", LeaveKind.Annual,
                new BigDecimal("100"), LeaveAccrual.Monthly, new BigDecimal("21"), new BigDecimal("30"), 5, new BigDecimal("15"), false, false, false);
        LeaveType sick = ensureLeaveType("SICK", "Sick Leave", "إجازة مرضية", LeaveKind.Sick,
                new BigDecimal("100"), LeaveAccrual.None, new BigDecimal("30"), new BigDecimal("30"), 5, BigDecimal.ZERO, true, false, false);
        LeaveType unpaid = ensureLeaveType("UNPAID", "Unpaid Leave", "إجازة بدون راتب", LeaveKind.Unpaid,
                BigDecimal.ZERO, LeaveAccrual.None, BigDecimal.ZERO, BigDecimal.ZERO, 0, BigDecimal.ZERO, false, false, true);
        ensureLeaveType("HAJJ", "Hajj Leave", "إجازة حج", LeaveKind.Hajj,
                new BigDecimal("100"), LeaveAccrual.None, new BigDecimal("10"), new BigDecimal("10"), 2, BigDecimal.ZERO, true, false, false);

        if (limits.findByDocumentType("LEAVE").isEmpty()) {
            for (String title : List.of("Finance Manager", "Procurement Manager", "Chief Financial Officer", "Chief Executive Officer", "HR Officer")) {
                ApprovalLimit al = new ApprovalLimit();
                al.setDocumentType("LEAVE");
                al.setJobTitle(title);
                al.setMaxAmount(new BigDecimal("90"));
                limits.save(al);
            }
        }

        for (Employee e : allEmp) {
            if (leaveEntries.findByEmployeeIdAndLeaveTypeId(e.getId(), annual.getId()).isEmpty()) {
                addLeaveEntry(e.getId(), annual.getId(), c.d(1, 1), LeaveEntryKind.Opening, new BigDecimal("12.00"), "OPENING-2026");
                for (int m = 1; m <= 9; m++) {
                    addLeaveEntry(e.getId(), annual.getId(), c.d(m, 28), LeaveEntryKind.Accrual, new BigDecimal("1.75"), "ACC-2026-" + String.format("%02d", m));
                }
                addLeaveEntry(e.getId(), sick.getId(), c.d(1, 1), LeaveEntryKind.Opening, new BigDecimal("30.00"), "SICK-2026");
            }
        }

        // Approved annual leave (EMP-004 in Sept)
        Employee emp4 = findEmp(allEmp, "EMP-004");
        if (emp4 != null) {
            submitAndApproveLeave(c, emp4, annual.getId(), c.d(9, 13), c.d(9, 15), "Family trip", false);
        }
        // Approved 2-day unpaid leave (EMP-008 in Sept, exercises UnpaidLeave deduction in Sept payroll)
        Employee emp8 = findEmp(allEmp, "EMP-008");
        if (emp8 != null) {
            submitAndApproveLeave(c, emp8, unpaid.getId(), c.d(9, 20), c.d(9, 21), "Personal errand", false);
        }
        // Pending annual leave (EMP-007 in Oct)
        Employee emp7 = findEmp(allEmp, "EMP-007");
        if (emp7 != null && emp7.getUserId() != null) {
            c.actAs(emp7.getUserId());
            try {
                leaveSvc.request(emp7, new HrTimeLeaveService.LeaveRequestInput(
                        annual.getId(), c.d(11, 8), c.d(11, 11), "Planned November vacation", null, false
                ));
            } catch (DomainException ignored) {
            }
        }

        c.actAs(c.adminUserId);
        // Attendance punches for Sept 2026 & Oct 1-15 2026
        LocalDate sepStart = c.d(9, 1);
        LocalDate sepEnd = c.d(9, 30);
        LocalDate octEnd = c.d(10, 15);
        Set<Long> holidaySet = Set.of(c.d(9, 23).toEpochDay());

        for (Employee e : allEmp) {
            boolean night = "EMP-012".equals(e.getEmployeeNumber());
            LocalTime inTime = night ? LocalTime.of(14, 2) : LocalTime.of(8, 3);
            LocalTime outTime = night ? LocalTime.of(23, 5) : LocalTime.of(17, 10);

            for (LocalDate d = sepStart; !d.isAfter(octEnd); d = d.plusDays(1)) {
                int dow = d.getDayOfWeek().getValue() % 7;
                if (dow == 5 || dow == 6 || holidaySet.contains(d.toEpochDay())) continue;
                // Skip EMP-004's leave dates & EMP-008's unpaid leave & one absent day for EMP-009 on Sep 27
                if ("EMP-004".equals(e.getEmployeeNumber()) && !d.isBefore(c.d(9, 13)) && !d.isAfter(c.d(9, 15))) continue;
                if ("EMP-008".equals(e.getEmployeeNumber()) && !d.isBefore(c.d(9, 20)) && !d.isAfter(c.d(9, 21))) continue;
                if ("EMP-009".equals(e.getEmployeeNumber()) && d.equals(c.d(9, 27))) continue; // 1 day absent

                LocalTime dayOut = outTime;
                if (("EMP-007".equals(e.getEmployeeNumber()) || "EMP-009".equals(e.getEmployeeNumber()))
                        && (d.equals(c.d(9, 10)) || d.equals(c.d(10, 5)))) {
                    dayOut = LocalTime.of(19, 15); // 2+ hrs overtime
                }
                addPunch(e.getId(), d, inTime, PunchDirection.In);
                addPunch(e.getId(), d, dayOut, PunchDirection.Out);
            }
        }

        List<Long> ids = allEmp.stream().map(Employee::getId).toList();
        processor.process(ids, sepStart, sepEnd);
        processor.process(ids, c.d(10, 1), octEnd);

        for (AttendanceDay ad : attDays.findByOvertimeMinutesGreaterThan(0)) {
            if (ad.getOvertimeApproval() == OvertimeApproval.Pending) {
                try {
                    processor.decideOvertime(ad.getId(), true, null);
                } catch (DomainException ignored) {
                }
            }
        }
    }

    private void ensureHoliday(LocalDate date, String name, String nameAr) {
        if (holidays.findByDate(date).isPresent()) return;
        PublicHoliday h = new PublicHoliday();
        h.setDate(date);
        h.setName(name);
        h.setNameAr(nameAr);
        holidays.save(h);
    }

    private LeaveType ensureLeaveType(
            String code, String name, String nameAr, LeaveKind kind,
            BigDecimal payPct, LeaveAccrual accrual, BigDecimal daysPerYr, BigDecimal seniorDays,
            int seniorAfter, BigDecimal carry, boolean calDays, boolean attach, boolean allowNeg
    ) {
        return leaveTypes.findByCode(code).orElseGet(() -> {
            LeaveType t = new LeaveType();
            t.setCode(code);
            t.setName(name);
            t.setNameAr(nameAr);
            t.setKind(kind);
            t.setPayPercent(payPct);
            t.setAccrual(accrual);
            t.setDaysPerYear(daysPerYr);
            t.setSeniorDaysPerYear(seniorDays);
            t.setSeniorAfterYears(seniorAfter);
            t.setMaxCarryForward(carry);
            t.setCountsCalendarDays(calDays);
            t.setRequiresAttachment(attach);
            t.setAllowNegative(allowNeg);
            t.setActive(true);
            return leaveTypes.save(t);
        });
    }

    private void addLeaveEntry(long empId, long typeId, LocalDate d, LeaveEntryKind kind, BigDecimal days, String ref) {
        LeaveEntry e = new LeaveEntry();
        e.setEmployeeId(empId);
        e.setLeaveTypeId(typeId);
        e.setDate(d);
        e.setKind(kind);
        e.setDays(days);
        e.setReference(ref);
        leaveEntries.save(e);
    }

    private void submitAndApproveLeave(DemoContext c, Employee e, long typeId, LocalDate from, LocalDate to, String reason, boolean advance) {
        if (e.getUserId() == null) return;
        try {
            c.actAs(e.getUserId());
            LeaveRequest lr = leaveSvc.request(e, new HrTimeLeaveService.LeaveRequestInput(typeId, from, to, reason, null, advance));
            if (lr.getWorkflowInstanceId() != null) {
                for (WorkflowStep step : wfSteps.findByInstanceIdOrderBySeqAsc(lr.getWorkflowInstanceId())) {
                    if (step.getStatus() == StepStatus.Pending) {
                        c.actAs(step.getApproverUserId());
                        wfSvc.act(step.getId(), "approve", "Approved", null);
                    }
                }
            }
        } catch (DomainException ignored) {
        }
    }

    private void addPunch(long empId, LocalDate d, LocalTime t, PunchDirection dir) {
        Instant ts = HrRules.atRiyadh(d, t);
        if (punches.existsByEmployeeIdAndPunchAt(empId, ts)) return;
        AttendancePunch p = new AttendancePunch();
        p.setEmployeeId(empId);
        p.setPunchAt(ts);
        p.setDirection(dir);
        p.setSource(PunchSource.Device);
        p.setDeviceId("BIO-RUH-01");
        punches.save(p);
    }

    private static Employee findEmp(List<Employee> list, String num) {
        return list.stream().filter(e -> num.equals(e.getEmployeeNumber())).findFirst().orElse(null);
    }
}
