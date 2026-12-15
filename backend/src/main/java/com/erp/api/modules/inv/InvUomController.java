package com.erp.api.modules.inv;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api/inv")
public class InvUomController {
    private final UomClassRepository classRepo;
    private final UomRepository uomRepo;
    private final UomConversionRepository convRepo;
    private final ItemRepository itemRepo;
    private final UomService uomService;

    public InvUomController(UomClassRepository classRepo, UomRepository uomRepo,
                            UomConversionRepository convRepo, ItemRepository itemRepo, UomService uomService) {
        this.classRepo = classRepo;
        this.uomRepo = uomRepo;
        this.convRepo = convRepo;
        this.itemRepo = itemRepo;
        this.uomService = uomService;
    }

    public record UomClassInput(@NotBlank @Size(max = 20) String code,
                                @NotBlank @Size(max = 100) String name,
                                @NotBlank @Size(max = 10) String baseUomCode) {}

    public record UomInput(@NotBlank @Size(max = 10) String code,
                           @NotBlank @Size(max = 100) String name,
                           long classId,
                           @NotNull @DecimalMin("0.0000000001") BigDecimal rateToBase,
                           Boolean isActive) {
        boolean effectiveActive() { return isActive == null || isActive; }
    }

    public record UomConversionInput(Long itemId, long fromUomId, long toUomId,
                                     @NotNull @DecimalMin("0.0000000001") BigDecimal rate) {}

    @GetMapping("/uom-classes")
    @RequirePermission(InvPerm.VIEW)
    public List<UomClass> listClasses() {
        return classRepo.findAllByOrderByCodeAsc();
    }

    @PostMapping("/uom-classes")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<UomClass> createClass(@Valid @RequestBody UomClassInput i) {
        UomClass c = new UomClass();
        c.setCode(i.code());
        c.setName(i.name());
        c.setBaseUomCode(i.baseUomCode());
        classRepo.save(c);
        return ResponseEntity.created(URI.create("/api/inv/uom-classes/" + c.getId())).body(c);
    }

    @GetMapping("/uoms")
    @RequirePermission(InvPerm.VIEW)
    public List<Uom> listUoms(@RequestParam(required = false) Long classId) {
        return classId != null ? uomRepo.findByClassIdOrderByCodeAsc(classId) : uomRepo.findAllByOrderByCodeAsc();
    }

    @PostMapping("/uoms")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<Uom> createUom(@Valid @RequestBody UomInput i) {
        UomClass cls = classRepo.findById(i.classId()).orElseThrow(() -> new DomainException("UOM class not found."));
        if (i.rateToBase().compareTo(BigDecimal.ONE) == 0 && !cls.getBaseUomCode().equals(i.code())
                && uomRepo.existsByClassIdAndRateToBase(cls.getId(), BigDecimal.ONE)) {
            throw new DomainException("This UOM class already has a base UOM.");
        }
        Uom u = new Uom();
        u.setCode(i.code());
        u.setName(i.name());
        u.setClassId(i.classId());
        u.setRateToBase(i.rateToBase());
        u.setActive(i.effectiveActive());
        uomRepo.save(u);
        return ResponseEntity.created(URI.create("/api/inv/uoms/" + u.getId())).body(u);
    }

    @PutMapping("/uoms/{id}")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public Uom updateUom(@PathVariable long id, @Valid @RequestBody UomInput i) {
        Uom u = uomRepo.findById(id).orElseThrow(NotFoundException::new);
        u.setCode(i.code());
        u.setName(i.name());
        u.setRateToBase(i.rateToBase());
        u.setActive(i.effectiveActive());
        return uomRepo.save(u);
    }

    @GetMapping("/uoms/convert")
    @RequirePermission(InvPerm.VIEW)
    public Map<String, Object> convert(@RequestParam BigDecimal qty, @RequestParam long fromId,
                                       @RequestParam long toId, @RequestParam(required = false) Long itemId) {
        BigDecimal converted = uomService.convert(qty, fromId, toId, itemId);
        return Map.of("quantity", qty, "fromId", fromId, "toId", toId, "converted", converted);
    }

    @GetMapping("/uom-conversions")
    @RequirePermission(InvPerm.VIEW)
    public List<UomConversion> listConversions() {
        return convRepo.findAllByOrderByIdAsc();
    }

    @PostMapping("/uom-conversions")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public ResponseEntity<UomConversion> createConversion(@Valid @RequestBody UomConversionInput i) {
        if (i.fromUomId() == i.toUomId()) throw new DomainException("From and to UOMs must differ.");
        Uom from = uomRepo.findById(i.fromUomId()).orElseThrow(() -> new DomainException("UOM not found."));
        Uom to = uomRepo.findById(i.toUomId()).orElseThrow(() -> new DomainException("UOM not found."));
        if (from.getClassId() == to.getClassId()) {
            throw new DomainException("Same-class UOMs convert automatically using their rate to base.");
        }
        if (i.itemId() != null && !itemRepo.existsById(i.itemId())) throw new DomainException("Item not found.");
        if (convRepo.existsByItemIdAndFromUomIdAndToUomId(i.itemId(), i.fromUomId(), i.toUomId())) {
            throw new DomainException("This UOM conversion already exists.");
        }
        UomConversion c = new UomConversion();
        c.setItemId(i.itemId());
        c.setFromUomId(i.fromUomId());
        c.setToUomId(i.toUomId());
        c.setRate(i.rate());
        convRepo.save(c);
        return ResponseEntity.created(URI.create("/api/inv/uom-conversions/" + c.getId())).body(c);
    }

    @PostMapping("/uoms/seed")
    @RequirePermission(InvPerm.SETUP)
    @Transactional
    public Map<String, Object> seedUoms() {
        record SeedUom(String cls, String clsName, String baseCode, String code, String name, String rate) {}
        List<SeedUom> defaults = List.of(
                new SeedUom("QUANTITY", "Quantity", "EA", "EA", "Each", "1"),
                new SeedUom("QUANTITY", "Quantity", "EA", "BOX", "Box", "12"),
                new SeedUom("QUANTITY", "Quantity", "EA", "CTN", "Carton", "24"),
                new SeedUom("WEIGHT", "Weight", "KG", "KG", "Kilogram", "1"),
                new SeedUom("WEIGHT", "Weight", "KG", "G", "Gram", "0.001"),
                new SeedUom("WEIGHT", "Weight", "KG", "LB", "Pound", "0.45359237"),
                new SeedUom("VOLUME", "Volume", "L", "L", "Litre", "1"),
                new SeedUom("VOLUME", "Volume", "L", "ML", "Millilitre", "0.001"),
                new SeedUom("LENGTH", "Length", "M", "M", "Metre", "1"),
                new SeedUom("LENGTH", "Length", "M", "CM", "Centimetre", "0.01"),
                new SeedUom("LENGTH", "Length", "M", "MM", "Millimetre", "0.001"),
                new SeedUom("TIME", "Time", "HR", "HR", "Hour", "1")
        );
        Map<String, UomClass> classes = new HashMap<>();
        classRepo.findAll().forEach(c -> classes.put(c.getCode(), c));
        Set<String> haveUoms = new HashSet<>();
        uomRepo.findAll().forEach(u -> haveUoms.add(u.getCode()));
        int inserted = 0;
        for (SeedUom s : defaults) {
            UomClass c = classes.get(s.cls());
            if (c == null) {
                c = new UomClass();
                c.setCode(s.cls());
                c.setName(s.clsName());
                c.setBaseUomCode(s.baseCode());
                classRepo.save(c);
                classes.put(c.getCode(), c);
            }
            if (!haveUoms.contains(s.code())) {
                Uom u = new Uom();
                u.setCode(s.code());
                u.setName(s.name());
                u.setClassId(c.getId());
                u.setRateToBase(new BigDecimal(s.rate()));
                u.setActive(true);
                uomRepo.save(u);
                haveUoms.add(s.code());
                inserted++;
            }
        }
        return Map.of("inserted", inserted);
    }
}
