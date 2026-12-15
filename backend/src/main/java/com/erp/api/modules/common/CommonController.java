package com.erp.api.modules.common;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@RestController
@RequestMapping("/api/common")
public class CommonController {
    private final DocumentSequenceRepository sequences;
    private final LookupTypeRepository lookupTypes;
    private final LookupValueRepository lookupValues;

    public CommonController(DocumentSequenceRepository sequences, LookupTypeRepository lookupTypes, LookupValueRepository lookupValues) {
        this.sequences = sequences;
        this.lookupTypes = lookupTypes;
        this.lookupValues = lookupValues;
    }

    public record SequenceInput(
            @NotBlank @Size(max = 30) String documentType,
            Long operatingUnitId,
            @Min(2000) @Max(2100) Integer fiscalYear,
            @NotBlank @Size(max = 10) String prefix,
            @Min(1) Long nextNumber,
            @Min(1) @Max(12) Integer padding,
            Boolean isGapless
    ) {}

    public record LookupTypeInput(@NotBlank @Size(max = 50) String code, @NotBlank @Size(max = 150) String name) {}

    public record LookupValueInput(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String meaning,
            @Size(max = 500) String description,
            Integer sortOrder,
            Boolean isActive
    ) {}

    public record LookupOptionDto(String code, String meaning, String description, int sortOrder) {}

    @GetMapping("/sequences")
    @RequirePermission(CommonPerm.MANAGE)
    public List<DocumentSequence> listSequences() {
        return sequences.findAllByOrderByIdAsc();
    }

    @GetMapping("/sequences/{id}")
    @RequirePermission(CommonPerm.MANAGE)
    public DocumentSequence getSequence(@PathVariable long id) {
        return sequences.findById(id).orElseThrow(NotFoundException::new);
    }

    @GetMapping("/sequences/{id}/preview")
    @RequirePermission(CommonPerm.MANAGE)
    public Map<String, String> previewSequence(@PathVariable long id) {
        DocumentSequence s = sequences.findById(id).orElseThrow(NotFoundException::new);
        int y = s.getFiscalYear() != null ? s.getFiscalYear() : 0;
        return Map.of("number", s.format(s.getNextNumber(), y));
    }

    @PostMapping("/sequences")
    @RequirePermission(CommonPerm.MANAGE)
    public ResponseEntity<DocumentSequence> createSequence(@Valid @RequestBody SequenceInput i) {
        DocumentSequence s = new DocumentSequence();
        apply(s, i, null);
        sequences.save(s);
        return ResponseEntity.created(URI.create("/api/common/sequences/" + s.getId())).body(s);
    }

    @PutMapping("/sequences/{id}")
    @RequirePermission(CommonPerm.MANAGE)
    public DocumentSequence updateSequence(@PathVariable long id, @Valid @RequestBody SequenceInput i) {
        DocumentSequence s = sequences.findById(id).orElseThrow(NotFoundException::new);
        long next = i.nextNumber() != null ? i.nextNumber() : 1L;
        if (next < s.getNextNumber()) {
            throw new DomainException("Next number cannot go backwards; issued numbers must never be reused.");
        }
        apply(s, i, id);
        return sequences.save(s);
    }

    @DeleteMapping("/sequences/{id}")
    @RequirePermission(CommonPerm.MANAGE)
    public ResponseEntity<Void> deleteSequence(@PathVariable long id) {
        DocumentSequence s = sequences.findById(id).orElseThrow(NotFoundException::new);
        if (s.getNextNumber() > 1) {
            throw new DomainException("A sequence that has issued numbers cannot be deleted.");
        }
        sequences.delete(s);
        return ResponseEntity.noContent().build();
    }

    private void apply(DocumentSequence s, SequenceInput i, Long excludeId) {
        String type = i.documentType().toUpperCase(Locale.ROOT);
        boolean dup = sequences.findByDocumentType(type).stream().anyMatch(x ->
                !Objects.equals(x.getId(), excludeId)
                        && Objects.equals(x.getOperatingUnitId(), i.operatingUnitId())
                        && Objects.equals(x.getFiscalYear(), i.fiscalYear()));
        if (dup) throw new DomainException("A sequence for this document type, operating unit and fiscal year already exists.");
        s.setDocumentType(type);
        s.setOperatingUnitId(i.operatingUnitId());
        s.setFiscalYear(i.fiscalYear());
        s.setPrefix(i.prefix());
        s.setNextNumber(i.nextNumber() != null ? i.nextNumber() : 1L);
        s.setPadding(i.padding() != null ? i.padding() : 6);
        s.setGapless(i.isGapless() == null || i.isGapless());
    }

    @GetMapping("/lookup-types")
    @RequirePermission(CommonPerm.MANAGE)
    public List<LookupType> listLookupTypes() {
        return lookupTypes.findAllByOrderByCodeAsc();
    }

    @PostMapping("/lookup-types")
    @RequirePermission(CommonPerm.MANAGE)
    public ResponseEntity<LookupType> createLookupType(@Valid @RequestBody LookupTypeInput i) {
        String code = i.code().toUpperCase(Locale.ROOT);
        if (lookupTypes.existsByCode(code)) throw new DomainException("Lookup type code already exists.");
        LookupType t = new LookupType();
        t.setCode(code);
        t.setName(i.name());
        lookupTypes.save(t);
        return ResponseEntity.created(URI.create("/api/common/lookup-types/" + t.getId())).body(t);
    }

    @PutMapping("/lookup-types/{id}")
    @RequirePermission(CommonPerm.MANAGE)
    public LookupType updateLookupType(@PathVariable long id, @Valid @RequestBody LookupTypeInput i) {
        LookupType t = lookupTypes.findById(id).orElseThrow(NotFoundException::new);
        if (t.isSystem() && !Objects.equals(t.getName(), i.name())) {
            throw new DomainException("System lookup types cannot be renamed.");
        }
        t.setName(i.name());
        return lookupTypes.save(t);
    }

    @DeleteMapping("/lookup-types/{id}")
    @RequirePermission(CommonPerm.MANAGE)
    public ResponseEntity<Void> deleteLookupType(@PathVariable long id) {
        LookupType t = lookupTypes.findById(id).orElseThrow(NotFoundException::new);
        if (t.isSystem()) throw new DomainException("System lookup types cannot be deleted.");
        if (lookupValues.existsByTypeId(id)) throw new DomainException("Type has values; values are deactivated, not deleted.");
        lookupTypes.delete(t);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/lookup-types/{id}/values")
    @RequirePermission(CommonPerm.MANAGE)
    public List<LookupValue> listValues(@PathVariable long id) {
        return lookupValues.findByTypeIdOrderBySortOrderAscCodeAsc(id);
    }

    @PostMapping("/lookup-types/{id}/values")
    @RequirePermission(CommonPerm.MANAGE)
    public ResponseEntity<LookupValue> createValue(@PathVariable long id, @Valid @RequestBody LookupValueInput i) {
        LookupValue v = new LookupValue();
        v.setTypeId(id);
        v.setCode(i.code().toUpperCase(Locale.ROOT));
        v.setMeaning(i.meaning());
        v.setDescription(i.description());
        v.setSortOrder(i.sortOrder() != null ? i.sortOrder() : 0);
        v.setActive(i.isActive() == null || i.isActive());
        lookupValues.save(v);
        return ResponseEntity.created(URI.create("/api/common/lookup-values/" + v.getId())).body(v);
    }

    @PutMapping("/lookup-values/{id}")
    @RequirePermission(CommonPerm.MANAGE)
    public LookupValue updateValue(@PathVariable long id, @Valid @RequestBody LookupValueInput i) {
        LookupValue v = lookupValues.findById(id).orElseThrow(NotFoundException::new);
        v.setMeaning(i.meaning());
        v.setDescription(i.description());
        v.setSortOrder(i.sortOrder() != null ? i.sortOrder() : 0);
        v.setActive(i.isActive() == null || i.isActive());
        return lookupValues.save(v);
    }

    @GetMapping("/lookups/{typeCode}")
    public List<LookupOptionDto> activeLookups(@PathVariable String typeCode) {
        LookupType t = lookupTypes.findByCode(typeCode.toUpperCase(Locale.ROOT)).orElseThrow(NotFoundException::new);
        return lookupValues.findByTypeIdAndIsActiveTrueOrderBySortOrderAscCodeAsc(t.getId()).stream()
                .map(v -> new LookupOptionDto(v.getCode(), v.getMeaning(), v.getDescription(), v.getSortOrder()))
                .toList();
    }
}
