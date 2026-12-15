package com.erp.api.modules.po;

import com.erp.api.modules.common.DocumentSequence;
import com.erp.api.modules.common.DocumentSequenceRepository;
import com.erp.api.modules.common.NumberingService;
import com.erp.api.modules.inv.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class RfqService {
    public static final String DOC_TYPE = "RFQ";

    private final RfqRepository rfqs;
    private final RfqLineRepository lines;
    private final RfqSupplierRepository rfqSuppliers;
    private final QuoteRepository quotes;
    private final QuoteLineRepository quoteLines;
    private final SupplierRepository suppliers;
    private final SupplierSiteRepository sites;
    private final RequisitionRepository reqs;
    private final RequisitionLineRepository reqLines;
    private final ItemRepository items;
    private final UomRepository uoms;
    private final OperatingUnitRepository ous;
    private final LedgerRepository ledgers;
    private final ExchangeRateRepository rates;
    private final PurchaseOrderRepository pos;
    private final NumberingService numbering;
    private final DocumentSequenceRepository seqs;
    private final AccessService access;
    private final PoService poSvc;

    public record RfqLineInput(Long itemId, String description, Long uomId, BigDecimal quantity,
                               LocalDate needByDate, Long destinationOrgId, Long subInventoryId, Long chargeAccountId) {}
    public record RfqInput(long operatingUnitId, String title, LocalDate dueDate, String notes,
                           List<Long> requisitionLineIds, List<RfqLineInput> lines, List<Long> supplierIds) {}
    public record QuoteLineInput(long rfqLineId, BigDecimal unitPrice, int leadTimeDays) {}
    public record QuoteInput(String currency, BigDecimal rate, Long paymentTermId, LocalDate validUntil,
                             String notes, List<QuoteLineInput> lines) {}
    public record AwardLineInput(long rfqLineId, Long supplierId, String reason) {}
    public record AwardInput(Long supplierId, String reason, List<AwardLineInput> lines) {}

    public RfqService(
            RfqRepository rfqs, RfqLineRepository lines, RfqSupplierRepository rfqSuppliers,
            QuoteRepository quotes, QuoteLineRepository quoteLines,
            SupplierRepository suppliers, SupplierSiteRepository sites,
            RequisitionRepository reqs, RequisitionLineRepository reqLines,
            ItemRepository items, UomRepository uoms,
            OperatingUnitRepository ous, LedgerRepository ledgers, ExchangeRateRepository rates,
            PurchaseOrderRepository pos, NumberingService numbering,
            DocumentSequenceRepository seqs, AccessService access, PoService poSvc
    ) {
        this.rfqs = rfqs;
        this.lines = lines;
        this.rfqSuppliers = rfqSuppliers;
        this.quotes = quotes;
        this.quoteLines = quoteLines;
        this.suppliers = suppliers;
        this.sites = sites;
        this.reqs = reqs;
        this.reqLines = reqLines;
        this.items = items;
        this.uoms = uoms;
        this.ous = ous;
        this.ledgers = ledgers;
        this.rates = rates;
        this.pos = pos;
        this.numbering = numbering;
        this.seqs = seqs;
        this.access = access;
        this.poSvc = poSvc;
    }

    public Rfq get(long id) {
        return rfqs.findById(id).orElseThrow(() -> new DomainException("RFQ not found."));
    }

    private String nextNumber(long ouId, LocalDate date) {
        if (seqs.findByDocumentType(DOC_TYPE).isEmpty()) {
            DocumentSequence seq = new DocumentSequence();
            seq.setDocumentType(DOC_TYPE);
            seq.setPrefix("RFQ");
            seq.setPadding(6);
            try { seqs.saveAndFlush(seq); } catch (DataIntegrityViolationException ignored) {}
        }
        return numbering.next(DOC_TYPE, ouId, date);
    }

    private List<RfqLine> buildLines(RfqInput i) {
        List<RfqLine> result = new ArrayList<>();
        int n = 0;
        if (i.requisitionLineIds() != null && !i.requisitionLineIds().isEmpty()) {
            Map<Long, RequisitionLine> rlMap = new HashMap<>();
            reqLines.findAllById(i.requisitionLineIds()).forEach(x -> rlMap.put(x.getId(), x));
            for (Long rlId : i.requisitionLineIds()) {
                RequisitionLine rl = rlMap.get(rlId);
                if (rl == null) throw new DomainException("Requisition line " + rlId + " not found.");
                Requisition r = reqs.findById(rl.getRequisitionId()).orElseThrow();
                if (r.getOperatingUnitId() != i.operatingUnitId() || r.getStatus() != RequisitionStatus.Approved) {
                    throw new DomainException("Requisition line " + rl.getLineNumber() + " is not approved in this operating unit.");
                }
                BigDecimal rem = rl.getQuantity().subtract(rl.getQuantityOrdered());
                if (rem.compareTo(BigDecimal.ZERO) <= 0) throw new DomainException("Requisition line is already fully ordered.");
                RfqLine l = new RfqLine();
                l.setLineNumber(++n);
                l.setItemId(rl.getItemId());
                l.setDescription(rl.getDescription());
                l.setUomId(rl.getUomId());
                l.setQuantity(rem);
                l.setNeedByDate(rl.getNeedByDate());
                l.setRequisitionLineId(rl.getId());
                l.setDestinationOrgId(rl.getDestinationOrgId());
                l.setSubInventoryId(rl.getSubInventoryId());
                l.setChargeAccountId(rl.getChargeAccountId());
                result.add(l);
            }
        }
        if (i.lines() != null) {
            for (RfqLineInput li : i.lines()) {
                if (li.quantity() == null || li.quantity().compareTo(BigDecimal.ZERO) <= 0) {
                    throw new DomainException("Line " + (n + 1) + ": quantity must be positive.");
                }
                Long uomId = li.uomId();
                String desc = li.description() == null ? null : li.description().trim();
                if (li.itemId() != null) {
                    Item it = items.findById(li.itemId()).orElseThrow(() -> new DomainException("Item not found."));
                    if (desc == null || desc.isEmpty()) desc = it.getDescription();
                    if (uomId == null) uomId = it.getPurchasingUomId() != null ? it.getPurchasingUomId() : it.getPrimaryUomId();
                } else if (desc == null || desc.isEmpty() || uomId == null) {
                    throw new DomainException("Provide an item or description and UOM.");
                }
                RfqLine l = new RfqLine();
                l.setLineNumber(++n);
                l.setItemId(li.itemId());
                l.setDescription(desc);
                l.setUomId(uomId);
                l.setQuantity(li.quantity());
                l.setNeedByDate(li.needByDate());
                l.setDestinationOrgId(li.destinationOrgId());
                l.setSubInventoryId(li.subInventoryId());
                l.setChargeAccountId(li.chargeAccountId());
                result.add(l);
            }
        }
        if (result.isEmpty()) throw new DomainException("RFQ needs at least one line.");
        return result;
    }

    private List<RfqSupplier> buildSuppliers(long ouId, List<Long> supIds) {
        if (supIds == null || supIds.isEmpty()) throw new DomainException("Invite at least one supplier.");
        List<RfqSupplier> list = new ArrayList<>();
        for (Long sid : supIds.stream().distinct().toList()) {
            Supplier s = suppliers.findById(sid).orElseThrow(() -> new DomainException("Supplier not found."));
            if (s.getStatus() != SupplierStatus.Active || !s.isActive()) {
                throw new DomainException("Supplier " + s.getName() + " is not active.");
            }
            SupplierSite site = sites.findBySupplierIdOrderByCodeAsc(sid).stream()
                    .filter(x -> x.isActive() && x.isPurchasing() && x.getOperatingUnitId() == ouId)
                    .findFirst()
                    .orElseThrow(() -> new DomainException("Supplier " + s.getName() + " has no active purchasing site in this operating unit."));
            RfqSupplier rs = new RfqSupplier();
            rs.setSupplierId(sid);
            rs.setSiteId(site.getId());
            list.add(rs);
        }
        return list;
    }

    @Transactional
    public Map<String, Object> create(RfqInput i) {
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, i.operatingUnitId());
        if (i.title() == null || i.title().isBlank()) throw new DomainException("RFQ title is required.");
        List<RfqLine> rfqLines = buildLines(i);
        List<RfqSupplier> rfqSups = buildSuppliers(i.operatingUnitId(), i.supplierIds());

        Rfq rfq = new Rfq();
        rfq.setNumber(nextNumber(i.operatingUnitId(), LocalDate.now(ZoneOffset.UTC)));
        rfq.setOperatingUnitId(i.operatingUnitId());
        rfq.setTitle(i.title().trim());
        rfq.setDueDate(i.dueDate() != null ? i.dueDate() : LocalDate.now(ZoneOffset.UTC).plusDays(7));
        rfq.setNotes(i.notes());
        rfq.setStatus(RfqStatus.Draft);
        rfqs.saveAndFlush(rfq);

        for (RfqLine l : rfqLines) l.setRfqId(rfq.getId());
        for (RfqSupplier s : rfqSups) s.setRfqId(rfq.getId());
        lines.saveAll(rfqLines);
        rfqSuppliers.saveAll(rfqSups);
        return detail(rfq.getId());
    }

    @Transactional
    public Map<String, Object> update(long id, RfqInput i) {
        Rfq rfq = get(id);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, rfq.getOperatingUnitId());
        if (rfq.getStatus() != RfqStatus.Draft) throw new DomainException("Only draft RFQs can be updated.");
        List<RfqLine> builtLines = buildLines(i);
        List<RfqSupplier> builtSups = buildSuppliers(rfq.getOperatingUnitId(), i.supplierIds());

        rfq.setTitle(i.title().trim());
        if (i.dueDate() != null) rfq.setDueDate(i.dueDate());
        rfq.setNotes(i.notes());
        rfqs.save(rfq);

        lines.deleteAll(lines.findByRfqIdOrderByLineNumberAsc(id));
        rfqSuppliers.deleteAll(rfqSuppliers.findByRfqIdOrderByIdAsc(id));
        lines.flush();
        rfqSuppliers.flush();

        for (RfqLine l : builtLines) l.setRfqId(id);
        for (RfqSupplier s : builtSups) s.setRfqId(id);
        lines.saveAll(builtLines);
        rfqSuppliers.saveAll(builtSups);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> issue(long id) {
        Rfq rfq = get(id);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, rfq.getOperatingUnitId());
        if (rfq.getStatus() != RfqStatus.Draft) throw new DomainException("Only draft RFQs can be issued.");
        rfq.setStatus(RfqStatus.Issued);
        rfqs.save(rfq);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> cancel(long id) {
        Rfq rfq = get(id);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, rfq.getOperatingUnitId());
        if (rfq.getStatus() == RfqStatus.Closed) throw new DomainException("Closed RFQ cannot be cancelled.");
        rfq.setStatus(RfqStatus.Cancelled);
        rfqs.save(rfq);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> close(long id) {
        Rfq rfq = get(id);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, rfq.getOperatingUnitId());
        if (rfq.getStatus() != RfqStatus.Issued) throw new DomainException("Only issued RFQs can be closed.");
        rfq.setStatus(RfqStatus.Closed);
        rfqs.save(rfq);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> enterQuote(long id, long supplierId, QuoteInput i) {
        Rfq rfq = get(id);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, rfq.getOperatingUnitId());
        if (rfq.getStatus() != RfqStatus.Issued) throw new DomainException("Quotes can only be entered for issued RFQs.");
        boolean invited = rfqSuppliers.findByRfqIdOrderByIdAsc(id).stream().anyMatch(s -> s.getSupplierId() == supplierId);
        if (!invited) throw new DomainException("Supplier was not invited to this RFQ.");

        OperatingUnit ou = ous.findById(rfq.getOperatingUnitId()).orElseThrow();
        String ledgerCur = ledgers.findById(ou.getLedgerId()).map(Ledger::getCurrency).orElse("SAR");
        String cur = i.currency().trim().toUpperCase(Locale.ROOT);
        BigDecimal rate = cur.equals(ledgerCur) ? BigDecimal.ONE : (i.rate() != null ? i.rate()
                : rates.findAll().stream()
                .filter(x -> x.getFromCurrency().equals(cur) && x.getToCurrency().equals(ledgerCur)
                        && "CORPORATE".equals(x.getRateType()) && !x.getRateDate().isAfter(LocalDate.now(ZoneOffset.UTC)))
                .max(Comparator.comparing(ExchangeRate::getRateDate))
                .map(ExchangeRate::getRate)
                .orElseThrow(() -> new DomainException("No exchange rate for " + cur + ".")));

        Quote q = quotes.findByRfqIdAndSupplierId(id, supplierId).orElseGet(Quote::new);
        q.setRfqId(id);
        q.setSupplierId(supplierId);
        q.setCurrency(cur);
        q.setRate(rate);
        q.setPaymentTermId(i.paymentTermId());
        q.setValidUntil(i.validUntil());
        q.setNotes(i.notes());
        quotes.saveAndFlush(q);

        quoteLines.deleteAll(quoteLines.findByQuoteIdOrderByIdAsc(q.getId()));
        quoteLines.flush();
        for (QuoteLineInput li : i.lines()) {
            QuoteLine ql = new QuoteLine();
            ql.setQuoteId(q.getId());
            ql.setRfqLineId(li.rfqLineId());
            ql.setUnitPrice(li.unitPrice());
            ql.setLeadTimeDays(li.leadTimeDays());
            quoteLines.save(ql);
        }
        return detail(id);
    }

    @Transactional
    public Map<String, Object> award(long id, AwardInput i) {
        Rfq rfq = get(id);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, rfq.getOperatingUnitId());
        if (rfq.getStatus() != RfqStatus.Issued) throw new DomainException("RFQ must be Issued before awarding.");

        List<RfqLine> rfqLines = lines.findByRfqIdOrderByLineNumberAsc(id);
        List<Quote> qs = quotes.findByRfqIdOrderByIdAsc(id);
        Map<Long, Quote> quoteById = new HashMap<>();
        for (Quote q : qs) quoteById.put(q.getId(), q);
        List<QuoteLine> allQl = qs.isEmpty() ? List.of() : quoteLines.findByQuoteIdIn(quoteById.keySet());

        Map<Long, Long> lowestByLine = new HashMap<>();
        for (RfqLine rl : rfqLines) {
            QuoteLine best = allQl.stream()
                    .filter(ql -> ql.getRfqLineId() == rl.getId())
                    .min(Comparator.comparing(ql -> ql.getUnitPrice().multiply(quoteById.get(ql.getQuoteId()).getRate())))
                    .orElse(null);
            if (best != null) lowestByLine.put(rl.getId(), quoteById.get(best.getQuoteId()).getSupplierId());
        }

        if (i.supplierId() != null) {
            for (RfqLine rl : rfqLines) {
                Long low = lowestByLine.get(rl.getId());
                if (low != null && !Objects.equals(low, i.supplierId()) && (i.reason() == null || i.reason().isBlank())) {
                    throw new DomainException("Awarding line " + rl.getLineNumber() + " to non-lowest bidder requires an award reason.");
                }
                rl.setAwardedSupplierId(i.supplierId());
                rl.setAwardReason(i.reason());
            }
        } else if (i.lines() != null) {
            Map<Long, RfqLine> rlMap = new HashMap<>();
            rfqLines.forEach(x -> rlMap.put(x.getId(), x));
            for (AwardLineInput al : i.lines()) {
                RfqLine rl = rlMap.get(al.rfqLineId());
                if (rl == null) continue;
                Long low = lowestByLine.get(rl.getId());
                if (al.supplierId() != null && low != null && !Objects.equals(low, al.supplierId())
                        && (al.reason() == null || al.reason().isBlank())) {
                    throw new DomainException("Awarding line " + rl.getLineNumber() + " to non-lowest bidder requires a reason.");
                }
                rl.setAwardedSupplierId(al.supplierId());
                rl.setAwardReason(al.reason());
            }
        }
        lines.saveAll(rfqLines);
        return detail(id);
    }

    @Transactional
    public Map<String, Object> createPos(long id) {
        Rfq rfq = get(id);
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, rfq.getOperatingUnitId());
        List<RfqLine> rfqLines = lines.findByRfqIdOrderByLineNumberAsc(id);
        if (rfqLines.stream().noneMatch(l -> l.getAwardedSupplierId() != null)) {
            throw new DomainException("Award at least one line first.");
        }

        Map<Long, List<RfqLine>> bySup = new LinkedHashMap<>();
        for (RfqLine l : rfqLines) {
            if (l.getAwardedSupplierId() != null && l.getPoId() == null) {
                bySup.computeIfAbsent(l.getAwardedSupplierId(), k -> new ArrayList<>()).add(l);
            }
        }
        Map<Long, RfqSupplier> supSiteMap = new HashMap<>();
        rfqSuppliers.findByRfqIdOrderByIdAsc(id).forEach(s -> supSiteMap.put(s.getSupplierId(), s));

        List<Map<String, Object>> created = new ArrayList<>();
        for (Map.Entry<Long, List<RfqLine>> e : bySup.entrySet()) {
            long supId = e.getKey();
            RfqSupplier rs = supSiteMap.get(supId);
            Quote q = quotes.findByRfqIdAndSupplierId(id, supId)
                    .orElseThrow(() -> new DomainException("Quote not found for awarded supplier."));
            Map<Long, BigDecimal> prices = new HashMap<>();
            quoteLines.findByQuoteIdOrderByIdAsc(q.getId()).forEach(ql -> prices.put(ql.getRfqLineId(), ql.getUnitPrice()));

            List<PoService.PoLineInput> poLines = e.getValue().stream().map(rl -> new PoService.PoLineInput(
                    null, rl.getItemId(), null, rl.getDescription(), rl.getUomId(), rl.getQuantity(),
                    prices.getOrDefault(rl.getId(), BigDecimal.ZERO), null, rl.getNeedByDate(),
                    null, null, null, rl.getRequisitionLineId(), rl.getDestinationOrgId(),
                    rl.getSubInventoryId(), rl.getChargeAccountId(), null, null
            )).toList();

            Map<String, Object> po = poSvc.create(new PoService.PurchaseOrderInput(
                    rfq.getOperatingUnitId(), PoType.Standard, supId, rs.getSiteId(),
                    q.getCurrency(), null, q.getRate(), q.getPaymentTermId(),
                    "From RFQ " + rfq.getNumber(), null, null, null, null, null, poLines));
            long poId = ((Number) po.get("id")).longValue();
            for (RfqLine rl : e.getValue()) rl.setPoId(poId);
            lines.saveAll(e.getValue());
            created.add(po);
        }
        rfq.setStatus(RfqStatus.Closed);
        rfqs.save(rfq);
        return Map.of("rfq", detail(id), "purchaseOrders", created);
    }

    public Map<String, Object> list(String q, RfqStatus status, Long ouId, int page, int pageSize) {
        List<Long> allowed = access.visibleOus(PoPerm.VIEW);
        String search = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<Rfq> filtered = rfqs.findAll().stream()
                .filter(r -> allowed == null || allowed.contains(r.getOperatingUnitId()))
                .filter(r -> ouId == null || r.getOperatingUnitId() == ouId)
                .filter(r -> status == null || r.getStatus() == status)
                .filter(r -> search.isEmpty() || r.getNumber().toLowerCase(Locale.ROOT).contains(search)
                        || r.getTitle().toLowerCase(Locale.ROOT).contains(search))
                .sorted(Comparator.comparingLong(Rfq::getId).reversed())
                .toList();
        int sz = Math.max(1, Math.min(200, pageSize));
        int p = Math.max(1, page);
        int from = Math.min((p - 1) * sz, filtered.size());
        int to = Math.min(from + sz, filtered.size());
        return Map.of("total", filtered.size(), "rows", filtered.subList(from, to));
    }

    public Map<String, Object> detail(long id) {
        Rfq rfq = get(id);
        access.ensure(PoPerm.VIEW, ScopeType.OperatingUnit, rfq.getOperatingUnitId());
        List<RfqLine> rfqLines = lines.findByRfqIdOrderByLineNumberAsc(id);
        List<RfqSupplier> rSups = rfqSuppliers.findByRfqIdOrderByIdAsc(id);
        List<Quote> qs = quotes.findByRfqIdOrderByIdAsc(id);

        Map<Long, Supplier> supMap = new HashMap<>();
        suppliers.findAllById(rSups.stream().map(RfqSupplier::getSupplierId).toList()).forEach(s -> supMap.put(s.getId(), s));
        Map<Long, Quote> quoteBySup = new HashMap<>();
        for (Quote q : qs) quoteBySup.put(q.getSupplierId(), q);
        List<QuoteLine> allQl = qs.isEmpty() ? List.of() : quoteLines.findByQuoteIdIn(qs.stream().map(Quote::getId).toList());
        Map<Long, List<QuoteLine>> qlByQuote = new HashMap<>();
        for (QuoteLine ql : allQl) qlByQuote.computeIfAbsent(ql.getQuoteId(), k -> new ArrayList<>()).add(ql);
        Map<Long, RfqLine> rlMap = new HashMap<>();
        rfqLines.forEach(rl -> rlMap.put(rl.getId(), rl));

        Set<Long> itemIds = new HashSet<>();
        Set<Long> uomIds = new HashSet<>();
        Set<Long> poIds = new HashSet<>();
        for (RfqLine rl : rfqLines) {
            if (rl.getItemId() != null) itemIds.add(rl.getItemId());
            uomIds.add(rl.getUomId());
            if (rl.getPoId() != null) poIds.add(rl.getPoId());
        }
        Map<Long, String> itemCodes = new HashMap<>();
        if (!itemIds.isEmpty()) items.findAllById(itemIds).forEach(x -> itemCodes.put(x.getId(), x.getCode()));
        Map<Long, String> uomCodes = new HashMap<>();
        if (!uomIds.isEmpty()) uoms.findAllById(uomIds).forEach(x -> uomCodes.put(x.getId(), x.getCode()));
        Map<Long, String> poNums = new HashMap<>();
        if (!poIds.isEmpty()) pos.findAllById(poIds).forEach(x -> poNums.put(x.getId(), x.getNumber()));

        List<Map<String, Object>> supDtos = new ArrayList<>();
        for (RfqSupplier rs : rSups) {
            Supplier sup = supMap.get(rs.getSupplierId());
            Quote q = quoteBySup.get(rs.getSupplierId());
            List<QuoteLine> qls = q == null ? List.of() : qlByQuote.getOrDefault(q.getId(), List.of());
            BigDecimal totalFunc = BigDecimal.ZERO;
            if (q != null) {
                for (QuoteLine ql : qls) {
                    RfqLine rl = rlMap.get(ql.getRfqLineId());
                    if (rl != null) {
                        totalFunc = totalFunc.add(ql.getUnitPrice().multiply(q.getRate()).multiply(rl.getQuantity()));
                    }
                }
            }
            Map<String, Object> sm = new LinkedHashMap<>();
            sm.put("id", rs.getId());
            sm.put("supplierId", rs.getSupplierId());
            sm.put("siteId", rs.getSiteId());
            sm.put("number", sup == null ? "" : sup.getNumber());
            sm.put("name", sup == null ? "" : sup.getName());
            sm.put("currency", q == null ? null : q.getCurrency());
            sm.put("rate", q == null ? null : q.getRate());
            sm.put("paymentTermId", q == null ? null : q.getPaymentTermId());
            sm.put("validUntil", q == null ? null : q.getValidUntil());
            sm.put("notes", q == null ? null : q.getNotes());
            sm.put("total", totalFunc.setScale(2, RoundingMode.HALF_UP));
            sm.put("lines", qls);
            supDtos.add(sm);
        }

        List<Map<String, Object>> lineDtos = new ArrayList<>();
        for (RfqLine rl : rfqLines) {
            List<Map<String, Object>> prices = new ArrayList<>();
            Long lowestSup = null;
            BigDecimal lowestPrice = null;
            for (Quote q : qs) {
                for (QuoteLine ql : qlByQuote.getOrDefault(q.getId(), List.of())) {
                    if (ql.getRfqLineId() != rl.getId()) continue;
                    BigDecimal func = ql.getUnitPrice().multiply(q.getRate()).setScale(4, RoundingMode.HALF_UP);
                    Map<String, Object> pm = new LinkedHashMap<>();
                    pm.put("supplierId", q.getSupplierId());
                    pm.put("unitPrice", ql.getUnitPrice());
                    pm.put("functionalPrice", func);
                    pm.put("leadTimeDays", ql.getLeadTimeDays());
                    prices.add(pm);
                    if (lowestPrice == null || func.compareTo(lowestPrice) < 0) {
                        lowestPrice = func;
                        lowestSup = q.getSupplierId();
                    }
                }
            }
            Map<String, Object> lm = new LinkedHashMap<>();
            lm.put("id", rl.getId());
            lm.put("lineNumber", rl.getLineNumber());
            lm.put("itemId", rl.getItemId());
            lm.put("itemCode", rl.getItemId() == null ? null : itemCodes.get(rl.getItemId()));
            lm.put("description", rl.getDescription());
            lm.put("uomId", rl.getUomId());
            lm.put("uom", uomCodes.get(rl.getUomId()));
            lm.put("quantity", rl.getQuantity());
            lm.put("needByDate", rl.getNeedByDate());
            lm.put("requisitionLineId", rl.getRequisitionLineId());
            lm.put("awardedSupplierId", rl.getAwardedSupplierId());
            lm.put("awardReason", rl.getAwardReason());
            lm.put("poId", rl.getPoId());
            lm.put("poNumber", rl.getPoId() == null ? null : poNums.get(rl.getPoId()));
            lm.put("lowestSupplierId", lowestSup);
            lm.put("lowestPrice", lowestPrice);
            lm.put("prices", prices);
            lineDtos.add(lm);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", rfq.getId());
        out.put("number", rfq.getNumber());
        out.put("operatingUnitId", rfq.getOperatingUnitId());
        out.put("title", rfq.getTitle());
        out.put("dueDate", rfq.getDueDate());
        out.put("notes", rfq.getNotes());
        out.put("status", rfq.getStatus());
        out.put("suppliers", supDtos);
        out.put("lines", lineDtos);
        return out;
    }
}
