package com.erp.api.modules.reports;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.modules.platform.AppUser;
import com.erp.api.modules.platform.AppUserRepository;
import com.erp.api.shared.CurrentUser;
import com.erp.api.shared.DomainException;
import com.erp.api.shared.NotFoundException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController
@RequestMapping("/api/reports")
public class ReportsController {
    private final List<ErpReport> reports;
    private final AccessService access;
    private final CurrentUser currentUser;
    private final AppUserRepository users;

    public ReportsController(List<ErpReport> reports, AccessService access, CurrentUser currentUser, AppUserRepository users) {
        this.reports = reports.stream()
                .sorted(Comparator.comparing(ErpReport::module).thenComparing(ErpReport::title))
                .toList();
        this.access = access;
        this.currentUser = currentUser;
        this.users = users;
    }

    public record ReportDefDto(String code, String title, String module, List<ReportParameter> parameters) {}
    public record ReportGroupDto(String module, List<ReportDefDto> reports) {}
    public record ReportRunResponse(List<ReportColumn> columns, List<Object[]> rows, boolean truncated, int max) {}

    private static ReportDefDto def(ErpReport r) {
        return new ReportDefDto(r.code(), r.title(), r.module(), r.parameters());
    }

    private ErpReport allowed(String code) {
        ErpReport r = reports.stream().filter(x -> x.code().equals(code)).findFirst().orElse(null);
        if (r == null || !access.can(r.permission())) throw new NotFoundException();
        return r;
    }

    @GetMapping({"", "/"})
    public List<ReportGroupDto> catalog() {
        Map<String, List<ReportDefDto>> grouped = new LinkedHashMap<>();
        for (ErpReport r : reports) {
            if (access.can(r.permission())) {
                grouped.computeIfAbsent(r.module(), k -> new ArrayList<>()).add(def(r));
            }
        }
        return grouped.entrySet().stream()
                .map(e -> new ReportGroupDto(e.getKey(), e.getValue()))
                .toList();
    }

    @GetMapping("/{code}")
    public ReportDefDto detail(@PathVariable String code) {
        return def(allowed(code));
    }

    @PostMapping("/{code}/run")
    public ReportRunResponse run(@PathVariable String code, @RequestBody(required = false) Map<String, String> args) {
        ErpReport r = allowed(code);
        ReportRunner.ExecutionOutcome outcome = ReportRunner.run(r, args);
        return new ReportRunResponse(outcome.result().columns(), outcome.result().rows(), outcome.truncated(), ReportRunner.MAX_ROWS);
    }

    @PostMapping("/{code}/export")
    public ResponseEntity<byte[]> export(
            @PathVariable String code,
            @RequestParam String format,
            @RequestBody(required = false) Map<String, String> args
    ) {
        ErpReport r = allowed(code);
        if (!"xlsx".equals(format) && !"pdf".equals(format)) {
            throw new DomainException("format must be xlsx or pdf.");
        }
        Map<String, String> safeArgs = args == null ? new HashMap<>() : new HashMap<>(args);
        ReportRunner.ExecutionOutcome outcome = ReportRunner.run(r, safeArgs);

        if ("xlsx".equals(format)) {
            byte[] bytes = ReportExport.xlsx(r, outcome.result());
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                            .filename(r.code() + ".xlsx", StandardCharsets.UTF_8).build().toString())
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(bytes);
        }

        String email = currentUser.getId() != null
                ? users.findById(currentUser.getId()).map(AppUser::getEmail).orElse("")
                : "";
        List<String> lines = r.parameters().stream()
                .filter(p -> safeArgs.get(p.name()) != null)
                .map(p -> p.label() + ": " + safeArgs.get(p.name()))
                .toList();
        byte[] bytes = ReportExport.pdf(r, outcome.result(), lines, email);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(r.code() + ".pdf", StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }
}
