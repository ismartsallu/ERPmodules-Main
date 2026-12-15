package com.erp.api.modules.po;

import com.erp.api.security.RequirePermission;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/po")
public class ReceivingController {
    private final ReceivingService svc;

    public ReceivingController(ReceivingService svc) { this.svc = svc; }

    @GetMapping("/receipts")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> list(
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.listReceipts(supplierId, from, to, page, pageSize);
    }

    @GetMapping("/receipts/{id}")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) { return svc.detail(id); }

    @PostMapping("/receipts")
    @RequirePermission(PoPerm.RECEIVE)
    public ResponseEntity<Map<String, Object>> create(@RequestBody ReceivingService.ReceiptInput i) {
        ReceivingService.CreateReceiptResult res = svc.create(i);
        if (res.needsOverride()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("warnings", res.warnings(), "needsOverride", true));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("receiptId", res.receiptId(), "warnings", res.warnings(), "detail", res.detail()));
    }

    @GetMapping("/receipts/{id}/pdf")
    @RequirePermission(PoPerm.VIEW)
    public ResponseEntity<byte[]> pdf(@PathVariable long id) {
        byte[] bytes = svc.receiptPdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"GRN-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @GetMapping("/receiving/pending")
    @RequirePermission(PoPerm.VIEW)
    public List<Map<String, Object>> pending(@RequestParam long orgId) {
        return svc.pendingArea(orgId);
    }

    @PostMapping("/receiving/accept")
    @RequirePermission(PoPerm.RECEIVE)
    public Map<String, Object> accept(@RequestBody ReceivingService.InspectInput i) { return svc.accept(i); }

    @PostMapping("/receiving/reject")
    @RequirePermission(PoPerm.RECEIVE)
    public Map<String, Object> reject(@RequestBody ReceivingService.InspectInput i) { return svc.reject(i); }

    @PostMapping("/receiving/deliver")
    @RequirePermission(PoPerm.RECEIVE)
    public Map<String, Object> deliver(@RequestBody ReceivingService.DeliverInput i) { return svc.deliver(i); }

    @PostMapping("/receiving/return-to-vendor")
    @RequirePermission(PoPerm.RECEIVE)
    public Map<String, Object> rtv(@RequestBody ReceivingService.ReturnInput i) { return svc.returnToVendor(i); }

    @PostMapping("/receiving/correct")
    @RequirePermission(PoPerm.RECEIVE)
    public Map<String, Object> correct(@RequestBody ReceivingService.CorrectInput i) { return svc.correct(i); }
}
