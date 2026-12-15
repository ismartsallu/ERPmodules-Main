package com.erp.api.modules.demo;

import com.erp.api.modules.gl.BudgetTransferListener;
import com.erp.api.modules.gl.JournalService;
import com.erp.api.modules.hr.Employee;
import com.erp.api.modules.hr.EmployeeRepository;
import com.erp.api.modules.po.PoRules;
import com.erp.api.modules.po.SupplierService;
import com.erp.api.modules.workflow.ApprovalLimit;
import com.erp.api.modules.workflow.ApprovalLimitRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Component
public class HrUsersDemoStep implements DemoStep {
    private final EmployeeRepository employees;
    private final ApprovalLimitRepository limits;

    public HrUsersDemoStep(EmployeeRepository employees, ApprovalLimitRepository limits) {
        this.employees = employees;
        this.limits = limits;
    }

    @Override
    public int order() {
        return 40;
    }

    @Override
    @Transactional
    public void run(DemoContext c) {
        long ruh = c.operatingUnits.get("ANT-RUH");
        long jed = c.operatingUnits.get("ANT-JED");

        record StaffSpec(String no, String name, String title, String userEmail, String supNo, long ouId) {}
        List<StaffSpec> staff = List.of(
                new StaffSpec("EMP-001", "Abdullah Al-Rashid", "Chief Executive Officer", "ceo@demo.local", null, ruh),
                new StaffSpec("EMP-002", "Faisal Al-Otaibi", "Chief Financial Officer", "cfo@demo.local", "EMP-001", ruh),
                new StaffSpec("EMP-003", "Mohammed Qureshi", "Finance Manager", "finmgr@demo.local", "EMP-002", ruh),
                new StaffSpec("EMP-004", "Noura Al-Harbi", "Senior Accountant", "accountant@demo.local", "EMP-003", ruh),
                new StaffSpec("EMP-005", "Omar Siddiqui", "Accountant", "accountant2@demo.local", "EMP-003", jed),
                new StaffSpec("EMP-006", "Khalid Al-Dossari", "Procurement Manager", "procurement@demo.local", "EMP-001", ruh),
                new StaffSpec("EMP-007", "Sanjay Kumar", "Buyer", "buyer@demo.local", "EMP-006", ruh),
                new StaffSpec("EMP-008", "Yousef Al-Mutairi", "Buyer", "buyer2@demo.local", "EMP-006", jed),
                new StaffSpec("EMP-009", "Tariq Mahmood", "Storekeeper", "store@demo.local", "EMP-006", ruh),
                new StaffSpec("EMP-010", "Huda Al-Ghamdi", "HR Officer", "hr@demo.local", "EMP-001", ruh),
                new StaffSpec("EMP-011", "Reem Al-Shehri", "Sales Executive", null, "EMP-001", ruh),
                new StaffSpec("EMP-012", "Arun Nair", "Warehouse Supervisor", null, "EMP-006", ruh)
        );

        for (StaffSpec s : staff) {
            Employee e = new Employee();
            e.setEmployeeNumber(s.no());
            e.setFullName(s.name());
            e.setJobTitle(s.title());
            e.setUserId(s.userEmail() == null ? null : c.users.get(s.userEmail()));
            e.setOperatingUnitId(s.ouId());
            e.setSupervisorId(s.supNo() == null ? null : c.employees.get(s.supNo()));
            e = employees.save(e);
            c.employees.put(s.no(), e.getId());
        }

        Employee admin = new Employee();
        admin.setEmployeeNumber("EMP-013");
        admin.setFullName("System Administrator");
        admin.setJobTitle("ERP Administrator");
        admin.setUserId(c.adminUserId);
        admin.setOperatingUnitId(ruh);
        admin.setSupervisorId(c.employees.get("EMP-002"));
        admin = employees.save(admin);
        c.employees.put("EMP-013", admin.getId());

        record Lim(String type, String title, long max) {}
        List<Lim> lims = List.of(
                new Lim(JournalService.DOC_TYPE, "Finance Manager", 500_000L),
                new Lim(JournalService.DOC_TYPE, "Chief Financial Officer", 5_000_000L),
                new Lim(JournalService.DOC_TYPE, "Chief Executive Officer", 50_000_000L),
                new Lim(BudgetTransferListener.DOC_TYPE, "Finance Manager", 200_000L),
                new Lim(BudgetTransferListener.DOC_TYPE, "Chief Financial Officer", 2_000_000L),
                new Lim(BudgetTransferListener.DOC_TYPE, "Chief Executive Officer", 20_000_000L),
                new Lim(PoRules.DOC_TYPE, "Procurement Manager", 250_000L),
                new Lim(PoRules.DOC_TYPE, "Chief Financial Officer", 5_000_000L),
                new Lim(PoRules.DOC_TYPE, "Chief Executive Officer", 50_000_000L),
                new Lim(SupplierService.SUPPLIER_DOC, "Procurement Manager", 1L),
                new Lim(SupplierService.SUPPLIER_DOC, "Chief Financial Officer", 1L),
                new Lim(SupplierService.SUPPLIER_DOC, "Chief Executive Officer", 1L),
                new Lim(SupplierService.BANK_DOC, "Chief Financial Officer", 1L),
                new Lim(SupplierService.BANK_DOC, "Chief Executive Officer", 1L),
                new Lim(SupplierService.SUPPLIER_CHG_DOC, "Chief Financial Officer", 1L),
                new Lim(SupplierService.SUPPLIER_CHG_DOC, "Chief Executive Officer", 1L)
        );
        for (Lim l : lims) {
            ApprovalLimit al = new ApprovalLimit();
            al.setDocumentType(l.type());
            al.setJobTitle(l.title());
            al.setMaxAmount(BigDecimal.valueOf(l.max()));
            limits.save(al);
        }
    }
}
