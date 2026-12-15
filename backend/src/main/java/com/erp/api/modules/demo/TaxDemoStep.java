package com.erp.api.modules.demo;

import com.erp.api.modules.tax.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Component
public class TaxDemoStep implements DemoStep {
    private final TaxController taxController;
    private final TaxCodeRepository codes;

    public TaxDemoStep(TaxController taxController, TaxCodeRepository codes) {
        this.taxController = taxController;
        this.codes = codes;
    }

    @Override
    public int order() {
        return 60;
    }

    @Override
    @Transactional
    public void run(DemoContext c) {
        taxController.seedKsa();

        long input = c.acc("12030");
        long output = c.acc("22010");
        long wht = c.acc("22020");

        for (TaxCode tc : codes.findAllByOrderByCodeAsc()) {
            if (tc.getTaxType() == TaxKind.Vat) {
                tc.setInputAccountId(input);
                tc.setOutputAccountId(output);
                codes.save(tc);
            }
        }

        for (String[] spec : new String[][]{
                {"WHT5-RENT", "WHT 5% rent (non-resident)", "Rent"},
                {"WHT5-TECH", "WHT 5% technical services (non-resident)", "Technical services"},
                {"WHT15-ROY", "WHT 15% royalties (non-resident)", "Royalties"}
        }) {
            if (codes.findByCode(spec[0]).isEmpty()) {
                TaxCode tc = new TaxCode();
                tc.setCode(spec[0]);
                tc.setName(spec[1]);
                tc.setTaxType(TaxKind.Wht);
                tc.setCategory(spec[2]);
                tc.setRecoverablePercent(BigDecimal.ZERO);
                tc.setWhtPayableAccountId(wht);
                codes.save(tc);
            }
        }
    }
}
