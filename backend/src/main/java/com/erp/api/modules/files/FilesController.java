package com.erp.api.modules.files;

import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/files")
public class FilesController {
    private static final Set<String> ALLOWED = Set.of("pdf", "doc", "docx", "xls", "xlsx", "csv", "txt", "png", "jpg", "jpeg");
    private static final Map<String, String> MIME = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("csv", "text/csv"),
            Map.entry("txt", "text/plain"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg")
    );

    private final AttachmentRepository repo;
    private final FileStorage storage;
    private final long maxBytes;

    public FilesController(AttachmentRepository repo, FileStorage storage, @Value("${erp.files.max-bytes:26214400}") long maxBytes) {
        this.repo = repo;
        this.storage = storage;
        this.maxBytes = maxBytes;
    }

    public record AttachmentDto(
            long id,
            String entityType,
            long entityId,
            Long lineId,
            String fileName,
            String contentType,
            long sizeBytes,
            String category,
            String description,
            boolean printWithDocument,
            Instant createdAt,
            Long createdBy
    ) {}

    private static AttachmentDto dto(Attachment a) {
        return new AttachmentDto(a.getId(), a.getEntityType(), a.getEntityId(), a.getLineId(), a.getFileName(),
                a.getContentType(), a.getSizeBytes(), a.getCategory(), a.getDescription(), a.isPrintWithDocument(),
                a.getCreatedAt(), a.getCreatedBy());
    }

    @PostMapping({"", "/"})
    public ResponseEntity<AttachmentDto> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("entityType") String entityType,
            @RequestParam("entityId") long entityId,
            @RequestParam(value = "lineId", required = false) Long lineId,
            @RequestParam(value = "category", required = false) String category,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "printWithDocument", required = false) Boolean printWithDocument
    ) throws IOException {
        if (entityType == null || entityType.isBlank() || entityType.length() > 50) {
            throw new DomainException("Entity type is required (max 50 characters).");
        }
        if (file.isEmpty()) throw new DomainException("File is empty.");
        if (file.getSize() > maxBytes) {
            throw new DomainException("File exceeds the " + (maxBytes / (1024 * 1024)) + " MB limit.");
        }
        String rawName = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename().replace('\\', '/');
        int slash = rawName.lastIndexOf('/');
        String base = slash >= 0 ? rawName.substring(slash + 1) : rawName;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < base.length(); i++) {
            char c = base.charAt(i);
            if (!Character.isISOControl(c)) sb.append(c);
        }
        String name = sb.toString().trim();
        if (name.length() > 255) name = name.substring(name.length() - 255);
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        if (!ALLOWED.contains(ext)) {
            throw new DomainException("File type '." + ext + "' is not allowed.");
        }

        String key;
        try (InputStream is = file.getInputStream()) {
            key = storage.save(is);
        }
        Attachment a = new Attachment();
        a.setEntityType(entityType.toUpperCase(Locale.ROOT));
        a.setEntityId(entityId);
        a.setLineId(lineId);
        a.setFileName(name);
        a.setContentType(MIME.getOrDefault(ext, "application/octet-stream"));
        a.setSizeBytes(file.getSize());
        a.setStorageKey(key);
        a.setCategory(category);
        a.setDescription(description);
        a.setPrintWithDocument(Boolean.TRUE.equals(printWithDocument));
        try {
            repo.save(a);
        } catch (RuntimeException ex) {
            storage.delete(key);
            throw ex;
        }
        return ResponseEntity.created(URI.create("/api/files/" + a.getId() + "/content")).body(dto(a));
    }

    @GetMapping({"", "/"})
    public List<AttachmentDto> list(
            @RequestParam String entityType,
            @RequestParam long entityId,
            @RequestParam(required = false) Long lineId
    ) {
        String t = entityType.toUpperCase(Locale.ROOT);
        List<Attachment> rows = lineId == null
                ? repo.findByEntityTypeAndEntityIdAndIsDeletedFalseOrderByIdAsc(t, entityId)
                : repo.findByEntityTypeAndEntityIdAndLineIdAndIsDeletedFalseOrderByIdAsc(t, entityId, lineId);
        return rows.stream().map(FilesController::dto).toList();
    }

    @GetMapping("/{id}/content")
    public ResponseEntity<InputStreamResource> download(@PathVariable long id) throws IOException {
        Attachment a = repo.findByIdAndIsDeletedFalse(id).orElseThrow(NotFoundException::new);
        InputStreamResource resource = new InputStreamResource(storage.open(a.getStorageKey()));
        return ResponseEntity.ok()
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(a.getFileName(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(a.getContentType()))
                .body(resource);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> softDelete(@PathVariable long id) {
        Attachment a = repo.findByIdAndIsDeletedFalse(id).orElseThrow(NotFoundException::new);
        a.setDeleted(true);
        repo.save(a);
        return ResponseEntity.noContent().build();
    }
}
