package com.erp.api.modules.hr;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/hr")
public class HrController {
    private final HrEmployeeService empSvc;
    private final HrChecklistService checklistSvc;
    private final HrOrgService orgSvc;
    private final HrRecordsService recordsSvc;
    private final EosbService eosbSvc;
    private final SettlementService settlementSvc;
    private final EmployeeDocumentRepository docsRepo;
    private final EmployeeAssetRepository assetsRepo;
    private final DepartmentRepository deptRepo;
    private final JobRepository jobRepo;
    private final GradeRepository gradeRepo;
    private final ChecklistTemplateRepository templateRepo;
    private final AccessService access;

    public HrController(
            HrEmployeeService empSvc,
            HrChecklistService checklistSvc,
            HrOrgService orgSvc,
            HrRecordsService recordsSvc,
            EosbService eosbSvc,
            SettlementService settlementSvc,
            EmployeeDocumentRepository docsRepo,
            EmployeeAssetRepository assetsRepo,
            DepartmentRepository deptRepo,
            JobRepository jobRepo,
            GradeRepository gradeRepo,
            ChecklistTemplateRepository templateRepo,
            AccessService access
    ) {
        this.empSvc = empSvc;
        this.checklistSvc = checklistSvc;
        this.orgSvc = orgSvc;
        this.recordsSvc = recordsSvc;
        this.eosbSvc = eosbSvc;
        this.settlementSvc = settlementSvc;
        this.docsRepo = docsRepo;
        this.assetsRepo = assetsRepo;
        this.deptRepo = deptRepo;
        this.jobRepo = jobRepo;
        this.gradeRepo = gradeRepo;
        this.templateRepo = templateRepo;
        this.access = access;
    }

    // ---- employees
    @GetMapping("/employees")
    @RequirePermission(HrPerm.VIEW)
    public List<Map<String, Object>> listEmployees(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) EmployeeStatus status
    ) {
        return empSvc.list(q, departmentId, status);
    }

    @GetMapping("/employees/{id}")
    @RequirePermission(HrPerm.VIEW)
    public ResponseEntity<Employee> getEmployee(@PathVariable long id) {
        Employee e = empSvc.find(id, HrPerm.VIEW);
        return e == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(e);
    }

    @PostMapping("/employees")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<Employee> createEmployee(@RequestBody HrEmployeeService.EmployeeInput i) {
        Employee e = empSvc.save(i, null);
        return ResponseEntity.created(URI.create("/api/hr/employees/" + e.getId())).body(e);
    }

    @PutMapping("/employees/{id}")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<Employee> updateEmployee(
            @PathVariable long id,
            @RequestBody HrEmployeeService.EmployeeInput i
    ) {
        if (empSvc.find(id, HrPerm.MANAGE) == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(empSvc.save(i, id));
    }

    @PostMapping("/employees/{id}/terminate")
    @RequirePermission(HrPerm.TERMINATE)
    public ResponseEntity<Employee> terminateEmployee(
            @PathVariable long id,
            @RequestBody HrEmployeeService.TerminateInput i
    ) {
        Employee e = empSvc.terminate(id, i);
        return e == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(e);
    }

    // ---- employee checklists
    @GetMapping("/employees/{id}/checklists")
    @RequirePermission(HrPerm.VIEW)
    public ResponseEntity<?> employeeChecklists(@PathVariable long id) {
        if (empSvc.find(id, HrPerm.VIEW) == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(checklistSvc.forEmployee(id));
    }

    @PostMapping("/employees/{id}/checklists")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<?> openChecklist(
            @PathVariable long id,
            @RequestBody(required = false) HrChecklistService.OpenChecklistInput i
    ) {
        Employee e = empSvc.find(id, HrPerm.MANAGE);
        if (e == null) return ResponseEntity.notFound().build();
        Long tplId = i == null ? null : i.templateId();
        ChecklistKind kind = ChecklistKind.Onboarding;
        if (tplId != null) {
            kind = templateRepo.findById(tplId).map(ChecklistTemplate::getKind).orElse(ChecklistKind.Onboarding);
        }
        LocalDate baseDate = kind == ChecklistKind.Offboarding
                ? (e.getTerminationDate() != null ? e.getTerminationDate() : HrRules.todayUtc())
                : (e.getHireDate() != null ? e.getHireDate() : HrRules.todayUtc());
        EmployeeChecklist cl = checklistSvc.open(e, kind, tplId, baseDate);
        if (cl == null) {
            return ResponseEntity.badRequest().body(Map.of("title", "No active checklist template."));
        }
        return ResponseEntity.ok(cl);
    }

    // ---- documents
    @GetMapping("/employees/{id}/documents")
    @RequirePermission(HrPerm.VIEW)
    public ResponseEntity<List<EmployeeDocument>> employeeDocuments(@PathVariable long id) {
        if (empSvc.find(id, HrPerm.VIEW) == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(recordsSvc.documents(id));
    }

    @PostMapping("/employees/{id}/documents")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<EmployeeDocument> createDocument(
            @PathVariable long id,
            @RequestBody HrRecordsService.DocumentInput i
    ) {
        Employee e = empSvc.find(id, HrPerm.MANAGE);
        if (e == null) return ResponseEntity.notFound().build();
        EmployeeDocument d = recordsSvc.saveDocument(e, i, null);
        return ResponseEntity.created(URI.create("/api/hr/documents/" + d.getId())).body(d);
    }

    @GetMapping("/documents/expiring")
    @RequirePermission(HrPerm.VIEW)
    public List<Map<String, Object>> expiringDocuments(@RequestParam(required = false) Integer days) {
        return recordsSvc.expiring(days == null ? 60 : days);
    }

    @PutMapping("/documents/{id}")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<EmployeeDocument> updateDocument(
            @PathVariable long id,
            @RequestBody HrRecordsService.DocumentInput i
    ) {
        EmployeeDocument existing = docsRepo.findById(id).orElse(null);
        if (existing == null) return ResponseEntity.notFound().build();
        Employee e = empSvc.find(existing.getEmployeeId(), HrPerm.MANAGE);
        if (e == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(recordsSvc.saveDocument(e, i, id));
    }

    @DeleteMapping("/documents/{id}")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<Void> deleteDocument(@PathVariable long id) {
        EmployeeDocument d = docsRepo.findById(id).orElse(null);
        if (d == null || empSvc.find(d.getEmployeeId(), HrPerm.MANAGE) == null) {
            return ResponseEntity.notFound().build();
        }
        docsRepo.delete(d);
        return ResponseEntity.noContent().build();
    }

    // ---- bank accounts
    @GetMapping("/employees/{id}/bank-accounts")
    @RequirePermission(HrPerm.SALARY_VIEW)
    public ResponseEntity<List<Map<String, Object>>> bankAccounts(@PathVariable long id) {
        if (empSvc.find(id, HrPerm.SALARY_VIEW) == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(recordsSvc.bankAccounts(id));
    }

    @PostMapping("/employees/{id}/bank-accounts")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<Map<String, Object>> addBankAccount(
            @PathVariable long id,
            @RequestBody HrRecordsService.BankAccountInput i
    ) {
        if (!access.can(HrPerm.SALARY_VIEW)) throw new ForbiddenException();
        if (empSvc.find(id, HrPerm.SALARY_VIEW) == null) return ResponseEntity.notFound().build();
        EmployeeBankAccount b = recordsSvc.addBankAccount(id, i);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", b.getId());
        body.put("bankCode", b.getBankCode());
        body.put("bankName", b.getBankName());
        body.put("ibanMasked", HrRules.maskIban(b.getIbanLast4()));
        body.put("isPrimary", b.isPrimary());
        body.put("isActive", b.isActive());
        return ResponseEntity.created(URI.create("/api/hr/employees/" + id + "/bank-accounts/" + b.getId())).body(body);
    }

    @PostMapping("/employees/{id}/bank-accounts/{bankId}/deactivate")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<Map<String, Object>> deactivateBankAccount(
            @PathVariable long id,
            @PathVariable long bankId
    ) {
        if (!access.can(HrPerm.SALARY_VIEW)) throw new ForbiddenException();
        if (empSvc.find(id, HrPerm.SALARY_VIEW) == null) return ResponseEntity.notFound().build();
        EmployeeBankAccount b = recordsSvc.deactivateBankAccount(id, bankId);
        if (b == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(Map.of("id", b.getId(), "isActive", b.isActive()));
    }

    @GetMapping("/employees/{id}/bank-accounts/{bankId}/reveal")
    @RequirePermission(HrPerm.SALARY_VIEW)
    public ResponseEntity<Map<String, String>> revealBankIban(
            @PathVariable long id,
            @PathVariable long bankId
    ) {
        if (empSvc.find(id, HrPerm.SALARY_VIEW) == null) return ResponseEntity.notFound().build();
        String iban = recordsSvc.revealIban(id, bankId);
        return iban == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(Map.of("iban", iban));
    }

    // ---- assets
    @GetMapping("/employees/{id}/assets")
    @RequirePermission(HrPerm.VIEW)
    public ResponseEntity<List<EmployeeAsset>> assets(@PathVariable long id) {
        if (empSvc.find(id, HrPerm.VIEW) == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(recordsSvc.assets(id));
    }

    @PostMapping("/employees/{id}/assets")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<EmployeeAsset> assignAsset(
            @PathVariable long id,
            @RequestBody HrRecordsService.AssetInput i
    ) {
        if (empSvc.find(id, HrPerm.MANAGE) == null) return ResponseEntity.notFound().build();
        EmployeeAsset a = recordsSvc.assignAsset(id, i);
        return ResponseEntity.created(URI.create("/api/hr/assets/" + a.getId())).body(a);
    }

    @PostMapping("/assets/{id}/return")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<EmployeeAsset> returnAsset(
            @PathVariable long id,
            @RequestBody HrRecordsService.AssetReturnInput i
    ) {
        EmployeeAsset a = assetsRepo.findById(id).orElse(null);
        if (a == null || empSvc.find(a.getEmployeeId(), HrPerm.MANAGE) == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(recordsSvc.returnAsset(a, i));
    }

    // ---- organisation
    @GetMapping("/departments")
    @RequirePermission(HrPerm.VIEW)
    public List<Department> listDepartments() {
        return deptRepo.findAllByOrderByCodeAsc();
    }

    @PostMapping("/departments")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<Department> createDepartment(@RequestBody HrOrgService.DepartmentInput i) {
        Department d = orgSvc.saveDepartment(i, null);
        return ResponseEntity.created(URI.create("/api/hr/departments/" + d.getId())).body(d);
    }

    @PutMapping("/departments/{id}")
    @RequirePermission(HrPerm.MANAGE)
    public Department updateDepartment(@PathVariable long id, @RequestBody HrOrgService.DepartmentInput i) {
        return orgSvc.saveDepartment(i, id);
    }

    @GetMapping("/jobs")
    @RequirePermission(HrPerm.VIEW)
    public List<Job> listJobs() {
        return jobRepo.findAllByOrderByCodeAsc();
    }

    @PostMapping("/jobs")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<Job> createJob(@RequestBody HrOrgService.JobInput i) {
        Job j = orgSvc.saveJob(i, null);
        return ResponseEntity.created(URI.create("/api/hr/jobs/" + j.getId())).body(j);
    }

    @PutMapping("/jobs/{id}")
    @RequirePermission(HrPerm.MANAGE)
    public Job updateJob(@PathVariable long id, @RequestBody HrOrgService.JobInput i) {
        return orgSvc.saveJob(i, id);
    }

    @GetMapping("/grades")
    @RequirePermission(HrPerm.VIEW)
    public List<Grade> listGrades() {
        return gradeRepo.findAllByOrderByCodeAsc();
    }

    @PostMapping("/grades")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<Grade> createGrade(@RequestBody HrOrgService.GradeInput i) {
        Grade g = orgSvc.saveGrade(i, null);
        return ResponseEntity.created(URI.create("/api/hr/grades/" + g.getId())).body(g);
    }

    @PutMapping("/grades/{id}")
    @RequirePermission(HrPerm.MANAGE)
    public Grade updateGrade(@PathVariable long id, @RequestBody HrOrgService.GradeInput i) {
        return orgSvc.saveGrade(i, id);
    }

    @GetMapping("/org-chart")
    @RequirePermission(HrPerm.VIEW)
    public Map<String, Object> orgChart() {
        return orgSvc.orgChart();
    }

    // ---- checklist templates & instances
    @GetMapping("/checklist-templates")
    @RequirePermission(HrPerm.VIEW)
    public List<Map<String, Object>> listTemplates() {
        return checklistSvc.listTemplates();
    }

    @GetMapping("/checklist-templates/{id}")
    @RequirePermission(HrPerm.VIEW)
    public ResponseEntity<Map<String, Object>> getTemplate(@PathVariable long id) {
        Map<String, Object> t = checklistSvc.templateDetail(id);
        return t == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(t);
    }

    @PostMapping("/checklist-templates")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<Map<String, Object>> createTemplate(@RequestBody HrChecklistService.ChecklistTemplateInput i) {
        ChecklistTemplate t = checklistSvc.saveTemplate(i, null);
        return ResponseEntity.created(URI.create("/api/hr/checklist-templates/" + t.getId()))
                .body(checklistSvc.templateDetail(t.getId()));
    }

    @PutMapping("/checklist-templates/{id}")
    @RequirePermission(HrPerm.MANAGE)
    public Map<String, Object> updateTemplate(
            @PathVariable long id,
            @RequestBody HrChecklistService.ChecklistTemplateInput i
    ) {
        checklistSvc.saveTemplate(i, id);
        return checklistSvc.templateDetail(id);
    }

    @GetMapping("/checklists")
    @RequirePermission(HrPerm.VIEW)
    public List<Map<String, Object>> listChecklists(@RequestParam(required = false) ChecklistStatus status) {
        return checklistSvc.openList(status == null ? ChecklistStatus.Open : status);
    }

    @PostMapping("/checklists/{id}/complete")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<EmployeeChecklist> completeChecklist(@PathVariable long id) {
        EmployeeChecklist cl = checklistSvc.complete(id);
        return cl == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(cl);
    }

    @PostMapping("/checklists/{id}/cancel")
    @RequirePermission(HrPerm.MANAGE)
    public ResponseEntity<EmployeeChecklist> cancelChecklist(@PathVariable long id) {
        EmployeeChecklist cl = checklistSvc.cancel(id);
        return cl == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(cl);
    }

    @PostMapping("/checklist-tasks/{id}/complete")
    public ResponseEntity<EmployeeChecklistTask> completeTask(
            @PathVariable long id,
            @RequestBody(required = false) HrChecklistService.ChecklistTaskNoteInput i
    ) {
        EmployeeChecklistTask task = checklistSvc.resolveTask(id, ChecklistTaskStatus.Done, i == null ? null : i.notes());
        return task == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(task);
    }

    @PostMapping("/checklist-tasks/{id}/not-applicable")
    public ResponseEntity<EmployeeChecklistTask> notApplicableTask(
            @PathVariable long id,
            @RequestBody(required = false) HrChecklistService.ChecklistTaskNoteInput i
    ) {
        EmployeeChecklistTask task = checklistSvc.resolveTask(id, ChecklistTaskStatus.NotApplicable, i == null ? null : i.notes());
        return task == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(task);
    }

    // ---- self-service core
    @GetMapping("/self/profile")
    @RequirePermission(HrPerm.SELF_SERVICE)
    public ResponseEntity<Map<String, Object>> selfProfile() {
        Map<String, Object> p = orgSvc.selfProfile();
        return p == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(p);
    }

    @PostMapping("/self/tasks/{taskId}/acknowledge")
    @RequirePermission(HrPerm.SELF_SERVICE)
    public ResponseEntity<EmployeeChecklistTask> acknowledgeTask(@PathVariable long taskId) {
        EmployeeChecklistTask task = checklistSvc.acknowledge(taskId);
        return task == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(task);
    }

    // ---- EOSB & Final Settlements
    @GetMapping("/eosb/preview")
    @RequirePermission(HrPerm.SALARY_VIEW)
    public EosbService.EosbPreview eosbPreview(
            @RequestParam long employeeId,
            @RequestParam(required = false) LocalDate asOf,
            @RequestParam(required = false) TerminationReason reason
    ) {
        return eosbSvc.preview(
                employeeId,
                asOf == null ? HrRules.todayUtc() : asOf,
                reason == null ? TerminationReason.EmployerTermination : reason
        );
    }

    @GetMapping("/eosb/provision")
    @RequirePermission(HrPerm.SALARY_VIEW)
    public EosbService.EosbProvisionReport eosbProvision(@RequestParam(required = false) LocalDate asOf) {
        return eosbSvc.provision(asOf == null ? HrRules.todayUtc() : asOf);
    }

    @GetMapping("/settlements")
    @RequirePermission(HrPerm.SALARY_VIEW)
    public Map<String, Object> listSettlements(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "25") int pageSize
    ) {
        return settlementSvc.list(status, q, page, Math.clamp(pageSize, 1, 200));
    }

    @GetMapping("/settlements/eligible")
    @RequirePermission(HrPerm.TERMINATE)
    public List<SettlementService.SettlementEligible> eligibleSettlements() {
        return settlementSvc.eligible();
    }

    @GetMapping("/settlements/{id}")
    @RequirePermission(HrPerm.SALARY_VIEW)
    public SettlementService.SettlementDetail getSettlement(@PathVariable long id) {
        return settlementSvc.detail(id);
    }

    @PostMapping("/settlements")
    @RequirePermission(HrPerm.TERMINATE)
    public ResponseEntity<SettlementService.SettlementDetail> createSettlement(
            @RequestBody SettlementService.SettlementInput i
    ) {
        FinalSettlement s = settlementSvc.create(i);
        return ResponseEntity.created(URI.create("/api/hr/settlements/" + s.getId()))
                .body(settlementSvc.detail(s.getId()));
    }

    @PutMapping("/settlements/{id}")
    @RequirePermission(HrPerm.TERMINATE)
    public SettlementService.SettlementDetail updateSettlement(
            @PathVariable long id,
            @RequestBody SettlementService.SettlementEdit i
    ) {
        settlementSvc.update(id, i);
        return settlementSvc.detail(id);
    }

    @PostMapping("/settlements/{id}/recalculate")
    @RequirePermission(HrPerm.TERMINATE)
    public SettlementService.SettlementDetail recalculateSettlement(@PathVariable long id) {
        settlementSvc.recalculate(id);
        return settlementSvc.detail(id);
    }

    @PostMapping("/settlements/{id}/submit")
    @RequirePermission(HrPerm.TERMINATE)
    public SettlementService.SettlementDetail submitSettlement(@PathVariable long id) {
        settlementSvc.submit(id);
        return settlementSvc.detail(id);
    }

    @PostMapping("/settlements/{id}/post")
    @RequirePermission(HrPerm.TERMINATE)
    public SettlementService.SettlementDetail postSettlement(@PathVariable long id) {
        settlementSvc.post(id);
        return settlementSvc.detail(id);
    }

    @PostMapping("/settlements/{id}/pay")
    @RequirePermission(HrPerm.TERMINATE)
    public SettlementService.SettlementDetail paySettlement(
            @PathVariable long id,
            @RequestBody(required = false) SettlementService.SettlementPayInput i
    ) {
        settlementSvc.pay(id, i == null ? null : i.paidOn());
        return settlementSvc.detail(id);
    }

    @PostMapping("/settlements/{id}/cancel")
    @RequirePermission(HrPerm.TERMINATE)
    public SettlementService.SettlementDetail cancelSettlement(@PathVariable long id) {
        settlementSvc.cancel(id);
        return settlementSvc.detail(id);
    }

    @GetMapping("/settlements/{id}/pdf")
    @RequirePermission(HrPerm.SALARY_VIEW)
    public ResponseEntity<byte[]> settlementPdf(@PathVariable long id) {
        SettlementService.PdfFile file = settlementSvc.pdf(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment().filename(file.fileName()).build());
        return ResponseEntity.ok().headers(headers).body(file.bytes());
    }
}
