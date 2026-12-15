package com.erp.api.modules.hr;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@RestController
@RequestMapping("/api/hr")
public class HrTimeController {
    public record HrTimeShiftInput(
            String code, String name, LocalTime startTime, LocalTime endTime,
            int breakMinutes, int graceMinutes, List<Integer> weeklyOffDays,
            BigDecimal differentialPercent, @JsonProperty("isActive") Boolean isActive
    ) {}

    public record HrTimeAssignInput(long employeeId, long shiftId, LocalDate effectiveFrom, LocalDate effectiveTo) {}

    public record HrTimeHolidayInput(LocalDate date, String name, String nameAr) {}

    public record HrTimeManualPunchInput(long employeeId, LocalDateTime localTime, PunchDirection direction, String note) {}

    public record HrTimeProcessInput(LocalDate from, LocalDate to, Long employeeId) {}

    public record HrTimeApproveInput(Integer minutes) {}

    public record HrTimeClockInput(PunchDirection direction) {}

    public record HrTimeLeaveTypeInput(
            String code, String name, String nameAr, LeaveKind kind, BigDecimal payPercent,
            LeaveAccrual accrual, BigDecimal daysPerYear, BigDecimal seniorDaysPerYear, int seniorAfterYears,
            BigDecimal maxCarryForward, boolean countsCalendarDays, boolean requiresAttachment,
            boolean allowNegative, @JsonProperty("isActive") Boolean isActive
    ) {}

    public record HrTimeLeaveEntryInput(long employeeId, long leaveTypeId, LocalDate date, LeaveEntryKind kind, BigDecimal days, String reference) {}

    public record HrTimeAccrualInput(String fromMonth, String toMonth, Integer year) {}

    private final HrTimeScope scope;
    private final HrTimePunchService punchSvc;
    private final HrTimeProcessor processor;
    private final HrTimeLeaveService leaveSvc;
    private final ShiftRepository shiftsRepo;
    private final EmployeeShiftRepository empShiftsRepo;
    private final PublicHolidayRepository holidaysRepo;
    private final AttendancePunchRepository punchesRepo;
    private final AttendanceImportRepository importsRepo;
    private final AttendanceDayRepository attDaysRepo;
    private final LeaveTypeRepository leaveTypesRepo;
    private final LeaveEntryRepository leaveEntriesRepo;
    private final LeaveRequestRepository leaveRequestsRepo;
    private final EmployeeRepository employeesRepo;

    public HrTimeController(
            HrTimeScope scope,
            HrTimePunchService punchSvc,
            HrTimeProcessor processor,
            HrTimeLeaveService leaveSvc,
            ShiftRepository shiftsRepo,
            EmployeeShiftRepository empShiftsRepo,
            PublicHolidayRepository holidaysRepo,
            AttendancePunchRepository punchesRepo,
            AttendanceImportRepository importsRepo,
            AttendanceDayRepository attDaysRepo,
            LeaveTypeRepository leaveTypesRepo,
            LeaveEntryRepository leaveEntriesRepo,
            LeaveRequestRepository leaveRequestsRepo,
            EmployeeRepository employeesRepo
    ) {
        this.scope = scope;
        this.punchSvc = punchSvc;
        this.processor = processor;
        this.leaveSvc = leaveSvc;
        this.shiftsRepo = shiftsRepo;
        this.empShiftsRepo = empShiftsRepo;
        this.holidaysRepo = holidaysRepo;
        this.punchesRepo = punchesRepo;
        this.importsRepo = importsRepo;
        this.attDaysRepo = attDaysRepo;
        this.leaveTypesRepo = leaveTypesRepo;
        this.leaveEntriesRepo = leaveEntriesRepo;
        this.leaveRequestsRepo = leaveRequestsRepo;
        this.employeesRepo = employeesRepo;
    }

    private static LocalDate parseMonth(String s, LocalDate def) {
        if (s == null || s.isBlank()) return def;
        try {
            return LocalDate.parse(s.trim() + "-01");
        } catch (Exception ex) {
            throw new DomainException("Month must look like 2026-03.");
        }
    }

    // ---- shifts
    private static void validateShift(HrTimeShiftInput i) {
        if (i.code() == null || i.code().isBlank() || i.name() == null || i.name().isBlank()) {
            throw new DomainException("Shift code and name are required.");
        }
        if (Objects.equals(i.startTime(), i.endTime())) {
            throw new DomainException("Start and end time cannot be the same.");
        }
        if (i.weeklyOffDays() != null && i.weeklyOffDays().stream().anyMatch(d -> d == null || d < 0 || d > 6)) {
            throw new DomainException("Weekly off days are day numbers 0 (Sunday) to 6 (Saturday).");
        }
    }

    private static void applyShift(HrTimeShiftInput i, Shift s) {
        s.setCode(i.code().trim());
        s.setName(i.name().trim());
        s.setStartTime(i.startTime());
        s.setEndTime(i.endTime());
        s.setBreakMinutes(i.breakMinutes());
        s.setGraceMinutes(i.graceMinutes());
        s.setWeeklyOffDays(i.weeklyOffDays() == null || i.weeklyOffDays().isEmpty() ? List.of(5, 6) : i.weeklyOffDays());
        s.setDifferentialPercent(i.differentialPercent() == null ? BigDecimal.ZERO : i.differentialPercent());
        s.setActive(i.isActive() == null || i.isActive());
    }

    @GetMapping("/time/shifts")
    @RequirePermission(HrPerm.VIEW)
    public List<Shift> listShifts() {
        return shiftsRepo.findAllByOrderByCodeAsc();
    }

    @PostMapping("/time/shifts")
    @RequirePermission(HrPerm.TIME)
    public ResponseEntity<Shift> createShift(@RequestBody HrTimeShiftInput i) {
        validateShift(i);
        Shift s = new Shift();
        applyShift(i, s);
        shiftsRepo.save(s);
        return ResponseEntity.created(URI.create("/api/hr/time/shifts/" + s.getId())).body(s);
    }

    @PutMapping("/time/shifts/{id}")
    @RequirePermission(HrPerm.TIME)
    public ResponseEntity<Shift> updateShift(@PathVariable long id, @RequestBody HrTimeShiftInput i) {
        validateShift(i);
        Shift s = shiftsRepo.findById(id).orElse(null);
        if (s == null) return ResponseEntity.notFound().build();
        applyShift(i, s);
        shiftsRepo.save(s);
        return ResponseEntity.ok(s);
    }

    // ---- shift assignments
    @GetMapping("/time/assignments")
    @RequirePermission(HrPerm.VIEW)
    public List<Map<String, Object>> listAssignments(@RequestParam(required = false) Long employeeId) {
        List<Employee> emps = scope.scoped(HrPerm.VIEW).stream()
                .filter(e -> employeeId == null || e.getId() == employeeId)
                .toList();
        if (emps.isEmpty()) return List.of();
        Map<Long, Employee> empMap = new HashMap<>();
        for (Employee e : emps) empMap.put(e.getId(), e);
        Map<Long, Shift> shiftMap = new HashMap<>();
        for (Shift s : shiftsRepo.findAll()) shiftMap.put(s.getId(), s);

        return empShiftsRepo.findByEmployeeIdIn(empMap.keySet()).stream()
                .sorted(Comparator
                        .comparing((EmployeeShift a) -> empMap.get(a.getEmployeeId()).getEmployeeNumber(), Comparator.nullsLast(String::compareTo))
                        .thenComparing(EmployeeShift::getEffectiveFrom, Comparator.reverseOrder()))
                .limit(1000)
                .map(a -> {
                    Employee e = empMap.get(a.getEmployeeId());
                    Shift s = shiftMap.get(a.getShiftId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", a.getId());
                    m.put("employeeId", a.getEmployeeId());
                    m.put("employeeNumber", e.getEmployeeNumber());
                    m.put("employeeName", e.getFullName());
                    m.put("shiftId", a.getShiftId());
                    m.put("shiftCode", s == null ? "" : s.getCode());
                    m.put("shiftName", s == null ? "" : s.getName());
                    m.put("effectiveFrom", a.getEffectiveFrom());
                    m.put("effectiveTo", a.getEffectiveTo());
                    return m;
                }).toList();
    }

    @Transactional
    private EmployeeShift saveAssignment(HrTimeAssignInput i, EmployeeShift a) {
        Employee e = scope.employee(i.employeeId());
        scope.ensure(HrPerm.TIME, e);
        if (i.effectiveTo() != null && i.effectiveTo().isBefore(i.effectiveFrom())) {
            throw new DomainException("Effective-to is before effective-from.");
        }
        Shift s = shiftsRepo.findById(i.shiftId()).orElse(null);
        if (s == null || !s.isActive()) {
            throw new DomainException("Shift not found or inactive.");
        }
        LocalDate end = i.effectiveTo() == null ? LocalDate.of(9999, 12, 31) : i.effectiveTo();
        boolean overlap = empShiftsRepo.findByEmployeeId(e.getId()).stream()
                .anyMatch(x -> x.getId() != a.getId()
                        && !x.getEffectiveFrom().isAfter(end)
                        && (x.getEffectiveTo() == null || !x.getEffectiveTo().isBefore(i.effectiveFrom())));
        if (overlap) {
            throw new DomainException("The period overlaps another shift assignment for this employee.");
        }
        a.setEmployeeId(e.getId());
        a.setShiftId(i.shiftId());
        a.setEffectiveFrom(i.effectiveFrom());
        a.setEffectiveTo(i.effectiveTo());
        return empShiftsRepo.save(a);
    }

    @PostMapping("/time/assignments")
    @RequirePermission(HrPerm.TIME)
    public ResponseEntity<EmployeeShift> createAssignment(@RequestBody HrTimeAssignInput i) {
        EmployeeShift a = saveAssignment(i, new EmployeeShift());
        return ResponseEntity.created(URI.create("/api/hr/time/assignments/" + a.getId())).body(a);
    }

    @PutMapping("/time/assignments/{id}")
    @RequirePermission(HrPerm.TIME)
    public ResponseEntity<EmployeeShift> updateAssignment(@PathVariable long id, @RequestBody HrTimeAssignInput i) {
        EmployeeShift a = empShiftsRepo.findById(id).orElse(null);
        if (a == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(saveAssignment(i, a));
    }

    @DeleteMapping("/time/assignments/{id}")
    @RequirePermission(HrPerm.TIME)
    public ResponseEntity<Void> deleteAssignment(@PathVariable long id) {
        EmployeeShift a = empShiftsRepo.findById(id).orElse(null);
        if (a == null) return ResponseEntity.notFound().build();
        scope.ensure(HrPerm.TIME, scope.employee(a.getEmployeeId()));
        empShiftsRepo.delete(a);
        return ResponseEntity.noContent().build();
    }

    // ---- holidays
    @GetMapping("/time/holidays")
    @RequirePermission(HrPerm.VIEW)
    public List<PublicHoliday> listHolidays(@RequestParam(required = false) Integer year) {
        return holidaysRepo.findAllByOrderByDateAsc().stream()
                .filter(h -> year == null || h.getDate().getYear() == year)
                .toList();
    }

    @PostMapping("/time/holidays")
    @RequirePermission(HrPerm.TIME)
    public ResponseEntity<PublicHoliday> createHoliday(@RequestBody HrTimeHolidayInput i) {
        PublicHoliday h = new PublicHoliday();
        h.setDate(i.date());
        h.setName(i.name().trim());
        h.setNameAr(i.nameAr());
        holidaysRepo.save(h);
        return ResponseEntity.created(URI.create("/api/hr/time/holidays/" + h.getId())).body(h);
    }

    @PutMapping("/time/holidays/{id}")
    @RequirePermission(HrPerm.TIME)
    public ResponseEntity<PublicHoliday> updateHoliday(@PathVariable long id, @RequestBody HrTimeHolidayInput i) {
        PublicHoliday h = holidaysRepo.findById(id).orElse(null);
        if (h == null) return ResponseEntity.notFound().build();
        h.setDate(i.date());
        h.setName(i.name().trim());
        h.setNameAr(i.nameAr());
        holidaysRepo.save(h);
        return ResponseEntity.ok(h);
    }

    @DeleteMapping("/time/holidays/{id}")
    @RequirePermission(HrPerm.TIME)
    public ResponseEntity<Void> deleteHoliday(@PathVariable long id) {
        PublicHoliday h = holidaysRepo.findById(id).orElse(null);
        if (h == null) return ResponseEntity.notFound().build();
        holidaysRepo.delete(h);
        return ResponseEntity.noContent().build();
    }

    // ---- punches & attendance & overtime
    @GetMapping("/time/punches")
    @RequirePermission(HrPerm.TIME)
    public List<Map<String, Object>> listPunches(
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        Instant f = HrRules.atRiyadh(from == null ? HrRules.todayRiyadh().minusDays(7) : from, LocalTime.MIN);
        Instant t = HrRules.atRiyadh((to == null ? HrRules.todayRiyadh() : to).plusDays(1), LocalTime.MIN);
        List<Employee> emps = scope.scoped(HrPerm.TIME).stream()
                .filter(e -> employeeId == null || e.getId() == employeeId)
                .toList();
        if (emps.isEmpty()) return List.of();
        Map<Long, Employee> empMap = new HashMap<>();
        for (Employee e : emps) empMap.put(e.getId(), e);

        return punchesRepo.findByEmployeeIdInAndPunchAtBetweenOrderByPunchAtDesc(empMap.keySet(), f, t).stream()
                .filter(p -> p.getPunchAt().isBefore(t))
                .limit(1000)
                .map(p -> {
                    Employee e = empMap.get(p.getEmployeeId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", p.getId());
                    m.put("employeeId", p.getEmployeeId());
                    m.put("employeeNumber", e.getEmployeeNumber());
                    m.put("employeeName", e.getFullName());
                    m.put("punchAt", p.getPunchAt());
                    m.put("direction", p.getDirection().name());
                    m.put("source", p.getSource().name());
                    m.put("deviceId", p.getDeviceId());
                    m.put("note", p.getNote());
                    m.put("importId", p.getImportId());
                    return m;
                }).toList();
    }

    @PostMapping("/time/punches")
    @RequirePermission(HrPerm.TIME)
    public AttendancePunch manualPunch(@RequestBody HrTimeManualPunchInput i) {
        return punchSvc.manual(i.employeeId(), i.localTime(), i.direction(), i.note());
    }

    @PostMapping(value = "/time/punches/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequirePermission(HrPerm.TIME)
    public Map<String, Object> importPunches(@RequestParam("file") MultipartFile file) {
        try (InputStream is = file.getInputStream()) {
            return punchSvc.importCsv(file.getOriginalFilename(), is);
        } catch (IOException ex) {
            throw new DomainException("Unable to read uploaded file.");
        }
    }

    @GetMapping("/time/punches/imports")
    @RequirePermission(HrPerm.TIME)
    public List<AttendanceImport> punchImports() {
        return importsRepo.findTop50ByOrderByIdDesc();
    }

    @GetMapping("/time/attendance")
    @RequirePermission(HrPerm.TIME)
    public Map<String, Object> listAttendance(
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String q
    ) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 62) {
            throw new DomainException("Choose a period of at most 62 days.");
        }
        String ql = q == null ? null : q.toLowerCase(Locale.ROOT);
        List<Map<String, Object>> empList = scope.scoped(HrPerm.TIME).stream()
                .filter(e -> e.isActive()
                        && (employeeId == null || e.getId() == employeeId)
                        && (departmentId == null || Objects.equals(e.getDepartmentId(), departmentId))
                        && (ql == null || e.getFullName().toLowerCase(Locale.ROOT).contains(ql)
                            || e.getEmployeeNumber().toLowerCase(Locale.ROOT).contains(ql)))
                .sorted(Comparator.comparing(Employee::getEmployeeNumber))
                .limit(300)
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", e.getId());
                    m.put("employeeNumber", e.getEmployeeNumber());
                    m.put("fullName", e.getFullName());
                    m.put("departmentId", e.getDepartmentId());
                    return m;
                }).toList();
        List<Long> ids = empList.stream().map(m -> ((Number) m.get("id")).longValue()).toList();
        List<Map<String, Object>> days = ids.isEmpty() ? List.of()
                : attDaysRepo.findByEmployeeIdInAndWorkDateBetweenOrderByWorkDateAsc(ids, from, to).stream()
                        .map(d -> {
                            Map<String, Object> m = new LinkedHashMap<>();
                            m.put("id", d.getId());
                            m.put("employeeId", d.getEmployeeId());
                            m.put("workDate", d.getWorkDate());
                            m.put("dayType", d.getDayType().name());
                            m.put("status", d.getStatus().name());
                            m.put("firstIn", d.getFirstIn());
                            m.put("lastOut", d.getLastOut());
                            m.put("workedMinutes", d.getWorkedMinutes());
                            m.put("lateMinutes", d.getLateMinutes());
                            m.put("earlyOutMinutes", d.getEarlyOutMinutes());
                            m.put("overtimeMinutes", d.getOvertimeMinutes());
                            m.put("shiftDifferentialMinutes", d.getShiftDifferentialMinutes());
                            m.put("overtimeApproval", d.getOvertimeApproval().name());
                            m.put("approvedOvertimeMinutes", d.getApprovedOvertimeMinutes());
                            m.put("locked", d.getPayrollRunId() != null);
                            return m;
                        }).toList();
        return Map.of("employees", empList, "days", days);
    }

    @PostMapping("/time/attendance/process")
    @RequirePermission(HrPerm.TIME)
    public HrTimeProcessor.ProcessResult processAttendance(@RequestBody HrTimeProcessInput i) {
        List<Long> ids = scope.scoped(HrPerm.TIME).stream()
                .filter(e -> e.isActive() && (i.employeeId() == null || e.getId() == i.employeeId()))
                .map(Employee::getId)
                .toList();
        if (i.employeeId() != null && ids.isEmpty()) throw new ForbiddenException();
        return processor.process(ids, i.from(), i.to());
    }

    @GetMapping("/time/overtime")
    public List<Map<String, Object>> listOvertime(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        Employee me = scope.meOrNull();
        long meId = me == null ? -1L : me.getId();
        Set<Long> scoped = new HashSet<>();
        for (Employee e : scope.scoped(HrPerm.TIME)) scoped.add(e.getId());
        OvertimeApproval st = parseOvertimeApproval(status);
        Map<Long, Employee> empMap = new HashMap<>();
        for (Employee e : employeesRepo.findAll()) empMap.put(e.getId(), e);

        return attDaysRepo.findByOvertimeMinutesGreaterThan(0).stream()
                .filter(d -> {
                    Employee e = empMap.get(d.getEmployeeId());
                    if (e == null) return false;
                    boolean visible = scoped.contains(e.getId()) || Objects.equals(e.getSupervisorId(), meId);
                    boolean matchSt = st == null ? d.getOvertimeApproval() != OvertimeApproval.None : d.getOvertimeApproval() == st;
                    boolean afterFrom = from == null || !d.getWorkDate().isBefore(from);
                    boolean beforeTo = to == null || !d.getWorkDate().isAfter(to);
                    return visible && matchSt && afterFrom && beforeTo;
                })
                .sorted(Comparator
                        .comparing(AttendanceDay::getWorkDate, Comparator.reverseOrder())
                        .thenComparing(d -> empMap.get(d.getEmployeeId()).getEmployeeNumber()))
                .limit(500)
                .map(d -> {
                    Employee e = empMap.get(d.getEmployeeId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", d.getId());
                    m.put("employeeId", d.getEmployeeId());
                    m.put("employeeNumber", e.getEmployeeNumber());
                    m.put("employeeName", e.getFullName());
                    m.put("workDate", d.getWorkDate());
                    m.put("dayType", d.getDayType().name());
                    m.put("firstIn", d.getFirstIn());
                    m.put("lastOut", d.getLastOut());
                    m.put("workedMinutes", d.getWorkedMinutes());
                    m.put("overtimeMinutes", d.getOvertimeMinutes());
                    m.put("overtimeApproval", d.getOvertimeApproval().name());
                    m.put("approvedOvertimeMinutes", d.getApprovedOvertimeMinutes());
                    m.put("locked", d.getPayrollRunId() != null);
                    return m;
                }).toList();
    }

    @PostMapping("/time/overtime/{id}/approve")
    public AttendanceDay approveOvertime(
            @PathVariable long id,
            @RequestBody(required = false) HrTimeApproveInput i
    ) {
        return processor.decideOvertime(id, true, i == null ? null : i.minutes());
    }

    @PostMapping("/time/overtime/{id}/reject")
    public AttendanceDay rejectOvertime(@PathVariable long id) {
        return processor.decideOvertime(id, false, null);
    }

    private static OvertimeApproval parseOvertimeApproval(String s) {
        if (s == null || s.isBlank()) return null;
        for (OvertimeApproval v : OvertimeApproval.values()) {
            if (v.name().equalsIgnoreCase(s.trim())) return v;
        }
        return null;
    }

    // ---- leave
    private static void applyLeaveType(HrTimeLeaveTypeInput i, LeaveType t) {
        t.setCode(i.code().trim().toUpperCase(Locale.ROOT));
        t.setName(i.name().trim());
        t.setNameAr(i.nameAr());
        t.setKind(i.kind());
        t.setPayPercent(i.payPercent() == null ? BigDecimal.valueOf(100) : i.payPercent());
        t.setAccrual(i.accrual() == null ? LeaveAccrual.None : i.accrual());
        t.setDaysPerYear(i.daysPerYear() == null ? BigDecimal.ZERO : i.daysPerYear());
        t.setSeniorDaysPerYear(i.seniorDaysPerYear() == null ? BigDecimal.ZERO : i.seniorDaysPerYear());
        t.setSeniorAfterYears(i.seniorAfterYears());
        t.setMaxCarryForward(i.maxCarryForward() == null ? BigDecimal.ZERO : i.maxCarryForward());
        t.setCountsCalendarDays(i.countsCalendarDays());
        t.setRequiresAttachment(i.requiresAttachment());
        t.setAllowNegative(i.allowNegative());
        t.setActive(i.isActive() == null || i.isActive());
    }

    @GetMapping("/leave/types")
    @RequirePermission(HrPerm.VIEW)
    public List<LeaveType> listLeaveTypes() {
        return leaveTypesRepo.findAllByOrderByCodeAsc();
    }

    @PostMapping("/leave/types")
    @RequirePermission(HrPerm.LEAVE_ADMIN)
    public ResponseEntity<LeaveType> createLeaveType(@RequestBody HrTimeLeaveTypeInput i) {
        LeaveType t = new LeaveType();
        applyLeaveType(i, t);
        leaveTypesRepo.save(t);
        return ResponseEntity.created(URI.create("/api/hr/leave/types/" + t.getId())).body(t);
    }

    @PutMapping("/leave/types/{id}")
    @RequirePermission(HrPerm.LEAVE_ADMIN)
    public ResponseEntity<LeaveType> updateLeaveType(@PathVariable long id, @RequestBody HrTimeLeaveTypeInput i) {
        LeaveType t = leaveTypesRepo.findById(id).orElse(null);
        if (t == null) return ResponseEntity.notFound().build();
        applyLeaveType(i, t);
        leaveTypesRepo.save(t);
        return ResponseEntity.ok(t);
    }

    @GetMapping("/leave/entries")
    @RequirePermission(HrPerm.LEAVE_ADMIN)
    public List<Map<String, Object>> listLeaveEntries(
            @RequestParam long employeeId,
            @RequestParam(required = false) Long leaveTypeId
    ) {
        scope.ensure(HrPerm.LEAVE_ADMIN, scope.employee(employeeId));
        return leaveEntriesRepo.findByEmployeeIdOrderByDateDescIdDesc(employeeId).stream()
                .filter(x -> leaveTypeId == null || x.getLeaveTypeId() == leaveTypeId)
                .limit(500)
                .map(x -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", x.getId());
                    m.put("leaveTypeId", x.getLeaveTypeId());
                    m.put("date", x.getDate());
                    m.put("kind", x.getKind().name());
                    m.put("days", x.getDays());
                    m.put("leaveRequestId", x.getLeaveRequestId());
                    m.put("reference", x.getReference());
                    return m;
                }).toList();
    }

    @PostMapping("/leave/entries")
    @RequirePermission(HrPerm.LEAVE_ADMIN)
    public ResponseEntity<LeaveEntry> createLeaveEntry(@RequestBody HrTimeLeaveEntryInput i) {
        if (i.kind() != LeaveEntryKind.Opening && i.kind() != LeaveEntryKind.Adjustment) {
            throw new DomainException("Only Opening and Adjustment entries can be entered by hand.");
        }
        if (i.days() == null || i.days().compareTo(BigDecimal.ZERO) == 0) {
            throw new DomainException("Days cannot be zero.");
        }
        scope.ensure(HrPerm.LEAVE_ADMIN, scope.employee(i.employeeId()));
        if (!leaveTypesRepo.existsById(i.leaveTypeId())) {
            throw new DomainException("Leave type not found.");
        }
        LeaveEntry x = new LeaveEntry();
        x.setEmployeeId(i.employeeId());
        x.setLeaveTypeId(i.leaveTypeId());
        x.setDate(i.date());
        x.setKind(i.kind());
        x.setDays(i.days());
        x.setReference(i.reference());
        leaveEntriesRepo.save(x);
        return ResponseEntity.created(URI.create("/api/hr/leave/entries/" + x.getId())).body(x);
    }

    @GetMapping("/leave/balances")
    @RequirePermission(HrPerm.LEAVE_ADMIN)
    public List<Map<String, Object>> listLeaveBalances(
            @RequestParam(required = false) LocalDate asOf,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Long leaveTypeId
    ) {
        LocalDate date = asOf == null ? HrRules.todayRiyadh() : asOf;
        Map<Long, Employee> empMap = new HashMap<>();
        for (Employee e : scope.scoped(HrPerm.LEAVE_ADMIN)) {
            if (e.isActive()
                    && (employeeId == null || e.getId() == employeeId)
                    && (departmentId == null || Objects.equals(e.getDepartmentId(), departmentId))) {
                empMap.put(e.getId(), e);
            }
        }
        if (empMap.isEmpty()) return List.of();
        Map<Long, LeaveType> typeMap = new HashMap<>();
        for (LeaveType t : leaveTypesRepo.findAll()) typeMap.put(t.getId(), t);

        record BalKey(long empId, long typeId) {}
        record BalAcc(BigDecimal balance, BigDecimal taken) {}
        Map<BalKey, BalAcc> agg = new HashMap<>();
        for (LeaveEntry x : leaveEntriesRepo.findByDateLessThanEqual(date)) {
            if (!empMap.containsKey(x.getEmployeeId())) continue;
            if (leaveTypeId != null && x.getLeaveTypeId() != leaveTypeId) continue;
            BalKey k = new BalKey(x.getEmployeeId(), x.getLeaveTypeId());
            BalAcc prev = agg.getOrDefault(k, new BalAcc(BigDecimal.ZERO, BigDecimal.ZERO));
            BigDecimal addTaken = x.getKind() == LeaveEntryKind.Taken ? x.getDays().negate() : BigDecimal.ZERO;
            agg.put(k, new BalAcc(prev.balance().add(x.getDays()), prev.taken().add(addTaken)));
        }

        return agg.entrySet().stream()
                .sorted(Comparator
                        .comparing((Map.Entry<BalKey, BalAcc> en) -> empMap.get(en.getKey().empId()).getEmployeeNumber())
                        .thenComparing(en -> typeMap.get(en.getKey().typeId()).getCode()))
                .limit(2000)
                .map(en -> {
                    Employee e = empMap.get(en.getKey().empId());
                    LeaveType t = typeMap.get(en.getKey().typeId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("employeeId", e.getId());
                    m.put("employeeNumber", e.getEmployeeNumber());
                    m.put("employeeName", e.getFullName());
                    m.put("leaveTypeId", t.getId());
                    m.put("leaveTypeCode", t.getCode());
                    m.put("leaveTypeName", t.getName());
                    m.put("balance", en.getValue().balance());
                    m.put("taken", en.getValue().taken());
                    return m;
                }).toList();
    }

    @PostMapping("/leave/accrual/run")
    @RequirePermission(HrPerm.LEAVE_ADMIN)
    public Map<String, Integer> runAccrual(@RequestBody(required = false) HrTimeAccrualInput i) {
        LocalDate defTo = HrRules.todayRiyadh().withDayOfMonth(1).minusMonths(1);
        LocalDate to = parseMonth(i == null ? null : i.toMonth(), defTo);
        LocalDate from = parseMonth(i == null ? null : i.fromMonth(), to);
        int monthsDiff = (to.getYear() - from.getYear()) * 12 + to.getMonthValue() - from.getMonthValue();
        if (from.isAfter(to) || monthsDiff > 36) {
            throw new DomainException("Choose at most 36 months, oldest first.");
        }
        return Map.of("created", leaveSvc.runAccrual(from, to));
    }

    @PostMapping("/leave/accrual/year-end")
    @RequirePermission(HrPerm.LEAVE_ADMIN)
    public Map<String, Integer> runYearEnd(@RequestBody(required = false) HrTimeAccrualInput i) {
        int year = (i == null || i.year() == null) ? HrRules.todayRiyadh().getYear() - 1 : i.year();
        return Map.of("created", leaveSvc.yearEnd(year));
    }

    private List<Map<String, Object>> toRequestRows(List<LeaveRequest> list, Map<Long, Employee> empMap) {
        Map<Long, LeaveType> typeMap = new HashMap<>();
        for (LeaveType t : leaveTypesRepo.findAll()) typeMap.put(t.getId(), t);
        return list.stream().map(r -> {
            Employee e = empMap.get(r.getEmployeeId());
            LeaveType t = typeMap.get(r.getLeaveTypeId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("number", r.getNumber());
            m.put("employeeId", r.getEmployeeId());
            m.put("employeeNumber", e == null ? "" : e.getEmployeeNumber());
            m.put("employeeName", e == null ? "" : e.getFullName());
            m.put("leaveTypeId", r.getLeaveTypeId());
            m.put("leaveTypeCode", t == null ? "" : t.getCode());
            m.put("leaveTypeName", t == null ? "" : t.getName());
            m.put("startDate", r.getStartDate());
            m.put("endDate", r.getEndDate());
            m.put("days", r.getDays());
            m.put("reason", r.getReason());
            m.put("status", r.getStatus().name());
            m.put("payInAdvance", r.isPayInAdvance());
            m.put("workflowInstanceId", r.getWorkflowInstanceId());
            m.put("attachmentId", r.getAttachmentId());
            m.put("decidedAt", r.getDecidedAt());
            m.put("createdAt", r.getCreatedAt());
            return m;
        }).toList();
    }

    private static LeaveRequestStatus parseLeaveStatus(String s) {
        if (s == null || s.isBlank()) return null;
        for (LeaveRequestStatus v : LeaveRequestStatus.values()) {
            if (v.name().equalsIgnoreCase(s.trim())) return v;
        }
        return null;
    }

    @GetMapping("/leave/requests")
    @RequirePermission(HrPerm.LEAVE_ADMIN)
    public List<Map<String, Object>> listLeaveRequests(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long employeeId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        Map<Long, Employee> empMap = new HashMap<>();
        for (Employee e : scope.scoped(HrPerm.LEAVE_ADMIN)) {
            if (employeeId == null || e.getId() == employeeId) empMap.put(e.getId(), e);
        }
        if (empMap.isEmpty()) return List.of();
        LeaveRequestStatus st = parseLeaveStatus(status);
        List<LeaveRequest> filtered = leaveRequestsRepo.findByEmployeeIdIn(empMap.keySet()).stream()
                .filter(r -> (st == null || r.getStatus() == st)
                        && (from == null || !r.getEndDate().isBefore(from))
                        && (to == null || !r.getStartDate().isAfter(to)))
                .sorted(Comparator.comparingLong(LeaveRequest::getId).reversed())
                .limit(500)
                .toList();
        return toRequestRows(filtered, empMap);
    }

    @GetMapping("/leave/requests/{id}")
    @RequirePermission(HrPerm.LEAVE_ADMIN)
    public ResponseEntity<Map<String, Object>> getLeaveRequest(@PathVariable long id) {
        LeaveRequest r = leaveRequestsRepo.findById(id).orElse(null);
        if (r == null) return ResponseEntity.notFound().build();
        Map<Long, Employee> empMap = new HashMap<>();
        for (Employee e : scope.scoped(HrPerm.LEAVE_ADMIN)) empMap.put(e.getId(), e);
        if (!empMap.containsKey(r.getEmployeeId())) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(toRequestRows(List.of(r), empMap).get(0));
    }

    @PostMapping("/leave/requests/{id}/cancel")
    @RequirePermission(HrPerm.LEAVE_ADMIN)
    public ResponseEntity<LeaveRequest> cancelLeaveRequest(@PathVariable long id) {
        LeaveRequest r = leaveRequestsRepo.findById(id).orElse(null);
        if (r == null) return ResponseEntity.notFound().build();
        scope.ensure(HrPerm.LEAVE_ADMIN, scope.employee(r.getEmployeeId()));
        return ResponseEntity.ok(leaveSvc.cancel(r));
    }

    @GetMapping("/leave/calendar")
    @RequirePermission(HrPerm.VIEW)
    public Map<String, Object> leaveCalendar(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) Boolean team
    ) {
        LocalDate first = parseMonth(month, HrRules.todayRiyadh().withDayOfMonth(1));
        LocalDate last = HrRules.monthEnd(first.getYear(), first.getMonthValue());
        Employee me = scope.meOrNull();
        long meId = me == null ? -1L : me.getId();
        List<Map<String, Object>> empList = scope.scoped(HrPerm.VIEW).stream()
                .filter(e -> e.isActive()
                        && (departmentId == null || Objects.equals(e.getDepartmentId(), departmentId))
                        && (!Boolean.TRUE.equals(team) || Objects.equals(e.getSupervisorId(), meId)))
                .sorted(Comparator.comparing(Employee::getEmployeeNumber))
                .limit(300)
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", e.getId());
                    m.put("employeeNumber", e.getEmployeeNumber());
                    m.put("fullName", e.getFullName());
                    return m;
                }).toList();
        List<Long> ids = empList.stream().map(m -> ((Number) m.get("id")).longValue()).toList();
        Map<Long, LeaveType> typeMap = new HashMap<>();
        for (LeaveType t : leaveTypesRepo.findAll()) typeMap.put(t.getId(), t);
        List<Map<String, Object>> reqs = ids.isEmpty() ? List.of()
                : leaveRequestsRepo.findByEmployeeIdIn(ids).stream()
                        .filter(r -> (r.getStatus() == LeaveRequestStatus.Submitted || r.getStatus() == LeaveRequestStatus.Approved)
                                && !r.getStartDate().isAfter(last)
                                && !r.getEndDate().isBefore(first))
                        .map(r -> {
                            LeaveType t = typeMap.get(r.getLeaveTypeId());
                            Map<String, Object> m = new LinkedHashMap<>();
                            m.put("id", r.getId());
                            m.put("number", r.getNumber());
                            m.put("employeeId", r.getEmployeeId());
                            m.put("leaveTypeCode", t == null ? "" : t.getCode());
                            m.put("leaveTypeName", t == null ? "" : t.getName());
                            m.put("startDate", r.getStartDate());
                            m.put("endDate", r.getEndDate());
                            m.put("days", r.getDays());
                            m.put("status", r.getStatus().name());
                            return m;
                        }).toList();
        List<Map<String, Object>> holidays = holidaysRepo.findByDateBetweenOrderByDateAsc(first, last).stream()
                .map(h -> Map.<String, Object>of("date", h.getDate(), "name", h.getName()))
                .toList();
        return Map.of("from", first, "to", last, "employees", empList, "requests", reqs, "holidays", holidays);
    }

    // ---- self-service time & leave
    @PostMapping("/self/clock")
    @RequirePermission(HrPerm.SELF_SERVICE)
    public Map<String, Object> selfClock(@RequestBody HrTimeClockInput i) {
        AttendancePunch p = punchSvc.clock(scope.me(), i.direction());
        return Map.of("id", p.getId(), "punchAt", p.getPunchAt(), "direction", p.getDirection().name());
    }

    @GetMapping("/self/attendance")
    @RequirePermission(HrPerm.SELF_SERVICE)
    public List<Map<String, Object>> selfAttendance(@RequestParam LocalDate from, @RequestParam LocalDate to) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 92) {
            throw new DomainException("Choose a period of at most 92 days.");
        }
        Employee me = scope.me();
        return attDaysRepo.findByEmployeeIdAndWorkDateBetweenOrderByWorkDateAsc(me.getId(), from, to).stream()
                .map(d -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", d.getId());
                    m.put("workDate", d.getWorkDate());
                    m.put("dayType", d.getDayType().name());
                    m.put("status", d.getStatus().name());
                    m.put("firstIn", d.getFirstIn());
                    m.put("lastOut", d.getLastOut());
                    m.put("workedMinutes", d.getWorkedMinutes());
                    m.put("lateMinutes", d.getLateMinutes());
                    m.put("earlyOutMinutes", d.getEarlyOutMinutes());
                    m.put("overtimeMinutes", d.getOvertimeMinutes());
                    m.put("overtimeApproval", d.getOvertimeApproval().name());
                    m.put("approvedOvertimeMinutes", d.getApprovedOvertimeMinutes());
                    return m;
                }).toList();
    }

    @GetMapping("/self/leave/types")
    @RequirePermission(HrPerm.SELF_SERVICE)
    public List<Map<String, Object>> selfLeaveTypes() {
        return leaveTypesRepo.findByIsActiveTrueOrderByNameAsc().stream()
                .map(t -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", t.getId());
                    m.put("code", t.getCode());
                    m.put("name", t.getName());
                    m.put("nameAr", t.getNameAr());
                    m.put("kind", t.getKind().name());
                    m.put("payPercent", t.getPayPercent());
                    m.put("countsCalendarDays", t.isCountsCalendarDays());
                    m.put("requiresAttachment", t.isRequiresAttachment());
                    m.put("allowNegative", t.isAllowNegative());
                    return m;
                }).toList();
    }

    @GetMapping("/self/leave/balances")
    @RequirePermission(HrPerm.SELF_SERVICE)
    public List<Map<String, Object>> selfLeaveBalances() {
        Employee me = scope.me();
        List<LeaveType> types = leaveTypesRepo.findByIsActiveTrueOrderByNameAsc();
        Map<Long, BigDecimal> bal = new HashMap<>();
        Map<Long, BigDecimal> taken = new HashMap<>();
        for (LeaveEntry x : leaveEntriesRepo.findByEmployeeIdOrderByDateDescIdDesc(me.getId())) {
            bal.merge(x.getLeaveTypeId(), x.getDays(), BigDecimal::add);
            if (x.getKind() == LeaveEntryKind.Taken) {
                taken.merge(x.getLeaveTypeId(), x.getDays().negate(), BigDecimal::add);
            }
        }
        Map<Long, BigDecimal> pending = new HashMap<>();
        for (LeaveRequest r : leaveRequestsRepo.findByEmployeeIdOrderByIdDesc(me.getId())) {
            if (r.getStatus() == LeaveRequestStatus.Submitted) {
                pending.merge(r.getLeaveTypeId(), r.getDays(), BigDecimal::add);
            }
        }
        return types.stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("leaveTypeId", t.getId());
            m.put("code", t.getCode());
            m.put("name", t.getName());
            m.put("nameAr", t.getNameAr());
            m.put("balance", bal.getOrDefault(t.getId(), BigDecimal.ZERO));
            m.put("taken", taken.getOrDefault(t.getId(), BigDecimal.ZERO));
            m.put("pending", pending.getOrDefault(t.getId(), BigDecimal.ZERO));
            m.put("allowNegative", t.isAllowNegative());
            m.put("requiresAttachment", t.isRequiresAttachment());
            m.put("countsCalendarDays", t.isCountsCalendarDays());
            m.put("payPercent", t.getPayPercent());
            return m;
        }).toList();
    }

    @GetMapping("/self/leave/requests")
    @RequirePermission(HrPerm.SELF_SERVICE)
    public List<Map<String, Object>> selfLeaveRequests() {
        Employee me = scope.me();
        List<LeaveRequest> list = leaveRequestsRepo.findByEmployeeIdOrderByIdDesc(me.getId()).stream()
                .limit(200)
                .toList();
        return toRequestRows(list, Map.of(me.getId(), me));
    }

    @PostMapping("/self/leave/requests")
    @RequirePermission(HrPerm.SELF_SERVICE)
    public LeaveRequest submitSelfLeaveRequest(@RequestBody HrTimeLeaveService.LeaveRequestInput i) {
        return leaveSvc.request(scope.me(), i);
    }

    @PostMapping("/self/leave/requests/{id}/cancel")
    @RequirePermission(HrPerm.SELF_SERVICE)
    public ResponseEntity<LeaveRequest> cancelSelfLeaveRequest(@PathVariable long id) {
        Employee me = scope.me();
        LeaveRequest r = leaveRequestsRepo.findByIdAndEmployeeId(id, me.getId()).orElse(null);
        if (r == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(leaveSvc.cancel(r));
    }
}
