package com.erp.api.modules.om;

import com.erp.api.security.RequirePermission;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/om")
public class SalesOrderController {
    private final SalesOrderService svc;
    private final OmArBridge arBridge;

    public SalesOrderController(SalesOrderService svc, OmArBridge arBridge) {
        this.svc = svc;
        this.arBridge = arBridge;
    }

    public record ReasonInput(String reason) {}

    @GetMapping("/lookups/customers")
    @RequirePermission(OmPerm.VIEW)
    public List<OmArBridge.CustomerInfo> searchCustomers(@RequestParam(required = false) String q) {
        return arBridge.searchCustomers(q);
    }

    @GetMapping("/lookups/customers/{id}/sites")
    @RequirePermission(OmPerm.VIEW)
    public List<OmArBridge.CustomerSiteInfo> customerSites(@PathVariable long id) {
        return arBridge.customerSites(id);
    }

    @GetMapping("/customers/{id}/orders")
    @RequirePermission(OmPerm.VIEW)
    public Map<String, Object> customerOrders(
            @PathVariable long id,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.list(null, null, id, null, null, null, null, null, page, pageSize);
    }

    @GetMapping("/orders")
    @RequirePermission(OmPerm.VIEW)
    public Map<String, Object> list(
            @RequestParam(required = false) SalesOrderStatus status,
            @RequestParam(required = false) OrderCategory category,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Boolean onHold,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.list(status, category, customerId, warehouseId, from, to, q, onHold, page, pageSize);
    }

    @GetMapping("/order-lines")
    @RequirePermission(OmPerm.VIEW)
    public Map<String, Object> listLines(
            @RequestParam(required = false) Long itemId,
            @RequestParam(required = false) SalesLineStatus status,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Boolean open,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.listLines(itemId, status, warehouseId, customerId, from, to, open, page, pageSize);
    }

    @GetMapping("/orders/{id}")
    @RequirePermission(OmPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) { return svc.detail(id); }

    @PostMapping("/orders")
    @RequirePermission(OmPerm.ORDER_ENTER)
    public ResponseEntity<Map<String, Object>> create(@RequestBody SalesOrderService.SalesOrderInput i) {
        Map<String, Object> d = svc.create(i);
        return ResponseEntity.created(URI.create("/api/om/orders/" + d.get("id"))).body(d);
    }

    @PutMapping("/orders/{id}")
    @RequirePermission(OmPerm.ORDER_ENTER)
    public Map<String, Object> update(@PathVariable long id, @RequestBody SalesOrderService.SalesOrderInput i) {
        return svc.update(id, i);
    }

    @PostMapping("/orders/{id}/book")
    @RequirePermission(OmPerm.ORDER_ENTER)
    public Map<String, Object> book(@PathVariable long id) { return svc.book(id); }

    @GetMapping("/orders/{id}/availability")
    @RequirePermission(OmPerm.VIEW)
    public List<SalesOrderService.AvailabilityRow> availability(@PathVariable long id) {
        return svc.availability(id);
    }

    @PostMapping("/orders/{id}/convert")
    @RequirePermission(OmPerm.ORDER_ENTER)
    public Map<String, Object> convert(@PathVariable long id) { return svc.convertQuote(id); }

    @PostMapping("/orders/{id}/holds")
    @RequirePermission(OmPerm.ORDER_ENTER)
    public Map<String, Object> applyHold(@PathVariable long id, @RequestBody ReasonInput i) {
        return svc.applyHold(id, i.reason());
    }

    @PostMapping("/holds/{holdId}/release")
    @RequirePermission(OmPerm.HOLD_RELEASE)
    public OrderHold releaseHold(@PathVariable long holdId, @RequestBody ReasonInput i) {
        return svc.releaseHold(holdId, i.reason());
    }

    @GetMapping("/holds")
    @RequirePermission(OmPerm.VIEW)
    public List<Map<String, Object>> holds(
            @RequestParam(required = false) OrderHoldStatus status,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) Long ouId
    ) {
        return svc.listHolds(status, orderId, code, ouId);
    }

    @PostMapping("/orders/{id}/cancel")
    @RequirePermission(OmPerm.ORDER_ENTER)
    public Map<String, Object> cancel(@PathVariable long id, @RequestBody(required = false) ReasonInput i) {
        return svc.cancel(id, i == null ? null : i.reason());
    }

    @PostMapping("/orders/{id}/lines/{lineId}/cancel")
    @RequirePermission(OmPerm.ORDER_ENTER)
    public Map<String, Object> cancelLine(@PathVariable long id, @PathVariable long lineId, @RequestBody(required = false) ReasonInput i) {
        return svc.cancelLine(id, lineId, i == null ? null : i.reason());
    }
}
