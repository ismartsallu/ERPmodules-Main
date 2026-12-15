package com.erp.api.modules.demo;

import com.erp.api.modules.cm.*;
import org.springframework.stereotype.Component;

@Component
public class CashDemoStep implements DemoStep {
    private final BankRepository banksRepo;
    private final BankAccountRepository acctsRepo;

    public CashDemoStep(BankRepository banksRepo, BankAccountRepository acctsRepo) {
        this.banksRepo = banksRepo;
        this.acctsRepo = acctsRepo;
    }

    @Override
    public int order() {
        return 160;
    }

    @Override
    public void run(DemoContext c) {
        Bank rjhi = new Bank();
        rjhi.setCode("RJHI");
        rjhi.setName("Al Rajhi Bank");
        rjhi.setNameAr("مصرف الراجحي");
        rjhi.setSwiftCode("RJHISARI");
        rjhi.setCountryCode("SA");
        rjhi = banksRepo.save(rjhi);

        Bank snb = new Bank();
        snb.setCode("SNB");
        snb.setName("Saudi National Bank");
        snb.setNameAr("البنك الأهلي السعودي");
        snb.setSwiftCode("NCBKSAJE");
        snb.setCountryCode("SA");
        snb = banksRepo.save(snb);

        long charges = c.acc("52090");

        BankAccount a1 = new BankAccount();
        a1.setBankId(rjhi.getId());
        a1.setLegalEntityId(c.legalEntityId);
        a1.setName("ANT Al Rajhi SAR");
        a1.setAccountNumber("1234567890");
        a1.setIban("SA0380000000608010167519");
        a1.setCurrency("SAR");
        a1.setCashAccountId(c.acc("11020"));
        a1.setBankChargesAccountId(charges);
        a1.setPaymentFileFormat("SARIE");
        acctsRepo.save(a1);

        BankAccount a2 = new BankAccount();
        a2.setBankId(snb.getId());
        a2.setLegalEntityId(c.legalEntityId);
        a2.setName("ANT SNB SAR");
        a2.setAccountNumber("2200456789");
        a2.setIban("SA7380000000608010167520");
        a2.setCurrency("SAR");
        a2.setCashAccountId(c.acc("11030"));
        a2.setBankChargesAccountId(charges);
        a2.setPaymentFileFormat("CSV");
        acctsRepo.save(a2);
    }
}
