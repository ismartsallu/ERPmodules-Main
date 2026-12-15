package com.erp.api.modules.po;

import com.erp.api.modules.inv.Uom;
import com.erp.api.modules.inv.UomRepository;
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
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class PoPrintService {
    private final PurchaseOrderRepository pos;
    private final PoLineRepository lines;
    private final SupplierRepository suppliers;
    private final SupplierSiteRepository sites;
    private final SupplierContactRepository contacts;
    private final PaymentTermRepository terms;
    private final OperatingUnitRepository ous;
    private final LegalEntityRepository les;
    private final UomRepository uoms;
    private final AccessService access;
    private final JavaMailSender mailSender;
    private final String smtpHost;
    private final String fromAddr;

    public PoPrintService(
            PurchaseOrderRepository pos, PoLineRepository lines,
            SupplierRepository suppliers, SupplierSiteRepository sites,
            SupplierContactRepository contacts, PaymentTermRepository terms,
            OperatingUnitRepository ous, LegalEntityRepository les,
            UomRepository uoms, AccessService access,
            @Autowired(required = false) JavaMailSender mailSender,
            @Value("${spring.mail.host:}") String smtpHost,
            @Value("${erp.smtp.from:erp@localhost}") String fromAddr
    ) {
        this.pos = pos;
        this.lines = lines;
        this.suppliers = suppliers;
        this.sites = sites;
        this.contacts = contacts;
        this.terms = terms;
        this.ous = ous;
        this.les = les;
        this.uoms = uoms;
        this.access = access;
        this.mailSender = mailSender;
        this.smtpHost = smtpHost;
        this.fromAddr = fromAddr;
    }

    public byte[] renderPoPdf(long poId) {
        PurchaseOrder po = pos.findById(poId).orElseThrow(() -> new DomainException("Purchase order not found."));
        access.ensure(PoPerm.VIEW, ScopeType.OperatingUnit, po.getOperatingUnitId());
        OperatingUnit ou = ous.findById(po.getOperatingUnitId()).orElseThrow();
        LegalEntity le = les.findById(ou.getLegalEntityId()).orElseThrow();
        Supplier sup = suppliers.findById(po.getSupplierId()).orElseThrow();
        SupplierSite site = sites.findById(po.getSupplierSiteId()).orElseThrow();
        String termName = po.getPaymentTermId() == null ? "-" : terms.findById(po.getPaymentTermId()).map(PaymentTerm::getName).orElse("-");
        List<PoLine> poLines = lines.findByPoIdOrderByLineNumberAsc(poId);
        Map<Long, String> uomCodes = new HashMap<>();
        uoms.findAll().forEach(u -> uomCodes.put(u.getId(), u.getCode()));

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font hFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 15);
            Font bFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
            Font rFont = FontFactory.getFont(FontFactory.HELVETICA, 9);

            Paragraph title = new Paragraph("PURCHASE ORDER  " + po.getNumber() + " (Rev " + po.getRevision() + ")", hFont);
            title.setSpacingAfter(6);
            doc.add(title);
            doc.add(new Paragraph(le.getName() + "  |  VAT: " + Objects.toString(le.getVatNumber(), "-"), rFont));
            doc.add(new Paragraph("Operating Unit: " + ou.getName() + "    Status: " + po.getStatus(), rFont));
            doc.add(new Paragraph("Supplier: " + sup.getName() + " (" + sup.getNumber() + ")    Site: " + site.getCode() + " - " + site.getCity(), rFont));
            doc.add(new Paragraph("Currency: " + po.getCurrency() + "    Payment Terms: " + termName, rFont));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(new float[]{1f, 5f, 1.5f, 1.5f, 2f, 2f, 2f});
            table.setWidthPercentage(100);
            for (String hdr : List.of("#", "Description", "UOM", "Qty", "Unit Price", "VAT", "Amount")) {
                PdfPCell c = new PdfPCell(new Phrase(hdr, bFont));
                c.setBackgroundColor(new Color(235, 238, 242));
                c.setPadding(4);
                table.addCell(c);
            }
            for (PoLine l : poLines) {
                table.addCell(new Phrase(String.valueOf(l.getLineNumber()), rFont));
                table.addCell(new Phrase(l.getDescription(), rFont));
                table.addCell(new Phrase(uomCodes.getOrDefault(l.getUomId(), ""), rFont));
                table.addCell(new Phrase(l.getQuantity().stripTrailingZeros().toPlainString(), rFont));
                table.addCell(new Phrase(l.getUnitPrice().toPlainString(), rFont));
                table.addCell(new Phrase(l.getTaxAmount().toPlainString(), rFont));
                table.addCell(new Phrase(l.getAmount().toPlainString(), rFont));
            }
            doc.add(table);

            Paragraph totals = new Paragraph("\nSubtotal: " + po.getSubtotal() + " " + po.getCurrency()
                    + "    VAT: " + po.getTaxTotal() + "    Total: " + po.getTotal() + " " + po.getCurrency(), bFont);
            totals.setAlignment(Element.ALIGN_RIGHT);
            doc.add(totals);
            if (po.getTerms() != null && !po.getTerms().isBlank()) {
                doc.add(new Paragraph("\nTerms & Conditions:\n" + po.getTerms(), rFont));
            }
            doc.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new DomainException("Could not generate PO PDF: " + ex.getMessage());
        }
    }

    public record GrnPdfLine(String po, int lineNumber, String description, String uom, BigDecimal quantity, String comments) {}

    public byte[] renderGrnPdf(String number, LocalDate date, String supplier, String packingSlip, List<GrnPdfLine> lines) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, baos);
            doc.open();
            Font hFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font bFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
            Font rFont = FontFactory.getFont(FontFactory.HELVETICA, 9);

            doc.add(new Paragraph("Goods Received Note  " + number, hFont));
            doc.add(new Paragraph("Date: " + date + "    Supplier: " + supplier
                    + "    Packing slip: " + (packingSlip == null ? "-" : packingSlip), rFont));
            doc.add(new Paragraph(" "));

            PdfPTable t = new PdfPTable(new float[]{2f, 1f, 5f, 1.5f, 2f});
            t.setWidthPercentage(100);
            for (String hdr : List.of("PO", "Line", "Description", "UOM", "Quantity")) {
                PdfPCell c = new PdfPCell(new Phrase(hdr, bFont));
                c.setBackgroundColor(new Color(235, 238, 242));
                c.setPadding(4);
                t.addCell(c);
            }
            for (GrnPdfLine l : lines) {
                t.addCell(new Phrase(l.po(), rFont));
                t.addCell(new Phrase(String.valueOf(l.lineNumber()), rFont));
                t.addCell(new Phrase(l.description() + (l.comments() == null ? "" : " (" + l.comments() + ")"), rFont));
                t.addCell(new Phrase(l.uom(), rFont));
                t.addCell(new Phrase(l.quantity().stripTrailingZeros().toPlainString(), rFont));
            }
            doc.add(t);
            doc.close();
            return baos.toByteArray();
        } catch (Exception ex) {
            throw new DomainException("Could not generate GRN PDF: " + ex.getMessage());
        }
    }

    public Map<String, Object> emailPo(long poId) {
        PurchaseOrder po = pos.findById(poId).orElseThrow(() -> new DomainException("Purchase order not found."));
        access.ensure(PoPerm.PO_ENTER, ScopeType.OperatingUnit, po.getOperatingUnitId());
        if (po.getStatus() != PoStatus.Approved) throw new DomainException("Only approved purchase orders can be emailed.");

        Optional<String> email = contacts.findBySupplierIdOrderByIsPrimaryDescNameAsc(po.getSupplierId()).stream()
                .filter(c -> c.isActive() && c.getEmail() != null && !c.getEmail().isBlank())
                .map(SupplierContact::getEmail)
                .findFirst();
        if (email.isEmpty()) {
            return Map.of("sent", false, "reason", "Supplier has no active contact email.");
        }
        if (mailSender == null || smtpHost == null || smtpHost.isBlank()) {
            return Map.of("sent", false, "reason", "SMTP is not configured (set spring.mail.host to enable email delivery).", "to", email.get());
        }
        try {
            byte[] pdf = renderPoPdf(poId);
            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, true);
            helper.setFrom(fromAddr);
            helper.setTo(email.get());
            helper.setSubject("Purchase Order " + po.getNumber());
            helper.setText("Please find attached Purchase Order " + po.getNumber() + " (Total: " + po.getTotal() + " " + po.getCurrency() + ").");
            helper.addAttachment(po.getNumber() + ".pdf", new ByteArrayResource(pdf));
            mailSender.send(msg);
            return Map.of("sent", true, "to", email.get());
        } catch (Exception ex) {
            return Map.of("sent", false, "reason", ex.getMessage(), "to", email.get());
        }
    }
}
