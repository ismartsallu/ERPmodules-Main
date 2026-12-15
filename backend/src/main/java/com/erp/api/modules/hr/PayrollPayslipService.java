package com.erp.api.modules.hr;

import com.erp.api.modules.org.LegalEntity;
import com.erp.api.modules.org.LegalEntityRepository;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import com.erp.api.shared.Notifier;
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
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.*;

@Service
public class PayrollPayslipService {
    public record PdfFile(byte[] bytes, String fileName) {}

    private record LinePair(PayrollResultLine l, SalaryComponent c) {}
    private record Slip(String company, PayrollRun run, PayrollPeriod period, Employee emp,
                        String department, PayrollResult result, List<LinePair> lines, String bank) {}

    private final PayrollResultRepository resultsRepo;
    private final PayrollResultLineRepository resultLinesRepo;
    private final PayrollRunRepository runsRepo;
    private final PayrollPeriodRepository periodsRepo;
    private final EmployeeRepository employeesRepo;
    private final DepartmentRepository departmentsRepo;
    private final SalaryComponentRepository compsRepo;
    private final EmployeeBankAccountRepository bankAcctsRepo;
    private final LegalEntityRepository lesRepo;
    private final AccessService access;
    private final CurrentUser currentUser;
    private final Notifier notifier;
    private final JavaMailSender mailSender;
    private final String smtpHost;
    private final String fromAddr;

    public PayrollPayslipService(
            PayrollResultRepository resultsRepo,
            PayrollResultLineRepository resultLinesRepo,
            PayrollRunRepository runsRepo,
            PayrollPeriodRepository periodsRepo,
            EmployeeRepository employeesRepo,
            DepartmentRepository departmentsRepo,
            SalaryComponentRepository compsRepo,
            EmployeeBankAccountRepository bankAcctsRepo,
            LegalEntityRepository lesRepo,
            AccessService access,
            CurrentUser currentUser,
            Notifier notifier,
            @Autowired(required = false) JavaMailSender mailSender,
            @Value("${spring.mail.host:}") String smtpHost,
            @Value("${erp.smtp.from:erp@localhost}") String fromAddr
    ) {
        this.resultsRepo = resultsRepo;
        this.resultLinesRepo = resultLinesRepo;
        this.runsRepo = runsRepo;
        this.periodsRepo = periodsRepo;
        this.employeesRepo = employeesRepo;
        this.departmentsRepo = departmentsRepo;
        this.compsRepo = compsRepo;
        this.bankAcctsRepo = bankAcctsRepo;
        this.lesRepo = lesRepo;
        this.access = access;
        this.currentUser = currentUser;
        this.notifier = notifier;
        this.mailSender = mailSender;
        this.smtpHost = smtpHost;
        this.fromAddr = fromAddr;
    }

    private Employee me() {
        Long uid = currentUser.getId();
        return uid == null ? null : employeesRepo.findByUserId(uid).orElse(null);
    }

    public List<Map<String, Object>> myPayslips() {
        if (!access.can(HrPerm.SELF_SERVICE)) throw new ForbiddenException();
        Employee m = me();
        if (m == null) return List.of();
        Map<Long, PayrollRun> runMap = new HashMap<>();
        runsRepo.findAll().forEach(r -> runMap.put(r.getId(), r));
        Map<Long, PayrollPeriod> perMap = new HashMap<>();
        periodsRepo.findAll().forEach(p -> perMap.put(p.getId(), p));

        return resultsRepo.findByEmployeeId(m.getId()).stream()
                .filter(r -> {
                    PayrollRun run = runMap.get(r.getRunId());
                    return run != null && (run.getStatus() == PayrollRunStatus.Posted || run.getStatus() == PayrollRunStatus.Paid);
                })
                .sorted(Comparator.comparingInt((PayrollResult r) -> perMap.get(runMap.get(r.getRunId()).getPeriodId()).getYear())
                        .thenComparingInt(r -> perMap.get(runMap.get(r.getRunId()).getPeriodId()).getMonth())
                        .reversed())
                .map(r -> {
                    PayrollRun run = runMap.get(r.getRunId());
                    PayrollPeriod p = perMap.get(run.getPeriodId());
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("resultId", r.getId());
                    row.put("runNumber", run.getNumber());
                    row.put("year", p.getYear());
                    row.put("month", p.getMonth());
                    row.put("earnings", r.getEarnings());
                    row.put("deductions", r.getDeductions());
                    row.put("net", r.getNet());
                    row.put("runStatus", run.getStatus().name());
                    row.put("paidOn", run.getPaidOn());
                    return row;
                }).toList();
    }

    private List<Slip> loadSlips(List<Long> resultIds) {
        if (resultIds.isEmpty()) return List.of();
        List<PayrollResult> results = resultsRepo.findAllById(resultIds);
        Map<Long, PayrollRun> runs = new HashMap<>();
        runsRepo.findAll().forEach(r -> runs.put(r.getId(), r));
        Map<Long, PayrollPeriod> periods = new HashMap<>();
        periodsRepo.findAll().forEach(p -> periods.put(p.getId(), p));
        Map<Long, Employee> emps = new HashMap<>();
        employeesRepo.findAll().forEach(e -> emps.put(e.getId(), e));
        Map<Long, String> depts = new HashMap<>();
        departmentsRepo.findAll().forEach(d -> depts.put(d.getId(), d.getName()));
        Map<Long, SalaryComponent> comps = new HashMap<>();
        compsRepo.findAll().forEach(c -> comps.put(c.getId(), c));

        Map<Long, List<PayrollResultLine>> lines = new HashMap<>();
        resultLinesRepo.findByResultIdInOrderBySeqAsc(resultIds)
                .forEach(l -> lines.computeIfAbsent(l.getResultId(), k -> new ArrayList<>()).add(l));

        Set<Long> empIds = new HashSet<>();
        results.forEach(r -> empIds.add(r.getEmployeeId()));
        Map<Long, String> banks = new HashMap<>();
        if (!empIds.isEmpty()) {
            for (EmployeeBankAccount b : bankAcctsRepo.findByEmployeeIdInAndIsActiveTrue(empIds)) {
                if (b.isPrimary()) banks.put(b.getEmployeeId(), b.getBankName() + " ****" + b.getIbanLast4());
            }
        }
        String company = lesRepo.findAll().stream()
                .min(Comparator.comparingLong(LegalEntity::getId))
                .map(LegalEntity::getName).orElse("");

        List<Slip> out = new ArrayList<>();
        for (PayrollResult r : results) {
            Employee e = emps.get(r.getEmployeeId());
            PayrollRun run = runs.get(r.getRunId());
            PayrollPeriod p = periods.get(run.getPeriodId());
            String dept = e.getDepartmentId() == null ? null : depts.get(e.getDepartmentId());
            List<LinePair> pairs = lines.getOrDefault(r.getId(), List.of()).stream()
                    .map(l -> new LinePair(l, comps.get(l.getComponentId()))).toList();
            out.add(new Slip(company, run, p, e, dept, r, pairs, banks.get(e.getId())));
        }
        return out;
    }

    public PdfFile pdf(long resultId) {
        PayrollResult r = resultsRepo.findById(resultId)
                .orElseThrow(() -> new DomainException("Payslip not found."));
        Employee emp = employeesRepo.findById(r.getEmployeeId()).orElseThrow();
        PayrollRun run = runsRepo.findById(r.getRunId()).orElseThrow();
        Employee m = me();
        boolean own = m != null && Objects.equals(m.getId(), emp.getId()) && access.can(HrPerm.SELF_SERVICE);
        if (own) {
            if (run.getStatus() != PayrollRunStatus.Posted && run.getStatus() != PayrollRunStatus.Paid) {
                throw new ForbiddenException();
            }
        } else {
            HrRules.ensureEmployeePayroll(access, PayrollPerm.PAYSLIP, emp);
        }
        Slip slip = loadSlips(List.of(resultId)).get(0);
        String fn = String.format(Locale.ROOT, "Payslip-%s-%04d-%02d.pdf",
                emp.getEmployeeNumber(), slip.period().getYear(), slip.period().getMonth());
        return new PdfFile(buildPdf(slip), fn);
    }

    private static byte[] buildPdf(Slip s) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 25, 25, 25, 25);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font hFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font bFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            Font tFont = FontFactory.getFont(FontFactory.HELVETICA, 9);
            Font small = FontFactory.getFont(FontFactory.HELVETICA, 8);

            PdfPTable hdr = new PdfPTable(new float[]{1f, 1f});
            hdr.setWidthPercentage(100);
            hdr.setSpacingAfter(8);
            PdfPCell c1 = new PdfPCell(new Phrase(s.company(), hFont));
            c1.setBorder(PdfPCell.NO_BORDER);
            hdr.addCell(c1);
            PdfPCell c2 = new PdfPCell(new Phrase("PAYSLIP", hFont));
            c2.setBorder(PdfPCell.NO_BORDER);
            c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
            hdr.addCell(c2);
            doc.add(hdr);

            PdfPTable meta = new PdfPTable(new float[]{1f, 1f});
            meta.setWidthPercentage(100);
            meta.setSpacingAfter(8);
            meta.addCell(cell("Employee: " + s.emp().getFullName()
                    + "\nNo.: " + s.emp().getEmployeeNumber()
                    + "\nJob: " + s.emp().getJobTitle()
                    + "\nDepartment: " + (s.department() == null ? "-" : s.department())
                    + "\nHire date: " + Objects.toString(s.emp().getHireDate(), "-"), Element.ALIGN_LEFT, tFont));
            String ym = String.format(Locale.ROOT, "%04d-%02d", s.period().getYear(), s.period().getMonth());
            meta.addCell(cell("Period: " + ym + " (" + s.period().getStartDate() + " to " + s.period().getEndDate() + ")"
                    + "\nRun: " + s.run().getNumber()
                    + "\nPaid days: " + s.result().getPaidDays().stripTrailingZeros().toPlainString()
                    + " of " + s.result().getCalendarDays().stripTrailingZeros().toPlainString()
                    + "\nPay method: " + s.result().getPayMethod()
                    + "\nBank: " + (s.bank() == null ? "-" : s.bank()), Element.ALIGN_LEFT, tFont));
            doc.add(meta);

            List<LinePair> earnings = s.lines().stream().filter(x -> x.l().getKind() == ComponentKind.Earning).toList();
            List<LinePair> deductions = s.lines().stream().filter(x -> x.l().getKind() == ComponentKind.Deduction).toList();
            addSection(doc, "Earnings", earnings, s.result().getEarnings(), bFont, tFont);
            addSection(doc, "Deductions", deductions, s.result().getDeductions(), bFont, tFont);

            Paragraph netP = new Paragraph(String.format(Locale.ROOT, "Net pay: SAR %.2f", s.result().getNet()),
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12));
            netP.setAlignment(Element.ALIGN_RIGHT);
            netP.setSpacingBefore(4);
            netP.setSpacingAfter(4);
            doc.add(netP);

            doc.add(new Paragraph(String.format(Locale.ROOT,
                    "GOSI base: %.2f   Employee GOSI: %.2f",
                    s.result().getGosiBase(), s.result().getEmployeeGosi()), small));
            doc.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new DomainException("Could not generate payslip PDF.");
        }
    }

    private static void addSection(Document doc, String title, List<LinePair> rows,
                                   BigDecimal total, Font bFont, Font tFont) throws Exception {
        Paragraph p = new Paragraph(title, bFont);
        p.setSpacingAfter(3);
        doc.add(p);
        PdfPTable tbl = new PdfPTable(new float[]{3.5f, 0.8f, 1.0f, 1.2f});
        tbl.setWidthPercentage(100);
        for (String h : List.of("Description", "Qty", "Rate", "Amount")) {
            PdfPCell c = new PdfPCell(new Phrase(h, bFont));
            c.setBackgroundColor(new Color(240, 240, 240));
            c.setPadding(3);
            tbl.addCell(c);
        }
        for (LinePair pair : rows) {
            PayrollResultLine l = pair.l();
            String desc = pair.c().getName() + (l.getNote() == null ? "" : " (" + l.getNote() + ")");
            tbl.addCell(cell(desc, Element.ALIGN_LEFT, tFont));
            tbl.addCell(cell(l.getQuantity().compareTo(BigDecimal.ZERO) == 0 ? "" : l.getQuantity().stripTrailingZeros().toPlainString(), Element.ALIGN_RIGHT, tFont));
            tbl.addCell(cell(l.getRate().compareTo(BigDecimal.ZERO) == 0 ? "" : String.format(Locale.ROOT, "%.2f", l.getRate()), Element.ALIGN_RIGHT, tFont));
            tbl.addCell(cell(String.format(Locale.ROOT, "%.2f", l.getAmount()), Element.ALIGN_RIGHT, tFont));
        }
        doc.add(tbl);
        Paragraph tot = new Paragraph(String.format(Locale.ROOT, "Total: %.2f", total), bFont);
        tot.setAlignment(Element.ALIGN_RIGHT);
        tot.setSpacingAfter(6);
        doc.add(tot);
    }

    private static PdfPCell cell(String txt, int align, Font f) {
        PdfPCell c = new PdfPCell(new Phrase(txt, f));
        c.setHorizontalAlignment(align);
        c.setPadding(3);
        return c;
    }

    public Map<String, Object> emailRun(PayrollRun run) {
        if (run.getStatus() != PayrollRunStatus.Posted && run.getStatus() != PayrollRunStatus.Paid) {
            throw new DomainException("Payslips can be emailed for posted or paid runs only.");
        }
        List<Long> rids = resultsRepo.findByRunId(run.getId()).stream().map(PayrollResult::getId).toList();
        boolean smtpOn = mailSender != null && smtpHost != null && !smtpHost.isBlank();
        if (!smtpOn) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("sent", 0);
            m.put("skipped", rids.size());
            m.put("reason", "SMTP is not configured.");
            return m;
        }
        int sent = 0, skipped = 0;
        for (Slip s : loadSlips(rids)) {
            if (s.emp().getEmail() == null || s.emp().getEmail().isBlank()) {
                skipped++;
                continue;
            }
            try {
                String ym = String.format(Locale.ROOT, "%04d-%02d", s.period().getYear(), s.period().getMonth());
                MimeMessage msg = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(msg, true);
                helper.setFrom(fromAddr);
                helper.setTo(s.emp().getEmail());
                helper.setSubject("Payslip " + ym);
                helper.setText("Dear " + s.emp().getFullName() + ",\n\nYour payslip for " + ym + " is attached.\n");
                helper.addAttachment("Payslip-" + ym + ".pdf", new ByteArrayResource(buildPdf(s)));
                mailSender.send(msg);
                sent++;
            } catch (Exception ex) {
                if (ex instanceof DomainException || ex instanceof ForbiddenException) throw (RuntimeException) ex;
                skipped++;
            }
        }
        Long uid = currentUser.getId();
        if (uid != null) {
            notifier.notifyUser(uid, "Payslips " + run.getNumber(),
                    sent + " payslip(s) emailed, " + skipped + " skipped.", "/payroll/runs/" + run.getId());
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sent", sent);
        out.put("skipped", skipped);
        out.put("reason", null);
        return out;
    }
}
