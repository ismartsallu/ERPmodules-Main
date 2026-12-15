package com.erp.api.modules.hr;

import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class HrTimeProcessor {
    public record ProcessResult(int processed, int locked) {}

    private final EmployeeRepository employees;
    private final ShiftRepository shiftsRepo;
    private final EmployeeShiftRepository assignsRepo;
    private final PublicHolidayRepository holidaysRepo;
    private final LeaveRequestRepository leavesRepo;
    private final LeaveTypeRepository leaveTypesRepo;
    private final AttendancePunchRepository punchesRepo;
    private final AttendanceDayRepository daysRepo;
    private final HrTimeScope scope;

    public HrTimeProcessor(
            EmployeeRepository employees,
            ShiftRepository shiftsRepo,
            EmployeeShiftRepository assignsRepo,
            PublicHolidayRepository holidaysRepo,
            LeaveRequestRepository leavesRepo,
            LeaveTypeRepository leaveTypesRepo,
            AttendancePunchRepository punchesRepo,
            AttendanceDayRepository daysRepo,
            HrTimeScope scope
    ) {
        this.employees = employees;
        this.shiftsRepo = shiftsRepo;
        this.assignsRepo = assignsRepo;
        this.holidaysRepo = holidaysRepo;
        this.leavesRepo = leavesRepo;
        this.leaveTypesRepo = leaveTypesRepo;
        this.punchesRepo = punchesRepo;
        this.daysRepo = daysRepo;
        this.scope = scope;
    }

    @Transactional
    public ProcessResult process(Collection<Long> employeeIds, LocalDate from, LocalDate to) {
        if (to.isBefore(from)) throw new DomainException("The end date is before the start date.");
        if (ChronoUnit.DAYS.between(from, to) > 366) throw new DomainException("Process at most one year at a time.");
        if (employeeIds == null || employeeIds.isEmpty()) return new ProcessResult(0, 0);

        List<Employee> emps = employees.findAllById(employeeIds);
        List<Long> ids = emps.stream().map(Employee::getId).toList();
        if (ids.isEmpty()) return new ProcessResult(0, 0);

        Map<Long, Shift> shiftMap = new HashMap<>();
        shiftsRepo.findAll().forEach(s -> shiftMap.put(s.getId(), s));
        Shift defaultShift = shiftsRepo.findFirstByIsActiveTrueOrderByIdAsc().orElse(null);

        Map<Long, List<EmployeeShift>> assignByEmp = new HashMap<>();
        for (EmployeeShift a : assignsRepo.findByEmployeeIdIn(ids)) {
            if (!a.getEffectiveFrom().isAfter(to) && (a.getEffectiveTo() == null || !a.getEffectiveTo().isBefore(from))) {
                assignByEmp.computeIfAbsent(a.getEmployeeId(), k -> new ArrayList<>()).add(a);
            }
        }

        Set<LocalDate> holidays = new HashSet<>();
        holidaysRepo.findByDateBetweenOrderByDateAsc(from, to).forEach(h -> holidays.add(h.getDate()));

        Map<Long, LeaveType> ltMap = new HashMap<>();
        leaveTypesRepo.findAll().forEach(t -> ltMap.put(t.getId(), t));

        Map<Long, List<LeaveRequest>> leavesByEmp = new HashMap<>();
        for (LeaveRequest r : leavesRepo.findByEmployeeIdIn(ids)) {
            if (r.getStatus() == LeaveRequestStatus.Approved
                    && !r.getStartDate().isAfter(to) && !r.getEndDate().isBefore(from)) {
                leavesByEmp.computeIfAbsent(r.getEmployeeId(), k -> new ArrayList<>()).add(r);
            }
        }

        Instant winFrom = HrRules.atRiyadh(from.minusDays(1), LocalTime.MIN);
        Instant winTo = HrRules.atRiyadh(to.plusDays(2), LocalTime.MIN);
        Map<Long, List<AttendancePunch>> punchesByEmp = new HashMap<>();
        for (AttendancePunch p : punchesRepo.findByEmployeeIdInAndPunchAtBetweenOrderByPunchAtAsc(ids, winFrom, winTo)) {
            punchesByEmp.computeIfAbsent(p.getEmployeeId(), k -> new ArrayList<>()).add(p);
        }

        record DayKey(long empId, LocalDate dt) {}
        Map<DayKey, AttendanceDay> existing = new HashMap<>();
        for (AttendanceDay d : daysRepo.findByEmployeeIdInAndWorkDateBetweenOrderByWorkDateAsc(ids, from, to)) {
            existing.put(new DayKey(d.getEmployeeId(), d.getWorkDate()), d);
        }

        LocalDate today = HrRules.todayRiyadh();
        int processed = 0, locked = 0;

        for (Employee e : emps) {
            for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
                final LocalDate curDate = date;
                AttendanceDay row = existing.get(new DayKey(e.getId(), curDate));
                if (row != null && row.getPayrollRunId() != null) {
                    locked++;
                    continue;
                }
                if ((e.getHireDate() != null && e.getHireDate().isAfter(curDate))
                        || (e.getTerminationDate() != null && e.getTerminationDate().isBefore(curDate))) {
                    continue;
                }

                Shift shift = assignByEmp.getOrDefault(e.getId(), List.of()).stream()
                        .filter(a -> !a.getEffectiveFrom().isAfter(curDate)
                                && (a.getEffectiveTo() == null || !a.getEffectiveTo().isBefore(curDate)))
                        .max(Comparator.comparing(EmployeeShift::getEffectiveFrom))
                        .map(a -> shiftMap.get(a.getShiftId()))
                        .orElse(defaultShift);

                int cSharpDow = curDate.getDayOfWeek().getValue() % 7; // Sunday=0 .. Saturday=6
                List<Integer> weeklyOff = shift == null ? List.of(5, 6) : shift.getWeeklyOffDays();
                AttendanceDayType dayType = holidays.contains(curDate) ? AttendanceDayType.Holiday
                        : (weeklyOff.contains(cSharpDow) ? AttendanceDayType.Weekend : AttendanceDayType.Workday);
                boolean off = dayType != AttendanceDayType.Workday;

                LeaveRequest leave = leavesByEmp.getOrDefault(e.getId(), List.of()).stream()
                        .filter(l -> !l.getStartDate().isAfter(curDate) && !l.getEndDate().isBefore(curDate))
                        .filter(l -> {
                            LeaveType t = ltMap.get(l.getLeaveTypeId());
                            return !off || (t != null && t.isCountsCalendarDays());
                        })
                        .findFirst().orElse(null);

                if (curDate.isAfter(today) && leave == null) {
                    if (row != null) daysRepo.delete(row);
                    continue;
                }
                if (row == null) {
                    row = new AttendanceDay();
                    row.setEmployeeId(e.getId());
                    row.setWorkDate(curDate);
                }

                Instant schedStart = null, schedEnd = null, winA, winB;
                Instant dayStart = HrRules.atRiyadh(curDate, LocalTime.MIN);
                if (shift == null) {
                    winA = dayStart;
                    winB = HrRules.atRiyadh(curDate.plusDays(1), LocalTime.MIN);
                } else {
                    boolean crosses = !shift.getEndTime().isAfter(shift.getStartTime());
                    schedStart = HrRules.atRiyadh(curDate, shift.getStartTime());
                    schedEnd = HrRules.atRiyadh(crosses ? curDate.plusDays(1) : curDate, shift.getEndTime());
                    winA = schedStart.minus(6, ChronoUnit.HOURS);
                    winB = schedEnd.plus(6, ChronoUnit.HOURS);
                    if (!crosses) {
                        Instant dayEnd = HrRules.atRiyadh(curDate.plusDays(1), LocalTime.MIN);
                        if (winA.isBefore(dayStart)) winA = dayStart;
                        if (winB.isAfter(dayEnd)) winB = dayEnd;
                    }
                }

                final Instant fWinA = winA, fWinB = winB;
                List<AttendancePunch> dayPunches = punchesByEmp.getOrDefault(e.getId(), List.of()).stream()
                        .filter(p -> !p.getPunchAt().isBefore(fWinA) && p.getPunchAt().isBefore(fWinB))
                        .toList();
                Instant first = dayPunches.isEmpty() ? null : dayPunches.get(0).getPunchAt();
                Instant last = dayPunches.size() > 1
                        && dayPunches.get(dayPunches.size() - 1).getPunchAt().isAfter(first)
                        ? dayPunches.get(dayPunches.size() - 1).getPunchAt() : null;
                int worked = (first == null || last == null) ? 0
                        : (int) Duration.between(first, last).toMinutes();
                if (shift != null && worked > shift.getBreakMinutes()) worked -= shift.getBreakMinutes();

                int late = 0, early = 0, ot = 0;
                AttendanceStatus status;
                if (leave != null) status = AttendanceStatus.Leave;
                else if (dayPunches.isEmpty()) status = off ? AttendanceStatus.Off : AttendanceStatus.Absent;
                else if (last == null) status = AttendanceStatus.Incomplete;
                else status = AttendanceStatus.Present;

                if (status == AttendanceStatus.Present) {
                    if (off) ot = worked;
                    else if (shift != null) {
                        int g = shift.getGraceMinutes();
                        int lMin = (int) Duration.between(schedStart, first).toMinutes();
                        if (lMin > g) late = lMin;
                        int eaMin = (int) Duration.between(last, schedEnd).toMinutes();
                        if (eaMin > g) early = eaMin;
                        int oMin = (int) Duration.between(schedEnd, last).toMinutes();
                        if (oMin > g) ot = oMin;
                    }
                }

                boolean keepDecision = ot > 0 && row.getOvertimeMinutes() == ot
                        && (row.getOvertimeApproval() == OvertimeApproval.Approved
                        || row.getOvertimeApproval() == OvertimeApproval.Rejected);
                row.setShiftId(shift == null ? null : shift.getId());
                row.setDayType(dayType);
                row.setStatus(status);
                row.setFirstIn(first);
                row.setLastOut(last);
                row.setWorkedMinutes(worked);
                row.setLateMinutes(late);
                row.setEarlyOutMinutes(early);
                row.setOvertimeMinutes(ot);
                row.setShiftDifferentialMinutes(status == AttendanceStatus.Present && shift != null
                        && shift.getDifferentialPercent().compareTo(BigDecimal.ZERO) > 0 ? worked : 0);
                row.setLeaveRequestId(leave == null ? null : leave.getId());
                if (!keepDecision) {
                    row.setOvertimeApproval(ot > 0 ? OvertimeApproval.Pending : OvertimeApproval.None);
                    row.setApprovedOvertimeMinutes(0);
                }
                daysRepo.save(row);
                processed++;
            }
        }
        return new ProcessResult(processed, locked);
    }

    @Transactional
    public AttendanceDay decideOvertime(long dayId, boolean approve, Integer minutes) {
        AttendanceDay d = daysRepo.findById(dayId).orElseThrow(() -> new DomainException("Attendance day not found."));
        Employee e = scope.employee(d.getEmployeeId());
        Employee me = scope.meOrNull();
        if (!(me != null && Objects.equals(e.getSupervisorId(), me.getId())) && !scope.can(HrPerm.TIME, e)) {
            throw new ForbiddenException();
        }
        if (d.getPayrollRunId() != null) throw new DomainException("This day is locked by a payroll run.");
        if (d.getOvertimeMinutes() <= 0) throw new DomainException("This day has no overtime.");
        if (approve) {
            int m = minutes != null ? minutes : d.getOvertimeMinutes();
            if (m < 1 || m > d.getOvertimeMinutes()) {
                throw new DomainException("Approved minutes must be between 1 and " + d.getOvertimeMinutes() + ".");
            }
            d.setOvertimeApproval(OvertimeApproval.Approved);
            d.setApprovedOvertimeMinutes(m);
        } else {
            d.setOvertimeApproval(OvertimeApproval.Rejected);
            d.setApprovedOvertimeMinutes(0);
        }
        return daysRepo.save(d);
    }
}
