package com.erp.api.modules.hr;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.org.LegalEntity;
import com.erp.api.modules.org.LegalEntityRepository;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.workflow.*;
import com.erp.api.shared.DomainException;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class SettlementService {
    public record SettlementInput(long employeeId, String notes) {}
    public record SettlementEdit(BigDecimal otherEarnings, BigDecimal deductions, String notes) {}
    public record SettlementPayInput(LocalDate paidOn) {}
    public record SettlementRow(long id, String number, long employeeId, String employeeNumber,
                                String employeeName, LocalDate terminationDate, TerminationReason reason,
                                BigDecimal eosbAmount, BigDecimal netAmount, SettlementStatus status) {}
    public record SettlementLoan(long id, String number, BigDecimal amount, BigDecimal outstanding, LoanStatus status) {}
    public record SettlementDetail(FinalSettlement settlement, String employeeNumber, String employeeName,
                                   LocalDate hireDate, BigDecimal dailyWage, BigDecimal accruedProvision,
                                   boolean awaitingApproval, List<SettlementLoan> loans, List<EosbService.EosbWageLine> components) {}
    public record SettlementEligible(long employeeId, String employeeNumber, String employeeName,
                                     LocalDate terminationDate, TerminationReason reason) {}
    public record PdfFile(byte[] bytes, String fileName) {}

    private final FinalSettlementRepository settlementsRepo;
    private final EmployeeRepository employeesRepo;
    private final DepartmentRepository departmentsRepo;
    private final LeaveTypeRepository leaveTypesRepo;
    private final LeaveEntryRepository leaveEntriesRepo;
    private final PayrollResultRepository resultsRepo;
    private final PayrollRunRepository runsRepo;
    private final PayrollPeriodRepository periodsRepo;
    private final EmployeeSalaryRepository salariesRepo;
    private final SalaryComponentRepository compsRepo;
    private final EmployeeLoanRepository loansRepo;
    private final OperatingUnitRepository ousRepo;
    private final LegalEntityRepository lesRepo;
    private final DocumentSequenceRepository seqs;
    private final NumberingService numbering;
    private final WorkflowInstanceRepository wfRepo;
    private final WorkflowService wf;
    private final EosbService eosb;
    private final SettlementPosting posting;
    private final AccessService access;

    public SettlementService(
            FinalSettlementRepository settlementsRepo,
            EmployeeRepository employeesRepo,
            DepartmentRepository departmentsRepo,
            LeaveTypeRepository leaveTypesRepo,
            LeaveEntryRepository leaveEntriesRepo,
            PayrollResultRepository resultsRepo,
            PayrollRunRepository runsRepo,
            PayrollPeriodRepository periodsRepo,
            EmployeeSalaryRepository salariesRepo,
            SalaryComponentRepository compsRepo,
            EmployeeLoanRepository loansRepo,
            OperatingUnitRepository ousRepo,
            LegalEntityRepository lesRepo,
            DocumentSequenceRepository seqs,
            NumberingService numbering,
            WorkflowInstanceRepository wfRepo,
            WorkflowService wf,
            EosbService eosb,
            SettlementPosting posting,
            AccessService access
    ) {
        this.settlementsRepo = settlementsRepo;
        this.employeesRepo = employeesRepo;
        this.departmentsRepo = departmentsRepo;
        this.leaveTypesRepo = leaveTypesRepo;
        this.leaveEntriesRepo = leaveEntriesRepo;
        this.resultsRepo = resultsRepo;
        this.runsRepo = runsRepo;
        this.periodsRepo = periodsRepo;
        this.salariesRepo = salariesRepo;
        this.compsRepo = compsRepo;
        this.loansRepo = loansRepo;
        this.ousRepo = ousRepo;
        this.lesRepo = lesRepo;
        this.seqs = seqs;
        this.numbering = numbering;
        this.wfRepo = wfRepo;
        this.wf = wf;
        this.eosb = eosb;
        this.posting = posting;
        this.access = access;
    }

    private FinalSettlement find(long id) {
        return settlementsRepo.findById(id).orElseThrow(() -> new DomainException("Settlement not found."));
    }

    private Employee emp(long id) {
        return employeesRepo.findById(id).orElseThrow(() -> new DomainException("Employee not found."));
    }

    private boolean pending(long id) {
        return wfRepo.existsByDocumentTypeAndDocumentIdAndStatus(HrRules.SETTLEMENT_DOC, id, InstanceStatus.Pending);
    }

    private FinalSettlement editable(long id) {
        FinalSettlement s = find(id);
        Employee e = emp(s.getEmployeeId());
        HrRules.ensureEmployeePayroll(access, HrPerm.TERMINATE, e);
        if (s.getStatus() != SettlementStatus.Draft) throw new DomainException("Only a draft settlement can be changed.");
        if (pending(id)) throw new DomainException("The settlement is awaiting approval.");
        return s;
    }

    private static BigDecimal net(FinalSettlement s) {
        return HrRules.round2(s.getEosbAmount().add(s.getLeaveAmount()).add(s.getOtherEarnings()).subtract(s.getDeductions()));
    }

    private void calculate(Employee e, FinalSettlement s, boolean resetOther) {
        if (e.getHireDate() == null) throw new DomainException("The employee has no hire date.");
        LocalDate hire = e.getHireDate();
        SettlementPosting.Ctx cx = posting.context(e, true);
        LocalDate term = s.getTerminationDate();
        EosbService.WageResult wr = eosb.wage(e.getId(), term);
        HrRules.EosbCalcResult r = HrRules.calculateEosb(wr.wage(), hire, term, s.getReason());
        s.setServiceYears(r.serviceYears().setScale(4, RoundingMode.HALF_UP));
        s.setLastMonthlyWage(wr.wage());
        s.setEosbFullAmount(r.fullAmount());
        s.setEosbFactor(r.factor().setScale(6, RoundingMode.HALF_UP));
        s.setEosbAmount(r.amount());

        int basis = Math.max(cx.setup().getMonthDaysBasis(), 1);
        BigDecimal days = BigDecimal.ZERO;
        for (LeaveType lt : leaveTypesRepo.findByKind(LeaveKind.Annual)) {
            BigDecimal bal = leaveEntriesRepo.findByEmployeeIdAndLeaveTypeId(e.getId(), lt.getId()).stream()
                    .filter(x -> !x.getDate().isAfter(term))
                    .map(LeaveEntry::getDays).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (bal.compareTo(BigDecimal.ZERO) > 0) days = days.add(bal);
        }
        s.setLeaveDays(days);
        s.setLeaveAmount(HrRules.round2(days.multiply(wr.wage()).divide(BigDecimal.valueOf(basis), 6, RoundingMode.HALF_UP)));

        if (resetOther) {
            Map<Long, PayrollRun> runMap = new HashMap<>();
            runsRepo.findAll().forEach(rn -> runMap.put(rn.getId(), rn));
            Map<Long, PayrollPeriod> perMap = new HashMap<>();
            periodsRepo.findAll().forEach(p -> perMap.put(p.getId(), p));
            LocalDate lastEnd = resultsRepo.findByEmployeeId(e.getId()).stream()
                    .map(x -> runMap.get(x.getRunId()))
                    .filter(rn -> rn != null && rn.getKind() == PayrollRunKind.Regular
                            && (rn.getStatus() == PayrollRunStatus.Posted || rn.getStatus() == PayrollRunStatus.Paid))
                    .map(rn -> perMap.get(rn.getPeriodId()).getEndDate())
                    .max(LocalDate::compareTo).orElse(null);

            LocalDate start = lastEnd != null ? lastEnd : LocalDate.of(term.getYear(), term.getMonthValue(), 1).minusDays(1);
            if (hire.minusDays(1).isAfter(start)) start = hire.minusDays(1);
            long unpaid = Math.min(Math.max(ChronoUnit.DAYS.between(start, term), 0), basis);

            Map<Long, SalaryComponent> comps = new HashMap<>();
            compsRepo.findAll().forEach(c -> comps.put(c.getId(), c));
            BigDecimal gross = salariesRepo.findByEmployeeId(e.getId()).stream()
                    .filter(x -> !x.getEffectiveFrom().isAfter(term) && (x.getEffectiveTo() == null || !x.getEffectiveTo().isBefore(term)))
                    .filter(x -> comps.get(x.getComponentId()).getKind() == ComponentKind.Earning)
                    .map(EmployeeSalary::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

            s.setOtherEarnings(HrRules.round2(BigDecimal.valueOf(unpaid).multiply(gross)
                    .divide(BigDecimal.valueOf(basis), 6, RoundingMode.HALF_UP)));
            s.setDeductions(loansRepo.findByEmployeeIdAndStatus(e.getId(), LoanStatus.Active).stream()
                    .map(EmployeeLoan::getOutstanding).reduce(BigDecimal.ZERO, BigDecimal::add));
        }
        s.setNetAmount(net(s));
    }

    private String nextNumber(Long ouId, LocalDate date) {
        if (seqs.findByDocumentType(HrRules.SETTLEMENT_DOC).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(HrRules.SETTLEMENT_DOC);
            seq.setPrefix("FS");
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(HrRules.SETTLEMENT_DOC, ouId, date);
    }

    @Transactional
    public FinalSettlement create(SettlementInput i) {
        Employee e = emp(i.employeeId());
        HrRules.ensureEmployeePayroll(access, HrPerm.TERMINATE, e);
        if (e.getTerminationDate() == null || e.getTerminationReason() == null) {
            throw new DomainException("Terminate the employee first: a termination date and reason are required.");
        }
        if (settlementsRepo.existsByEmployeeIdAndStatusNot(e.getId(), SettlementStatus.Cancelled)) {
            throw new DomainException("This employee already has a final settlement.");
        }
        FinalSettlement s = new FinalSettlement();
        s.setEmployeeId(e.getId());
        s.setTerminationDate(e.getTerminationDate());
        s.setReason(e.getTerminationReason());
        s.setNotes(i.notes() == null || i.notes().isBlank() ? null : i.notes().trim());
        calculate(e, s, true);
        s.setNumber(nextNumber(e.getOperatingUnitId(), e.getTerminationDate()));
        return settlementsRepo.save(s);
    }

    @Transactional
    public FinalSettlement recalculate(long id) {
        FinalSettlement s = editable(id);
        calculate(emp(s.getEmployeeId()), s, true);
        return settlementsRepo.save(s);
    }

    @Transactional
    public FinalSettlement update(long id, SettlementEdit i) {
        FinalSettlement s = editable(id);
        s.setOtherEarnings(HrRules.round2(i.otherEarnings()));
        s.setDeductions(HrRules.round2(i.deductions()));
        s.setNotes(i.notes() == null || i.notes().isBlank() ? null : i.notes().trim());
        s.setNetAmount(net(s));
        return settlementsRepo.save(s);
    }

    @Transactional
    public FinalSettlement submit(long id) {
        FinalSettlement s = editable(id);
        Employee e = emp(s.getEmployeeId());
        posting.context(e, true);
        if (s.getNetAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new DomainException("The net amount is negative: reduce the deductions before submitting.");
        }
        BigDecimal loanSum = loansRepo.findByEmployeeIdAndStatus(e.getId(), LoanStatus.Active).stream()
                .map(EmployeeLoan::getOutstanding).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (s.getDeductions().compareTo(loanSum) < 0) {
            throw new DomainException("Deductions must cover the outstanding loans: recalculate the settlement.");
        }
        WorkflowInstance inst = wf.submit(HrRules.SETTLEMENT_DOC, s.getId(), s.getNetAmount(), e.getOperatingUnitId(), false, null);
        s.setWorkflowInstanceId(inst.getId());
        return settlementsRepo.save(s);
    }

    @Transactional
    public FinalSettlement post(long id) {
        FinalSettlement s = find(id);
        HrRules.ensureEmployeePayroll(access, HrPerm.TERMINATE, emp(s.getEmployeeId()));
        posting.post(s);
        return s;
    }

    @Transactional
    public FinalSettlement pay(long id, LocalDate paidOn) {
        FinalSettlement s = find(id);
        HrRules.ensureEmployeePayroll(access, HrPerm.TERMINATE, emp(s.getEmployeeId()));
        posting.pay(s, paidOn != null ? paidOn : HrRules.todayUtc());
        return s;
    }

    @Transactional
    public FinalSettlement cancel(long id) {
        FinalSettlement s = find(id);
        HrRules.ensureEmployeePayroll(access, HrPerm.TERMINATE, emp(s.getEmployeeId()));
        if (s.getStatus() != SettlementStatus.Draft && s.getStatus() != SettlementStatus.Approved) {
            throw new DomainException("Only a draft or approved (not yet posted) settlement can be cancelled.");
        }
        s.setStatus(SettlementStatus.Cancelled);
        return settlementsRepo.save(s);
    }

    public SettlementDetail detail(long id) {
        FinalSettlement s = find(id);
        Employee e = emp(s.getEmployeeId());
        HrRules.ensureEmployeePayroll(access, HrPerm.SALARY_VIEW, e);
        SettlementPosting.Ctx cx = posting.context(e, false);
        EosbService.WageResult wr = eosb.wage(e.getId(), s.getTerminationDate());
        List<SettlementLoan> loans = loansRepo.findByEmployeeIdOrderByIdAsc(e.getId()).stream()
                .filter(l -> l.getStatus() != LoanStatus.Cancelled)
                .map(l -> new SettlementLoan(l.getId(), l.getNumber(), l.getAmount(), l.getOutstanding(), l.getStatus()))
                .toList();
        int basis = Math.max(cx == null ? 30 : cx.setup().getMonthDaysBasis(), 1);
        BigDecimal daily = HrRules.round2(s.getLastMonthlyWage().divide(BigDecimal.valueOf(basis), 6, RoundingMode.HALF_UP));
        return new SettlementDetail(s, e.getEmployeeNumber(), e.getFullName(), e.getHireDate(), daily,
                posting.accruedProvision(e.getId()), pending(id), loans, wr.lines());
    }

    public Map<String, Object> list(String status, String q, int page, int pageSize) {
        HrRules.VisibleScope vis = HrRules.visiblePayroll(ousRepo, access, HrPerm.SALARY_VIEW);
        SettlementStatus stFilter = null;
        if (status != null && !status.isBlank()) try { stFilter = SettlementStatus.valueOf(status.trim()); } catch (IllegalArgumentException ignored) {}
        final SettlementStatus fs = stFilter;
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);

        Map<Long, Employee> empMap = new HashMap<>();
        employeesRepo.findAll().forEach(e -> { if (vis.canSee(e)) empMap.put(e.getId(), e); });

        List<SettlementRow> filtered = settlementsRepo.findAllByOrderByIdDesc().stream()
                .filter(s -> empMap.containsKey(s.getEmployeeId()))
                .filter(s -> fs == null || s.getStatus() == fs)
                .filter(s -> {
                    if (needle.isEmpty()) return true;
                    Employee e = empMap.get(s.getEmployeeId());
                    return e.getFullName().toLowerCase(Locale.ROOT).contains(needle)
                            || e.getEmployeeNumber().toLowerCase(Locale.ROOT).contains(needle)
                            || s.getNumber().toLowerCase(Locale.ROOT).contains(needle);
                })
                .map(s -> {
                    Employee e = empMap.get(s.getEmployeeId());
                    return new SettlementRow(s.getId(), s.getNumber(), e.getId(), e.getEmployeeNumber(),
                            e.getFullName(), s.getTerminationDate(), s.getReason(), s.getEosbAmount(),
                            s.getNetAmount(), s.getStatus());
                }).toList();

        int pg = Math.max(1, page);
        int ps = Math.max(1, Math.min(200, pageSize));
        int from = Math.min((pg - 1) * ps, filtered.size());
        int to = Math.min(from + ps, filtered.size());
        return Map.of("total", filtered.size(), "items", filtered.subList(from, to));
    }

    public List<SettlementEligible> eligible() {
        HrRules.VisibleScope vis = HrRules.visiblePayroll(ousRepo, access, HrPerm.TERMINATE);
        Set<Long> taken = new HashSet<>();
        settlementsRepo.findByStatusNot(SettlementStatus.Cancelled).forEach(s -> taken.add(s.getEmployeeId()));
        return employeesRepo.findAllByOrderByEmployeeNumberAsc().stream()
                .filter(e -> e.getTerminationDate() != null && vis.canSee(e) && !taken.contains(e.getId()))
                .map(e -> new SettlementEligible(e.getId(), e.getEmployeeNumber(), e.getFullName(),
                        e.getTerminationDate(), e.getTerminationReason()))
                .toList();
    }

    public PdfFile pdf(long id) {
        FinalSettlement s = find(id);
        Employee e = emp(s.getEmployeeId());
        HrRules.ensureEmployeePayroll(access, HrPerm.SALARY_VIEW, e);
        SettlementPosting.Ctx cx = posting.context(e, true);
        LegalEntity le = lesRepo.findById(cx.ou().getLegalEntityId()).orElseThrow();
        String dept = e.getDepartmentId() == null ? null
                : departmentsRepo.findById(e.getDepartmentId()).map(Department::getName).orElse(null);
        int basis = Math.max(cx.setup().getMonthDaysBasis(), 1);
        BigDecimal daily = HrRules.round2(s.getLastMonthlyWage().divide(BigDecimal.valueOf(basis), 6, RoundingMode.HALF_UP));

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 25, 25, 25, 25);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font hFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font bFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            Font tFont = FontFactory.getFont(FontFactory.HELVETICA, 9);

            PdfPTable hdr = new PdfPTable(new float[]{1f, 1f});
            hdr.setWidthPercentage(100);
            hdr.setSpacingAfter(8);
            PdfPCell c1 = new PdfPCell(new Phrase(le.getName(), hFont));
            c1.setBorder(PdfPCell.NO_BORDER);
            hdr.addCell(c1);
            PdfPCell c2 = new PdfPCell(new Phrase("FINAL SETTLEMENT", hFont));
            c2.setBorder(PdfPCell.NO_BORDER);
            c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
            hdr.addCell(c2);
            doc.add(hdr);

            PdfPTable meta = new PdfPTable(new float[]{1f, 1f});
            meta.setWidthPercentage(100);
            meta.setSpacingAfter(8);
            meta.addCell(cell("Employee: " + e.getFullName() + " (" + e.getEmployeeNumber() + ")"
                    + "\nJob: " + e.getJobTitle() + (dept == null ? "" : " - " + dept)
                    + "\nID: " + Objects.toString(e.getNationalId(), "-"), Element.ALIGN_LEFT, tFont));
            meta.addCell(cell("No.: " + s.getNumber()
                    + "\nHire date: " + Objects.toString(e.getHireDate(), "-")
                    + "\nTermination: " + s.getTerminationDate()
                    + "\nReason: " + s.getReason()
                    + "\nService years: " + String.format(Locale.ROOT, "%.2f", s.getServiceYears())
                    + "\nStatus: " + s.getStatus(), Element.ALIGN_LEFT, tFont));
            doc.add(meta);

            PdfPTable tbl = new PdfPTable(new float[]{4.5f, 1.3f});
            tbl.setWidthPercentage(100);
            tbl.setSpacingAfter(8);
            for (String h : List.of("Item", "SAR")) {
                PdfPCell c = new PdfPCell(new Phrase(h, bFont));
                c.setBackgroundColor(new Color(240, 240, 240));
                c.setHorizontalAlignment("SAR".equals(h) ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                c.setPadding(4);
                tbl.addCell(c);
            }
            addItemRow(tbl, String.format(Locale.ROOT, "End of service benefit (art. 84: %.2f x %s, wage %.2f)",
                    s.getEosbFullAmount(), s.getEosbFactor().stripTrailingZeros().toPlainString(), s.getLastMonthlyWage()), s.getEosbAmount(), tFont);
            addItemRow(tbl, String.format(Locale.ROOT, "Unused annual leave (%s days x %.2f)",
                    s.getLeaveDays().stripTrailingZeros().toPlainString(), daily), s.getLeaveAmount(), tFont);
            addItemRow(tbl, "Final month salary and other dues", s.getOtherEarnings(), tFont);
            addItemRow(tbl, "Deductions (loans and other)", s.getDeductions().negate(), tFont);
            addItemRow(tbl, "Net settlement", s.getNetAmount(), bFont);
            doc.add(tbl);

            if (s.getNotes() != null && !s.getNotes().isBlank()) {
                doc.add(new Paragraph("Notes: " + s.getNotes(), tFont));
            }
            doc.close();
            return new PdfFile(baos.toByteArray(), s.getNumber() + ".pdf");
        } catch (Exception ex) {
            throw new DomainException("Could not generate settlement PDF.");
        }
    }

    private static void addItemRow(PdfPTable tbl, String label, BigDecimal amt, Font f) {
        tbl.addCell(cell(label, Element.ALIGN_LEFT, f));
        tbl.addCell(cell(String.format(Locale.ROOT, "%.2f", amt), Element.ALIGN_RIGHT, f));
    }

    private static PdfPCell cell(String txt, int align, Font f) {
        PdfPCell c = new PdfPCell(new Phrase(txt, f));
        c.setHorizontalAlignment(align);
        c.setPadding(3);
        return c;
    }
}
