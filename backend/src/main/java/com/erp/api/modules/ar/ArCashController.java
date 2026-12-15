package com.erp.api.modules.ar;

import com.erp.api.modules.cm.BankAccountRepository;
import com.erp.api.modules.org.OperatingUnit;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ar")
public class ArCashController {
    private final ReceiptsService receiptsSvc;
    private final ApplicationsService appsSvc;
    private final AdjustmentsService adjustmentsSvc;
    private final ArOpenService openSvc;
    private final OperatingUnitRepository ous;
    private final BankAccountRepository bankAccts;
    private final AccessService access;

    public ArCashController(
            ReceiptsService receiptsSvc,
            ApplicationsService appsSvc,
            AdjustmentsService adjustmentsSvc,
            ArOpenService openSvc,
            OperatingUnitRepository ous,
            BankAccountRepository bankAccts,
            AccessService access
    ) {
        this.receiptsSvc = receiptsSvc;
        this.appsSvc = appsSvc;
        this.adjustmentsSvc = adjustmentsSvc;
        this.openSvc = openSvc;
        this.ous = ous;
        this.bankAccts = bankAccts;
        this.access = access;
    }

    public record ReverseReceiptInput(String reason, LocalDate date) {}

    @GetMapping("/receipts")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> listReceipts(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long bankAccountId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "false") boolean unappliedOnly,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long ouId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "25") int pageSize
    ) {
        return receiptsSvc.list(customerId, bankAccountId, status, from, to, unappliedOnly, q, ouId, page, pageSize);
    }

    @GetMapping("/receipts/{id}")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> receiptDetail(@PathVariable long id) {
        return receiptsSvc.detail(id);
    }

    @PostMapping("/receipts")
    @RequirePermission(ArPerm.RECEIPT_ENTER)
    public ResponseEntity<Map<String, Object>> createReceipt(@RequestBody ReceiptsService.ReceiptInput i) {
        long id = receiptsSvc.create(i);
        return ResponseEntity.created(URI.create("/api/ar/receipts/" + id)).body(receiptsSvc.detail(id));
    }

    @PostMapping("/receipts/bulk")
    @RequirePermission(ArPerm.RECEIPT_ENTER)
    public Map<String, Object> bulkReceipt(@RequestBody ApplicationsService.BulkReceiptInput i) {
        return appsSvc.bulk(i);
    }

    @PostMapping("/receipts/{id}/reverse")
    @RequirePermission(ArPerm.RECEIPT_ENTER)
    public Map<String, Object> reverseReceipt(@PathVariable long id, @RequestBody ReverseReceiptInput i) {
        receiptsSvc.reverse(id, i.reason(), i.date());
        return receiptsSvc.detail(id);
    }

    @PostMapping("/receipts/{id}/applications")
    @RequirePermission(ArPerm.RECEIPT_ENTER)
    public Map<String, Object> apply(@PathVariable long id, @RequestBody ApplicationsService.ApplyInput i) {
        List<ApplicationsService.AppliedRow> applied = appsSvc.apply(id, i);
        return Map.of("applied", applied, "receipt", receiptsSvc.detail(id));
    }

    @DeleteMapping("/receipts/{id}/applications/{appId}")
    @RequirePermission(ArPerm.RECEIPT_ENTER)
    public Map<String, Object> unapply(@PathVariable long id, @PathVariable long appId,
                                       @RequestParam(required = false) LocalDate date) {
        appsSvc.unapply(id, appId, date);
        return receiptsSvc.detail(id);
    }

    @PostMapping("/receipts/{id}/refund")
    @RequirePermission(ArPerm.RECEIPT_ENTER)
    public Map<String, Object> refund(@PathVariable long id, @RequestBody ApplicationsService.RefundInput i) {
        appsSvc.refund(id, i);
        return receiptsSvc.detail(id);
    }

    @PostMapping("/receipts/{id}/auto-apply")
    @RequirePermission(ArPerm.RECEIPT_ENTER)
    public Map<String, Object> autoApply(@PathVariable long id, @RequestParam(required = false) LocalDate glDate) {
        List<ApplicationsService.AppliedRow> applied = appsSvc.autoApply(id, glDate);
        return Map.of("applied", applied, "receipt", receiptsSvc.detail(id));
    }

    @GetMapping("/adjustments")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> listAdjustments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) Long customerId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "25") int pageSize
    ) {
        return adjustmentsSvc.list(status, ouId, customerId, page, pageSize);
    }

    @PostMapping("/adjustments")
    @RequirePermission(ArPerm.ADJUST)
    public Map<String, Long> createAdjustment(@RequestBody AdjustmentsService.AdjustmentInput i) {
        return Map.of("id", adjustmentsSvc.create(i));
    }

    @PostMapping("/adjustments/{id}/approve")
    @RequirePermission(ArPerm.ADJUST)
    public ResponseEntity<Void> approveAdjustment(@PathVariable long id) {
        adjustmentsSvc.approve(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/adjustments/{id}/reject")
    @RequirePermission(ArPerm.ADJUST)
    public ResponseEntity<Void> rejectAdjustment(@PathVariable long id) {
        adjustmentsSvc.reject(id);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/aging")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> aging(@RequestParam(required = false) LocalDate asOf,
                                     @RequestParam(required = false) Long ouId,
                                     @RequestParam(required = false) Long customerId) {
        return openSvc.aging(asOf, ouId, customerId);
    }

    @GetMapping("/receipt-bank-accounts")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> receiptBankAccounts(@RequestParam long ouId) {
        access.ensure(ArPerm.VIEW, ScopeType.OperatingUnit, ouId);
        OperatingUnit ou = ous.findById(ouId).orElseThrow(() -> new DomainException("Operating unit not found."));
        return bankAccts.findByLegalEntityIdAndIsActiveTrueOrderByNameAsc(ou.getLegalEntityId()).stream()
                .map(b -> Map.<String, Object>of("id", b.getId(), "name", b.getName(), "currency", b.getCurrency()))
                .toList();
    }
}
