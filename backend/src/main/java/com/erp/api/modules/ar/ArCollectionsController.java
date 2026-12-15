package com.erp.api.modules.ar;

import com.erp.api.security.RequirePermission;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ar")
public class ArCollectionsController {
    private final DunningService dunning;
    private final DisputeService disputes;
    private final CollectionService collections;
    private final PaymentPlanService plans;

    public ArCollectionsController(
            DunningService dunning,
            DisputeService disputes,
            CollectionService collections,
            PaymentPlanService plans
    ) {
        this.dunning = dunning;
        this.disputes = disputes;
        this.collections = collections;
        this.plans = plans;
    }

    @GetMapping("/dunning-levels")
    @RequirePermission(ArPerm.VIEW)
    public List<DunningLevel> listDunningLevels() {
        return dunning.listLevels();
    }

    @PostMapping("/dunning-levels")
    @RequirePermission(ArPerm.SETUP)
    public ResponseEntity<DunningLevel> createDunningLevel(@RequestBody DunningService.DunningLevelInput i) {
        DunningLevel l = dunning.saveLevel(i, null);
        return ResponseEntity.created(URI.create("/api/ar/dunning-levels/" + l.getId())).body(l);
    }

    @PutMapping("/dunning-levels/{id}")
    @RequirePermission(ArPerm.SETUP)
    public DunningLevel updateDunningLevel(@PathVariable long id, @RequestBody DunningService.DunningLevelInput i) {
        return dunning.saveLevel(i, id);
    }

    @GetMapping("/dunning-runs")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> listDunningRuns(@RequestParam(defaultValue = "50") int take) {
        return dunning.listRuns(take);
    }

    @PostMapping("/dunning-runs")
    @RequirePermission(ArPerm.COLLECTIONS)
    public ResponseEntity<Map<String, Object>> createDunningRun(@RequestBody DunningService.DunningRunInput i) {
        DunningRun r = dunning.createRun(i);
        return ResponseEntity.created(URI.create("/api/ar/dunning-runs/" + r.getId())).body(dunning.runDetail(r.getId()));
    }

    @GetMapping("/dunning-runs/{id}")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> dunningRunDetail(@PathVariable long id) {
        return dunning.runDetail(id);
    }

    @PostMapping("/dunning-runs/{id}/send")
    @RequirePermission(ArPerm.COLLECTIONS)
    public Map<String, Object> sendDunningRun(@PathVariable long id) {
        Map<String, Integer> res = dunning.send(id);
        return Map.of("result", res, "detail", dunning.runDetail(id));
    }

    @PostMapping("/dunning-runs/{id}/cancel")
    @RequirePermission(ArPerm.COLLECTIONS)
    public Map<String, Object> cancelDunningRun(@PathVariable long id) {
        dunning.cancelRun(id);
        return dunning.runDetail(id);
    }

    @GetMapping("/dunning-runs/letters/{id}/pdf")
    @RequirePermission(ArPerm.VIEW)
    public ResponseEntity<byte[]> dunningLetterPdf(@PathVariable long id) {
        DunningService.PdfFile pf = dunning.pdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + pf.fileName() + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pf.bytes());
    }

    @GetMapping("/disputes/categories")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, String>> disputeCategories() {
        return disputes.categories();
    }

    @GetMapping("/disputes")
    @RequirePermission(ArPerm.VIEW)
    public Map<String, Object> listDisputes(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long transactionId,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long ouId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "25") int pageSize
    ) {
        return disputes.list(status, customerId, transactionId, category, ouId, page, pageSize);
    }

    @PostMapping("/disputes")
    @RequirePermission(ArPerm.COLLECTIONS)
    public ResponseEntity<ArDispute> openDispute(@RequestBody DisputeService.DisputeInput i) {
        ArDispute d = disputes.open(i);
        return ResponseEntity.created(URI.create("/api/ar/disputes/" + d.getId())).body(d);
    }

    @PostMapping("/disputes/{id}/resolve")
    @RequirePermission(ArPerm.COLLECTIONS)
    public ArDispute resolveDispute(@PathVariable long id, @RequestBody DisputeService.ResolveDisputeInput i) {
        return disputes.resolve(id, i);
    }

    @PostMapping("/disputes/{id}/reject")
    @RequirePermission(ArPerm.COLLECTIONS)
    public ArDispute rejectDispute(@PathVariable long id, @RequestBody DisputeService.RejectDisputeInput i) {
        return disputes.reject(id, i);
    }

    @GetMapping("/collections/activities")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> listActivities(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long collectorUserId,
            @RequestParam(required = false) Boolean openFollowUps,
            @RequestParam(required = false) LocalDate dueBy,
            @RequestParam(defaultValue = "100") int take
    ) {
        return collections.list(customerId, collectorUserId, openFollowUps, dueBy, take);
    }

    @PostMapping("/collections/activities")
    @RequirePermission(ArPerm.COLLECTIONS)
    public ResponseEntity<CollectionActivity> logActivity(@RequestBody CollectionService.ActivityInput i) {
        CollectionActivity a = collections.log(i);
        return ResponseEntity.created(URI.create("/api/ar/collections/activities")).body(a);
    }

    @PostMapping("/collections/activities/{id}/done")
    @RequirePermission(ArPerm.COLLECTIONS)
    public CollectionActivity markActivityDone(@PathVariable long id) {
        return collections.markDone(id);
    }

    @GetMapping("/collections/worklist")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> worklist(
            @RequestParam(required = false) Long collectorUserId,
            @RequestParam(required = false) Long ouId,
            @RequestParam(required = false) LocalDate asOf
    ) {
        return collections.worklist(collectorUserId, ouId, asOf);
    }

    @GetMapping("/collections/collectors")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> collectors() {
        return collections.collectors();
    }

    @GetMapping("/payment-plans")
    @RequirePermission(ArPerm.VIEW)
    public List<Map<String, Object>> listPaymentPlans(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) String status
    ) {
        return plans.list(customerId, status);
    }

    @PostMapping("/payment-plans")
    @RequirePermission(ArPerm.COLLECTIONS)
    public ResponseEntity<ArPaymentPlan> createPaymentPlan(@RequestBody PaymentPlanService.PaymentPlanInput i) {
        ArPaymentPlan p = plans.create(i);
        return ResponseEntity.created(URI.create("/api/ar/payment-plans/" + p.getId())).body(p);
    }

    @PostMapping("/payment-plans/{id}/cancel")
    @RequirePermission(ArPerm.COLLECTIONS)
    public ResponseEntity<Void> cancelPaymentPlan(@PathVariable long id) {
        plans.cancel(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/payment-plans/evaluate")
    @RequirePermission(ArPerm.COLLECTIONS)
    public Map<String, Integer> evaluatePaymentPlans(@RequestParam(required = false) LocalDate asOf) {
        return Map.of("changed", plans.evaluate(asOf));
    }
}
