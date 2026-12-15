package com.erp.api.modules.gl;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.Perm;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.ForbiddenException;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api/gl")
public class GlCoaController {
    private final ChartOfAccountsRepository coas;
    private final CoaSegmentRepository segmentsRepo;
    private final SegmentValueRepository valuesRepo;
    private final CodeCombinationRepository combosRepo;
    private final CoaService coaService;
    private final CoaSheet coaSheet;
    private final AccessService access;

    public GlCoaController(
            ChartOfAccountsRepository coas,
            CoaSegmentRepository segmentsRepo,
            SegmentValueRepository valuesRepo,
            CodeCombinationRepository combosRepo,
            CoaService coaService,
            CoaSheet coaSheet,
            AccessService access
    ) {
        this.coas = coas;
        this.segmentsRepo = segmentsRepo;
        this.valuesRepo = valuesRepo;
        this.combosRepo = combosRepo;
        this.coaService = coaService;
        this.coaSheet = coaSheet;
        this.access = access;
    }

    public record CoaInput(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 100) String name, @Size(max = 1) String delimiter) {}
    public record CoaSegmentInput(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 100) String name, @NotNull SegmentQualifier qualifier, @Min(1) @Max(30) Integer maxLength) {}
    public record SegmentValueInput(@NotBlank @Size(max = 30) String value, @NotBlank @Size(max = 150) String description, Long parentId, boolean isSummary, AccountType accountType, Boolean allowBudgeting, Boolean isActive) {}
    public record CombinationInput(long coaId, @NotBlank String code) {}
    public record CombinationFlagsInput(boolean allowPosting, boolean allowBudgeting, boolean isEnabled) {}
    public record CombinationCodeInput(@NotBlank String code) {}

    public record SegmentRefDto(long id, String name) {}
    public record AccountStructureDto(long coaId, String delimiter, List<SegmentRefDto> segments) {}

    private void need(String... perms) {
        for (String p : perms) {
            if (access.can(p)) return;
        }
        throw new ForbiddenException();
    }

    @GetMapping("/coas")
    public List<ChartOfAccounts> listCoas() {
        need(GlPerm.VIEW, Perm.ORG_VIEW, GlPerm.COA_MANAGE);
        return coas.findAllByOrderByCodeAsc();
    }

    @PostMapping("/coas")
    @RequirePermission(GlPerm.COA_MANAGE)
    public ResponseEntity<ChartOfAccounts> createCoa(@Valid @RequestBody CoaInput i) {
        ChartOfAccounts c = new ChartOfAccounts();
        c.setCode(i.code().toUpperCase(Locale.ROOT));
        c.setName(i.name());
        c.setDelimiter(i.delimiter() == null || i.delimiter().isEmpty() ? "." : i.delimiter());
        coas.save(c);
        return ResponseEntity.created(URI.create("/api/gl/coas/" + c.getId())).body(c);
    }

    @PutMapping("/coas/{id}")
    @RequirePermission(GlPerm.COA_MANAGE)
    public ChartOfAccounts updateCoa(@PathVariable long id, @Valid @RequestBody CoaInput i) {
        ChartOfAccounts c = coas.findById(id).orElseThrow(NotFoundException::new);
        String delim = i.delimiter() == null || i.delimiter().isEmpty() ? "." : i.delimiter();
        if (!c.getDelimiter().equals(delim)) {
            if (c.isFrozen()) throw new DomainException("The structure is frozen; the delimiter cannot change.");
            if (combosRepo.existsByCoaId(id)) throw new DomainException("Delimiter is locked once account combinations exist.");
        }
        c.setName(i.name());
        c.setDelimiter(delim);
        return coas.save(c);
    }

    @PostMapping("/coas/{id}/freeze")
    @RequirePermission(GlPerm.COA_MANAGE)
    public ChartOfAccounts freezeCoa(@PathVariable long id) {
        ChartOfAccounts c = coas.findById(id).orElseThrow(NotFoundException::new);
        if (!segmentsRepo.existsByCoaIdAndQualifier(id, SegmentQualifier.NaturalAccount)) {
            throw new DomainException("Add a segment with the Natural account qualifier before freezing.");
        }
        c.setFrozen(true);
        return coas.save(c);
    }

    @PostMapping("/coas/standard")
    @RequirePermission(GlPerm.COA_MANAGE)
    @Transactional
    public ResponseEntity<ChartOfAccounts> createStandardCoa(@Valid @RequestBody CoaInput i) {
        ChartOfAccounts coa = new ChartOfAccounts();
        coa.setCode(i.code().toUpperCase(Locale.ROOT));
        coa.setName(i.name());
        coa.setDelimiter(i.delimiter() == null || i.delimiter().isEmpty() ? "." : i.delimiter());
        coas.save(coa);

        record SegDef(String code, String name, SegmentQualifier q, int len) {}
        List<SegDef> defs = List.of(
                new SegDef("COMPANY", "Company", SegmentQualifier.Balancing, 2),
                new SegDef("COSTCENTRE", "Cost Centre", SegmentQualifier.CostCenter, 3),
                new SegDef("ACCOUNT", "Account", SegmentQualifier.NaturalAccount, 5),
                new SegDef("SUBACCOUNT", "Sub-Account", SegmentQualifier.None, 3),
                new SegDef("PROJECT", "Project", SegmentQualifier.Project, 4),
                new SegDef("INTERCOMPANY", "Intercompany", SegmentQualifier.Intercompany, 2)
        );
        List<CoaSegment> segs = new ArrayList<>();
        for (int n = 0; n < defs.size(); n++) {
            SegDef d = defs.get(n);
            CoaSegment s = new CoaSegment();
            s.setCoaId(coa.getId());
            s.setSegmentNum(n + 1);
            s.setCode(d.code());
            s.setName(d.name());
            s.setQualifier(d.q());
            s.setMaxLength(d.len());
            segmentsRepo.save(s);
            segs.add(s);
        }

        addVal(segs.get(0), "01", "Main Company", null, null);
        addVal(segs.get(1), "000", "No Cost Centre", null, null);
        addVal(segs.get(1), "100", "Head Office", null, null);
        addVal(segs.get(3), "000", "No Sub-Account", null, null);
        addVal(segs.get(4), "0000", "No Project", null, null);
        addVal(segs.get(5), "00", "No Intercompany", null, null);

        addAcctGroup(segs.get(2), "1000", "Assets", AccountType.Asset, List.of(
                new String[]{"11010", "Cash"}, new String[]{"11020", "Bank"},
                new String[]{"12010", "Accounts Receivable"}, new String[]{"13010", "Inventory"}, new String[]{"14010", "Asset Clearing"}));
        addAcctGroup(segs.get(2), "2000", "Liabilities", AccountType.Liability, List.of(
                new String[]{"21010", "Accounts Payable"}, new String[]{"21020", "AP Accrual"},
                new String[]{"22010", "VAT Payable"}, new String[]{"22020", "WHT Payable"}));
        addAcctGroup(segs.get(2), "3000", "Equity", AccountType.Equity, List.<String[]>of(new String[]{"31010", "Retained Earnings"}));
        addAcctGroup(segs.get(2), "4000", "Revenue", AccountType.Revenue, List.<String[]>of(new String[]{"41010", "Sales"}));
        addAcctGroup(segs.get(2), "5000", "Expenses", AccountType.Expense, List.of(
                new String[]{"51010", "COGS"}, new String[]{"52010", "Salaries"}, new String[]{"53010", "Inventory Variance"}));

        return ResponseEntity.created(URI.create("/api/gl/coas/" + coa.getId())).body(coa);
    }

    private void addAcctGroup(CoaSegment seg, String val, String desc, AccountType type, List<String[]> kids) {
        SegmentValue p = new SegmentValue();
        p.setSegmentId(seg.getId());
        p.setValue(val);
        p.setDescription(desc);
        p.setSummary(true);
        p.setAccountType(type);
        valuesRepo.save(p);
        for (String[] k : kids) addVal(seg, k[0], k[1], p.getId(), type);
    }

    private void addVal(CoaSegment seg, String v, String desc, Long parentId, AccountType type) {
        SegmentValue sv = new SegmentValue();
        sv.setSegmentId(seg.getId());
        sv.setValue(v);
        sv.setDescription(desc);
        sv.setParentId(parentId);
        sv.setAccountType(type);
        valuesRepo.save(sv);
    }

    @GetMapping("/account-structure")
    public AccountStructureDto accountStructure(@RequestParam(required = false) Long coaId) {
        ChartOfAccounts coa = coas.findAllByOrderByCodeAsc().stream()
                .sorted(Comparator.comparing(ChartOfAccounts::getId))
                .filter(c -> coaId == null || c.getId() == coaId)
                .findFirst()
                .orElseThrow(NotFoundException::new);
        List<SegmentRefDto> segs = segmentsRepo.findByCoaIdOrderBySegmentNumAsc(coa.getId()).stream()
                .map(s -> new SegmentRefDto(s.getId(), s.getName()))
                .toList();
        return new AccountStructureDto(coa.getId(), coa.getDelimiter(), segs);
    }

    @GetMapping("/coas/{id}/segments")
    public List<CoaSegment> listSegments(@PathVariable long id) {
        return segmentsRepo.findByCoaIdOrderBySegmentNumAsc(id);
    }

    @PostMapping("/coas/{id}/segments")
    @RequirePermission(GlPerm.COA_MANAGE)
    public ResponseEntity<CoaSegment> addSegment(@PathVariable long id, @Valid @RequestBody CoaSegmentInput i) {
        ensureStructureOpen(id, i, null);
        int maxNum = segmentsRepo.findByCoaIdOrderBySegmentNumAsc(id).stream()
                .mapToInt(CoaSegment::getSegmentNum).max().orElse(0);
        CoaSegment s = new CoaSegment();
        s.setCoaId(id);
        s.setSegmentNum(maxNum + 1);
        applySegment(s, i);
        segmentsRepo.save(s);
        return ResponseEntity.created(URI.create("/api/gl/coas/" + id + "/segments/" + s.getId())).body(s);
    }

    @PutMapping("/coas/{id}/segments/{segId}")
    @RequirePermission(GlPerm.COA_MANAGE)
    public CoaSegment updateSegment(@PathVariable long id, @PathVariable long segId, @Valid @RequestBody CoaSegmentInput i) {
        CoaSegment s = segmentsRepo.findById(segId).filter(x -> x.getCoaId() == id).orElseThrow(NotFoundException::new);
        ensureStructureOpen(id, i, segId);
        applySegment(s, i);
        return segmentsRepo.save(s);
    }

    @GetMapping("/segments/{id}/values")
    public List<SegmentValue> listSegmentValues(@PathVariable long id, @RequestParam(required = false) String q) {
        List<SegmentValue> all = valuesRepo.findBySegmentIdOrderByValueAsc(id);
        if (q == null || q.isBlank()) return all;
        String needle = q.trim().toLowerCase(Locale.ROOT);
        return all.stream()
                .filter(v -> v.getValue().toLowerCase(Locale.ROOT).contains(needle)
                        || v.getDescription().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
    }

    @PostMapping("/segments/{id}/values")
    @RequirePermission(GlPerm.COA_MANAGE)
    public ResponseEntity<SegmentValue> createSegmentValue(@PathVariable long id, @Valid @RequestBody SegmentValueInput i) {
        CoaSegment seg = segmentsRepo.findById(id).orElseThrow(() -> new DomainException("Segment not found."));
        SegmentValue v = new SegmentValue();
        v.setSegmentId(id);
        v.setValue(i.value().trim());
        applyValue(valuesRepo, seg, v, i.description(), i.parentId(), i.isSummary(), i.accountType(),
                i.allowBudgeting() == null || i.allowBudgeting(), i.isActive() == null || i.isActive());
        valuesRepo.save(v);
        return ResponseEntity.created(URI.create("/api/gl/segment-values/" + v.getId())).body(v);
    }

    @PutMapping("/segment-values/{id}")
    @RequirePermission(GlPerm.COA_MANAGE)
    public SegmentValue updateSegmentValue(@PathVariable long id, @Valid @RequestBody SegmentValueInput i) {
        SegmentValue v = valuesRepo.findById(id).orElseThrow(NotFoundException::new);
        CoaSegment seg = segmentsRepo.findById(v.getSegmentId()).orElseThrow(NotFoundException::new);
        if (i.isSummary() && !v.isSummary() && segmentValueInUse(combosRepo, seg, v)) {
            throw new DomainException("Value '" + v.getValue() + "' is used in account combinations and cannot become a summary value.");
        }
        if (!i.isSummary() && valuesRepo.existsByParentId(id)) {
            throw new DomainException("Value '" + v.getValue() + "' has child values and must stay a summary value.");
        }
        applyValue(valuesRepo, seg, v, i.description(), i.parentId(), i.isSummary(), i.accountType(),
                i.allowBudgeting() == null || i.allowBudgeting(), i.isActive() == null || i.isActive());
        return valuesRepo.save(v);
    }

    @GetMapping("/combinations")
    public List<CodeCombination> searchCombinations(
            @RequestParam(required = false) Long coaId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String ids
    ) {
        List<CodeCombination> rows = coaId != null
                ? combosRepo.findByCoaIdOrderByCodeAsc(coaId)
                : combosRepo.findAll().stream().sorted(Comparator.comparing(CodeCombination::getCode)).toList();

        if (ids != null && !ids.isBlank()) {
            Set<Long> set = new HashSet<>();
            for (String p : ids.split(",")) {
                if (set.size() >= 200) break;
                try {
                    long parsed = Long.parseLong(p.trim());
                    if (parsed > 0) set.add(parsed);
                } catch (NumberFormatException ignored) {}
            }
            rows = rows.stream().filter(c -> set.contains(c.getId())).toList();
        }
        if (q != null && !q.isBlank()) {
            String needle = q.trim().toLowerCase(Locale.ROOT);
            rows = rows.stream().filter(c -> c.getCode().toLowerCase(Locale.ROOT).contains(needle)).toList();
        }
        return rows.stream().limit(200).toList();
    }

    @PostMapping("/combinations")
    public CodeCombination getOrCreateCombination(@Valid @RequestBody CombinationInput i) {
        need(GlPerm.COA_MANAGE, GlPerm.JOURNAL_ENTER);
        return coaService.getOrCreateCombination(i.coaId(), i.code());
    }

    @PutMapping("/combinations/{id}")
    @RequirePermission(GlPerm.COA_MANAGE)
    public CodeCombination updateFlags(@PathVariable long id, @Valid @RequestBody CombinationFlagsInput i) {
        CodeCombination c = combosRepo.findById(id).orElseThrow(NotFoundException::new);
        c.setAllowPosting(i.allowPosting());
        c.setAllowBudgeting(i.allowBudgeting());
        c.setEnabled(i.isEnabled());
        return combosRepo.save(c);
    }

    @PutMapping("/combinations/{id}/code")
    @RequirePermission(GlPerm.COA_MANAGE)
    public CodeCombination renameCombination(@PathVariable long id, @Valid @RequestBody CombinationCodeInput i) {
        CodeCombination c = combosRepo.findById(id).orElseThrow(NotFoundException::new);
        if (coaService.inUse(id)) {
            throw new DomainException("Account " + c.getCode() + " is already used; it can only be disabled.");
        }
        ChartOfAccounts coa = coas.findById(c.getCoaId()).orElseThrow(NotFoundException::new);
        CoaService.ValidatedAccount val = coaService.validate(c.getCoaId(),
                Arrays.asList(i.code().trim().split(java.util.regex.Pattern.quote(coa.getDelimiter()), -1)));
        combosRepo.findByCoaIdAndCode(c.getCoaId(), val.code())
                .filter(x -> x.getId() != id)
                .ifPresent(x -> { throw new DomainException("Account " + val.code() + " already exists."); });
        c.setCode(val.code());
        c.setSegments(new ArrayList<>(val.segments()));
        c.setAccountType(val.type());
        return combosRepo.save(c);
    }

    @DeleteMapping("/combinations/{id}")
    @RequirePermission(GlPerm.COA_MANAGE)
    public ResponseEntity<Void> deleteCombination(@PathVariable long id) {
        CodeCombination c = combosRepo.findById(id).orElseThrow(NotFoundException::new);
        if (coaService.inUse(id)) {
            throw new DomainException("Account " + c.getCode() + " is already used; it can only be disabled.");
        }
        combosRepo.delete(c);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/combinations/{id}/in-use")
    @RequirePermission(GlPerm.COA_MANAGE)
    public Map<String, Boolean> checkInUse(@PathVariable long id) {
        return Map.of("inUse", coaService.inUse(id));
    }

    @GetMapping("/coas/{id}/export")
    @RequirePermission(GlPerm.COA_MANAGE)
    public ResponseEntity<byte[]> exportSheet(@PathVariable long id) {
        return coaSheet.exportSheet(id);
    }

    @PostMapping("/coas/{id}/import")
    @RequirePermission(GlPerm.COA_MANAGE)
    public ResponseEntity<?> importSheet(@PathVariable long id, @RequestParam("file") MultipartFile file) {
        return coaSheet.importSheet(id, file);
    }

    private void ensureStructureOpen(long coaId, CoaSegmentInput i, Long selfId) {
        if (coas.findById(coaId).map(ChartOfAccounts::isFrozen).orElse(false)) {
            throw new DomainException("The segment structure is frozen and cannot be changed.");
        }
        if (combosRepo.existsByCoaId(coaId)) {
            throw new DomainException("Segment structure is locked once account combinations exist.");
        }
        if (i.qualifier() != SegmentQualifier.None) {
            boolean dup = segmentsRepo.findByCoaIdOrderBySegmentNumAsc(coaId).stream()
                    .anyMatch(s -> !Objects.equals(s.getId(), selfId) && s.getQualifier() == i.qualifier());
            if (dup) throw new DomainException("Another segment already has the " + i.qualifier() + " qualifier.");
        }
    }

    private static void applySegment(CoaSegment s, CoaSegmentInput i) {
        s.setCode(i.code().toUpperCase(Locale.ROOT));
        s.setName(i.name());
        s.setQualifier(i.qualifier());
        s.setMaxLength(i.maxLength() != null ? i.maxLength() : 10);
    }

    static boolean segmentValueInUse(CodeCombinationRepository combosRepo, CoaSegment seg, SegmentValue v) {
        int idx = seg.getSegmentNum() - 1;
        return combosRepo.findByCoaIdOrderByCodeAsc(seg.getCoaId()).stream()
                .anyMatch(c -> c.getSegments().size() > idx && c.getSegments().get(idx).equals(v.getValue()));
    }

    static void applyValue(
            SegmentValueRepository valuesRepo,
            CoaSegment seg,
            SegmentValue v,
            String description,
            Long parentId,
            boolean isSummary,
            AccountType accountType,
            boolean allowBudgeting,
            boolean isActive
    ) {
        if (v.getValue().length() > seg.getMaxLength()) {
            throw new DomainException("Value '" + v.getValue() + "' is longer than the " + seg.getName() + " segment length (" + seg.getMaxLength() + ").");
        }
        boolean natural = seg.getQualifier() == SegmentQualifier.NaturalAccount;
        if (natural && !isSummary && accountType == null) {
            throw new DomainException("Account type is required for natural account values.");
        }
        if (!natural && accountType != null) {
            throw new DomainException("Account type applies to the natural account segment only.");
        }
        if (parentId != null) {
            SegmentValue p = valuesRepo.findById(parentId).orElse(null);
            if (p == null || p.getSegmentId() != seg.getId()) {
                throw new DomainException("Parent must be a value of the same segment.");
            }
            if (!p.isSummary()) {
                throw new DomainException("Parent '" + p.getValue() + "' is not a summary value.");
            }
            Long cur = parentId;
            while (cur != null) {
                if (v.getId() != 0 && Objects.equals(cur, v.getId())) {
                    throw new DomainException("A value cannot be placed under itself or one of its descendants.");
                }
                cur = valuesRepo.findById(cur).map(SegmentValue::getParentId).orElse(null);
            }
        }
        v.setDescription(description);
        v.setParentId(parentId);
        v.setSummary(isSummary);
        v.setAccountType(accountType);
        v.setAllowBudgeting(allowBudgeting);
        v.setActive(isActive);
    }
}
