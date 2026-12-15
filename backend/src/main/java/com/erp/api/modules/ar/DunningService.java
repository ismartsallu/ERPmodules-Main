package com.erp.api.modules.ar;

import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.AppUser;
import com.erp.api.modules.platform.AppUserRepository;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.CurrentUser;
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
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class DunningService {
    public static final String DOC_TYPE = "AR_DUNNING";

    public interface DunningMailer {
        boolean isConfigured();
        void send(String to, String subject, String text, byte[] pdf, String fileName) throws Exception;
    }

    @Component
    public static class SmtpDunningMailer implements DunningMailer {
        private final JavaMailSender mailSender;
        private final String smtpHost;
        private final String fromAddr;

        public SmtpDunningMailer(
                @Autowired(required = false) JavaMailSender mailSender,
                @Value("${spring.mail.host:}") String smtpHost,
                @Value("${erp.smtp.from:erp@localhost}") String fromAddr
        ) {
            this.mailSender = mailSender;
            this.smtpHost = smtpHost;
            this.fromAddr = fromAddr;
        }

        @Override
        public boolean isConfigured() {
            return mailSender != null && smtpHost != null && !smtpHost.isBlank();
        }

        @Override
        public void send(String to, String subject, String text, byte[] pdf, String fileName) throws Exception {
            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, true);
            helper.setFrom(fromAddr);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text);
            helper.addAttachment(fileName, new ByteArrayResource(pdf));
            mailSender.send(msg);
        }
    }

    public record DunningLevelInput(
            String code, String name, int daysOverdue,
            String subject, String body, String bodyAr, Boolean isActive
    ) {}

    public record DunningRunInput(LocalDate asOfDate, Long ouId, BigDecimal minimumAmount) {}

    public record PdfFile(byte[] bytes, String fileName) {}

    private record ItemRow(String number, LocalDate due, String currency, int days, BigDecimal amount) {}

    private record LoadedLetter(DunningLetter letter, DunningLevel level, Customer customer,
                                String company, String currency, List<ItemRow> items) {
        String subject() { return fill(level.getSubject(), false); }
        String bodyEn() { return fill(level.getBody(), false); }
        String bodyAr() { return level.getBodyAr() == null || level.getBodyAr().isBlank() ? null : fill(level.getBodyAr(), true); }
        String text() { return bodyAr() == null ? bodyEn() : bodyEn() + "\n\n" + bodyAr(); }

        private String itemsText() {
            StringBuilder sb = new StringBuilder();
            for (ItemRow i : items) {
                if (!sb.isEmpty()) sb.append('\n');
                sb.append("- ").append(i.number).append("  ")
                        .append(i.due == null ? "" : i.due.toString()).append("  ")
                        .append(i.days).append(" days  ")
                        .append(String.format(Locale.ROOT, "%.2f", i.amount)).append(' ').append(i.currency);
            }
            return sb.toString();
        }

        private String fill(String template, boolean ar) {
            String cname = ar && customer.getNameAr() != null && !customer.getNameAr().isBlank()
                    ? customer.getNameAr() : customer.getName();
            return template
                    .replace("{CustomerName}", cname)
                    .replace("{OverdueAmount}", String.format(Locale.ROOT, "%.2f", letter.getOverdueAmount()))
                    .replace("{Currency}", currency)
                    .replace("{Items}", itemsText())
                    .replace("{CompanyName}", company);
        }
    }

    private final DunningLevelRepository levels;
    private final DunningRunRepository runs;
    private final DunningLetterRepository letters;
    private final DunningLetterItemRepository letterItems;
    private final ArPaymentPlanRepository plans;
    private final ArTransactionRepository txns;
    private final CustomerRepository customers;
    private final CustomerContactRepository contacts;
    private final CollectionActivityRepository activities;
    private final OperatingUnitRepository ous;
    private final LegalEntityRepository les;
    private final AppUserRepository users;
    private final ArCashCore core;
    private final AccessService access;
    private final DunningMailer mailer;
    private final CurrentUser currentUser;

    public DunningService(
            DunningLevelRepository levels,
            DunningRunRepository runs,
            DunningLetterRepository letters,
            DunningLetterItemRepository letterItems,
            ArPaymentPlanRepository plans,
            ArTransactionRepository txns,
            CustomerRepository customers,
            CustomerContactRepository contacts,
            CollectionActivityRepository activities,
            OperatingUnitRepository ous,
            LegalEntityRepository les,
            AppUserRepository users,
            ArCashCore core,
            AccessService access,
            DunningMailer mailer,
            CurrentUser currentUser
    ) {
        this.levels = levels;
        this.runs = runs;
        this.letters = letters;
        this.letterItems = letterItems;
        this.plans = plans;
        this.txns = txns;
        this.customers = customers;
        this.contacts = contacts;
        this.activities = activities;
        this.ous = ous;
        this.les = les;
        this.users = users;
        this.core = core;
        this.access = access;
        this.mailer = mailer;
        this.currentUser = currentUser;
    }

    public List<DunningLevel> listLevels() {
        return levels.findAllByOrderByDaysOverdueAscIdAsc();
    }

    @Transactional
    public DunningLevel saveLevel(DunningLevelInput i, Long id) {
        DunningLevel l = id == null ? new DunningLevel()
                : levels.findById(id).orElseThrow(() -> new DomainException("Dunning level not found."));
        String code = i.code() == null ? "" : i.code().trim().toUpperCase(Locale.ROOT);
        if (code.isEmpty()) throw new DomainException("Code is required.");
        levels.findByCode(code).ifPresent(existing -> {
            if (!Objects.equals(existing.getId(), l.getId())) {
                throw new DomainException("Dunning level " + code + " already exists.");
            }
        });
        if (id == null) {
            int maxSeq = levels.findAll().stream().mapToInt(DunningLevel::getSequence).max().orElse(0);
            l.setSequence(maxSeq + 10);
        }
        l.setCode(code);
        l.setName(i.name().trim());
        l.setDaysOverdue(i.daysOverdue());
        l.setSubject(i.subject().trim());
        l.setBody(i.body());
        l.setBodyAr(i.bodyAr());
        l.setActive(i.isActive() == null || i.isActive());
        return levels.save(l);
    }

    @Transactional
    public DunningRun createRun(DunningRunInput i) {
        LocalDate asOf = i.asOfDate() != null ? i.asOfDate() : ArRules.today();
        BigDecimal min = i.minimumAmount() != null ? i.minimumAmount() : BigDecimal.ZERO;
        List<Long> ouIds = core.visibleOus(ArPerm.COLLECTIONS, i.ouId());
        List<DunningLevel> activeLevels = levels.findByIsActiveTrueOrderByDaysOverdueAsc();
        if (activeLevels.isEmpty()) throw new DomainException("Set up at least one active dunning level first.");

        Set<Long> covered = new HashSet<>();
        for (ArPaymentPlan p : plans.findByStatus(PaymentPlanStatus.Active)) {
            covered.addAll(PaymentPlanService.parseIds(p.getTransactionIds()));
        }

        Map<Long, Customer> activeCusts = new HashMap<>();
        customers.findAll().forEach(c -> {
            if (c.isActive() && c.isDunningEnabled()) activeCusts.put(c.getId(), c);
        });

        Map<Long, List<ArTransaction>> byCustomer = new LinkedHashMap<>();
        for (ArTransaction t : txns.findByOperatingUnitIdInAndStatus(ouIds, ArTransactionStatus.Complete)) {
            if (t.getAmountDue().compareTo(BigDecimal.ZERO) > 0
                    && t.getDueDate() != null && t.getDueDate().isBefore(asOf)
                    && activeCusts.containsKey(t.getCustomerId())) {
                byCustomer.computeIfAbsent(t.getCustomerId(), k -> new ArrayList<>()).add(t);
            }
        }

        DunningRun run = new DunningRun();
        run.setOperatingUnitId(i.ouId());
        run.setAsOfDate(asOf);
        run.setMinimumAmount(min);
        run.setStatus(DunningRunStatus.Draft);
        run.setNumber(core.nextNumber(DOC_TYPE, "DUN", i.ouId() != null ? i.ouId() : ouIds.get(0), asOf));
        run = runs.saveAndFlush(run);

        int n = 0;
        for (Map.Entry<Long, List<ArTransaction>> entry : byCustomer.entrySet()) {
            long custId = entry.getKey();
            List<DunningLetterItem> draftItems = new ArrayList<>();
            int oldest = 0;
            BigDecimal overdueFunc = BigDecimal.ZERO;
            for (ArTransaction t : entry.getValue()) {
                if (covered.contains(t.getId())) continue;
                BigDecimal dispute = t.isInDispute() ? t.getDisputeAmount().min(t.getAmountDue()) : BigDecimal.ZERO;
                BigDecimal due = t.getAmountDue().subtract(dispute);
                if (due.compareTo(BigDecimal.ZERO) <= 0) continue;
                int days = (int) java.time.temporal.ChronoUnit.DAYS.between(t.getDueDate(), asOf);
                if (days > oldest) oldest = days;
                overdueFunc = overdueFunc.add(ArRules.round2(due.multiply(t.getRate())));
                DunningLetterItem item = new DunningLetterItem();
                item.setTransactionId(t.getId());
                item.setDaysOverdue(days);
                item.setAmountDue(due);
                draftItems.add(item);
            }
            if (draftItems.isEmpty()) continue;

            final int oldestDays = oldest;
            DunningLevel chosen = null;
            for (DunningLevel lv : activeLevels) {
                if (lv.getDaysOverdue() <= oldestDays) chosen = lv;
            }
            if (chosen == null) continue;

            String email = contacts.findByCustomerIdOrderByIdAsc(custId).stream()
                    .filter(c -> c.isActive() && c.getEmail() != null && !c.getEmail().isBlank())
                    .max(Comparator.comparing(CustomerContact::isPrimary).thenComparing(CustomerContact::getId, Comparator.reverseOrder()))
                    .map(CustomerContact::getEmail)
                    .orElse(null);

            DunningLetter letter = new DunningLetter();
            letter.setRunId(run.getId());
            letter.setCustomerId(custId);
            letter.setLevelId(chosen.getId());
            letter.setOverdueAmount(overdueFunc);
            letter.setEmail(email);
            if (overdueFunc.compareTo(min) < 0) {
                letter.setStatus(DunningLetterStatus.Skipped);
                letter.setSkipReason(String.format(Locale.ROOT, "Overdue amount %.2f is below the minimum %.2f.", overdueFunc, min));
            } else if (email == null) {
                letter.setStatus(DunningLetterStatus.Skipped);
                letter.setSkipReason("The customer has no contact with an email address.");
            } else {
                letter.setStatus(DunningLetterStatus.Pending);
            }
            letter = letters.saveAndFlush(letter);
            for (DunningLetterItem di : draftItems) {
                di.setLetterId(letter.getId());
                letterItems.save(di);
            }
            n++;
        }

        run.setLetterCount(n);
        return runs.save(run);
    }

    public List<Map<String, Object>> listRuns(int take) {
        List<Long> vis = access.visibleOus(ArPerm.VIEW);
        int limit = Math.max(1, Math.min(200, take));
        List<DunningRun> rowList = runs.findAllByOrderByIdDesc().stream()
                .filter(r -> vis == null || (r.getOperatingUnitId() != null && vis.contains(r.getOperatingUnitId())))
                .limit(limit)
                .toList();
        List<Long> ids = rowList.stream().map(DunningRun::getId).toList();
        Map<Long, List<DunningLetter>> byRun = new HashMap<>();
        if (!ids.isEmpty()) {
            letters.findByRunIdIn(ids).forEach(l -> byRun.computeIfAbsent(l.getRunId(), k -> new ArrayList<>()).add(l));
        }

        return rowList.stream().map(r -> {
            List<DunningLetter> ls = byRun.getOrDefault(r.getId(), List.of());
            long pending = ls.stream().filter(l -> l.getStatus() == DunningLetterStatus.Pending).count();
            long sent = ls.stream().filter(l -> l.getStatus() == DunningLetterStatus.Sent).count();
            long skipped = ls.stream().filter(l -> l.getStatus() == DunningLetterStatus.Skipped).count();
            BigDecimal totalOverdue = ls.stream().map(DunningLetter::getOverdueAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("number", r.getNumber());
            m.put("asOfDate", r.getAsOfDate());
            m.put("operatingUnitId", r.getOperatingUnitId());
            m.put("minimumAmount", r.getMinimumAmount());
            m.put("status", r.getStatus().name());
            m.put("letterCount", r.getLetterCount());
            m.put("createdAt", r.getCreatedAt());
            m.put("pending", pending);
            m.put("sent", sent);
            m.put("skipped", skipped);
            m.put("totalOverdue", totalOverdue);
            return m;
        }).toList();
    }

    public Map<String, Object> runDetail(long id) {
        DunningRun r = runs.findById(id).orElseThrow(() -> new DomainException("Dunning run not found."));
        List<DunningLetter> letterList = letters.findByRunId(id);
        Map<Long, Customer> custMap = new HashMap<>();
        customers.findAll().forEach(c -> custMap.put(c.getId(), c));
        Map<Long, DunningLevel> lvlMap = new HashMap<>();
        levels.findAll().forEach(lv -> lvlMap.put(lv.getId(), lv));

        List<DunningLetter> sortedLetters = letterList.stream()
                .sorted(Comparator.comparing(l -> {
                    Customer c = custMap.get(l.getCustomerId());
                    return c == null ? "" : c.getName();
                }))
                .toList();

        List<Long> lids = sortedLetters.stream().map(DunningLetter::getId).toList();
        Map<Long, List<Map<String, Object>>> itemsByLetter = new HashMap<>();
        if (!lids.isEmpty()) {
            List<DunningLetterItem> allItems = letterItems.findByLetterIdInOrderByDaysOverdueDesc(lids);
            Set<Long> txnIds = new HashSet<>();
            allItems.forEach(i -> txnIds.add(i.getTransactionId()));
            Map<Long, ArTransaction> txnMap = new HashMap<>();
            if (!txnIds.isEmpty()) txns.findByIdIn(txnIds).forEach(t -> txnMap.put(t.getId(), t));

            for (DunningLetterItem i : allItems) {
                ArTransaction t = txnMap.get(i.getTransactionId());
                Map<String, Object> im = new LinkedHashMap<>();
                im.put("letterId", i.getLetterId());
                im.put("transactionId", i.getTransactionId());
                im.put("number", t == null ? "" : t.getNumber());
                im.put("dueDate", t == null ? null : t.getDueDate());
                im.put("currency", t == null ? "" : t.getCurrency());
                im.put("daysOverdue", i.getDaysOverdue());
                im.put("amountDue", i.getAmountDue());
                itemsByLetter.computeIfAbsent(i.getLetterId(), k -> new ArrayList<>()).add(im);
            }
        }

        List<Map<String, Object>> letterViews = sortedLetters.stream().map(l -> {
            Customer c = custMap.get(l.getCustomerId());
            DunningLevel lv = lvlMap.get(l.getLevelId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("customerId", l.getCustomerId());
            m.put("customerNumber", c == null ? "" : c.getNumber());
            m.put("customerName", c == null ? "" : c.getName());
            m.put("levelId", l.getLevelId());
            m.put("levelCode", lv == null ? "" : lv.getCode());
            m.put("levelName", lv == null ? "" : lv.getName());
            m.put("overdueAmount", l.getOverdueAmount());
            m.put("email", l.getEmail());
            m.put("status", l.getStatus().name());
            m.put("sentAt", l.getSentAt());
            m.put("skipReason", l.getSkipReason());
            m.put("items", itemsByLetter.getOrDefault(l.getId(), List.of()));
            return m;
        }).toList();

        Map<String, Object> runMap = new LinkedHashMap<>();
        runMap.put("id", r.getId());
        runMap.put("number", r.getNumber());
        runMap.put("asOfDate", r.getAsOfDate());
        runMap.put("operatingUnitId", r.getOperatingUnitId());
        runMap.put("minimumAmount", r.getMinimumAmount());
        runMap.put("status", r.getStatus().name());
        runMap.put("letterCount", r.getLetterCount());

        return Map.of("run", runMap, "letters", letterViews);
    }

    @Transactional
    public void cancelRun(long id) {
        DunningRun r = runs.findById(id).orElseThrow(() -> new DomainException("Dunning run not found."));
        core.visibleOus(ArPerm.COLLECTIONS, r.getOperatingUnitId());
        if (r.getStatus() != DunningRunStatus.Draft) {
            throw new DomainException("Only a draft dunning run can be cancelled.");
        }
        r.setStatus(DunningRunStatus.Cancelled);
        runs.save(r);
    }

    @Transactional
    public Map<String, Integer> send(long id) {
        DunningRun r = runs.findById(id).orElseThrow(() -> new DomainException("Dunning run not found."));
        core.visibleOus(ArPerm.COLLECTIONS, r.getOperatingUnitId());
        if (r.getStatus() != DunningRunStatus.Draft) {
            throw new DomainException("Only a draft dunning run can be sent.");
        }
        int sent = 0, skipped = 0;
        for (DunningLetter l : letters.findByRunIdAndStatus(id, DunningLetterStatus.Pending)) {
            if (!mailer.isConfigured()) {
                l.setStatus(DunningLetterStatus.Skipped);
                l.setSkipReason("SMTP is not configured.");
                letters.save(l);
                skipped++;
                continue;
            }
            try {
                LoadedLetter d = loadLetter(l.getId());
                PdfFile pf = buildPdf(d);
                mailer.send(l.getEmail(), d.subject(), d.text(), pf.bytes(), pf.fileName());
                l.setStatus(DunningLetterStatus.Sent);
                l.setSentAt(Instant.now());
                letters.save(l);

                CollectionActivity act = new CollectionActivity();
                act.setCustomerId(l.getCustomerId());
                act.setType(CollectionActivityType.Letter);
                act.setNotes("Dunning letter " + d.level().getCode() + " sent to " + l.getEmail() + " (run " + r.getNumber() + ").");
                act.setOutcome("Sent");
                act.setCollectorUserId(d.customer().getCollectorUserId() != null ? d.customer().getCollectorUserId() : currentUser.getId());
                activities.save(act);
                sent++;
            } catch (Exception ex) {
                if (ex instanceof DomainException || ex instanceof ForbiddenException) throw (RuntimeException) ex;
                String msg = Objects.toString(ex.getMessage(), "Send failed");
                l.setStatus(DunningLetterStatus.Skipped);
                l.setSkipReason(msg.length() > 290 ? msg.substring(0, 290) : msg);
                letters.save(l);
                skipped++;
            }
        }
        r.setStatus(DunningRunStatus.Sent);
        runs.save(r);
        return Map.of("sent", sent, "skipped", skipped);
    }

    public List<Map<String, Object>> customerHistory(long customerId) {
        List<Long> vis = access.visibleOus(ArPerm.VIEW);
        Map<Long, DunningRun> runMap = new HashMap<>();
        runs.findAll().forEach(r -> runMap.put(r.getId(), r));
        Map<Long, DunningLevel> lvlMap = new HashMap<>();
        levels.findAll().forEach(lv -> lvlMap.put(lv.getId(), lv));

        return letters.findByCustomerIdOrderByIdDesc(customerId).stream()
                .filter(l -> {
                    DunningRun r = runMap.get(l.getRunId());
                    return r != null && (vis == null || (r.getOperatingUnitId() != null && vis.contains(r.getOperatingUnitId())));
                })
                .map(l -> {
                    DunningRun r = runMap.get(l.getRunId());
                    DunningLevel lv = lvlMap.get(l.getLevelId());
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", l.getId());
                    m.put("runId", l.getRunId());
                    m.put("runNumber", r.getNumber());
                    m.put("asOfDate", r.getAsOfDate());
                    m.put("levelCode", lv == null ? "" : lv.getCode());
                    m.put("levelName", lv == null ? "" : lv.getName());
                    m.put("overdueAmount", l.getOverdueAmount());
                    m.put("status", l.getStatus().name());
                    m.put("sentAt", l.getSentAt());
                    m.put("skipReason", l.getSkipReason());
                    m.put("email", l.getEmail());
                    return m;
                }).toList();
    }

    public PdfFile pdf(long letterId) {
        return buildPdf(loadLetter(letterId));
    }

    private LoadedLetter loadLetter(long letterId) {
        DunningLetter l = letters.findById(letterId).orElseThrow(() -> new DomainException("Dunning letter not found."));
        DunningLevel level = levels.findById(l.getLevelId()).orElseThrow();
        Customer cu = customers.findById(l.getCustomerId()).orElseThrow();
        List<DunningLetterItem> itemRows = letterItems.findByLetterIdOrderByDaysOverdueDesc(letterId);
        Set<Long> tids = new HashSet<>();
        itemRows.forEach(i -> tids.add(i.getTransactionId()));
        Map<Long, ArTransaction> txnMap = new HashMap<>();
        if (!tids.isEmpty()) txns.findByIdIn(tids).forEach(t -> txnMap.put(t.getId(), t));

        long ouId = 0;
        List<ItemRow> items = new ArrayList<>();
        for (DunningLetterItem i : itemRows) {
            ArTransaction t = txnMap.get(i.getTransactionId());
            if (t == null) continue;
            if (ouId == 0) ouId = t.getOperatingUnitId();
            items.add(new ItemRow(t.getNumber(), t.getDueDate(), t.getCurrency(), i.getDaysOverdue(), i.getAmountDue()));
        }
        String company = "";
        String currency = "SAR";
        if (ouId != 0) {
            OperatingUnit ou = ous.findById(ouId).orElse(null);
            if (ou != null) {
                LegalEntity le = les.findById(ou.getLegalEntityId()).orElse(null);
                if (le != null) {
                    company = le.getName();
                    currency = le.getFunctionalCurrency();
                }
            }
        }
        return new LoadedLetter(l, level, cu, company, currency, items);
    }

    private static String paragraph(String s) {
        StringBuilder sb = new StringBuilder();
        for (String line : s.split("\n")) {
            if (!line.stripLeading().startsWith("- ")) {
                if (!sb.isEmpty()) sb.append('\n');
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private PdfFile buildPdf(LoadedLetter d) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            Document doc = new Document(PageSize.A4, 30, 30, 30, 30);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font h2Font = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 10);
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
            Font hdrFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);

            Paragraph hdr = new Paragraph(d.company(), titleFont);
            hdr.setSpacingAfter(8);
            doc.add(hdr);

            Paragraph subj = new Paragraph(d.subject(), h2Font);
            subj.setSpacingAfter(6);
            doc.add(subj);

            Paragraph cust = new Paragraph(d.customer().getName() + " (" + d.customer().getNumber() + ")", bodyFont);
            cust.setSpacingAfter(6);
            doc.add(cust);

            Paragraph body = new Paragraph(paragraph(d.bodyEn()), bodyFont);
            body.setSpacingAfter(8);
            doc.add(body);

            PdfPTable tbl = new PdfPTable(new float[]{2.5f, 1.3f, 0.9f, 1.6f});
            tbl.setWidthPercentage(100);
            tbl.setSpacingAfter(8);
            for (String h : List.of("Invoice", "Due", "Days", "Amount")) {
                PdfPCell c = new PdfPCell(new Phrase(h, hdrFont));
                c.setBackgroundColor(new Color(240, 240, 240));
                c.setPadding(4);
                tbl.addCell(c);
            }
            for (ItemRow i : d.items()) {
                tbl.addCell(cell(i.number(), Element.ALIGN_LEFT, bodyFont));
                tbl.addCell(cell(i.due() == null ? "" : i.due().toString(), Element.ALIGN_LEFT, bodyFont));
                tbl.addCell(cell(String.valueOf(i.days()), Element.ALIGN_LEFT, bodyFont));
                tbl.addCell(cell(String.format(Locale.ROOT, "%.2f %s", i.amount(), i.currency()), Element.ALIGN_RIGHT, bodyFont));
            }
            doc.add(tbl);

            Paragraph tot = new Paragraph(String.format(Locale.ROOT, "Total overdue: %.2f %s",
                    d.letter().getOverdueAmount(), d.currency()), boldFont);
            tot.setSpacingAfter(6);
            doc.add(tot);

            if (d.bodyAr() != null) {
                doc.add(new Paragraph(paragraph(d.bodyAr()), bodyFont));
            }
            doc.close();
            return new PdfFile(baos.toByteArray(), "Dunning-" + d.customer().getNumber() + "-" + d.letter().getId() + ".pdf");
        } catch (Exception ex) {
            throw new DomainException("Could not generate dunning PDF.");
        }
    }

    private static PdfPCell cell(String txt, int align, Font f) {
        PdfPCell c = new PdfPCell(new Phrase(txt, f));
        c.setHorizontalAlignment(align);
        c.setPadding(3);
        return c;
    }
}
