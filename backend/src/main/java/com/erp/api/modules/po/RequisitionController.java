package com.erp.api.modules.po;

import com.erp.api.security.RequirePermission;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/po")
public class RequisitionController {
    private final RequisitionService svc;
    private final InternalRequisitionService internal;

    public RequisitionController(RequisitionService svc, InternalRequisitionService internal) {
        this.svc = svc;
        this.internal = internal;
    }

    public record SubmitInput(boolean emergency, String reason) {}

    @GetMapping("/requisitions")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> list(
            @RequestParam(required = false) RequisitionStatus status,
            @RequestParam(required = false) RequisitionType type,
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        return svc.list(status, type, ouId, q, page, pageSize);
    }

    @GetMapping("/requisitions/{id}")
    @RequirePermission(PoPerm.VIEW)
    public Map<String, Object> detail(@PathVariable long id) {
        return svc.detail(id);
    }

    @PostMapping("/requisitions")
    @RequirePermission(PoPerm.REQ_ENTER)
    public ResponseEntity<Requisition> create(@RequestBody RequisitionService.RequisitionInput i) {
        Requisition r = svc.create(i);
        return ResponseEntity.created(URI.create("/api/po/requisitions/" + r.getId())).body(r);
    }

    @PutMapping("/requisitions/{id}")
    @RequirePermission(PoPerm.REQ_ENTER)
    public Requisition update(@PathVariable long id, @RequestBody RequisitionService.RequisitionInput i) {
        return svc.update(id, i);
    }

    @PostMapping("/requisitions/{id}/submit")
    @RequirePermission(PoPerm.REQ_ENTER)
    public Requisition submit(@PathVariable long id, @RequestBody(required = false) SubmitInput i) {
        return svc.submit(id, i != null && i.emergency(), i == null ? null : i.reason());
    }

    @PostMapping("/requisitions/{id}/cancel")
    @RequirePermission(PoPerm.REQ_ENTER)
    public Requisition cancel(@PathVariable long id) {
        return svc.cancel(id);
    }

    @PostMapping("/requisition-lines/{id}/cancel")
    @RequirePermission(PoPerm.REQ_ENTER)
    public Requisition cancelLine(@PathVariable long id) {
        return svc.cancelLine(id);
    }

    @GetMapping("/requisition-lines/approved-open")
    @RequirePermission(PoPerm.VIEW)
    public List<Map<String, Object>> approvedOpen(
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) Long itemId,
            @RequestParam(required = false) String q
    ) {
        return svc.approvedOpen(ouId, itemId, q);
    }

    @PostMapping("/requisitions/{id}/internal-ship")
    @RequirePermission(PoPerm.REQ_ENTER)
    public Requisition shipInternal(@PathVariable long id, @RequestBody InternalRequisitionService.InternalMoveInput i) {
        return internal.shipInternal(id, i);
    }

    @PostMapping("/requisitions/{id}/internal-receive")
    @RequirePermission(PoPerm.REQ_ENTER)
    public Requisition receiveInternal(@PathVariable long id, @RequestBody InternalRequisitionService.InternalMoveInput i) {
        return internal.receiveInternal(id, i);
    }
}
