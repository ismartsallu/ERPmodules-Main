package com.erp.api.modules.reports;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

public final class ReportExport {
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);

    private ReportExport() {}

    public static String formatValue(Object v) {
        if (v == null) return "";
        if (v instanceof LocalDate d) return d.toString();
        if (v instanceof Instant i) return TS_FMT.format(i);
        return v.toString();
    }

    public static byte[] xlsx(ErpReport r, ReportResult res) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            String title = r.title().length() > 31 ? r.title().substring(0, 31) : r.title();
            title = title.replaceAll("[\\\\/?*\\[\\]:]", "-");
            Sheet sheet = wb.createSheet(title);

            CellStyle headerStyle = wb.createCellStyle();
            org.apache.poi.ss.usermodel.Font boldFont = wb.createFont();
            boldFont.setBold(true);
            headerStyle.setFont(boldFont);

            CellStyle dateStyle = wb.createCellStyle();
            dateStyle.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("yyyy-mm-dd"));

            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < res.columns().size(); c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(res.columns().get(c).label());
                cell.setCellStyle(headerStyle);
            }

            List<Object[]> rows = res.rows();
            for (int i = 0; i < rows.size(); i++) {
                Row row = sheet.createRow(i + 1);
                Object[] data = rows.get(i);
                for (int c = 0; c < res.columns().size(); c++) {
                    Object v = c < data.length ? data[c] : null;
                    if (v == null) continue;
                    Cell cell = row.createCell(c);
                    if (v instanceof LocalDate d) {
                        cell.setCellValue(d);
                        cell.setCellStyle(dateStyle);
                    } else if (v instanceof Instant ins) {
                        cell.setCellValue(TS_FMT.format(ins));
                    } else if (v instanceof Boolean b) {
                        cell.setCellValue(b);
                    } else if (v instanceof Number n) {
                        cell.setCellValue(n.doubleValue());
                    } else {
                        cell.setCellValue(v.toString());
                    }
                }
            }

            for (int c = 0; c < res.columns().size(); c++) {
                sheet.autoSizeColumn(c);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to build XLSX report", ex);
        }
    }

    public static byte[] pdf(ErpReport r, ReportResult res, List<String> paramLines, String user) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 25, 25, 25, 25);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 15, Color.BLACK);
            Font metaFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.DARK_GRAY);
            Font hdrFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

            doc.add(new Paragraph(r.title(), titleFont));
            doc.add(new Paragraph("Run " + TS_FMT.format(Instant.now()) + " UTC by " + user, metaFont));
            for (String line : paramLines) {
                doc.add(new Paragraph(line, metaFont));
            }
            doc.add(new Paragraph(" "));

            int cols = Math.max(1, res.columns().size());
            PdfPTable table = new PdfPTable(cols);
            table.setWidthPercentage(100);
            table.setHeaderRows(1);

            for (ReportColumn col : res.columns()) {
                PdfPCell hc = new PdfPCell(new Phrase(col.label(), hdrFont));
                hc.setBorder(Rectangle.BOTTOM);
                hc.setBorderWidthBottom(1f);
                hc.setPaddingBottom(4f);
                hc.setPaddingTop(3f);
                if ("number".equals(col.type())) hc.setHorizontalAlignment(Element.ALIGN_RIGHT);
                table.addCell(hc);
            }

            for (Object[] row : res.rows()) {
                for (int c = 0; c < res.columns().size(); c++) {
                    Object v = c < row.length ? row[c] : null;
                    PdfPCell cell = new PdfPCell(new Phrase(formatValue(v), bodyFont));
                    cell.setBorder(Rectangle.BOTTOM);
                    cell.setBorderWidthBottom(0.5f);
                    cell.setBorderColorBottom(new Color(220, 220, 220));
                    cell.setPaddingBottom(3f);
                    cell.setPaddingTop(2f);
                    if ("number".equals(res.columns().get(c).type())) cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
                    table.addCell(cell);
                }
            }

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to build PDF report", ex);
        }
    }
}
