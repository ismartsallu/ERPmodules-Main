package com.erp.api.modules.cm;

import com.erp.api.modules.gl.CodeCombination;
import com.erp.api.modules.gl.CodeCombinationRepository;
import com.erp.api.modules.org.LedgerRepository;
import com.erp.api.modules.org.Ledger;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/cm")
public class CmController {
    private final BankRepository banks;
    private final BankAccountRepository bankAccts;
    private final BankStatementRepository statements;
    private final BankStatementLineRepository stmtLines;
    private final LedgerRepository ledgers;
    private final CodeCombinationRepository combos;
    private final AccessService access;
    private final CmService svc;
    private final ReconciliationService recon;

    public CmController(
            BankRepository banks,
            BankAccountRepository bankAccts,
            BankStatementRepository statements,
            BankStatementLineRepository stmtLines,
            LedgerRepository ledgers,
            CodeCombinationRepository combos,
            AccessService access,
            CmService svc,
            ReconciliationService recon
    ) {
        this.banks = banks;
        this.bankAccts = bankAccts;
        this.statements = statements;
        this.stmtLines = stmtLines;
        this.ledgers = ledgers;
        this.combos = combos;
        this.access = access;
        this.svc = svc;
        this.recon = recon;
    }

    public record StatementCreateInput(long bankAccountId, String statementNumber, LocalDate statementDate,
                                       BigDecimal openingBalance, BigDecimal closingBalance,
                                       List<StatementFileHelper.StatementLineInput> lines) {}

    public record ReconcileInput(String sourceType, long sourceId) {}
    public record ExternalInput(long offsetAccountId, String description) {}

    @GetMapping("/banks")
    @RequirePermission(CmPerm.VIEW)
    public List<Bank> listBanks() {
        return banks.findAllByOrderByCodeAsc();
    }

    @PostMapping("/banks")
    @RequirePermission(CmPerm.MANAGE)
    public ResponseEntity<Bank> createBank(@RequestBody CmService.BankInput i) {
        Bank b = svc.saveBank(null, i);
        return ResponseEntity.created(URI.create("/api/cm/banks/" + b.getId())).body(b);
    }

    @PutMapping("/banks/{id}")
    @RequirePermission(CmPerm.MANAGE)
    public Bank updateBank(@PathVariable long id, @RequestBody CmService.BankInput i) {
        return svc.saveBank(id, i);
    }

    @GetMapping("/bank-accounts")
    @RequirePermission(CmPerm.VIEW)
    public List<Map<String, Object>> listAccounts(@RequestParam(required = false) Long legalEntityId) {
        List<BankAccount> rows;
        if (legalEntityId != null) {
            access.ensure(CmPerm.VIEW, ScopeType.LegalEntity, legalEntityId);
            rows = bankAccts.findByLegalEntityIdOrderByNameAsc(legalEntityId);
        } else {
            List<Long> visible = access.visibleLegalEntities(CmPerm.VIEW);
            rows = bankAccts.findAll().stream()
                    .filter(a -> visible == null || visible.contains(a.getLegalEntityId()))
                    .sorted(Comparator.comparing(BankAccount::getName))
                    .toList();
        }
        return svc.accountViews(rows);
    }

    @PostMapping("/bank-accounts")
    @RequirePermission(CmPerm.MANAGE)
    public ResponseEntity<Map<String, Object>> createAccount(@RequestBody CmService.BankAccountInput i) {
        BankAccount a = svc.saveAccount(null, i);
        return ResponseEntity.created(URI.create("/api/cm/bank-accounts/" + a.getId()))
                .body(svc.accountViews(List.of(a)).get(0));
    }

    @PutMapping("/bank-accounts/{id}")
    @RequirePermission(CmPerm.MANAGE)
    public Map<String, Object> updateAccount(@PathVariable long id, @RequestBody CmService.BankAccountInput i) {
        BankAccount a = svc.saveAccount(id, i);
        return svc.accountViews(List.of(a)).get(0);
    }

    @GetMapping("/accounts")
    @RequirePermission(CmPerm.VIEW)
    public List<Map<String, Object>> listGlAccounts(@RequestParam long legalEntityId, @RequestParam(required = false) String q) {
        access.ensure(CmPerm.VIEW, ScopeType.LegalEntity, legalEntityId);
        Set<Long> coaIds = new HashSet<>();
        ledgers.findAll().stream()
                .filter(l -> Objects.equals(l.getLegalEntityId(), legalEntityId) && l.getCoaId() != null)
                .forEach(l -> coaIds.add(l.getCoaId()));
        if (coaIds.isEmpty()) return List.of();

        String filter = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Long coaId : coaIds) {
            for (CodeCombination cc : combos.findByCoaIdOrderByCodeAsc(coaId)) {
                if (!cc.isEnabled() || !cc.isAllowPosting()) continue;
                if (!filter.isEmpty() && !cc.getCode().toLowerCase(Locale.ROOT).contains(filter)) continue;
                out.add(Map.of("id", cc.getId(), "code", cc.getCode(), "accountType", cc.getAccountType().name()));
            }
        }
        return out;
    }

    @GetMapping("/statements")
    @RequirePermission(CmPerm.VIEW)
    public List<Map<String, Object>> listStatements(
            @RequestParam(required = false) Long bankAccountId,
            @RequestParam(required = false) Long legalEntityId
    ) {
        if (bankAccountId == null && legalEntityId == null) {
            throw new DomainException("Provide bankAccountId or legalEntityId.");
        }
        List<BankAccount> accts;
        if (bankAccountId != null) {
            BankAccount a = bankAccts.findById(bankAccountId).orElseThrow(() -> new DomainException("Bank account not found."));
            access.ensure(CmPerm.VIEW, ScopeType.LegalEntity, a.getLegalEntityId());
            accts = List.of(a);
        } else {
            access.ensure(CmPerm.VIEW, ScopeType.LegalEntity, legalEntityId);
            accts = bankAccts.findByLegalEntityIdOrderByNameAsc(legalEntityId);
        }
        if (accts.isEmpty()) return List.of();

        Map<Long, BankAccount> acctMap = new HashMap<>();
        for (BankAccount a : accts) acctMap.put(a.getId(), a);
        Map<Long, String> bNames = new HashMap<>();
        banks.findAll().forEach(b -> bNames.put(b.getId(), b.getName()));

        List<BankStatement> list = new ArrayList<>();
        for (BankAccount a : accts) {
            list.addAll(statements.findByBankAccountIdOrderByStatementDateDescIdDesc(a.getId()));
        }
        list.sort(Comparator.comparing(BankStatement::getStatementDate).reversed().thenComparing(BankStatement::getId, Comparator.reverseOrder()));

        List<Map<String, Object>> out = new ArrayList<>();
        for (BankStatement s : list) {
            BankAccount a = acctMap.get(s.getBankAccountId());
            List<BankStatementLine> lines = stmtLines.findByStatementIdOrderByLineNumberAsc(s.getId());
            long unrec = lines.stream().filter(l -> l.getStatus() == StatementLineStatus.Unreconciled).count();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("bankAccountId", s.getBankAccountId());
            m.put("accountName", a.getName());
            m.put("bankName", bNames.getOrDefault(a.getBankId(), ""));
            m.put("legalEntityId", a.getLegalEntityId());
            m.put("currency", a.getCurrency());
            m.put("statementNumber", s.getStatementNumber());
            m.put("statementDate", s.getStatementDate());
            m.put("openingBalance", s.getOpeningBalance());
            m.put("closingBalance", s.getClosingBalance());
            m.put("status", s.getStatus().name());
            m.put("lineCount", lines.size());
            m.put("unreconciledCount", unrec);
            out.add(m);
        }
        return out;
    }

    @GetMapping("/statements/template")
    @RequirePermission(CmPerm.VIEW)
    public ResponseEntity<byte[]> downloadTemplate() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"statement-template.xlsx\"")
                .contentType(MediaType.parseMediaType(StatementFileHelper.XLSX_MEDIA_TYPE))
                .body(StatementFileHelper.template());
    }

    @GetMapping("/statements/{id}")
    @RequirePermission(CmPerm.VIEW)
    public Map<String, Object> getStatement(@PathVariable long id) {
        BankStatement s = statements.findById(id).orElseThrow(() -> new DomainException("Statement not found."));
        BankAccount a = bankAccts.findById(s.getBankAccountId()).orElseThrow();
        access.ensure(CmPerm.VIEW, ScopeType.LegalEntity, a.getLegalEntityId());
        String bankName = banks.findById(a.getBankId()).map(Bank::getName).orElse("");
        List<BankStatementLine> lines = stmtLines.findByStatementIdOrderByLineNumberAsc(id);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("bankAccountId", s.getBankAccountId());
        m.put("accountName", a.getName());
        m.put("bankName", bankName);
        m.put("legalEntityId", a.getLegalEntityId());
        m.put("currency", a.getCurrency());
        m.put("statementNumber", s.getStatementNumber());
        m.put("statementDate", s.getStatementDate());
        m.put("openingBalance", s.getOpeningBalance());
        m.put("closingBalance", s.getClosingBalance());
        m.put("status", s.getStatus().name());
        m.put("lines", lines);
        return m;
    }

    @PostMapping("/statements")
    @RequirePermission(CmPerm.RECONCILE)
    public ResponseEntity<Map<String, Object>> createStatement(@RequestBody StatementCreateInput i) {
        CmService.StatementSaved saved = svc.saveStatement(
                i.bankAccountId(), i.statementNumber(), i.statementDate(),
                i.openingBalance(), i.closingBalance(),
                i.lines() == null ? List.of() : i.lines()
        );
        return ResponseEntity.created(URI.create("/api/cm/statements/" + saved.statement().getId()))
                .body(statementCreatedResponse(saved));
    }

    @PostMapping(value = "/statements/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequirePermission(CmPerm.RECONCILE)
    public ResponseEntity<Object> uploadStatement(
            @RequestParam("file") MultipartFile file,
            @RequestParam("bankAccountId") long bankAccountId,
            @RequestParam("statementNumber") String statementNumber,
            @RequestParam(value = "statementDate", required = false) LocalDate statementDate,
            @RequestParam(value = "openingBalance", required = false) BigDecimal openingBalance,
            @RequestParam(value = "closingBalance", required = false) BigDecimal closingBalance
    ) throws IOException {
        if (file.getSize() > StatementFileHelper.MAX_BYTES) {
            throw new DomainException("File exceeds 5 MB limit.");
        }
        StatementFileHelper.ParsedStatement parsed = StatementFileHelper.parse(file.getInputStream(), file.getOriginalFilename());
        if (!parsed.errors().isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                    "title", "Statement file validation failed",
                    "status", 400,
                    "detail", parsed.errors().size() + " row(s) failed validation.",
                    "errors", parsed.errors()
            ));
        }
        CmService.StatementSaved saved = svc.saveStatement(
                bankAccountId, statementNumber, statementDate, openingBalance, closingBalance, parsed.lines());
        return ResponseEntity.created(URI.create("/api/cm/statements/" + saved.statement().getId()))
                .body(statementCreatedResponse(saved));
    }

    @GetMapping("/statements/{id}/candidates")
    @RequirePermission(CmPerm.VIEW)
    public List<ReconciliationService.PaymentCandidate> paymentCandidates(@PathVariable long id, @RequestParam long lineId) {
        return recon.paymentCandidates(id, lineId);
    }

    @GetMapping("/statements/{id}/receipt-candidates")
    @RequirePermission(CmPerm.VIEW)
    public List<ReconciliationService.ReceiptCandidate> receiptCandidates(@PathVariable long id, @RequestParam long lineId) {
        return recon.receiptCandidates(id, lineId);
    }

    @GetMapping("/statements/{id}/journal-candidates")
    @RequirePermission(CmPerm.VIEW)
    public List<ReconciliationService.JournalCandidate> journalCandidates(@PathVariable long id, @RequestParam long lineId) {
        return recon.journalCandidates(id, lineId);
    }

    @PostMapping("/statements/{id}/auto-reconcile")
    @RequirePermission(CmPerm.RECONCILE)
    public Map<String, Integer> autoReconcile(@PathVariable long id) {
        return recon.autoReconcile(id);
    }

    @PostMapping("/statement-lines/{id}/reconcile")
    @RequirePermission(CmPerm.RECONCILE)
    public BankStatementLine reconcileLine(@PathVariable long id, @RequestBody ReconcileInput i) {
        return recon.reconcile(id, i.sourceType(), i.sourceId());
    }

    @PostMapping("/statement-lines/{id}/unreconcile")
    @RequirePermission(CmPerm.RECONCILE)
    public BankStatementLine unreconcileLine(@PathVariable long id) {
        return recon.unreconcile(id);
    }

    @PostMapping("/statement-lines/{id}/external")
    @RequirePermission(CmPerm.RECONCILE)
    public BankStatementLine externalLine(@PathVariable long id, @RequestBody ExternalInput i) {
        return recon.external(id, i.offsetAccountId(), i.description());
    }

    @GetMapping("/transfers")
    @RequirePermission(CmPerm.VIEW)
    public List<Map<String, Object>> listTransfers(@RequestParam long legalEntityId) {
        return svc.listTransfers(legalEntityId);
    }

    @PostMapping("/transfers")
    @RequirePermission(CmPerm.RECONCILE)
    public ResponseEntity<BankTransfer> createTransfer(@RequestBody CmService.TransferInput i) {
        BankTransfer t = svc.createTransfer(i);
        return ResponseEntity.created(URI.create("/api/cm/transfers/" + t.getId())).body(t);
    }

    @GetMapping("/cash-position")
    @RequirePermission(CmPerm.VIEW)
    public Map<String, Object> cashPosition(@RequestParam long legalEntityId, @RequestParam(required = false) LocalDate asOf) {
        return recon.cashPosition(legalEntityId, asOf);
    }

    private static Map<String, Object> statementCreatedResponse(CmService.StatementSaved saved) {
        BankStatement s = saved.statement();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("statementNumber", s.getStatementNumber());
        m.put("statementDate", s.getStatementDate());
        m.put("openingBalance", s.getOpeningBalance());
        m.put("closingBalance", s.getClosingBalance());
        m.put("lineCount", saved.lines().size());
        m.put("warnings", saved.warnings());
        return m;
    }
}
