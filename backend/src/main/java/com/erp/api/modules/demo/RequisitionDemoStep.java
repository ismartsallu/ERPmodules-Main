package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import com.erp.api.modules.po.*;
import com.erp.api.modules.workflow.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Component
public class RequisitionDemoStep implements DemoStep {
    private record ReqLineSpec(String item, String desc, BigDecimal qty, BigDecimal price, String account, String org) {}
    private record ReqSpec(String user, int month, int day, String ou, RequisitionType type, String desc, String fate, List<ReqLineSpec> lines) {}

    private static BigDecimal bd(double v) { return BigDecimal.valueOf(v); }

    private static final List<ReqSpec> SPECS = List.of(
            new ReqSpec("store@demo.local", 7, 3, "ANT-RUH", RequisitionType.Item, "Site PPE replenishment", "Draft",
                    List.of(new ReqLineSpec("PPE-HLM-WHT", null, bd(100), bd(28), null, "RWH"), new ReqLineSpec("PPE-GOG", null, bd(80), bd(12.5), null, "RWH"))),
            new ReqSpec("store@demo.local", 7, 8, "ANT-RUH", RequisitionType.Item, "Nitrile gloves for the clinic and workshop", "Approved",
                    List.of(new ReqLineSpec("PPE-GLV-NIT", null, bd(60), bd(85), null, "RWH"))),
            new ReqSpec("buyer@demo.local", 8, 4, "ANT-RUH", RequisitionType.Item, "Bearings for pump maintenance programme", "Approved",
                    List.of(new ReqLineSpec("SPM-BRG-6205", null, bd(200), bd(14), null, "RWH"), new ReqLineSpec("SPM-BRG-6308", null, bd(80), bd(38), null, "RWH"))),
            new ReqSpec("buyer@demo.local", 8, 19, "ANT-RUH", RequisitionType.Item, "Electrical spares - switchgear", "Approved",
                    List.of(new ReqLineSpec("SPE-MCB-32A", null, bd(60), bd(42), null, "RWH"), new ReqLineSpec("SPE-CONT-25A", null, bd(30), bd(55), null, "RWH"))),
            new ReqSpec("store@demo.local", 9, 2, "ANT-RUH", RequisitionType.Item, "Replacement pumps for line 2", "Pending",
                    List.of(new ReqLineSpec("SPM-PUMP-2HP", null, bd(3), bd(4200), null, "RWH"))),
            new ReqSpec("buyer2@demo.local", 9, 15, "ANT-JED", RequisitionType.Item, "Jeddah branch office supplies", "Approved",
                    List.of(new ReqLineSpec("OFC-PPR-A4", null, bd(400), bd(11.5), null, "JWH"), new ReqLineSpec("OFC-TNR-85A", null, bd(20), bd(310), null, "JWH"))),
            new ReqSpec("buyer@demo.local", 9, 24, "ANT-RUH", RequisitionType.Service, "Annual HVAC maintenance visit", "Approved",
                    List.of(new ReqLineSpec("SRV-MAINT-HVAC", null, bd(40), bd(150), "140.52020", null))),
            new ReqSpec("buyer@demo.local", 10, 1, "ANT-RUH", RequisitionType.Service, "Instrument calibration", "Pending",
                    List.of(new ReqLineSpec("SRV-CALIB", null, bd(24), bd(220), "200.52020", null))),
            new ReqSpec("buyer@demo.local", 10, 6, "ANT-RUH", RequisitionType.Service, "Office partition and signage works", "Approved",
                    List.of(new ReqLineSpec(null, "Office partition and signage works, Riyadh HQ", bd(1), bd(8000), "100.52040", null))),
            new ReqSpec("store@demo.local", 10, 10, "ANT-RUH", RequisitionType.Item, "Spare V-belts (approved, then cancelled)", "Cancelled",
                    List.of(new ReqLineSpec("SPM-BELT-B52", null, bd(40), bd(65), null, "RWH"))),
            new ReqSpec("buyer2@demo.local", 10, 14, "ANT-JED", RequisitionType.Item, "Sanitiser and water for the Jeddah warehouse", "Rejected",
                    List.of(new ReqLineSpec("OFC-SANT-500", null, bd(120), bd(9), null, "JWH"), new ReqLineSpec("OFC-WATER-330", null, bd(200), bd(18), null, "JWH"))),
            new ReqSpec("admin", 10, 22, "ANT-RUH", RequisitionType.Repair, "Emergency repair of chiller compressor", "Emergency",
                    List.of(new ReqLineSpec(null, "Chiller compressor emergency repair, server room cooling down", bd(1), bd(28500), "100.52030", null))),
            new ReqSpec("buyer@demo.local", 10, 27, "ANT-RUH", RequisitionType.Item, "Cable and lighting for the new bay", "Draft",
                    List.of(new ReqLineSpec("SPE-CBL-4MM", null, bd(1500), bd(6.2), null, "RWH"), new ReqLineSpec("SPE-LED-50W", null, bd(24), bd(95), null, "RWH")))
    );

    private final RequisitionService svc;
    private final WorkflowService wf;
    private final ApprovalLimitRepository limitsRepo;
    private final WorkflowInstanceRepository wfInstRepo;
    private final WorkflowStepRepository wfStepsRepo;
    private final ItemRepository itemRepo;
    private final InventoryOrgRepository orgRepo;
    private final UomRepository uomRepo;

    public RequisitionDemoStep(
            RequisitionService svc, WorkflowService wf, ApprovalLimitRepository limitsRepo,
            WorkflowInstanceRepository wfInstRepo, WorkflowStepRepository wfStepsRepo,
            ItemRepository itemRepo, InventoryOrgRepository orgRepo, UomRepository uomRepo
    ) {
        this.svc = svc;
        this.wf = wf;
        this.limitsRepo = limitsRepo;
        this.wfInstRepo = wfInstRepo;
        this.wfStepsRepo = wfStepsRepo;
        this.itemRepo = itemRepo;
        this.orgRepo = orgRepo;
        this.uomRepo = uomRepo;
    }

    @Override
    public int order() {
        return 130;
    }

    @Override
    public void run(DemoContext c) {
        for (String[] lim : new String[][]{
                {"Procurement Manager", "100000"},
                {"Chief Financial Officer", "5000000"},
                {"Chief Executive Officer", "50000000"}
        }) {
            ApprovalLimit al = new ApprovalLimit();
            al.setDocumentType(RequisitionService.DOC_TYPE);
            al.setJobTitle(lim[0]);
            al.setMaxAmount(new BigDecimal(lim[1]));
            limitsRepo.save(al);
        }

        Map<String, Long> items = new HashMap<>();
        itemRepo.findAll().forEach(i -> items.put(i.getCode(), i.getId()));
        Map<String, Long> orgs = new HashMap<>();
        orgRepo.findAll().forEach(o -> orgs.put(o.getCode(), o.getId()));
        long eaUom = uomRepo.findByCode("EA").orElseThrow().getId();
        long pm = c.users.get("procurement@demo.local");

        for (ReqSpec s : SPECS) {
            long creator = "admin".equals(s.user()) ? c.adminUserId : c.users.get(s.user());
            c.actAs(creator);
            LocalDate date = c.d(s.month(), s.day());
            List<RequisitionService.RequisitionLineInput> lines = new ArrayList<>();
            for (ReqLineSpec l : s.lines()) {
                lines.add(new RequisitionService.RequisitionLineInput(
                        l.item() == null ? null : items.get(l.item()),
                        null,
                        l.desc(),
                        l.item() == null ? eaUom : null,
                        l.qty(),
                        l.price(),
                        date.plusDays(21),
                        l.org() == null ? DestinationType.Expense : DestinationType.Inventory,
                        l.org() == null ? null : orgs.get(l.org()),
                        null,
                        l.account() == null ? null : c.acc(l.account()),
                        null, null, null
                ));
            }
            Requisition r = svc.create(new RequisitionService.RequisitionInput(
                    c.operatingUnits.get(s.ou()), s.type(), s.desc(), null, lines
            ));
            if ("Draft".equals(s.fate())) continue;

            boolean emg = "Emergency".equals(s.fate());
            svc.submit(r.getId(), emg, emg ? "Production line down, no time for the approval cycle." : null, date);

            if ("Approved".equals(s.fate()) || "Cancelled".equals(s.fate()) || "Rejected".equals(s.fate())) {
                WorkflowInstance inst = wfInstRepo.findByDocumentTypeAndDocumentIdOrderByIdDesc(RequisitionService.DOC_TYPE, r.getId()).stream()
                        .filter(i -> i.getStatus() == InstanceStatus.Pending)
                        .findFirst().orElseThrow();
                WorkflowStep step = wfStepsRepo.findByInstanceIdOrderBySeqAsc(inst.getId()).stream()
                        .filter(st -> st.getStatus() == StepStatus.Pending)
                        .findFirst().orElseThrow();
                c.actAs(pm);
                if ("Rejected".equals(s.fate())) {
                    wf.act(step.getId(), "reject", "Duplicate of the stock already on order; re-submit with the corrected quantity.", null);
                } else {
                    wf.act(step.getId(), "approve", "Approved within budget.", null);
                }
            }
            if ("Cancelled".equals(s.fate())) {
                c.actAs(creator);
                svc.cancel(r.getId(), date.plusDays(2));
            }
        }
    }
}
