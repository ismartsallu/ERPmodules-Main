package com.erp.api.modules.customfields;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/custom-fields")
public class CustomFieldsController {
    private static final String MANAGE = "FIELDS.MANAGE";
    private final AttributeDefinitionRepository defs;
    private final AttributeValuesRepository values;
    private final ObjectMapper mapper;

    public CustomFieldsController(AttributeDefinitionRepository defs, AttributeValuesRepository values, ObjectMapper mapper) {
        this.defs = defs;
        this.values = values;
        this.mapper = mapper;
    }

    public record DefinitionInput(
            @NotBlank @Size(max = 50) String entityType,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 100) String label,
            @NotNull AttributeType dataType,
            @Size(max = 50) String lookupTypeCode,
            boolean required,
            int sortOrder,
            Boolean isActive
    ) {}

    public record ValuesInput(@NotNull Map<String, JsonNode> values) {}

    @GetMapping("/{entityType}/definitions")
    public List<AttributeDefinition> activeDefinitions(@PathVariable String entityType) {
        return defs.findByEntityTypeAndIsActiveTrueOrderBySortOrderAscIdAsc(entityType.toUpperCase(Locale.ROOT));
    }

    @GetMapping("/definitions")
    @RequirePermission(MANAGE)
    public List<AttributeDefinition> allDefinitions() {
        return defs.findAllByOrderByEntityTypeAscSortOrderAsc();
    }

    @PostMapping("/definitions")
    @RequirePermission(MANAGE)
    public ResponseEntity<AttributeDefinition> createDefinition(@Valid @RequestBody DefinitionInput i) {
        AttributeDefinition d = new AttributeDefinition();
        apply(i, d, true);
        defs.save(d);
        return ResponseEntity.created(URI.create("/api/custom-fields/definitions/" + d.getId())).body(d);
    }

    @PutMapping("/definitions/{id}")
    @RequirePermission(MANAGE)
    public AttributeDefinition updateDefinition(@PathVariable long id, @Valid @RequestBody DefinitionInput i) {
        AttributeDefinition d = defs.findById(id).orElseThrow(NotFoundException::new);
        apply(i, d, false);
        return defs.save(d);
    }

    @GetMapping("/{entityType}/{entityId}")
    public Map<String, Object> getValues(@PathVariable String entityType, @PathVariable long entityId) throws Exception {
        String raw = values.findByEntityTypeAndEntityId(entityType.toUpperCase(Locale.ROOT), entityId)
                .map(AttributeValues::getValues)
                .orElse("{}");
        return mapper.readValue(raw, new TypeReference<>() {});
    }

    @PutMapping("/{entityType}/{entityId}")
    public Map<String, JsonNode> putValues(
            @PathVariable String entityType,
            @PathVariable long entityId,
            @Valid @RequestBody ValuesInput i
    ) throws Exception {
        String type = entityType.toUpperCase(Locale.ROOT);
        List<AttributeDefinition> activeDefs = defs.findByEntityTypeAndIsActiveTrueOrderBySortOrderAscIdAsc(type);
        Map<String, JsonNode> clean = new LinkedHashMap<>();

        for (Map.Entry<String, JsonNode> entry : i.values().entrySet()) {
            String code = entry.getKey();
            JsonNode val = entry.getValue();
            AttributeDefinition def = activeDefs.stream()
                    .filter(x -> x.getCode().equals(code))
                    .findFirst()
                    .orElseThrow(() -> new DomainException("Unknown field '" + code + "'."));
            if (isBlank(val)) continue;
            check(def, val);
            clean.put(code, val);
        }

        for (AttributeDefinition def : activeDefs) {
            if (def.isRequired() && !clean.containsKey(def.getCode())) {
                throw new DomainException("Field '" + def.getLabel() + "' is required.");
            }
        }

        AttributeValues row = values.findByEntityTypeAndEntityId(type, entityId).orElseGet(() -> {
            AttributeValues av = new AttributeValues();
            av.setEntityType(type);
            av.setEntityId(entityId);
            return av;
        });
        row.setValues(mapper.writeValueAsString(clean));
        values.save(row);
        return clean;
    }

    private void apply(DefinitionInput i, AttributeDefinition d, boolean isNew) {
        if (i.dataType() == AttributeType.List && (i.lookupTypeCode() == null || i.lookupTypeCode().isBlank())) {
            throw new DomainException("List fields need a lookup type code.");
        }
        String type = i.entityType().toUpperCase(Locale.ROOT);
        if (isNew) {
            d.setEntityType(type);
            d.setCode(i.code());
        } else if (!d.getEntityType().equals(type) || !d.getCode().equals(i.code())) {
            throw new DomainException("Entity type and code cannot change.");
        }
        d.setLabel(i.label());
        d.setDataType(i.dataType());
        d.setLookupTypeCode(i.dataType() == AttributeType.List ? i.lookupTypeCode() : null);
        d.setRequired(i.required());
        d.setSortOrder(i.sortOrder());
        d.setActive(i.isActive() == null || i.isActive());
    }

    private static boolean isBlank(JsonNode v) {
        return v == null || v.isNull() || v.isMissingNode() || (v.isTextual() && v.asText().isBlank());
    }

    private static void check(AttributeDefinition d, JsonNode v) {
        boolean ok = switch (d.getDataType()) {
            case Number -> v.isNumber();
            case Boolean -> v.isBoolean();
            case Date -> {
                if (!v.isTextual()) yield false;
                try {
                    LocalDate.parse(v.asText());
                    yield true;
                } catch (DateTimeParseException ex) {
                    yield false;
                }
            }
            case Text, List -> v.isTextual() && v.asText().length() <= 1000;
        };
        if (!ok) throw new DomainException("Field '" + d.getLabel() + "' must be a valid " + d.getDataType() + " value.");
    }
}
