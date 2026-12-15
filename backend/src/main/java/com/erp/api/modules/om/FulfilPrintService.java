package com.erp.api.modules.om;

import com.erp.api.modules.inv.*;
import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.*;

@Service
public class FulfilPrintService {
    private final DeliveryRepository deliveries;
    private final DeliveryLineRepository delivLines;
    private final SalesOrderRepository orders;
    private final SalesOrderLineRepository orderLines;
    private final OperatingUnitRepository ous;
    private final LegalEntityRepository les;
    private final InventoryOrgRepository orgs;
    private final SubInventoryRepository subs;
    private final LocatorRepository locs;
    private final ItemRepository items;
    private final UomRepository uoms;
    private final OmArBridge arBridge;
    private final AccessService access;

    public FulfilPrintService(
            DeliveryRepository deliveries, DeliveryLineRepository delivLines,
            SalesOrderRepository orders, SalesOrderLineRepository orderLines,
            OperatingUnitRepository ous, LegalEntityRepository les,
            InventoryOrgRepository orgs, SubInventoryRepository subs,
            LocatorRepository locs, ItemRepository items, UomRepository uoms,
            OmArBridge arBridge, AccessService access
    ) {
        this.deliveries = deliveries;
        this.delivLines = delivLines;
        this.orders = orders;
        this.orderLines = orderLines;
        this.ous = ous;
        this.les = les;
        this.orgs = orgs;
        this.subs = subs;
        this.locs = locs;
        this.items = items;
        this.uoms = uoms;
        this.arBridge = arBridge;
        this.access = access;
    }

    private record Row(int lineNumber, String item, String description, String uom,
                       BigDecimal requested, BigDecimal picked, BigDecimal shipped,
                       String where, String lot, String serials) {}

    private record LoadedDelivery(Delivery d, SalesOrder o, OmArBridge.CustomerInfo c,
                                  OmArBridge.CustomerSiteInfo site, String company, String warehouse, List<Row> rows) {}

    private LoadedDelivery load(long deliveryId) {
        Delivery d = deliveries.findById(deliveryId).orElseThrow(() -> new DomainException("Delivery not found."));
        SalesOrder o = orders.findById(d.getSalesOrderId()).orElseThrow();
        access.ensure(OmPerm.VIEW, ScopeType.OperatingUnit, o.getOperatingUnitId());
        OperatingUnit ou = ous.findById(o.getOperatingUnitId()).orElseThrow();
        LegalEntity le = les.findById(ou.getLegalEntityId()).orElseThrow();
        OmArBridge.CustomerInfo c = arBridge.findCustomer(o.getCustomerId())
                .orElse(new OmArBridge.CustomerInfo(o.getCustomerId(), "", "Customer #" + o.getCustomerId(), null, o.getCurrency(), null, null, null, false, null, null, true, null));
        OmArBridge.CustomerSiteInfo site = arBridge.siteMap(List.of(d.getShipToSiteId())).get(d.getShipToSiteId());
        InventoryOrg wh = orgs.findById(d.getWarehouseId()).orElseThrow();

        Map<Long, String> subCodes = new HashMap<>();
        subs.findByOrgIdOrderByCodeAsc(d.getWarehouseId()).forEach(s -> subCodes.put(s.getId(), s.getCode()));
        Map<Long, String> locCodes = new HashMap<>();
        locs.findByOrgId(d.getWarehouseId()).forEach(l -> locCodes.put(l.getId(), l.getCode()));
        Map<Long, SalesOrderLine> olMap = new HashMap<>();
        orderLines.findBySalesOrderIdOrderByLineNumberAsc(o.getId()).forEach(l -> olMap.put(l.getId(), l));
        Map<Long, Item> itemMap = new HashMap<>();
        items.findAll().forEach(it -> itemMap.put(it.getId(), it));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        List<Row> rows = new ArrayList<>();
        for (DeliveryLine dl : delivLines.findByDeliveryIdOrderByIdAsc(deliveryId)) {
            SalesOrderLine sol = olMap.get(dl.getSalesOrderLineId());
            Item it = itemMap.get(dl.getItemId());
            String where = dl.getSubInventoryId() == null ? ""
                    : subCodes.getOrDefault(dl.getSubInventoryId(), "")
                    + (dl.getLocatorId() == null ? "" : "." + locCodes.getOrDefault(dl.getLocatorId(), ""));
            rows.add(new Row(
                    sol == null ? 0 : sol.getLineNumber(),
                    it == null ? "" : it.getCode(),
                    sol == null ? "" : sol.getDescription(),
                    sol == null ? "" : uomCodes.getOrDefault(sol.getUomId(), ""),
                    dl.getRequestedQuantity(), dl.getPickedQuantity(), dl.getShippedQuantity(),
                    where, dl.getLotNumber(), dl.getSerialNumbers()));
        }
        rows.sort(Comparator.comparingInt(Row::lineNumber));
        return new LoadedDelivery(d, o, c, site, le.getName(), wh.getName(), rows);
    }

    public byte[] deliveryNotePdf(long id) {
        LoadedDelivery ld = load(id);
        Delivery d = ld.d();
        SalesOrder o = ld.o();
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 30, 30, 30, 30);
            PdfWriter.getInstance(doc, baos);
            doc.open();
            Font h = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font b = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            Font r = FontFactory.getFont(FontFactory.HELVETICA, 9);

            doc.add(new Paragraph(ld.company() + "  —  DELIVERY NOTE  " + d.getNumber(), h));
            doc.add(new Paragraph("Customer: " + ld.c().name() + " (" + ld.c().number() + ")", r));
            if (ld.site() != null) {
                doc.add(new Paragraph("Ship to: " + ld.site().name() + ", " + ld.site().addressLine1() + ", " + ld.site().city(), r));
            }
            doc.add(new Paragraph("Order: " + o.getNumber() + "   Customer PO: " + Objects.toString(o.getCustomerPo(), "-")
                    + "   Ship date: " + Objects.toString(d.getShipDate(), "-"), r));
            doc.add(new Paragraph("Carrier: " + Objects.toString(d.getCarrier(), "-") + "   Waybill: " + Objects.toString(d.getWaybill(), "-"), r));
            doc.add(new Paragraph(" "));

            PdfPTable tb = new PdfPTable(new float[]{1f, 2f, 5f, 1.5f, 2f, 3f});
            tb.setWidthPercentage(100);
            for (String hdr : List.of("#", "Item", "Description", "UOM", "Qty", "Lot / Serials")) {
                PdfPCell c = new PdfPCell(new Phrase(hdr, b));
                c.setBackgroundColor(new Color(235, 238, 242));
                c.setPadding(4);
                tb.addCell(c);
            }
            for (Row row : ld.rows()) {
                BigDecimal q = d.getStatus() == DeliveryStatus.Shipped ? row.shipped()
                        : row.picked().compareTo(BigDecimal.ZERO) > 0 ? row.picked() : row.requested();
                String ls = String.join(" ", Arrays.stream(new String[]{
                        row.lot() == null ? null : "Lot " + row.lot(),
                        row.serials() == null ? null : "S/N " + row.serials()
                }).filter(Objects::nonNull).toList());
                tb.addCell(new Phrase(String.valueOf(row.lineNumber()), r));
                tb.addCell(new Phrase(row.item(), r));
                tb.addCell(new Phrase(row.description(), r));
                tb.addCell(new Phrase(row.uom(), r));
                tb.addCell(new Phrase(q.stripTrailingZeros().toPlainString(), r));
                tb.addCell(new Phrase(ls, r));
            }
            doc.add(tb);
            doc.add(new Paragraph("\n\nIssued by: ____________________   Driver: ____________________   Received by: ____________________", r));
            doc.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new DomainException("Could not generate delivery note PDF: " + ex.getMessage());
        }
    }

    public byte[] pickSlipPdf(long id) {
        LoadedDelivery ld = load(id);
        Delivery d = ld.d();
        SalesOrder o = ld.o();
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 30, 30, 30, 30);
            PdfWriter.getInstance(doc, baos);
            doc.open();
            Font h = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font b = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            Font r = FontFactory.getFont(FontFactory.HELVETICA, 9);

            doc.add(new Paragraph(ld.company() + "  —  PICK SLIP  " + d.getNumber(), h));
            doc.add(new Paragraph("Order: " + o.getNumber() + "   Customer: " + ld.c().name() + "   Warehouse: " + ld.warehouse(), b));
            doc.add(new Paragraph(" "));

            PdfPTable tb = new PdfPTable(new float[]{1f, 2f, 4f, 1.5f, 2f, 2.5f, 2f});
            tb.setWidthPercentage(100);
            for (String hdr : List.of("#", "Item", "Description", "UOM", "Qty", "Location / Lot", "Picked")) {
                PdfPCell c = new PdfPCell(new Phrase(hdr, b));
                c.setBackgroundColor(new Color(235, 238, 242));
                c.setPadding(4);
                tb.addCell(c);
            }
            for (Row row : ld.rows()) {
                tb.addCell(new Phrase(String.valueOf(row.lineNumber()), r));
                tb.addCell(new Phrase(row.item(), r));
                tb.addCell(new Phrase(row.description(), r));
                tb.addCell(new Phrase(row.uom(), r));
                tb.addCell(new Phrase(row.requested().stripTrailingZeros().toPlainString(), r));
                tb.addCell(new Phrase((row.where().isEmpty() ? "-" : row.where()) + (row.lot() == null ? "" : " Lot " + row.lot()), r));
                tb.addCell(new Phrase("[   ]", r));
            }
            doc.add(tb);
            doc.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new DomainException("Could not generate pick slip PDF: " + ex.getMessage());
        }
    }

    public byte[] rmaPdf(long returnOrderId) {
        SalesOrder o = orders.findById(returnOrderId).orElseThrow(() -> new DomainException("Return order not found."));
        access.ensure(OmPerm.VIEW, ScopeType.OperatingUnit, o.getOperatingUnitId());
        OperatingUnit ou = ous.findById(o.getOperatingUnitId()).orElseThrow();
        LegalEntity le = les.findById(ou.getLegalEntityId()).orElseThrow();
        OmArBridge.CustomerInfo c = arBridge.findCustomer(o.getCustomerId())
                .orElse(new OmArBridge.CustomerInfo(o.getCustomerId(), "", "Customer #" + o.getCustomerId(), null, o.getCurrency(), null, null, null, false, null, null, true, null));
        InventoryOrg wh = orgs.findById(o.getWarehouseId()).orElseThrow();
        String origNum = o.getReturnOfOrderId() == null ? null
                : orders.findById(o.getReturnOfOrderId()).map(SalesOrder::getNumber).orElse(null);

        Map<Long, Item> itemMap = new HashMap<>();
        items.findAll().forEach(it -> itemMap.put(it.getId(), it));
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));
        List<SalesOrderLine> lines = orderLines.findBySalesOrderIdOrderByLineNumberAsc(returnOrderId).stream()
                .filter(l -> l.getStatus() != SalesLineStatus.Cancelled).toList();

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 30, 30, 30, 30);
            PdfWriter.getInstance(doc, baos);
            doc.open();
            Font h = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font b = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9);
            Font r = FontFactory.getFont(FontFactory.HELVETICA, 9);

            doc.add(new Paragraph(le.getName() + "  —  RETURN AUTHORISATION  " + o.getNumber(), h));
            doc.add(new Paragraph("Customer: " + c.name() + " (" + c.number() + ")   Date: " + o.getOrderDate(), r));
            doc.add(new Paragraph("Original order: " + (origNum == null ? "No reference" : origNum) + "   Warehouse: " + wh.getName(), r));
            doc.add(new Paragraph(" "));

            PdfPTable tb = new PdfPTable(new float[]{1f, 2f, 4f, 1.5f, 2f, 4f});
            tb.setWidthPercentage(100);
            for (String hdr : List.of("#", "Item", "Description", "UOM", "Qty", "Reason")) {
                PdfPCell cell = new PdfPCell(new Phrase(hdr, b));
                cell.setBackgroundColor(new Color(235, 238, 242));
                cell.setPadding(4);
                tb.addCell(cell);
            }
            for (SalesOrderLine l : lines) {
                Item it = itemMap.get(l.getItemId());
                tb.addCell(new Phrase(String.valueOf(l.getLineNumber()), r));
                tb.addCell(new Phrase(it == null ? "" : it.getCode(), r));
                tb.addCell(new Phrase(l.getDescription(), r));
                tb.addCell(new Phrase(uomCodes.getOrDefault(l.getUomId(), ""), r));
                tb.addCell(new Phrase(l.getQuantity().stripTrailingZeros().toPlainString(), r));
                tb.addCell(new Phrase(Objects.toString(l.getReturnReason(), ""), r));
            }
            doc.add(tb);
            doc.add(new Paragraph("\n\nCustomer signature: ______________________   Received by: ______________________", r));
            doc.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new DomainException("Could not generate RMA PDF: " + ex.getMessage());
        }
    }
}
