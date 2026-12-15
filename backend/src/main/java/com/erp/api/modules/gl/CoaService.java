package com.erp.api.modules.gl;

import com.erp.api.shared.DomainException;
import jakarta.persistence.Column;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Table;
import jakarta.persistence.metamodel.EntityType;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.lang.reflect.Field;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class CoaService {
    private final ChartOfAccountsRepository coas;
    private final CoaSegmentRepository segmentsRepo;
    private final SegmentValueRepository valuesRepo;
    private final CodeCombinationRepository combosRepo;
    private final EntityManager em;
    private volatile List<String[]> refColumns;

    public CoaService(
            ChartOfAccountsRepository coas,
            CoaSegmentRepository segmentsRepo,
            SegmentValueRepository valuesRepo,
            CodeCombinationRepository combosRepo,
            EntityManager em
    ) {
        this.coas = coas;
        this.segmentsRepo = segmentsRepo;
        this.valuesRepo = valuesRepo;
        this.combosRepo = combosRepo;
        this.em = em;
    }

    public record ValidatedAccount(String code, List<String> segments, AccountType type) {}

    public CodeCombination getOrCreateCombination(long coaId, String code) {
        ChartOfAccounts coa = coas.findById(coaId).orElseThrow(() -> new DomainException("Chart of accounts not found."));
        String raw = code == null ? "" : code.trim();
        String[] parts = raw.split(Pattern.quote(coa.getDelimiter()), -1);
        return getOrCreateCombination(coaId, Arrays.asList(parts));
    }

    public CodeCombination getOrCreateCombination(long coaId, List<String> segments) {
        ValidatedAccount val = validate(coaId, segments);
        Optional<CodeCombination> existing = combosRepo.findByCoaIdAndCode(coaId, val.code());
        if (existing.isPresent()) return existing.get();

        CodeCombination cc = new CodeCombination();
        cc.setCoaId(coaId);
        cc.setCode(val.code());
        cc.setSegments(new ArrayList<>(val.segments()));
        cc.setAccountType(val.type());
        try {
            return combosRepo.saveAndFlush(cc);
        } catch (DataIntegrityViolationException ex) {
            return combosRepo.findByCoaIdAndCode(coaId, val.code()).orElseThrow(() -> ex);
        }
    }

    public ValidatedAccount validate(long coaId, List<String> segments) {
        ChartOfAccounts coa = coas.findById(coaId).orElseThrow(() -> new DomainException("Chart of accounts not found."));
        List<CoaSegment> defs = segmentsRepo.findByCoaIdOrderBySegmentNumAsc(coaId);
        if (defs.isEmpty()) throw new DomainException("Chart of accounts has no segments defined.");
        if (segments.size() != defs.size()) {
            String names = String.join(coa.getDelimiter(), defs.stream().map(CoaSegment::getName).toList());
            throw new DomainException("Account code needs " + defs.size() + " segments (" + names + ") but " + segments.size() + " were given.");
        }

        List<Long> segIds = defs.stream().map(CoaSegment::getId).toList();
        List<String> wanted = segments.stream().map(s -> s == null ? "" : s.trim()).toList();
        List<SegmentValue> found = valuesRepo.findBySegmentIdInAndValueIn(segIds, wanted);
        AccountType type = null;

        for (int i = 0; i < defs.size(); i++) {
            CoaSegment seg = defs.get(i);
            String w = wanted.get(i);
            SegmentValue v = found.stream()
                    .filter(x -> x.getSegmentId() == seg.getId() && x.getValue().equals(w))
                    .findFirst()
                    .orElseThrow(() -> new DomainException("Segment " + seg.getSegmentNum() + " (" + seg.getName() + "): value '" + w + "' does not exist."));
            if (!v.isActive()) {
                throw new DomainException("Segment " + seg.getSegmentNum() + " (" + seg.getName() + "): value '" + w + "' is inactive.");
            }
            if (v.isSummary()) {
                throw new DomainException("Segment " + seg.getSegmentNum() + " (" + seg.getName() + "): value '" + w + "' is a summary value and cannot be used in an account.");
            }
            if (seg.getQualifier() == SegmentQualifier.NaturalAccount) {
                type = v.getAccountType();
            }
        }
        if (type == null) {
            throw new DomainException("Chart of accounts needs a NaturalAccount segment whose values have an account type.");
        }
        return new ValidatedAccount(String.join(coa.getDelimiter(), wanted), wanted, type);
    }

    public boolean inUse(long ccid) {
        List<String[]> refs = getRefColumns();
        for (String[] pair : refs) {
            List<?> hit = em.createNativeQuery("SELECT 1 FROM " + pair[0] + " WHERE " + pair[1] + " = :id")
                    .setParameter("id", ccid)
                    .setMaxResults(1)
                    .getResultList();
            if (!hit.isEmpty()) return true;
        }
        return false;
    }

    public List<Long> descendantValueIds(long valueId) {
        SegmentValue root = valuesRepo.findById(valueId).orElse(null);
        if (root == null) return List.of();
        List<SegmentValue> all = valuesRepo.findBySegmentIdOrderByValueAsc(root.getSegmentId());
        Map<Long, List<Long>> byParent = new HashMap<>();
        for (SegmentValue v : all) {
            if (v.getParentId() != null) {
                byParent.computeIfAbsent(v.getParentId(), k -> new ArrayList<>()).add(v.getId());
            }
        }
        List<Long> out = new ArrayList<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        queue.add(valueId);
        seen.add(valueId);
        while (!queue.isEmpty()) {
            long cur = queue.poll();
            out.add(cur);
            for (long child : byParent.getOrDefault(cur, List.of())) {
                if (seen.add(child)) queue.add(child);
            }
        }
        return out;
    }

    private List<String[]> getRefColumns() {
        List<String[]> cached = refColumns;
        if (cached != null) return cached;
        List<String[]> list = new ArrayList<>();
        Set<String> dedup = new HashSet<>();
        for (EntityType<?> et : em.getMetamodel().getEntities()) {
            Class<?> cls = et.getJavaType();
            if (cls == null || cls == CodeCombination.class) continue;
            Table tbl = cls.getAnnotation(Table.class);
            if (tbl == null || tbl.name().isBlank()) continue;
            String tableName = tbl.name();
            for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    Class<?> ft = f.getType();
                    if (ft != long.class && ft != Long.class) continue;
                    String fname = f.getName();
                    if (fname.contains("BankAccount") || fname.contains("bankAccount")) continue;
                    if (!fname.endsWith("AccountId") && !fname.equals("codeCombinationId")
                            && !fname.equals("fromCodeCombinationId") && !fname.equals("toCodeCombinationId")) continue;
                    Column col = f.getAnnotation(Column.class);
                    String colName = (col != null && !col.name().isBlank()) ? col.name() : toSnakeCase(fname);
                    String key = tableName + "." + colName;
                    if (dedup.add(key)) list.add(new String[]{tableName, colName});
                }
            }
        }
        refColumns = list;
        return list;
    }

    private static String toSnakeCase(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) sb.append('_');
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
