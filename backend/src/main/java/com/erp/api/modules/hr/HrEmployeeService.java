package com.erp.api.modules.hr;

import com.erp.api.modules.org.LocationRepository;
import com.erp.api.modules.org.OperatingUnitRepository;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
public class HrEmployeeService {
    public record EmployeeInput(
            String employeeNumber, String fullName, Long userId, Long supervisorId,
            String jobTitle, Long operatingUnitId, @JsonProperty("isActive") Boolean isActive,
            String fullNameAr, EmployeeStatus status, String email, String mobile,
            Gender gender, LocalDate dateOfBirth, String nationality, String nationalId,
            GosiType gosiType, String gosiNumber, LocalDate hireDate, LocalDate probationEndDate,
            ContractType contractType, LocalDate contractEndDate, Long departmentId,
            Long jobId, Long gradeId, Long locationId, String costCentre, PayMethod payMethod
    ) {}

    public record TerminateInput(LocalDate terminationDate, TerminationReason reason) {}

    private final EmployeeRepository employees;
    private final DepartmentRepository departments;
    private final JobRepository jobs;
    private final GradeRepository grades;
    private final LocationRepository locations;
    private final OperatingUnitRepository ous;
    private final AccessService access;
    private final HrChecklistService checklists;

    public HrEmployeeService(
            EmployeeRepository employees,
            DepartmentRepository departments,
            JobRepository jobs,
            GradeRepository grades,
            LocationRepository locations,
            OperatingUnitRepository ous,
            AccessService access,
            HrChecklistService checklists
    ) {
        this.employees = employees;
        this.departments = departments;
        this.jobs = jobs;
        this.grades = grades;
        this.locations = locations;
        this.ous = ous;
        this.access = access;
        this.checklists = checklists;
    }

    public Employee find(long id, String perm) {
        Employee e = employees.findById(id).orElse(null);
        if (e != null) HrRules.ensureEmployeeCore(access, perm, e);
        return e;
    }

    public List<Map<String, Object>> list(String q, Long departmentId, EmployeeStatus status) {
        HrRules.VisibleScope vis = HrRules.visibleCore(ous, access, HrPerm.VIEW);
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        Map<Long, String> deptNames = new HashMap<>();
        departments.findAll().forEach(d -> deptNames.put(d.getId(), d.getName()));

        return employees.findAllByOrderByEmployeeNumberAsc().stream()
                .filter(vis::canSee)
                .filter(e -> departmentId == null || Objects.equals(e.getDepartmentId(), departmentId))
                .filter(e -> status == null || e.getStatus() == status)
                .filter(e -> needle.isEmpty()
                        || e.getEmployeeNumber().toLowerCase(Locale.ROOT).contains(needle)
                        || e.getFullName().toLowerCase(Locale.ROOT).contains(needle)
                        || e.getJobTitle().toLowerCase(Locale.ROOT).contains(needle)
                        || (e.getNationalId() != null && e.getNationalId().toLowerCase(Locale.ROOT).contains(needle))
                        || (e.getEmail() != null && e.getEmail().toLowerCase(Locale.ROOT).contains(needle)))
                .map(e -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", e.getId());
                    m.put("employeeNumber", e.getEmployeeNumber());
                    m.put("fullName", e.getFullName());
                    m.put("fullNameAr", e.getFullNameAr());
                    m.put("jobTitle", e.getJobTitle());
                    m.put("status", e.getStatus().name());
                    m.put("isActive", e.isActive());
                    m.put("userId", e.getUserId());
                    m.put("supervisorId", e.getSupervisorId());
                    m.put("operatingUnitId", e.getOperatingUnitId());
                    m.put("departmentId", e.getDepartmentId());
                    m.put("departmentName", e.getDepartmentId() == null ? null : deptNames.get(e.getDepartmentId()));
                    m.put("jobId", e.getJobId());
                    m.put("nationality", e.getNationality());
                    m.put("hireDate", e.getHireDate());
                    m.put("email", e.getEmail());
                    m.put("mobile", e.getMobile());
                    return m;
                }).toList();
    }

    @Transactional
    public Employee save(EmployeeInput i, Long id) {
        boolean isNew = id == null;
        Employee e = isNew ? new Employee()
                : employees.findById(id).orElseThrow(() -> new DomainException("Employee not found."));
        if (!isNew) HrRules.ensureEmployeeCore(access, HrPerm.MANAGE, e);

        String nat = HrRules.nationality(i.nationality());
        String nid = clean(i.nationalId());
        HrRules.checkNationalId(nid, nat);
        if (i.dateOfBirth() != null && !i.dateOfBirth().isBefore(HrRules.todayUtc())) {
            throw new DomainException("Date of birth must be in the past.");
        }
        if (i.hireDate() != null) {
            if (i.probationEndDate() != null && i.probationEndDate().isBefore(i.hireDate())) {
                throw new DomainException("Probation end date cannot be before the hire date.");
            }
            if (i.contractEndDate() != null && i.contractEndDate().isBefore(i.hireDate())) {
                throw new DomainException("Contract end date cannot be before the hire date.");
            }
        }
        ContractType contract = i.contractType() == null ? ContractType.Unlimited : i.contractType();
        if (contract == ContractType.Limited && i.contractEndDate() == null) {
            throw new DomainException("A limited contract needs a contract end date.");
        }
        if (i.status() == EmployeeStatus.Terminated) {
            throw new DomainException("Use the terminate action to end employment.");
        }

        String title = i.jobTitle();
        if (i.jobId() != null) {
            Job job = jobs.findById(i.jobId()).orElseThrow(() -> new DomainException("Job not found."));
            if (!job.isActive() && !Objects.equals(e.getJobId(), i.jobId())) throw new DomainException("Job is inactive.");
            if (title == null || title.isBlank()) title = job.getName();
        }
        if (title == null || title.isBlank()) throw new DomainException("Job title (or a job) is required.");

        if (i.departmentId() != null) {
            Department dep = departments.findById(i.departmentId()).orElseThrow(() -> new DomainException("Department not found."));
            if (!dep.isActive() && !Objects.equals(e.getDepartmentId(), i.departmentId())) throw new DomainException("Department is inactive.");
        }
        if (i.gradeId() != null) {
            Grade gr = grades.findById(i.gradeId()).orElseThrow(() -> new DomainException("Grade not found."));
            if (!gr.isActive() && !Objects.equals(e.getGradeId(), i.gradeId())) throw new DomainException("Grade is inactive.");
        }
        if (i.locationId() != null && !locations.existsById(i.locationId())) {
            throw new DomainException("Location not found.");
        }
        if (i.supervisorId() != null) {
            if (!employees.existsById(i.supervisorId())) throw new DomainException("Supervisor not found.");
            if (!isNew) {
                Long cur = i.supervisorId();
                while (cur != null) {
                    if (cur.equals(e.getId())) throw new DomainException("Supervisor hierarchy cannot contain a loop.");
                    cur = employees.findById(cur).map(Employee::getSupervisorId).orElse(null);
                }
            }
        }
        if (i.operatingUnitId() != null) access.ensure(HrPerm.MANAGE, ScopeType.OperatingUnit, i.operatingUnitId());
        else if (!access.can(HrPerm.MANAGE, ScopeType.Global, null)) throw new ForbiddenException();

        EmployeeStatus status = e.getStatus() == EmployeeStatus.Terminated
                ? EmployeeStatus.Terminated
                : (i.status() != null ? i.status() : EmployeeStatus.Active);
        boolean activeInput = i.isActive() == null || i.isActive();
        if (!activeInput && status == EmployeeStatus.Active) status = EmployeeStatus.Suspended;

        e.setEmployeeNumber(i.employeeNumber().trim());
        e.setFullName(i.fullName().trim());
        e.setFullNameAr(clean(i.fullNameAr()));
        e.setUserId(i.userId());
        e.setSupervisorId(i.supervisorId());
        e.setJobTitle(title.trim());
        e.setOperatingUnitId(i.operatingUnitId());
        e.setStatus(status);
        e.setActive(status == EmployeeStatus.Active);
        e.setEmail(clean(i.email()));
        e.setMobile(clean(i.mobile()));
        e.setGender(i.gender());
        e.setDateOfBirth(i.dateOfBirth());
        e.setNationality(nat);
        e.setNationalId(nid);
        e.setGosiType(i.gosiType() != null ? i.gosiType() : ("SA".equals(nat) ? GosiType.Saudi : GosiType.NonSaudi));
        e.setGosiNumber(clean(i.gosiNumber()));
        e.setHireDate(i.hireDate());
        e.setProbationEndDate(i.probationEndDate());
        e.setContractType(contract);
        e.setContractEndDate(i.contractEndDate());
        e.setDepartmentId(i.departmentId());
        e.setJobId(i.jobId());
        e.setGradeId(i.gradeId());
        e.setLocationId(i.locationId());
        e.setCostCentre(clean(i.costCentre()));
        e.setPayMethod(i.payMethod() == null ? PayMethod.Bank : i.payMethod());

        e = employees.saveAndFlush(e);
        if (isNew && e.getHireDate() != null && e.getStatus() == EmployeeStatus.Active) {
            checklists.open(e, ChecklistKind.Onboarding, null, e.getHireDate());
        }
        return e;
    }

    @Transactional
    public Employee terminate(long id, TerminateInput i) {
        Employee e = find(id, HrPerm.TERMINATE);
        if (e == null) return null;
        if (e.getStatus() == EmployeeStatus.Terminated) throw new DomainException("Employee is already terminated.");
        if (i.terminationDate() == null) throw new DomainException("Termination date is required.");
        if (e.getHireDate() != null && i.terminationDate().isBefore(e.getHireDate())) {
            throw new DomainException("Termination date cannot be before the hire date.");
        }
        e.setTerminationDate(i.terminationDate());
        e.setTerminationReason(i.reason());
        if (!i.terminationDate().isAfter(HrRules.todayUtc())) {
            e.setStatus(EmployeeStatus.Terminated);
            e.setActive(false);
        }
        e = employees.saveAndFlush(e);
        checklists.open(e, ChecklistKind.Offboarding, null, i.terminationDate());
        return e;
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
