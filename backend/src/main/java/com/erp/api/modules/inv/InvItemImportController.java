package com.erp.api.modules.inv;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.ScopeType;
import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

@RestController
@RequestMapping("/api/inv/items")
public class InvItemImportController {
    private final InvItemSheet sheet;
    private final InventoryOrgRepository orgRepo;
    private final AccessService access;

    public InvItemImportController(InvItemSheet sheet, InventoryOrgRepository orgRepo, AccessService access) {
        this.sheet = sheet;
        this.orgRepo = orgRepo;
        this.access = access;
    }

    @GetMapping("/import-template")
    @RequirePermission(InvPerm.VIEW)
    public ResponseEntity<byte[]> template() {
        byte[] bytes = InvItemSheet.write(List.of());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(InvItemSheet.XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"item-import-template.xlsx\"")
                .body(bytes);
    }

    @PostMapping("/import")
    @RequirePermission(InvPerm.ITEM_MANAGE)
    public ResponseEntity<InvItemSheet.ItemImportResult> importItems(
            @RequestParam("file") MultipartFile file,
            @RequestParam long legalEntityId,
            @RequestParam(defaultValue = "false") boolean validateOnly) throws IOException {
        if (file == null || file.isEmpty() || file.getSize() > 5_000_000L) {
            throw new DomainException("Upload an .xlsx file up to 5 MB.");
        }
        InventoryOrg org = orgRepo.findByLegalEntityIdAndIsItemMasterTrueAndIsActiveTrue(legalEntityId).stream().findFirst()
                .orElseThrow(() -> new DomainException("This legal entity has no item master organisation."));
        access.ensure(InvPerm.ITEM_MANAGE, ScopeType.InventoryOrg, org.getId());
        InvItemSheet.ParsedImport parsed;
        try (InputStream is = file.getInputStream()) {
            parsed = sheet.parse(is, org.getId());
        }
        if (!parsed.errors().isEmpty()) {
            return ResponseEntity.status(validateOnly ? 200 : 400)
                    .body(new InvItemSheet.ItemImportResult(parsed.rows(), parsed.errors(), 0));
        }
        if (validateOnly) {
            return ResponseEntity.ok(new InvItemSheet.ItemImportResult(parsed.rows(), List.of(), 0));
        }
        int imported = sheet.insert(parsed.staged(), parsed.categorySetId());
        return ResponseEntity.ok(new InvItemSheet.ItemImportResult(parsed.rows(), List.of(), imported));
    }

    @GetMapping("/export")
    @RequirePermission(InvPerm.VIEW)
    public ResponseEntity<byte[]> exportItems(@RequestParam long orgId) {
        if (!orgRepo.existsById(orgId)) throw new NotFoundException();
        access.ensure(InvPerm.VIEW, ScopeType.InventoryOrg, orgId);
        byte[] bytes = sheet.export(orgId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(InvItemSheet.XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"items-org-" + orgId + ".xlsx\"")
                .body(bytes);
    }
}
