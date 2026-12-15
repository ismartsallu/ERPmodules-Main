package com.erp.api.modules.ar;

import com.erp.api.modules.org.*;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class StatementsService {
    private final CustomerRepository customers;
    private final CustomerSiteRepository sites;
    private final CustomerContactRepository contacts;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final LegalEntityRepository les;
    private final ArTransactionRepository txns;
    private final ArReceiptRepository receipts;
    private final ArAdjustmentRepository adjustments;
    private final ArApplicationRepository apps;
    private final ArCashCore core;
    private final JavaMailSender mailSender;
    private final String smtpHost;
    private final String fromAddr;

    public StatementsService(
            CustomerRepository customers, CustomerSiteRepository sites, CustomerContactRepository contacts,
            OperatingUnitRepository ous, LedgerRepository ledgers, LegalEntityRepository les,
            ArTransactionRepository txns, ArReceiptRepository receipts, ArAdjustmentRepository adjustments,
            ArApplicationRepository apps, ArCashCore core,
            @Autowired(required = false) JavaMailSender mailSender,
            @Value("${spring.mail.host:}") String smtpHost,
            @Value("${erp.smtp.from:erp@localhost}") String fromAddr
    ) {
        this.customers = customers;
        this.sites = sites;
        this.contacts = contacts;
        this.ous = ous;
        this.ledgers = ledgers;
        this.les = les;
        this.txns = txns;
        this.receipts = receipts;
        this.adjustments = adjustments;
        this.apps = apps;
        this.core = core;
        this.mailSender = mailSender;
        this.smtpHost = smtpHost;
        this.fromAddr = fromAddr;
    }

    public record SendStatementsInput(List<Long> customerIds, LocalDate from, LocalDate to, Long ouId) {}
    public record StatementRow(LocalDate date, String type, String number, String description,
                               BigDecimal debit, BigDecimal credit, BigDecimal balance) {}
    public record StatementData(Customer customer, String currency, LocalDate from, LocalDate to,
                                BigDecimal opening, BigDecimal closing, List<StatementRow> rows,
                                List<Map<String, Object>> applications) {}
    public record PdfFile(byte[] bytes, String fileName) {}

    public StatementData build(long customerId, LocalDate from, LocalDate to, Long ouId) {
        if (to.isBefore(from)) throw new DomainException("The end date is before the start date.");
        Customer cu = customers.findById(customerId).orElseThrow(() -> new DomainException("Customer not found."));
        List<Long> ouList = core.visibleOus(ArPerm.VIEW, ouId);
        Set<Long> ouSet = new HashSet<>(ouList);

        String cur = ous.findAllById(ouList).stream().findFirst()
                .flatMap(o -> ledgers.findById(o.getLedgerId()).map(Ledger::getCurrency))
                .orElse("SAR");

        record Ev(LocalDate date, int order, String type, String number, String desc, BigDecimal dr, BigDecimal cr) {}
        List<Ev> events = new ArrayList<>();

        Map<Long, ArTransaction> txnMap = new HashMap<>();
        for (ArTransaction t : txns.findByCustomerIdAndStatusAndOperatingUnitIdIn(customerId, ArTransactionStatus.Complete, ouList)) {
            txnMap.put(t.getId(), t);
            if (!t.getGlDate().isAfter(to)) {
                BigDecimal f = ArRules.round2(t.getAmount().multiply(t.getRate()));
                events.add(new Ev(t.getGlDate(), 0, t.getTxnClass().name(), t.getNumber(), t.getDescription(),
                        f.signum() > 0 ? f : BigDecimal.ZERO, f.signum() < 0 ? f.negate() : BigDecimal.ZERO));
            }
        }

        List<ArReceipt> custReceipts = receipts.findByOperatingUnitIdInOrderByReceiptDateDescIdDesc(ouList).stream()
                .filter(r -> Objects.equals(r.getCustomerId(), customerId)).toList();
        Map<Long, ArReceipt> rctMap = new HashMap<>();
        for (ArReceipt r : custReceipts) {
            rctMap.put(r.getId(), r);
            BigDecimal f = ArRules.round2(r.getAmount().multiply(r.getRate()));
            if (!r.getGlDate().isAfter(to)) {
                events.add(new Ev(r.getGlDate(), 1, "Receipt", r.getNumber(), r.getReference(), BigDecimal.ZERO, f));
            }
            if (r.getStatus() == ArReceiptStatus.Reversed && r.getReversalDate() != null && !r.getReversalDate().isAfter(to)) {
                events.add(new Ev(r.getReversalDate(), 1, "Receipt reversal", r.getNumber(), r.getReversalReason(), f, BigDecimal.ZERO));
            }
        }

        List<Long> txnIds = new ArrayList<>(txnMap.keySet());
        if (!txnIds.isEmpty()) {
            for (ArAdjustment a : adjustments.findByTransactionIdInAndStatus(txnIds, ArAdjustmentStatus.Approved)) {
                if (a.getGlDate().isAfter(to)) continue;
                ArTransaction t = txnMap.get(a.getTransactionId());
                if (t == null || !ouSet.contains(t.getOperatingUnitId())) continue;
                events.add(new Ev(a.getGlDate(), 2, "Adjustment", a.getNumber(), a.getReason(),
                        BigDecimal.ZERO, ArRules.round2(a.getAmount().multiply(t.getRate()))));
            }
        }

        BigDecimal opening = events.stream().filter(e -> e.date().isBefore(from))
                .map(e -> e.dr().subtract(e.cr())).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal run = opening;
        List<StatementRow> rows = new ArrayList<>();
        for (Ev e : events.stream().filter(ev -> !ev.date().isBefore(from))
                .sorted(Comparator.comparing(Ev::date).thenComparingInt(Ev::order).thenComparing(Ev::number))
                .toList()) {
            run = run.add(e.dr()).subtract(e.cr());
            rows.add(new StatementRow(e.date(), e.type(), e.number(), e.desc(), e.dr(), e.cr(), run));
        }

        List<Map<String, Object>> appViews = new ArrayList<>();
        if (!rctMap.isEmpty()) {
            List<ArApplication> rctApps = new ArrayList<>();
            for (Long rid : rctMap.keySet()) {
                rctApps.addAll(apps.findByReceiptIdAndStatusOrderByIdAsc(rid, ArApplicationStatus.Applied));
            }
            rctApps.stream()
                    .filter(a -> !a.getGlDate().isBefore(from) && !a.getGlDate().isAfter(to))
                    .sorted(Comparator.comparing(ArApplication::getGlDate).thenComparingLong(ArApplication::getId))
                    .forEach(a -> {
                        ArReceipt r = rctMap.get(a.getReceiptId());
                        ArTransaction inv = a.getAppliedToTransactionId() == null ? null
                                : txns.findById(a.getAppliedToTransactionId()).orElse(null);
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("receipt", r.getNumber());
                        m.put("kind", a.getKind().name());
                        m.put("invoice", inv == null ? null : inv.getNumber());
                        m.put("amount", a.getAmount());
                        m.put("glDate", a.getGlDate());
                        appViews.add(m);
                    });
        }

        return new StatementData(cu, cur, from, to, opening, run, rows, appViews);
    }

    public Map<String, Object> json(long customerId, LocalDate from, LocalDate to, Long ouId) {
        StatementData s = build(customerId, from, to, ouId);
        Customer cu = s.customer();
        Map<String, Object> cuMap = new LinkedHashMap<>();
        cuMap.put("id", cu.getId());
        cuMap.put("number", cu.getNumber());
        cuMap.put("name", cu.getName());
        cuMap.put("nameAr", cu.getNameAr());

        List<StatementRow> txnRows = s.rows().stream()
                .filter(r -> "Invoice".equals(r.type()) || "CreditMemo".equals(r.type())
                        || "DebitMemo".equals(r.type()) || "Adjustment".equals(r.type())).toList();
        List<StatementRow> rctRows = s.rows().stream()
                .filter(r -> r.type().startsWith("Receipt")).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("customer", cuMap);
        out.put("currency", s.currency());
        out.put("from", s.from());
        out.put("to", s.to());
        out.put("openingBalance", s.opening());
        out.put("closingBalance", s.closing());
        out.put("transactions", txnRows);
        out.put("receipts", rctRows);
        out.put("lines", s.rows());
        out.put("applications", s.applications());
        return out;
    }

    public PdfFile pdf(long customerId, LocalDate from, LocalDate to, Long ouId) {
        StatementData s = build(customerId, from, to, ouId);
        List<Long> ouList = core.visibleOus(ArPerm.VIEW, ouId);
        LegalEntity le = ous.findAllById(ouList).stream().findFirst()
                .flatMap(o -> les.findById(o.getLegalEntityId())).orElse(null);
        CustomerSite site = sites.findByCustomerIdAndIsActiveTrueOrderByCodeAsc(customerId).stream()
                .max(Comparator.comparing(CustomerSite::isBillTo).thenComparing(CustomerSite::isPrimary)).orElse(null);
        Customer cu = s.customer();

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 28, 28, 28, 28);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font hFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font bFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            Font rFont = FontFactory.getFont(FontFactory.HELVETICA, 9);

            doc.add(new Paragraph((le == null ? "" : le.getName()) + "  —  STATEMENT OF ACCOUNT", hFont));
            if (le != null) {
                doc.add(new Paragraph("VAT: " + Objects.toString(le.getVatNumber(), "-")
                        + "   CR: " + Objects.toString(le.getCrNumber(), "-"), rFont));
            }
            Paragraph custHdr = new Paragraph("Customer: " + cu.getName() + " (" + cu.getNumber() + ")"
                    + "   VAT: " + Objects.toString(cu.getVatNumber(), "-"), bFont);
            custHdr.setSpacingBefore(6);
            doc.add(custHdr);
            if (site != null) {
                doc.add(new Paragraph(site.getAddressLine1() + ", " + site.getCity() + " " + site.getCountryCode(), rFont));
            }
            doc.add(new Paragraph("Period: " + s.from() + " to " + s.to()
                    + "   Currency: " + s.currency()
                    + "   Opening: " + String.format("%.2f", s.opening())
                    + "   Closing: " + String.format("%.2f", s.closing()), bFont));

            PdfPTable tbl = new PdfPTable(7);
            tbl.setWidthPercentage(100);
            tbl.setSpacingBefore(10);
            tbl.setWidths(new float[]{1.2f, 1.3f, 1.5f, 2.5f, 1.2f, 1.2f, 1.3f});
            for (String col : List.of("Date", "Type", "No.", "Description", "Debit", "Credit", "Balance")) {
                PdfPCell c = new PdfPCell(new Phrase(col, bFont));
                c.setBackgroundColor(new Color(235, 238, 242));
                c.setPadding(3);
                tbl.addCell(c);
            }
            for (StatementRow r : s.rows()) {
                tbl.addCell(cell(r.date().toString(), Element.ALIGN_LEFT, rFont));
                tbl.addCell(cell(r.type(), Element.ALIGN_LEFT, rFont));
                tbl.addCell(cell(r.number(), Element.ALIGN_LEFT, rFont));
                tbl.addCell(cell(Objects.toString(r.description(), ""), Element.ALIGN_LEFT, rFont));
                tbl.addCell(cell(r.debit().compareTo(BigDecimal.ZERO) == 0 ? "" : String.format("%.2f", r.debit()), Element.ALIGN_RIGHT, rFont));
                tbl.addCell(cell(r.credit().compareTo(BigDecimal.ZERO) == 0 ? "" : String.format("%.2f", r.credit()), Element.ALIGN_RIGHT, rFont));
                tbl.addCell(cell(String.format("%.2f", r.balance()), Element.ALIGN_RIGHT, rFont));
            }
            doc.add(tbl);
            doc.close();
            String fn = "Statement-" + cu.getNumber() + "-" + s.to().format(DateTimeFormatter.BASIC_ISO_DATE) + ".pdf";
            return new PdfFile(baos.toByteArray(), fn);
        } catch (Exception ex) {
            throw new DomainException("Could not generate statement PDF.");
        }
    }

    public Map<String, Object> send(SendStatementsInput i) {
        List<Map<String, Object>> sent = new ArrayList<>();
        List<Map<String, Object>> skipped = new ArrayList<>();
        boolean smtpOn = mailSender != null && smtpHost != null && !smtpHost.isBlank();
        for (Long id : i.customerIds().stream().distinct().toList()) {
            Customer cu = customers.findById(id).orElse(null);
            if (cu == null) {
                skipped.add(Map.of("customerId", id, "reason", "Customer not found."));
                continue;
            }
            CustomerContact contact = contacts.findByCustomerIdOrderByIdAsc(id).stream()
                    .filter(c -> c.isActive() && c.getEmail() != null && !c.getEmail().isBlank())
                    .max(Comparator.comparing(CustomerContact::isPrimary).thenComparing(CustomerContact::getId, Comparator.reverseOrder()))
                    .orElse(null);
            if (contact == null || contact.getEmail() == null) {
                skipped.add(Map.of("customerId", id, "customerName", cu.getName(),
                        "reason", "The customer has no contact with an email address."));
                continue;
            }
            if (!smtpOn) {
                skipped.add(Map.of("customerId", id, "customerName", cu.getName(), "reason", "SMTP is not configured."));
                continue;
            }
            try {
                PdfFile pf = pdf(id, i.from(), i.to(), i.ouId());
                MimeMessage msg = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(msg, true);
                helper.setFrom(fromAddr);
                helper.setTo(contact.getEmail());
                helper.setSubject("Statement of account " + i.from() + " to " + i.to());
                helper.setText("Dear " + contact.getName() + ",\n\nPlease find your statement of account attached.\n");
                helper.addAttachment(pf.fileName(), new ByteArrayResource(pf.bytes()));
                mailSender.send(msg);
                sent.add(Map.of("customerId", id, "customerName", cu.getName(), "to", contact.getEmail()));
            } catch (Exception ex) {
                if (ex instanceof DomainException || ex instanceof ForbiddenException) throw (RuntimeException) ex;
                skipped.add(Map.of("customerId", id, "customerName", cu.getName(),
                        "reason", Objects.toString(ex.getMessage(), "Send failed")));
            }
        }
        return Map.of("sent", sent, "skipped", skipped);
    }

    private static PdfPCell cell(String txt, int align, Font f) {
        PdfPCell c = new PdfPCell(new Phrase(txt, f));
        c.setHorizontalAlignment(align);
        c.setPadding(3);
        return c;
    }
}
