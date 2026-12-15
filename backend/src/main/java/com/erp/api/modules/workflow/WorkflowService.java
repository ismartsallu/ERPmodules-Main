package com.erp.api.modules.workflow;

import com.erp.api.modules.platform.AppUserRepository;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import com.erp.api.shared.Notifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class WorkflowService {
    private final WorkflowInstanceRepository instances;
    private final WorkflowStepRepository stepsRepo;
    private final ApprovalLimitRepository limitsRepo;
    private final ApprovalRuleRepository rulesRepo;
    private final AppUserRepository users;
    private final CurrentUser currentUser;
    private final Notifier notifier;
    private final WorkflowEmployeeProvider employees;
    private final List<WorkflowListener> listeners;

    public WorkflowService(
            WorkflowInstanceRepository instances,
            WorkflowStepRepository stepsRepo,
            ApprovalLimitRepository limitsRepo,
            ApprovalRuleRepository rulesRepo,
            AppUserRepository users,
            CurrentUser currentUser,
            Notifier notifier,
            WorkflowEmployeeProvider employees,
            List<WorkflowListener> listeners
    ) {
        this.instances = instances;
        this.stepsRepo = stepsRepo;
        this.limitsRepo = limitsRepo;
        this.rulesRepo = rulesRepo;
        this.users = users;
        this.currentUser = currentUser;
        this.notifier = notifier;
        this.employees = employees;
        this.listeners = listeners;
    }

    private long uid() {
        Long id = currentUser.getId();
        if (id == null) throw new ForbiddenException();
        return id;
    }

    public record CurrentStep(WorkflowInstance inst, WorkflowStep step) {}

    @Transactional
    public WorkflowInstance submit(String documentType, long documentId, BigDecimal amount, Long ouId, boolean emergency, String reason) {
        long submitterId = uid();
        if (emergency && (reason == null || reason.isBlank())) {
            throw new DomainException("A reason is required for an emergency approval.");
        }
        if (instances.existsByDocumentTypeAndDocumentIdAndStatus(documentType, documentId, InstanceStatus.Pending)) {
            throw new DomainException("This document is already awaiting approval.");
        }

        WorkflowInstance inst = new WorkflowInstance();
        inst.setDocumentType(documentType);
        inst.setDocumentId(documentId);
        inst.setAmount(amount);
        inst.setSubmittedBy(submitterId);
        inst.setEmergency(emergency);
        inst.setReason(reason);

        if (emergency) {
            inst.setStatus(InstanceStatus.Approved);
            instances.save(inst);
            complete(inst);
            return inst;
        }

        List<Long> approvers = buildChain(submitterId, documentType, amount, ouId);
        instances.save(inst);
        for (int n = 0; n < approvers.size(); n++) {
            WorkflowStep st = new WorkflowStep();
            st.setInstanceId(inst.getId());
            st.setSeq(n + 1);
            st.setApproverUserId(approvers.get(n));
            stepsRepo.save(st);
        }
        notifyApprover(inst, approvers.get(0));
        return inst;
    }

    private List<Long> buildChain(long submitter, String documentType, BigDecimal amount, Long ouId) {
        WorkflowEmployeeProvider.ChainNode me = employees.findActiveByUserId(submitter)
                .orElseThrow(() -> new DomainException("The submitting user has no employee record."));
        List<ApprovalLimit> limits = limitsRepo.findByDocumentType(documentType);

        List<Long> chain = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        seen.add(me.id());
        boolean found = false;
        Long cur = me.supervisorId();
        while (cur != null && seen.add(cur) && !found) {
            Optional<WorkflowEmployeeProvider.ChainNode> supOpt = employees.findById(cur);
            if (supOpt.isEmpty()) break;
            WorkflowEmployeeProvider.ChainNode sup = supOpt.get();
            if (sup.isActive() && sup.userId() != null) {
                chain.add(sup.userId());
                found = limits.stream().anyMatch(l ->
                        l.getJobTitle().equals(sup.jobTitle())
                                && l.getMinAmount().compareTo(amount) <= 0
                                && amount.compareTo(l.getMaxAmount()) <= 0);
            }
            cur = sup.supervisorId();
        }
        if (!found) {
            throw new DomainException("No approver with a sufficient approval limit was found in the supervisor chain.");
        }

        List<ApprovalRule> rules = rulesRepo.findByDocumentTypeOrderBySequenceAscIdAsc(documentType).stream()
                .filter(r -> r.getMinAmount().compareTo(amount) <= 0)
                .filter(r -> r.getMaxAmount() == null || amount.compareTo(r.getMaxAmount()) <= 0)
                .filter(r -> r.getOperatingUnitId() == null || r.getOperatingUnitId().equals(ouId))
                .toList();
        for (ApprovalRule r : rules) {
            if (!chain.contains(r.getApproverUserId())) chain.add(r.getApproverUserId());
        }
        return chain;
    }

    @Transactional
    public WorkflowInstance act(long stepId, String action, String comment, Long delegateTo) {
        long u = uid();
        WorkflowStep step = stepsRepo.findById(stepId).orElseThrow(() -> new DomainException("Step not found."));
        WorkflowInstance inst = instances.findById(step.getInstanceId()).orElseThrow(() -> new DomainException("Instance not found."));
        List<WorkflowStep> allSteps = stepsRepo.findByInstanceIdOrderBySeqAsc(inst.getId());
        WorkflowStep firstPending = allSteps.stream().filter(s -> s.getStatus() == StepStatus.Pending).findFirst().orElse(null);

        if (inst.getStatus() != InstanceStatus.Pending || step.getStatus() != StepStatus.Pending
                || firstPending == null || firstPending.getId() != step.getId()) {
            throw new DomainException("This step is not awaiting action.");
        }
        if (step.getApproverUserId() != u) throw new ForbiddenException();

        if ("delegate".equals(action)) {
            if (delegateTo == null || delegateTo == u || !users.existsById(delegateTo)) {
                throw new DomainException("Choose another valid user to delegate to.");
            }
            step.setDelegatedFrom(u);
            step.setApproverUserId(delegateTo);
            stepsRepo.save(step);
            notifyApprover(inst, delegateTo);
            return inst;
        }

        if (("reject".equals(action) || "return".equals(action)) && (comment == null || comment.isBlank())) {
            throw new DomainException("A comment is required.");
        }

        step.setStatus(switch (action) {
            case "approve" -> StepStatus.Approved;
            case "reject" -> StepStatus.Rejected;
            case "return" -> StepStatus.Returned;
            default -> throw new DomainException("Unknown action.");
        });
        step.setActedBy(u);
        step.setActedAt(Instant.now());
        step.setComment(comment);

        WorkflowStep next = allSteps.stream().filter(s -> s.getStatus() == StepStatus.Pending).findFirst().orElse(null);
        if ("approve".equals(action) && next != null) {
            stepsRepo.save(step);
            notifyApprover(inst, next.getApproverUserId());
            return inst;
        }
        for (WorkflowStep s : allSteps) {
            if (s.getStatus() == StepStatus.Pending) s.setStatus(StepStatus.Skipped);
        }
        stepsRepo.saveAll(allSteps);
        inst.setStatus(switch (step.getStatus()) {
            case Approved -> InstanceStatus.Approved;
            case Rejected -> InstanceStatus.Rejected;
            default -> InstanceStatus.Returned;
        });
        instances.save(inst);
        complete(inst);
        return inst;
    }

    private void complete(WorkflowInstance inst) {
        String outcome = inst.getStatus().name();
        notifier.notifyUser(inst.getSubmittedBy(),
                inst.getDocumentType() + " #" + inst.getDocumentId() + " " + outcome.toLowerCase(Locale.ROOT),
                "Your " + inst.getDocumentType() + " #" + inst.getDocumentId() + " was " + outcome.toLowerCase(Locale.ROOT) + ".",
                "/workflow/inbox");
        for (WorkflowListener l : listeners) {
            if (inst.getDocumentType().equals(l.documentType())) {
                l.onCompleted(inst.getDocumentId(), outcome);
            }
        }
    }

    private void notifyApprover(WorkflowInstance inst, long approver) {
        notifier.notifyUser(approver,
                "Approval needed: " + inst.getDocumentType() + " #" + inst.getDocumentId(),
                inst.getDocumentType() + " #" + inst.getDocumentId() + " for " + String.format("%,.2f", inst.getAmount()) + " is waiting for your approval.",
                "/workflow/inbox");
    }

    public int sendReminders(int olderThanDays) {
        Instant cutoff = Instant.now().minus(olderThanDays, ChronoUnit.DAYS);
        List<CurrentStep> due = currentSteps().stream().filter(x -> x.step().getCreatedAt().isBefore(cutoff)).toList();
        for (CurrentStep x : due) notifyApprover(x.inst(), x.step().getApproverUserId());
        return due.size();
    }

    public List<CurrentStep> currentSteps() {
        List<WorkflowInstance> pendingInst = instances.findByStatus(InstanceStatus.Pending);
        if (pendingInst.isEmpty()) return List.of();
        Map<Long, WorkflowInstance> instMap = new HashMap<>();
        for (WorkflowInstance i : pendingInst) instMap.put(i.getId(), i);
        List<WorkflowStep> allSteps = stepsRepo.findByInstanceIdInOrderBySeqAsc(new ArrayList<>(instMap.keySet()));
        Map<Long, WorkflowStep> firstPendingByInst = new LinkedHashMap<>();
        for (WorkflowStep s : allSteps) {
            if (s.getStatus() == StepStatus.Pending && !firstPendingByInst.containsKey(s.getInstanceId())) {
                firstPendingByInst.put(s.getInstanceId(), s);
            }
        }
        return firstPendingByInst.values().stream()
                .map(s -> new CurrentStep(instMap.get(s.getInstanceId()), s))
                .toList();
    }
}
