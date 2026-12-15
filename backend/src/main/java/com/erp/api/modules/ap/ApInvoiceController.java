package com.erp.api.modules.ap;

import com.erp.api.security.RequirePermission;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ap")
public class ApInvoiceController {
    private final InvoiceService svc;
    private final ReceiptImportService importSvc;

    public ApInvoiceController(InvoiceService svc, ReceiptImportService importSvc) {
        this.svc = svc;
        this.importSvc = importSvc;
    }

    public record ReasonInput(String reason) {}

    @GetMapping("/invoices")
    @RequirePermission(ApPerm.VIEW)
    public Map<String, Object> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) Boolean onHold,
            @RequestParam(required = false) Boolean payable,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.list(status, supplierId, ouId, onHold, payable, q, page, pageSize);
    }

    @GetMapping("/invoices/match-candidates")
    @RequirePermission(ApPerm.VIEW)
    public List<Map<String, Object>> matchCandidates(
            @RequestParam long supplierId,
            @RequestParam(required = false) String poNumber
    ) {
        return svc.candidates(supplierId, poNumber);
    }

    @GetMapping("/invoices/{id}")
    @RequirePermission(ApPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) {
        return svc.detail(id);
    }

    @PostMapping("/invoices")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public ResponseEntity<Map<String, Object>> create(@RequestBody InvoiceService.ApInvoiceInput i) {
        ApInvoice inv = svc.save(i, null, null);
        return ResponseEntity.created(URI.create("/api/ap/invoices/" + inv.getId())).body(svc.detail(inv.getId()));
    }

    @PutMapping("/invoices/{id}")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public Map<String, Object> update(@PathVariable long id, @RequestBody InvoiceService.ApInvoiceInput i) {
        svc.save(i, id, null);
        return svc.detail(id);
    }

    @PostMapping("/invoices/{id}/validate")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public Map<String, Object> validate(@PathVariable long id) {
        svc.validate(id);
        return svc.detail(id);
    }

    @PostMapping("/invoices/{id}/submit-approval")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public Map<String, Object> submitApproval(@PathVariable long id) {
        svc.submitApproval(id);
        return svc.detail(id);
    }

    @PostMapping("/invoices/{id}/cancel")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public Map<String, Object> cancel(@PathVariable long id, @RequestBody(required = false) ReasonInput i) {
        svc.cancel(id, i == null ? "" : i.reason());
        return svc.detail(id);
    }

    @PostMapping("/invoices/{id}/holds")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public Map<String, Object> addHold(@PathVariable long id, @RequestBody ReasonInput i) {
        svc.addHold(id, i == null ? "" : i.reason());
        return svc.detail(id);
    }

    @PostMapping("/invoices/{id}/apply-prepayment")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public Map<String, Object> applyPrepayment(@PathVariable long id, @RequestBody InvoiceService.ApApplyPrepaymentInput i) {
        svc.applyPrepayment(id, i);
        return svc.detail(id);
    }

    @DeleteMapping("/invoices/{id}/apply-prepayment/{applicationId}")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public Map<String, Object> unapplyPrepayment(@PathVariable long id, @PathVariable long applicationId) {
        svc.unapplyPrepayment(id, applicationId);
        return svc.detail(id);
    }

    @PostMapping("/invoices/from-return/{receivingTxnId}")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public ResponseEntity<Map<String, Object>> debitMemoFromReturn(@PathVariable long receivingTxnId) {
        ApInvoice inv = svc.debitMemoFromReturn(receivingTxnId);
        return ResponseEntity.created(URI.create("/api/ap/invoices/" + inv.getId())).body(svc.detail(inv.getId()));
    }

    @GetMapping("/holds")
    @RequirePermission(ApPerm.VIEW)
    public List<Map<String, Object>> listHolds(
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String code
    ) {
        return svc.holdsList(ouId, status, code);
    }

    @PostMapping("/holds/{holdId}/release")
    @RequirePermission(ApPerm.HOLD_RELEASE)
    public ApHold releaseHold(@PathVariable long holdId, @RequestBody ReasonInput i) {
        return svc.releaseHold(holdId, i == null ? "" : i.reason());
    }

    @PostMapping("/receipt-import/preview")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public List<ReceiptImportService.ReceiptCandidate> previewImport(@RequestBody ReceiptImportService.ReceiptImportInput i) {
        return importSvc.candidates(i);
    }

    @PostMapping("/receipt-import/runs")
    @RequirePermission(ApPerm.INVOICE_ENTER)
    public Map<String, Object> runImport(@RequestBody ReceiptImportService.ReceiptImportInput i) {
        ApReceiptImportRun run = importSvc.run(i, false);
        return importSvc.runDetail(run.getId());
    }

    @GetMapping("/receipt-import/runs")
    @RequirePermission(ApPerm.VIEW)
    public List<ApReceiptImportRun> listImportRuns() {
        return importSvc.listRuns();
    }

    @GetMapping("/receipt-import/runs/{id}")
    @RequirePermission(ApPerm.VIEW)
    public ResponseEntity<Map<String, Object>> importRunDetail(@PathVariable long id) {
        Map<String, Object> d = importSvc.runDetail(id);
        return d == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(d);
    }
}
