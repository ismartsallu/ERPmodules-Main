package com.erp.api.modules.inv;

import com.erp.api.security.RequirePermission;
import com.erp.api.shared.DomainException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/api/inv/items")
public class InvLabelsController {
    private final ItemRepository itemRepo;

    public InvLabelsController(ItemRepository itemRepo) {
        this.itemRepo = itemRepo;
    }

    public record LabelInput(@NotNull long[] itemIds, @Min(1) @Max(100) int copies, @NotBlank @Size(max = 5) String format) {}

    @PostMapping("/labels")
    @RequirePermission(InvPerm.VIEW)
    public ResponseEntity<byte[]> generateLabels(@Valid @RequestBody LabelInput i) {
        if (i.itemIds().length == 0 || i.itemIds().length > 500) {
            throw new DomainException("Select between 1 and 500 items.");
        }
        String fmt = i.format().trim().toLowerCase(Locale.ROOT);
        if (!fmt.equals("zpl") && !fmt.equals("pdf")) throw new DomainException("Format must be zpl or pdf.");
        Set<Long> uniqueIds = new HashSet<>();
        for (long id : i.itemIds()) uniqueIds.add(id);
        Map<Long, Item> found = new HashMap<>();
        itemRepo.findByIdIn(uniqueIds).forEach(x -> found.put(x.getId(), x));
        if (found.size() != uniqueIds.size()) throw new DomainException("One or more items were not found.");
        List<InvLabels.LabelLine> labels = new ArrayList<>(i.itemIds().length);
        for (long id : i.itemIds()) {
            Item it = found.get(id);
            String bc = it.getBarcode() != null ? it.getBarcode() : it.getCode();
            InvLabels.Code128.ensureEncodable(bc);
            labels.add(new InvLabels.LabelLine(it.getCode(), it.getDescription(), bc));
        }
        if (fmt.equals("zpl")) {
            byte[] bytes = InvLabels.zpl(labels, i.copies()).getBytes(StandardCharsets.US_ASCII);
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_PLAIN)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"item-labels.zpl\"")
                    .body(bytes);
        }
        byte[] bytes = InvLabels.pdf(labels, i.copies());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"item-labels.pdf\"")
                .body(bytes);
    }
}
