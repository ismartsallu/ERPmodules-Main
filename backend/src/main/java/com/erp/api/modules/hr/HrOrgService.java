package com.erp.api.modules.hr;

import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
public class HrOrgService {
    public record DepartmentInput(String code, String name, String nameAr, Long parentId,
                                  Long managerEmployeeId, Long operatingUnitId, String costCentre,
                                  @JsonProperty("isActive") Boolean isActive) {}

    public record JobInput(String code, String name, String nameAr, Long gradeId,
                           @JsonProperty("isActive") Boolean isActive) {}

    public record GradeInput(String code, String name, BigDecimal minSalary, BigDecimal maxSalary,
                             @JsonProperty("isActive") Boolean isActive) {}

    public record EmpNode(long id, String employeeNumber, String fullName, String jobTitle,
                          String department, EmployeeStatus status, List<EmpNode> children) {}

    public record DeptNode(long id, String code, String name, Long managerEmployeeId,
                           String manager, int headcount, boolean isActive, List<DeptNode> children) {}

    private final DepartmentRepository departments;
    private final JobRepository jobs;
    private final GradeRepository grades;
    private final EmployeeRepository employees;
    private final EmployeeDocumentRepository docs;
    private final EmployeeAssetRepository assets;
    private final EmployeeChecklistRepository checklists;
    private final EmployeeChecklistTaskRepository checklistTasks;
    private final OperatingUnitRepository ous;
    private final AccessService access;
    private final CurrentUser currentUser;

    public HrOrgService(
            DepartmentRepository departments,
            JobRepository jobs,
            GradeRepository grades,
            EmployeeRepository employees,
            EmployeeDocumentRepository docs,
            EmployeeAssetRepository assets,
            EmployeeChecklistRepository checklists,
            EmployeeChecklistTaskRepository checklistTasks,
            OperatingUnitRepository ous,
            AccessService access,
            CurrentUser currentUser
    ) {
        this.departments = departments;
        this.jobs = jobs;
        this.grades = grades;
        this.employees = employees;
        this.docs = docs;
        this.assets = assets;
        this.checklists = checklists;
        this.checklistTasks = checklistTasks;
        this.ous = ous;
        this.access = access;
        this.currentUser = currentUser;
    }

    @Transactional
    public Department saveDepartment(DepartmentInput i, Long id) {
        Department d = id == null ? new Department()
                : departments.findById(id).orElseThrow(() -> new DomainException("Department not found."));
        boolean active = i.isActive() == null || i.isActive();
        if (i.parentId() != null) {
            if (!departments.existsById(i.parentId())) throw new DomainException("Parent department not found.");
            Long cur = i.parentId();
            while (cur != null) {
                if (Objects.equals(cur, id)) throw new DomainException("Department hierarchy cannot contain a loop.");
                cur = departments.findById(cur).map(Department::getParentId).orElse(null);
            }
        }
        if (i.managerEmployeeId() != null && !employees.existsById(i.managerEmployeeId())) {
            throw new DomainException("Manager employee not found.");
        }
        if (id != null && d.isActive() && !active) {
            if (employees.existsByDepartmentIdAndStatusNot(d.getId(), EmployeeStatus.Terminated)) {
                throw new DomainException("The department still has employees; move them first.");
            }
            if (departments.existsByParentIdAndIsActiveTrue(d.getId())) {
                throw new DomainException("The department still has active sub-departments.");
            }
        }
        d.setCode(i.code().trim());
        d.setName(i.name().trim());
        d.setNameAr(clean(i.nameAr()));
        d.setParentId(i.parentId());
        d.setManagerEmployeeId(i.managerEmployeeId());
        d.setOperatingUnitId(i.operatingUnitId());
        d.setCostCentre(clean(i.costCentre()));
        d.setActive(active);
        return departments.save(d);
    }

    @Transactional
    public Job saveJob(JobInput i, Long id) {
        Job j = id == null ? new Job()
                : jobs.findById(id).orElseThrow(() -> new DomainException("Job not found."));
        if (i.gradeId() != null && !grades.existsById(i.gradeId())) throw new DomainException("Grade not found.");
        j.setCode(i.code().trim());
        j.setName(i.name().trim());
        j.setNameAr(clean(i.nameAr()));
        j.setGradeId(i.gradeId());
        j.setActive(i.isActive() == null || i.isActive());
        return jobs.save(j);
    }

    @Transactional
    public Grade saveGrade(GradeInput i, Long id) {
        BigDecimal min = i.minSalary() == null ? BigDecimal.ZERO : i.minSalary();
        BigDecimal max = i.maxSalary() == null ? BigDecimal.ZERO : i.maxSalary();
        if (min.compareTo(max) > 0) throw new DomainException("Minimum salary cannot exceed the maximum.");
        Grade g = id == null ? new Grade()
                : grades.findById(id).orElseThrow(() -> new DomainException("Grade not found."));
        g.setCode(i.code().trim());
        g.setName(i.name().trim());
        g.setMinSalary(min);
        g.setMaxSalary(max);
        g.setActive(i.isActive() == null || i.isActive());
        return grades.save(g);
    }

    public Map<String, Object> orgChart() {
        HrRules.VisibleScope vis = HrRules.visibleCore(ous, access, HrPerm.VIEW);
        List<Department> allDepts = departments.findAllByOrderByCodeAsc();
        Map<Long, String> deptNames = new HashMap<>();
        allDepts.forEach(d -> deptNames.put(d.getId(), d.getName()));

        List<Employee> allEmps = employees.findAllByOrderByEmployeeNumberAsc();
        Map<Long, String> allEmpNames = new HashMap<>();
        allEmps.forEach(e -> allEmpNames.put(e.getId(), e.getFullName()));

        List<Employee> visibleEmps = allEmps.stream()
                .filter(vis::canSee)
                .filter(e -> e.getStatus() != EmployeeStatus.Terminated)
                .toList();

        Map<Long, EmpNode> nodes = new LinkedHashMap<>();
        for (Employee e : visibleEmps) {
            String dName = e.getDepartmentId() == null ? null : deptNames.get(e.getDepartmentId());
            nodes.put(e.getId(), new EmpNode(e.getId(), e.getEmployeeNumber(), e.getFullName(),
                    e.getJobTitle(), dName, e.getStatus(), new ArrayList<>()));
        }
        List<EmpNode> roots = new ArrayList<>();
        for (Employee e : visibleEmps) {
            EmpNode node = nodes.get(e.getId());
            EmpNode parent = e.getSupervisorId() == null ? null : nodes.get(e.getSupervisorId());
            if (parent != null) parent.children().add(node);
            else roots.add(node);
        }

        Map<Long, Integer> counts = new HashMap<>();
        for (Employee e : visibleEmps) {
            if (e.getDepartmentId() != null) counts.merge(e.getDepartmentId(), 1, Integer::sum);
        }
        Map<Long, DeptNode> dn = new LinkedHashMap<>();
        for (Department d : allDepts) {
            String mgr = d.getManagerEmployeeId() == null ? null : allEmpNames.get(d.getManagerEmployeeId());
            dn.put(d.getId(), new DeptNode(d.getId(), d.getCode(), d.getName(), d.getManagerEmployeeId(),
                    mgr, counts.getOrDefault(d.getId(), 0), d.isActive(), new ArrayList<>()));
        }
        List<DeptNode> droots = new ArrayList<>();
        for (Department d : allDepts) {
            DeptNode node = dn.get(d.getId());
            DeptNode parent = d.getParentId() == null ? null : dn.get(d.getParentId());
            if (parent != null) parent.children().add(node);
            else droots.add(node);
        }
        return Map.of("employees", roots, "departments", droots);
    }

    public Map<String, Object> selfProfile() {
        Long uid = currentUser.getId();
        if (uid == null) return null;
        Employee e = employees.findByUserId(uid).orElse(null);
        if (e == null) return null;

        String dept = e.getDepartmentId() == null ? null : departments.findById(e.getDepartmentId()).map(Department::getName).orElse(null);
        String sup = e.getSupervisorId() == null ? null : employees.findById(e.getSupervisorId()).map(Employee::getFullName).orElse(null);

        List<EmployeeDocument> docList = docs.findByEmployeeId(e.getId()).stream()
                .sorted(Comparator.comparing(EmployeeDocument::getExpiryDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        List<EmployeeAsset> assetList = assets.findByEmployeeIdOrderByAssignedOnDesc(e.getId()).stream()
                .sorted(Comparator.comparing((EmployeeAsset a) -> a.getReturnedOn() != null)
                        .thenComparing(EmployeeAsset::getAssignedOn, Comparator.reverseOrder()))
                .toList();

        List<EmployeeChecklist> openCls = checklists.findByEmployeeIdOrderByIdDesc(e.getId()).stream()
                .filter(c -> c.getStatus() == ChecklistStatus.Open).toList();
        Map<Long, EmployeeChecklist> clMap = new HashMap<>();
        openCls.forEach(c -> clMap.put(c.getId(), c));
        List<Map<String, Object>> tasks = new ArrayList<>();
        if (!clMap.isEmpty()) {
            for (EmployeeChecklistTask k : checklistTasks.findByChecklistIdInOrderBySeqAsc(clMap.keySet())) {
                if (k.isRequiresAcknowledgement() && k.getStatus() == ChecklistTaskStatus.Pending) {
                    Map<String, Object> tm = new LinkedHashMap<>();
                    tm.put("id", k.getId());
                    tm.put("checklistId", k.getChecklistId());
                    tm.put("kind", clMap.get(k.getChecklistId()).getKind().name());
                    tm.put("title", k.getTitle());
                    tm.put("dueDate", k.getDueDate());
                    tasks.add(tm);
                }
            }
        }

        Map<String, Object> empMap = new LinkedHashMap<>();
        empMap.put("id", e.getId());
        empMap.put("employeeNumber", e.getEmployeeNumber());
        empMap.put("fullName", e.getFullName());
        empMap.put("fullNameAr", e.getFullNameAr());
        empMap.put("jobTitle", e.getJobTitle());
        empMap.put("department", dept);
        empMap.put("supervisor", sup);
        empMap.put("status", e.getStatus().name());
        empMap.put("email", e.getEmail());
        empMap.put("mobile", e.getMobile());
        empMap.put("nationality", e.getNationality());
        empMap.put("hireDate", e.getHireDate());
        empMap.put("probationEndDate", e.getProbationEndDate());
        empMap.put("contractType", e.getContractType().name());
        empMap.put("contractEndDate", e.getContractEndDate());
        empMap.put("terminationDate", e.getTerminationDate());

        return Map.of(
                "employee", empMap,
                "documents", docList.stream().map(x -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", x.getId());
                    m.put("docType", x.getDocType().name());
                    m.put("number", x.getNumber());
                    m.put("issueDate", x.getIssueDate());
                    m.put("expiryDate", x.getExpiryDate());
                    return m;
                }).toList(),
                "assets", assetList.stream().map(x -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", x.getId());
                    m.put("description", x.getDescription());
                    m.put("serialNumber", x.getSerialNumber());
                    m.put("assignedOn", x.getAssignedOn());
                    m.put("returnedOn", x.getReturnedOn());
                    return m;
                }).toList(),
                "tasks", tasks
        );
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
