package com.erp.api.modules.po;

import com.erp.api.security.RequirePermission;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Map;

@RestController
@RequestMapping("/api/po/rfqs")
public class RfqController {
    private final RfqService svc;

    public RfqController(RfqService svc) { this.svc = svc; }

    @GetMapping
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) RfqStatus status,
            @RequestParam(required = false) Long ouId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.list(q, status, ouId, page, pageSize);
    }

    @GetMapping("/{id}")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) { return svc.detail(id); }

    @PostMapping
    @RequirePermission(PoPerm.PO_ENTER)
    public ResponseEntity<Map<String, Object>> create(@RequestBody RfqService.RfqInput i) {
        Map<String, Object> d = svc.create(i);
        return ResponseEntity.created(URI.create("/api/po/rfqs/" + d.get("id"))).body(d);
    }

    @PutMapping("/{id}")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> update(@PathVariable long id, @RequestBody RfqService.RfqInput i) {
        return svc.update(id, i);
    }

    @PostMapping("/{id}/issue")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> issue(@PathVariable long id) { return svc.issue(id); }

    @PostMapping("/{id}/cancel")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> cancel(@PathVariable long id) { return svc.cancel(id); }

    @PostMapping("/{id}/close")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> close(@PathVariable long id) { return svc.close(id); }

    @PutMapping("/{id}/quotes/{supplierId}")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> enterQuote(
            @PathVariable long id, @PathVariable long supplierId, @RequestBody RfqService.QuoteInput i
    ) {
        return svc.enterQuote(id, supplierId, i);
    }

    @PostMapping("/{id}/award")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> award(@PathVariable long id, @RequestBody RfqService.AwardInput i) {
        return svc.award(id, i);
    }

    @PostMapping("/{id}/create-pos")
    @RequirePermission(PoPerm.PO_ENTER)
    public Map<String, Object> createPos(@PathVariable long id) { return svc.createPos(id); }
}
