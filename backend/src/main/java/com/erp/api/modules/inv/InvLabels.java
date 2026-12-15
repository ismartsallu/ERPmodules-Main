package com.erp.api.modules.inv;

import com.erp.api.shared.DomainException;
import com.lowagie.text.Document;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

public final class InvLabels {
    private InvLabels() {}

    public record LabelLine(String code, String description, String barcode) {}

    public static final class Code128 {
        private static final int START_B = 104, STOP = 106;
        private static final String START_B_WIDTHS = "211214", STOP_WIDTHS = "2331112";
        private static final String[] DATA_WIDTHS = {
                "212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312", "132212", "221213",
                "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211", "221132",
                "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
                "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313",
                "231113", "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331",
                "231131", "213113", "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111",
                "314111", "221411", "431111", "111224", "111422", "121124", "121421", "141122", "141221", "112214",
                "112412", "122114", "122411", "142112", "142211", "241211", "221114", "413111", "241112", "134111",
                "111242", "121142", "121241", "114212", "124112", "124211", "411212", "421112", "421211", "212141",
                "214121", "412121", "111143", "111341", "131141", "114113", "114311", "411113", "411311", "113141",
                "114131", "311141", "411131"
        };

        private Code128() {}

        public static void ensureEncodable(String data) {
            if (data == null || data.isEmpty() || data.chars().anyMatch(c -> c < 32 || c > 126)) {
                throw new DomainException("'" + data + "' cannot be encoded as Code 128 (printable ASCII only).");
            }
        }

        public static int checksum(String data) {
            ensureEncodable(data);
            int sum = START_B;
            for (int i = 0; i < data.length(); i++) sum += (data.charAt(i) - 32) * (i + 1);
            return sum % 103;
        }

        public static int[] symbols(String data) {
            ensureEncodable(data);
            int[] values = new int[data.length() + 3];
            values[0] = START_B;
            for (int i = 0; i < data.length(); i++) values[i + 1] = data.charAt(i) - 32;
            values[values.length - 2] = checksum(data);
            values[values.length - 1] = STOP;
            return values;
        }

        public static List<Integer> elements(String data) {
            List<Integer> res = new ArrayList<>();
            for (int v : symbols(data)) {
                String w = v == START_B ? START_B_WIDTHS : v == STOP ? STOP_WIDTHS : DATA_WIDTHS[v];
                for (int i = 0; i < w.length(); i++) res.add(w.charAt(i) - '0');
            }
            return res;
        }
    }

    public static String zpl(List<LabelLine> labels, int copies) {
        StringBuilder sb = new StringBuilder();
        for (LabelLine l : labels) {
            int modules = Code128.elements(l.barcode()).stream().mapToInt(Integer::intValue).sum();
            int moduleDots = Math.clamp(380 / modules, 1, 3);
            sb.append("^XA\n^PW400\n^LL200\n^LH0,0\n")
                    .append("^FO10,8^A0N,20,20^FH^FD").append(zplText(trunc(l.description(), 32))).append("^FS\n")
                    .append("^BY").append(moduleDots).append(",3,100\n")
                    .append("^FO10,36^BCN,100,N,N,N^FH^FD").append(zplText(l.barcode())).append("^FS\n")
                    .append("^FO10,150^A0N,22,22^FH^FD").append(zplText(l.code())).append("^FS\n")
                    .append("^PQ").append(copies).append("\n^XZ\n");
        }
        return sb.toString();
    }

    public static byte[] pdf(List<LabelLine> labels, int copies) {
        final float mm = 72f / 25.4f;
        Rectangle pageSize = new Rectangle(50f * mm, 25f * mm);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(pageSize, 1.5f * mm, 1.5f * mm, 1.5f * mm, 1.5f * mm);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            doc.open();
            BaseFont font = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
            BaseFont bold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
            boolean firstPage = true;
            for (LabelLine l : labels) {
                for (int c = 0; c < copies; c++) {
                    if (!firstPage) doc.newPage();
                    firstPage = false;
                    PdfContentByte cb = writer.getDirectContent();
                    cb.beginText();
                    cb.setFontAndSize(bold, 6f);
                    cb.showTextAligned(PdfContentByte.ALIGN_LEFT, trunc(l.description(), 40), 1.5f * mm, 21f * mm, 0);
                    cb.endText();

                    List<Integer> els = Code128.elements(l.barcode());
                    int sumMod = els.stream().mapToInt(Integer::intValue).sum();
                    float modMm = Math.min(0.3f, 46f / sumMod);
                    float x = 1.5f * mm;
                    cb.setColorFill(Color.BLACK);
                    for (int i = 0; i < els.size(); i++) {
                        float w = els.get(i) * modMm * mm;
                        if (i % 2 == 0) {
                            cb.rectangle(x, 6.5f * mm, w, 12f * mm);
                            cb.fill();
                        }
                        x += w;
                    }

                    cb.beginText();
                    cb.setFontAndSize(font, 7f);
                    cb.showTextAligned(PdfContentByte.ALIGN_CENTER, l.code(), 25f * mm, 2.5f * mm, 0);
                    cb.endText();
                }
            }
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed generating label PDF", e);
        }
    }

    private static String zplText(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '_') sb.append("_5F");
            else if (c == '^') sb.append("_5E");
            else if (c == '~') sb.append("_7E");
            else if (c > 126 || c < 32) sb.append('?');
            else sb.append(c);
        }
        return sb.toString();
    }

    private static String trunc(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
