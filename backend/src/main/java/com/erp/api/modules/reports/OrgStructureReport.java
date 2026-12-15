package com.erp.api.modules.reports;

import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.Perm;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Component
public class OrgStructureReport implements ErpReport {
    private final LegalEntityRepository entities;
    private final LedgerRepository ledgers;
    private final OperatingUnitRepository ous;

    public OrgStructureReport(LegalEntityRepository entities, LedgerRepository ledgers, OperatingUnitRepository ous) {
        this.entities = entities;
        this.ledgers = ledgers;
        this.ous = ous;
    }

    @Override public String code() { return "org-structure"; }
    @Override public String title() { return "Organisation structure"; }
    @Override public String module() { return "Organisation"; }
    @Override public String permission() { return Perm.ORG_VIEW; }
    @Override public List<ReportParameter> parameters() { return List.of(); }

    @Override
    public ReportResult run(Map<String, String> args) {
        List<LegalEntity> leList = entities.findAll().stream().sorted(Comparator.comparing(LegalEntity::getCode)).toList();
        List<Ledger> ledgerList = ledgers.findAll().stream().sorted(Comparator.comparing(Ledger::getName)).toList();
        List<OperatingUnit> ouList = ous.findAll().stream().sorted(Comparator.comparing(OperatingUnit::getCode)).toList();

        List<Object[]> rows = new ArrayList<>();
        for (LegalEntity le : leList) {
            List<Ledger> leLedgers = ledgerList.stream().filter(l -> l.getLegalEntityId() == le.getId()).toList();
            if (leLedgers.isEmpty()) {
                rows.add(new Object[]{le.getCode(), le.getName(), le.getFunctionalCurrency(), null, null, null, null});
            } else {
                for (Ledger l : leLedgers) {
                    List<OperatingUnit> lOus = ouList.stream().filter(o -> o.getLedgerId() == l.getId()).toList();
                    if (lOus.isEmpty()) {
                        rows.add(new Object[]{le.getCode(), le.getName(), le.getFunctionalCurrency(), l.getName(), l.getCurrency(), null, null});
                    } else {
                        for (OperatingUnit o : lOus) {
                            rows.add(new Object[]{le.getCode(), le.getName(), le.getFunctionalCurrency(), l.getName(), l.getCurrency(), o.getCode(), o.getName()});
                        }
                    }
                }
            }
        }

        return new ReportResult(
                List.of(
                        new ReportColumn("leCode", "Legal entity"),
                        new ReportColumn("leName", "Name"),
                        new ReportColumn("leCurrency", "Functional currency"),
                        new ReportColumn("ledger", "Ledger"),
                        new ReportColumn("ledgerCurrency", "Ledger currency"),
                        new ReportColumn("ouCode", "Operating unit"),
                        new ReportColumn("ouName", "OU name")
                ),
                rows
        );
    }
}
