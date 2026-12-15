package com.erp.api.modules.demo;

import com.erp.api.modules.inv.*;
import com.erp.api.modules.po.*;
import com.erp.api.modules.workflow.*;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

@Component
public class InternalRequisitionDemoStep implements DemoStep {
    private final RequisitionService reqSvc;
    private final InternalRequisitionService internalSvc;
    private final RequisitionLineRepository reqLinesRepo;
    private final InventoryOrgRepository orgRepo;
    private final SubInventoryRepository subRepo;
    private final LocatorRepository locRepo;
    private final ItemRepository itemRepo;
    private final OnHandBalanceRepository onHandRepo;
    private final WorkflowInstanceRepository wfInstRepo;
    private final WorkflowStepRepository wfStepsRepo;
    private final WorkflowService wf;

    public InternalRequisitionDemoStep(
            RequisitionService reqSvc, InternalRequisitionService internalSvc,
            RequisitionLineRepository reqLinesRepo, InventoryOrgRepository orgRepo,
            SubInventoryRepository subRepo, LocatorRepository locRepo,
            ItemRepository itemRepo, OnHandBalanceRepository onHandRepo,
            WorkflowInstanceRepository wfInstRepo, WorkflowStepRepository wfStepsRepo,
            WorkflowService wf
    ) {
        this.reqSvc = reqSvc;
        this.internalSvc = internalSvc;
        this.reqLinesRepo = reqLinesRepo;
        this.orgRepo = orgRepo;
        this.subRepo = subRepo;
        this.locRepo = locRepo;
        this.itemRepo = itemRepo;
        this.onHandRepo = onHandRepo;
        this.wfInstRepo = wfInstRepo;
        this.wfStepsRepo = wfStepsRepo;
        this.wf = wf;
    }

    @Override
    public int order() {
        return 215;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        InventoryOrg rwh = orgRepo.findByCode("RWH").orElseThrow();
        InventoryOrg jwh = orgRepo.findByCode("JWH").orElseThrow();
        Item item = itemRepo.findByCode("SPM-BRG-6205").orElseThrow();
        long rwhMain = subRepo.findByOrgId(rwh.getId()).stream().filter(s -> "MAIN".equals(s.getCode())).findFirst().orElseThrow().getId();
        long jwhMain = subRepo.findByOrgId(jwh.getId()).stream().filter(s -> "MAIN".equals(s.getCode())).findFirst().orElseThrow().getId();

        Requisition r = reqSvc.create(new RequisitionService.RequisitionInput(
                jwh.getOperatingUnitId(), RequisitionType.Internal,
                "Bearings for the Jeddah workshop from Riyadh stores", null,
                List.of(new RequisitionService.RequisitionLineInput(
                        item.getId(), null, null, null, BigDecimal.valueOf(30), null,
                        c.d(10, 25), DestinationType.Inventory, jwh.getId(), jwhMain,
                        null, null, rwh.getId(), rwhMain
                ))
        ));
        reqSvc.submit(r.getId(), false, null, c.d(10, 18));

        WorkflowInstance inst = wfInstRepo.findByDocumentTypeAndDocumentIdOrderByIdDesc(RequisitionService.DOC_TYPE, r.getId()).stream()
                .filter(i -> i.getStatus() == InstanceStatus.Pending)
                .findFirst().orElseThrow();
        WorkflowStep step = wfStepsRepo.findByInstanceIdOrderBySeqAsc(inst.getId()).stream()
                .filter(s -> s.getStatus() == StepStatus.Pending)
                .findFirst().orElseThrow();
        c.actAs(step.getApproverUserId());
        wf.act(step.getId(), "approve", "Approved: stock is available at Riyadh.", null);

        c.actAs(c.adminUserId);
        RequisitionLine line = reqLinesRepo.findByRequisitionIdOrderByLineNumberAsc(r.getId()).get(0);
        OnHandBalance bal = onHandRepo.findByOrgIdAndItemId(rwh.getId(), item.getId()).stream()
                .filter(b -> b.getSubInventoryId() == rwhMain && b.getQuantity().compareTo(BigDecimal.valueOf(30)) >= 0)
                .max(Comparator.comparing(OnHandBalance::getQuantity))
                .orElseThrow();
        List<InventoryEngine.TxnLotInput> lots = bal.getLotNumber().isEmpty() ? null
                : List.of(new InventoryEngine.TxnLotInput(bal.getLotNumber(), null, BigDecimal.valueOf(30)));
        Long shipLoc = bal.getLocatorId() == 0 ? null : bal.getLocatorId();
        internalSvc.shipInternal(r.getId(), new InternalRequisitionService.InternalMoveInput(
                List.of(new InternalRequisitionService.InternalLineAction(
                        line.getId(), BigDecimal.valueOf(30), rwhMain, shipLoc, lots, null
                )),
                c.d(10, 20)
        ));

        Long jwhLoc = onHandRepo.findByOrgIdAndItemId(jwh.getId(), item.getId()).stream()
                .filter(b -> b.getSubInventoryId() == jwhMain)
                .map(OnHandBalance::getLocatorId)
                .filter(id -> id != 0)
                .findFirst()
                .orElseGet(() -> locRepo.findBySubInventoryIdOrderByCodeAsc(jwhMain).stream()
                        .findFirst().map(Locator::getId).orElse(null));
        internalSvc.receiveInternal(r.getId(), new InternalRequisitionService.InternalMoveInput(
                List.of(new InternalRequisitionService.InternalLineAction(
                        line.getId(), BigDecimal.valueOf(30), jwhMain, jwhLoc, lots, null
                )),
                c.d(10, 25)
        ));
    }
}
