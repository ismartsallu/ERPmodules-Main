package com.erp.api.modules.po;

import com.erp.api.modules.inv.ItemType;
import com.erp.api.shared.DomainException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

public final class PoRules {
    private PoRules() {}

    public static final String DOC_TYPE = "PURCHASE_ORDER";
    public static final String ENC_DOC_TYPE = "PO";
    public static final String STANDARD_VAT = "VAT15";

    private static final List<String> HEADER_FIELDS = List.of(
            "supplierId", "supplierSiteId", "currency", "rate", "paymentTermId",
            "description", "terms", "subtotal", "taxTotal", "total", "amountLimit", "agreementEndDate"
    );

    public record RoutingDefault(ReceiptRouting routing, BigDecimal tolerance, ToleranceAction action) {}
    public record FieldChange(String field, Object from, Object to) {}
    public record LineChange(int lineNumber, String change, List<FieldChange> fields) {}
    public record PoDiff(int from, int to, List<FieldChange> header, List<LineChange> lines) {}

    public static BigDecimal round2(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal functional(BigDecimal quantity, BigDecimal unitPrice, BigDecimal rate) {
        return round2(quantity.multiply(unitPrice).multiply(rate));
    }

    public static RoutingDefault defaults(ItemType type) {
        return new RoutingDefault(
                type == ItemType.Inventory ? ReceiptRouting.Standard : ReceiptRouting.Direct,
                BigDecimal.valueOf(5),
                ToleranceAction.Warning
        );
    }

    public static String releaseNumber(String blanketNumber, int n) {
        return blanketNumber + "-" + n;
    }

    public static PoDiff diff(int from, String fromJson, int to, String toJson, ObjectMapper om) {
        try {
            JsonNode a = om.readTree(fromJson);
            JsonNode b = om.readTree(toJson);
            List<FieldChange> header = new ArrayList<>();
            JsonNode pa = a.path("po");
            JsonNode pb = b.path("po");
            for (String f : HEADER_FIELDS) {
                addIfChanged(header, f, pa.get(f), pb.get(f), om);
            }

            Map<Integer, JsonNode> la = indexLines(a.path("lines"));
            Map<Integer, JsonNode> lb = indexLines(b.path("lines"));
            Set<Integer> nums = new TreeSet<>();
            nums.addAll(la.keySet());
            nums.addAll(lb.keySet());
            List<LineChange> lines = new ArrayList<>();
            for (int n : nums) {
                JsonNode x = la.get(n);
                JsonNode y = lb.get(n);
                if (x == null) { lines.add(new LineChange(n, "added", List.of())); continue; }
                if (y == null) { lines.add(new LineChange(n, "removed", List.of())); continue; }
                Set<String> keys = new LinkedHashSet<>();
                x.fieldNames().forEachRemaining(keys::add);
                y.fieldNames().forEachRemaining(keys::add);
                List<FieldChange> changes = new ArrayList<>();
                for (String k : keys) {
                    addIfChanged(changes, k, x.get(k), y.get(k), om);
                }
                if (!changes.isEmpty()) lines.add(new LineChange(n, "changed", changes));
            }
            return new PoDiff(from, to, header, lines);
        } catch (Exception ex) {
            throw new DomainException("Invalid revision snapshot: " + ex.getMessage());
        }
    }

    private static Map<Integer, JsonNode> indexLines(JsonNode arr) {
        Map<Integer, JsonNode> map = new LinkedHashMap<>();
        if (arr != null && arr.isArray()) {
            for (JsonNode l : arr) {
                if (l.hasNonNull("lineNumber")) map.put(l.get("lineNumber").asInt(), l);
            }
        }
        return map;
    }

    private static void addIfChanged(List<FieldChange> list, String field, JsonNode x, JsonNode y, ObjectMapper om) {
        String sx = x == null ? null : x.toString();
        String sy = y == null ? null : y.toString();
        if (!Objects.equals(sx, sy)) {
            Object ox = x == null ? null : om.convertValue(x, Object.class);
            Object oy = y == null ? null : om.convertValue(y, Object.class);
            list.add(new FieldChange(field, ox, oy));
        }
    }
}
