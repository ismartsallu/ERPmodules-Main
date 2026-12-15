package com.erp.api.modules.om;

import com.erp.api.security.RequirePermission;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/om")
public class ReturnController {
    private final ReturnService svc;
    private final FulfilPrintService print;

    public ReturnController(ReturnService svc, FulfilPrintService print) {
        this.svc = svc;
        this.print = print;
    }

    @GetMapping("/returns")
    @RequirePermission(OmPerm.VIEW)
    public Map<String, Object> list(
            @RequestParam(required = false) SalesOrderStatus status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.list(status, customerId, q, page, pageSize);
    }

    @GetMapping("/returns/{id}")
    @RequirePermission(OmPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) { return svc.detail(id); }

    @PostMapping("/returns")
    @RequirePermission(OmPerm.RETURN)
    public ResponseEntity<Map<String, Object>> create(@RequestBody ReturnService.ReturnInput i) {
        Map<String, Object> d = svc.create(i);
        return ResponseEntity.created(URI.create("/api/om/returns/" + d.get("id"))).body(d);
    }

    @PostMapping("/returns/{id}/book")
    @RequirePermission(OmPerm.RETURN)
    public Map<String, Object> book(@PathVariable long id) { return svc.book(id); }

    @PostMapping("/returns/{id}/cancel")
    @RequirePermission(OmPerm.RETURN)
    public Map<String, Object> cancel(@PathVariable long id) { return svc.cancel(id); }

    @PostMapping("/returns/{id}/receive")
    @RequirePermission(OmPerm.RETURN)
    public Map<String, Object> receive(@PathVariable long id, @RequestBody ReturnService.ReceiveInput i) {
        ReturnService.ReceiveResult r = svc.receive(id, i);
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("receipt", Map.of("deliveryId", r.deliveryId(), "deliveryNumber", r.deliveryNumber()));
        out.put("creditMemoIds", r.creditMemoIds());
        out.put("creditError", r.creditError());
        out.put("order", svc.detail(id));
        return out;
    }

    @PostMapping("/returns/{id}/credit")
    @RequirePermission(OmPerm.RETURN)
    public Map<String, Object> credit(@PathVariable long id) {
        List<Long> ids = svc.credit(id);
        return Map.of("creditMemoIds", ids, "order", svc.detail(id));
    }

    @GetMapping("/returns/{id}/rma.pdf")
    @RequirePermission(OmPerm.VIEW)
    public ResponseEntity<byte[]> rmaPdf(@PathVariable long id) {
        byte[] bytes = print.rmaPdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"RMA-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF).body(bytes);
    }

    @GetMapping("/orders/{id}/returnable-lines")
    @RequirePermission(OmPerm.VIEW)
    public List<Map<String, Object>> returnable(@PathVariable long id) { return svc.returnableLines(id); }
}
