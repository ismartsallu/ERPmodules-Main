package com.erp.api.modules.po;

import com.erp.api.security.RequirePermission;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/po")
public class PoController {
    private final PoService svc;
    private final PoPrintService print;

    public PoController(PoService svc, PoPrintService print) {
        this.svc = svc;
        this.print = print;
    }

    public record SubmitInput(boolean emergency, String reason) {}
    public record ReasonInput(String reason) {}
    public record CloseInput(String reason, boolean isFinal) {
        public CloseInput(String reason, Boolean finalFlag) {
            this(reason, Boolean.TRUE.equals(finalFlag));
        }
    }

    @GetMapping("/purchase-orders")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) PoStatus status,
            @RequestParam(required = false) PoType type,
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) String buyer,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.list(q, status, type, ouId, supplierId, buyer, page, pageSize);
    }

    @GetMapping("/purchase-orders/open-for-receiving")
    @RequirePermission(PoPerm.VIEW)
    public List<Map<String, Object>> openForReceiving(@RequestParam long orgId, @RequestParam long supplierId) {
        return svc.openForReceiving(orgId, supplierId);
    }

    @GetMapping("/purchase-orders/{id}")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) { return svc.detail(id); }

    @PostMapping("/purchase-orders")
    @RequirePermission(PoPerm.PO_ENTER)
    public ResponseEntity<Map<String, Object>> create(@RequestBody PoService.PurchaseOrderInput i) {
        Map<String, Object> d = svc.create(i);
        return ResponseEntity.created(URI.create("/api/po/purchase-orders/" + d.get("id"))).body(d);
    }

    @PutMapping("/purchase-orders/{id}")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> update(@PathVariable long id, @RequestBody PoService.PurchaseOrderInput i) {
        return svc.update(id, i);
    }

    @PostMapping("/purchase-orders/{id}/submit")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> submit(@PathVariable long id, @RequestBody(required = false) SubmitInput i) {
        return svc.submit(id, i != null && i.emergency(), i == null ? null : i.reason());
    }

    @PostMapping("/purchase-orders/{id}/cancel")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> cancel(@PathVariable long id, @RequestBody(required = false) ReasonInput i) {
        return svc.cancel(id, i == null ? null : i.reason());
    }

    @PostMapping("/purchase-orders/{id}/close")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> close(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        boolean isFinal = body != null && Boolean.TRUE.equals(body.get("final"));
        String reason = body != null && body.get("reason") != null ? String.valueOf(body.get("reason")) : null;
        return svc.close(id, isFinal, reason);
    }

    @PostMapping("/purchase-orders/{id}/lines/{lineId}/short-close")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> shortCloseLine(@PathVariable long id, @PathVariable long lineId, @RequestBody(required = false) ReasonInput i) {
        return svc.shortCloseLine(id, lineId, i == null ? null : i.reason());
    }

    @PostMapping("/purchase-orders/autocreate")
    @RequirePermission(PoPerm.PO_ENTER)
    public ResponseEntity<Map<String, Object>> autocreate(@RequestBody PoService.AutocreateInput i) {
        Map<String, Object> d = svc.autocreate(i);
        return ResponseEntity.created(URI.create("/api/po/purchase-orders/" + d.get("id"))).body(d);
    }

    @GetMapping("/purchase-orders/{id}/agreement")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> agreement(@PathVariable long id) { return svc.agreement(id); }

    @PostMapping("/purchase-orders/{id}/releases")
    @RequirePermission(PoPerm.PO_ENTER)
    public ResponseEntity<Map<String, Object>> createRelease(@PathVariable long id, @RequestBody PoService.ReleaseInput i) {
        Map<String, Object> d = svc.createRelease(id, i);
        return ResponseEntity.created(URI.create("/api/po/purchase-orders/" + d.get("id"))).body(d);
    }

    @GetMapping("/purchase-orders/{id}/revisions")
    @RequirePermission(PoPerm.VIEW)
    public List<PoRevision> revisions(@PathVariable long id) { return svc.listRevisions(id); }

    @GetMapping("/purchase-orders/{id}/revisions/diff")
    @RequirePermission(PoPerm.VIEW)
    public PoRules.PoDiff diff(@PathVariable long id, @RequestParam int from, @RequestParam int to) {
        return svc.revisionDiff(id, from, to);
    }

    @GetMapping("/purchase-orders/{id}/pdf")
    @RequirePermission(PoPerm.VIEW)
    public ResponseEntity<byte[]> pdf(@PathVariable long id) {
        byte[] bytes = print.renderPoPdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"PO-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }

    @PostMapping("/purchase-orders/{id}/send")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> send(@PathVariable long id) { return print.emailPo(id); }
}
