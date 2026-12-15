package com.erp.api.modules.hr;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.files.AttachmentRepository;
import com.erp.api.modules.workflow.*;
import com.erp.api.shared.DomainException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class HrTimeLeaveService {
    public record LeaveRequestInput(long leaveTypeId, LocalDate startDate, LocalDate endDate,
                                    String reason, Long attachmentId, boolean payInAdvance) {}

    private final LeaveTypeRepository typesRepo;
    private final LeaveRequestRepository requestsRepo;
    private final LeaveEntryRepository entriesRepo;
    private final EmployeeRepository employeesRepo;
    private final EmployeeShiftRepository empShiftsRepo;
    private final ShiftRepository shiftsRepo;
    private final PublicHolidayRepository holidaysRepo;
    private final AttachmentRepository attachmentsRepo;
    private final WorkflowInstanceRepository wfInstances;
    private final WorkflowStepRepository wfSteps;
    private final WorkflowService wf;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final HrTimeProcessor processor;

    public HrTimeLeaveService(
            LeaveTypeRepository typesRepo,
            LeaveRequestRepository requestsRepo,
            LeaveEntryRepository entriesRepo,
            EmployeeRepository employeesRepo,
            EmployeeShiftRepository empShiftsRepo,
            ShiftRepository shiftsRepo,
            PublicHolidayRepository holidaysRepo,
            AttachmentRepository attachmentsRepo,
            WorkflowInstanceRepository wfInstances,
            WorkflowStepRepository wfSteps,
            WorkflowService wf,
            NumberingService numbering,
            DocumentSequenceRepository seqs,
            HrTimeProcessor processor
    ) {
        this.typesRepo = typesRepo;
        this.requestsRepo = requestsRepo;
        this.entriesRepo = entriesRepo;
        this.employeesRepo = employeesRepo;
        this.empShiftsRepo = empShiftsRepo;
        this.shiftsRepo = shiftsRepo;
        this.holidaysRepo = holidaysRepo;
        this.attachmentsRepo = attachmentsRepo;
        this.wfInstances = wfInstances;
        this.wfSteps = wfSteps;
        this.wf = wf;
        this.numbering = numbering;
        this.seqs = seqs;
        this.processor = processor;
    }

    public BigDecimal balance(long employeeId, long leaveTypeId, LocalDate asOf) {
        return entriesRepo.findByEmployeeIdAndLeaveTypeId(employeeId, leaveTypeId).stream()
                .filter(e -> asOf == null || !e.getDate().isAfter(asOf))
                .map(LeaveEntry::getDays)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal countDays(Employee e, LeaveType t, LocalDate from, LocalDate to) {
        if (to.isBefore(from)) throw new DomainException("The end date is before the start date.");
        int total = (int) ChronoUnit.DAYS.between(from, to) + 1;
        if (t.isCountsCalendarDays()) return BigDecimal.valueOf(total);

        List<Integer> off = empShiftsRepo.findByEmployeeId(e.getId()).stream()
                .filter(a -> !a.getEffectiveFrom().isAfter(from)
                        && (a.getEffectiveTo() == null || !a.getEffectiveTo().isBefore(from)))
                .max(Comparator.comparing(EmployeeShift::getEffectiveFrom))
                .flatMap(a -> shiftsRepo.findById(a.getShiftId()))
                .or(() -> shiftsRepo.findFirstByIsActiveTrueOrderByIdAsc())
                .map(Shift::getWeeklyOffDays)
                .orElse(List.of(5, 6));

        Set<LocalDate> holidays = new HashSet<>();
        holidaysRepo.findByDateBetweenOrderByDateAsc(from, to).forEach(h -> holidays.add(h.getDate()));

        int days = 0;
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            int dow = d.getDayOfWeek().getValue() % 7;
            if (!off.contains(dow) && !holidays.contains(d)) days++;
        }
        return BigDecimal.valueOf(days);
    }

    private String nextNumber(Long ouId, LocalDate date) {
        if (seqs.findByDocumentType(HrRules.LEAVE_DOC).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(HrRules.LEAVE_DOC);
            seq.setPrefix("LV");
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(HrRules.LEAVE_DOC, ouId, date);
    }

    @Transactional
    public LeaveRequest request(Employee e, LeaveRequestInput i) {
        LeaveType t = typesRepo.findById(i.leaveTypeId())
                .orElseThrow(() -> new DomainException("Leave type not found."));
        if (!t.isActive()) throw new DomainException("This leave type is not active.");
        if (!e.isActive() || e.getStatus() == EmployeeStatus.Terminated) {
            throw new DomainException("This employee is not active.");
        }
        BigDecimal days = countDays(e, t, i.startDate(), i.endDate());
        if (days.compareTo(BigDecimal.ZERO) <= 0) {
            throw new DomainException("The selected period contains no leave days (weekends and holidays are not counted).");
        }
        boolean overlaps = requestsRepo.findByEmployeeIdOrderByIdDesc(e.getId()).stream()
                .anyMatch(r -> (r.getStatus() == LeaveRequestStatus.Submitted || r.getStatus() == LeaveRequestStatus.Approved)
                        && !r.getStartDate().isAfter(i.endDate()) && !r.getEndDate().isBefore(i.startDate()));
        if (overlaps) throw new DomainException("The period overlaps another pending or approved leave request.");

        if (t.isRequiresAttachment() && i.attachmentId() == null) {
            throw new DomainException(t.getName() + " requires a supporting attachment.");
        }
        if (i.attachmentId() != null && attachmentsRepo.findByIdAndIsDeletedFalse(i.attachmentId()).isEmpty()) {
            throw new DomainException("Attachment not found.");
        }
        if (!t.isAllowNegative() && t.getPayPercent().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal bal = balance(e.getId(), t.getId(), null);
            BigDecimal pending = requestsRepo.findByEmployeeIdOrderByIdDesc(e.getId()).stream()
                    .filter(r -> r.getLeaveTypeId() == t.getId() && r.getStatus() == LeaveRequestStatus.Submitted)
                    .map(LeaveRequest::getDays)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal avail = bal.subtract(pending);
            if (avail.compareTo(days) < 0) {
                throw new DomainException(String.format(Locale.ROOT,
                        "Insufficient %s balance: %.2f days available, %.2f requested.", t.getName(), avail, days));
            }
        }

        LeaveRequest r = new LeaveRequest();
        r.setNumber(nextNumber(e.getOperatingUnitId(), i.startDate()));
        r.setEmployeeId(e.getId());
        r.setLeaveTypeId(t.getId());
        r.setStartDate(i.startDate());
        r.setEndDate(i.endDate());
        r.setDays(days);
        r.setReason(i.reason() == null || i.reason().isBlank() ? null : i.reason().trim());
        r.setStatus(LeaveRequestStatus.Submitted);
        r.setPayInAdvance(i.payInAdvance());
        r.setAttachmentId(i.attachmentId());
        r = requestsRepo.saveAndFlush(r);

        WorkflowInstance inst = wf.submit("LEAVE", r.getId(), days, e.getOperatingUnitId(), false, null);
        r.setWorkflowInstanceId(inst.getId());
        return requestsRepo.save(r);
    }

    @Transactional
    public LeaveRequest cancel(LeaveRequest r) {
        if (r.getStatus() != LeaveRequestStatus.Submitted
                && r.getStatus() != LeaveRequestStatus.Approved
                && r.getStatus() != LeaveRequestStatus.Draft) {
            throw new DomainException("A " + r.getStatus() + " request cannot be cancelled.");
        }
        if (!r.getStartDate().isAfter(HrRules.todayRiyadh())) {
            throw new DomainException("Leave that has already started cannot be cancelled.");
        }
        if (r.getWorkflowInstanceId() != null) {
            WorkflowInstance inst = wfInstances.findById(r.getWorkflowInstanceId()).orElse(null);
            if (inst != null && inst.getStatus() == InstanceStatus.Pending) {
                inst.setStatus(InstanceStatus.Cancelled);
                wfInstances.save(inst);
                for (WorkflowStep s : wfSteps.findByInstanceIdOrderBySeqAsc(inst.getId())) {
                    if (s.getStatus() == StepStatus.Pending) {
                        s.setStatus(StepStatus.Skipped);
                        wfSteps.save(s);
                    }
                }
            }
        }
        boolean wasApproved = r.getStatus() == LeaveRequestStatus.Approved;
        r.setStatus(LeaveRequestStatus.Cancelled);
        requestsRepo.save(r);
        entriesRepo.deleteAll(entriesRepo.findByLeaveRequestIdAndKind(r.getId(), LeaveEntryKind.Taken));
        if (wasApproved) processor.process(List.of(r.getEmployeeId()), r.getStartDate(), r.getEndDate());
        return r;
    }

    @Transactional
    public int runAccrual(LocalDate fromMonth, LocalDate toMonth) {
        List<LeaveType> types = typesRepo.findByIsActiveTrueOrderByNameAsc().stream()
                .filter(t -> t.getAccrual() == LeaveAccrual.Monthly && t.getDaysPerYear().compareTo(BigDecimal.ZERO) > 0)
                .toList();
        List<Employee> emps = employeesRepo.findByIsActiveTrueOrderByEmployeeNumberAsc().stream()
                .filter(e -> e.getHireDate() != null)
                .toList();
        LocalDate last = HrRules.monthEnd(toMonth.getYear(), toMonth.getMonthValue());

        record AccKey(long empId, long typeId, LocalDate dt) {}
        Set<AccKey> have = new HashSet<>();
        for (LeaveEntry x : entriesRepo.findByKindAndDateBetween(LeaveEntryKind.Accrual, fromMonth, last)) {
            have.add(new AccKey(x.getEmployeeId(), x.getLeaveTypeId(), x.getDate()));
        }

        int n = 0;
        for (LocalDate m = LocalDate.of(fromMonth.getYear(), fromMonth.getMonthValue(), 1);
             !m.isAfter(toMonth); m = m.plusMonths(1)) {
            LocalDate end = HrRules.monthEnd(m.getYear(), m.getMonthValue());
            for (Employee e : emps) {
                if (e.getHireDate().isAfter(end) || (e.getTerminationDate() != null && e.getTerminationDate().isBefore(m))) {
                    continue;
                }
                for (LeaveType t : types) {
                    if (!have.add(new AccKey(e.getId(), t.getId(), end))) continue;
                    boolean senior = t.getSeniorDaysPerYear().compareTo(BigDecimal.ZERO) > 0
                            && HrRules.serviceYears(e.getHireDate(), end).compareTo(BigDecimal.valueOf(t.getSeniorAfterYears())) >= 0;
                    BigDecimal yearly = senior ? t.getSeniorDaysPerYear() : t.getDaysPerYear();
                    LeaveEntry entry = new LeaveEntry();
                    entry.setEmployeeId(e.getId());
                    entry.setLeaveTypeId(t.getId());
                    entry.setDate(end);
                    entry.setKind(LeaveEntryKind.Accrual);
                    entry.setDays(yearly.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP));
                    entry.setReference(String.format(Locale.ROOT, "%04d-%02d", m.getYear(), m.getMonthValue()));
                    entriesRepo.save(entry);
                    n++;
                }
            }
        }
        return n;
    }

    @Transactional
    public int yearEnd(int year) {
        LocalDate end = LocalDate.of(year, 12, 31);
        String ref = "YE" + year;
        int n = 0;
        for (LeaveType t : typesRepo.findByIsActiveTrueOrderByNameAsc()) {
            if (t.getMaxCarryForward().compareTo(BigDecimal.ZERO) <= 0) continue;
            Map<Long, BigDecimal> balByEmp = new HashMap<>();
            for (LeaveEntry x : entriesRepo.findByLeaveTypeIdAndDateLessThanEqual(t.getId(), end)) {
                balByEmp.merge(x.getEmployeeId(), x.getDays(), BigDecimal::add);
            }
            Set<Long> done = new HashSet<>();
            entriesRepo.findByLeaveTypeIdAndKindAndReference(t.getId(), LeaveEntryKind.Expiry, ref)
                    .forEach(x -> done.add(x.getEmployeeId()));
            for (Map.Entry<Long, BigDecimal> b : balByEmp.entrySet()) {
                BigDecimal excess = b.getValue().subtract(t.getMaxCarryForward());
                if (excess.compareTo(BigDecimal.ZERO) <= 0 || done.contains(b.getKey())) continue;
                LeaveEntry entry = new LeaveEntry();
                entry.setEmployeeId(b.getKey());
                entry.setLeaveTypeId(t.getId());
                entry.setDate(end);
                entry.setKind(LeaveEntryKind.Expiry);
                entry.setDays(excess.negate());
                entry.setReference(ref);
                entriesRepo.save(entry);
                n++;
            }
        }
        return n;
    }
}
