package com.erp.api.modules.gl;

import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.workflow.WorkflowService;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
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
@RequestMapping("/api/gl/budgets")
public class GlBudgetController {
    private final BudgetVersionRepository versions;
    private final BudgetControlRepository controls;
    private final BudgetEntryRepository entriesRepo;
    private final BudgetTransferRepository transfers;
    private final EncumbranceEntryRepository encRepo;
    private final LedgerRepository ledgers;
    private final AccountingPeriodRepository periods;
    private final CodeCombinationRepository combos;
    private final GlBalanceRepository balances;
    private final BudgetEntryService entryService;
    private final FundsCheckService funds;
    private final AccessService access;
    private final WorkflowService wf;

    public GlBudgetController(
            BudgetVersionRepository versions,
            BudgetControlRepository controls,
            BudgetEntryRepository entriesRepo,
            BudgetTransferRepository transfers,
            EncumbranceEntryRepository encRepo,
            LedgerRepository ledgers,
            AccountingPeriodRepository periods,
            CodeCombinationRepository combos,
            GlBalanceRepository balances,
            BudgetEntryService entryService,
            FundsCheckService funds,
            AccessService access,
            WorkflowService wf
    ) {
        this.versions = versions;
        this.controls = controls;
        this.entriesRepo = entriesRepo;
        this.transfers = transfers;
        this.encRepo = encRepo;
        this.ledgers = ledgers;
        this.periods = periods;
        this.combos = combos;
        this.balances = balances;
        this.entryService = entryService;
        this.funds = funds;
        this.access = access;
        this.wf = wf;
    }

    public record BudgetVersionInput(long ledgerId, @NotBlank @Size(max = 100) String name, @Min(2000) @Max(2100) int fiscalYear, boolean isCurrent) {}
    public record BudgetControlInput(long ledgerId, long budgetVersionId, @Size(max = 200) String codePrefix, Long codeCombinationId,
                                     @Size(max = 30) String costCenterValue, @NotNull BudgetControlType controlType, @NotNull BudgetTimeBasis timeBasis) {}
    public record BudgetEntriesInput(@NotNull List<BudgetEntryService.EntryItem> entries) {}
    public record FundsLineInput(long ccid, BigDecimal amount) {}
    public record FundsCheckInput(long ledgerId, @NotNull LocalDate date, @NotNull List<FundsLineInput> lines) {}
    public record BudgetTransferInput(long ledgerId, long budgetVersionId, long fromCodeCombinationId, long toCodeCombinationId, long periodId,
                                      @NotNull @DecimalMin("0.01") BigDecimal amount, @NotBlank @Size(max = 300) String reason) {}

    private void ledgerScope(long ledgerId) {
        Ledger l = ledgers.findById(ledgerId).orElseThrow(() -> new DomainException("Ledger not found."));
        access.ensure(GlPerm.VIEW, ScopeType.LegalEntity, l.getLegalEntityId());
    }

    @GetMapping("/versions")
    @RequirePermission(GlPerm.VIEW)
    public List<BudgetVersion> listVersions(@RequestParam(required = false) Long ledgerId) {
        List<Long> vis = access.visibleLedgers(GlPerm.VIEW);
        return versions.findAllByOrderByFiscalYearDescNameAsc().stream()
                .filter(v -> (ledgerId == null || v.getLedgerId() == ledgerId) && (vis == null || vis.contains(v.getLedgerId())))
                .toList();
    }

    @PostMapping("/versions")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    @Transactional
    public ResponseEntity<BudgetVersion> createVersion(@Valid @RequestBody BudgetVersionInput i) {
        if (!ledgers.existsById(i.ledgerId())) throw new DomainException("Ledger not found.");
        BudgetVersion v = new BudgetVersion();
        v.setLedgerId(i.ledgerId());
        v.setName(i.name());
        v.setFiscalYear(i.fiscalYear());
        if (i.isCurrent()) clearCurrent(v);
        v.setCurrent(i.isCurrent());
        versions.save(v);
        return ResponseEntity.created(URI.create("/api/gl/budgets/versions/" + v.getId())).body(v);
    }

    @PutMapping("/versions/{id}")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    @Transactional
    public BudgetVersion updateVersion(@PathVariable long id, @Valid @RequestBody BudgetVersionInput i) {
        BudgetVersion v = versions.findById(id).orElseThrow(NotFoundException::new);
        if (v.getLedgerId() != i.ledgerId() || v.getFiscalYear() != i.fiscalYear()) {
            throw new DomainException("Ledger and fiscal year cannot be changed.");
        }
        if (i.isCurrent() && !v.isCurrent()) clearCurrent(v);
        v.setName(i.name());
        v.setCurrent(i.isCurrent());
        return versions.save(v);
    }

    @PostMapping("/versions/{id}/freeze")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    public BudgetVersion freezeVersion(@PathVariable long id) {
        BudgetVersion v = versions.findById(id).orElseThrow(NotFoundException::new);
        v.setStatus(BudgetStatus.Frozen);
        return versions.save(v);
    }

    @DeleteMapping("/versions/{id}")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    public ResponseEntity<Void> deleteVersion(@PathVariable long id) {
        BudgetVersion v = versions.findById(id).orElseThrow(NotFoundException::new);
        if (entriesRepo.existsByVersionId(id) || controls.existsByBudgetVersionId(id) || transfers.existsByBudgetVersionId(id)) {
            throw new DomainException("This version has entries, controls or transfers and cannot be deleted.");
        }
        versions.delete(v);
        return ResponseEntity.noContent().build();
    }

    private void clearCurrent(BudgetVersion v) {
        List<BudgetVersion> cur = versions.findByLedgerIdAndFiscalYearAndIsCurrentTrue(v.getLedgerId(), v.getFiscalYear());
        for (BudgetVersion x : cur) {
            if (!Objects.equals(x.getId(), v.getId())) x.setCurrent(false);
        }
        versions.saveAll(cur);
    }

    @GetMapping("/controls")
    @RequirePermission(GlPerm.VIEW)
    public List<BudgetControl> listControls(@RequestParam(required = false) Long ledgerId) {
        List<Long> vis = access.visibleLedgers(GlPerm.VIEW);
        return controls.findAll().stream()
                .filter(c -> (ledgerId == null || c.getLedgerId() == ledgerId) && (vis == null || vis.contains(c.getLedgerId())))
                .sorted(Comparator.comparingLong(BudgetControl::getId))
                .toList();
    }

    @PostMapping("/controls")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    public ResponseEntity<BudgetControl> createControl(@Valid @RequestBody BudgetControlInput i) {
        BudgetControl c = new BudgetControl();
        applyControl(i, c);
        controls.save(c);
        return ResponseEntity.created(URI.create("/api/gl/budgets/controls/" + c.getId())).body(c);
    }

    @PutMapping("/controls/{id}")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    public BudgetControl updateControl(@PathVariable long id, @Valid @RequestBody BudgetControlInput i) {
        BudgetControl c = controls.findById(id).orElseThrow(NotFoundException::new);
        applyControl(i, c);
        return controls.save(c);
    }

    @DeleteMapping("/controls/{id}")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    public ResponseEntity<Void> deleteControl(@PathVariable long id) {
        BudgetControl c = controls.findById(id).orElseThrow(NotFoundException::new);
        controls.delete(c);
        return ResponseEntity.noContent().build();
    }

    private void applyControl(BudgetControlInput i, BudgetControl c) {
        if ((i.codePrefix() == null || i.codePrefix().isBlank())
                && i.codeCombinationId() == null
                && (i.costCenterValue() == null || i.costCenterValue().isBlank())) {
            throw new DomainException("Give an account prefix, a specific account or a cost-centre value.");
        }
        BudgetVersion v = versions.findById(i.budgetVersionId()).orElse(null);
        if (v == null || v.getLedgerId() != i.ledgerId()) throw new DomainException("Budget version not found for this ledger.");
        c.setLedgerId(i.ledgerId());
        c.setBudgetVersionId(i.budgetVersionId());
        c.setCodePrefix(i.codePrefix() == null || i.codePrefix().isBlank() ? null : i.codePrefix().trim());
        c.setCodeCombinationId(i.codeCombinationId());
        c.setCostCenterValue(i.costCenterValue() == null || i.costCenterValue().isBlank() ? null : i.costCenterValue().trim());
        c.setControlType(i.controlType());
        c.setTimeBasis(i.timeBasis());
    }

    @PostMapping("/{versionId}/entries")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    public Map<String, Integer> addEntries(@PathVariable long versionId, @Valid @RequestBody BudgetEntriesInput i) {
        return Map.of("saved", entryService.addEntries(versionId, i.entries()));
    }

    @GetMapping("/{versionId}/grid")
    @RequirePermission(GlPerm.VIEW)
    public Map<String, Object> grid(@PathVariable long versionId) {
        BudgetVersion v = versions.findById(versionId).orElseThrow(NotFoundException::new);
        ledgerScope(v.getLedgerId());
        Ledger l = ledgers.findById(v.getLedgerId()).orElseThrow();
        List<Map<String, Object>> periodDtos = periods.findByCalendar(l.getCalendarId(), v.getFiscalYear()).stream()
                .map(p -> Map.<String, Object>of("id", p.getId(), "name", p.getName(), "periodNum", p.getPeriodNum()))
                .toList();

        List<GlBalance> bRows = balances.findByLedgerIdAndBalanceTypeAndBudgetVersionId(v.getLedgerId(), BalanceType.Budget, versionId);
        Map<Long, Map<Long, BigDecimal>> byAcct = new HashMap<>();
        for (GlBalance b : bRows) {
            byAcct.computeIfAbsent(b.getCodeCombinationId(), k -> new HashMap<>())
                    .merge(b.getPeriodId(), b.getPeriodDr().subtract(b.getPeriodCr()), BigDecimal::add);
        }
        Map<Long, String> codes = new HashMap<>();
        if (!byAcct.isEmpty()) combos.findByIdIn(byAcct.keySet()).forEach(c -> codes.put(c.getId(), c.getCode()));

        List<Map<String, Object>> gridRows = byAcct.entrySet().stream()
                .sorted(Comparator.comparing(e -> codes.getOrDefault(e.getKey(), "")))
                .map(e -> {
                    List<BigDecimal> amts = periodDtos.stream()
                            .map(p -> e.getValue().getOrDefault((Long) p.get("id"), BigDecimal.ZERO))
                            .toList();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("codeCombinationId", e.getKey());
                    m.put("code", codes.getOrDefault(e.getKey(), ""));
                    m.put("amounts", amts);
                    return m;
                })
                .toList();
        return Map.of("version", v, "periods", periodDtos, "rows", gridRows);
    }

    @GetMapping("/accounts")
    @RequirePermission(GlPerm.VIEW)
    public List<Map<String, Object>> accounts(@RequestParam long ledgerId, @RequestParam(required = false) String q) {
        Long coaId = ledgers.findById(ledgerId).map(Ledger::getCoaId).orElse(null);
        if (coaId == null) return List.of();
        return combos.findByCoaIdAndAllowBudgetingTrueAndIsEnabledTrueOrderByCodeAsc(coaId).stream()
                .filter(c -> q == null || q.isBlank() || c.getCode().startsWith(q))
                .limit(30)
                .map(c -> Map.<String, Object>of("id", c.getId(), "code", c.getCode()))
                .toList();
    }

    @PostMapping("/{versionId}/upload")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    public ResponseEntity<?> upload(@RequestParam("file") MultipartFile file, @PathVariable long versionId) {
        BudgetVersion v = versions.findById(versionId).orElse(null);
        if (v == null) return ResponseEntity.notFound().build();
        if (v.getStatus() == BudgetStatus.Frozen) throw new DomainException("Budget version is frozen.");
        if (file == null || file.getSize() == 0 || file.getSize() > 5_000_000) throw new DomainException("Upload an .xlsx file under 5 MB.");

        Ledger ledger = ledgers.findById(v.getLedgerId()).orElseThrow();
        Map<String, CodeCombination> ccMap = new HashMap<>();
        if (ledger.getCoaId() != null) combos.findByCoaIdOrderByCodeAsc(ledger.getCoaId()).forEach(c -> ccMap.put(c.getCode(), c));
        Map<String, AccountingPeriod> pMap = new HashMap<>();
        periods.findByCalendar(ledger.getCalendarId(), v.getFiscalYear()).forEach(p -> pMap.put(p.getName(), p));

        List<String> errors = new ArrayList<>();
        Map<String, BigDecimal> cells = new LinkedHashMap<>();
        Map<String, long[]> keys = new HashMap<>();

        try (InputStream is = file.getInputStream(); Workbook wb = new XSSFWorkbook(is)) {
            Sheet ws = wb.getSheetAt(0);
            DataFormatter fmt = new DataFormatter();
            for (int rIdx = 1; rIdx <= ws.getLastRowNum(); rIdx++) {
                Row row = ws.getRow(rIdx);
                if (row == null) continue;
                int n = rIdx + 1;
                String code = row.getCell(0) == null ? "" : fmt.formatCellValue(row.getCell(0)).trim();
                String pname = row.getCell(1) == null ? "" : fmt.formatCellValue(row.getCell(1)).trim();
                if (code.isEmpty() && pname.isEmpty()) continue;

                boolean rowErr = false;
                CodeCombination cc = ccMap.get(code);
                if (cc == null) { errors.add("Row " + n + ": unknown account '" + code + "'."); rowErr = true; }
                else if (!cc.isAllowBudgeting() || !cc.isEnabled()) { errors.add("Row " + n + ": account '" + code + "' does not allow budgeting."); rowErr = true; }

                AccountingPeriod p = pMap.get(pname);
                if (p == null) { errors.add("Row " + n + ": unknown period '" + pname + "' for fiscal year " + v.getFiscalYear() + "."); rowErr = true; }

                BigDecimal amount = null;
                Cell amtCell = row.getCell(2);
                if (amtCell != null) {
                    try {
                        if (amtCell.getCellType() == CellType.NUMERIC) amount = BigDecimal.valueOf(amtCell.getNumericCellValue());
                        else amount = new BigDecimal(fmt.formatCellValue(amtCell).trim().replace(",", ""));
                    } catch (Exception ignored) {}
                }
                if (amount == null) { errors.add("Row " + n + ": amount is not a number."); rowErr = true; }
                if (rowErr) continue;

                String ck = cc.getId() + ":" + p.getId();
                if (cells.containsKey(ck)) errors.add("Row " + n + ": duplicate account and period.");
                else {
                    cells.put(ck, amount);
                    keys.put(ck, new long[]{cc.getId(), p.getId()});
                }
            }
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            throw new DomainException("The file is not a readable .xlsx workbook.");
        }

        if (errors.isEmpty() && cells.isEmpty()) errors.add("The file has no data rows.");
        if (!errors.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("title", "One or more validation errors occurred.", "errors", Map.of("rows", errors.stream().limit(100).toList())));
        }

        Map<String, BigDecimal> cur = new HashMap<>();
        for (GlBalance b : balances.findByLedgerIdAndBalanceTypeAndBudgetVersionId(v.getLedgerId(), BalanceType.Budget, versionId)) {
            cur.merge(b.getCodeCombinationId() + ":" + b.getPeriodId(), b.getPeriodDr().subtract(b.getPeriodCr()), BigDecimal::add);
        }
        List<BudgetEntryService.EntryItem> items = cells.entrySet().stream()
                .map(e -> {
                    long[] ids = keys.get(e.getKey());
                    BigDecimal delta = e.getValue().subtract(cur.getOrDefault(e.getKey(), BigDecimal.ZERO));
                    return new BudgetEntryService.EntryItem(ids[0], ids[1], delta, "Excel upload");
                })
                .toList();
        return ResponseEntity.ok(Map.of("saved", entryService.addEntries(versionId, items)));
    }

    @PostMapping("/funds-check")
    @RequirePermission(GlPerm.VIEW)
    public FundsCheckService.FundsResult fundsCheck(@Valid @RequestBody FundsCheckInput i) {
        List<Map.Entry<Long, BigDecimal>> lines = i.lines().stream()
                .map(l -> Map.entry(l.ccid(), l.amount() == null ? BigDecimal.ZERO : l.amount()))
                .toList();
        return funds.check(i.ledgerId(), i.date(), lines);
    }

    @GetMapping("/funds-available")
    @RequirePermission(GlPerm.VIEW)
    public FundsCheckService.FundsLine fundsAvailable(
            @RequestParam long ledgerId,
            @RequestParam(required = false) Long ccid,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) LocalDate date
    ) {
        ledgerScope(ledgerId);
        long resolved;
        if (ccid != null) {
            resolved = ccid;
        } else {
            Long coaId = ledgers.findById(ledgerId).map(Ledger::getCoaId).orElse(null);
            resolved = combos.findByCoaIdAndCode(coaId == null ? 0 : coaId, code)
                    .map(CodeCombination::getId)
                    .orElseThrow(() -> new DomainException("Account not found."));
        }
        return funds.check(ledgerId, date != null ? date : LocalDate.now(), List.of(Map.entry(resolved, BigDecimal.ZERO))).lines().get(0);
    }

    @GetMapping("/encumbrances")
    @RequirePermission(GlPerm.VIEW)
    public List<Map<String, Object>> encumbrances(@RequestParam String documentType, @RequestParam long documentId) {
        List<EncumbranceEntry> list = encRepo.findByDocumentTypeAndDocumentIdOrderByIdAsc(documentType, documentId);
        Set<Long> ccIds = new HashSet<>();
        list.forEach(e -> ccIds.add(e.getCodeCombinationId()));
        Map<Long, String> codes = new HashMap<>();
        if (!ccIds.isEmpty()) combos.findByIdIn(ccIds).forEach(c -> codes.put(c.getId(), c.getCode()));
        return list.stream().map(e -> Map.<String, Object>of(
                "id", e.getId(), "lineRef", e.getLineRef(), "codeCombinationId", e.getCodeCombinationId(),
                "accountCode", codes.getOrDefault(e.getCodeCombinationId(), ""),
                "periodId", e.getPeriodId(), "amount", e.getAmount(),
                "entryType", e.getEntryType().name(), "createdAt", e.getCreatedAt() == null ? Instant.now() : e.getCreatedAt()
        )).toList();
    }

    @GetMapping("/transfers")
    @RequirePermission(GlPerm.VIEW)
    public List<Map<String, Object>> listTransfers(@RequestParam(required = false) Long ledgerId) {
        List<Long> vis = access.visibleLedgers(GlPerm.VIEW);
        List<BudgetTransfer> rows = transfers.findAllByOrderByIdDesc().stream()
                .filter(t -> (ledgerId == null || t.getLedgerId() == ledgerId) && (vis == null || vis.contains(t.getLedgerId())))
                .toList();
        Map<Long, String> codes = new HashMap<>();
        combos.findAll().forEach(c -> codes.put(c.getId(), c.getCode()));
        Map<Long, String> pNames = new HashMap<>();
        periods.findAll().forEach(p -> pNames.put(p.getId(), p.getName()));

        return rows.stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("ledgerId", t.getLedgerId());
            m.put("budgetVersionId", t.getBudgetVersionId());
            m.put("fromCode", codes.getOrDefault(t.getFromCodeCombinationId(), ""));
            m.put("toCode", codes.getOrDefault(t.getToCodeCombinationId(), ""));
            m.put("periodName", pNames.getOrDefault(t.getPeriodId(), ""));
            m.put("amount", t.getAmount());
            m.put("reason", t.getReason());
            m.put("status", t.getStatus().name());
            m.put("outcome", t.getOutcome());
            return m;
        }).toList();
    }

    @PostMapping("/transfers")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    public ResponseEntity<BudgetTransfer> createTransfer(@Valid @RequestBody BudgetTransferInput i) {
        BudgetVersion v = versions.findById(i.budgetVersionId()).orElse(null);
        if (v == null || v.getLedgerId() != i.ledgerId()) throw new DomainException("Budget version not found for this ledger.");
        if (v.getStatus() == BudgetStatus.Frozen) throw new DomainException("Budget version is frozen.");
        if (i.fromCodeCombinationId() == i.toCodeCombinationId()) throw new DomainException("Choose two different accounts.");
        List<CodeCombination> ccs = combos.findByIdIn(List.of(i.fromCodeCombinationId(), i.toCodeCombinationId())).stream()
                .filter(c -> c.isAllowBudgeting() && c.isEnabled()).toList();
        if (ccs.size() != 2) throw new DomainException("Both accounts must exist and allow budgeting.");
        Ledger ledger = ledgers.findById(i.ledgerId()).orElseThrow();
        AccountingPeriod p = periods.findById(i.periodId()).orElse(null);
        if (p == null || p.getCalendarId() != ledger.getCalendarId() || p.getFiscalYear() != v.getFiscalYear()) {
            throw new DomainException("Period is not in the version's fiscal year.");
        }
        BudgetTransfer t = new BudgetTransfer();
        t.setLedgerId(i.ledgerId());
        t.setBudgetVersionId(i.budgetVersionId());
        t.setFromCodeCombinationId(i.fromCodeCombinationId());
        t.setToCodeCombinationId(i.toCodeCombinationId());
        t.setPeriodId(i.periodId());
        t.setAmount(i.amount());
        t.setReason(i.reason());
        transfers.save(t);
        return ResponseEntity.created(URI.create("/api/gl/budgets/transfers/" + t.getId())).body(t);
    }

    @PostMapping("/transfers/{id}/submit")
    @RequirePermission(GlPerm.BUDGET_MANAGE)
    @Transactional
    public BudgetTransfer submitTransfer(@PathVariable long id) {
        BudgetTransfer t = transfers.findById(id).orElseThrow(NotFoundException::new);
        if (t.getStatus() != BudgetTransferStatus.Draft) throw new DomainException("Only draft transfers can be submitted.");
        t.setStatus(BudgetTransferStatus.Pending);
        transfers.save(t);
        wf.submit(BudgetTransferListener.DOC_TYPE, t.getId(), t.getAmount(), null, false, null);
        return transfers.findById(id).orElse(t);
    }
}
