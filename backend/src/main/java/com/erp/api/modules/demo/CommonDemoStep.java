package com.erp.api.modules.demo;

import com.erp.api.modules.common.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class CommonDemoStep implements DemoStep {
    private final DocumentSequenceRepository seqs;
    private final LookupTypeRepository lookupTypes;
    private final LookupValueRepository lookupValues;

    public CommonDemoStep(
            DocumentSequenceRepository seqs,
            LookupTypeRepository lookupTypes,
            LookupValueRepository lookupValues
    ) {
        this.seqs = seqs;
        this.lookupTypes = lookupTypes;
        this.lookupValues = lookupValues;
    }

    @Override
    public int order() {
        return 50;
    }

    @Override
    @Transactional
    public void run(DemoContext c) {
        for (int yr : new int[]{2026, 2027}) {
            saveSeq("GL_JOURNAL", yr, "JV");
        }
        saveSeq("PO", 2026, "PO");
        for (String[] pair : new String[][]{
                {"PR", "PR"}, {"AP_INVOICE", "APINV"}, {"AR_INVOICE", "ARINV"},
                {"RECEIPT", "GRN"}, {"PAYMENT", "PAY"}
        }) {
            saveSeq(pair[0], null, pair[1]);
        }

        record Lkp(String code, String name, List<String[]> values) {}
        List<Lkp> lookups = List.of(
                new Lkp("PAYMENT_TERMS", "Payment terms", List.of(
                        new String[]{"IMMEDIATE", "Immediate"}, new String[]{"NET15", "Net 15 days"},
                        new String[]{"NET30", "Net 30 days"}, new String[]{"NET60", "Net 60 days"},
                        new String[]{"NET90", "Net 90 days"}
                )),
                new Lkp("PAYMENT_METHOD", "Payment method", List.of(
                        new String[]{"BANK_TRANSFER", "Bank transfer (SARIE)"}, new String[]{"CHEQUE", "Cheque"},
                        new String[]{"CASH", "Cash"}, new String[]{"CARD", "Corporate card"}
                )),
                new Lkp("SHIPPING_METHOD", "Shipping method", List.of(
                        new String[]{"ROAD", "Road freight"}, new String[]{"SEA", "Sea freight"},
                        new String[]{"AIR", "Air freight"}, new String[]{"COURIER", "Courier"},
                        new String[]{"PICKUP", "Customer pickup"}
                )),
                new Lkp("DEPARTMENT", "Department", List.of(
                        new String[]{"FIN", "Finance"}, new String[]{"PROC", "Procurement"},
                        new String[]{"SALES", "Sales"}, new String[]{"WH", "Warehouse"},
                        new String[]{"HR", "Human Resources"}, new String[]{"ADMIN", "Administration"}
                )),
                new Lkp("NATIONALITY", "Nationality", List.of(
                        new String[]{"SA", "Saudi"}, new String[]{"PK", "Pakistani"},
                        new String[]{"IN", "Indian"}, new String[]{"EG", "Egyptian"},
                        new String[]{"LB", "Lebanese"}, new String[]{"PH", "Filipino"}
                )),
                new Lkp("INCOTERMS", "Incoterms", List.of(
                        new String[]{"EXW", "Ex Works"}, new String[]{"FOB", "Free On Board"},
                        new String[]{"CIF", "Cost, Insurance and Freight"}, new String[]{"DAP", "Delivered At Place"},
                        new String[]{"DDP", "Delivered Duty Paid"}
                ))
        );

        for (Lkp l : lookups) {
            LookupType t = new LookupType();
            t.setCode(l.code());
            t.setName(l.name());
            t = lookupTypes.save(t);
            int order = 0;
            for (String[] v : l.values()) {
                order += 10;
                LookupValue lv = new LookupValue();
                lv.setTypeId(t.getId());
                lv.setCode(v[0]);
                lv.setMeaning(v[1]);
                lv.setSortOrder(order);
                lookupValues.save(lv);
            }
        }
    }

    private void saveSeq(String docType, Integer fy, String prefix) {
        DocumentSequence s = new DocumentSequence();
        s.setDocumentType(docType);
        s.setFiscalYear(fy);
        s.setPrefix(prefix);
        s.setPadding(6);
        seqs.save(s);
    }
}
