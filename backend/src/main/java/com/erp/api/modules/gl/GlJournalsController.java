package com.erp.api.modules.gl;

import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/gl")
public class GlJournalsController {
    private static final int MAX_UPLOAD_ROWS = 5000;

    private final JournalRepository journals;
    private final JournalLineRepository linesRepo;
    private final RecurringJournalRepository recurringRepo;
    private final RecurringJournalLineRepository recurringLinesRepo;
    private final JournalSourceRepository sourcesRepo;
    private final JournalCategoryRepository categoriesRepo;
    private final LedgerRepository ledgersRepo;
    private final AccountingPeriodRepository periodsRepo;
    private final CodeCombinationRepository combosRepo;
    private final CoaService coaService;
    private final JournalService journalService;
    private final AccessService access;

    public GlJournalsController(
            JournalRepository journals,
            JournalLineRepository linesRepo,
            RecurringJournalRepository recurringRepo,
            RecurringJournalLineRepository recurringLinesRepo,
            JournalSourceRepository sourcesRepo,
            JournalCategoryRepository categoriesRepo,
            LedgerRepository ledgersRepo,
            AccountingPeriodRepository periodsRepo,
            CodeCombinationRepository combosRepo,
            CoaService coaService,
            JournalService journalService,
            AccessService access
    ) {
        this.journals = journals;
        this.linesRepo = linesRepo;
        this.recurringRepo = recurringRepo;
        this.recurringLinesRepo = recurringLinesRepo;
        this.sourcesRepo = sourcesRepo;
        this.categoriesRepo = categoriesRepo;
        this.ledgersRepo = ledgersRepo;
        this.periodsRepo = periodsRepo;
        this.combosRepo = combosRepo;
        this.coaService = coaService;
        this.journalService = journalService;
        this.access = access;
    }

    public record ReverseInput(long periodId, @NotNull LocalDate date, boolean post) {}
    public record AutoReverseInput(long periodId, boolean post) {}
    public record GenerateInput(long periodId, @NotNull LocalDate date) {}
    public record CategoryInput(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 100) String name) {}
    public record RecurringLineInput(long codeCombinationId, @NotNull @DecimalMin("0") BigDecimal enteredDr, @NotNull @DecimalMin("0") BigDecimal enteredCr, @Size(max = 250) String description) {}
    public record RecurringInput(long ledgerId, @NotBlank @Size(max = 150) String name, @Size(max = 500) String description, @Size(max = 30) String categoryCode,
                                 @NotBlank @Size(min = 3, max = 3) String currency, boolean autoReverse, boolean isActive, @NotNull List<RecurringLineInput> lines) {}
    public record UploadError(int row, String message) {}

    public record JournalSummaryDto(long id, String number, String name, long ledgerId, long periodId, LocalDate accountingDate,
                                    String currency, String sourceCode, String categoryCode, String status, BigDecimal totalDr) {}
    public record JournalBySourceDto(long id, String number, String name, LocalDate accountingDate, String status) {}
    public record JournalLineDetailDto(long id, int lineNum, long codeCombinationId, String accountCode, BigDecimal enteredDr,
                                       BigDecimal enteredCr, BigDecimal accountedDr, BigDecimal accountedCr, String description, String reference) {}
    public record JournalDetailDto(long id, String number, String name, String description, long ledgerId, long periodId,
                                   LocalDate accountingDate, String currency, String rateType, BigDecimal rate, String sourceCode,
                                   String categoryCode, String status, Long reversedJournalId, Long reversalOfId,
                                   String reversedJournalNumber, String reversalOfNumber, boolean autoReverse, Instant postedAt,
                                   Long postedBy, String sourceModule, String sourceReference, List<JournalLineDetailDto> lines) {}

    private void scope(long ledgerId, String perm) {
        Ledger l = ledgersRepo.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        access.ensure(perm, ScopeType.LegalEntity, l.getLegalEntityId());
    }

    @GetMapping("/journals")
    @RequirePermission(GlPerm.VIEW)
    public List<JournalSummaryDto> listJournals(
            @RequestParam(required = false) Long ledgerId,
            @RequestParam(required = false) Long periodId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) Long ccid
    ) {
        List<Long> visLedgers = access.visibleLedgers(GlPerm.VIEW);
        List<Journal> rows = journals.findAll().stream()
                .filter(j -> visLedgers == null || visLedgers.contains(j.getLedgerId()))
                .filter(j -> ledgerId == null || j.getLedgerId() == ledgerId)
                .filter(j -> periodId == null || j.getPeriodId() == periodId)
                .filter(j -> status == null || j.getStatus().name().equals(status))
                .filter(j -> source == null || j.getSourceCode().equals(source))
                .filter(j -> ccid == null || linesRepo.existsByJournalIdAndCodeCombinationId(j.getId(), ccid))
                .sorted(Comparator.comparingLong(Journal::getId).reversed())
                .limit(500)
                .toList();

        List<Long> jIds = rows.stream().map(Journal::getId).toList();
        Map<Long, BigDecimal> drMap = new HashMap<>();
        if (!jIds.isEmpty()) {
            for (JournalLine l : linesRepo.findByJournalIdIn(jIds)) {
                drMap.merge(l.getJournalId(), l.getAccountedDr(), BigDecimal::add);
            }
        }
        return rows.stream()
                .map(j -> new JournalSummaryDto(
                        j.getId(), j.getNumber(), j.getName(), j.getLedgerId(), j.getPeriodId(), j.getAccountingDate(),
                        j.getCurrency(), j.getSourceCode(), j.getCategoryCode(), j.getStatus().name(), drMap.getOrDefault(j.getId(), BigDecimal.ZERO)))
                .toList();
    }

    @GetMapping("/journals/by-source")
    @RequirePermission(GlPerm.VIEW)
    public List<JournalBySourceDto> bySource(@RequestParam String module, @RequestParam String reference) {
        List<Long> vis = access.visibleLedgers(GlPerm.VIEW);
        return journals.findBySourceModuleAndSourceReferenceOrderByIdAsc(module, reference).stream()
                .filter(j -> vis == null || vis.contains(j.getLedgerId()))
                .map(j -> new JournalBySourceDto(j.getId(), j.getNumber(), j.getName(), j.getAccountingDate(), j.getStatus().name()))
                .toList();
    }

    @GetMapping("/journals/{id}")
    @RequirePermission(GlPerm.VIEW)
    public JournalDetailDto getJournal(@PathVariable long id) {
        Journal j = journals.findById(id).orElseThrow(NotFoundException::new);
        scope(j.getLedgerId(), GlPerm.VIEW);
        List<JournalLine> jLines = linesRepo.findByJournalIdOrderByLineNumAsc(id);
        List<Long> ccIds = jLines.stream().map(JournalLine::getCodeCombinationId).distinct().toList();
        Map<Long, String> codes = new HashMap<>();
        if (!ccIds.isEmpty()) combosRepo.findByIdIn(ccIds).forEach(c -> codes.put(c.getId(), c.getCode()));
        List<JournalLineDetailDto> lineDtos = jLines.stream()
                .map(l -> new JournalLineDetailDto(
                        l.getId(), l.getLineNum(), l.getCodeCombinationId(), codes.getOrDefault(l.getCodeCombinationId(), ""),
                        l.getEnteredDr(), l.getEnteredCr(), l.getAccountedDr(), l.getAccountedCr(), l.getDescription(), l.getReference()))
                .toList();
        String revNum = j.getReversedJournalId() != null ? journals.findById(j.getReversedJournalId()).map(Journal::getNumber).orElse(null) : null;
        String origNum = j.getReversalOfId() != null ? journals.findById(j.getReversalOfId()).map(Journal::getNumber).orElse(null) : null;
        return new JournalDetailDto(
                j.getId(), j.getNumber(), j.getName(), j.getDescription(), j.getLedgerId(), j.getPeriodId(), j.getAccountingDate(),
                j.getCurrency(), j.getRateType(), j.getRate(), j.getSourceCode(), j.getCategoryCode(), j.getStatus().name(),
                j.getReversedJournalId(), j.getReversalOfId(), revNum, origNum, j.isAutoReverse(), j.getPostedAt(), j.getPostedBy(),
                j.getSourceModule(), j.getSourceReference(), lineDtos);
    }

    @PostMapping("/journals")
    @RequirePermission(GlPerm.JOURNAL_ENTER)
    public ResponseEntity<Journal> createJournal(@Valid @RequestBody JournalService.JournalInput i) {
        scope(i.ledgerId(), GlPerm.JOURNAL_ENTER);
        Journal j = journalService.create(i);
        return ResponseEntity.created(URI.create("/api/gl/journals/" + j.getId())).body(j);
    }

    @PutMapping("/journals/{id}")
    @RequirePermission(GlPerm.JOURNAL_ENTER)
    public Journal updateJournal(@PathVariable long id, @Valid @RequestBody JournalService.JournalInput i) {
        scope(i.ledgerId(), GlPerm.JOURNAL_ENTER);
        return journalService.update(id, i);
    }

    @PostMapping("/journals/{id}/submit")
    @RequirePermission(GlPerm.JOURNAL_ENTER)
    public Journal submitJournal(@PathVariable long id) {
        return journalService.submit(id);
    }

    @PostMapping("/journals/{id}/post")
    @RequirePermission(GlPerm.JOURNAL_POST)
    public Journal postJournal(@PathVariable long id) {
        Journal j = journals.findById(id).orElseThrow(() -> new DomainException("Journal not found."));
        scope(j.getLedgerId(), GlPerm.JOURNAL_POST);
        return journalService.post(id);
    }

    @PostMapping("/journals/{id}/reverse")
    @RequirePermission(GlPerm.JOURNAL_ENTER)
    public Journal reverseJournal(@PathVariable long id, @Valid @RequestBody ReverseInput i) {
        if (i.post() && !access.can(GlPerm.JOURNAL_POST)) throw new ForbiddenException();
        return journalService.reverse(id, i.periodId(), i.date(), i.post());
    }

    @PostMapping("/journals/auto-reverse")
    @RequirePermission(GlPerm.JOURNAL_POST)
    public Map<String, List<Long>> autoReverse(@Valid @RequestBody AutoReverseInput i) {
        return Map.of("journalIds", journalService.autoReverse(i.periodId(), i.post()));
    }

    @PostMapping("/journals/upload")
    @RequirePermission(GlPerm.JOURNAL_ENTER)
    public ResponseEntity<?> upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.getSize() == 0 || file.getSize() > 5_000_000) {
            throw new DomainException("Upload an .xlsx file up to 5 MB.");
        }
        Workbook wb;
        try (InputStream is = file.getInputStream()) {
            wb = new XSSFWorkbook(is);
        } catch (Exception ex) {
            throw new DomainException("The file is not a valid .xlsx workbook.");
        }

        List<UploadError> errors = new ArrayList<>();
        record UploadRow(int rowNum, Ledger ledger, LocalDate date, String category, String currency, long ccid, BigDecimal dr, BigDecimal cr, String desc) {}
        List<UploadRow> rows = new ArrayList<>();

        try (wb) {
            Sheet ws = wb.getSheetAt(0);
            DataFormatter fmt = new DataFormatter();
            Row hdr = ws.getRow(0);
            Map<String, Integer> cols = new HashMap<>();
            if (hdr != null) {
                for (Cell c : hdr) {
                    String h = fmt.formatCellValue(c).trim().toLowerCase(Locale.ROOT);
                    if (!h.isEmpty()) cols.put(h, c.getColumnIndex());
                }
            }
            for (String h : List.of("ledger", "date", "category", "currency", "account code", "debit", "credit", "description")) {
                if (!cols.containsKey(h)) throw new DomainException("Missing column: " + h + ".");
            }

            List<Ledger> ledgers = ledgersRepo.findAllByOrderByIdAsc();
            Map<String, Optional<Long>> acctCache = new HashMap<>();
            int lastRow = Math.min(ws.getLastRowNum(), MAX_UPLOAD_ROWS);
            for (int n = 1; n <= lastRow; n++) {
                Row r = ws.getRow(n);
                if (r == null || isRowBlank(r, fmt)) continue;
                int excelRow = n + 1;
                String ledgerName = cellStr(r, cols.get("ledger"), fmt);
                Ledger ledger = ledgers.stream().filter(l -> l.getName().equalsIgnoreCase(ledgerName)).findFirst().orElse(null);
                if (ledger == null) {
                    errors.add(new UploadError(excelRow, "Unknown ledger '" + ledgerName + "'."));
                    continue;
                }
                LocalDate dt = parseDateCell(r.getCell(cols.get("date")), fmt);
                if (dt == null) {
                    errors.add(new UploadError(excelRow, "Invalid date."));
                    continue;
                }
                BigDecimal dr = parseNumCell(r.getCell(cols.get("debit")), fmt);
                BigDecimal cr = parseNumCell(r.getCell(cols.get("credit")), fmt);
                if (dr == null || cr == null) {
                    errors.add(new UploadError(excelRow, "Debit and credit must be numbers."));
                    continue;
                }
                String code = cellStr(r, cols.get("account code"), fmt);
                String ck = ledger.getId() + ":" + code;
                Optional<Long> ccidOpt = acctCache.get(ck);
                if (ccidOpt == null) {
                    ccidOpt = ledger.getCoaId() == null ? Optional.empty()
                            : combosRepo.findByCoaIdAndCode(ledger.getCoaId(), code).map(CodeCombination::getId);
                    if (ccidOpt.isEmpty()) {
                        try {
                            if (ledger.getCoaId() == null) throw new DomainException("The ledger has no chart of accounts.");
                            ccidOpt = Optional.of(coaService.getOrCreateCombination(ledger.getCoaId(), code).getId());
                        } catch (DomainException ex) {
                            acctCache.put(ck, Optional.empty());
                            errors.add(new UploadError(excelRow, "Account '" + code + "': " + ex.getMessage()));
                            continue;
                        }
                    }
                    acctCache.put(ck, ccidOpt);
                }
                if (ccidOpt.isEmpty()) {
                    errors.add(new UploadError(excelRow, "Account '" + code + "' is not valid."));
                    continue;
                }
                String cur = cellStr(r, cols.get("currency"), fmt);
                rows.add(new UploadRow(excelRow, ledger, dt,
                        cellStr(r, cols.get("category"), fmt).toUpperCase(Locale.ROOT),
                        cur.isEmpty() ? ledger.getCurrency() : cur.toUpperCase(Locale.ROOT),
                        ccidOpt.get(), dr, cr, cellStr(r, cols.get("description"), fmt)));
            }
            if (ws.getLastRowNum() > MAX_UPLOAD_ROWS) {
                errors.add(new UploadError(MAX_UPLOAD_ROWS + 2, "Too many rows (maximum " + MAX_UPLOAD_ROWS + ")."));
            }
            if (rows.isEmpty() && errors.isEmpty()) errors.add(new UploadError(0, "The file has no data rows."));

            Set<String> validCategories = new HashSet<>();
            categoriesRepo.findAllByOrderByCodeAsc().forEach(c -> validCategories.add(c.getCode()));
            Map<String, List<UploadRow>> grouped = new LinkedHashMap<>();
            for (UploadRow row : rows) {
                grouped.computeIfAbsent(row.ledger().getId() + "|" + row.date() + "|" + row.category(), k -> new ArrayList<>()).add(row);
            }

            List<JournalService.PreparedJournal> prepared = new ArrayList<>();
            for (List<UploadRow> grp : grouped.values()) {
                UploadRow first = grp.get(0);
                try {
                    scope(first.ledger().getId(), GlPerm.JOURNAL_ENTER);
                    if (!first.category().isEmpty() && !validCategories.contains(first.category())) {
                        throw new DomainException("Unknown category '" + first.category() + "'.");
                    }
                    if (grp.stream().map(UploadRow::currency).distinct().count() > 1) {
                        throw new DomainException("One journal cannot mix currencies.");
                    }
                    AccountingPeriod period = periodsRepo.findByCalendar(first.ledger().getCalendarId(), null).stream()
                            .filter(p -> !p.isAdjustment() && !p.getStartDate().isAfter(first.date()) && !p.getEndDate().isBefore(first.date()))
                            .findFirst()
                            .orElseThrow(() -> new DomainException("No accounting period covers " + first.date() + "."));
                    prepared.add(journalService.prepare(new JournalService.JournalInput(
                            first.ledger().getId(),
                            "Upload " + first.category() + " " + first.date(),
                            file.getOriginalFilename(),
                            JournalSources.SPREADSHEET,
                            first.category().isEmpty() ? null : first.category(),
                            period.getId(),
                            first.date(),
                            first.currency(),
                            null, null, false,
                            grp.stream().map(x -> new JournalService.JournalLineInput(x.ccid(), x.dr(), x.cr(), x.desc())).toList())));
                } catch (DomainException ex) {
                    errors.add(new UploadError(first.rowNum(), "Journal starting at this row: " + ex.getMessage()));
                }
            }
            if (!errors.isEmpty()) {
                errors.sort(Comparator.comparingInt(UploadError::row));
                return ResponseEntity.badRequest().body(Map.of("title", "Upload rejected; nothing was imported.", "errors", errors));
            }
            journalService.saveAll(prepared);
            List<Map<String, Object>> created = prepared.stream()
                    .map(p -> Map.<String, Object>of("id", p.journal().getId(), "number", p.journal().getNumber()))
                    .toList();
            return ResponseEntity.ok(Map.of("created", created));
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Upload failed", e);
        }
    }

    @GetMapping("/journal-categories")
    @RequirePermission(GlPerm.VIEW)
    public List<JournalCategory> listCategories() {
        return categoriesRepo.findAllByOrderByCodeAsc();
    }

    @PostMapping("/journal-categories")
    @RequirePermission(GlPerm.COA_MANAGE)
    public ResponseEntity<JournalCategory> createCategory(@Valid @RequestBody CategoryInput i) {
        JournalCategory c = new JournalCategory();
        c.setCode(i.code().toUpperCase(Locale.ROOT));
        c.setName(i.name());
        categoriesRepo.save(c);
        return ResponseEntity.created(URI.create("/api/gl/journal-categories/" + c.getId())).body(c);
    }

    @GetMapping("/journal-sources")
    @RequirePermission(GlPerm.VIEW)
    public List<Map<String, String>> listSources() {
        List<JournalSource> extra = sourcesRepo.findAll();
        List<Map<String, String>> out = new ArrayList<>();
        for (String code : JournalSources.ALL) {
            String name = extra.stream().filter(e -> e.getCode().equals(code)).map(JournalSource::getName).findFirst().orElse(code);
            out.add(Map.of("code", code, "name", name));
        }
        for (JournalSource e : extra) {
            if (!JournalSources.ALL.contains(e.getCode())) {
                out.add(Map.of("code", e.getCode(), "name", e.getName()));
            }
        }
        return out;
    }

    @GetMapping("/recurring")
    @RequirePermission(GlPerm.JOURNAL_ENTER)
    public List<RecurringJournal> listRecurring() {
        List<Long> vis = access.visibleLedgers(GlPerm.JOURNAL_ENTER);
        return recurringRepo.findAll().stream()
                .filter(r -> vis == null || vis.contains(r.getLedgerId()))
                .sorted(Comparator.comparingLong(RecurringJournal::getId))
                .toList();
    }

    @GetMapping("/recurring/{id}")
    @RequirePermission(GlPerm.JOURNAL_ENTER)
    public Map<String, Object> getRecurring(@PathVariable long id) {
        RecurringJournal r = recurringRepo.findById(id).orElseThrow(NotFoundException::new);
        List<RecurringJournalLine> rLines = recurringLinesRepo.findByRecurringJournalIdOrderByLineNumAsc(id);
        List<Long> ccIds = rLines.stream().map(RecurringJournalLine::getCodeCombinationId).distinct().toList();
        Map<Long, String> codes = new HashMap<>();
        if (!ccIds.isEmpty()) combosRepo.findByIdIn(ccIds).forEach(c -> codes.put(c.getId(), c.getCode()));
        List<Map<String, Object>> lineDtos = rLines.stream().map(l -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("lineNum", l.getLineNum());
            m.put("codeCombinationId", l.getCodeCombinationId());
            m.put("accountCode", codes.getOrDefault(l.getCodeCombinationId(), ""));
            m.put("enteredDr", l.getEnteredDr());
            m.put("enteredCr", l.getEnteredCr());
            m.put("description", l.getDescription());
            return m;
        }).toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", r.getId());
        out.put("ledgerId", r.getLedgerId());
        out.put("name", r.getName());
        out.put("description", r.getDescription());
        out.put("categoryCode", r.getCategoryCode());
        out.put("currency", r.getCurrency());
        out.put("schedule", r.getSchedule());
        out.put("autoReverse", r.isAutoReverse());
        out.put("isActive", r.isActive());
        out.put("lastGeneratedPeriodId", r.getLastGeneratedPeriodId());
        out.put("lines", lineDtos);
        return out;
    }

    @PostMapping("/recurring")
    @RequirePermission(GlPerm.JOURNAL_ENTER)
    @Transactional
    public ResponseEntity<RecurringJournal> createRecurring(@Valid @RequestBody RecurringInput i) {
        checkRecurring(i);
        RecurringJournal r = new RecurringJournal();
        applyRecurring(r, i, true);
        return ResponseEntity.created(URI.create("/api/gl/recurring/" + r.getId())).body(r);
    }

    @PutMapping("/recurring/{id}")
    @RequirePermission(GlPerm.JOURNAL_ENTER)
    @Transactional
    public RecurringJournal updateRecurring(@PathVariable long id, @Valid @RequestBody RecurringInput i) {
        checkRecurring(i);
        RecurringJournal r = recurringRepo.findById(id).orElseThrow(NotFoundException::new);
        return applyRecurring(r, i, false);
    }

    @PostMapping("/recurring/{id}/generate")
    @RequirePermission(GlPerm.JOURNAL_ENTER)
    public Journal generateRecurring(@PathVariable long id, @Valid @RequestBody GenerateInput i) {
        return journalService.generateRecurring(id, i.periodId(), i.date());
    }

    private static void checkRecurring(RecurringInput i) {
        if (i.lines().size() < 2) throw new DomainException("A journal needs at least two lines.");
        BigDecimal drSum = BigDecimal.ZERO, crSum = BigDecimal.ZERO;
        for (RecurringLineInput l : i.lines()) {
            boolean hasDr = l.enteredDr().compareTo(BigDecimal.ZERO) > 0;
            boolean hasCr = l.enteredCr().compareTo(BigDecimal.ZERO) > 0;
            if (hasDr == hasCr) throw new DomainException("Each line must have exactly one of debit or credit greater than zero.");
            drSum = drSum.add(l.enteredDr());
            crSum = crSum.add(l.enteredCr());
        }
        if (drSum.compareTo(crSum) != 0) throw new DomainException("Journal is not balanced: entered debits must equal entered credits.");
    }

    private RecurringJournal applyRecurring(RecurringJournal r, RecurringInput i, boolean isNew) {
        r.setLedgerId(i.ledgerId());
        r.setName(i.name());
        r.setDescription(i.description());
        r.setCategoryCode(i.categoryCode());
        r.setCurrency(i.currency().toUpperCase(Locale.ROOT));
        r.setAutoReverse(i.autoReverse());
        r.setActive(i.isActive());
        recurringRepo.saveAndFlush(r);
        if (!isNew) {
            recurringLinesRepo.deleteByRecurringJournalId(r.getId());
            recurringLinesRepo.flush();
        }
        List<RecurringJournalLine> toSave = new ArrayList<>();
        for (int n = 0; n < i.lines().size(); n++) {
            RecurringLineInput l = i.lines().get(n);
            RecurringJournalLine rl = new RecurringJournalLine();
            rl.setRecurringJournalId(r.getId());
            rl.setLineNum(n + 1);
            rl.setCodeCombinationId(l.codeCombinationId());
            rl.setEnteredDr(l.enteredDr());
            rl.setEnteredCr(l.enteredCr());
            rl.setDescription(l.description());
            toSave.add(rl);
        }
        recurringLinesRepo.saveAll(toSave);
        return r;
    }

    private static boolean isRowBlank(Row r, DataFormatter fmt) {
        for (Cell c : r) {
            if (!fmt.formatCellValue(c).trim().isEmpty()) return false;
        }
        return true;
    }

    private static String cellStr(Row r, Integer idx, DataFormatter fmt) {
        if (idx == null) return "";
        Cell c = r.getCell(idx);
        return c == null ? "" : fmt.formatCellValue(c).trim();
    }

    private static LocalDate parseDateCell(Cell c, DataFormatter fmt) {
        if (c == null) return null;
        if (c.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            return c.getLocalDateTimeCellValue().toLocalDate();
        }
        String s = fmt.formatCellValue(c).trim();
        if (s.isEmpty()) return null;
        try {
            return LocalDate.parse(s.length() > 10 ? s.substring(0, 10) : s);
        } catch (Exception e) {
            return null;
        }
    }

    private static BigDecimal parseNumCell(Cell c, DataFormatter fmt) {
        if (c == null || c.getCellType() == CellType.BLANK) return BigDecimal.ZERO;
        if (c.getCellType() == CellType.NUMERIC) return BigDecimal.valueOf(c.getNumericCellValue());
        String s = fmt.formatCellValue(c).trim();
        if (s.isEmpty()) return BigDecimal.ZERO;
        try {
            return new BigDecimal(s.replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
