package com.erp.api.modules.po;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.gl.CodeCombination;
import com.erp.api.modules.gl.CodeCombinationRepository;
import com.erp.api.modules.gl.EncumbranceEntry;
import com.erp.api.modules.gl.EncumbranceEntryRepository;
import com.erp.api.modules.gl.EncumbranceService;
import com.erp.api.modules.inv.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.tax.TaxService;
import com.erp.api.modules.workflow.WorkflowService;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class PoService {
    private final PurchaseOrderRepository pos;
    private final PoLineRepository lines;
    private final PoDistributionRepository dists;
    private final PoRevisionRepository revisions;
    private final SupplierRepository suppliers;
    private final SupplierSiteRepository sites;
    private final ApprovedSupplierItemRepository asls;
    private final PaymentTermRepository terms;
    private final RequisitionRepository reqs;
    private final RequisitionLineRepository reqLines;
    private final ItemRepository items;
    private final ItemStatusRepository itemStatuses;
    private final ItemCategoryRepository itemCats;
    private final UomRepository uoms;
    private final InventoryOrgRepository orgs;
    private final SubInventoryRepository subs;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final ExchangeRateRepository rates;
    private final CodeCombinationRepository combos;
    private final AccountingPeriodRepository periods;
    private final EncumbranceEntryRepository encRepo;
    private final EncumbranceService enc;
    private final TaxService tax;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final WorkflowService wf;
    private final AccessService access;
    private final CurrentUser currentUser;
    private final PoRevisionHelper revHelper;
    private final ObjectMapper om;
    private final EntityManager em;

    public record PoDistInput(Long id, BigDecimal quantity, DestinationType destinationType, Long destinationOrgId,
                              Long subInventoryId, Long chargeAccountId, Long requisitionLineId) {}
    public record PoLineInput(Long id, Long itemId, Long categoryId, String description, Long uomId,
                              BigDecimal quantity, BigDecimal unitPrice, String taxCode, LocalDate needByDate,
                              ReceiptRouting routing, BigDecimal receiptTolerancePercent, ToleranceAction toleranceAction,
                              Long requisitionLineId, Long destinationOrgId, Long subInventoryId, Long chargeAccountId,
                              List<PoDistInput> distributions, Long blanketLineId) {}
    public record PurchaseOrderInput(long operatingUnitId, PoType type, long supplierId, long supplierSiteId,
                                     String currency, String rateType, BigDecimal rate, Long paymentTermId,
                                     String description, String terms, BigDecimal amountLimit, LocalDate agreementEndDate,
                                     Long blanketId, String changeReason, List<PoLineInput> lines) {}
    public record AutocreateLine(long requisitionLineId, BigDecimal quantity) {}
    public record AutocreateInput(List<Long> requisitionLineIds, List<AutocreateLine> lines, long supplierId,
                                  long siteId, String currency, Boolean consolidate, Long blanketId) {}
    public record ReleaseLineInput(long blanketLineId, BigDecimal quantity, LocalDate needByDate,
                                   Long destinationOrgId, Long subInventoryId, Long chargeAccountId, List<PoDistInput> distributions) {}
    public record ReleaseInput(String description, List<ReleaseLineInput> lines) {}

    public PoService(
            PurchaseOrderRepository pos, PoLineRepository lines, PoDistributionRepository dists,
            PoRevisionRepository revisions, SupplierRepository suppliers, SupplierSiteRepository sites,
            ApprovedSupplierItemRepository asls, PaymentTermRepository terms,
            RequisitionRepository reqs, RequisitionLineRepository reqLines,
            ItemRepository items, ItemStatusRepository itemStatuses, ItemCategoryRepository itemCats,
            UomRepository uoms, InventoryOrgRepository orgs, SubInventoryRepository subs,
            OperatingUnitRepository ous, LedgerRepository ledgers, ExchangeRateRepository rates,
            CodeCombinationRepository combos, AccountingPeriodRepository periods,
            EncumbranceEntryRepository encRepo, EncumbranceService enc, TaxService tax,
            NumberingService numbering, DocumentSequenceRepository seqs,
            WorkflowService wf, AccessService access, CurrentUser currentUser,
            PoRevisionHelper revHelper, ObjectMapper om, EntityManager em
    ) {
        this.pos = pos;
        this.lines = lines;
        this.dists = dists;
        this.revisions = revisions;
        this.suppliers = suppliers;
        this.sites = sites;
        this.asls = asls;
        this.terms = terms;
        this.reqs = reqs;
        this.reqLines = reqLines;
        this.items = items;
        this.itemStatuses = itemStatuses;
        this.itemCats = itemCats;
        this.uoms = uoms;
        this.orgs = orgs;
        this.subs = subs;
        this.ous = ous;
        this.ledgers = ledgers;
        this.rates = rates;
        this.combos = combos;
        this.periods = periods;
        this.encRepo = encRepo;
        this.enc = enc;
        this.tax = tax;
        this.numbering = numbering;
        this.seqs = seqs;
        this.wf = wf;
        this.access = access;
        this.currentUser = currentUser;
        this.revHelper = revHelper;
        this.om = om;
        this.em = em;
    }

    public PurchaseOrder get(long id) {
        return pos.findById(id).orElseThrow(() -> new DomainException("Purchase order not found."));
    }

    private String nextNumber(long ouId, LocalDate date) {
        if (seqs.findByDocumentType(PoRules.DOC_TYPE).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(PoRules.DOC_TYPE);
            seq.setPrefix("PO");
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(PoRules.DOC_TYPE, ouId, date);
    }

    private BigDecimal resolveRate(String cur, String ledgerCur, String rateType, LocalDate date, BigDecimal given) {
        if (cur.equalsIgnoreCase(ledgerCur)) return BigDecimal.ONE;
        if (given != null && given.compareTo(BigDecimal.ZERO) > 0) return given;
        String rt = rateType == null || rateType.isBlank() ? "CORPORATE" : rateType.trim().toUpperCase(Locale.ROOT);
        return rates.findAll().stream()
                .filter(r -> r.getFromCurrency().equalsIgnoreCase(cur)
                        && r.getToCurrency().equalsIgnoreCase(ledgerCur)
                        && r.getRateType().equalsIgnoreCase(rt)
                        && !r.getRateDate().isAfter(date))
                .max(Comparator.comparing(ExchangeRate::getRateDate))
                .map(ExchangeRate::getRate)
                .orElseThrow(() -> new DomainException("No " + rt + " exchange rate " + cur + "->" + ledgerCur + " on or before " + date + "."));
    }

    private record BuiltLine(PoLine line, List<PoDistribution> dists, String warning) {}

    private List<BuiltLine> buildLines(PurchaseOrder po, long ledgerId, Long coaId, List<PoLineInput> inputs, List<String> warnings) {
        List<BuiltLine> out = new ArrayList<>();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        int n = 0;
        for (PoLineInput i : inputs) {
            final int lineNum = ++n;
            if (i.quantity() == null || i.quantity().compareTo(BigDecimal.ZERO) < 0) {
                throw new DomainException("Line " + lineNum + ": quantity cannot be negative.");
            }
            if (i.unitPrice() == null || i.unitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new DomainException("Line " + lineNum + ": unit price cannot be negative.");
            }
            Item item = null;
            Long uomId = i.uomId();
            String desc = i.description() == null ? null : i.description().trim();
            if (i.itemId() != null) {
                item = items.findById(i.itemId()).orElseThrow(() -> new DomainException("Line " + lineNum + ": item not found."));
                ItemStatus st = itemStatuses.findByCode(item.getStatusCode()).orElseThrow();
                if (!ItemService.effective(item, st).purchasable()) {
                    throw new DomainException("Line " + lineNum + ": item " + item.getCode() + " is not purchasable.");
                }
                if (desc == null || desc.isEmpty()) desc = item.getDescription();
                if (uomId == null) uomId = item.getPurchasingUomId() != null ? item.getPurchasingUomId() : item.getPrimaryUomId();
            } else if (desc == null || desc.isEmpty() || uomId == null) {
                throw new DomainException("Line " + lineNum + ": provide an item or a description and UOM.");
            }
            if (!uoms.existsById(uomId)) throw new DomainException("Line " + lineNum + ": UOM not found.");

            // Check ASL debarment
            if (item != null) {
                for (ApprovedSupplierItem a : asls.findBySupplierIdOrderByIdAsc(po.getSupplierId())) {
                    if (Objects.equals(a.getItemId(), item.getId()) && a.getStatus() == AslStatus.Debarred) {
                        throw new DomainException("Line " + lineNum + ": supplier is debarred for item " + item.getCode() + ".");
                    }
                }
            }

            BigDecimal amount = PoRules.round2(i.quantity().multiply(i.unitPrice()));
            String taxCode = i.taxCode() == null || i.taxCode().isBlank() ? PoRules.STANDARD_VAT : i.taxCode().trim().toUpperCase(Locale.ROOT);
            BigDecimal taxAmt = amount.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                    : tax.calculate(taxCode, today, amount, false).tax();

            PoRules.RoutingDefault def = PoRules.defaults(item == null ? null : item.getItemType());
            ReceiptRouting routing = i.routing() != null ? i.routing() : def.routing();
            BigDecimal tol = i.receiptTolerancePercent() != null ? i.receiptTolerancePercent() : def.tolerance();
            ToleranceAction tolAct = i.toleranceAction() != null ? i.toleranceAction() : def.action();

            PoLine line = new PoLine();
            if (i.id() != null) line.setId(i.id());
            line.setLineNumber(lineNum);
            line.setItemId(i.itemId());
            line.setCategoryId(i.categoryId());
            line.setDescription(desc);
            line.setUomId(uomId);
            line.setQuantity(i.quantity());
            line.setUnitPrice(i.unitPrice());
            line.setAmount(amount);
            line.setTaxCode(taxCode);
            line.setTaxAmount(taxAmt);
            line.setNeedByDate(i.needByDate());
            line.setRouting(routing);
            line.setReceiptTolerancePercent(tol);
            line.setToleranceAction(tolAct);
            line.setBlanketLineId(i.blanketLineId());
            line.setStatus(PoLineStatus.Open);

            List<PoDistribution> lineDists = new ArrayList<>();
            if (po.getType() == PoType.Standard) {
                List<PoDistInput> dInputs = i.distributions();
                if (dInputs == null || dInputs.isEmpty()) {
                    DestinationType dt = i.destinationOrgId() != null && item != null ? DestinationType.Inventory : DestinationType.Expense;
                    if (i.requisitionLineId() != null) {
                        RequisitionLine rl = reqLines.findById(i.requisitionLineId())
                                .orElseThrow(() -> new DomainException("Line " + lineNum + ": requisition line not found."));
                        dInputs = List.of(new PoDistInput(null, i.quantity(), rl.getDestinationType(),
                                rl.getDestinationOrgId(), rl.getSubInventoryId(), rl.getChargeAccountId(), rl.getId()));
                    } else {
                        dInputs = List.of(new PoDistInput(null, i.quantity(), dt, i.destinationOrgId(), i.subInventoryId(), i.chargeAccountId(), null));
                    }
                }
                BigDecimal dSum = BigDecimal.ZERO;
                for (PoDistInput di : dInputs) {
                    if (di.quantity() == null || di.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                        throw new DomainException("Line " + lineNum + ": distribution quantity must be positive.");
                    }
                    dSum = dSum.add(di.quantity());
                    DestinationType dt = di.destinationType() != null ? di.destinationType()
                            : (di.destinationOrgId() != null && item != null ? DestinationType.Inventory : DestinationType.Expense);
                    Long ccId = di.chargeAccountId();
                    Long orgId = di.destinationOrgId();
                    if (dt == DestinationType.Inventory) {
                        if (orgId == null) throw new DomainException("Line " + lineNum + ": destination organization is required.");
                        InventoryOrg org = orgs.findById(orgId).orElseThrow(() -> new DomainException("Line " + lineNum + ": org not found."));
                        if (org.getOperatingUnitId() != po.getOperatingUnitId()) {
                            throw new DomainException("Line " + lineNum + ": destination org belongs to another operating unit.");
                        }
                        if (di.subInventoryId() != null && !subs.existsByIdAndOrgId(di.subInventoryId(), orgId)) {
                            throw new DomainException("Line " + lineNum + ": sub-inventory does not belong to destination organization.");
                        }
                        if (ccId == null) ccId = org.getInventoryAccountId();
                        if (ccId == null) throw new DomainException("Line " + lineNum + ": set an inventory account on " + org.getCode() + ".");
                    } else {
                        if (ccId == null) throw new DomainException("Line " + lineNum + ": expense distribution requires a charge account.");
                    }
                    CodeCombination cc = combos.findById(ccId)
                            .orElseThrow(() -> new DomainException("Line " + lineNum + ": charge account not found."));
                    if (coaId != null && !Objects.equals(cc.getCoaId(), coaId)) {
                        throw new DomainException("Line " + lineNum + ": charge account belongs to another chart of accounts.");
                    }
                    PoDistribution dist = new PoDistribution();
                    dist.setQuantity(di.quantity());
                    dist.setDestinationType(dt);
                    dist.setDestinationOrgId(dt == DestinationType.Inventory ? orgId : null);
                    dist.setSubInventoryId(dt == DestinationType.Inventory ? di.subInventoryId() : null);
                    dist.setChargeAccountId(ccId);
                    dist.setLedgerId(ledgerId);
                    dist.setRequisitionLineId(di.requisitionLineId() != null ? di.requisitionLineId() : i.requisitionLineId());
                    lineDists.add(dist);
                }
                if (dSum.compareTo(i.quantity()) != 0) {
                    throw new DomainException("Line " + n + ": distribution quantities (" + dSum + ") must equal line quantity (" + i.quantity() + ").");
                }
            }
            out.add(new BuiltLine(line, lineDists, null));
        }
        return out;
    }

    @Transactional
    public Map<String, Object> create(PurchaseOrderInput i) {
        return create(i, null);
    }

    @Transactional
    public Map<String, Object> create(PurchaseOrderInput i, LocalDate docDate) {
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, i.operatingUnitId());
        Supplier sup = suppliers.findById(i.supplierId()).orElseThrow(() -> new DomainException("Supplier not found."));
        if (sup.getStatus() != SupplierStatus.Active || !sup.isActive()) throw new DomainException("Supplier is not active.");
        if (sup.isOnHold()) throw new DomainException("Supplier is on hold: " + sup.getHoldReason());
        SupplierSite site = sites.findById(i.supplierSiteId()).orElseThrow(() -> new DomainException("Supplier site not found."));
        if (site.getSupplierId() != sup.getId() || site.getOperatingUnitId() != i.operatingUnitId() || !site.isPurchasing() || !site.isActive()) {
            throw new DomainException("Supplier site is invalid for purchasing in this operating unit.");
        }
        OperatingUnit ou = ous.findById(i.operatingUnitId()).orElseThrow(() -> new DomainException("Operating unit not found."));
        Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
        String cur = i.currency() == null || i.currency().isBlank() ? sup.getCurrency() : i.currency().trim().toUpperCase(Locale.ROOT);
        LocalDate today = docDate != null ? docDate : LocalDate.now(ZoneOffset.UTC);
        BigDecimal rate = resolveRate(cur, ledger.getCurrency(), i.rateType(), today, i.rate());

        PoType poType = i.type() == null ? PoType.Standard : i.type();
        List<PoLineInput> lineInputs = i.lines() == null ? List.of() : i.lines();
        if (poType == PoType.Standard && lineInputs.isEmpty()) throw new DomainException("Standard PO needs at least one line.");

        PurchaseOrder po = new PurchaseOrder();
        po.setNumber(nextNumber(i.operatingUnitId(), today));
        po.setOperatingUnitId(i.operatingUnitId());
        po.setType(poType);
        po.setSupplierId(sup.getId());
        po.setSupplierSiteId(site.getId());
        po.setBuyerUserId(currentUser.getId() == null ? 0L : currentUser.getId());
        po.setCurrency(cur);
        po.setRateType(i.rateType());
        po.setRate(rate);
        po.setPaymentTermId(i.paymentTermId() != null ? i.paymentTermId() : sup.getPaymentTermId());
        po.setDescription(i.description());
        po.setTerms(i.terms());
        po.setAmountLimit(i.amountLimit());
        po.setAgreementEndDate(i.agreementEndDate());
        po.setBlanketId(i.blanketId());
        po.setStatus(PoStatus.Draft);

        List<String> warnings = new ArrayList<>();
        List<BuiltLine> built = buildLines(po, ledger.getId(), ledger.getCoaId(), lineInputs, warnings);
        BigDecimal sub = built.stream().map(b -> b.line().getAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal taxSum = built.stream().map(b -> b.line().getTaxAmount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        po.setSubtotal(sub);
        po.setTaxTotal(taxSum);
        po.setTotal(sub.add(taxSum));
        pos.saveAndFlush(po);

        for (BuiltLine b : built) {
            b.line().setPoId(po.getId());
            lines.saveAndFlush(b.line());
            for (PoDistribution d : b.dists()) d.setPoLineId(b.line().getId());
            if (!b.dists().isEmpty()) dists.saveAll(b.dists());
        }
        Map<String, Object> dto = detail(po.getId());
        dto.put("warnings", warnings);
        return dto;
    }

    @Transactional
    public Map<String, Object> update(long id, PurchaseOrderInput i) {
        return update(id, i, null);
    }

    @Transactional
    public Map<String, Object> update(long id, PurchaseOrderInput i, LocalDate docDate) {
        PurchaseOrder po = get(id);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, po.getOperatingUnitId());
        boolean amending = po.getStatus() == PoStatus.Approved;
        if (po.getStatus() != PoStatus.Draft && po.getStatus() != PoStatus.Rejected && !amending) {
            throw new DomainException("Purchase orders in status " + po.getStatus() + " cannot be edited.");
        }
        if (amending) {
            if (i.changeReason() == null || i.changeReason().isBlank()) {
                throw new DomainException("A change reason is required when amending an approved PO.");
            }
            revHelper.recordRevision(po.getId(), po.getRevision(), "Before amendment: " + i.changeReason().trim());
            po.setRevision(po.getRevision() + 1);
            po.setStatus(PoStatus.Draft);
            releasePoEncumbrance(po.getId());
        }

        OperatingUnit ou = ous.findById(po.getOperatingUnitId()).orElseThrow();
        Ledger ledger = ledgers.findById(ou.getLedgerId()).orElseThrow();
        String cur = i.currency() == null || i.currency().isBlank() ? po.getCurrency() : i.currency().trim().toUpperCase(Locale.ROOT);
        LocalDate today = docDate != null ? docDate : LocalDate.now(ZoneOffset.UTC);
        BigDecimal rate = resolveRate(cur, ledger.getCurrency(), i.rateType(), today, i.rate() != null ? i.rate() : po.getRate());
        po.setCurrency(cur);
        po.setRateType(i.rateType());
        po.setRate(rate);
        po.setPaymentTermId(i.paymentTermId());
        po.setDescription(i.description());
        po.setTerms(i.terms());
        po.setAmountLimit(i.amountLimit());
        po.setAgreementEndDate(i.agreementEndDate());

        List<PoLine> existingLines = lines.findByPoIdOrderByLineNumberAsc(id);
        Map<Long, PoLine> existingById = new HashMap<>();
        for (PoLine l : existingLines) existingById.put(l.getId(), l);

        List<String> warnings = new ArrayList<>();
        List<BuiltLine> built = buildLines(po, ledger.getId(), ledger.getCoaId(), i.lines() == null ? List.of() : i.lines(), warnings);

        for (PoLine old : existingLines) {
            if (built.stream().noneMatch(b -> Objects.equals(b.line().getId(), old.getId()))) {
                if (old.getQuantityReceived().compareTo(BigDecimal.ZERO) > 0) {
                    throw new DomainException("Cannot delete line " + old.getLineNumber() + ": receipts already exist.");
                }
                dists.deleteAll(dists.findByPoLineIdOrderByIdAsc(old.getId()));
                lines.delete(old);
            }
        }
        lines.flush();

        BigDecimal sub = BigDecimal.ZERO;
        BigDecimal taxSum = BigDecimal.ZERO;
        for (BuiltLine b : built) {
            PoLine target = b.line().getId() != null && existingById.containsKey(b.line().getId())
                    ? existingById.get(b.line().getId()) : new PoLine();
            PoLine src = b.line();
            if (target.getId() != null && src.getQuantity().compareTo(target.getQuantityReceived()) < 0) {
                throw new DomainException("Line " + src.getLineNumber() + ": quantity cannot be less than already received (" + target.getQuantityReceived() + ").");
            }
            target.setPoId(id);
            target.setLineNumber(src.getLineNumber());
            target.setItemId(src.getItemId());
            target.setCategoryId(src.getCategoryId());
            target.setDescription(src.getDescription());
            target.setUomId(src.getUomId());
            target.setQuantity(src.getQuantity());
            target.setUnitPrice(src.getUnitPrice());
            target.setAmount(src.getAmount());
            target.setTaxCode(src.getTaxCode());
            target.setTaxAmount(src.getTaxAmount());
            target.setNeedByDate(src.getNeedByDate());
            target.setRouting(src.getRouting());
            target.setReceiptTolerancePercent(src.getReceiptTolerancePercent());
            target.setToleranceAction(src.getToleranceAction());
            target.setBlanketLineId(src.getBlanketLineId());
            lines.saveAndFlush(target);

            if (target.getQuantityDelivered().compareTo(BigDecimal.ZERO) == 0 && target.getQuantityBilled().compareTo(BigDecimal.ZERO) == 0) {
                dists.deleteAll(dists.findByPoLineIdOrderByIdAsc(target.getId()));
                dists.flush();
                for (PoDistribution d : b.dists()) d.setPoLineId(target.getId());
                if (!b.dists().isEmpty()) dists.saveAll(b.dists());
            }
            sub = sub.add(target.getAmount());
            taxSum = taxSum.add(target.getTaxAmount());
        }
        po.setSubtotal(sub);
        po.setTaxTotal(taxSum);
        po.setTotal(sub.add(taxSum));
        pos.save(po);

        Map<String, Object> dto = detail(id);
        dto.put("warnings", warnings);
        return dto;
    }

    @Transactional
    public Map<String, Object> submit(long id, boolean emergency, String reason) {
        return submit(id, emergency, reason, null);
    }

    @Transactional
    public Map<String, Object> submit(long id, boolean emergency, String reason, LocalDate encDate) {
        PurchaseOrder po = pos.lockById(id).orElseThrow(() -> new DomainException("Purchase order not found."));
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, po.getOperatingUnitId());
        if (emergency) access.ensure(PoPerm.EMERGENCY, ScopeType.OperatingUnit, po.getOperatingUnitId());
        if (po.getStatus() != PoStatus.Draft && po.getStatus() != PoStatus.Rejected) {
            throw new DomainException("Only draft or rejected purchase orders can be submitted.");
        }
        if (emergency && (reason == null || reason.isBlank())) {
            throw new DomainException("Emergency approval requires a reason.");
        }
        List<PoLine> poLines = lines.findByPoIdOrderByLineNumberAsc(id);
        if (poLines.isEmpty() && po.getType() == PoType.Standard) {
            throw new DomainException("Purchase order has no lines.");
        }

        if (po.getBlanketId() != null) {
            PurchaseOrder blanket = get(po.getBlanketId());
            if (blanket.getStatus() != PoStatus.Approved) throw new DomainException("Blanket agreement is not approved.");
            LocalDate today = encDate != null ? encDate : LocalDate.now(ZoneOffset.UTC);
            if (blanket.getAgreementEndDate() != null && today.isAfter(blanket.getAgreementEndDate())) {
                throw new DomainException("Blanket agreement expired on " + blanket.getAgreementEndDate() + ".");
            }
            if (blanket.getAmountLimit() != null) {
                BigDecimal used = pos.findByBlanketIdOrderByIdAsc(blanket.getId()).stream()
                        .filter(r -> r.getId() != po.getId() && r.getStatus() != PoStatus.Cancelled && r.getStatus() != PoStatus.Rejected)
                        .map(PurchaseOrder::getSubtotal)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                if (used.add(po.getSubtotal()).compareTo(blanket.getAmountLimit()) > 0) {
                    throw new DomainException("Release exceeds blanket amount limit of " + blanket.getAmountLimit() + ".");
                }
            }
        }

        reservePoEncumbrance(po, poLines, encDate);

        po.setStatus(PoStatus.PendingApproval);
        po.setEmergency(emergency);
        po.setEmergencyReason(emergency ? reason.trim() : null);
        pos.saveAndFlush(po);

        wf.submit(PoRules.DOC_TYPE, id, PoRules.round2(po.getSubtotal().multiply(po.getRate())),
                po.getOperatingUnitId(), emergency, po.getEmergencyReason());
        em.refresh(po);
        return detail(id);
    }

    @Transactional
    public void approveDemo(long id, LocalDate date) {
        PurchaseOrder po = pos.lockById(id).orElseThrow(() -> new DomainException("Purchase order not found."));
        List<PoLine> poLines = lines.findByPoIdOrderByLineNumberAsc(id);
        reservePoEncumbrance(po, poLines, date);
        po.setStatus(PoStatus.Approved);
        po.setApprovedAt((date != null ? date : LocalDate.now(ZoneOffset.UTC)).atTime(9, 0).toInstant(ZoneOffset.UTC));
        pos.saveAndFlush(po);
        revHelper.recordRevision(po.getId(), po.getRevision(), po.getRevision() == 0 ? "Initial approval" : "Amendment");
    }

    private void reservePoEncumbrance(PurchaseOrder po, List<PoLine> poLines, LocalDate encDate) {
        if (po.getType() != PoType.Standard) return;
        long id = po.getId();
        releasePoEncumbrance(id);
        LocalDate today = encDate != null ? encDate : LocalDate.now(ZoneOffset.UTC);
        OperatingUnit ou = ous.findById(po.getOperatingUnitId()).orElseThrow();
        Map<Long, PoLine> lineMap = new HashMap<>();
        for (PoLine l : poLines) lineMap.put(l.getId(), l);
        List<PoDistribution> allDists = dists.findByPoLineIdInOrderByIdAsc(lineMap.keySet());
        List<EncumbranceService.EncLine> toReserve = new ArrayList<>();
        for (PoDistribution d : allDists) {
            PoLine l = lineMap.get(d.getPoLineId());
            BigDecimal func = PoRules.functional(d.getQuantity(), l.getUnitPrice(), po.getRate());
            if (func.compareTo(BigDecimal.ZERO) <= 0) continue;
            if (d.getRequisitionLineId() != null) {
                RequisitionLine rl = reqLines.findById(d.getRequisitionLineId()).orElse(null);
                if (rl != null) {
                    BigDecimal prRem = encRepo.findByDocumentTypeAndDocumentIdOrderByIdAsc("PR", rl.getRequisitionId()).stream()
                            .filter(e -> String.valueOf(rl.getId()).equals(e.getLineRef()))
                            .map(EncumbranceEntry::getAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal relAmt = prRem.min(func);
                    if (relAmt.compareTo(BigDecimal.ZERO) > 0) {
                        enc.relieve("PR", rl.getRequisitionId(), String.valueOf(rl.getId()), rl.getChargeAccountId(), relAmt, today);
                    }
                }
            }
            d.setEncumberedAmount(func);
            toReserve.add(new EncumbranceService.EncLine(String.valueOf(d.getId()), d.getChargeAccountId(), func));
        }
        if (!toReserve.isEmpty()) {
            enc.reserve(ou.getLedgerId(), PoRules.ENC_DOC_TYPE, id, today, toReserve);
            dists.saveAll(allDists);
        }
    }

    private void releasePoEncumbrance(long poId) {
        List<EncumbranceEntry> entries = encRepo.findByDocumentTypeAndDocumentIdOrderByIdAsc(PoRules.ENC_DOC_TYPE, poId);
        if (!entries.isEmpty()) {
            LocalDate start = entries.stream()
                    .map(EncumbranceEntry::getPeriodId)
                    .distinct()
                    .map(pid -> periods.findById(pid).map(AccountingPeriod::getStartDate).orElse(null))
                    .filter(Objects::nonNull)
                    .min(LocalDate::compareTo)
                    .orElse(LocalDate.now(ZoneOffset.UTC));
            enc.release(PoRules.ENC_DOC_TYPE, poId, start);
        }
        List<PoLine> poLines = lines.findByPoIdOrderByLineNumberAsc(poId);
        List<Long> lIds = poLines.stream().map(PoLine::getId).toList();
        if (!lIds.isEmpty()) {
            List<PoDistribution> allDists = dists.findByPoLineIdInOrderByIdAsc(lIds);
            for (PoDistribution d : allDists) d.setEncumberedAmount(BigDecimal.ZERO);
            dists.saveAll(allDists);
        }
    }

    @Transactional
    public Map<String, Object> cancel(long id, String reason) {
        PurchaseOrder po = get(id);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, po.getOperatingUnitId());
        if (po.getStatus() == PoStatus.Cancelled || po.getStatus() == PoStatus.Closed || po.getStatus() == PoStatus.FinallyClosed) {
            throw new DomainException("Purchase order cannot be cancelled.");
        }
        List<PoLine> poLines = lines.findByPoIdOrderByLineNumberAsc(id);
        if (poLines.stream().anyMatch(l -> l.getQuantityReceived().compareTo(BigDecimal.ZERO) > 0)) {
            throw new DomainException("Cannot cancel a purchase order that already has receipts.");
        }
        releasePoEncumbrance(id);
        po.setStatus(PoStatus.Cancelled);
        for (PoLine l : poLines) l.setStatus(PoLineStatus.Cancelled);
        lines.saveAll(poLines);
        pos.save(po);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> close(long id, boolean finalClose, String reason) {
        PurchaseOrder po = get(id);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, po.getOperatingUnitId());
        if (finalClose) {
            if (po.getStatus() != PoStatus.Approved && po.getStatus() != PoStatus.Closed) {
                throw new DomainException("Only approved or closed POs can be finally closed.");
            }
            releasePoEncumbrance(id);
            po.setStatus(PoStatus.FinallyClosed);
        } else {
            if (po.getStatus() != PoStatus.Approved) throw new DomainException("Only approved POs can be closed.");
            po.setStatus(PoStatus.Closed);
        }
        pos.save(po);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> shortCloseLine(long poId, long lineId, String reason) {
        PurchaseOrder po = get(poId);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, po.getOperatingUnitId());
        if (po.getStatus() != PoStatus.Approved) throw new DomainException("Only approved purchase orders can short-close lines.");
        PoLine l = lines.findById(lineId).orElseThrow(() -> new DomainException("Line not found."));
        if (l.getPoId() != poId) throw new DomainException("Line does not belong to purchase order.");
        l.setStatus(PoLineStatus.Closed);
        lines.save(l);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (PoDistribution d : dists.findByPoLineIdOrderByIdAsc(lineId)) {
            if (d.getEncumberedAmount().compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal rem = d.getEncumberedAmount();
                enc.relieve(PoRules.ENC_DOC_TYPE, poId, String.valueOf(d.getId()), d.getChargeAccountId(), rem, today);
                d.setEncumberedAmount(BigDecimal.ZERO);
                dists.save(d);
            }
        }
        List<PoLine> all = lines.findByPoIdOrderByLineNumberAsc(poId);
        if (all.stream().allMatch(x -> x.getStatus() != PoLineStatus.Open)) {
            po.setStatus(PoStatus.Closed);
            pos.save(po);
        }
        return detail(poId);
    }

    @Transactional
    public Map<String, Object> autocreate(AutocreateInput i) {
        List<AutocreateLine> chosen = new ArrayList<>();
        if (i.lines() != null && !i.lines().isEmpty()) {
            chosen.addAll(i.lines());
        } else if (i.requisitionLineIds() != null) {
            for (Long id : i.requisitionLineIds()) chosen.add(new AutocreateLine(id, null));
        }
        if (chosen.isEmpty()) throw new DomainException("Select at least one requisition line.");

        List<Long> rlIds = chosen.stream().map(AutocreateLine::requisitionLineId).toList();
        Map<Long, RequisitionLine> rlMap = new HashMap<>();
        reqLines.findAllById(rlIds).forEach(r -> rlMap.put(r.getId(), r));
        if (rlMap.size() != rlIds.size()) throw new DomainException("Some requisition lines were not found.");

        Set<Long> reqIds = new HashSet<>();
        for (RequisitionLine rl : rlMap.values()) reqIds.add(rl.getRequisitionId());
        Map<Long, Requisition> reqMap = new HashMap<>();
        reqs.findAllById(reqIds).forEach(r -> reqMap.put(r.getId(), r));

        long ouId = -1;
        List<PoLineInput> lineInputs = new ArrayList<>();
        for (AutocreateLine cl : chosen) {
            RequisitionLine rl = rlMap.get(cl.requisitionLineId());
            Requisition req = reqMap.get(rl.getRequisitionId());
            if (req.getStatus() != RequisitionStatus.Approved || rl.getStatus() != RequisitionLineStatus.Open) {
                throw new DomainException("Requisition line " + rl.getLineNumber() + " is not approved and open.");
            }
            if (ouId == -1) ouId = req.getOperatingUnitId();
            else if (ouId != req.getOperatingUnitId()) {
                throw new DomainException("All selected requisition lines must belong to the same operating unit.");
            }
            BigDecimal avail = rl.getQuantity().subtract(rl.getQuantityOrdered());
            BigDecimal q = cl.quantity() != null ? cl.quantity() : avail;
            if (q.compareTo(BigDecimal.ZERO) <= 0 || q.compareTo(avail) > 0) {
                throw new DomainException("Requisition line " + rl.getLineNumber() + ": invalid quantity.");
            }
            lineInputs.add(new PoLineInput(null, rl.getItemId(), rl.getCategoryId(), rl.getDescription(), rl.getUomId(),
                    q, rl.getUnitPrice(), PoRules.STANDARD_VAT, rl.getNeedByDate(), null, null, null,
                    rl.getId(), rl.getDestinationOrgId(), rl.getSubInventoryId(), rl.getChargeAccountId(), null, null));
        }

        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, ouId);
        return create(new PurchaseOrderInput(ouId, PoType.Standard, i.supplierId(), i.siteId(),
                i.currency(), null, null, null, "Autocreated PO", null, null, null, i.blanketId(), null, lineInputs));
    }

    @Transactional
    public Map<String, Object> createRelease(long blanketId, ReleaseInput i) {
        PurchaseOrder blanket = get(blanketId);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, blanket.getOperatingUnitId());
        if (blanket.getType() != PoType.Blanket || blanket.getStatus() != PoStatus.Approved) {
            throw new DomainException("Releases can only be created from an approved blanket agreement.");
        }
        if (i.lines() == null || i.lines().isEmpty()) throw new DomainException("Release must have at least one line.");
        Map<Long, PoLine> blMap = new HashMap<>();
        lines.findByPoIdOrderByLineNumberAsc(blanketId).forEach(l -> blMap.put(l.getId(), l));

        List<PoLineInput> lineInputs = new ArrayList<>();
        for (ReleaseLineInput rl : i.lines()) {
            PoLine bl = blMap.get(rl.blanketLineId());
            if (bl == null) throw new DomainException("Blanket line not found.");
            lineInputs.add(new PoLineInput(null, bl.getItemId(), bl.getCategoryId(), bl.getDescription(), bl.getUomId(),
                    rl.quantity(), bl.getUnitPrice(), bl.getTaxCode(), rl.needByDate(), bl.getRouting(),
                    bl.getReceiptTolerancePercent(), bl.getToleranceAction(), null,
                    rl.destinationOrgId(), rl.subInventoryId(), rl.chargeAccountId(), rl.distributions(), bl.getId()));
        }
        int nextSeq = pos.findByBlanketIdOrderByIdAsc(blanketId).size() + 1;
        Map<String, Object> created = create(new PurchaseOrderInput(
                blanket.getOperatingUnitId(), PoType.Standard, blanket.getSupplierId(), blanket.getSupplierSiteId(),
                blanket.getCurrency(), blanket.getRateType(), blanket.getRate(), blanket.getPaymentTermId(),
                i.description() != null ? i.description() : "Release of " + blanket.getNumber(), blanket.getTerms(),
                null, null, blanketId, null, lineInputs));
        PurchaseOrder po = get(((Number) created.get("id")).longValue());
        po.setNumber(PoRules.releaseNumber(blanket.getNumber(), nextSeq));
        pos.save(po);
        return detail(po.getId());
    }

    public Map<String, Object> agreement(long blanketId) {
        PurchaseOrder b = get(blanketId);
        access.ensure(PoPerm.VIEW, ScopeType.OperatingUnit, b.getOperatingUnitId());
        List<PoLine> blLines = lines.findByPoIdOrderByLineNumberAsc(blanketId);
        List<PurchaseOrder> releases = pos.findByBlanketIdOrderByIdAsc(blanketId);
        BigDecimal releasedAmount = releases.stream()
                .filter(r -> r.getStatus() != PoStatus.Cancelled && r.getStatus() != PoStatus.Rejected)
                .map(PurchaseOrder::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<Long, BigDecimal> lineReleasedQty = new HashMap<>();
        if (!blLines.isEmpty()) {
            for (PoLine bl : blLines) {
                BigDecimal q = lines.findByBlanketLineId(bl.getId()).stream()
                        .filter(rl -> rl.getStatus() != PoLineStatus.Cancelled)
                        .map(PoLine::getQuantity)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                lineReleasedQty.put(bl.getId(), q);
            }
        }
        List<Map<String, Object>> lineDtos = blLines.stream().map(bl -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", bl.getId());
            m.put("lineNumber", bl.getLineNumber());
            m.put("itemId", bl.getItemId());
            m.put("description", bl.getDescription());
            m.put("unitPrice", bl.getUnitPrice());
            m.put("quantity", bl.getQuantity());
            m.put("releasedQuantity", lineReleasedQty.getOrDefault(bl.getId(), BigDecimal.ZERO));
            m.put("status", bl.getStatus());
            return m;
        }).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", b.getId());
        out.put("number", b.getNumber());
        out.put("amountLimit", b.getAmountLimit());
        out.put("releasedAmount", releasedAmount);
        out.put("agreementEndDate", b.getAgreementEndDate());
        out.put("lines", lineDtos);
        out.put("releases", releases.stream().map(r -> Map.of(
                "id", r.getId(), "number", r.getNumber(), "status", r.getStatus().name(), "total", r.getTotal(), "createdAt", r.getCreatedAt()
        )).toList());
        return out;
    }

    public List<PoRevision> listRevisions(long poId) {
        PurchaseOrder po = get(poId);
        access.ensure(PoPerm.VIEW, ScopeType.OperatingUnit, po.getOperatingUnitId());
        return revisions.findByPoIdOrderByRevisionDesc(poId);
    }

    public PoRules.PoDiff revisionDiff(long poId, int from, int to) {
        PurchaseOrder po = get(poId);
        access.ensure(PoPerm.VIEW, ScopeType.OperatingUnit, po.getOperatingUnitId());
        PoRevision rFrom = revisions.findByPoIdAndRevision(poId, from).orElseThrow(() -> new DomainException("Revision " + from + " not found."));
        String toJson = revisions.findByPoIdAndRevision(poId, to).map(PoRevision::getSnapshotJson)
                .orElseGet(() -> to == po.getRevision() ? revHelper.snapshotJson(poId) : null);
        if (toJson == null) throw new DomainException("Revision " + to + " not found.");
        return PoRules.diff(from, rFrom.getSnapshotJson(), to, toJson, om);
    }

    public Map<String, Object> list(String q, PoStatus status, PoType type, Long ouId, Long supplierId, String buyer, int page, int pageSize) {
        List<Long> allowed = access.visibleOus(PoPerm.VIEW);
        String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        Long myId = "me".equalsIgnoreCase(buyer) ? currentUser.getId() : null;
        Map<Long, String> supNames = new HashMap<>();
        suppliers.findAll().forEach(s -> supNames.put(s.getId(), s.getName()));

        List<PurchaseOrder> filtered = pos.findAll().stream()
                .filter(p -> allowed == null || allowed.contains(p.getOperatingUnitId()))
                .filter(p -> ouId == null || p.getOperatingUnitId() == ouId)
                .filter(p -> status == null || p.getStatus() == status)
                .filter(p -> type == null || p.getType() == type)
                .filter(p -> supplierId == null || p.getSupplierId() == supplierId)
                .filter(p -> myId == null || p.getBuyerUserId() == myId)
                .filter(p -> search.isEmpty()
                        || p.getNumber().toLowerCase(Locale.ROOT).contains(search)
                        || supNames.getOrDefault(p.getSupplierId(), "").toLowerCase(Locale.ROOT).contains(search)
                        || (p.getDescription() != null && p.getDescription().toLowerCase(Locale.ROOT).contains(search)))
                .sorted(Comparator.comparingLong(PurchaseOrder::getId).reversed())
                .toList();
        int sz = Math.max(1, Math.min(200, pageSize));
        int p = Math.max(1, page);
        int from = Math.min((p - 1) * sz, filtered.size());
        int to = Math.min(from + sz, filtered.size());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (PurchaseOrder po : filtered.subList(from, to)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", po.getId());
            m.put("number", po.getNumber());
            m.put("revision", po.getRevision());
            m.put("type", po.getType());
            m.put("operatingUnitId", po.getOperatingUnitId());
            m.put("supplierId", po.getSupplierId());
            m.put("supplierName", supNames.getOrDefault(po.getSupplierId(), ""));
            m.put("currency", po.getCurrency());
            m.put("subtotal", po.getSubtotal());
            m.put("taxTotal", po.getTaxTotal());
            m.put("total", po.getTotal());
            m.put("status", po.getStatus());
            m.put("isEmergency", po.isEmergency());
            m.put("createdAt", po.getCreatedAt());
            rows.add(m);
        }
        return Map.of("total", filtered.size(), "rows", rows);
    }

    public Map<String, Object> detail(long id) {
        PurchaseOrder po = get(id);
        access.ensure(PoPerm.VIEW, ScopeType.OperatingUnit, po.getOperatingUnitId());
        Supplier sup = suppliers.findById(po.getSupplierId()).orElseThrow();
        SupplierSite site = sites.findById(po.getSupplierSiteId()).orElseThrow();
        OperatingUnit ou = ous.findById(po.getOperatingUnitId()).orElseThrow();
        String funcCur = ledgers.findById(ou.getLedgerId()).map(Ledger::getCurrency).orElse("SAR");
        String blanketNum = po.getBlanketId() == null ? null : pos.findById(po.getBlanketId()).map(PurchaseOrder::getNumber).orElse(null);

        List<PoLine> poLines = lines.findByPoIdOrderByLineNumberAsc(id);
        List<Long> lIds = poLines.stream().map(PoLine::getId).toList();
        Set<Long> itemIds = new HashSet<>();
        Set<Long> uomIds = new HashSet<>();
        for (PoLine l : poLines) {
            if (l.getItemId() != null) itemIds.add(l.getItemId());
            uomIds.add(l.getUomId());
        }
        Map<Long, String> itemCodes = new HashMap<>();
        if (!itemIds.isEmpty()) items.findAllById(itemIds).forEach(x -> itemCodes.put(x.getId(), x.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        if (!uomIds.isEmpty()) uoms.findAllById(uomIds).forEach(x -> uomCodes.put(x.getId(), x.getCode()));

        Map<Long, List<PoDistribution>> byLine = new HashMap<>();
        if (!lIds.isEmpty()) {
            for (PoDistribution d : dists.findByPoLineIdInOrderByIdAsc(lIds)) {
                byLine.computeIfAbsent(d.getPoLineId(), k -> new ArrayList<>()).add(d);
            }
        }

        List<Map<String, Object>> lineDtos = new ArrayList<>();
        for (PoLine l : poLines) {
            Map<String, Object> lm = new LinkedHashMap<>();
            lm.put("id", l.getId());
            lm.put("lineNumber", l.getLineNumber());
            lm.put("itemId", l.getItemId());
            lm.put("itemCode", l.getItemId() == null ? null : itemCodes.get(l.getItemId()));
            lm.put("categoryId", l.getCategoryId());
            lm.put("description", l.getDescription());
            lm.put("uomId", l.getUomId());
            lm.put("uom", uomCodes.get(l.getUomId()));
            lm.put("quantity", l.getQuantity());
            lm.put("unitPrice", l.getUnitPrice());
            lm.put("amount", l.getAmount());
            lm.put("taxCode", l.getTaxCode());
            lm.put("taxAmount", l.getTaxAmount());
            lm.put("needByDate", l.getNeedByDate());
            lm.put("routing", l.getRouting());
            lm.put("receiptTolerancePercent", l.getReceiptTolerancePercent());
            lm.put("toleranceAction", l.getToleranceAction());
            lm.put("quantityReceived", l.getQuantityReceived());
            lm.put("quantityAccepted", l.getQuantityAccepted());
            lm.put("quantityRejected", l.getQuantityRejected());
            lm.put("quantityDelivered", l.getQuantityDelivered());
            lm.put("quantityBilled", l.getQuantityBilled());
            lm.put("blanketLineId", l.getBlanketLineId());
            lm.put("status", l.getStatus());
            lm.put("distributions", byLine.getOrDefault(l.getId(), List.of()));
            lineDtos.add(lm);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", po.getId());
        out.put("number", po.getNumber());
        out.put("revision", po.getRevision());
        out.put("operatingUnitId", po.getOperatingUnitId());
        out.put("type", po.getType());
        out.put("supplierId", po.getSupplierId());
        out.put("supplierName", sup.getName());
        out.put("supplierSiteId", po.getSupplierSiteId());
        out.put("siteCode", site.getCode());
        out.put("currency", po.getCurrency());
        out.put("functionalCurrency", funcCur);
        out.put("rate", po.getRate());
        out.put("paymentTermId", po.getPaymentTermId());
        out.put("description", po.getDescription());
        out.put("terms", po.getTerms());
        out.put("subtotal", po.getSubtotal());
        out.put("taxTotal", po.getTaxTotal());
        out.put("total", po.getTotal());
        out.put("amountLimit", po.getAmountLimit());
        out.put("agreementEndDate", po.getAgreementEndDate());
        out.put("blanketId", po.getBlanketId());
        out.put("blanketNumber", blanketNum);
        out.put("status", po.getStatus());
        out.put("isEmergency", po.isEmergency());
        out.put("emergencyReason", po.getEmergencyReason());
        out.put("approvedAt", po.getApprovedAt());
        out.put("createdAt", po.getCreatedAt());
        out.put("lines", lineDtos);
        out.put("warnings", List.of());
        return out;
    }

    public List<Map<String, Object>> openForReceiving(long orgId, long supplierId) {
        access.ensure(PoPerm.VIEW, ScopeType.InventoryOrg, orgId);
        List<PurchaseOrder> approved = pos.findByStatusAndType(PoStatus.Approved, PoType.Standard).stream()
                .filter(p -> p.getSupplierId() == supplierId)
                .toList();
        if (approved.isEmpty()) return List.of();
        Map<Long, PurchaseOrder> poMap = new HashMap<>();
        for (PurchaseOrder p : approved) poMap.put(p.getId(), p);
        List<PoLine> openLines = lines.findByPoIdInOrderByPoIdAscLineNumberAsc(poMap.keySet()).stream()
                .filter(l -> l.getStatus() == PoLineStatus.Open)
                .toList();
        if (openLines.isEmpty()) return List.of();

        List<Long> lIds = openLines.stream().map(PoLine::getId).toList();
        Map<Long, List<PoDistribution>> byLine = new HashMap<>();
        for (PoDistribution d : dists.findByPoLineIdInOrderByIdAsc(lIds)) {
            if (d.getDestinationType() == DestinationType.Expense || Objects.equals(d.getDestinationOrgId(), orgId)) {
                byLine.computeIfAbsent(d.getPoLineId(), k -> new ArrayList<>()).add(d);
            }
        }
        Set<Long> itemIds = new HashSet<>();
        Set<Long> uomIds = new HashSet<>();
        for (PoLine l : openLines) {
            if (l.getItemId() != null) itemIds.add(l.getItemId());
            uomIds.add(l.getUomId());
        }
        Map<Long, String> itemCodes = new HashMap<>();
        if (!itemIds.isEmpty()) items.findAllById(itemIds).forEach(x -> itemCodes.put(x.getId(), x.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        if (!uomIds.isEmpty()) uoms.findAllById(uomIds).forEach(x -> uomCodes.put(x.getId(), x.getCode()));

        List<Map<String, Object>> out = new ArrayList<>();
        for (PoLine l : openLines) {
            List<PoDistribution> matchingDists = byLine.get(l.getId());
            if (matchingDists == null || matchingDists.isEmpty()) continue;
            BigDecimal rem = l.getQuantity().subtract(l.getQuantityReceived());
            if (rem.compareTo(BigDecimal.ZERO) <= 0) continue;
            PurchaseOrder po = poMap.get(l.getPoId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("poId", po.getId());
            m.put("poNumber", po.getNumber());
            m.put("lineId", l.getId());
            m.put("lineNumber", l.getLineNumber());
            m.put("itemId", l.getItemId());
            m.put("itemCode", l.getItemId() == null ? null : itemCodes.get(l.getItemId()));
            m.put("description", l.getDescription());
            m.put("uomId", l.getUomId());
            m.put("uom", uomCodes.get(l.getUomId()));
            m.put("routing", l.getRouting().name());
            m.put("needByDate", l.getNeedByDate());
            m.put("ordered", l.getQuantity());
            m.put("received", l.getQuantityReceived());
            m.put("remaining", rem);
            m.put("distributions", matchingDists);
            out.add(m);
        }
        return out;
    }
}
