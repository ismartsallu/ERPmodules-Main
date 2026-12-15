package com.erp.api.modules.hr;

import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.modules.org.Location;
import com.erp.api.modules.org.LocationRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.*;

@Component
public class HrCoreDemoStep implements DemoStep {
    private record EmpDetail(
            String empNo, String fullNameAr, String email, String mobile, Gender gender,
            LocalDate dob, String nat, String nid, String gosiNo, LocalDate hire,
            ContractType contract, LocalDate contractEnd, String deptCode, String jobCode,
            String locCode, String costCentre, String bankCode, String bankName, String acct18
    ) {}

    private final DepartmentRepository depts;
    private final GradeRepository grades;
    private final JobRepository jobs;
    private final LocationRepository locations;
    private final EmployeeRepository employees;
    private final EmployeeBankAccountRepository bankAccts;
    private final EmployeeDocumentRepository docs;
    private final EmployeeAssetRepository assets;
    private final HrChecklistService checklistSvc;

    public HrCoreDemoStep(
            DepartmentRepository depts, GradeRepository grades, JobRepository jobs,
            LocationRepository locations, EmployeeRepository employees,
            EmployeeBankAccountRepository bankAccts, EmployeeDocumentRepository docs,
            EmployeeAssetRepository assets, HrChecklistService checklistSvc
    ) {
        this.depts = depts;
        this.grades = grades;
        this.jobs = jobs;
        this.locations = locations;
        this.employees = employees;
        this.bankAccts = bankAccts;
        this.docs = docs;
        this.assets = assets;
        this.checklistSvc = checklistSvc;
    }

    @Override
    public int order() {
        return 300;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);

        long ruh = c.operatingUnits.get("ANT-RUH");
        long jed = c.operatingUnits.get("ANT-JED");

        Map<String, Grade> gradeMap = new LinkedHashMap<>();
        Object[][] gDefs = {
                {"G1", "Grade 1 - Entry & Support", 3500, 6500},
                {"G2", "Grade 2 - Specialist", 6500, 12000},
                {"G3", "Grade 3 - Senior Specialist", 11000, 20000},
                {"G4", "Grade 4 - Department Manager", 18000, 32000},
                {"G5", "Grade 5 - Executive", 30000, 60000}
        };
        for (Object[] g : gDefs) {
            String code = (String) g[0];
            Grade row = grades.findByCode(code).orElseGet(() -> {
                Grade n = new Grade();
                n.setCode(code);
                n.setName((String) g[1]);
                n.setMinSalary(BigDecimal.valueOf((Integer) g[2]));
                n.setMaxSalary(BigDecimal.valueOf((Integer) g[3]));
                n.setActive(true);
                return grades.save(n);
            });
            gradeMap.put(code, row);
        }

        Map<String, Job> jobMap = new LinkedHashMap<>();
        String[][] jDefs = {
                {"CEO", "Chief Executive Officer", "الرئيس التنفيذي", "G5"},
                {"CFO", "Chief Financial Officer", "المدير المالي التنفيذي", "G5"},
                {"FIN_MGR", "Finance Manager", "مدير المالية", "G4"},
                {"SR_ACCT", "Senior Accountant", "محاسب أول", "G3"},
                {"ACCT", "Accountant", "محاسب", "G2"},
                {"PROC_MGR", "Procurement Manager", "مدير المشتريات", "G4"},
                {"BUYER", "Buyer", "مشتري", "G2"},
                {"STOREKEEPER", "Storekeeper", "أمين مستودع", "G1"},
                {"HR_OFFICER", "HR Officer", "أخصائي موارد بشرية", "G3"},
                {"SALES_EXEC", "Sales Executive", "تنفيذي مبيعات", "G2"},
                {"WH_SUP", "Warehouse Supervisor", "مشرف مستودع", "G2"},
                {"ERP_ADMIN", "ERP Administrator", "مسؤول النظام", "G4"}
        };
        for (String[] j : jDefs) {
            Job row = jobs.findByCode(j[0]).orElseGet(() -> {
                Job n = new Job();
                n.setCode(j[0]);
                n.setName(j[1]);
                n.setNameAr(j[2]);
                n.setGradeId(gradeMap.get(j[3]).getId());
                n.setActive(true);
                return jobs.save(n);
            });
            jobMap.put(j[0], row);
        }

        Map<String, Department> deptMap = new LinkedHashMap<>();
        deptMap.put("EXEC", ensureDept("EXEC", "Executive Management", "الإدارة التنفيذية", null, c.employees.get("EMP-001"), ruh, "100"));
        long execId = deptMap.get("EXEC").getId();
        deptMap.put("FIN", ensureDept("FIN", "Finance & Accounting", "المالية والمحاسبة", execId, c.employees.get("EMP-003"), ruh, "100"));
        deptMap.put("PROC", ensureDept("PROC", "Procurement", "المشتريات", execId, c.employees.get("EMP-006"), ruh, "120"));
        deptMap.put("SALES", ensureDept("SALES", "Sales & Distribution", "المبيعات والتوزيع", execId, c.employees.get("EMP-011"), ruh, "130"));
        deptMap.put("WH", ensureDept("WH", "Warehouse & Logistics", "المستودعات واللوجستيات", execId, c.employees.get("EMP-012"), ruh, "140"));
        deptMap.put("HR", ensureDept("HR", "Human Resources", "الموارد البشرية", execId, c.employees.get("EMP-010"), ruh, "100"));
        deptMap.put("JED", ensureDept("JED", "Jeddah Operations", "عمليات جدة", execId, c.employees.get("EMP-008"), jed, "200"));

        Map<String, Long> locMap = new HashMap<>();
        for (Location l : locations.findAll()) locMap.put(l.getCode(), l.getId());

        List<EmpDetail> details = List.of(
                new EmpDetail("EMP-001", "عبدالله الراشد", "ceo@demo.local", "+966500001001", Gender.Male,
                        LocalDate.of(1975, 4, 12), "SA", "1012345601", "10000101", LocalDate.of(2020, 1, 15),
                        ContractType.Unlimited, null, "EXEC", "CEO", "RUH-HQ", "100", "80", "Al Rajhi Bank", "000000000101"),
                new EmpDetail("EMP-002", "فيصل العتيبي", "cfo@demo.local", "+966500001002", Gender.Male,
                        LocalDate.of(1979, 8, 22), "SA", "1012345602", "10000102", LocalDate.of(2020, 6, 1),
                        ContractType.Unlimited, null, "FIN", "CFO", "RUH-HQ", "100", "80", "Al Rajhi Bank", "000000000102"),
                new EmpDetail("EMP-003", "محمد قريشي", "finmgr@demo.local", "+966500001003", Gender.Male,
                        LocalDate.of(1983, 2, 10), "PK", "2112345603", "10000103", LocalDate.of(2021, 3, 1),
                        ContractType.Limited, LocalDate.of(2027, 2, 28), "FIN", "FIN_MGR", "RUH-HQ", "100", "10", "Saudi National Bank", "000000000103"),
                new EmpDetail("EMP-004", "نورة الحربي", "accountant@demo.local", "+966500001004", Gender.Female,
                        LocalDate.of(1989, 11, 5), "SA", "1012345604", "10000104", LocalDate.of(2022, 1, 10),
                        ContractType.Unlimited, null, "FIN", "SR_ACCT", "RUH-HQ", "100", "80", "Al Rajhi Bank", "000000000104"),
                new EmpDetail("EMP-005", "عمر صديقي", "accountant2@demo.local", "+966500001005", Gender.Male,
                        LocalDate.of(1991, 6, 18), "PK", "2112345605", "10000105", LocalDate.of(2022, 5, 1),
                        ContractType.Limited, LocalDate.of(2027, 4, 30), "JED", "ACCT", "JED-BR", "200", "10", "Saudi National Bank", "000000000105"),
                new EmpDetail("EMP-006", "خالد الدوسري", "procurement@demo.local", "+966500001006", Gender.Male,
                        LocalDate.of(1982, 9, 30), "SA", "1012345606", "10000106", LocalDate.of(2021, 2, 1),
                        ContractType.Unlimited, null, "PROC", "PROC_MGR", "RUH-HQ", "120", "80", "Al Rajhi Bank", "000000000106"),
                new EmpDetail("EMP-007", "سانجاي كومار", "buyer@demo.local", "+966500001007", Gender.Male,
                        LocalDate.of(1988, 3, 14), "IN", "2112345607", "10000107", LocalDate.of(2023, 2, 1),
                        ContractType.Limited, LocalDate.of(2027, 1, 31), "PROC", "BUYER", "RUH-HQ", "120", "10", "Saudi National Bank", "000000000107"),
                new EmpDetail("EMP-008", "يوسف المطيري", "buyer2@demo.local", "+966500001008", Gender.Male,
                        LocalDate.of(1992, 12, 3), "SA", "1012345608", "10000108", LocalDate.of(2023, 7, 1),
                        ContractType.Unlimited, null, "JED", "BUYER", "JED-BR", "200", "80", "Al Rajhi Bank", "000000000108"),
                new EmpDetail("EMP-009", "طارق محمود", "store@demo.local", "+966500001009", Gender.Male,
                        LocalDate.of(1990, 5, 25), "EG", "2112345609", "10000109", LocalDate.of(2023, 4, 15),
                        ContractType.Limited, LocalDate.of(2027, 4, 14), "WH", "STOREKEEPER", "RUH-WH", "140", "20", "Riyad Bank", "000000000109"),
                new EmpDetail("EMP-010", "هدى الغامدي", "hr@demo.local", "+966500001010", Gender.Female,
                        LocalDate.of(1987, 7, 19), "SA", "1012345610", "10000110", LocalDate.of(2021, 9, 1),
                        ContractType.Unlimited, null, "HR", "HR_OFFICER", "RUH-HQ", "100", "80", "Al Rajhi Bank", "000000000110"),
                new EmpDetail("EMP-011", "ريم الشهري", "reem.shehri@demo.local", "+966500001011", Gender.Female,
                        LocalDate.of(1993, 1, 28), "SA", "1012345611", "10000111", LocalDate.of(2023, 3, 1),
                        ContractType.Unlimited, null, "SALES", "SALES_EXEC", "RUH-HQ", "130", "80", "Al Rajhi Bank", "000000000111"),
                new EmpDetail("EMP-012", "أرون ناير", "arun.nair@demo.local", "+966500001012", Gender.Male,
                        LocalDate.of(1986, 10, 9), "IN", "2112345612", "10000112", LocalDate.of(2023, 3, 1),
                        ContractType.Limited, LocalDate.of(2027, 2, 28), "WH", "WH_SUP", "RUH-WH", "140", "10", "Saudi National Bank", "000000000112"),
                new EmpDetail("EMP-013", "مسؤول النظام", "admin@demo.local", "+966500001013", Gender.Male,
                        LocalDate.of(1984, 5, 1), "SA", "1012345613", "10000113", LocalDate.of(2020, 1, 1),
                        ContractType.Unlimited, null, "EXEC", "ERP_ADMIN", "RUH-HQ", "100", "80", "Al Rajhi Bank", "000000000113")
        );

        ChecklistTemplate onb = checklistSvc.saveTemplate(new HrChecklistService.ChecklistTemplateInput(
                "ONB-STD", "Standard Onboarding Checklist", ChecklistKind.Onboarding, true,
                List.of(
                        new HrChecklistService.ChecklistTaskInput("Verify National ID / Iqama & Contract", c.users.get("hr@demo.local"), 1, true),
                        new HrChecklistService.ChecklistTaskInput("Issue Laptop & Security Badge", c.adminUserId, 2, false),
                        new HrChecklistService.ChecklistTaskInput("GOSI & Muqeem Registration", c.users.get("hr@demo.local"), 5, false)
                )
        ), null);
        checklistSvc.saveTemplate(new HrChecklistService.ChecklistTemplateInput(
                "OFF-STD", "Standard Offboarding Checklist", ChecklistKind.Offboarding, true,
                List.of(
                        new HrChecklistService.ChecklistTaskInput("Collect Company Laptop & Keys", c.adminUserId, 0, true),
                        new HrChecklistService.ChecklistTaskInput("Deactivate System Access & Badges", c.adminUserId, 0, false),
                        new HrChecklistService.ChecklistTaskInput("Complete Final Settlement Sign-off", c.users.get("hr@demo.local"), 2, true)
                )
        ), null);

        for (EmpDetail ed : details) {
            Employee e = employees.findByEmployeeNumber(ed.empNo()).orElse(null);
            if (e == null) continue;
            e.setFullNameAr(ed.fullNameAr());
            e.setEmail(ed.email());
            e.setMobile(ed.mobile());
            e.setGender(ed.gender());
            e.setDateOfBirth(ed.dob());
            e.setNationality(ed.nat());
            e.setNationalId(ed.nid());
            e.setGosiType("SA".equals(ed.nat()) ? GosiType.Saudi : GosiType.NonSaudi);
            e.setGosiNumber(ed.gosiNo());
            e.setHireDate(ed.hire());
            e.setProbationEndDate(ed.hire().plusDays(90));
            e.setContractType(ed.contract());
            e.setContractEndDate(ed.contractEnd());
            e.setDepartmentId(deptMap.get(ed.deptCode()).getId());
            Job job = jobMap.get(ed.jobCode());
            e.setJobId(job.getId());
            e.setGradeId(job.getGradeId());
            e.setLocationId(locMap.get(ed.locCode()));
            e.setCostCentre(ed.costCentre());
            e.setPayMethod(PayMethod.Bank);
            e = employees.save(e);

            if (bankAccts.findByEmployeeIdAndIsActiveTrue(e.getId()).isEmpty()) {
                EmployeeBankAccount ba = new EmployeeBankAccount();
                ba.setEmployeeId(e.getId());
                ba.setBankCode(ed.bankCode());
                ba.setBankName(ed.bankName());
                ba.setIban(ksaIban(ed.bankCode(), "000000" + ed.acct18()));
                ba.setPrimary(true);
                ba.setActive(true);
                bankAccts.save(ba);
            }

            if (docs.findByEmployeeId(e.getId()).isEmpty()) {
                boolean saudi = "SA".equals(ed.nat());
                EmployeeDocument idDoc = new EmployeeDocument();
                idDoc.setEmployeeId(e.getId());
                idDoc.setDocType(saudi ? EmployeeDocType.NationalId : EmployeeDocType.Iqama);
                idDoc.setNumber(ed.nid());
                idDoc.setIssueDate(ed.hire());
                idDoc.setExpiryDate("EMP-007".equals(ed.empNo()) ? LocalDate.of(2026, 12, 20)
                        : ("EMP-009".equals(ed.empNo()) ? LocalDate.of(2026, 12, 28) : LocalDate.of(2028, 6, 30)));
                idDoc.setIssuePlace(saudi ? "Riyadh" : "Jawazat Riyadh");
                idDoc.setAlertDaysBefore(60);
                docs.save(idDoc);
            }
        }

        // Open onboarding checklist for EMP-008 & assign physical assets
        Employee emp8 = employees.findByEmployeeNumber("EMP-008").orElse(null);
        if (emp8 != null) {
            checklistSvc.open(emp8, ChecklistKind.Onboarding, onb.getId(), LocalDate.of(2026, 10, 1));
            assignAsset(emp8.getId(), "Dell Latitude 5440 Laptop", "DL-5440-008", c.d(1, 15));
        }
        Employee emp4 = employees.findByEmployeeNumber("EMP-004").orElse(null);
        if (emp4 != null) assignAsset(emp4.getId(), "Lenovo ThinkPad T14", "LN-T14-004", c.d(2, 1));
        Employee emp9 = employees.findByEmployeeNumber("EMP-009").orElse(null);
        if (emp9 != null) assignAsset(emp9.getId(), "Zebra Handheld Barcode Scanner", "ZB-220-009", c.d(3, 10));
    }

    private Department ensureDept(String code, String name, String nameAr, Long parentId, Long mgrId, long ouId, String cc) {
        return depts.findByCode(code).orElseGet(() -> {
            Department d = new Department();
            d.setCode(code);
            d.setName(name);
            d.setNameAr(nameAr);
            d.setParentId(parentId);
            d.setManagerEmployeeId(mgrId);
            d.setOperatingUnitId(ouId);
            d.setCostCentre(cc);
            d.setActive(true);
            return depts.save(d);
        });
    }

    private void assignAsset(long empId, String desc, String serial, LocalDate date) {
        if (!assets.findByEmployeeIdOrderByAssignedOnDesc(empId).isEmpty()) return;
        EmployeeAsset a = new EmployeeAsset();
        a.setEmployeeId(empId);
        a.setDescription(desc);
        a.setSerialNumber(serial);
        a.setAssignedOn(date);
        a.setCondition("Good");
        assets.save(a);
    }

    private static String ksaIban(String bankCode2, String bban18) {
        String bban = bankCode2 + bban18; // 20 chars -> 24 char KSA IBAN
        BigInteger mod = new BigInteger(bban + "281000").mod(BigInteger.valueOf(97));
        int chk = 98 - mod.intValue();
        return String.format(Locale.ROOT, "SA%02d%s", chk, bban);
    }
}
