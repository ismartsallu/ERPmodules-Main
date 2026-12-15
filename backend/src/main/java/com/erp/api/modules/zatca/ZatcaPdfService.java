package com.erp.api.modules.zatca;

import com.erp.api.modules.org.*;
import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.shared.DomainException;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;

@Service
public class ZatcaPdfService {
    private final ZatcaDocumentRepository docs;
    private final ZatcaArProvider arProvider;
    private final OperatingUnitRepository ous;
    private final LegalEntityRepository entities;
    private final ZatcaSetupRepository setups;
    private final AccessService access;

    public ZatcaPdfService(
            ZatcaDocumentRepository docs,
            ZatcaArProvider arProvider,
            OperatingUnitRepository ous,
            LegalEntityRepository entities,
            ZatcaSetupRepository setups,
            AccessService access
    ) {
        this.docs = docs;
        this.arProvider = arProvider;
        this.ous = ous;
        this.entities = entities;
        this.setups = setups;
        this.access = access;
    }

    public record PdfFile(byte[] bytes, String fileName) {}

    public static String[] title(String txnClass, ZatcaInvoiceKind kind) {
        return switch (txnClass) {
            case "CreditMemo" -> new String[]{"Credit Note", "إشعار دائن"};
            case "DebitMemo" -> new String[]{"Debit Note", "إشعار مدين"};
            default -> kind == ZatcaInvoiceKind.Simplified
                    ? new String[]{"Simplified Tax Invoice", "فاتورة ضريبية مبسطة"}
                    : new String[]{"Tax Invoice", "فاتورة ضريبية"};
        };
    }

    public PdfFile renderPdf(long transactionId) {
        ZatcaDocument docRow = docs.findByTransactionId(transactionId)
                .orElseThrow(() -> new DomainException("No e-invoice exists for this transaction."));
        ZatcaArProvider.ArTxnInfo t = arProvider.loadTransaction(transactionId)
                .orElseThrow(() -> new DomainException("Transaction not found."));
        access.ensure(ZatcaPerm.VIEW, ScopeType.OperatingUnit, t.operatingUnitId());

        OperatingUnit ou = ous.findById(t.operatingUnitId()).orElseThrow();
        LegalEntity le = entities.findById(ou.getLegalEntityId()).orElseThrow();
        ZatcaSetup setup = setups.findByLegalEntityId(le.getId()).orElse(null);
        String[] titles = title(t.txnClass(), docRow.getKind());

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] qrPng = generateQrPng(docRow.getQrCode());
            Document pdf = new Document(PageSize.A4, 25, 25, 25, 25);
            PdfWriter.getInstance(pdf, out);
            pdf.open();

            Font h1 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, Color.BLACK);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
            Font regular = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            Font smallMuted = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, Color.DARK_GRAY);

            PdfPTable hdr = new PdfPTable(2);
            hdr.setWidthPercentage(100);
            PdfPCell leftHdr = new PdfPCell(new Phrase(le.getName(), h1));
            leftHdr.setBorder(Rectangle.BOTTOM);
            leftHdr.setBorderWidthBottom(1f);
            leftHdr.setPaddingBottom(6f);
            hdr.addCell(leftHdr);

            PdfPCell rightHdr = new PdfPCell(new Phrase(titles[0] + "\n" + t.number(), h1));
            rightHdr.setBorder(Rectangle.BOTTOM);
            rightHdr.setBorderWidthBottom(1f);
            rightHdr.setHorizontalAlignment(Element.ALIGN_RIGHT);
            rightHdr.setPaddingBottom(6f);
            hdr.addCell(rightHdr);
            pdf.add(hdr);

            pdf.add(new Paragraph(" "));
            PdfPTable meta = new PdfPTable(3);
            meta.setWidthPercentage(100);

            String sellerAddr = setup == null ? "" : setup.getBuildingNumber() + " " + setup.getStreetName() + ", "
                    + setup.getDistrict() + ", " + setup.getCity() + " " + setup.getPostalCode() + ", SA";
            String buyerAddr = String.join(" ",
                    s(t.buildingNumber()), s(t.addressLine1()), s(t.district()), s(t.city()), s(t.postalCode()), s(t.countryCode())).trim();

            meta.addCell(noBorderCell("Seller\n" + le.getName() + "\n" + sellerAddr
                    + "\nVAT: " + nvl(le.getVatNumber(), "-") + "\nCR: " + nvl(le.getCrNumber(), "-"), regular));
            meta.addCell(noBorderCell("Buyer\n" + t.customerName() + "\n" + buyerAddr
                    + "\nVAT: " + nvl(t.customerVatNumber(), "-"), regular));
            meta.addCell(noBorderCell("Date: " + t.transactionDate()
                    + "\nSupply date: " + (t.supplyDate() != null ? t.supplyDate() : t.transactionDate())
                    + "\nCurrency: " + t.currency()
                    + (t.creditReason() != null && !t.creditReason().isBlank() ? "\nReason: " + t.creditReason() : ""), regular));
            pdf.add(meta);

            pdf.add(new Paragraph(" "));
            PdfPTable linesTbl = new PdfPTable(new float[]{0.6f, 4f, 1.1f, 1.2f, 1.3f, 0.9f, 1.2f, 1.4f});
            linesTbl.setWidthPercentage(100);
            linesTbl.setHeaderRows(1);
            for (String h : new String[]{"#", "Description", "Qty", "Price", "Taxable", "VAT %", "VAT", "Total"}) {
                PdfPCell c = new PdfPCell(new Phrase(h, bold));
                c.setBorder(Rectangle.BOTTOM);
                c.setBorderWidthBottom(1f);
                c.setPaddingBottom(4f);
                if (!"#".equals(h) && !"Description".equals(h)) c.setHorizontalAlignment(Element.ALIGN_RIGHT);
                linesTbl.addCell(c);
            }

            BigDecimal net = BigDecimal.ZERO, vat = BigDecimal.ZERO;
            for (ZatcaArProvider.ArLineInfo l : t.lines()) {
                net = net.add(l.amount());
                vat = vat.add(l.taxAmount());
                addLineCell(linesTbl, String.valueOf(l.lineNumber()), regular, false);
                addLineCell(linesTbl, l.description(), regular, false);
                addLineCell(linesTbl, q(l.quantity().abs()), regular, true);
                addLineCell(linesTbl, m(l.unitPrice()), regular, true);
                addLineCell(linesTbl, m(l.amount()), regular, true);
                addLineCell(linesTbl, q(l.taxRate()), regular, true);
                addLineCell(linesTbl, m(l.taxAmount()), regular, true);
                addLineCell(linesTbl, m(l.amount().add(l.taxAmount())), regular, true);
            }
            pdf.add(linesTbl);

            pdf.add(new Paragraph(" "));
            PdfPTable foot = new PdfPTable(2);
            foot.setWidthPercentage(100);
            Image qrImg = Image.getInstance(qrPng);
            qrImg.scaleToFit(100, 100);
            PdfPCell qrCell = new PdfPCell(qrImg, false);
            qrCell.setBorder(Rectangle.NO_BORDER);
            foot.addCell(qrCell);

            PdfPCell totalsCell = noBorderCell("Subtotal: " + t.currency() + " " + m(net)
                    + "\nVAT: " + t.currency() + " " + m(vat)
                    + "\nTotal: " + t.currency() + " " + m(net.add(vat)), bold);
            totalsCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            foot.addCell(totalsCell);
            pdf.add(foot);

            pdf.add(new Paragraph("E-invoice UUID: " + docRow.getUuid() + "   Status: " + docRow.getStatus(), smallMuted));
            pdf.close();
            return new PdfFile(out.toByteArray(), t.number() + ".pdf");
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to render ZATCA PDF", ex);
        }
    }

    private static byte[] generateQrPng(String payload) throws Exception {
        QRCodeWriter writer = new QRCodeWriter();
        BitMatrix matrix = writer.encode(payload, BarcodeFormat.QR_CODE, 180, 180,
                Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", baos);
        return baos.toByteArray();
    }

    private static PdfPCell noBorderCell(String text, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setBorder(Rectangle.NO_BORDER);
        return c;
    }

    private static void addLineCell(PdfPTable tbl, String text, Font font, boolean right) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setBorder(Rectangle.BOTTOM);
        c.setBorderWidthBottom(0.5f);
        c.setBorderColorBottom(new Color(220, 220, 220));
        c.setPaddingTop(2f);
        c.setPaddingBottom(3f);
        if (right) c.setHorizontalAlignment(Element.ALIGN_RIGHT);
        tbl.addCell(c);
    }

    private static String m(BigDecimal v) {
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.ROOT));
        return df.format((v == null ? BigDecimal.ZERO : v).abs());
    }

    private static String q(BigDecimal v) {
        DecimalFormat df = new DecimalFormat("0.####", DecimalFormatSymbols.getInstance(Locale.ROOT));
        return df.format(v == null ? BigDecimal.ZERO : v);
    }

    private static String s(String v) { return v == null ? "" : v; }
    private static String nvl(String v, String d) { return (v == null || v.isBlank()) ? d : v; }
}
