package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import com.erp.api.modules.po.*;
import com.erp.api.modules.tax.TaxCode;
import com.erp.api.modules.tax.TaxCodeRepository;
import com.erp.api.modules.tax.TaxKind;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Component
public class SupplierDemoStep implements DemoStep {
    private record SupSpec(
            String name, String nameAr, SupplierType type, String cr, String vat,
            String country, String city, String terms, String ccy, String whtCode,
            List<String> ous, String iban, String bank, String swift,
            List<String> cats, String item, String contact, String email
    ) {}

    private static final List<SupSpec> SUPPLIERS = List.of(
            new SupSpec("Al Noor Safety Equipment Co.", "شركة النور لمعدات السلامة", SupplierType.Local, "1010458321", "300184226700003", "SA", "Riyadh", "NET30", "SAR", null,
                    List.of("ANT-RUH", "ANT-JED"), "SA3880100000000000000001", "Al Rajhi Bank", "RJHISARI", List.of("PPE.HELMET", "PPE.BOOTS", "PPE.SUIT"), null, "Sara Al Otaibi", "sales@alnoor-safety.example"),
            new SupSpec("Riyadh Electrical Supplies Co.", "شركة الرياض للتوريدات الكهربائية", SupplierType.Local, "1010772314", "310456782300003", "SA", "Riyadh", "NET45", "SAR", null,
                    List.of("ANT-RUH"), "SA2310100000000000000002", "Saudi National Bank", "NCBKSAJE", List.of("SPARES.ELEC"), null, "Faisal Al Qahtani", "orders@riyadh-electrical.example"),
            new SupSpec("Jeddah Industrial Bearings Est.", "مؤسسة جدة للمحامل الصناعية", SupplierType.Local, "4030118875", "302918374600003", "SA", "Jeddah", "NET30", "SAR", null,
                    List.of("ANT-JED"), "SA2220100000000000000003", "Riyad Bank", "RIBLSARI", List.of("SPARES.MECH"), "SPM-PUMP-2HP", "Omar Basha", "sales@jeddah-bearings.example"),
            new SupSpec("Saudi Office Pro Trading", "السعودية للمكتبية المحترفة", SupplierType.Local, "1010655092", "301734529800003", "SA", "Riyadh", "2/10 NET30", "SAR", null,
                    List.of("ANT-RUH", "ANT-JED"), "SA6045100000000000000004", "Saudi British Bank", "SABBSARI", List.of("CONSUMABLE.OFFICE"), null, "Noura Al Shammari", "accounts@officepro.example"),
            new SupSpec("Red Sea Logistics Co.", "شركة البحر الأحمر للخدمات اللوجستية", SupplierType.Local, "4030770123", "305562180900003", "SA", "Jeddah", "NET30", "SAR", null,
                    List.of("ANT-JED"), "SA5955100000000000000005", "Banque Saudi Fransi", "BSFRSARI", List.of(), null, "Hatem Zahrani", "dispatch@redsea-logistics.example"),
            new SupSpec("Najd Mechanical Maintenance Co.", "شركة نجد للصيانة الميكانيكية", SupplierType.Local, "1010330561", "303847615200003", "SA", "Riyadh", "NET30", "SAR", null,
                    List.of("ANT-RUH"), "SA9605100000000000000006", "Alinma Bank", "INMASARI", List.of("SPARES.MECH"), null, "Khalid Dosari", "service@najd-mechanical.example"),
            new SupSpec("Al Faisal Calibration Services", "خدمات الفيصل للمعايرة", SupplierType.Local, "1010245908", "309021346600003", "SA", "Riyadh", "NET30", "SAR", null,
                    List.of("ANT-RUH"), "SA1860100000000000000007", "Bank AlJazira", "JAZRSARI", List.of("SPARES.ELEC"), null, "Yasser Al Harbi", "lab@faisal-calibration.example"),
            new SupSpec("Hijaz Fasteners and Tools Trading", "شركة الحجاز للمسامير والأدوات", SupplierType.Local, "4030551276", "306193758400003", "SA", "Jeddah", "NET60", "SAR", null,
                    List.of("ANT-JED"), "SA1030100000000000000008", "Arab National Bank", "ARNBSARI", List.of("SPARES.MECH"), null, "Majed Ghamdi", "sales@hijaz-fasteners.example"),
            new SupSpec("Al Madar Cable and Wire Co.", "شركة المدار للكابلات والأسلاك", SupplierType.Local, "1010889034", "300962148700003", "SA", "Riyadh", "NET60", "SAR", null,
                    List.of("ANT-RUH"), "SA2810100000000000000009", "Saudi National Bank", "NCBKSAJE", List.of("SPARES.ELEC"), null, "Ali Mutairi", "sales@almadar-cable.example"),
            new SupSpec("Al Yamamah Printing and Stationery", "مطابع اليمامة والقرطاسية", SupplierType.Local, "1010412067", "308275136400003", "SA", "Riyadh", "NET30", "SAR", null,
                    List.of("ANT-RUH"), "SA2720100000000000000010", "Riyad Bank", "RIBLSARI", List.of("CONSUMABLE.OFFICE"), null, "Reem Harbi", "orders@yamamah-print.example"),
            new SupSpec("Tabuk Water and Beverages Co.", "شركة تبوك للمياه والمشروبات", SupplierType.Local, "3550098217", "307418529600003", "SA", "Jeddah", "NET30", "SAR", null,
                    List.of("ANT-JED"), "SA5980100000000000000011", "Al Rajhi Bank", "RJHISARI", List.of("CONSUMABLE.OFFICE"), null, "Turki Saleh", "sales@tabuk-water.example"),
            new SupSpec("Saudi Electricity Company", "الشركة السعودية للكهرباء", SupplierType.Government, "1010050357", null, "SA", "Riyadh", "IMMEDIATE", "SAR", null,
                    List.of("ANT-RUH"), "SA4410100000000000000012", "Saudi National Bank", "NCBKSAJE", List.of(), null, "Billing desk", "billing@se.example"),
            new SupSpec("Staff Advances Account", "سلف الموظفين", SupplierType.Employee, null, null, "SA", "Riyadh", "IMMEDIATE", "SAR", null,
                    List.of("ANT-RUH"), "SA4320100000000000000013", "Riyad Bank", "RIBLSARI", List.of(), null, "Payroll", "payroll@al-noor.example"),
            new SupSpec("Bavaria Motion Drives GmbH", null, SupplierType.Foreign, null, null, "DE", "Munich", "NET60", "EUR", null,
                    List.of("ANT-RUH"), "DE12500105170648489890", "Commerzbank", "COBADEFF", List.of("SPARES.MECH"), null, "Lena Brandt", "export@bavaria-drives.example"),
            new SupSpec("Gulf Freight Services FZE", null, SupplierType.Foreign, null, null, "AE", "Dubai", "NET30", "USD", null,
                    List.of("ANT-JED"), "AE28033000000012345678901", "Emirates NBD", "NBADAEAA", List.of(), null, "Ahmad Rashed", "ops@gulf-freight.example"),
            new SupSpec("Istanbul Ambalaj Sanayi A.S.", null, SupplierType.Foreign, null, null, "TR", "Istanbul", "NET45", "USD", null,
                    List.of("ANT-RUH"), "TR260006100000000000000000", "Turkiye Is Bankasi", "ISBKTRIS", List.of("CONSUMABLE.OFFICE"), null, "Elif Yildiz", "export@ambalaj.example"),
            new SupSpec("Metrology Partners Ltd", null, SupplierType.Foreign, null, null, "GB", "London", "NET60", "GBP", "WHT5-TECH",
                    List.of("ANT-RUH"), "GB29NWBK60161331926819", "NatWest", "NWBKGB2L", List.of(), null, "Oliver Hart", "billing@metrology-partners.example")
    );

    private final SupplierService supSvc;
    private final SupplierRepository suppliersRepo;
    private final SupplierSiteRepository sitesRepo;
    private final SupplierContactRepository contactsRepo;
    private final SupplierBankAccountRepository banksRepo;
    private final ApprovedSupplierItemRepository aslRepo;
    private final PaymentTermRepository termsRepo;
    private final TaxCodeRepository taxRepo;
    private final CategorySetRepository setRepo;
    private final CategoryRepository catRepo;
    private final ItemRepository itemRepo;

    public SupplierDemoStep(
            SupplierService supSvc, SupplierRepository suppliersRepo, SupplierSiteRepository sitesRepo,
            SupplierContactRepository contactsRepo, SupplierBankAccountRepository banksRepo,
            ApprovedSupplierItemRepository aslRepo, PaymentTermRepository termsRepo,
            TaxCodeRepository taxRepo, CategorySetRepository setRepo,
            CategoryRepository catRepo, ItemRepository itemRepo
    ) {
        this.supSvc = supSvc;
        this.suppliersRepo = suppliersRepo;
        this.sitesRepo = sitesRepo;
        this.contactsRepo = contactsRepo;
        this.banksRepo = banksRepo;
        this.aslRepo = aslRepo;
        this.termsRepo = termsRepo;
        this.taxRepo = taxRepo;
        this.setRepo = setRepo;
        this.catRepo = catRepo;
        this.itemRepo = itemRepo;
    }

    @Override
    public int order() {
        return 120;
    }

    @Override
    @Transactional
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        supSvc.seedStandardPaymentTerms();

        Map<String, Long> terms = new HashMap<>();
        termsRepo.findAll().forEach(t -> terms.put(t.getCode(), t.getId()));
        Map<String, Long> whtCodes = new HashMap<>();
        for (TaxCode tc : taxRepo.findAll()) {
            if (tc.getTaxType() == TaxKind.Wht) whtCodes.put(tc.getCode(), tc.getId());
        }
        CategorySet invSet = setRepo.findByCode("INV").orElseThrow();
        Map<String, Long> cats = new HashMap<>();
        catRepo.findByCategorySetIdOrderByCodeAsc(invSet.getId()).forEach(ct -> cats.put(ct.getCode(), ct.getId()));
        Long pumpId = itemRepo.findByCode("SPM-PUMP-2HP").map(Item::getId).orElse(null);

        for (SupSpec d : SUPPLIERS) {
            Supplier s = new Supplier();
            s.setNumber(supSvc.nextSupplierNumber());
            s.setName(d.name());
            s.setNameAr(d.nameAr());
            s.setType(d.type());
            s.setCrNumber(d.cr());
            s.setVatNumber(d.vat());
            s.setCountryCode(d.country());
            s.setPaymentTermId(terms.get(d.terms()));
            s.setCurrency(d.ccy());
            s.setWhtApplicable(d.whtCode() != null);
            s.setWhtTaxCodeId(d.whtCode() == null ? null : whtCodes.get(d.whtCode()));
            s.setStatus(SupplierStatus.Active);
            s = suppliersRepo.save(s);

            boolean ksa = "SA".equals(d.country());
            for (String ou : d.ous()) {
                String city = ksa ? ("ANT-RUH".equals(ou) ? "Riyadh" : "Jeddah") : d.city();
                SupplierSite site = new SupplierSite();
                site.setSupplierId(s.getId());
                site.setCode("ANT-RUH".equals(ou) ? "RUH-01" : "JED-01");
                site.setName(city + " site");
                site.setOperatingUnitId(c.operatingUnits.get(ou));
                site.setAddressLine1("Industrial Area, Unit 12");
                site.setCity(city);
                site.setPostalCode(ksa ? ("ANT-RUH".equals(ou) ? "12211" : "23436") : null);
                site.setCountryCode(d.country());
                site.setPurchasing(true);
                site.setPay(true);
                sitesRepo.save(site);
            }

            SupplierContact sc = new SupplierContact();
            sc.setSupplierId(s.getId());
            sc.setName(d.contact());
            sc.setTitle("Sales");
            sc.setEmail(d.email());
            sc.setPrimary(true);
            contactsRepo.save(sc);

            SupplierBankAccount sb = new SupplierBankAccount();
            sb.setSupplierId(s.getId());
            sb.setBankName(d.bank());
            sb.setAccountName(d.name());
            sb.setAccountNumber(d.iban().substring(4));
            sb.setIban(d.iban());
            sb.setSwiftCode(d.swift());
            sb.setCurrency(d.ccy());
            sb.setPrimary(true);
            sb.setStatus(BankAccountStatus.Active);
            banksRepo.save(sb.withLast4());

            for (String code : d.cats()) {
                ApprovedSupplierItem asl = new ApprovedSupplierItem();
                asl.setSupplierId(s.getId());
                asl.setCategoryId(cats.get(code));
                asl.setStatus(AslStatus.Approved);
                aslRepo.save(asl);
            }
            if (d.item() != null && pumpId != null) {
                ApprovedSupplierItem asl = new ApprovedSupplierItem();
                asl.setSupplierId(s.getId());
                asl.setItemId(pumpId);
                asl.setStatus(AslStatus.Approved);
                aslRepo.save(asl);
            }
        }
    }
}
