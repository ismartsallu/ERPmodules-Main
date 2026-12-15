package com.erp.api.modules.inv;

import com.erp.api.modules.org.*;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/inv/orgs/{orgId}/periods")
public class InvPeriodsController {
    public record InvPeriodRow(long periodId, String name, int fiscalYear, int periodNum,
                               LocalDate startDate, LocalDate endDate, String status, Instant closedAt) {}

    private final InvInquiryHelper inquiry;
    private final InvPeriodRepository invPeriodRepo;
    private final LedgerRepository ledgerRepo;
    private final AccountingPeriodRepository accPeriodRepo;
    private final LedgerPeriodStatusRepository lpsRepo;
    private final MoveOrderRepository moRepo;

    public InvPeriodsController(
            InvInquiryHelper inquiry, InvPeriodRepository invPeriodRepo,
            LedgerRepository ledgerRepo, AccountingPeriodRepository accPeriodRepo,
            LedgerPeriodStatusRepository lpsRepo, MoveOrderRepository moRepo) {
        this.inquiry = inquiry;
        this.invPeriodRepo = invPeriodRepo;
        this.ledgerRepo = ledgerRepo;
        this.accPeriodRepo = accPeriodRepo;
        this.lpsRepo = lpsRepo;
        this.moRepo = moRepo;
    }

    @GetMapping
    @RequirePermission(InvPerm.VIEW)
    public List<InvPeriodRow> list(@PathVariable long orgId) {
        return rows(inquiry.org(orgId, InvPerm.VIEW));
    }

    @PostMapping("/{periodId}/open")
    @RequirePermission(InvPerm.PERIOD_CLOSE)
    @Transactional
    public InvPeriodRow open(@PathVariable long orgId, @PathVariable long periodId) {
        InventoryOrg org = inquiry.org(orgId, InvPerm.PERIOD_CLOSE);
        List<AccountingPeriod> seq = sequence(org);
        int idx = indexOf(seq, periodId);
        if (idx < 0) throw new DomainException("Period is not a regular period of this org's ledger calendar.");
        Set<Long> opened = new HashSet<>();
        invPeriodRepo.findByOrgId(orgId).forEach(p -> opened.add(p.getPeriodId()));
        if (opened.contains(periodId)) throw new DomainException(seq.get(idx).getName() + " is already opened.");
        for (int i = 0; i < idx; i++) {
            if (!opened.contains(seq.get(i).getId())) {
                throw new DomainException("Open " + seq.get(i).getName() + " first: inventory periods are opened in sequence.");
            }
        }
        LedgerPeriodStatus gl = lpsRepo.findByLedgerIdAndPeriodId(org.getLedgerId(), periodId).orElse(null);
        if (gl != null && gl.getStatus() == PeriodStatus.PermanentlyClosed) {
            throw new DomainException("GL period " + seq.get(idx).getName() + " is permanently closed.");
        }
        InvPeriod ip = new InvPeriod();
        ip.setOrgId(orgId);
        ip.setPeriodId(periodId);
        ip.setStatus(InvPeriodStatus.Open);
        invPeriodRepo.save(ip);
        return one(org, periodId);
    }

    @PostMapping("/{periodId}/close")
    @RequirePermission(InvPerm.PERIOD_CLOSE)
    @Transactional
    public InvPeriodRow close(@PathVariable long orgId, @PathVariable long periodId) {
        InventoryOrg org = inquiry.org(orgId, InvPerm.PERIOD_CLOSE);
        List<AccountingPeriod> seq = sequence(org);
        int idx = indexOf(seq, periodId);
        if (idx < 0) throw new DomainException("Period is not a regular period of this org's ledger calendar.");
        List<InvPeriod> all = invPeriodRepo.findByOrgId(orgId);
        InvPeriod row = all.stream().filter(r -> r.getPeriodId() == periodId).findFirst()
                .orElseThrow(() -> new DomainException(seq.get(idx).getName() + " has not been opened."));
        if (row.getStatus() != InvPeriodStatus.Open) throw new DomainException(seq.get(idx).getName() + " is already closed.");
        Set<Long> earlier = new HashSet<>();
        for (int i = 0; i < idx; i++) earlier.add(seq.get(i).getId());
        if (all.stream().anyMatch(r -> r.getStatus() == InvPeriodStatus.Open && earlier.contains(r.getPeriodId()))) {
            throw new DomainException("Close the earlier inventory periods first.");
        }
        LocalDate end = seq.get(idx).getEndDate();
        InvInquiryHelper.ShipmentLine stuck = inquiry.shipmentsForOrg(orgId).stream()
                .filter(s -> s.fromOrgId() == orgId && !s.shipDate().isAfter(end) && s.remaining().compareTo(BigDecimal.ZERO) > 0)
                .findFirst().orElse(null);
        if (stuck != null) {
            throw new DomainException("Shipment " + stuck.shipmentNumber() + " shipped from this org is still in transit ("
                    + stuck.remaining() + " not received).");
        }
        MoveOrder pendingMo = moRepo.findByOrgIdAndStatusIn(orgId, List.of(MoveOrderStatus.Approved, MoveOrderStatus.PartiallyTransacted))
                .stream()
                .filter(m -> m.getDateRequired() == null || !m.getDateRequired().isAfter(end))
                .findFirst().orElse(null);
        if (pendingMo != null) throw new DomainException("Move order " + pendingMo.getNumber() + " is approved but not fully transacted.");
        row.setStatus(InvPeriodStatus.Closed);
        row.setClosedAt(Instant.now());
        invPeriodRepo.save(row);
        return one(org, periodId);
    }

    @PostMapping("/{periodId}/reopen")
    @RequirePermission(InvPerm.PERIOD_CLOSE)
    @Transactional
    public InvPeriodRow reopen(@PathVariable long orgId, @PathVariable long periodId) {
        InventoryOrg org = inquiry.org(orgId, InvPerm.PERIOD_CLOSE);
        List<AccountingPeriod> seq = sequence(org);
        List<InvPeriod> all = invPeriodRepo.findByOrgId(orgId);
        InvPeriod row = all.stream().filter(r -> r.getPeriodId() == periodId).findFirst()
                .orElseThrow(() -> new DomainException("Period has not been opened."));
        if (row.getStatus() != InvPeriodStatus.Closed) throw new DomainException("Only a closed period can be reopened.");
        Set<Long> closedIds = new HashSet<>();
        all.stream().filter(r -> r.getStatus() == InvPeriodStatus.Closed).forEach(r -> closedIds.add(r.getPeriodId()));
        AccountingPeriod latestClosed = null;
        for (AccountingPeriod p : seq) if (closedIds.contains(p.getId())) latestClosed = p;
        if (latestClosed == null || latestClosed.getId() != periodId) {
            throw new DomainException("Only the latest closed inventory period can be reopened.");
        }
        LedgerPeriodStatus gl = lpsRepo.findByLedgerIdAndPeriodId(org.getLedgerId(), periodId).orElse(null);
        if (gl == null || gl.getStatus() != PeriodStatus.Open) {
            throw new DomainException("The GL period must be Open to reopen the inventory period.");
        }
        row.setStatus(InvPeriodStatus.Open);
        row.setClosedAt(null);
        invPeriodRepo.save(row);
        return one(org, periodId);
    }

    private List<AccountingPeriod> sequence(InventoryOrg org) {
        long calId = ledgerRepo.findById(org.getLedgerId()).orElseThrow().getCalendarId();
        return accPeriodRepo.findByCalendar(calId, null).stream().filter(p -> !p.isAdjustment()).toList();
    }

    private List<InvPeriodRow> rows(InventoryOrg org) {
        List<AccountingPeriod> periods = sequence(org);
        Map<Long, InvPeriod> state = new HashMap<>();
        invPeriodRepo.findByOrgId(org.getId()).forEach(p -> state.put(p.getPeriodId(), p));
        return periods.stream().map(p -> {
            InvPeriod r = state.get(p.getId());
            return r != null
                    ? new InvPeriodRow(p.getId(), p.getName(), p.getFiscalYear(), p.getPeriodNum(), p.getStartDate(), p.getEndDate(), r.getStatus().name(), r.getClosedAt())
                    : new InvPeriodRow(p.getId(), p.getName(), p.getFiscalYear(), p.getPeriodNum(), p.getStartDate(), p.getEndDate(), "NeverOpened", null);
        }).toList();
    }

    private InvPeriodRow one(InventoryOrg org, long periodId) {
        return rows(org).stream().filter(r -> r.periodId() == periodId).findFirst().orElseThrow();
    }

    private static int indexOf(List<AccountingPeriod> seq, long periodId) {
        for (int i = 0; i < seq.size(); i++) if (seq.get(i).getId() == periodId) return i;
        return -1;
    }
}
