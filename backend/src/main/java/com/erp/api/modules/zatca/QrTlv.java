package com.erp.api.modules.zatca;

import com.erp.api.shared.DomainException;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class QrTlv {
    private QrTlv() {}

    public record TagItem(int tag, byte[] value) {}

    public static String encode(List<TagItem> items) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (TagItem item : items) {
            byte[] v = item.value();
            if (v.length > 255) {
                throw new DomainException("QR tag " + item.tag() + " is longer than 255 bytes (seller name too long?).");
            }
            out.write((byte) item.tag());
            out.write((byte) v.length);
            out.writeBytes(v);
        }
        return Base64.getEncoder().encodeToString(out.toByteArray());
    }

    public static Map<Integer, byte[]> decode(String base64) {
        byte[] b = Base64.getDecoder().decode(base64);
        Map<Integer, byte[]> map = new LinkedHashMap<>();
        int i = 0;
        while (i < b.length) {
            int tag = b[i] & 0xFF;
            int len = b[i + 1] & 0xFF;
            map.put(tag, Arrays.copyOfRange(b, i + 2, i + 2 + len));
            i += 2 + len;
        }
        return map;
    }

    public static String build(
            String sellerName,
            String vat,
            String timestamp,
            String total,
            String vatTotal,
            String invoiceHashB64,
            byte[] signature,
            byte[] publicKeyDer,
            byte[] certificateSignature
    ) {
        List<TagItem> items = new ArrayList<>();
        items.add(new TagItem(1, sellerName.getBytes(StandardCharsets.UTF_8)));
        items.add(new TagItem(2, vat.getBytes(StandardCharsets.UTF_8)));
        items.add(new TagItem(3, timestamp.getBytes(StandardCharsets.UTF_8)));
        items.add(new TagItem(4, total.getBytes(StandardCharsets.UTF_8)));
        items.add(new TagItem(5, vatTotal.getBytes(StandardCharsets.UTF_8)));
        items.add(new TagItem(6, invoiceHashB64.getBytes(StandardCharsets.UTF_8)));
        items.add(new TagItem(7, signature));
        items.add(new TagItem(8, publicKeyDer));
        if (certificateSignature != null) {
            items.add(new TagItem(9, certificateSignature));
        }
        return encode(items);
    }
}
