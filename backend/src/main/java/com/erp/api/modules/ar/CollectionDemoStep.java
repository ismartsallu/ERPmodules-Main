package com.erp.api.modules.ar;

import com.erp.api.modules.common.LookupType;
import com.erp.api.modules.common.LookupTypeRepository;
import com.erp.api.modules.common.LookupValue;
import com.erp.api.modules.common.LookupValueRepository;
import com.erp.api.modules.demo.DemoContext;
import com.erp.api.modules.demo.DemoStep;
import com.erp.api.shared.DomainException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Component
public class CollectionDemoStep implements DemoStep {
    private final CustomerRepository customers;
    private final ArTransactionRepository txns;
    private final DisputeService disputeSvc;
    private final PaymentPlanService planSvc;
    private final CollectionService collectionSvc;
    private final DunningService dunningSvc;
    private final LookupTypeRepository lookupTypes;
    private final LookupValueRepository lookupValues;

    public CollectionDemoStep(
            CustomerRepository customers, ArTransactionRepository txns,
            DisputeService disputeSvc, PaymentPlanService planSvc,
            CollectionService collectionSvc, DunningService dunningSvc,
            LookupTypeRepository lookupTypes, LookupValueRepository lookupValues
    ) {
        this.customers = customers;
        this.txns = txns;
        this.disputeSvc = disputeSvc;
        this.planSvc = planSvc;
        this.collectionSvc = collectionSvc;
        this.dunningSvc = dunningSvc;
        this.lookupTypes = lookupTypes;
        this.lookupValues = lookupValues;
    }

    @Override
    public int order() {
        return 290;
    }

    @Override
    public void run(DemoContext c) {
        c.actAs(c.adminUserId);
        disputeSvc.ensureLookup();
        ensureOutcomeLookup();

        long collectorId = c.users.getOrDefault("finmgr@demo.local", c.adminUserId);
        List<Customer> custs = customers.findAllByOrderByNumberAsc();
        for (Customer cu : custs) {
            if (cu.getCollectorUserId() == null) {
                cu.setCollectorUserId(collectorId);
                customers.save(cu);
            }
        }

        List<ArTransaction> open = txns.findByOperatingUnitIdInAndStatus(
                        c.operatingUnits.values(), ArTransactionStatus.Complete).stream()
                .filter(t -> t.getTxnClass() == ArTransactionClass.Invoice
                        && t.getAmountDue().compareTo(new BigDecimal("1000.00")) > 0)
                .sorted(Comparator.comparing(ArTransaction::getDueDate).thenComparingLong(ArTransaction::getId))
                .toList();

        if (!open.isEmpty()) {
            ArTransaction disTxn = open.get(0);
            BigDecimal disAmt = disTxn.getAmountDue().multiply(new BigDecimal("0.20")).setScale(2, RoundingMode.HALF_UP);
            try {
                disputeSvc.open(new DisputeService.DisputeInput(
                        disTxn.getId(), disAmt, "QUANTITY",
                        "Customer reported 5 cartons short on dock inspection"
                ));
            } catch (DomainException ignored) {
            }
            collectionSvc.log(new CollectionService.ActivityInput(
                    disTxn.getCustomerId(), disTxn.getId(), CollectionActivityType.Call,
                    "Spoke with AP coordinator regarding disputed short-shipment portion; remaining balance scheduled.",
                    "Accounts Payable", "DISPUTED", c.d(11, 5)
            ));
        }

        if (open.size() > 1) {
            ArTransaction planTxn = open.get(open.size() - 1);
            BigDecimal total = planTxn.getAmountDue();
            BigDecimal part1 = total.multiply(new BigDecimal("0.35")).setScale(2, RoundingMode.HALF_UP);
            BigDecimal part2 = total.multiply(new BigDecimal("0.35")).setScale(2, RoundingMode.HALF_UP);
            BigDecimal part3 = total.subtract(part1).subtract(part2);
            try {
                planSvc.create(new PaymentPlanService.PaymentPlanInput(
                        planTxn.getCustomerId(), List.of(planTxn.getId()),
                        List.of(
                                new PaymentPlanService.InstallmentInput(c.d(10, 31), part1),
                                new PaymentPlanService.InstallmentInput(c.d(11, 30), part2),
                                new PaymentPlanService.InstallmentInput(c.d(12, 31), part3)
                        ),
                        "3-installment structured settlement agreement"
                ));
            } catch (DomainException ignored) {
            }
            collectionSvc.log(new CollectionService.ActivityInput(
                    planTxn.getCustomerId(), planTxn.getId(), CollectionActivityType.Email,
                    "Sent signed 3-month payment plan confirmation and updated statement.",
                    "Finance Contact", "PROMISED", c.d(11, 2)
            ));
        }

        try {
            dunningSvc.createRun(new DunningService.DunningRunInput(c.d(10, 28), null, BigDecimal.ZERO));
        } catch (DomainException ignored) {
        }
    }

    private void ensureOutcomeLookup() {
        if (lookupTypes.findByCode("COLLECTION_OUTCOME").isPresent()) return;
        LookupType lt = new LookupType();
        lt.setCode("COLLECTION_OUTCOME");
        lt.setName("Collection call outcome");
        lt = lookupTypes.save(lt);
        String[][] vals = {
                {"PROMISED", "Promise to pay"}, {"NO_ANSWER", "No answer"},
                {"LEFT_MSG", "Left message"}, {"DISPUTED", "In dispute"},
                {"PAID", "Already remitted"}
        };
        for (int i = 0; i < vals.length; i++) {
            LookupValue lv = new LookupValue();
            lv.setTypeId(lt.getId());
            lv.setCode(vals[i][0]);
            lv.setMeaning(vals[i][1]);
            lv.setSortOrder((i + 1) * 10);
            lookupValues.save(lv);
        }
    }
}
