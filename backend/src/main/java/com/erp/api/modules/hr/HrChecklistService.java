package com.erp.api.modules.hr;

import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
public class HrChecklistService {
    public record ChecklistTaskInput(String title, Long assigneeUserId, int dueOffsetDays, boolean requiresAcknowledgement) {}
    public record ChecklistTemplateInput(String code, String name, ChecklistKind kind,
                                         @JsonProperty("isActive") Boolean isActive, List<ChecklistTaskInput> tasks) {}
    public record OpenChecklistInput(Long templateId) {}
    public record ChecklistTaskNoteInput(String notes) {}

    private final ChecklistTemplateRepository templates;
    private final ChecklistTemplateTaskRepository templateTasks;
    private final EmployeeChecklistRepository checklists;
    private final EmployeeChecklistTaskRepository checklistTasks;
    private final EmployeeRepository employees;
    private final EmployeeAssetRepository assets;
    private final OperatingUnitRepository ous;
    private final AccessService access;
    private final CurrentUser currentUser;

    public HrChecklistService(
            ChecklistTemplateRepository templates,
            ChecklistTemplateTaskRepository templateTasks,
            EmployeeChecklistRepository checklists,
            EmployeeChecklistTaskRepository checklistTasks,
            EmployeeRepository employees,
            EmployeeAssetRepository assets,
            OperatingUnitRepository ous,
            AccessService access,
            CurrentUser currentUser
    ) {
        this.templates = templates;
        this.templateTasks = templateTasks;
        this.checklists = checklists;
        this.checklistTasks = checklistTasks;
        this.employees = employees;
        this.assets = assets;
        this.ous = ous;
        this.access = access;
        this.currentUser = currentUser;
    }

    @Transactional
    public ChecklistTemplate saveTemplate(ChecklistTemplateInput i, Long id) {
        ChecklistTemplate t = id == null ? new ChecklistTemplate()
                : templates.findById(id).orElseThrow(() -> new DomainException("Template not found."));
        ChecklistKind kind = i.kind() == null ? ChecklistKind.Onboarding : i.kind();
        boolean active = i.isActive() == null || i.isActive();
        if (id != null && t.getKind() != kind && checklists.existsByTemplateId(t.getId())) {
            throw new DomainException("The kind of a template already in use cannot change.");
        }
        t.setCode(i.code().trim());
        t.setName(i.name().trim());
        t.setKind(kind);
        t.setActive(active);
        t = templates.saveAndFlush(t);

        if (active) {
            for (ChecklistTemplate o : templates.findByKindAndIsActiveTrueOrderByIdAsc(kind)) {
                if (!Objects.equals(o.getId(), t.getId())) {
                    o.setActive(false);
                    templates.save(o);
                }
            }
        }
        if (i.tasks() != null) {
            templateTasks.deleteByTemplateId(t.getId());
            templateTasks.flush();
            int n = 1;
            for (ChecklistTaskInput k : i.tasks()) {
                ChecklistTemplateTask row = new ChecklistTemplateTask();
                row.setTemplateId(t.getId());
                row.setSeq(n++);
                row.setTitle(k.title().trim());
                row.setAssigneeUserId(k.assigneeUserId());
                row.setDueOffsetDays(k.dueOffsetDays());
                row.setRequiresAcknowledgement(k.requiresAcknowledgement());
                templateTasks.save(row);
            }
        }
        return t;
    }

    public List<Map<String, Object>> listTemplates() {
        return templates.findAllByOrderByKindAscCodeAsc().stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("code", t.getCode());
            m.put("name", t.getName());
            m.put("kind", t.getKind().name());
            m.put("isActive", t.isActive());
            m.put("tasks", templateTasks.countByTemplateId(t.getId()));
            return m;
        }).toList();
    }

    public Map<String, Object> templateDetail(long id) {
        ChecklistTemplate t = templates.findById(id).orElse(null);
        if (t == null) return null;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", t.getId());
        m.put("code", t.getCode());
        m.put("name", t.getName());
        m.put("kind", t.getKind().name());
        m.put("isActive", t.isActive());
        m.put("tasks", templateTasks.findByTemplateIdOrderBySeqAsc(id));
        return m;
    }

    @Transactional
    public EmployeeChecklist open(Employee e, ChecklistKind kind, Long templateId, LocalDate baseDate) {
        ChecklistTemplate t;
        if (templateId != null) {
            t = templates.findById(templateId).orElseThrow(() -> new DomainException("Template not found."));
        } else {
            List<ChecklistTemplate> active = templates.findByKindAndIsActiveTrueOrderByIdAsc(kind);
            if (active.isEmpty()) return null;
            t = active.get(0);
        }
        if (!t.isActive()) throw new DomainException("Template is inactive.");
        EmployeeChecklist existing = checklists.findByEmployeeIdAndKindAndStatus(e.getId(), t.getKind(), ChecklistStatus.Open).orElse(null);
        if (existing != null) {
            if (templateId == null) return existing;
            throw new DomainException(t.getKind() + " checklist is already open for this employee.");
        }

        EmployeeChecklist cl = new EmployeeChecklist();
        cl.setEmployeeId(e.getId());
        cl.setTemplateId(t.getId());
        cl.setKind(t.getKind());
        cl.setStatus(ChecklistStatus.Open);
        cl = checklists.saveAndFlush(cl);

        for (ChecklistTemplateTask k : templateTasks.findByTemplateIdOrderBySeqAsc(t.getId())) {
            EmployeeChecklistTask task = new EmployeeChecklistTask();
            task.setChecklistId(cl.getId());
            task.setSeq(k.getSeq());
            task.setTitle(k.getTitle());
            task.setAssigneeUserId(k.getAssigneeUserId());
            task.setDueDate(baseDate.plusDays(k.getDueOffsetDays()));
            task.setRequiresAcknowledgement(k.isRequiresAcknowledgement());
            checklistTasks.save(task);
        }
        return cl;
    }

    public List<Map<String, Object>> forEmployee(long employeeId) {
        List<EmployeeChecklist> cls = checklists.findByEmployeeIdOrderByIdDesc(employeeId);
        if (cls.isEmpty()) return List.of();
        List<Long> ids = cls.stream().map(EmployeeChecklist::getId).toList();
        Map<Long, List<EmployeeChecklistTask>> tasksByCl = new HashMap<>();
        checklistTasks.findByChecklistIdInOrderBySeqAsc(ids)
                .forEach(t -> tasksByCl.computeIfAbsent(t.getChecklistId(), k -> new ArrayList<>()).add(t));

        return cls.stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("kind", c.getKind().name());
            m.put("status", c.getStatus().name());
            m.put("completedAt", c.getCompletedAt());
            m.put("templateId", c.getTemplateId());
            m.put("tasks", tasksByCl.getOrDefault(c.getId(), List.of()));
            return m;
        }).toList();
    }

    public List<Map<String, Object>> openList(ChecklistStatus status) {
        HrRules.VisibleScope vis = HrRules.visibleCore(ous, access, HrPerm.VIEW);
        Map<Long, Employee> empMap = new HashMap<>();
        employees.findAll().forEach(e -> {
            if (vis.canSee(e)) empMap.put(e.getId(), e);
        });
        List<EmployeeChecklist> rows = checklists.findByStatusOrderByIdDesc(status);
        List<Long> cids = rows.stream().map(EmployeeChecklist::getId).toList();
        Map<Long, List<EmployeeChecklistTask>> tasksByCl = new HashMap<>();
        if (!cids.isEmpty()) {
            checklistTasks.findByChecklistIdInOrderBySeqAsc(cids)
                    .forEach(t -> tasksByCl.computeIfAbsent(t.getChecklistId(), k -> new ArrayList<>()).add(t));
        }

        List<Map<String, Object>> out = new ArrayList<>();
        for (EmployeeChecklist c : rows) {
            Employee e = empMap.get(c.getEmployeeId());
            if (e == null) continue;
            List<EmployeeChecklistTask> ks = tasksByCl.getOrDefault(c.getId(), List.of());
            long done = ks.stream().filter(k -> k.getStatus() != ChecklistTaskStatus.Pending).count();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("kind", c.getKind().name());
            m.put("status", c.getStatus().name());
            m.put("employeeId", c.getEmployeeId());
            m.put("employeeNumber", e.getEmployeeNumber());
            m.put("fullName", e.getFullName());
            m.put("total", ks.size());
            m.put("done", done);
            out.add(m);
        }
        return out;
    }

    @Transactional
    public EmployeeChecklistTask resolveTask(long taskId, ChecklistTaskStatus to, String notes) {
        EmployeeChecklistTask task = checklistTasks.findById(taskId).orElse(null);
        if (task == null) return null;
        EmployeeChecklist cl = checklists.findById(task.getChecklistId())
                .orElseThrow(() -> new DomainException("Checklist not found."));
        Employee emp = employees.findById(cl.getEmployeeId())
                .orElseThrow(() -> new DomainException("Employee not found."));
        if (task.getAssigneeUserId() == null || !Objects.equals(task.getAssigneeUserId(), currentUser.getId())) {
            HrRules.ensureEmployeeCore(access, HrPerm.MANAGE, emp);
        }
        if (cl.getStatus() != ChecklistStatus.Open) throw new DomainException("The checklist is not open.");
        if (task.getStatus() != ChecklistTaskStatus.Pending) throw new DomainException("The task is already resolved.");
        if (to == ChecklistTaskStatus.Done && task.isRequiresAcknowledgement()) {
            throw new DomainException("This task must be acknowledged by the employee in self-service.");
        }
        markResolved(task, to, notes);
        checklistTasks.save(task);
        tryComplete(cl, emp, true, task.getId());
        return task;
    }

    @Transactional
    public EmployeeChecklistTask acknowledge(long taskId) {
        Long uid = currentUser.getId();
        if (uid == null) return null;
        Employee emp = employees.findByUserId(uid).orElse(null);
        if (emp == null) return null;
        EmployeeChecklistTask task = checklistTasks.findById(taskId).orElse(null);
        if (task == null) return null;
        EmployeeChecklist cl = checklists.findById(task.getChecklistId()).orElse(null);
        if (cl == null || cl.getEmployeeId() != emp.getId()) return null;
        if (!task.isRequiresAcknowledgement()) throw new DomainException("This task does not need an acknowledgement.");
        if (cl.getStatus() != ChecklistStatus.Open) throw new DomainException("The checklist is not open.");
        if (task.getStatus() != ChecklistTaskStatus.Pending) throw new DomainException("The task is already resolved.");
        markResolved(task, ChecklistTaskStatus.Done, null);
        checklistTasks.save(task);
        tryComplete(cl, emp, false, task.getId());
        return task;
    }

    private void markResolved(EmployeeChecklistTask t, ChecklistTaskStatus to, String notes) {
        t.setStatus(to);
        t.setCompletedByUserId(currentUser.getId());
        t.setCompletedAt(Instant.now());
        t.setNotes(notes);
    }

    private void tryComplete(EmployeeChecklist cl, Employee emp, boolean strict, long changedTaskId) {
        boolean pending = changedTaskId == 0
                ? checklistTasks.existsByChecklistIdAndStatus(cl.getId(), ChecklistTaskStatus.Pending)
                : checklistTasks.existsByChecklistIdAndIdNotAndStatus(cl.getId(), changedTaskId, ChecklistTaskStatus.Pending);
        if (pending) return;
        if (cl.getKind() == ChecklistKind.Offboarding) {
            List<String> openAssets = assets.findByEmployeeIdAndReturnedOnIsNull(emp.getId()).stream()
                    .map(EmployeeAsset::getDescription).toList();
            if (!openAssets.isEmpty()) {
                if (strict) throw new DomainException("Offboarding cannot complete while assets are unreturned: " + String.join(", ", openAssets) + ".");
                return;
            }
        }
        cl.setStatus(ChecklistStatus.Completed);
        cl.setCompletedAt(Instant.now());
        checklists.save(cl);
    }

    @Transactional
    public EmployeeChecklist complete(long id) {
        EmployeeChecklist cl = checklists.findById(id).orElse(null);
        if (cl == null) return null;
        Employee emp = employees.findById(cl.getEmployeeId()).orElse(null);
        if (emp == null) return null;
        HrRules.ensureEmployeeCore(access, HrPerm.MANAGE, emp);
        if (cl.getStatus() != ChecklistStatus.Open) throw new DomainException("The checklist is not open.");
        if (checklistTasks.existsByChecklistIdAndStatus(id, ChecklistTaskStatus.Pending)) {
            throw new DomainException("Resolve every task first.");
        }
        tryComplete(cl, emp, true, 0);
        return cl;
    }

    @Transactional
    public EmployeeChecklist cancel(long id) {
        EmployeeChecklist cl = checklists.findById(id).orElse(null);
        if (cl == null) return null;
        Employee emp = employees.findById(cl.getEmployeeId()).orElse(null);
        if (emp == null) return null;
        HrRules.ensureEmployeeCore(access, HrPerm.MANAGE, emp);
        if (cl.getStatus() != ChecklistStatus.Open) throw new DomainException("The checklist is not open.");
        cl.setStatus(ChecklistStatus.Cancelled);
        return checklists.save(cl);
    }
}
