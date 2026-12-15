package com.erp.api.modules.demo;

import com.erp.api.modules.ap.ApPeriod;
import com.erp.api.modules.ap.ApPeriodRepository;
import com.erp.api.modules.ap.ApPeriodStatus;
import com.erp.api.modules.ar.ArPeriod;
import com.erp.api.modules.ar.ArPeriodRepository;
import com.erp.api.modules.ar.ArPeriodStatus;
import com.erp.api.modules.inv.InvPeriod;
import com.erp.api.modules.inv.InvPeriodRepository;
import com.erp.api.modules.inv.InvPeriodStatus;
import com.erp.api.modules.inv.InventoryOrg;
import com.erp.api.modules.inv.InventoryOrgRepository;
import com.erp.api.modules.org.LedgerPeriodStatus;
import com.erp.api.modules.org.LedgerPeriodStatusRepository;
import com.erp.api.modules.org.PeriodStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

@Component
public class CurrentPeriodDemoStep implements DemoStep {
    private final LedgerPeriodStatusRepository glStatuses;
    private final ApPeriodRepository apPeriods;
    private final ArPeriodRepository arPeriods;
    private final InvPeriodRepository invPeriods;
    private final InventoryOrgRepository orgRepo;

    public CurrentPeriodDemoStep(
            LedgerPeriodStatusRepository glStatuses,
            ApPeriodRepository apPeriods,
            ArPeriodRepository arPeriods,
            InvPeriodRepository invPeriods,
            InventoryOrgRepository orgRepo
    ) {
        this.glStatuses = glStatuses;
        this.apPeriods = apPeriods;
        this.arPeriods = arPeriods;
        this.invPeriods = invPeriods;
        this.orgRepo = orgRepo;
    }

    @Override
    public int order() {
        return 900;
    }

    @Override
    @Transactional
    public void run(DemoContext c) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (today.getYear() != 2026) return;

        List<Long> orgIds = orgRepo.findAll().stream().map(InventoryOrg::getId).toList();
        boolean arUsesPeriods = !arPeriods.findByLedgerId(c.ledgerId).isEmpty();
        for (int m = 11; m <= today.getMonthValue(); m++) {
            long periodId = c.periodByMonth.get(m);
            LedgerPeriodStatus lps = glStatuses.findByLedgerIdAndPeriodId(c.ledgerId, periodId).orElseThrow();
            lps.setStatus(PeriodStatus.Open);
            glStatuses.save(lps);

            ApPeriod ap = new ApPeriod();
            ap.setLedgerId(c.ledgerId);
            ap.setPeriodId(periodId);
            ap.setStatus(ApPeriodStatus.Open);
            apPeriods.save(ap);

            if (arUsesPeriods) {
                ArPeriod ar = new ArPeriod();
                ar.setLedgerId(c.ledgerId);
                ar.setPeriodId(periodId);
                ar.setStatus(ArPeriodStatus.Open);
                arPeriods.save(ar);
            }
            for (long orgId : orgIds) {
                InvPeriod ip = new InvPeriod();
                ip.setOrgId(orgId);
                ip.setPeriodId(periodId);
                ip.setStatus(InvPeriodStatus.Open);
                invPeriods.save(ip);
            }
        }
    }
}
