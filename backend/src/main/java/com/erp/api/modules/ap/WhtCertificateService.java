package com.erp.api.modules.ap;

import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.modules.po.Supplier;
import com.erp.api.modules.po.SupplierRepository;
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
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class WhtCertificateService {
    private final ApPaymentRepository payments;
    private final ApInvoicePaymentRepository invPayments;
    private final ApInvoiceRepository invoices;
    private final OperatingUnitRepository ous;
    private final LegalEntityRepository les;
    private final SupplierRepository suppliers;
    private final AccessService access;

    public WhtCertificateService(
            ApPaymentRepository payments,
            ApInvoicePaymentRepository invPayments,
            ApInvoiceRepository invoices,
            OperatingUnitRepository ous,
            LegalEntityRepository les,
            SupplierRepository suppliers,
            AccessService access
    ) {
        this.payments = payments;
        this.invPayments = invPayments;
        this.invoices = invoices;
        this.ous = ous;
        this.les = les;
        this.suppliers = suppliers;
        this.access = access;
    }

    public record PdfFile(byte[] bytes, String fileName) {}

    public PdfFile pdf(long paymentId) {
        ApPayment p = payments.findById(paymentId).orElseThrow(() -> new DomainException("Payment not found."));
        access.ensure(ApPerm.VIEW, ScopeType.OperatingUnit, p.getOperatingUnitId());
        List<ApInvoicePayment> ips = invPayments.findByPaymentIdOrderByIdAsc(paymentId);
        BigDecimal whtTotal = ips.stream().map(ApInvoicePayment::getWhtWithheld).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (whtTotal.compareTo(BigDecimal.ZERO) == 0) {
            throw new DomainException("This payment withheld no tax, so there is no WHT certificate.");
        }

        OperatingUnit ou = ous.findById(p.getOperatingUnitId()).orElseThrow();
        LegalEntity le = les.findById(ou.getLegalEntityId()).orElseThrow();
        Supplier sup = suppliers.findById(p.getSupplierId()).orElseThrow();
        Map<Long, ApInvoice> invMap = new HashMap<>();
        invoices.findAllById(ips.stream().map(ApInvoicePayment::getInvoiceId).toList()).forEach(i -> invMap.put(i.getId(), i));

        String certNo = "WHT-" + p.getNumber();
        BigDecimal baseTotal = BigDecimal.ZERO;
        List<Object[]> rows = new ArrayList<>();
        for (ApInvoicePayment ip : ips) {
            ApInvoice i = invMap.get(ip.getInvoiceId());
            BigDecimal base = i.getAmount().compareTo(BigDecimal.ZERO) == 0
                    ? ip.getAmountPaid()
                    : ApRules.round2(ip.getAmountPaid().multiply(i.getAmount().subtract(i.getTaxAmount())).divide(i.getAmount(), 6, RoundingMode.HALF_UP));
            baseTotal = baseTotal.add(base);
            rows.add(new Object[]{i.getNumber(), i.getSupplierInvoiceNumber(), i.getInvoiceDate().toString(), base, ip.getWhtWithheld()});
        }
        BigDecimal effRate = baseTotal.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                : whtTotal.multiply(BigDecimal.valueOf(100)).divide(baseTotal, 2, RoundingMode.HALF_UP);

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font hFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14);
            Font bFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10);
            Font rFont = FontFactory.getFont(FontFactory.HELVETICA, 9);

            Paragraph hdr = new Paragraph(le.getName() + "  —  WITHHOLDING TAX CERTIFICATE", hFont);
            hdr.setSpacingAfter(8);
            doc.add(hdr);

            doc.add(new Paragraph("Certificate No.: " + certNo, bFont));
            doc.add(new Paragraph("Payment: " + p.getNumber() + "   Date: " + p.getPaymentDate()
                    + "   Period: " + p.getPaymentDate().format(DateTimeFormatter.ofPattern("yyyy-MM")), rFont));
            doc.add(new Paragraph("Withholding Agent: " + le.getName()
                    + "   VAT: " + Objects.toString(le.getVatNumber(), "-")
                    + "   CR: " + Objects.toString(le.getCrNumber(), "-"), rFont));
            Paragraph payee = new Paragraph("Payee: " + sup.getName() + " (" + sup.getNumber() + ")", bFont);
            payee.setSpacingBefore(6);
            doc.add(payee);
            doc.add(new Paragraph("VAT: " + Objects.toString(sup.getVatNumber(), "-")
                    + "   CR: " + Objects.toString(sup.getCrNumber(), "-")
                    + "   Country: " + sup.getCountryCode(), rFont));

            PdfPTable tbl = new PdfPTable(5);
            tbl.setWidthPercentage(100);
            tbl.setSpacingBefore(10);
            tbl.setWidths(new float[]{2f, 2f, 1.2f, 1.3f, 1.2f});
            for (String col : List.of("Invoice", "Supplier Inv.", "Date", "Taxable Base", "WHT")) {
                PdfPCell c = new PdfPCell(new Phrase(col, bFont));
                c.setBackgroundColor(new Color(235, 238, 242));
                c.setPadding(4);
                tbl.addCell(c);
            }
            for (Object[] r : rows) {
                tbl.addCell(cell(String.valueOf(r[0]), Element.ALIGN_LEFT, rFont));
                tbl.addCell(cell(String.valueOf(r[1]), Element.ALIGN_LEFT, rFont));
                tbl.addCell(cell(String.valueOf(r[2]), Element.ALIGN_LEFT, rFont));
                tbl.addCell(cell(String.format("%.2f", r[3]), Element.ALIGN_RIGHT, rFont));
                tbl.addCell(cell(String.format("%.2f", r[4]), Element.ALIGN_RIGHT, rFont));
            }
            doc.add(tbl);

            Paragraph sum = new Paragraph("Taxable amount: " + p.getCurrency() + " " + String.format("%.2f", baseTotal)
                    + "   |   Effective WHT rate: " + effRate.stripTrailingZeros().toPlainString() + "%", rFont);
            sum.setAlignment(Element.ALIGN_RIGHT);
            sum.setSpacingBefore(8);
            doc.add(sum);

            Paragraph tot = new Paragraph("Tax withheld: " + p.getCurrency() + " " + String.format("%.2f", whtTotal), bFont);
            tot.setAlignment(Element.ALIGN_RIGHT);
            tot.setSpacingBefore(4);
            doc.add(tot);

            doc.close();
            return new PdfFile(baos.toByteArray(), certNo + ".pdf");
        } catch (Exception ex) {
            throw new DomainException("Failed to generate WHT certificate PDF.");
        }
    }

    private static PdfPCell cell(String txt, int align, Font f) {
        PdfPCell c = new PdfPCell(new Phrase(txt, f));
        c.setHorizontalAlignment(align);
        c.setPadding(4);
        return c;
    }
}
