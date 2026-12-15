package com.erp.api.modules.ar;

import com.erp.api.security.RequirePermission;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ar")
public class ArTransactionController {
    private final ArTransactionService svc;
    private final ArRecurringService recurring;

    public ArTransactionController(ArTransactionService svc, ArRecurringService recurring) {
        this.svc = svc;
        this.recurring = recurring;
    }

    private static ArTransactionService.ArTransactionInput manual(ArTransactionService.ArTransactionInput i) {
        return new ArTransactionService.ArTransactionInput(
                i.txnClass(), i.operatingUnitId(), i.customerId(), i.billToSiteId(), i.shipToSiteId(),
                i.transactionDate(), i.glDate(), i.supplyDate(), i.currency(), i.rate(),
                i.paymentTermId(), i.zatcaKind(), i.referenceTransactionId(), i.creditReason(),
                i.customerPo(), i.description(), i.lines(), null, null
        );
    }

    @GetMapping("/transactions")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> list(
            @RequestParam(name = "class", required = false) String cls,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String dueStatus,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "25") int pageSize
    ) {
        return svc.list(cls, status, dueStatus, overdue, customerId, ouId, from, to, q, page, pageSize);
    }

    @GetMapping("/transactions/{id}")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) {
        return svc.detail(id);
    }

    @PostMapping("/transactions")
    @RequirePermission(ArPerm.TXN_ENTER)
    public ResponseEntity<Map<String, Object>> createDraft(@RequestBody ArTransactionService.ArTransactionInput i) {
        ArTransaction t = svc.createDraft(manual(i), false);
        return ResponseEntity.created(URI.create("/api/ar/transactions/" + t.getId())).body(svc.detail(t.getId()));
    }

    @PutMapping("/transactions/{id}")
    @RequirePermission(ArPerm.TXN_ENTER)
    public Map<String, Object> updateDraft(@PathVariable long id, @RequestBody ArTransactionService.ArTransactionInput i) {
        ArTransaction t = svc.updateDraft(id, manual(i));
        return svc.detail(t.getId());
    }

    @PostMapping("/transactions/{id}/cancel")
    @RequirePermission(ArPerm.TXN_ENTER)
    public Map<String, Object> cancel(@PathVariable long id) {
        return svc.detail(svc.cancel(id).getId());
    }

    @PostMapping("/transactions/{id}/complete")
    @RequirePermission(ArPerm.TXN_ENTER)
    public Map<String, Object> complete(@PathVariable long id) {
        return svc.detail(svc.complete(id).getId());
    }

    @PostMapping("/transactions/{id}/credit-memo")
    @RequirePermission(ArPerm.TXN_ENTER)
    public ResponseEntity<Map<String, Object>> createCreditMemo(
            @PathVariable long id,
            @RequestBody(required = false) ArTransactionService.CreditMemoRequest req
    ) {
        ArTransactionService.CreditMemoRequest r = req != null ? req : new ArTransactionService.CreditMemoRequest(null, null, null);
        ArTransaction cm = svc.createCreditMemo(id, r);
        return ResponseEntity.created(URI.create("/api/ar/transactions/" + cm.getId())).body(svc.detail(cm.getId()));
    }

    @GetMapping("/recurring")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> listRecurring(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) Long customerId) {
        return recurring.list(status, customerId);
    }

    @GetMapping("/recurring/preview")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> previewRecurring(@RequestParam(required = false) LocalDate asOf) {
        return recurring.preview(asOf);
    }

    @GetMapping("/recurring/{id}")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> recurringDetail(@PathVariable long id) {
        return recurring.detail(id);
    }

    @PostMapping("/recurring")
    @RequirePermission(ArPerm.TXN_ENTER)
    public ArRecurringTemplate createRecurring(@RequestBody ArRecurringService.RecurringInput i) {
        return recurring.save(i, null);
    }

    @PutMapping("/recurring/{id}")
    @RequirePermission(ArPerm.TXN_ENTER)
    public ArRecurringTemplate updateRecurring(@PathVariable long id, @RequestBody ArRecurringService.RecurringInput i) {
        return recurring.save(i, id);
    }

    @PostMapping("/recurring/{id}/pause")
    @RequirePermission(ArPerm.TXN_ENTER)
    public ArRecurringTemplate pauseRecurring(@PathVariable long id) {
        return recurring.setStatus(id, "pause");
    }

    @PostMapping("/recurring/{id}/resume")
    @RequirePermission(ArPerm.TXN_ENTER)
    public ArRecurringTemplate resumeRecurring(@PathVariable long id) {
        return recurring.setStatus(id, "resume");
    }

    @PostMapping("/recurring/{id}/end")
    @RequirePermission(ArPerm.TXN_ENTER)
    public ArRecurringTemplate endRecurring(@PathVariable long id) {
        return recurring.setStatus(id, "end");
    }

    @PostMapping("/recurring/generate")
    @RequirePermission(ArPerm.TXN_ENTER)
    public Map<String, Object> generateRecurring(@RequestBody(required = false) ArRecurringService.RecurringGenerateInput i) {
        LocalDate asOf = i != null && i.asOf() != null ? i.asOf() : ArRules.today();
        Long tid = i == null ? null : i.templateId();
        List<ArRecurringService.RecurringResult> results = recurring.generate(asOf, tid);
        int created = results.stream().mapToInt(ArRecurringService.RecurringResult::created).sum();
        long failed = results.stream().filter(r -> r.error() != null).count();
        return Map.of("created", created, "failed", failed, "results", results);
    }
}
