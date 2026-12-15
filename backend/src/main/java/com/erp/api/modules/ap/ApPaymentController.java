package com.erp.api.modules.ap;

import com.erp.api.security.RequirePermission;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ap")
public class ApPaymentController {
    private final PaymentService svc;
    private final WhtCertificateService whtCert;
    private final ApInquiryService inq;

    public ApPaymentController(PaymentService svc, WhtCertificateService whtCert, ApInquiryService inq) {
        this.svc = svc;
        this.whtCert = whtCert;
        this.inq = inq;
    }

    public record VoidInput(String reason, LocalDate date) {}
    public record RemoveBatchInvoiceInput(long invoiceId) {}

    @GetMapping("/payables")
    @RequirePermission(ApPerm.VIEW)
    public List<Map<String, Object>> payables(
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) LocalDate payThrough,
            @RequestParam(required = false) String currency
    ) {
        return svc.payables(ouId, supplierId, payThrough, currency);
    }

    @GetMapping("/payment-bank-accounts")
    @RequirePermission(ApPerm.VIEW)
    public List<Map<String, Object>> paymentBankAccounts(@RequestParam long ouId) {
        return svc.paymentBankAccounts(ouId);
    }

    @GetMapping("/payments")
    @RequirePermission(ApPerm.VIEW)
    public Map<String, Object> listPayments(
            @RequestParam(required = false) Long bankAccountId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long ouId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.list(bankAccountId, supplierId, from, to, status, ouId, page, pageSize);
    }

    @GetMapping("/payments/{id}")
    @RequirePermission(ApPerm.VIEW)
    public Map<String, Object> paymentDetail(@PathVariable long id) {
        return svc.detail(id);
    }

    @PostMapping("/payments")
    @RequirePermission(ApPerm.PAY)
    public ResponseEntity<Map<String, Object>> createPayment(@RequestBody PaymentService.PaymentInput i) {
        long id = svc.create(i);
        return ResponseEntity.created(URI.create("/api/ap/payments/" + id)).body(svc.detail(id));
    }

    @PostMapping("/payments/{id}/void")
    @RequirePermission(ApPerm.PAY)
    public Map<String, Object> voidPayment(@PathVariable long id, @RequestBody VoidInput i) {
        svc.voidPayment(id, i.reason(), i.date() == null ? inq.today() : i.date());
        return svc.detail(id);
    }

    @GetMapping("/payments/{id}/wht-certificate")
    @RequirePermission(ApPerm.VIEW)
    public ResponseEntity<byte[]> whtCertificate(@PathVariable long id) {
        WhtCertificateService.PdfFile f = whtCert.pdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + f.fileName() + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(f.bytes());
    }

    @GetMapping("/payment-batches")
    @RequirePermission(ApPerm.VIEW)
    public Map<String, Object> listBatches(
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) String status
    ) {
        return svc.listBatches(ouId, status);
    }

    @PostMapping("/payment-batches")
    @RequirePermission(ApPerm.PAY)
    public ResponseEntity<Map<String, Object>> createBatch(@RequestBody PaymentService.BatchInput i) {
        long id = svc.createBatch(i);
        return ResponseEntity.created(URI.create("/api/ap/payment-batches/" + id)).body(svc.batchPreview(id));
    }

    @GetMapping("/payment-batches/{id}")
    @RequirePermission(ApPerm.VIEW)
    public Map<String, Object> batchPreview(@PathVariable long id) {
        return svc.batchPreview(id);
    }

    @PostMapping("/payment-batches/{id}/remove-invoice")
    @RequirePermission(ApPerm.PAY)
    public Map<String, Object> removeBatchInvoice(@PathVariable long id, @RequestBody RemoveBatchInvoiceInput i) {
        svc.removeInvoice(id, i.invoiceId());
        return svc.batchPreview(id);
    }

    @PostMapping("/payment-batches/{id}/confirm")
    @RequirePermission(ApPerm.PAY)
    public Map<String, Object> confirmBatch(@PathVariable long id) {
        svc.confirmBatch(id);
        return svc.batchPreview(id);
    }

    @PostMapping("/payment-batches/{id}/cancel")
    @RequirePermission(ApPerm.PAY)
    public Map<String, Object> cancelBatch(@PathVariable long id) {
        svc.cancelBatch(id);
        return svc.batchPreview(id);
    }

    @GetMapping("/payment-batches/{id}/file")
    @RequirePermission(ApPerm.VIEW)
    public ResponseEntity<byte[]> batchFile(@PathVariable long id) {
        PaymentService.RenderedFile f = svc.paymentFile(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + f.fileName() + "\"")
                .contentType(MediaType.TEXT_PLAIN)
                .body(f.content().getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/aging")
    @RequirePermission(ApPerm.VIEW)
    public Map<String, Object> aging(
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) LocalDate asOf,
            @RequestParam(required = false) Long supplierId
    ) {
        return inq.aging(ouId, asOf, supplierId);
    }

    @GetMapping("/suppliers/{id}/balance")
    @RequirePermission(ApPerm.VIEW)
    public Map<String, Object> supplierBalance(@PathVariable long id) {
        return inq.supplierBalance(id);
    }

    @GetMapping("/suppliers/{id}/statement")
    @RequirePermission(ApPerm.VIEW)
    public Map<String, Object> supplierStatement(
            @PathVariable long id,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        return inq.supplierStatement(id, from, to);
    }

    @GetMapping("/suppliers/{id}/payment-history")
    @RequirePermission(ApPerm.VIEW)
    public List<Map<String, Object>> paymentHistory(
            @PathVariable long id,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to
    ) {
        return inq.paymentHistory(id, from, to);
    }
}
