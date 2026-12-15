package com.erp.api.modules.om;

import com.erp.api.security.RequirePermission;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/om")
public class FulfilController {
    private final FulfilService svc;
    private final FulfilPrintService print;

    public FulfilController(FulfilService svc, FulfilPrintService print) {
        this.svc = svc;
        this.print = print;
    }

    public record BackorderAllocateInput(Long warehouseId, Long itemId) {}

    @PostMapping("/pick-release")
    @RequirePermission(OmPerm.SHIP)
    public FulfilService.ReleaseResult pickRelease(@RequestBody FulfilService.PickReleaseInput i) {
        return svc.pickRelease(i);
    }

    @GetMapping("/ready-to-release")
    @RequirePermission(OmPerm.VIEW)
    public List<Map<String, Object>> ready(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long customerId
    ) {
        return svc.ready(warehouseId, customerId);
    }

    @GetMapping("/deliveries")
    @RequirePermission(OmPerm.VIEW)
    public Map<String, Object> listDeliveries(
            @RequestParam(required = false) DeliveryStatus status,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.list(status, warehouseId, customerId, from, to, q, page, pageSize);
    }

    @GetMapping("/deliveries/{id}")
    @RequirePermission(OmPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) { return svc.detail(id); }

    @GetMapping("/orders/{id}/deliveries")
    @RequirePermission(OmPerm.VIEW)
    public List<Map<String, Object>> forOrder(@PathVariable long id) { return svc.forOrder(id); }

    @PostMapping("/deliveries/{id}/pick-confirm")
    @RequirePermission(OmPerm.SHIP)
    public Map<String, Object> pickConfirm(@PathVariable long id, @RequestBody(required = false) FulfilService.PickConfirmInput i) {
        return svc.pickConfirm(id, i);
    }

    @PostMapping("/deliveries/{id}/ship")
    @RequirePermission(OmPerm.SHIP)
    public Map<String, Object> ship(@PathVariable long id, @RequestBody(required = false) FulfilService.ShipInput i) {
        FulfilService.ShipResult r = svc.ship(id, i);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("delivery", svc.detail(id));
        out.put("invoiceId", r.invoiceId());
        out.put("invoiceNumber", r.invoiceNumber());
        out.put("invoiceError", r.invoiceError());
        return out;
    }

    @PostMapping("/deliveries/{id}/invoice")
    @RequirePermission(OmPerm.SHIP)
    public Map<String, Object> invoice(@PathVariable long id) {
        FulfilService.ShipResult r = svc.invoice(id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("delivery", svc.detail(id));
        out.put("invoiceId", r.invoiceId());
        out.put("invoiceNumber", r.invoiceNumber());
        return out;
    }

    @PostMapping("/deliveries/{id}/cancel")
    @RequirePermission(OmPerm.SHIP)
    public Map<String, Object> cancel(@PathVariable long id) { return svc.cancel(id); }

    @GetMapping("/uninvoiced-shipments")
    @RequirePermission(OmPerm.VIEW)
    public List<Map<String, Object>> uninvoiced() { return svc.uninvoiced(); }

    @GetMapping("/backorders")
    @RequirePermission(OmPerm.VIEW)
    public List<Map<String, Object>> backorders(@RequestParam(required = false) Long warehouseId, @RequestParam(required = false) Long itemId) {
        return svc.backorders(warehouseId, itemId);
    }

    @PostMapping("/backorders/allocate")
    @RequirePermission(OmPerm.SHIP)
    public Map<String, Object> allocateBackorders(@RequestBody(required = false) BackorderAllocateInput i) {
        return svc.allocateBackorders(i == null ? null : i.warehouseId(), i == null ? null : i.itemId(), false);
    }

    @GetMapping("/deliveries/{id}/delivery-note.pdf")
    @RequirePermission(OmPerm.VIEW)
    public ResponseEntity<byte[]> deliveryNotePdf(@PathVariable long id) {
        byte[] bytes = print.deliveryNotePdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"DLV-" + id + "-delivery-note.pdf\"")
                .contentType(MediaType.APPLICATION_PDF).body(bytes);
    }

    @GetMapping("/deliveries/{id}/pick-slip.pdf")
    @RequirePermission(OmPerm.VIEW)
    public ResponseEntity<byte[]> pickSlipPdf(@PathVariable long id) {
        byte[] bytes = print.pickSlipPdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"DLV-" + id + "-pick-slip.pdf\"")
                .contentType(MediaType.APPLICATION_PDF).body(bytes);
    }
}
