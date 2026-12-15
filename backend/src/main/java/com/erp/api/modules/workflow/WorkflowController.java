package com.erp.api.modules.workflow;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.AppUser;
import com.erp.api.modules.platform.AppUserRepository;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/workflow")
public class WorkflowController {
    private final WorkflowService wf;
    private final WorkflowInstanceRepository instances;
    private final WorkflowStepRepository stepsRepo;
    private final ApprovalLimitRepository limitsRepo;
    private final ApprovalRuleRepository rulesRepo;
    private final AppUserRepository users;
    private final AccessService access;
    private final CurrentUser currentUser;
    private final List<WorkflowListener> listeners;

    public WorkflowController(
            WorkflowService wf,
            WorkflowInstanceRepository instances,
            WorkflowStepRepository stepsRepo,
            ApprovalLimitRepository limitsRepo,
            ApprovalRuleRepository rulesRepo,
            AppUserRepository users,
            AccessService access,
            CurrentUser currentUser,
            List<WorkflowListener> listeners
    ) {
        this.wf = wf;
        this.instances = instances;
        this.stepsRepo = stepsRepo;
        this.limitsRepo = limitsRepo;
        this.rulesRepo = rulesRepo;
        this.users = users;
        this.access = access;
        this.currentUser = currentUser;
        this.listeners = listeners;
    }

    public record SubmitInput(
            @NotBlank @Size(max = 30) String documentType,
            long documentId,
            @NotNull @DecimalMin("0") BigDecimal amount,
            Long operatingUnitId,
            boolean emergency,
            String reason
    ) {}

    public record ActInput(String comment, Long delegateTo) {}

    public record LimitInput(
            @NotBlank @Size(max = 30) String documentType,
            @NotBlank @Size(max = 100) String jobTitle,
            @NotNull @DecimalMin("0") BigDecimal maxAmount,
            @DecimalMin("0") BigDecimal minAmount
    ) {}

    public record RuleInput(
            @NotBlank @Size(max = 30) String documentType,
            Long operatingUnitId,
            @NotNull @DecimalMin("0") BigDecimal minAmount,
            long approverUserId,
            int sequence,
            @DecimalMin("0") BigDecimal maxAmount
    ) {}

    public record MyTaskDto(long stepId, long instanceId, String documentType, long documentId, BigDecimal amount, String submittedBy, Instant since) {}

    public record StepDetailDto(long id, int seq, long approverUserId, String approverName, String status, Long actedBy, Instant actedAt, String comment, Long delegatedFrom) {}

    public record InstanceDetailDto(long id, String documentType, long documentId, BigDecimal amount, String status, long submittedBy, boolean emergency, String reason, Instant createdAt, List<StepDetailDto> steps) {}

    @PostMapping("/submit")
    @RequirePermission(WorkflowPerm.USE)
    public WorkflowInstance submit(@Valid @RequestBody SubmitInput i) {
        if (i.emergency() && !access.can(WorkflowPerm.EMERGENCY)) throw new ForbiddenException();
        return wf.submit(i.documentType(), i.documentId(), i.amount(), i.operatingUnitId(), i.emergency(), i.reason());
    }

    @GetMapping("/my-tasks")
    @RequirePermission(WorkflowPerm.USE)
    public List<MyTaskDto> myTasks() {
        Long me = currentUser.getId();
        Map<Long, String> userNames = new HashMap<>();
        users.findAll().forEach(u -> userNames.put(u.getId(), u.getFullName()));
        return wf.currentSteps().stream()
                .filter(x -> me != null && x.step().getApproverUserId() == me)
                .sorted(Comparator.comparing(x -> x.step().getCreatedAt()))
                .map(x -> new MyTaskDto(
                        x.step().getId(),
                        x.inst().getId(),
                        x.inst().getDocumentType(),
                        x.inst().getDocumentId(),
                        x.inst().getAmount(),
                        userNames.getOrDefault(x.inst().getSubmittedBy(), ""),
                        x.step().getCreatedAt()))
                .toList();
    }

    @GetMapping("/instances/{id}")
    @RequirePermission(WorkflowPerm.USE)
    public InstanceDetailDto getInstance(@PathVariable long id) {
        WorkflowInstance inst = instances.findById(id).orElseThrow(NotFoundException::new);
        return detail(inst);
    }

    @GetMapping("/history")
    @RequirePermission(WorkflowPerm.USE)
    public List<InstanceDetailDto> history(@RequestParam String documentType, @RequestParam long documentId) {
        return instances.findByDocumentTypeAndDocumentIdOrderByIdDesc(documentType, documentId).stream()
                .map(this::detail)
                .toList();
    }

    @PostMapping("/steps/{id}/{action}")
    @RequirePermission(WorkflowPerm.USE)
    public WorkflowInstance act(@PathVariable long id, @PathVariable String action, @RequestBody(required = false) ActInput i) {
        if (!Set.of("approve", "reject", "return", "delegate").contains(action)) {
            throw new DomainException("Unknown action.");
        }
        return wf.act(id, action, i == null ? null : i.comment(), i == null ? null : i.delegateTo());
    }

    @GetMapping("/limits")
    @RequirePermission(WorkflowPerm.ADMIN)
    public List<ApprovalLimit> listLimits() {
        return limitsRepo.findAllByOrderByIdAsc();
    }

    @PostMapping("/limits")
    @RequirePermission(WorkflowPerm.ADMIN)
    public ResponseEntity<ApprovalLimit> createLimit(@Valid @RequestBody LimitInput i) {
        ApprovalLimit e = new ApprovalLimit();
        applyLimit(i, e);
        limitsRepo.save(e);
        return ResponseEntity.created(URI.create("/api/workflow/limits/" + e.getId())).body(e);
    }

    @PutMapping("/limits/{id}")
    @RequirePermission(WorkflowPerm.ADMIN)
    public ApprovalLimit updateLimit(@PathVariable long id, @Valid @RequestBody LimitInput i) {
        ApprovalLimit e = limitsRepo.findById(id).orElseThrow(NotFoundException::new);
        applyLimit(i, e);
        return limitsRepo.save(e);
    }

    @DeleteMapping("/limits/{id}")
    @RequirePermission(WorkflowPerm.ADMIN)
    public ResponseEntity<Void> deleteLimit(@PathVariable long id) {
        ApprovalLimit e = limitsRepo.findById(id).orElseThrow(NotFoundException::new);
        limitsRepo.delete(e);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/rules")
    @RequirePermission(WorkflowPerm.ADMIN)
    public List<ApprovalRule> listRules() {
        return rulesRepo.findAllByOrderByIdAsc();
    }

    @PostMapping("/rules")
    @RequirePermission(WorkflowPerm.ADMIN)
    public ResponseEntity<ApprovalRule> createRule(@Valid @RequestBody RuleInput i) {
        ApprovalRule e = new ApprovalRule();
        applyRule(i, e);
        rulesRepo.save(e);
        return ResponseEntity.created(URI.create("/api/workflow/rules/" + e.getId())).body(e);
    }

    @PutMapping("/rules/{id}")
    @RequirePermission(WorkflowPerm.ADMIN)
    public ApprovalRule updateRule(@PathVariable long id, @Valid @RequestBody RuleInput i) {
        ApprovalRule e = rulesRepo.findById(id).orElseThrow(NotFoundException::new);
        applyRule(i, e);
        return rulesRepo.save(e);
    }

    @DeleteMapping("/rules/{id}")
    @RequirePermission(WorkflowPerm.ADMIN)
    public ResponseEntity<Void> deleteRule(@PathVariable long id) {
        ApprovalRule e = rulesRepo.findById(id).orElseThrow(NotFoundException::new);
        rulesRepo.delete(e);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/document-types")
    @RequirePermission(WorkflowPerm.ADMIN)
    public List<String> documentTypes() {
        return listeners.stream().map(WorkflowListener::documentType).distinct().sorted().toList();
    }

    private void applyLimit(LimitInput i, ApprovalLimit e) {
        BigDecimal min = i.minAmount() != null ? i.minAmount() : BigDecimal.ZERO;
        if (min.compareTo(i.maxAmount()) > 0) throw new DomainException("Min amount cannot be more than max amount.");
        e.setDocumentType(i.documentType());
        e.setJobTitle(i.jobTitle());
        e.setMinAmount(min);
        e.setMaxAmount(i.maxAmount());
    }

    private void applyRule(RuleInput i, ApprovalRule e) {
        if (i.maxAmount() != null && i.minAmount().compareTo(i.maxAmount()) > 0) {
            throw new DomainException("Min amount cannot be more than max amount.");
        }
        e.setDocumentType(i.documentType());
        e.setOperatingUnitId(i.operatingUnitId());
        e.setMinAmount(i.minAmount());
        e.setMaxAmount(i.maxAmount());
        e.setApproverUserId(i.approverUserId());
        e.setSequence(i.sequence());
    }

    private InstanceDetailDto detail(WorkflowInstance inst) {
        Map<Long, String> names = new HashMap<>();
        for (AppUser u : users.findAll()) names.put(u.getId(), u.getFullName());
        List<StepDetailDto> stepDtos = stepsRepo.findByInstanceIdOrderBySeqAsc(inst.getId()).stream()
                .map(s -> new StepDetailDto(
                        s.getId(), s.getSeq(), s.getApproverUserId(), names.getOrDefault(s.getApproverUserId(), ""),
                        s.getStatus().name(), s.getActedBy(), s.getActedAt(), s.getComment(), s.getDelegatedFrom()))
                .toList();
        return new InstanceDetailDto(
                inst.getId(), inst.getDocumentType(), inst.getDocumentId(), inst.getAmount(),
                inst.getStatus().name(), inst.getSubmittedBy(), inst.isEmergency(), inst.getReason(), inst.getCreatedAt(), stepDtos);
    }
}
